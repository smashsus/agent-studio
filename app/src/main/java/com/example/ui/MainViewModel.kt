package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.agent.AgentProfile
import com.example.agent.TodoItem
import com.example.agent.TodoStore
import com.example.agent.SwarmConfig
import com.example.app.AgentStudioApp
import com.example.authentication.AuthState
import com.example.authentication.ProviderMode
import com.example.context.ContextCategory
import com.example.context.ContextFileEntry
import com.example.context.ContextSection
import com.example.context.ContextStageState
import com.example.database.ConversationEntity
import com.example.database.ConversationSummary
import com.example.database.ExecutionLogEntity
import com.example.database.MemoryEntryEntity
import com.example.database.MessageEntity
import com.example.database.SubtaskEntity
import com.example.database.TaskPlanEntity
import com.example.execution.AgentPhase
import com.example.execution.BackgroundAgentWorker
import com.example.execution.ExecutionUiState
import com.example.github.GitHubAuthState
import com.example.github.GitHubBranch
import com.example.github.GitHubCodeSearchHit
import com.example.github.GitHubCommit
import com.example.github.GitHubContentEntry
import com.example.github.GitHubContextAttachment
import com.example.github.GitHubFileContent
import com.example.github.GitHubIssue
import com.example.github.GitHubPullRequest
import com.example.github.GitHubRepo
import com.example.github.PendingGitHubWriteAction
import com.example.mcp.McpServerConfig
import com.example.mcp.McpTransport
import com.example.memory.ContextMateBundle
import com.example.memory.MemoryLayer
import com.example.model.OpenAiCompatibleModelProvider
import com.example.settings.AgentSettings
import com.example.settings.AutonomyLevel
import com.example.settings.ObscuraMode
import com.example.settings.SavedProviderProfile
import com.example.settings.TokenUsageSnapshot
import com.example.skills.ActivatedSkillInfo
import com.example.skills.SkillDefinition
import com.example.tools.ToolDefinition
import com.example.tools.ToolResult
import com.example.tools.WorkspaceFileInfo
import com.example.tools.ZipArchiveTool
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File

