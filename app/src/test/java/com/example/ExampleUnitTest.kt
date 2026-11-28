package com.example

import com.example.model.WebBridgeProvider
import com.example.permissions.ToolRiskLevel
import com.example.settings.AgentSettings
import com.example.tools.AgentTool
import com.example.tools.ToolDefinition
import com.example.tools.ToolParameter
import com.example.tools.ToolRegistry
import com.example.tools.ToolResult
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun parseEmbeddedToolCalls_extractsJsonCodeFence() {
        val reply = """
            Let me search for that.
            ```json
            {"tool": "web_search", "arguments": {"query": "quantum computing 2026", "max_results": 5}}
            ```
        """.trimIndent()
        val calls = WebBridgeProvider.parseEmbeddedToolCalls(reply)
        assertEquals(1, calls.size)
        assertEquals("web_search", calls.first().toolName)
        assertTrue(calls.first().argumentsJson.contains("quantum computing 2026"))
    }

    @Test
    fun toolRegistry_validatesRequiredArgumentsAndRejectsUnknownTools() {
        val dummyTool = object : AgentTool {
            override val definition = ToolDefinition(
                name = "sample_tool",
                category = "Test",
                description = "Sample",
                riskLevel = ToolRiskLevel.SAFE,
                parameters = listOf(ToolParameter("query", "string", "Search term", required = true))
            )
            override suspend fun execute(args: JsonObject, settings: AgentSettings) = ToolResult(true, "ok")
        }
        val registry = ToolRegistry(listOf(dummyTool))
        assertTrue(registry.validateArguments("unknown_tool", "{}").isFailure)
        assertTrue(registry.validateArguments("sample_tool", "{}").isFailure)
        assertTrue(registry.validateArguments("sample_tool", """{"query":"hello"}""").isSuccess)
    }

    @Test
    fun openAiCompatible_normalizesFasfasAndFullEndpointUrls() {
        assertEquals(
            "https://api.fasfas.ai/v1",
            com.example.model.OpenAiCompatibleModelProvider.normalizeBaseUrl("https://api.fasfas.ai/v1/")
        )
        assertEquals(
            "https://api.fasfas.ai/v1",
            com.example.model.OpenAiCompatibleModelProvider.normalizeBaseUrl("https://api.fasfas.ai")
        )
        assertEquals(
            "https://api.fasfas.ai/v1",
            com.example.model.OpenAiCompatibleModelProvider.normalizeBaseUrl("https://api.fasfas.ai/v1/chat/completions")
        )
        assertEquals(
            "https://api.fasfas.ai/rp/v1",
            com.example.model.OpenAiCompatibleModelProvider.normalizeBaseUrl("https://api.fasfas.ai/rp/v1/")
        )
    }

    @Test
    fun openAiCompatible_parsesNullToolCallsAndObjectArguments() {
        val textBody = """
            {
              "choices": [{
                "message": {
                  "role": "assistant",
                  "content": "Hello from glm-5.3-flash!",
                  "reasoning": "Checked context.",
                  "tool_calls": null
                }
              }]
            }
        """.trimIndent()
        val textResp = com.example.model.OpenAiCompatibleModelProvider.parseResponseBody(textBody)
        assertTrue(textResp is com.example.model.ModelResponse.TextResponse)
        val parsedText = textResp as com.example.model.ModelResponse.TextResponse
        assertEquals("Hello from glm-5.3-flash!", parsedText.content)
        assertEquals("Checked context.", parsedText.reasoningSummary)

        val toolBody = """
            {
              "choices": [{
                "message": {
                  "role": "assistant",
                  "content": null,
                  "tool_calls": [{
                    "id": "call_1",
                    "type": "function",
                    "function": {
                      "name": "web_search",
                      "arguments": {"query": "fasfas api", "max_results": 3}
                    }
                  }]
                }
              }]
            }
        """.trimIndent()
        val toolResp = com.example.model.OpenAiCompatibleModelProvider.parseResponseBody(toolBody)
        assertTrue(toolResp is com.example.model.ModelResponse.ToolCallsResponse)
        val parsedTool = toolResp as com.example.model.ModelResponse.ToolCallsResponse
        assertEquals(1, parsedTool.calls.size)
        assertEquals("web_search", parsedTool.calls.first().toolName)
        assertTrue(parsedTool.calls.first().argumentsJson.contains("fasfas api"))
    }

    @Test
    fun openAiCompatible_parsesModelsListVariants() {
        val openAiJson = """
            {
              "object": "list",
              "data": [
                {"id": "glm-5.3-flash", "object": "model"},
                {"id": "mai-image-2.6", "object": "model"},
                {"id": "glm-5.3-flash", "object": "model"}
              ]
            }
        """.trimIndent()
        assertEquals(
            listOf("glm-5.3-flash", "mai-image-2.6"),
            com.example.model.OpenAiCompatibleModelProvider.parseModelsListBody(openAiJson)
        )

        val arrayJson = """["gpt-4o-mini", "o4-mini"]"""
        assertEquals(
            listOf("gpt-4o-mini", "o4-mini"),
            com.example.model.OpenAiCompatibleModelProvider.parseModelsListBody(arrayJson)
        )

        val modelsObjJson = """{"models": [{"name": "custom-coder"}]}"""
        assertEquals(
            listOf("custom-coder"),
            com.example.model.OpenAiCompatibleModelProvider.parseModelsListBody(modelsObjJson)
        )
    }

    @Test
    fun tokenAccounting_parsesApiUsageAndSeparatesInstructionsThinkingAndReplies() {
        val body = """
            {
              "choices": [{
                "message": {
                  "role": "assistant",
                  "content": "Final verified summary.",
                  "reasoning": "Analyzed input step by step."
                }
              }],
              "usage": {
                "prompt_tokens": 120,
                "completion_tokens": 50,
                "completion_tokens_details": {
                  "reasoning_tokens": 30
                }
              }
            }
        """.trimIndent()
        val resp = com.example.model.OpenAiCompatibleModelProvider.parseResponseBody(
            body = body,
            providerId = "prov_fasfas",
            providerName = "Fasfas AI",
            modelId = "glm-5.3-flash",
            systemPrompt = "You are a helpful agent with strict rules.",
            toolsSchemaText = """[{"type":"function"}]""",
            inputMessageTexts = listOf("Summarize report.md")
        ) as com.example.model.ModelResponse.TextResponse

        val usage = resp.tokenUsage!!
        assertTrue(usage.isApiReported)
        assertEquals("prov_fasfas", usage.providerId)
        assertEquals("glm-5.3-flash", usage.modelId)
        assertEquals(120L, usage.totalInputTokens)
        assertEquals(50L, usage.totalOutputTokens)
        assertEquals(30L, usage.outputThinkingTokens)
        assertEquals(20L, usage.outputResponseTokens)
        assertEquals(170L, usage.totalTokens)
    }

    @Test
    fun historyCleaner_stripsReasoningTraceAndDeduplicatesRepeats() {
        val msgs = listOf(
            com.example.database.MessageEntity(conversationId = 1, role = "USER", content = "Check files"),
            com.example.database.MessageEntity(conversationId = 1, role = "USER", content = "Check files"),
            com.example.database.MessageEntity(
                conversationId = 1,
                role = "ASSISTANT",
                content = "> **Reasoning Trace:** internal thought\n\nFound 2 files."
            ),
            com.example.database.MessageEntity(
                conversationId = 1,
                role = "ASSISTANT",
                content = "Found 2 files."
            )
        )
        val cleaned = com.example.agent.AgentController.stripReasoningTracesAndDeduplicate(msgs)
        assertEquals(2, cleaned.size)
        assertEquals("user", cleaned[0].role)
        assertEquals("Check files", cleaned[0].content)
        assertEquals("assistant", cleaned[1].role)
        assertEquals("Found 2 files.", cleaned[1].content)
    }

    @Test
    fun swarmOrchestrator_parsesConvergedFlag() {
        assertTrue(com.example.agent.SwarmOrchestrator.parseConvergedFlag("Looks solid.\nCONVERGED: YES"))
        assertTrue(com.example.agent.SwarmOrchestrator.parseConvergedFlag("EQUALIZED: true"))
        assertTrue(!com.example.agent.SwarmOrchestrator.parseConvergedFlag("Missing edge case.\nCONVERGED: NO"))
    }

    @Test
    fun shellGuardrails_blocksExternalDirectoriesButAllowsUrls() {
        assertTrue(com.example.tools.RunShellTool.checkBlockedCommand("ls /sdcard/Download") != null)
        assertTrue(com.example.tools.RunShellTool.checkBlockedCommand("ls /system/bin") != null)
        assertTrue(com.example.tools.RunShellTool.checkBlockedCommand("cat ../../etc/passwd") != null)
        assertEquals(null, com.example.tools.RunShellTool.checkBlockedCommand("curl https://api.fasfas.ai/v1/models"))
        assertEquals(null, com.example.tools.RunShellTool.checkBlockedCommand("zip out.zip notes/todo.txt"))
    }

    @Test
    fun themeMode_defaultsLegacyDarkToWhiteAndPreservesLightPalettes() {
        assertEquals(com.example.ui.theme.ThemeMode.WHITE, com.example.ui.theme.ThemeMode.fromStored("DARK"))
        assertEquals(com.example.ui.theme.ThemeMode.WHITE, com.example.ui.theme.ThemeMode.fromStored("SYSTEM"))
        assertEquals(com.example.ui.theme.ThemeMode.SAGE, com.example.ui.theme.ThemeMode.fromStored("SAGE"))
        assertEquals(com.example.ui.theme.ThemeMode.LINEN, com.example.ui.theme.ThemeMode.fromStored("LINEN"))
        assertEquals(com.example.ui.theme.ThemeMode.SKY, com.example.ui.theme.ThemeMode.fromStored("SKY"))
        assertEquals(com.example.ui.theme.ThemeMode.LAVENDER, com.example.ui.theme.ThemeMode.fromStored("LAVENDER"))
    }

    @Test
    fun freeLlmApi_normalizesLocalGatewayUrlsAndBlocksPublicHttp() {
        assertEquals(
            "http://localhost:3001/v1",
            com.example.model.OpenAiCompatibleModelProvider.normalizeBaseUrl("http://localhost:3001")
        )
        assertEquals(
            "http://10.0.2.2:3001/v1",
            com.example.model.OpenAiCompatibleModelProvider.normalizeBaseUrl("http://10.0.2.2:3001/")
        )
        assertTrue(com.example.model.OpenAiCompatibleModelProvider.isEndpointUrlPermitted("http://localhost:3001/v1"))
        assertTrue(com.example.model.OpenAiCompatibleModelProvider.isEndpointUrlPermitted("http://10.0.2.2:3001/v1"))
        assertTrue(com.example.model.OpenAiCompatibleModelProvider.isEndpointUrlPermitted("http://192.168.1.40:3001/v1"))
        assertTrue(com.example.model.OpenAiCompatibleModelProvider.isEndpointUrlPermitted("https://freellmapi.example.com/v1"))
        assertTrue(!com.example.model.OpenAiCompatibleModelProvider.isEndpointUrlPermitted("http://public-api.example.com/v1"))

        assertEquals(
            "FreeLLMAPI",
            com.example.settings.ProviderRegistryStore.deriveProviderName("http://localhost:3001/v1")
        )
        val preset = com.example.settings.ProviderRegistryStore.builtInPresets.firstOrNull { it.id == "freellmapi" }
        assertTrue(preset != null && "auto:smart" in preset.suggestedModels)
    }

    @Test
    fun freeLlmApi_extractsRoutedViaHeaderAndAttachesToResponse() {
        val fakeOkHttpResponse = okhttp3.Response.Builder()
            .request(okhttp3.Request.Builder().url("http://localhost:3001/v1/chat/completions").build())
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .header("X-Routed-Via", "groq/llama-3.3-70b-versatile")
            .build()
        val routed = com.example.model.OpenAiCompatibleModelProvider.extractRoutedViaHeader(fakeOkHttpResponse)
        assertEquals("groq/llama-3.3-70b-versatile", routed)

        val body = """{"choices":[{"message":{"role":"assistant","content":"Routed OK"}}]}"""
        val parsed = com.example.model.OpenAiCompatibleModelProvider.parseResponseBody(
            body = body,
            modelId = "auto:smart",
            routedVia = routed
        ) as com.example.model.ModelResponse.TextResponse
        assertEquals("groq/llama-3.3-70b-versatile", parsed.routedVia)
    }

    @Test
    fun glassThemeAndRawChatDefaults_areConfiguredProperly() {
        val defaults = AgentSettings()
        assertTrue(defaults.rawChatMode)
        assertTrue(!defaults.contextMateEnabled)
        assertTrue(!defaults.longTermMemoryEnabled)
        assertTrue(!defaults.localContextAutoRetrieve)
        assertEquals(com.example.ui.theme.ThemeMode.GLASS_LIGHT, defaults.themeMode)

        assertEquals(
            com.example.ui.theme.ThemeMode.GLASS_LIGHT,
            com.example.ui.theme.ThemeMode.fromStored("GLASS_LIGHT")
        )
        assertEquals(
            com.example.ui.theme.ThemeMode.GLASS_DARK,
            com.example.ui.theme.ThemeMode.fromStored("GLASS_DARK")
        )
        assertTrue(!com.example.ui.theme.ThemeMode.GLASS_LIGHT.isDark)
        assertTrue(com.example.ui.theme.ThemeMode.GLASS_DARK.isDark)

        assertEquals(
            "",
            com.example.agent.AgentController.buildRawChatSystemPrompt("", "  ", "")
        )
        val combined = com.example.agent.AgentController.buildRawChatSystemPrompt(
            localContextBlock = "### Local Context\nNote A",
            skillsBlock = "",
            githubContextBlock = "### Attached GitHub Context\ncode()"
        )
        assertTrue(combined.contains("Note A"))
        assertTrue(combined.contains("code()"))
    }

    @Test
    fun skillManager_parsesFrontmatterTriggersAndBody() {
        val raw = """
            ---
            name: Kotlin Architect
            description: Modular Compose and Kotlin architecture guidance.
            triggers: [kotlin, compose, refactor]
            ---
            # Rules
            - Keep composables small.
        """.trimIndent()
        val parsed = com.example.skills.SkillManager.parseSkillMarkdown(
            id = "custom/kotlin-arch",
            folderPath = "custom/kotlin-arch",
            rawMarkdown = raw,
            enabled = true,
            isBuiltIn = false,
            updatedAt = 1234L
        )
        assertEquals("Kotlin Architect", parsed.name)
        assertEquals("Modular Compose and Kotlin architecture guidance.", parsed.description)
        assertEquals(listOf("kotlin", "compose", "refactor"), parsed.triggers)
        assertTrue(parsed.bodyInstructions.contains("Keep composables small."))
        assertTrue(!parsed.isBuiltIn)
    }

    @Test
    fun gitHubApiClient_parsesRepositoriesJsonCorrectly() {
        val json = """
            [
              {
                "id": 101,
                "full_name": "octocat/agent-studio",
                "name": "agent-studio",
                "owner": {"login": "octocat"},
                "description": "Android workspace",
                "default_branch": "main",
                "private": false,
                "html_url": "https://github.com/octocat/agent-studio",
                "stargazers_count": 42,
                "open_issues_count": 3,
                "updated_at": "2026-11-28T10:00:00Z"
              }
            ]
        """.trimIndent()
        val repos = com.example.github.GitHubApiClient.parseRepositoriesJson(json)
        assertEquals(1, repos.size)
        val repo = repos.first()
        assertEquals(101L, repo.id)
        assertEquals("octocat/agent-studio", repo.fullName)
        assertEquals("octocat", repo.owner)
        assertEquals("main", repo.defaultBranch)
        assertEquals(42, repo.starsCount)
        assertEquals(3, repo.openIssuesCount)
    }

    @Test
    fun glassTheme_colorSchemesAndShapes_preserveTranslucencyAndContrast() {
        assertTrue(com.example.ui.theme.GlassLightColorScheme.surface.alpha < 1f)
        assertTrue(com.example.ui.theme.GlassDarkColorScheme.surface.alpha < 1f)
        assertEquals(
            com.example.ui.theme.GlassShapes.large,
            com.example.ui.theme.SwissShapes.large
        )
        val cfg = com.example.ui.theme.GlassThemeConfig(blurEnabled = true, translucency = 0.72f)
        assertEquals(0.72f, cfg.panelAlpha(elevated = false))
        assertTrue(cfg.panelAlpha(elevated = true) < cfg.panelAlpha(elevated = false))
    }
}
