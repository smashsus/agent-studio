package com.example

import androidx.compose.ui.graphics.compositeOver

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
    fun themeMode_migratesLegacyPalettesAndDefaultsToSystem() {
        assertEquals(com.example.ui.theme.ThemeMode.SYSTEM, com.example.ui.theme.ThemeMode.fromStored(null))
        assertEquals(com.example.ui.theme.ThemeMode.SYSTEM, com.example.ui.theme.ThemeMode.fromStored("SYSTEM"))
        assertEquals(com.example.ui.theme.ThemeMode.LIGHT, com.example.ui.theme.ThemeMode.fromStored("WHITE"))
        assertEquals(com.example.ui.theme.ThemeMode.LIGHT, com.example.ui.theme.ThemeMode.fromStored("GLASS_LIGHT"))
        assertEquals(com.example.ui.theme.ThemeMode.LIGHT, com.example.ui.theme.ThemeMode.fromStored("SAGE"))
        assertEquals(com.example.ui.theme.ThemeMode.LIGHT, com.example.ui.theme.ThemeMode.fromStored("LINEN"))
        assertEquals(com.example.ui.theme.ThemeMode.LIGHT, com.example.ui.theme.ThemeMode.fromStored("SKY"))
        assertEquals(com.example.ui.theme.ThemeMode.LIGHT, com.example.ui.theme.ThemeMode.fromStored("LAVENDER"))
        assertEquals(com.example.ui.theme.ThemeMode.DARK, com.example.ui.theme.ThemeMode.fromStored("DARK"))
        assertEquals(com.example.ui.theme.ThemeMode.DARK, com.example.ui.theme.ThemeMode.fromStored("GLASS_DARK"))
        assertEquals(com.example.ui.theme.ThemeMode.OLED, com.example.ui.theme.ThemeMode.fromStored("OBSIDIAN"))
        assertEquals(com.example.ui.theme.ThemeMode.OLED, com.example.ui.theme.ThemeMode.fromStored("OLED"))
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
        assertTrue(!defaults.rawChatMode)
        assertTrue(!defaults.planMode)
        assertTrue(defaults.contextCompactionEnabled)
        assertEquals(0, defaults.maxSteps)
        assertTrue(!defaults.contextMateEnabled)
        assertTrue(!defaults.longTermMemoryEnabled)
        assertTrue(!defaults.localContextAutoRetrieve)
        assertEquals(com.example.ui.theme.ThemeMode.SYSTEM, defaults.themeMode)

        assertEquals(
            com.example.ui.theme.ThemeMode.LIGHT,
            com.example.ui.theme.ThemeMode.fromStored("LIGHT")
        )
        assertEquals(
            com.example.ui.theme.ThemeMode.DARK,
            com.example.ui.theme.ThemeMode.fromStored("DARK")
        )
        assertTrue(!com.example.ui.theme.ThemeMode.LIGHT.isDark)
        assertTrue(com.example.ui.theme.ThemeMode.DARK.isDark)
        assertTrue(com.example.ui.theme.ThemeMode.OLED.isDark)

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
    fun glassTheme_colorSchemesAndShapes_preserveOpaqueSurfacesAndContrast() {
        assertEquals(1f, com.example.ui.theme.GlassLightColorScheme.surface.alpha, 0.001f)
        assertEquals(1f, com.example.ui.theme.GlassLightColorScheme.surfaceContainer.alpha, 0.001f)
        assertEquals(1f, com.example.ui.theme.GlassDarkColorScheme.surface.alpha, 0.001f)
        assertEquals(1f, com.example.ui.theme.GlassDarkColorScheme.surfaceContainer.alpha, 0.001f)
        assertEquals(
            com.example.ui.theme.GlassShapes.large,
            com.example.ui.theme.SwissShapes.large
        )
        val cfg = com.example.ui.theme.GlassThemeConfig(blurEnabled = true, translucency = 0.72f)
        assertEquals(0.72f, cfg.panelAlpha(elevated = false))
        assertTrue(cfg.panelAlpha(elevated = true) < cfg.panelAlpha(elevated = false))
    }

    @Test
    fun themeTokens_meetWcagContrastAndOledBlackCanvas() {
        fun relativeLuminance(c: androidx.compose.ui.graphics.Color): Double {
            fun linear(v: Double) = if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
            return 0.2126 * linear(c.red.toDouble()) +
                0.7152 * linear(c.green.toDouble()) +
                0.0722 * linear(c.blue.toDouble())
        }
        fun contrast(fg: androidx.compose.ui.graphics.Color, bg: androidx.compose.ui.graphics.Color): Double {
            val l1 = relativeLuminance(fg)
            val l2 = relativeLuminance(bg)
            val hi = maxOf(l1, l2)
            val lo = minOf(l1, l2)
            return (hi + 0.05) / (lo + 0.05)
        }

        val light = com.example.ui.theme.tokensForTheme(com.example.ui.theme.ThemeMode.LIGHT)
        val dark = com.example.ui.theme.tokensForTheme(com.example.ui.theme.ThemeMode.DARK)
        val oled = com.example.ui.theme.tokensForTheme(com.example.ui.theme.ThemeMode.OLED)

        assertTrue(!light.hasAmbientOrbs)
        assertTrue(!dark.hasAmbientOrbs)
        assertTrue(!oled.hasAmbientOrbs)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF000000), oled.background)
        // Surfaces are translucent film over the page ground; contrast is measured
        // against the composited result, which is what the eye actually sees.
        assertTrue(contrast(light.mutedText, light.surface1.compositeOver(light.background)) >= 4.5)
        assertTrue(contrast(dark.mutedText, dark.surface1.compositeOver(dark.background)) >= 4.5)
        assertTrue(contrast(oled.mutedText, oled.surface1.compositeOver(oled.background)) >= 4.5)
    }

    @Test
    fun gitHubApiClient_parseTreeJson_parsesBlobsAndTrees() {
        val treeJson = """
            {
              "sha": "rootsha",
              "tree": [
                {"path": "src", "type": "tree", "sha": "s1"},
                {"path": "src/App.kt", "type": "blob", "size": 512, "sha": "s2"},
                {"path": "README.md", "type": "blob", "size": 128, "sha": "s3"}
              ]
            }
        """.trimIndent()
        val entries = com.example.github.GitHubApiClient.parseTreeJson(treeJson)
        assertEquals(3, entries.size)
        assertTrue(!entries[0].isBlob)
        assertTrue(entries[1].isBlob)
        assertEquals("src/App.kt", entries[1].path)
        assertEquals(512L, entries[1].sizeBytes)
        assertEquals("README.md", entries[2].path)
    }

    @Test
    fun mainViewModel_formatGitHubContextAttachments_formatsMultipleFilesWithinBudget() {
        val files = listOf(
            com.example.github.GitHubContextAttachment(
                repoFullName = "octocat/agent-studio",
                branch = "main",
                path = "src/Main.kt",
                contentSnippet = "fun main() = Unit"
            ),
            com.example.github.GitHubContextAttachment(
                repoFullName = "octocat/agent-studio",
                branch = "main",
                path = "README.md",
                contentSnippet = "# Agent Studio Docs"
            )
        )
        val formatted = com.example.ui.MainViewModel.formatGitHubContextAttachments(files)
        assertTrue(formatted.contains("src/Main.kt"))
        assertTrue(formatted.contains("fun main() = Unit"))
        assertTrue(formatted.contains("README.md"))
        assertTrue(formatted.contains("# Agent Studio Docs"))
    }

    @Test
    fun markdownParser_parsesTablesWithAlignmentsEscapedPipesAndCodePipes() {
        val md = """
            | Model | Speed | Cost | Expression |
            | :--- | :---: | ---: | --- |
            | gpt-4o | Fast | ${'$'}5 | `a | b` |
            | claude | Medium | Free | val\|1 |
        """.trimIndent()
        val blocks = com.example.ui.components.parseMarkdownBlocks(md)
        assertEquals(1, blocks.size)
        val table = blocks.first() as com.example.ui.components.MarkdownBlock.Table
        assertEquals(listOf("Model", "Speed", "Cost", "Expression"), table.headers)
        assertEquals(
            listOf(
                com.example.ui.components.TableAlignment.LEFT,
                com.example.ui.components.TableAlignment.CENTER,
                com.example.ui.components.TableAlignment.RIGHT,
                com.example.ui.components.TableAlignment.LEFT
            ),
            table.alignments
        )
        assertEquals(2, table.rows.size)
        assertEquals(listOf("gpt-4o", "Fast", "${'$'}5", "`a | b`"), table.rows[0])
        assertEquals(listOf("claude", "Medium", "Free", "val|1"), table.rows[1])
    }

    @Test
    fun markdownParser_parsesHeadingsListsTasksQuotesRulesAndInlineFormatting() {
        val md = """
            # Main Overview
            
            Intro with **bold**, *italic*, ~~old~~, `my_snake_case`, and [Docs](https://example.com).
            
            ## Sub Section
            
            1. First item
              - Nested bullet
            - [x] Ship tables
            - [ ] Verify build
            
            > Line one
            > Line two
            
            ---
            
            ### Detail Level 3
        """.trimIndent()
        val blocks = com.example.ui.components.parseMarkdownBlocks(md)
        assertTrue(blocks[0] is com.example.ui.components.MarkdownBlock.Heading)
        assertEquals(1, (blocks[0] as com.example.ui.components.MarkdownBlock.Heading).level)
        assertTrue(blocks[1] is com.example.ui.components.MarkdownBlock.Paragraph)
        assertTrue(blocks[2] is com.example.ui.components.MarkdownBlock.Heading)
        assertEquals(2, (blocks[2] as com.example.ui.components.MarkdownBlock.Heading).level)
        assertTrue(blocks[3] is com.example.ui.components.MarkdownBlock.OrderedItem)
        assertTrue(blocks[4] is com.example.ui.components.MarkdownBlock.BulletItem)
        assertEquals(1, (blocks[4] as com.example.ui.components.MarkdownBlock.BulletItem).indentLevel)
        assertTrue(blocks[5] is com.example.ui.components.MarkdownBlock.TaskItem)
        assertTrue((blocks[5] as com.example.ui.components.MarkdownBlock.TaskItem).checked)
        assertTrue(blocks[6] is com.example.ui.components.MarkdownBlock.TaskItem)
        assertTrue(!(blocks[6] as com.example.ui.components.MarkdownBlock.TaskItem).checked)
        assertTrue(blocks[7] is com.example.ui.components.MarkdownBlock.Quote)
        assertEquals("Line one\nLine two", (blocks[7] as com.example.ui.components.MarkdownBlock.Quote).text)
        assertTrue(blocks[8] is com.example.ui.components.MarkdownBlock.HorizontalRule)
        assertTrue(blocks[9] is com.example.ui.components.MarkdownBlock.Heading)
        assertEquals(3, (blocks[9] as com.example.ui.components.MarkdownBlock.Heading).level)

        val annotated = com.example.ui.components.formatInlineMarkdown(
            text = "Keep my_snake_case intact and **bold** plus [Link](https://agent.studio)",
            accentColor = androidx.compose.ui.graphics.Color(0xFF355FA8),
            codeBg = androidx.compose.ui.graphics.Color(0xFFEEEEEE),
            strikethroughColor = androidx.compose.ui.graphics.Color(0xFF666666)
        )
        assertTrue(annotated.text.contains("my_snake_case"))
        assertTrue(annotated.text.contains("bold"))
        assertTrue(annotated.text.contains("Link"))
    }

    @Test
    fun obscuraEngine_validatesEndpointsTrackersAndHtmlToMarkdown() {
        assertTrue(com.example.tools.ObscuraFetchEngine.isObscuraEndpointPermitted("wss://api.obscura.sh/cdp"))
        assertTrue(com.example.tools.ObscuraFetchEngine.isObscuraEndpointPermitted("ws://10.0.2.2:9222"))
        assertTrue(com.example.tools.ObscuraFetchEngine.isObscuraEndpointPermitted("http://localhost:9222"))
        assertTrue(!com.example.tools.ObscuraFetchEngine.isObscuraEndpointPermitted("ws://public.example.com:9222"))

        assertEquals(
            "wss://api.obscura.sh/cdp?token=abc123",
            com.example.tools.ObscuraFetchEngine.appendTokenQueryIfNeeded("wss://api.obscura.sh/cdp", "abc123")
        )
        assertTrue(com.example.tools.ObscuraFetchEngine.isTrackerHost("www.googletagmanager.com"))
        assertTrue(com.example.tools.ObscuraFetchEngine.isTrackerHost("doubleclick.net"))
        assertTrue(!com.example.tools.ObscuraFetchEngine.isTrackerHost("docs.github.com"))

        val md = com.example.tools.ObscuraFetchEngine.htmlToReadableMarkdown(
            "<h1>Obscura</h1><script>evil()</script><p>Fast V8 engine</p><ul><li>Stealth</li></ul>"
        )
        assertTrue(md.contains("# Obscura"))
        assertTrue(md.contains("Fast V8 engine"))
        assertTrue(md.contains("- Stealth"))
        assertTrue(!md.contains("evil()"))
    }

    @Test
    fun mcpClient_parsesSseResponsesToolsSchemasAndDynamicRegistry() {
        assertTrue(com.example.mcp.McpClient.isMcpUrlPermitted("https://mcp.obscura.sh/mcp"))
        assertTrue(com.example.mcp.McpClient.isMcpUrlPermitted("http://10.0.2.2:8080/mcp"))
        assertTrue(!com.example.mcp.McpClient.isMcpUrlPermitted("http://public-mcp.example.com/mcp"))

        assertEquals(
            "https://mcp.example.com/messages?session=42",
            com.example.mcp.McpClient.resolveRelativeEndpoint("https://mcp.example.com/sse", "/messages?session=42")
        )
        assertEquals(
            "mcp__obscura_mcp__fetch_page",
            com.example.mcp.McpClient.qualifyMcpToolName("Obscura MCP", "fetch_page")
        )

        val ssePayload = """
            event: message
            data: {"jsonrpc":"2.0","id":7,"result":{"tools":[{"name":"fetch_page","description":"Render JS page","inputSchema":{"type":"object","properties":{"url":{"type":"string","description":"Page URL"}},"required":["url"]}}]}}
        """.trimIndent()
        val parsedRpc = com.example.mcp.McpClient.parseSseJsonRpcResponse(ssePayload, expectedId = 7)!!
        val resultObj = com.example.mcp.McpClient.extractJsonRpcResult(parsedRpc)
        val tools = com.example.mcp.McpClient.parseMcpToolsList("Obscura MCP", resultObj)
        assertEquals(1, tools.size)
        assertEquals("mcp__obscura_mcp__fetch_page", tools.first().qualifiedName)

        val extractedParams = com.example.mcp.McpManager.extractToolParameters(tools.first().inputSchemaJson)
        assertEquals(1, extractedParams.size)
        assertEquals("url", extractedParams.first().name)
        assertTrue(extractedParams.first().required)

        val callRes = com.example.mcp.McpClient.parseMcpToolCallResult(
            kotlinx.serialization.json.Json.parseToJsonElement(
                """{"content":[{"type":"text","text":"Rendered OK"}],"isError":false}"""
            ) as kotlinx.serialization.json.JsonObject
        )
        assertTrue(callRes.success)
        assertEquals("Rendered OK", callRes.contentText)

        // Verify ToolRegistry dynamically exposes MCP tools with rawParametersSchemaJson
        val registry = ToolRegistry(emptyList())
        val dynamicTool = object : AgentTool {
            override val definition = ToolDefinition(
                name = tools.first().qualifiedName,
                category = "MCP · Obscura MCP",
                description = tools.first().description,
                riskLevel = ToolRiskLevel.SENSITIVE,
                parameters = extractedParams,
                rawParametersSchemaJson = tools.first().inputSchemaJson
            )
            override suspend fun execute(args: JsonObject, settings: AgentSettings) = ToolResult(true, "ok")
        }
        registry.setDynamicTools(listOf(dynamicTool))
        val schemaJson = registry.toOpenAiToolsSchemaJson(emptySet()).toString()
        assertTrue(schemaJson.contains("mcp__obscura_mcp__fetch_page"))
        assertTrue(schemaJson.contains("Page URL"))
    }
}