data class PendingAttachment(
    val uri: String,
    val name: String
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AgentStudioApp
    private val container = app.container

    val authState: StateFlow<AuthState> = container.authManager.authState
    val preferredMode: StateFlow<ProviderMode> = container.authManager.preferredMode
    val executionState: StateFlow<ExecutionUiState> = container.executionMonitor.state
    val todos: StateFlow<List<TodoItem>> = TodoStore.todos

    val settings: StateFlow<AgentSettings> = container.settingsStore.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AgentSettings()
    )

    val conversations: StateFlow<List<ConversationEntity>> = container.conversationManager.conversations.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val conversationSummaries: StateFlow<List<ConversationSummary>> =
        container.conversationManager.conversationSummaries.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _activeConversationId = MutableStateFlow<Long?>(null)
    val activeConversationId: StateFlow<Long?> = _activeConversationId.asStateFlow()

    val messages: StateFlow<List<MessageEntity>> = _activeConversationId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList())
        else container.conversationManager.observeMessages(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val latestPlan: StateFlow<TaskPlanEntity?> = _activeConversationId.flatMapLatest { id ->
        if (id == null) flowOf(null)
        else container.memoryManager.observeLatestPlan(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val subtasks: StateFlow<List<SubtaskEntity>> = latestPlan.flatMapLatest { plan ->
        if (plan == null) flowOf(emptyList())
        else container.memoryManager.observeSubtasks(plan.id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val executionLogs: StateFlow<List<ExecutionLogEntity>> = _activeConversationId.flatMapLatest { id ->
        if (id == null) container.database.executionLogDao().observeRecentLogs()
        else container.database.executionLogDao().observeLogsForConversation(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val taskMemories: StateFlow<List<MemoryEntryEntity>> = container.memoryManager.taskMemories.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val longTermMemories: StateFlow<List<MemoryEntryEntity>> = container.memoryManager.longTermMemories.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    private val _workspaceFiles = MutableStateFlow<List<WorkspaceFileInfo>>(emptyList())
    val workspaceFiles: StateFlow<List<WorkspaceFileInfo>> = _workspaceFiles.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<PendingAttachment?>(null)
    val pendingAttachment: StateFlow<PendingAttachment?> = _pendingAttachment.asStateFlow()

    private val _htmlPreviewContent = MutableStateFlow<Pair<String, String>?>(null)
    val htmlPreviewContent: StateFlow<Pair<String, String>?> = _htmlPreviewContent.asStateFlow()

    private val _filePreviewContent = MutableStateFlow<Pair<String, String>?>(null)
    val filePreviewContent: StateFlow<Pair<String, String>?> = _filePreviewContent.asStateFlow()

    private val _jsSandboxOutput = MutableStateFlow<String?>(null)
    val jsSandboxOutput: StateFlow<String?> = _jsSandboxOutput.asStateFlow()

    private val _shellSandboxOutput = MutableStateFlow<String?>(null)
    val shellSandboxOutput: StateFlow<String?> = _shellSandboxOutput.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _openChatEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val openChatEvents: SharedFlow<Unit> = _openChatEvents.asSharedFlow()

    val savedProviders: StateFlow<List<SavedProviderProfile>> = container.providerRegistryStore.providers
    val activeProviderId: StateFlow<String?> = container.providerRegistryStore.activeProviderId
    private val _isFetchingModels = MutableStateFlow(false)
    val isFetchingModels: StateFlow<Boolean> = _isFetchingModels.asStateFlow()

    val liveState: StateFlow<com.example.live.LiveUiState> = container.liveSessionManager.state

    fun setLiveVoiceEnabled(enabled: Boolean) = container.liveSessionManager.setVoiceEnabled(enabled)
    fun setLiveWatchEnabled(enabled: Boolean) = container.liveSessionManager.setWatchEnabled(enabled)
    fun setLiveSpeakReplies(enabled: Boolean) = container.liveSessionManager.setSpeakReplies(enabled)

    val agentProfiles: StateFlow<List<AgentProfile>> = container.agentProfileStore.agents
    val activeAgentId: StateFlow<String> = container.agentProfileStore.activeAgentId

    val tokenUsage: StateFlow<TokenUsageSnapshot> = container.tokenUsageStore.snapshot
    val swarmConfig: StateFlow<SwarmConfig> = container.swarmConfigStore.config

    private val _contextMateBundle = MutableStateFlow<ContextMateBundle?>(null)
    val contextMateBundle: StateFlow<ContextMateBundle?> = _contextMateBundle.asStateFlow()

    // --- Local Context System ---
    val contextFiles: StateFlow<List<ContextFileEntry>> = container.localContextStagingManager.files
    val contextStageState: StateFlow<ContextStageState> = container.localContextStagingManager.stageState
    val pinnedContextPaths: StateFlow<Set<String>> = container.localContextStagingManager.pinnedPaths

    // --- Modular Skills System ---
    val skills: StateFlow<List<SkillDefinition>> = container.skillManager.skills
    val manuallyArmedSkillIds: StateFlow<Set<String>> = container.skillManager.manuallyArmedSkillIds
    val lastActivatedSkills: StateFlow<List<ActivatedSkillInfo>> = container.skillManager.lastActivatedSkills

    // --- Native GitHub Integration ---
    val gitHubAuthState: StateFlow<GitHubAuthState> = container.gitHubAuthManager.authState
    private val _gitHubRepos = MutableStateFlow<List<GitHubRepo>>(emptyList())
    val gitHubRepos: StateFlow<List<GitHubRepo>> = _gitHubRepos.asStateFlow()
    private val _gitHubSelectedRepo = MutableStateFlow<GitHubRepo?>(null)
    val gitHubSelectedRepo: StateFlow<GitHubRepo?> = _gitHubSelectedRepo.asStateFlow()
    private val _gitHubBranches = MutableStateFlow<List<GitHubBranch>>(emptyList())
    val gitHubBranches: StateFlow<List<GitHubBranch>> = _gitHubBranches.asStateFlow()
    private val _gitHubSelectedBranch = MutableStateFlow("main")
    val gitHubSelectedBranch: StateFlow<String> = _gitHubSelectedBranch.asStateFlow()
    private val _gitHubEntries = MutableStateFlow<List<GitHubContentEntry>>(emptyList())
    val gitHubEntries: StateFlow<List<GitHubContentEntry>> = _gitHubEntries.asStateFlow()
    private val _gitHubCurrentPath = MutableStateFlow("")
    val gitHubCurrentPath: StateFlow<String> = _gitHubCurrentPath.asStateFlow()
    private val _gitHubFileContent = MutableStateFlow<GitHubFileContent?>(null)
    val gitHubFileContent: StateFlow<GitHubFileContent?> = _gitHubFileContent.asStateFlow()
    private val _gitHubReadme = MutableStateFlow<GitHubFileContent?>(null)
    val gitHubReadme: StateFlow<GitHubFileContent?> = _gitHubReadme.asStateFlow()
    private val _gitHubCommits = MutableStateFlow<List<GitHubCommit>>(emptyList())
    val gitHubCommits: StateFlow<List<GitHubCommit>> = _gitHubCommits.asStateFlow()
    private val _gitHubIssues = MutableStateFlow<List<GitHubIssue>>(emptyList())
    val gitHubIssues: StateFlow<List<GitHubIssue>> = _gitHubIssues.asStateFlow()
    private val _gitHubPullRequests = MutableStateFlow<List<GitHubPullRequest>>(emptyList())
    val gitHubPullRequests: StateFlow<List<GitHubPullRequest>> = _gitHubPullRequests.asStateFlow()
    private val _gitHubCodeSearchHits = MutableStateFlow<List<GitHubCodeSearchHit>>(emptyList())
    val gitHubCodeSearchHits: StateFlow<List<GitHubCodeSearchHit>> = _gitHubCodeSearchHits.asStateFlow()
    private val _gitHubIsLoading = MutableStateFlow(false)
    val gitHubIsLoading: StateFlow<Boolean> = _gitHubIsLoading.asStateFlow()
    private val _gitHubContextAttachments = MutableStateFlow<List<GitHubContextAttachment>>(emptyList())
    val gitHubContextAttachments: StateFlow<List<GitHubContextAttachment>> = _gitHubContextAttachments.asStateFlow()
    private val _pendingGitHubWrite = MutableStateFlow<PendingGitHubWriteAction?>(null)
    val pendingGitHubWrite: StateFlow<PendingGitHubWriteAction?> = _pendingGitHubWrite.asStateFlow()

    // --- MCP Servers & Dynamic Tools ---
    val mcpServers: StateFlow<List<McpServerConfig>> = container.mcpManager.servers
    private val _isSyncingMcp = MutableStateFlow(false)
    val isSyncingMcp: StateFlow<Boolean> = _isSyncingMcp.asStateFlow()

    private val _isTestingObscura = MutableStateFlow(false)
    val isTestingObscura: StateFlow<Boolean> = _isTestingObscura.asStateFlow()
    private val _obscuraTestOutput = MutableStateFlow<String?>(null)
    val obscuraTestOutput: StateFlow<String?> = _obscuraTestOutput.asStateFlow()

    val toolDefinitions: StateFlow<List<ToolDefinition>> = container.mcpManager.allToolDefinitions

    init {
        viewModelScope.launch {
            val s = container.settingsStore.settings.first()
            container.localContextStagingManager.configureLimits(
                autoRetrieve = s.localContextAutoRetrieve,
                maxDocuments = s.localContextMaxDocs,
                maxTokenBudget = s.localContextTokenBudget
            )
            container.providerRegistryStore.ensureMigratedFromLegacy(
                legacyBaseUrl = container.authManager.getSavedApiBaseUrl().ifBlank { s.customBaseUrl },
                legacyModelId = s.modelId,
                legacyKey = container.authManager.getApiKeyForModelTransport()
            )
            val existing = container.conversationManager.conversations.first()
            if (existing.isEmpty()) {
                _activeConversationId.value = container.conversationManager.ensureDefaultConversation()
            } else {
                _activeConversationId.value = existing.first().id
            }
            refreshWorkspaceFiles()
            refreshContextMate()
            if (container.gitHubAuthManager.authState.value is GitHubAuthState.Authenticated) {
                loadGitHubRepos()
            }
        }
        viewModelScope.launch {
            executionState.collect { st ->
                if (st.phase == AgentPhase.COMPLETED || st.phase == AgentPhase.EXECUTING_TOOL) {
                    refreshWorkspaceFiles()
                    refreshContextMate()
                }
            }
        }
        viewModelScope.launch {
            _activeConversationId.collect {
                refreshContextMate()
            }
        }
        viewModelScope.launch {
            settings.collect { s ->
                container.localContextStagingManager.configureLimits(
                    autoRetrieve = s.localContextAutoRetrieve,
                    maxDocuments = s.localContextMaxDocs,
                    maxTokenBudget = s.localContextTokenBudget
                )
                refreshContextMate()
            }
        }
    }

    fun refreshContextMate() {
        viewModelScope.launch {
            val convId = _activeConversationId.value ?: -1L
            val s = settings.value
            val activeAgent = container.agentProfileStore.getActiveAgent()
            val activeProv = savedProviders.value.firstOrNull { it.id == activeAgent.preferredProviderId }
                ?: savedProviders.value.firstOrNull { it.id == activeProviderId.value }
            val effectiveModel = activeAgent.preferredModelId.ifBlank {
                activeProv?.selectedModelId.orEmpty().ifBlank { s.modelId }
            }
            if (!s.contextMateEnabled || effectiveModel.isBlank()) {
                _contextMateBundle.value = ContextMateBundle(
                    modelId = effectiveModel,
                    requestedChatLimit = s.contextMateChatCount,
                    matchedChats = emptyList(),
                    formattedContextBlock = ""
                )
            } else {
                _contextMateBundle.value = container.contextMateManager.buildContextForModel(
                    currentConversationId = convId,
                    modelId = effectiveModel,
                    minChatCount = s.contextMateChatCount
                )
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun postMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun selectConversation(id: Long) {
        _activeConversationId.value = id
    }

    fun createNewConversation() {
        viewModelScope.launch {
            val id = container.conversationManager.createConversation()
            _activeConversationId.value = id
        }
    }

    fun deleteConversation(id: Long) {
        viewModelScope.launch {
            container.conversationManager.deleteConversation(id)
            val remaining = container.conversationManager.conversations.first()
            if (_activeConversationId.value == id || _activeConversationId.value == null) {
                _activeConversationId.value = remaining.firstOrNull()?.id
                    ?: container.conversationManager.createConversation()
            }
            _snackbarMessage.value = "Thread deleted."
        }
    }

    fun renameConversation(id: Long, newTitle: String) {
        viewModelScope.launch {
            container.conversationManager.renameConversation(id, newTitle)
            _snackbarMessage.value = "Thread renamed."
        }
    }

    fun togglePinConversation(id: Long, currentlyPinned: Boolean) {
        viewModelScope.launch {
            container.conversationManager.setPinned(id, !currentlyPinned)
        }
    }

    fun clearConversationMessages(id: Long) {
        viewModelScope.launch {
            container.conversationManager.clearMessages(id)
            _snackbarMessage.value = "Cleared thread messages."
        }
    }

    fun exportConversationMarkdown(id: Long) {
        viewModelScope.launch {
            val conv = conversations.value.firstOrNull { it.id == id }
            val msgs = container.conversationManager.getMessagesSnapshot(id)
            if (msgs.isEmpty()) {
                _snackbarMessage.value = "No messages in thread to export."
                return@launch
            }
            val md = buildString {
                appendLine("# ${conv?.title ?: "Agent Thread"}")
                appendLine()
                msgs.forEach { m ->
                    when (m.role) {
                        "USER" -> appendLine("## User\n${m.content}\n")
                        "TOOL" -> appendLine("### Tool: ${m.toolName ?: "tool"}\n```\n${m.content.take(2000)}\n```\n")
                        "SYSTEM" -> appendLine("> System: ${m.content}\n")
                        else -> appendLine("## Assistant\n${m.content}\n")
                    }
                }
            }
            shareText(md)
        }
    }

    fun sendPrompt(prompt: String) {
        viewModelScope.launch {
            val convId = _activeConversationId.value
                ?: container.conversationManager.createConversation().also { _activeConversationId.value = it }
            val attachment = _pendingAttachment.value
            _pendingAttachment.value = null
            val s = settings.value

            if (s.localContextAutoRetrieve && prompt.isNotBlank()) {
                container.localContextStagingManager.prepareContextForPrompt(
                    promptQuery = prompt,
                    autoRetrieveEnabled = true,
                    maxDocuments = s.localContextMaxDocs,
                    maxTokenBudget = s.localContextTokenBudget
                )
            }

            val githubBlock = formatGitHubContextAttachments(_gitHubContextAttachments.value)

            container.agentController.startMission(
                conversationId = convId,
                userPrompt = prompt,
                attachmentUri = attachment?.uri,
                attachmentName = attachment?.name,
                githubContextBlock = githubBlock
            )
        }
    }

    fun scheduleBackgroundMission(prompt: String) {
        viewModelScope.launch {
            if (prompt.isBlank()) return@launch
            val convId = _activeConversationId.value
                ?: container.conversationManager.createConversation().also { _activeConversationId.value = it }
            BackgroundAgentWorker.enqueue(app, convId, prompt.trim())
            _snackbarMessage.value = "Mission scheduled via WorkManager background execution."
        }
    }

    fun stopExecution() {
        container.agentController.stopExecution()
    }

    fun resolveApproval(approved: Boolean) {
        container.agentController.resolveApproval(approved)
    }

    fun submitWebBridgeReply(reply: String) {
        if (reply.isBlank()) return
        container.agentController.submitWebBridgeReply(reply)
    }

    fun runWebBridgeLocalTools() {
        container.agentController.runWebBridgeLocalToolchain()
    }

    fun attachUri(uri: Uri) {
        val name = resolveDisplayName(uri)
        _pendingAttachment.value = PendingAttachment(uri.toString(), name)
        runCatching {
            app.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    fun clearAttachment() {
        _pendingAttachment.value = null
    }

    fun handleIncomingShare(sharedText: String?, sharedUri: Uri?) {
        if (sharedUri != null) {
            attachUri(sharedUri)
        }
        if (!sharedText.isNullOrBlank()) {
            sendPrompt("Analyze and act on this shared content:\n$sharedText")
        }
        _openChatEvents.tryEmit(Unit)
    }

    private fun resolveDisplayName(uri: Uri): String {
        val cursor = runCatching {
            app.contentResolver.query(uri, null, null, null, null)
        }.getOrNull()
        cursor?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return it.getString(idx)
            }
        }
        return uri.lastPathSegment ?: "document"
    }

    // --- Authentication ---
    fun selectProviderMode(mode: ProviderMode) {
        container.authManager.selectProviderMode(mode)
    }

    fun beginWebAuthentication(portalUrl: String? = null) {
        container.authManager.beginWebAuthentication(portalUrl)
    }

    fun onWebPageLoaded(url: String?, title: String?) {
        container.authManager.updateWebSessionFromEmbeddedBrowser(url, title)
    }

    fun confirmWebSessionConnected(portalUrl: String? = null) {
        container.authManager.markWebSessionConfirmedByUser(portalUrl = portalUrl)
        _snackbarMessage.value = "Embedded Web Session marked active."
    }

    fun expireWebSessionForTestOrReauth() {
        container.authManager.expireSessionForReauth()
    }

    fun saveApiFallback(apiKey: String, baseUrl: String, modelId: String, isCustom: Boolean) {
        saveQuickConnectEndpoint(
            apiKey = apiKey,
            baseUrl = baseUrl,
            modelId = modelId,
            saveAsNew = false
        )
    }

    fun saveQuickConnectEndpoint(
        apiKey: String,
        baseUrl: String,
        modelId: String,
        saveAsNew: Boolean
    ) {
        val cleanBase = OpenAiCompatibleModelProvider.normalizeBaseUrl(baseUrl)
        val activeId = container.providerRegistryStore.activeProviderId.value
        val activeProfile = savedProviders.value.firstOrNull { it.id == activeId }
        val sameEndpoint = activeProfile != null &&
            activeProfile.baseUrl.equals(cleanBase, ignoreCase = true)
        val targetExistingId = if (saveAsNew || !sameEndpoint) null else activeId
        saveProviderProfile(
            existingId = targetExistingId,
            name = "",
            baseUrl = baseUrl,
            apiKey = apiKey,
            selectedModelId = modelId,
            customModelIds = emptyList(),
            verifyConnection = true,
            setActive = true
        )
    }

    fun saveProviderProfile(
        existingId: String?,
        name: String,
        baseUrl: String,
        apiKey: String,
        selectedModelId: String,
        customModelIds: List<String>,
        verifyConnection: Boolean = true,
        setActive: Boolean = true
    ) {
        viewModelScope.launch {
            val cleanBase = OpenAiCompatibleModelProvider.normalizeBaseUrl(baseUrl)
            val cleanModel = selectedModelId.trim().ifEmpty { settings.value.modelId.trim() }
            if (!OpenAiCompatibleModelProvider.isEndpointUrlPermitted(cleanBase)) {
                _snackbarMessage.value = "Use an HTTPS URL (or a local/LAN http:// endpoint for FreeLLMAPI)."
                return@launch
            }
            if (cleanModel.isEmpty() && customModelIds.isEmpty()) {
                _snackbarMessage.value = "Please enter at least one Model ID."
                return@launch
            }

            val isLocal = OpenAiCompatibleModelProvider.isLocalEndpointUrl(cleanBase)
            val existingKey = existingId?.let { container.providerRegistryStore.getProviderKey(it) }
                ?: container.authManager.getApiKeyForModelTransport()
            val effectiveKey = apiKey.trim()
                .ifBlank { existingKey.orEmpty() }
                .ifBlank { if (isLocal) OpenAiCompatibleModelProvider.LOCAL_DEFAULT_TOKEN else "" }

            if (effectiveKey.isBlank()) {
                _snackbarMessage.value = "API key cannot be empty."
                return@launch
            }

            if (verifyConnection) {
                val res = container.authManager.verifyAndFetchModels(effectiveKey, cleanBase)
                if (res.isSuccess) {
                    val (savedBase, discovered) = res.getOrThrow()
                    val mergedModels = (customModelIds + discovered).distinct()
                    val resolvedModel = cleanModel.ifBlank { mergedModels.firstOrNull().orEmpty() }
                    val saved = container.providerRegistryStore.saveOrUpdateProvider(
                        existingId = existingId,
                        name = name,
                        baseUrl = savedBase,
                        apiKey = effectiveKey,
                        selectedModelId = resolvedModel,
                        modelIds = mergedModels,
                        verifiedNow = true,
                        setActive = setActive
                    )
                    if (setActive) {
                        container.settingsStore.setModelConfig(
                            modelId = saved.selectedModelId,
                            customBaseUrl = saved.baseUrl
                        )
                    }
                    val countNote = if (discovered.isNotEmpty()) " · ${discovered.size} models discovered" else ""
                    _snackbarMessage.value = "Saved & connected ${saved.name} (${saved.selectedModelId})$countNote."
                } else {
                    _snackbarMessage.value = res.exceptionOrNull()?.message ?: "Authentication failed."
                }
            } else {
                val saved = container.providerRegistryStore.saveOrUpdateProvider(
                    existingId = existingId,
                    name = name,
                    baseUrl = cleanBase,
                    apiKey = effectiveKey,
                    selectedModelId = cleanModel,
                    modelIds = customModelIds,
                    verifiedNow = false,
                    setActive = setActive
                )
                if (setActive) {
                    container.authManager.activateProviderCredential(effectiveKey, saved.baseUrl)
                    container.settingsStore.setModelConfig(
                        modelId = saved.selectedModelId,
                        customBaseUrl = saved.baseUrl
                    )
                }
                _snackbarMessage.value = "Updated ${saved.name}."
            }
        }
    }

    fun activateSavedProvider(providerId: String) {
        viewModelScope.launch {
            val profile = container.providerRegistryStore.setActiveProvider(providerId) ?: return@launch
            val key = container.providerRegistryStore.getProviderKey(providerId)
            container.authManager.activateProviderCredential(key, profile.baseUrl)
            container.settingsStore.setModelConfig(
                modelId = profile.selectedModelId.ifBlank { settings.value.modelId },
                customBaseUrl = profile.baseUrl
            )
            _snackbarMessage.value = "Switched to ${profile.name} (${profile.selectedModelId})."
        }
    }

    fun deleteSavedProvider(providerId: String) {
        viewModelScope.launch {
            val wasActive = container.providerRegistryStore.activeProviderId.value == providerId
            val nextActive = container.providerRegistryStore.deleteProvider(providerId)
            if (wasActive && nextActive != null) {
                val key = container.providerRegistryStore.getProviderKey(nextActive.id)
                container.authManager.activateProviderCredential(key, nextActive.baseUrl)
                container.settingsStore.setModelConfig(
                    modelId = nextActive.selectedModelId,
                    customBaseUrl = nextActive.baseUrl
                )
            } else if (nextActive == null) {
                container.authManager.logoutAll()
            }
            _snackbarMessage.value = "Removed provider."
        }
    }

    fun fetchModelsForProvider(providerId: String? = container.providerRegistryStore.activeProviderId.value) {
        viewModelScope.launch {
            if (_isFetchingModels.value) return@launch
            val profile = providerId?.let { id -> savedProviders.value.firstOrNull { it.id == id } }
            val baseUrl = profile?.baseUrl ?: settings.value.customBaseUrl.ifBlank { getSavedApiBaseUrl() }
            val isLocal = OpenAiCompatibleModelProvider.isLocalEndpointUrl(baseUrl)
            val apiKey = profile?.id?.let { container.providerRegistryStore.getProviderKey(it) }
                ?: container.authManager.getApiKeyForModelTransport().orEmpty()

            if (baseUrl.isBlank() || (apiKey.isBlank() && !isLocal)) {
                _snackbarMessage.value = "Configure a Base URL and API Key first."
                return@launch
            }
            _isFetchingModels.value = true
            val res = OpenAiCompatibleModelProvider.fetchAvailableModels(
                baseUrl = baseUrl,
                apiKey = apiKey,
                timeoutSeconds = settings.value.timeoutSeconds.toLong()
            )
            _isFetchingModels.value = false
            res.onSuccess { models ->
                if (models.isEmpty()) {
                    _snackbarMessage.value = "Endpoint returned an empty /models list; you can add custom Model IDs manually."
                } else {
                    if (profile != null) {
                        container.providerRegistryStore.updateProviderModels(profile.id, models)
                    }
                    _snackbarMessage.value = "Loaded ${models.size} model IDs."
                }
            }.onFailure { err ->
                _snackbarMessage.value = "Could not fetch /models: ${err.message}"
            }
        }
    }

    fun selectModelIdForProvider(providerId: String?, modelId: String, alsoClearAgentOverride: Boolean = true) {
        viewModelScope.launch {
            val clean = modelId.trim()
            if (clean.isEmpty()) return@launch
            val targetId = providerId ?: container.providerRegistryStore.activeProviderId.value
            val updated = targetId?.let {
                container.providerRegistryStore.addCustomModelId(it, clean, selectImmediately = true)
            }
            val isActive = updated == null || updated.id == container.providerRegistryStore.activeProviderId.value
            if (isActive) {
                val baseUrl = updated?.baseUrl ?: settings.value.customBaseUrl.ifBlank { getSavedApiBaseUrl() }
                container.settingsStore.setModelConfig(clean, baseUrl)
            }
            if (alsoClearAgentOverride) {
                val currentAgent = container.agentProfileStore.getActiveAgent()
                if (currentAgent.preferredModelId.isNotBlank()) {
                    container.agentProfileStore.saveOrUpdateAgent(
                        existingId = currentAgent.id,
                        name = currentAgent.name,
                        handle = currentAgent.handle,
                        description = currentAgent.description,
                        systemPrompt = currentAgent.systemPrompt,
                        preferredModelId = "",
                        allowedTools = currentAgent.allowedTools,
                        disableAllTools = currentAgent.disableAllTools,
                        activate = true,
                        preferredProviderId = currentAgent.preferredProviderId
                    )
                }
            }
            _snackbarMessage.value = "Active model set to $clean."
        }
    }

    fun removeModelIdFromProvider(providerId: String, modelId: String) {
        viewModelScope.launch {
            val updated = container.providerRegistryStore.removeModelId(providerId, modelId)
            if (updated != null && updated.id == container.providerRegistryStore.activeProviderId.value && updated.selectedModelId.isNotBlank()) {
                container.settingsStore.setModelConfig(updated.selectedModelId, updated.baseUrl)
            }
        }
    }

    fun hasKeyForProvider(providerId: String): Boolean = container.providerRegistryStore.hasProviderKey(providerId)

    // --- Token Usage & Swarm Mode ---
    fun resetTokenUsage() {
        container.tokenUsageStore.reset()
        _snackbarMessage.value = "Token usage counters reset."
    }

    fun setSwarmEnabled(enabled: Boolean) {
        container.swarmConfigStore.setEnabled(enabled)
        _snackbarMessage.value = if (enabled) {
            "Swarm Mode enabled (${swarmConfig.value.members.size} agents)."
        } else {
            "Swarm Mode disabled."
        }
    }

    fun setSwarmCritiqueRounds(rounds: Int) {
        container.swarmConfigStore.setMaxCritiqueRounds(rounds)
    }

    fun setSwarmAgentCount(count: Int) {
        val pool = agentProfiles.value.filter { it.isInstalled }.map { it.id }
        container.swarmConfigStore.setTargetMemberCount(count, pool)
    }

    fun addSwarmMember(
        agentId: String,
        providerId: String,
        modelIdOverride: String,
        roleNote: String
    ) {
        container.swarmConfigStore.addMember(agentId, providerId, modelIdOverride, roleNote)
    }

    fun updateSwarmMember(
        slotId: String,
        agentId: String,
        providerId: String,
        modelIdOverride: String,
        roleNote: String
    ) {
        container.swarmConfigStore.updateMember(slotId, agentId, providerId, modelIdOverride, roleNote)
    }

    fun removeSwarmMember(slotId: String) {
        container.swarmConfigStore.removeMember(slotId)
    }

    fun resetSwarmDefaults() {
        container.swarmConfigStore.resetDefaults()
    }

    // --- OpenCode-Style Agents ---
    fun selectAgent(agentId: String) {
        val selected = container.agentProfileStore.selectAgent(agentId) ?: return
        _snackbarMessage.value = "Active agent: ${selected.name} (${selected.handle})"
    }

    fun installCatalogAgent(agentId: String, activate: Boolean = true) {
        val installed = container.agentProfileStore.installCatalogAgent(agentId, activate) ?: return
        _snackbarMessage.value = "Installed ${installed.name} (${installed.handle})."
    }

    fun saveOrUpdateAgent(
        existingId: String?,
        name: String,
        handle: String,
        description: String,
        systemPrompt: String,
        preferredModelId: String,
        allowedTools: List<String>,
        disableAllTools: Boolean,
        activate: Boolean = true,
        preferredProviderId: String = ""
    ) {
        val saved = container.agentProfileStore.saveOrUpdateAgent(
            existingId = existingId,
            name = name,
            handle = handle,
            description = description,
            systemPrompt = systemPrompt,
            preferredModelId = preferredModelId,
            allowedTools = allowedTools,
            disableAllTools = disableAllTools,
            activate = activate,
            preferredProviderId = preferredProviderId
        )
        _snackbarMessage.value = "Saved agent ${saved.name} (${saved.handle})."
    }

    fun installAgentFromSpec(rawSpec: String): Boolean {
        val res = container.agentProfileStore.installFromSpecText(rawSpec)
        return res.fold(
            onSuccess = { profile ->
                _snackbarMessage.value = "Installed agent ${profile.name} (${profile.handle})."
                true
            },
            onFailure = { err ->
                _snackbarMessage.value = "Agent import failed: ${err.message}"
                false
            }
        )
    }

    fun uninstallAgent(agentId: String) {
        container.agentProfileStore.uninstallOrDeleteAgent(agentId)
        _snackbarMessage.value = "Removed agent."
    }

    fun getSavedApiBaseUrl(): String = container.authManager.getSavedApiBaseUrl()
    fun getSavedWebPortalUrl(): String = container.authManager.getSavedWebPortalUrl()
    fun hasApiFallback(): Boolean = container.authManager.hasApiFallbackConfigured()

    fun logoutAll() {
        container.authManager.logoutAll()
        container.providerRegistryStore.clearAll()
        _snackbarMessage.value = "Logged out and cleared WebView cookies & Keystore credentials."
    }

    // --- Memory ---
    fun addMemory(layer: String, key: String, content: String, category: String) {
        viewModelScope.launch {
            if (key.isBlank() || content.isBlank()) return@launch
            container.memoryManager.saveMemory(layer, key, content, category.ifBlank { "User Note" }, true)
            _snackbarMessage.value = "Saved to ${if (layer == MemoryLayer.LONG_TERM) "Long-Term" else "Task"} Memory."
        }
    }

    fun updateMemory(entry: MemoryEntryEntity) {
        viewModelScope.launch {
            container.memoryManager.updateMemory(entry)
            _snackbarMessage.value = "Memory updated."
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch {
            container.memoryManager.deleteMemory(id)
        }
    }

    fun clearMemoryLayer(layer: String) {
        viewModelScope.launch {
            container.memoryManager.clearLayer(layer)
        }
    }

    // --- Files & Sandbox ---
    fun refreshWorkspaceFiles() {
        _workspaceFiles.value = container.fileManager.listAllFiles()
    }

    fun openWorkspaceFilePreview(fileInfo: WorkspaceFileInfo) {
        viewModelScope.launch {
            val file = File(fileInfo.absolutePath)
            if (!file.exists()) return@launch
            if (fileInfo.extension == "html") {
                _htmlPreviewContent.value = fileInfo.name to file.readText(Charsets.UTF_8)
            } else if (fileInfo.extension == "pdf") {
                val summary = runCatching { container.fileManager.analyzePdfFile(file) }
                    .getOrElse { "PDF preview error: ${it.message}" }
                _filePreviewContent.value = fileInfo.name to summary
            } else {
                _filePreviewContent.value = fileInfo.name to file.readText(Charsets.UTF_8).take(15_000)
            }
        }
    }

    fun openHtmlPreviewFromPath(path: String) {
        viewModelScope.launch {
            val file = File(path)
            if (file.exists() && file.extension.equals("html", true)) {
                _htmlPreviewContent.value = file.name to file.readText(Charsets.UTF_8)
            } else if (file.exists()) {
                val content = if (file.extension.equals("pdf", true)) {
                    container.fileManager.analyzePdfFile(file)
                } else {
                    file.readText(Charsets.UTF_8).take(15_000)
                }
                _filePreviewContent.value = file.name to content
            }
        }
    }

    fun closeHtmlPreview() {
        _htmlPreviewContent.value = null
    }

    fun closeFilePreview() {
        _filePreviewContent.value = null
    }

    fun exportFileToSaf(sourcePath: String, destUri: Uri) {
        viewModelScope.launch {
            runCatching {
                container.fileManager.exportWorkspaceFileToUri(sourcePath, destUri)
            }.onSuccess {
                _snackbarMessage.value = "Exported file to selected location."
            }.onFailure {
                _snackbarMessage.value = "Export failed: ${it.message}"
            }
        }
    }

    fun deleteWorkspaceFile(path: String) {
        if (container.fileManager.deleteWorkspaceFile(path)) {
            refreshWorkspaceFiles()
            _snackbarMessage.value = "Deleted file."
        }
    }

    fun shareFile(fileInfo: WorkspaceFileInfo) {
        runCatching {
            val file = File(fileInfo.absolutePath)
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = when (fileInfo.extension) {
                    "pdf" -> "application/pdf"
                    "html" -> "text/html"
                    "zip" -> "application/zip"
                    else -> "text/plain"
                }
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share ${fileInfo.name}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            app.startActivity(chooser)
        }.onFailure {
            _snackbarMessage.value = "Share failed: ${it.message}"
        }
    }

    fun runOcrOnUri(uri: Uri) {
        viewModelScope.launch {
            val name = resolveDisplayName(uri)
            val res = container.ocrHelper.recognizeImageUri(uri)
            res.onSuccess { text ->
                if (text.isBlank()) {
                    _snackbarMessage.value = "OCR detected no readable text in $name."
                } else {
                    _filePreviewContent.value = "OCR · $name" to text
                }
            }.onFailure { err ->
                _snackbarMessage.value = "OCR failed: ${err.message}"
            }
        }
    }

    fun createZipFromFile(fileInfo: WorkspaceFileInfo) {
        viewModelScope.launch {
            val tool = ZipArchiveTool(container.fileManager)
            val res = tool.execute(
                buildJsonObject {
                    put("action", "zip")
                    put("source", fileInfo.relativePath)
                    put("destination", "${fileInfo.name.substringBeforeLast('.')}.zip")
                },
                settings.value
            )
            refreshWorkspaceFiles()
            _snackbarMessage.value = if (res.success) res.output else (res.error ?: "Zip failed.")
        }
    }

    fun runJsSnippetInSandbox(code: String) {
        viewModelScope.launch {
            _jsSandboxOutput.value = "Executing in isolated WebView sandbox..."
            val tool = container.toolRegistry.getTool("run_javascript")
            val result: ToolResult = tool?.execute(
                buildJsonObject { put("code", code) },
                settings.value
            ) ?: ToolResult(false, "", error = "JS tool missing.")
            _jsSandboxOutput.value = if (result.success) result.output else "Error: ${result.error}"
        }
    }

    fun runShellInSandbox(command: String) {
        viewModelScope.launch {
            _shellSandboxOutput.value = "Executing inside Agent Studio sandbox..."
            val tool = container.toolRegistry.getTool("run_shell")
            val result: ToolResult = tool?.execute(
                buildJsonObject { put("command", command) },
                settings.value
            ) ?: ToolResult(false, "", error = "Shell tool missing.")
            _shellSandboxOutput.value = if (result.success) result.output else (result.error ?: "Shell command failed.")
            refreshWorkspaceFiles()
        }
    }

    // --- Clipboard & Share ---
    fun copyToClipboard(label: String, text: String) {
        val cb = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText(label, text))
        _snackbarMessage.value = "Copied to clipboard."
    }

    fun shareText(text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(intent, "Share via Agent Studio").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        app.startActivity(chooser)
    }

    // --- Settings & Permissions ---
    fun setAutonomyLevel(level: AutonomyLevel) {
        viewModelScope.launch { container.settingsStore.setAutonomyLevel(level) }
    }

    fun setModelConfig(modelId: String, baseUrl: String) {
        viewModelScope.launch {
            val cleanBase = com.example.model.OpenAiCompatibleModelProvider.normalizeBaseUrl(baseUrl)
            val cleanModel = modelId.trim()
            if (cleanModel.isEmpty()) {
                _snackbarMessage.value = "Model ID cannot be empty."
                return@launch
            }
            container.settingsStore.setModelConfig(cleanModel, cleanBase)
            container.authManager.syncApiBaseUrlIfConfigured(cleanBase)
            _snackbarMessage.value = "Model configuration updated ($cleanModel)."
        }
    }

    fun setExecutionLimits(retries: Int, timeoutSeconds: Int, maxSteps: Int) {
        viewModelScope.launch {
            container.settingsStore.setExecutionLimits(retries, timeoutSeconds, maxSteps)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { container.settingsStore.setThemeMode(mode) }
    }

    fun setNetworkPolicy(restrict: Boolean, domainsCsv: String) {
        viewModelScope.launch { container.settingsStore.setNetworkPolicy(restrict, domainsCsv) }
    }

    fun setMemoryPreferences(longTerm: Boolean, autoSummarize: Boolean) {
        viewModelScope.launch { container.settingsStore.setMemoryPreferences(longTerm, autoSummarize) }
    }

    fun setContextMatePreferences(enabled: Boolean, chatCount: Int) {
        viewModelScope.launch {
            container.settingsStore.setContextMatePreferences(enabled, chatCount)
            refreshContextMate()
        }
    }

    fun setAccessibilityConsent(consented: Boolean) {
        viewModelScope.launch { container.settingsStore.setAccessibilityConsent(consented) }
    }

    fun setToolEnabled(toolName: String, enabled: Boolean) {
        viewModelScope.launch { container.settingsStore.setToolEnabled(toolName, enabled) }
    }

    fun setRawChatMode(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsStore.setRawChatMode(enabled)
            _snackbarMessage.value = if (enabled) {
                "Raw Chat Mode active (zero prior context & direct replies)."
            } else {
                "Agent Tools Mode active (planning, tools & Swarm enabled)."
            }
        }
    }

    fun setPlanMode(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsStore.setPlanMode(enabled)
            _snackbarMessage.value = if (enabled) {
                "Plan Mode active (read-only investigation & planning)."
            } else {
                "Build Mode active (full agent tools & workflows)."
            }
        }
    }

    fun setContextCompaction(enabled: Boolean) {
        viewModelScope.launch { container.settingsStore.setContextCompaction(enabled) }
    }

    fun clearTodos() {
        TodoStore.clear()
    }

    fun setLocalContextPreferences(autoRetrieve: Boolean, tokenBudget: Int, maxDocs: Int) {
        viewModelScope.launch {
            container.settingsStore.setLocalContextPreferences(autoRetrieve, tokenBudget, maxDocs)
            container.localContextStagingManager.configureLimits(autoRetrieve, maxDocs, tokenBudget)
        }
    }

    fun setSkillsAutoMatch(enabled: Boolean) {
        viewModelScope.launch { container.settingsStore.setSkillsAutoMatch(enabled) }
    }

    fun setGlassAppearance(blurEnabled: Boolean, translucency: Float) {
        viewModelScope.launch { container.settingsStore.setGlassAppearance(blurEnabled, translucency) }
    }

    fun setGitHubDirectAgentAccess(enabled: Boolean) {
        viewModelScope.launch { container.settingsStore.setGitHubDirectAgentAccess(enabled) }
    }

    // --- Local Context System Actions ---
    fun refreshLocalContext() {
        viewModelScope.launch { container.localContextStagingManager.refreshFilesAndIndex() }
    }

    fun prepareLocalContextForDraft(query: String) {
        viewModelScope.launch {
            val s = settings.value
            container.localContextStagingManager.prepareContextForPrompt(
                promptQuery = query,
                autoRetrieveEnabled = true,
                maxDocuments = s.localContextMaxDocs,
                maxTokenBudget = s.localContextTokenBudget
            )
        }
    }

    fun editStagedExcerpt(excerptId: String, newContent: String) {
        container.localContextStagingManager.editExcerptContent(excerptId, newContent)
    }

    fun saveStagedExcerptToDisk(excerptId: String) {
        viewModelScope.launch {
            val ok = container.localContextStagingManager.saveExcerptBackToMarkdown(excerptId)
            _snackbarMessage.value = if (ok) "Saved edits back to Markdown file." else "Could not update Markdown file."
        }
    }

    fun removeStagedExcerpt(excerptId: String) {
        container.localContextStagingManager.removeExcerpt(excerptId)
    }

    fun toggleIncludeStagedExcerpt(excerptId: String) {
        container.localContextStagingManager.toggleIncludeExcerpt(excerptId)
    }

    fun addContextFileToStage(relativePath: String) {
        viewModelScope.launch {
            container.localContextStagingManager.addFileToStage(relativePath)
            _snackbarMessage.value = "Staged $relativePath in Local Context Window."
        }
    }

    fun addContextSectionToStage(section: ContextSection) {
        container.localContextStagingManager.addSectionToStage(section)
    }

    fun searchContextSections(query: String) {
        viewModelScope.launch {
            container.localContextStagingManager.searchAvailableSections(query)
        }
    }

    fun togglePinContextFile(relativePath: String) {
        viewModelScope.launch {
            container.localContextStagingManager.togglePinFile(relativePath)
        }
    }

    suspend fun readContextMarkdown(relativePath: String): String {
        return container.localContextStorage.readFile(relativePath)
    }

    fun saveContextMarkdown(relativePath: String, content: String) {
        viewModelScope.launch {
            container.localContextStorage.saveFile(relativePath, content)
            container.localContextStagingManager.refreshFilesAndIndex()
            _snackbarMessage.value = "Saved $relativePath"
        }
    }

    fun createContextMarkdown(category: ContextCategory, fileName: String, content: String) {
        viewModelScope.launch {
            val entry = container.localContextStorage.createMarkdownFile(category, fileName, content)
            container.localContextStagingManager.refreshFilesAndIndex()
            _snackbarMessage.value = "Created ${entry.relativePath}"
        }
    }

    fun deleteContextMarkdown(relativePath: String) {
        viewModelScope.launch {
            val ok = container.localContextStorage.deleteFile(relativePath)
            container.localContextStagingManager.refreshFilesAndIndex()
            _snackbarMessage.value = if (ok) "Deleted $relativePath" else "Cannot delete INDEX.md"
        }
    }

    fun clearStagedContext() {
        container.localContextStagingManager.clearStagedExcerpts()
    }

    // --- Modular Skills Actions ---
    fun refreshSkills() {
        viewModelScope.launch { container.skillManager.refreshIndex() }
    }

    fun toggleSkillEnabled(skillId: String, enabled: Boolean) {
        viewModelScope.launch { container.skillManager.setSkillEnabled(skillId, enabled) }
    }

    fun toggleManuallyArmedSkill(skillId: String) {
        container.skillManager.toggleManuallyArmedSkill(skillId)
    }

    fun saveSkillMarkdown(skillIdOrFolder: String, markdown: String) {
        viewModelScope.launch {
            val saved = container.skillManager.saveSkillMarkdown(skillIdOrFolder, markdown)
            _snackbarMessage.value = "Saved skill ${saved.name}"
        }
    }

    fun createCustomSkill(
        slug: String,
        name: String,
        description: String,
        triggersCsv: String,
        instructions: String
    ) {
        viewModelScope.launch {
            val created = container.skillManager.createCustomSkill(slug, name, description, triggersCsv, instructions)
            _snackbarMessage.value = "Created custom skill ${created.name}"
        }
    }

    fun deleteCustomSkill(skillId: String) {
        viewModelScope.launch {
            val ok = container.skillManager.deleteCustomSkill(skillId)
            if (ok) _snackbarMessage.value = "Deleted custom skill."
        }
    }

    fun importSkillUri(uri: Uri) {
        viewModelScope.launch {
            container.skillManager.importSkillFromUri(uri)
                .onSuccess { _snackbarMessage.value = "Imported skill ${it.name}" }
                .onFailure { _snackbarMessage.value = "Import failed: ${it.message}" }
        }
    }

    fun exportSkillUri(skillId: String, destUri: Uri) {
        viewModelScope.launch {
            container.skillManager.exportSkillToUri(skillId, destUri)
                .onSuccess { _snackbarMessage.value = "Exported SKILL.md" }
                .onFailure { _snackbarMessage.value = "Export failed: ${it.message}" }
        }
    }

    // --- Native GitHub Integration Actions ---
    fun signInGitHubPat(token: String) {
        viewModelScope.launch {
            _gitHubIsLoading.value = true
            val res = container.gitHubAuthManager.signInWithToken(token)
            _gitHubIsLoading.value = false
            res.onSuccess { auth ->
                _snackbarMessage.value = "Connected GitHub as @${auth.login}"
                loadGitHubRepos()
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "GitHub sign-in failed."
            }
        }
    }

    fun startGitHubDeviceFlow(clientId: String, requestWriteScope: Boolean) {
        viewModelScope.launch {
            _gitHubIsLoading.value = true
            val res = container.gitHubAuthManager.startOAuthDeviceFlow(clientId, requestWriteScope)
            _gitHubIsLoading.value = false
            res.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not start Device Flow."
            }
        }
    }

    fun pollGitHubDeviceFlow() {
        val pending = gitHubAuthState.value as? GitHubAuthState.DeviceFlowPending ?: return
        viewModelScope.launch {
            _gitHubIsLoading.value = true
            val res = container.gitHubAuthManager.pollOAuthDeviceToken(pending)
            _gitHubIsLoading.value = false
            res.onSuccess { auth ->
                _snackbarMessage.value = "Connected GitHub as @${auth.login}"
                loadGitHubRepos()
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Waiting for authorization in browser..."
            }
        }
    }

    fun signOutGitHub() {
        container.gitHubAuthManager.signOut()
        _gitHubRepos.value = emptyList()
        _gitHubSelectedRepo.value = null
        _gitHubBranches.value = emptyList()
        _gitHubEntries.value = emptyList()
        _gitHubFileContent.value = null
        _gitHubReadme.value = null
        _gitHubCommits.value = emptyList()
        _gitHubIssues.value = emptyList()
        _gitHubPullRequests.value = emptyList()
        _gitHubCodeSearchHits.value = emptyList()
        _gitHubContextAttachments.value = emptyList()
        _snackbarMessage.value = "Disconnected GitHub account."
    }

    fun loadGitHubRepos() {
        viewModelScope.launch {
            _gitHubIsLoading.value = true
            container.gitHubApiClient.listUserRepositories()
                .onSuccess { _gitHubRepos.value = it }
                .onFailure { _snackbarMessage.value = it.message ?: "Failed to load repositories." }
            _gitHubIsLoading.value = false
        }
    }

    fun searchGitHubRepos(query: String) {
        if (query.isBlank()) {
            loadGitHubRepos()
            return
        }
        viewModelScope.launch {
            _gitHubIsLoading.value = true
            container.gitHubApiClient.searchRepositories(query)
                .onSuccess { _gitHubRepos.value = it }
                .onFailure { _snackbarMessage.value = it.message ?: "Repository search failed." }
            _gitHubIsLoading.value = false
        }
    }

    fun clearSelectedGitHubRepo() {
        _gitHubSelectedRepo.value = null
        _gitHubFileContent.value = null
        _gitHubCodeSearchHits.value = emptyList()
    }

    fun selectGitHubRepo(repo: GitHubRepo) {
        _gitHubSelectedRepo.value = repo
        _gitHubSelectedBranch.value = repo.defaultBranch
        _gitHubCurrentPath.value = ""
        _gitHubFileContent.value = null
        _gitHubCodeSearchHits.value = emptyList()
        refreshGitHubRepoDetails(repo.owner, repo.name, repo.defaultBranch)
    }

    fun selectGitHubBranch(branchName: String) {
        val repo = _gitHubSelectedRepo.value ?: return
        _gitHubSelectedBranch.value = branchName
        _gitHubCurrentPath.value = ""
        _gitHubFileContent.value = null
        refreshGitHubRepoDetails(repo.owner, repo.name, branchName)
    }

    private fun refreshGitHubRepoDetails(owner: String, repoName: String, branch: String) {
        viewModelScope.launch {
            _gitHubIsLoading.value = true
            container.gitHubApiClient.listBranches(owner, repoName)
                .onSuccess { _gitHubBranches.value = it }
            container.gitHubApiClient.listDirectory(owner, repoName, _gitHubCurrentPath.value, branch)
                .onSuccess { _gitHubEntries.value = it }
                .onFailure { _snackbarMessage.value = it.message }
            container.gitHubApiClient.fetchReadme(owner, repoName, branch)
                .onSuccess { _gitHubReadme.value = it }
                .onFailure { _gitHubReadme.value = null }
            container.gitHubApiClient.listCommits(owner, repoName, branch)
                .onSuccess { _gitHubCommits.value = it }
            container.gitHubApiClient.listIssues(owner, repoName)
                .onSuccess { _gitHubIssues.value = it }
            container.gitHubApiClient.listPullRequests(owner, repoName)
                .onSuccess { _gitHubPullRequests.value = it }
            _gitHubIsLoading.value = false
        }
    }

    fun navigateGitHubPath(path: String) {
        val repo = _gitHubSelectedRepo.value ?: return
        _gitHubCurrentPath.value = path
        _gitHubFileContent.value = null
        viewModelScope.launch {
            _gitHubIsLoading.value = true
            container.gitHubApiClient.listDirectory(repo.owner, repo.name, path, _gitHubSelectedBranch.value)
                .onSuccess { _gitHubEntries.value = it }
                .onFailure { _snackbarMessage.value = it.message }
            _gitHubIsLoading.value = false
        }
    }

    fun navigateGitHubUp() {
        val current = _gitHubCurrentPath.value.trim('/')
        if (current.isEmpty()) return
        val parent = current.substringBeforeLast('/', missingDelimiterValue = "")
        navigateGitHubPath(parent)
    }

    fun openGitHubFile(path: String) {
        val repo = _gitHubSelectedRepo.value ?: return
        viewModelScope.launch {
            _gitHubIsLoading.value = true
            container.gitHubApiClient.readFile(repo.owner, repo.name, path, _gitHubSelectedBranch.value)
                .onSuccess { _gitHubFileContent.value = it }
                .onFailure { _snackbarMessage.value = it.message ?: "Could not read file." }
            _gitHubIsLoading.value = false
        }
    }

    fun closeGitHubFile() {
        _gitHubFileContent.value = null
    }

    fun searchGitHubCode(query: String) {
        val repo = _gitHubSelectedRepo.value ?: return
        if (query.isBlank()) {
            _gitHubCodeSearchHits.value = emptyList()
            return
        }
        viewModelScope.launch {
            _gitHubIsLoading.value = true
            container.gitHubApiClient.searchCodeInRepo(repo.owner, repo.name, query)
                .onSuccess { _gitHubCodeSearchHits.value = it }
                .onFailure { _snackbarMessage.value = it.message ?: "Code search failed." }
            _gitHubIsLoading.value = false
        }
    }

    fun attachGitHubFileToChat(file: GitHubFileContent) {
        val repo = _gitHubSelectedRepo.value ?: return
        val item = GitHubContextAttachment(
            repoFullName = repo.fullName,
            branch = file.branch,
            path = file.path,
            contentSnippet = file.content.take(5000)
        )
        val current = _gitHubContextAttachments.value.toMutableList()
        val idx = current.indexOfFirst { it.repoFullName == item.repoFullName && it.path == item.path }
        if (idx >= 0) {
            current[idx] = item
        } else {
            current.add(item)
        }
        _gitHubContextAttachments.value = current
        _snackbarMessage.value = "Added ${file.path} to Agent Context (${current.size} selected)."
    }

    fun toggleGitHubFileInContext(path: String) {
        val repo = _gitHubSelectedRepo.value ?: return
        val branch = _gitHubSelectedBranch.value
        val existing = _gitHubContextAttachments.value
        val alreadySelected = existing.any {
            it.repoFullName == repo.fullName && it.path == path
        }
        if (alreadySelected) {
            _gitHubContextAttachments.value = existing.filterNot {
                it.repoFullName == repo.fullName && it.path == path
            }
            return
        }
        viewModelScope.launch {
            _gitHubIsLoading.value = true
            container.gitHubApiClient.readFile(repo.owner, repo.name, path, branch)
                .onSuccess { file ->
                    val item = GitHubContextAttachment(
                        repoFullName = repo.fullName,
                        branch = file.branch,
                        path = file.path,
                        contentSnippet = file.content.take(5000)
                    )
                    val updated = _gitHubContextAttachments.value.toMutableList().apply {
                        removeAll { it.repoFullName == item.repoFullName && it.path == item.path }
                        add(item)
                    }
                    _gitHubContextAttachments.value = updated
                    _snackbarMessage.value = "Selected ${file.path} (${updated.size} in context)."
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Could not fetch $path for context."
                }
            _gitHubIsLoading.value = false
        }
    }

    fun removeGitHubContextFile(repoFullName: String, path: String) {
        _gitHubContextAttachments.value = _gitHubContextAttachments.value.filterNot {
            it.repoFullName == repoFullName && it.path == path
        }
    }

    fun clearGitHubAttachment() {
        _gitHubContextAttachments.value = emptyList()
    }

    fun openChatWithGitHubContext() {
        _openChatEvents.tryEmit(Unit)
    }

    fun pullSelectedGitHubRepoToWorkspace() {
        val repo = _gitHubSelectedRepo.value ?: return
        val branch = _gitHubSelectedBranch.value
        val subpath = _gitHubCurrentPath.value.trim('/')
        viewModelScope.launch {
            _gitHubIsLoading.value = true
            val pullTool = container.toolRegistry.getTool("github_pull_repo")
            val res = pullTool?.execute(
                buildJsonObject {
                    put("repository", repo.fullName)
                    put("branch", branch)
                    if (subpath.isNotBlank()) put("subpath", subpath)
                    put("max_files", 30)
                },
                settings.value
            )
            _gitHubIsLoading.value = false
            refreshWorkspaceFiles()
            _snackbarMessage.value = if (res?.success == true) {
                "Pulled ${repo.name} ($branch) into Agent Studio/github/"
            } else {
                res?.error ?: "Could not pull repository."
            }
        }
    }

    fun requestGitHubWriteConfirmation(action: PendingGitHubWriteAction) {
        _pendingGitHubWrite.value = action
    }

    fun dismissPendingGitHubWrite() {
        _pendingGitHubWrite.value = null
    }

    fun confirmPendingGitHubWrite() {
        val action = _pendingGitHubWrite.value ?: return
        _pendingGitHubWrite.value = null
        viewModelScope.launch {
            _gitHubIsLoading.value = true
            val result = when (action) {
                is PendingGitHubWriteAction.CommitFile -> container.gitHubApiClient.commitFile(action)
                is PendingGitHubWriteAction.CreateBranch -> container.gitHubApiClient.createBranch(action)
                is PendingGitHubWriteAction.CreatePullRequest -> container.gitHubApiClient.createPullRequest(action)
            }
            _gitHubIsLoading.value = false
            result.onSuccess { summary ->
                _snackbarMessage.value = summary
                _gitHubSelectedRepo.value?.let { repo ->
                    val targetBranch = if (action is PendingGitHubWriteAction.CreateBranch) {
                        action.newBranchName.trim().removePrefix("refs/heads/")
                    } else {
                        _gitHubSelectedBranch.value
                    }
                    _gitHubSelectedBranch.value = targetBranch
                    refreshGitHubRepoDetails(repo.owner, repo.name, targetBranch)
                    if (action is PendingGitHubWriteAction.CommitFile) {
                        openGitHubFile(action.path)
                    }
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "GitHub write operation failed."
            }
        }
    }

    fun hasObscuraToken(): Boolean = container.obscuraFetchEngine.hasStoredToken()

    fun setObscuraConfig(
        mode: ObscuraMode,
        endpointUrl: String,
        token: String?,
        stealthEnabled: Boolean,
        blockTrackers: Boolean
    ) {
        viewModelScope.launch {
            if (!token.isNullOrBlank()) {
                container.obscuraFetchEngine.saveToken(token)
            }
            container.settingsStore.setObscuraSettings(
                mode = mode,
                endpointUrl = endpointUrl,
                stealthEnabled = stealthEnabled,
                blockTrackers = blockTrackers
            )
            _snackbarMessage.value = "Updated Obscura engine (${mode.label})."
        }
    }

    fun testObscuraFetch(url: String) {
        val target = url.trim().ifBlank { "https://example.com" }
        viewModelScope.launch {
            _isTestingObscura.value = true
            _obscuraTestOutput.value = null
            val res = container.obscuraFetchEngine.fetch(
                rawUrl = target,
                settings = settings.value,
                outputFormat = "markdown"
            )
            _isTestingObscura.value = false
            _obscuraTestOutput.value = if (res.success) {
                "[${res.engineUsed} · ${res.elapsedMs}ms]\nTitle: ${res.title}\n\n${res.content.take(450)}"
            } else {
                "Error: ${res.error}"
            }
        }
    }

    fun clearObscuraTestOutput() {
        _obscuraTestOutput.value = null
    }

    fun hasMcpServerToken(serverId: String): Boolean = container.mcpManager.hasServerToken(serverId)

    fun saveAndSyncMcpServer(
        existingId: String?,
        name: String,
        url: String,
        transport: McpTransport,
        authHeaderName: String,
        authToken: String?,
        enabled: Boolean
    ) {
        viewModelScope.launch {
            val saved = container.mcpManager.saveOrUpdateServer(
                existingId = existingId,
                name = name,
                url = url,
                transport = transport,
                authHeaderName = authHeaderName,
                authToken = authToken,
                enabled = enabled
            )
            _isSyncingMcp.value = true
            val sync = container.mcpManager.syncServer(saved.id, settings.value.timeoutSeconds)
            _isSyncingMcp.value = false
            _snackbarMessage.value = if (sync.success) {
                "Synced MCP '${saved.name}' (${sync.tools.size} tools, ${sync.resources.size} resources)."
            } else {
                "Saved '${saved.name}', sync note: ${sync.error ?: "Failed"}"
            }
        }
    }

    fun syncMcpServer(serverId: String) {
        viewModelScope.launch {
            _isSyncingMcp.value = true
            val sync = container.mcpManager.syncServer(serverId, settings.value.timeoutSeconds)
            _isSyncingMcp.value = false
            _snackbarMessage.value = if (sync.success) {
                "Synced ${sync.tools.size} MCP tools (${sync.resources.size} resources)."
            } else {
                "MCP sync failed: ${sync.error ?: "Connection error"}"
            }
        }
    }

    fun toggleMcpServer(serverId: String, enabled: Boolean) {
        container.mcpManager.setServerEnabled(serverId, enabled)
    }

    fun deleteMcpServer(serverId: String) {
        container.mcpManager.deleteServer(serverId)
        _snackbarMessage.value = "Removed MCP server."
    }

    fun hasNotificationPermission(): Boolean = container.permissionManager.hasNotificationPermission()
    fun hasRecordAudioPermission(): Boolean = container.permissionManager.hasRecordAudioPermission()
    fun isAccessibilityServiceConnected(): Boolean = container.permissionManager.isAccessibilityServiceEnabled()

    fun clearAllLocalData() {
        viewModelScope.launch {
            container.conversationManager.clearAllHistory()
            container.memoryManager.clearAllMemories()
            _activeConversationId.value = container.conversationManager.createConversation()
            _snackbarMessage.value = "Cleared conversation history, plans, logs, and memory."
        }
    }

    companion object {
        internal fun formatGitHubContextAttachments(
            attachments: List<GitHubContextAttachment>,
            maxTotalChars: Int = 14_000
        ): String {
            if (attachments.isEmpty()) return ""
            var remaining = maxTotalChars
            return buildString {
                for (gh in attachments) {
                    if (remaining <= 120) break
                    val header = "### Attached GitHub Context (${gh.repoFullName} @ ${gh.branch} : ${gh.path})"
                    val allowedSnippet = (remaining - header.length - 12).coerceAtLeast(100)
                    val snippet = gh.contentSnippet.take(allowedSnippet)
                    appendLine(header)
                    appendLine("```")
                    appendLine(snippet)
                    appendLine("```")
                    appendLine()
                    remaining -= (header.length + snippet.length + 12)
                }
            }.trimEnd()
        }
    }
}
