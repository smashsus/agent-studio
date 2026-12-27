package com.example.agent

import com.example.authentication.AuthManager
import com.example.execution.ErrorRecoveryManager
import com.example.execution.ExecutionMonitor
import com.example.model.ModelMessage
import com.example.model.ModelProvider
import com.example.model.ModelRequest
import com.example.model.ModelResponse
import com.example.model.OpenAiCompatibleModelProvider
import com.example.permissions.PermissionDecision
import com.example.permissions.PermissionManager
import com.example.settings.ProviderRegistryStore
import com.example.settings.SettingsStore
import com.example.tools.AgentTool
import com.example.tools.ToolExecutor
import com.example.tools.ToolRegistry
import com.example.tools.ToolResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonArray

/**
 * Runs a nested agent loop for the `task` tool (OpenCode-style subagents).
 *
 * Subagents never touch the visible conversation transcript: they get a fresh
 * message list, their own system prompt and a restricted toolset, and hand one
 * final report back to the caller. Nesting is refused so a subagent cannot
 * spawn further subagents forever.
 */
class SubagentRunner(
    private val authManager: AuthManager,
    private val providerRegistryStore: ProviderRegistryStore,
    private val agentProfileStore: AgentProfileStore,
    private val settingsStore: SettingsStore,
    private val toolRegistry: ToolRegistry,
    private val toolExecutor: ToolExecutor,
    private val permissionManager: PermissionManager,
    private val errorRecoveryManager: ErrorRecoveryManager,
    private val executionMonitor: ExecutionMonitor,
    private val apiProvider: OpenAiCompatibleModelProvider
) {
    private val activeChildren = java.util.concurrent.atomic.AtomicInteger(0)

    companion object {
        /** Tools a read-only explorer may call. Everything else is filtered out. */
        val EXPLORE_TOOLS = setOf(
            "read_document", "analyze_pdf", "list_workspace_files", "web_search",
            "fetch_webpage", "obscura_scrape", "github_list_repos", "github_list_files",
            "github_read_file", "github_repo_activity", "todoread", "ip_lookup"
        )

        /** Tools never exposed to subagents. */
        val BLOCKED_IN_SUBAGENT = setOf("task")

    }

    suspend fun runTask(description: String, prompt: String, agentType: String): ToolResult {
        // `task` is excluded from every subagent's toolset, so recursion cannot start.
        if (activeChildren.incrementAndGet() > 8) {
            activeChildren.decrementAndGet()
            return ToolResult(false, "", error = "Too many subagents running at once.")
        }

        val explore = agentType == "explore"
        val baseSettings = settingsStore.settings.first()
        val activeAgent = agentProfileStore.getActiveAgent()
        val providers = providerRegistryStore.providers.value
        val activeProvId = providerRegistryStore.activeProviderId.value
        val targetProvider = providers.firstOrNull { it.id == activeAgent.preferredProviderId }
            ?: providers.firstOrNull { it.id == activeProvId }
            ?: providers.firstOrNull()

        val resolvedModelId = targetProvider?.selectedModelId.orEmpty()
            .ifBlank { baseSettings.modelId }
        val resolvedBaseUrl = targetProvider?.baseUrl?.takeIf { it.isNotBlank() } ?: baseSettings.customBaseUrl
        val resolvedProviderKey = targetProvider?.id?.let { providerRegistryStore.getProviderKey(it) }
        val resolvedProviderId = targetProvider?.id ?: "default"
        val resolvedProviderName = targetProvider?.name
            ?: ProviderRegistryStore.deriveProviderName(resolvedBaseUrl)

        val allowedByType = if (explore) EXPLORE_TOOLS else toolRegistry.allDefinitions().map { it.name }.toSet() - BLOCKED_IN_SUBAGENT
        val blocked = toolRegistry.allDefinitions().map { it.name }.toSet() - allowedByType
        val subSettings = baseSettings.copy(
            modelId = resolvedModelId,
            customBaseUrl = resolvedBaseUrl,
            planMode = explore || baseSettings.planMode,
            disabledTools = baseSettings.disabledTools + blocked
        )

        val systemPrompt = buildString {
            appendLine(
                if (explore) {
                    "You are an explore subagent. Investigate quickly and read-only. Do not modify files, run shell commands or call external side-effecting tools."
                } else {
                    "You are a general subagent. Complete the delegated subtask autonomously with the tools available."
                }
            )
            appendLine("When done, reply with a concise final report containing the concrete findings the caller needs. Do not ask follow-up questions.")
            appendLine("Task label: $description")
            if (baseSettings.planMode) {
                appendLine("Plan mode is active: do not modify anything; investigate and propose a plan.")
            }
        }

        val messages = mutableListOf(ModelMessage(role = "user", content = prompt))
        val toolsSchema = toolRegistry.toOpenAiToolsSchemaJson(subSettings.disabledTools)
        val toolCatalog = toolRegistry.buildPromptToolCatalog(subSettings.disabledTools)

        try {
            var step = 0
            while (true) {
                currentCoroutineContext().ensureActive()
                step++
                val maxSteps = subSettings.maxSteps
                if (maxSteps > 0 && step > maxSteps) {
                    return ToolResult(true, "Subagent stopped at the configured step limit ($maxSteps) without a final report.")
                }
                val request = ModelRequest(
                    systemPrompt = systemPrompt,
                    messages = messages.toList(),
                    toolsSchemaJson = toolsSchema,
                    toolCatalogText = toolCatalog,
                    settings = subSettings,
                    stepIndex = step,
                    isFirstTurn = step == 1,
                    providerId = resolvedProviderId,
                    providerName = resolvedProviderName,
                    providerBaseUrlOverride = resolvedBaseUrl.takeIf { it.isNotBlank() },
                    providerApiKeyOverride = resolvedProviderKey
                )
                val (response, _) = errorRecoveryManager.executeWithRetry(
                    maxRetries = subSettings.retryLimit,
                    isRetryable = { resp -> resp is ModelResponse.ErrorResponse && resp.retryable }
                ) {
                    apiProvider.generateNextStep(request)
                }

                when (response) {
                    is ModelResponse.TextResponse -> {
                        val text = response.content.trim().ifBlank { "(subagent returned no text)" }
                        return ToolResult(true, text.take(12000))
                    }

                    is ModelResponse.ToolCallsResponse -> {
                        messages.add(
                            ModelMessage(
                                role = "assistant",
                                content = response.assistantThought.orEmpty(),
                                toolCalls = response.calls
                            )
                        )
                        for (call in response.calls) {
                            currentCoroutineContext().ensureActive()
                            val tool: AgentTool? = toolRegistry.getTool(call.toolName)
                            val risk = tool?.definition?.riskLevel
                            if (tool == null || tool.definition.name in subSettings.disabledTools) {
                                messages.add(
                                    ModelMessage(
                                        role = "tool",
                                        content = "Tool '${call.toolName}' is not available to this subagent.",
                                        toolCallId = call.id,
                                        toolName = call.toolName
                                    )
                                )
                                continue
                            }
                            val decision = permissionManager.evaluateToolExecution(call.toolName, risk!!, subSettings)
                            if (decision !is PermissionDecision.Granted) {
                                val reason = when (decision) {
                                    is PermissionDecision.Denied -> decision.reason
                                    is PermissionDecision.RequiresApproval -> decision.reason
                                    else -> "not permitted"
                                }
                                messages.add(
                                    ModelMessage(
                                        role = "tool",
                                        content = "Permission refused inside subagent: $reason",
                                        toolCallId = call.id,
                                        toolName = call.toolName
                                    )
                                )
                                continue
                            }
                            executionMonitor.update {
                                it.copy(
                                    activeToolName = "subagent:${call.toolName}",
                                    statusDetail = "Subagent ($description) running ${call.toolName}..."
                                )
                            }
                            val result = toolExecutor.execute(call, subSettings)
                            val output = if (result.success) result.output else "Tool error: ${result.error ?: "failed"}"
                            messages.add(
                                ModelMessage(
                                    role = "tool",
                                    content = output.take(8000),
                                    toolCallId = call.id,
                                    toolName = call.toolName
                                )
                            )
                        }
                    }

                    is ModelResponse.AwaitingWebBridge -> {
                        return ToolResult(false, "", error = "Web Session bridge is not available inside a subagent. Configure an API endpoint.")
                    }

                    is ModelResponse.ErrorResponse -> {
                        return ToolResult(false, "", error = "Subagent error: ${response.message}")
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            return ToolResult(false, "", error = "Subagent failed: ${t.message ?: t::class.java.simpleName}")
        } finally {
            activeChildren.decrementAndGet()
        }
    }
}
