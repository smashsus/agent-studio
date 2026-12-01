package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.Bell
import com.adamglin.phosphoricons.regular.Brain
import com.adamglin.phosphoricons.regular.ChartBar
import com.adamglin.phosphoricons.regular.ClockCounterClockwise
import com.adamglin.phosphoricons.regular.Folder
import com.adamglin.phosphoricons.regular.Gauge
import com.adamglin.phosphoricons.regular.HandTap
import com.adamglin.phosphoricons.regular.House
import com.adamglin.phosphoricons.regular.Key
import com.adamglin.phosphoricons.regular.LockSimple
import com.adamglin.phosphoricons.regular.Palette
import com.adamglin.phosphoricons.regular.PlugsConnected
import com.adamglin.phosphoricons.regular.ShieldCheck
import com.adamglin.phosphoricons.regular.SlidersHorizontal
import com.adamglin.phosphoricons.regular.Trash
import com.adamglin.phosphoricons.regular.Wrench
import com.example.github.GitHubAuthState
import com.example.settings.AutonomyLevel
import com.example.ui.MainViewModel
import com.example.ui.components.McpManagerSheet
import com.example.ui.components.ObscuraConfigDialog
import com.example.ui.components.SwissDivider
import com.example.ui.components.SwissOutlinedButton
import com.example.ui.components.SwissPrimaryButton
import com.example.ui.components.SwissSectionHeader
import com.example.ui.components.SwissSettingRow
import com.example.ui.components.SwissSurfaceCard
import com.example.ui.components.SwissTopBar
import com.example.ui.components.TokenUsageSheet
import com.example.ui.theme.LocalSwissTokens
import com.example.ui.theme.SwissGeometry
import com.example.ui.theme.ThemeMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onBack: (() -> Unit)? = null,
    onOpenProviders: () -> Unit = {},
    onOpenWorkspace: () -> Unit = {},
    onOpenActivity: () -> Unit = {},
    onOpenFiles: () -> Unit = {},
    onOpenMemory: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tokens = LocalSwissTokens.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val tokenUsage by viewModel.tokenUsage.collectAsStateWithLifecycle()
    val gitHubAuth by viewModel.gitHubAuthState.collectAsStateWithLifecycle()
    val savedProviders by viewModel.savedProviders.collectAsStateWithLifecycle()
    val activeProviderId by viewModel.activeProviderId.collectAsStateWithLifecycle()
    val toolDefinitions by viewModel.toolDefinitions.collectAsStateWithLifecycle()
    val mcpServers by viewModel.mcpServers.collectAsStateWithLifecycle()
    val isSyncingMcp by viewModel.isSyncingMcp.collectAsStateWithLifecycle()
    val isTestingObscura by viewModel.isTestingObscura.collectAsStateWithLifecycle()
    val obscuraTestOutput by viewModel.obscuraTestOutput.collectAsStateWithLifecycle()

    var modelIdInput by remember(settings.modelId) { mutableStateOf(settings.modelId) }
    var baseUrlInput by remember(settings.customBaseUrl) { mutableStateOf(settings.customBaseUrl) }
    var domainsInput by remember(settings.allowedDomainsCsv) { mutableStateOf(settings.allowedDomainsCsv) }

    var maxStepsSlider by remember(settings.maxSteps) { mutableFloatStateOf(settings.maxSteps.toFloat()) }
    var retrySlider by remember(settings.retryLimit) { mutableFloatStateOf(settings.retryLimit.toFloat()) }
    var timeoutSlider by remember(settings.timeoutSeconds) { mutableFloatStateOf(settings.timeoutSeconds.toFloat()) }

    var contextBudgetSlider by remember(settings.localContextTokenBudget) {
        mutableFloatStateOf(settings.localContextTokenBudget.toFloat())
    }
    var contextMaxDocsSlider by remember(settings.localContextMaxDocs) {
        mutableFloatStateOf(settings.localContextMaxDocs.toFloat())
    }
    var glassTranslucencySlider by remember(settings.glassTranslucency) {
        mutableFloatStateOf(settings.glassTranslucency)
    }

    var showClearDataDialog by rememberSaveable { mutableStateOf(false) }
    var showTokenUsageSheet by rememberSaveable { mutableStateOf(false) }
    var showMcpSheet by rememberSaveable { mutableStateOf(false) }
    var showObscuraDialog by rememberSaveable { mutableStateOf(false) }
    var notifGranted by remember { mutableStateOf(viewModel.hasNotificationPermission()) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
    }

    val activeProvider = savedProviders.firstOrNull { it.id == activeProviderId }
    val hazeState = remember { HazeState() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .imePadding()
    ) {
        SwissTopBar(
            title = "Settings",
            subtitle = "Raw chat, context, skills, glass UI & model",
            onBack = onBack,
            hazeState = hazeState
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState),
            contentPadding = PaddingValues(SwissGeometry.screenPadding),
            verticalArrangement = Arrangement.spacedBy(SwissGeometry.sectionSpacing)
        ) {
            // Raw Chat & Context Controls
            item {
                SwissSectionHeader(title = "Conversation & Context")
                SwissSurfaceCard(padding = PaddingValues(0.dp)) {
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.SlidersHorizontal,
                        title = "Raw Chat Mode (Default)",
                        description = "Zero prior context, no mandatory instruction wrapper, no forced agent orchestration or tool calls",
                        currentValue = if (settings.rawChatMode) "Raw Chat active" else "Agent Tools active",
                        trailing = {
                            Switch(
                                checked = settings.rawChatMode,
                                onCheckedChange = { viewModel.setRawChatMode(it) },
                                modifier = Modifier.testTag("settings_raw_chat_switch")
                            )
                        }
                    )
                    SwissDivider()
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.Folder,
                        title = "Auto-Retrieve Local Context",
                        description = "Search /local_context/ before sending and stage relevant Markdown excerpts in the Local Context Window",
                        currentValue = if (settings.localContextAutoRetrieve) {
                            "${settings.localContextTokenBudget} tok · ${settings.localContextMaxDocs} docs"
                        } else {
                            "Manual staging only"
                        },
                        trailing = {
                            Switch(
                                checked = settings.localContextAutoRetrieve,
                                onCheckedChange = { enabled ->
                                    viewModel.setLocalContextPreferences(
                                        enabled,
                                        contextBudgetSlider.roundToInt(),
                                        contextMaxDocsSlider.roundToInt()
                                    )
                                },
                                modifier = Modifier.testTag("settings_auto_retrieve_context_switch")
                            )
                        }
                    )
                    Column(
                        modifier = Modifier.padding(horizontal = SwissGeometry.cardPadding, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "Local Context Budget: ${contextBudgetSlider.roundToInt()} tokens",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.secondaryText
                        )
                        Slider(
                            value = contextBudgetSlider,
                            onValueChange = { contextBudgetSlider = it },
                            valueRange = 400f..4000f,
                            onValueChangeFinished = {
                                viewModel.setLocalContextPreferences(
                                    settings.localContextAutoRetrieve,
                                    contextBudgetSlider.roundToInt(),
                                    contextMaxDocsSlider.roundToInt()
                                )
                            }
                        )
                        Text(
                            "Max Context Excerpts: ${contextMaxDocsSlider.roundToInt()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.secondaryText
                        )
                        Slider(
                            value = contextMaxDocsSlider,
                            onValueChange = { contextMaxDocsSlider = it },
                            valueRange = 1f..12f,
                            onValueChangeFinished = {
                                viewModel.setLocalContextPreferences(
                                    settings.localContextAutoRetrieve,
                                    contextBudgetSlider.roundToInt(),
                                    contextMaxDocsSlider.roundToInt()
                                )
                            }
                        )
                    }
                    SwissDivider()
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.Wrench,
                        title = "Auto-Match SKILL.md",
                        description = "Activate matching enabled skills by trigger keywords; never injects all skills at once",
                        currentValue = if (settings.skillsAutoMatch) "Auto-match enabled" else "Manual arming only",
                        trailing = {
                            Switch(
                                checked = settings.skillsAutoMatch,
                                onCheckedChange = { viewModel.setSkillsAutoMatch(it) },
                                modifier = Modifier.testTag("settings_skills_auto_match_switch")
                            )
                        }
                    )
                }
            }

            // Glass UI & Theme Controls
            item {
                SwissSectionHeader(title = "Glass UI & Appearance")
                SwissSurfaceCard(padding = PaddingValues(0.dp)) {
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.Palette,
                        title = "Theme Palette",
                        description = "Frosted Glass Light/Dark and low-saturation surfaces",
                        currentValue = settings.themeMode.label
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = SwissGeometry.cardPadding, end = SwissGeometry.cardPadding, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            val selected = settings.themeMode == mode
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.setThemeMode(mode) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(mode.swatchColor)
                                    )
                                },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = tokens.surface2,
                                    selectedContainerColor = tokens.primaryAccent.copy(alpha = 0.16f),
                                    selectedLabelColor = tokens.primaryAccent
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = tokens.border.copy(alpha = 0.45f),
                                    selectedBorderColor = tokens.primaryAccent.copy(alpha = 0.55f)
                                )
                            )
                        }
                    }
                    SwissDivider()
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.Palette,
                        title = "Ambient Glass Blur",
                        description = "Soft blurred ambient light layer behind frosted panels",
                        trailing = {
                            Switch(
                                checked = settings.glassBlurEnabled,
                                onCheckedChange = { viewModel.setGlassAppearance(it, glassTranslucencySlider) },
                                modifier = Modifier.testTag("settings_glass_blur_switch")
                            )
                        }
                    )
                    Column(
                        modifier = Modifier.padding(horizontal = SwissGeometry.cardPadding, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "Surface Translucency: ${(glassTranslucencySlider * 100).roundToInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.secondaryText
                        )
                        Slider(
                            value = glassTranslucencySlider,
                            onValueChange = { glassTranslucencySlider = it },
                            valueRange = 0.55f..0.95f,
                            onValueChangeFinished = {
                                viewModel.setGlassAppearance(settings.glassBlurEnabled, glassTranslucencySlider)
                            }
                        )
                    }
                }
            }

            // Providers, GitHub & Classic Tools Access
            item {
                SwissSectionHeader(title = "Providers, GitHub & Tools")
                SwissSurfaceCard(padding = PaddingValues(0.dp)) {
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.PlugsConnected,
                        title = "AI Providers & Web Auth",
                        description = "Manage OpenAI-compatible profiles, API keys & web session bridge",
                        currentValue = activeProvider?.name ?: "Configure provider",
                        onClick = onOpenProviders,
                        trailing = {
                            SwissOutlinedButton(text = "Open", onClick = onOpenProviders)
                        }
                    )
                    SwissDivider()
                    val activeMcpCount = mcpServers.count { it.enabled }
                    val syncedMcpTools = mcpServers.filter { it.enabled }.sumOf { it.tools.size }
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.PlugsConnected,
                        title = "MCP Servers (Model Context Protocol)",
                        description = "Connect Streamable HTTP or SSE MCP servers to expose external tools & resources",
                        currentValue = if (mcpServers.isEmpty()) {
                            "No servers added"
                        } else {
                            "$activeMcpCount active · $syncedMcpTools tools"
                        },
                        onClick = { showMcpSheet = true },
                        trailing = {
                            SwissOutlinedButton(
                                text = "Manage",
                                onClick = { showMcpSheet = true },
                                modifier = Modifier.testTag("settings_mcp_manage_button")
                            )
                        }
                    )
                    SwissDivider()
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.ShieldCheck,
                        title = "Obscura Web Engine",
                        description = "Replaces static HTTP fetch with JS-rendered stealth extraction & DOM-to-Markdown",
                        currentValue = if (settings.obscuraEndpointUrl.isNotBlank()) {
                            "${settings.obscuraMode.label} · Remote configured"
                        } else {
                            settings.obscuraMode.label
                        },
                        onClick = {
                            viewModel.clearObscuraTestOutput()
                            showObscuraDialog = true
                        },
                        trailing = {
                            SwissOutlinedButton(
                                text = "Configure",
                                onClick = {
                                    viewModel.clearObscuraTestOutput()
                                    showObscuraDialog = true
                                },
                                modifier = Modifier.testTag("settings_obscura_button")
                            )
                        }
                    )
                    SwissDivider()
                    val ghSummary = when (val gh = gitHubAuth) {
                        is GitHubAuthState.Authenticated -> "Connected as @${gh.login}"
                        is GitHubAuthState.DeviceFlowPending -> "Pending browser authorization"
                        else -> "Not connected"
                    }
                    SwissSettingRow(
                        icon = if (gitHubAuth is GitHubAuthState.Authenticated) PhosphorIcons.Regular.LockSimple else PhosphorIcons.Regular.Key,
                        title = "GitHub Credentials",
                        description = "Stored encrypted with Android Keystore; never shared in chat prompts",
                        currentValue = ghSummary,
                        trailing = {
                            if (gitHubAuth is GitHubAuthState.Authenticated) {
                                SwissOutlinedButton(
                                    text = "Disconnect",
                                    onClick = { viewModel.signOutGitHub() },
                                    tint = tokens.error
                                )
                            }
                        }
                    )
                    SwissDivider()
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.PlugsConnected,
                        title = "Direct Agent Push & Pull",
                        description = "Allow the AI agent to pull repos and push commits, branches & PRs directly without approval prompts",
                        currentValue = if (settings.githubDirectAgentAccess) "Direct access enabled" else "Follows Autonomy Policy",
                        trailing = {
                            Switch(
                                checked = settings.githubDirectAgentAccess,
                                onCheckedChange = { viewModel.setGitHubDirectAgentAccess(it) },
                                modifier = Modifier.testTag("settings_github_direct_switch")
                            )
                        }
                    )
                    SwissDivider()
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.House,
                        title = "Workspace Launchpad",
                        description = "Quick mission launchpad, active plan & tool shortcut overview",
                        onClick = onOpenWorkspace,
                        trailing = { SwissOutlinedButton(text = "Open", onClick = onOpenWorkspace) }
                    )
                    SwissDivider()
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.ClockCounterClockwise,
                        title = "Activity & Execution Logs",
                        description = "Inspect step plans, tool timelines & swarm events",
                        onClick = onOpenActivity,
                        trailing = { SwissOutlinedButton(text = "Open", onClick = onOpenActivity) }
                    )
                    SwissDivider()
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.Folder,
                        title = "Files & Shell Sandbox",
                        description = "Agent Studio workspace directory, JS/Shell runners & HTML previews",
                        onClick = onOpenFiles,
                        trailing = { SwissOutlinedButton(text = "Open", onClick = onOpenFiles) }
                    )
                    SwissDivider()
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.Brain,
                        title = "Room Memory Store",
                        description = "Manage legacy Room long-term facts & task summaries",
                        onClick = onOpenMemory,
                        trailing = { SwissOutlinedButton(text = "Open", onClick = onOpenMemory) }
                    )
                }
            }

            // Model & Endpoint Configuration
            item {
                SwissSectionHeader(title = "Model & Endpoint")
                SwissSurfaceCard {
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.SlidersHorizontal,
                        title = "Active Model",
                        description = "Used for compatible API endpoints",
                        currentValue = settings.modelId.ifBlank { "Not configured" }
                    )
                    OutlinedTextField(
                        value = modelIdInput,
                        onValueChange = { modelIdInput = it },
                        label = { Text("Model ID") },
                        singleLine = true,
                        shape = RoundedCornerShape(SwissGeometry.radiusSmall),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = baseUrlInput,
                        onValueChange = { baseUrlInput = it },
                        label = { Text("Base URL (HTTPS or http://localhost:3001/v1)") },
                        singleLine = true,
                        shape = RoundedCornerShape(SwissGeometry.radiusSmall),
                        modifier = Modifier.fillMaxWidth()
                    )
                    SwissPrimaryButton(
                        text = "Apply Model Settings",
                        onClick = { viewModel.setModelConfig(modelIdInput, baseUrlInput) },
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            }

            // Autonomy Policy (used when Agent Tools Mode is enabled)
            item {
                SwissSectionHeader(title = "Autonomy Policy (Agent Tools Mode)")
                SwissSurfaceCard(padding = PaddingValues(0.dp)) {
                    AutonomyLevel.entries.forEachIndexed { idx, level ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setAutonomyLevel(level) }
                                .padding(horizontal = SwissGeometry.cardPadding, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.autonomyLevel == level,
                                onClick = { viewModel.setAutonomyLevel(level) },
                                modifier = Modifier.testTag("autonomy_${level.name.lowercase()}")
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(level.label, style = MaterialTheme.typography.titleSmall, color = tokens.primaryText)
                                Text(level.description, style = MaterialTheme.typography.bodySmall, color = tokens.secondaryText)
                            }
                        }
                        if (idx < AutonomyLevel.entries.lastIndex) {
                            SwissDivider()
                        }
                    }
                }
            }

            // Execution Limits
            item {
                SwissSectionHeader(title = "Execution Limits")
                SwissSurfaceCard {
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.Gauge,
                        title = "Loop & Retry Bounds",
                        currentValue = "${maxStepsSlider.roundToInt()} steps · ${retrySlider.roundToInt()} retries · ${timeoutSlider.roundToInt()}s timeout"
                    )
                    Text("Max Steps: ${maxStepsSlider.roundToInt()}", style = MaterialTheme.typography.bodySmall, color = tokens.secondaryText)
                    Slider(
                        value = maxStepsSlider,
                        onValueChange = { maxStepsSlider = it },
                        valueRange = 2f..25f,
                        onValueChangeFinished = {
                            viewModel.setExecutionLimits(retrySlider.roundToInt(), timeoutSlider.roundToInt(), maxStepsSlider.roundToInt())
                        }
                    )
                    Text("Retry Limit: ${retrySlider.roundToInt()}", style = MaterialTheme.typography.bodySmall, color = tokens.secondaryText)
                    Slider(
                        value = retrySlider,
                        onValueChange = { retrySlider = it },
                        valueRange = 0f..5f,
                        onValueChangeFinished = {
                            viewModel.setExecutionLimits(retrySlider.roundToInt(), timeoutSlider.roundToInt(), maxStepsSlider.roundToInt())
                        }
                    )
                    Text("Timeout: ${timeoutSlider.roundToInt()}s", style = MaterialTheme.typography.bodySmall, color = tokens.secondaryText)
                    Slider(
                        value = timeoutSlider,
                        onValueChange = { timeoutSlider = it },
                        valueRange = 10f..120f,
                        onValueChangeFinished = {
                            viewModel.setExecutionLimits(retrySlider.roundToInt(), timeoutSlider.roundToInt(), maxStepsSlider.roundToInt())
                        }
                    )
                }
            }

            // Network & OS Permissions
            item {
                SwissSectionHeader(title = "Network & Permissions")
                SwissSurfaceCard(padding = PaddingValues(0.dp)) {
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.ShieldCheck,
                        title = "Restrict Network Destinations",
                        description = "Limit research tools to approved HTTPS domains",
                        currentValue = if (settings.restrictNetworkDomains) "Allowlist active" else "All HTTPS permitted",
                        trailing = {
                            Switch(
                                checked = settings.restrictNetworkDomains,
                                onCheckedChange = { viewModel.setNetworkPolicy(it, domainsInput) }
                            )
                        }
                    )
                    if (settings.restrictNetworkDomains) {
                        Column(
                            modifier = Modifier.padding(horizontal = SwissGeometry.cardPadding, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = domainsInput,
                                onValueChange = { domainsInput = it },
                                label = { Text("Allowed Domains (comma-separated)") },
                                shape = RoundedCornerShape(SwissGeometry.radiusSmall),
                                modifier = Modifier.fillMaxWidth()
                            )
                            SwissOutlinedButton(
                                text = "Apply Allowlist",
                                onClick = { viewModel.setNetworkPolicy(true, domainsInput) },
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }
                    SwissDivider()
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.Bell,
                        title = "Notifications & Reminders",
                        description = "Used for background tasks and scheduled reminders",
                        currentValue = if (notifGranted) "Granted" else "Permission required",
                        trailing = {
                            if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                SwissOutlinedButton(
                                    text = "Grant",
                                    onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                                )
                            }
                        }
                    )
                }
            }

            // Accessibility Automation
            item {
                val a11yConnected = viewModel.isAccessibilityServiceConnected()
                SwissSectionHeader(title = "Accessibility Automation")
                SwissSurfaceCard(padding = PaddingValues(0.dp)) {
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.HandTap,
                        title = "On-Demand Screen Interaction",
                        description = "Explicit consent required; reads non-password text only when requested",
                        currentValue = if (a11yConnected) "System service connected" else "System service inactive",
                        trailing = {
                            Switch(
                                checked = settings.accessibilityUserConsent,
                                onCheckedChange = { viewModel.setAccessibilityConsent(it) },
                                modifier = Modifier.testTag("accessibility_consent_switch")
                            )
                        }
                    )
                    SwissDivider()
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.SlidersHorizontal,
                        title = "Android Accessibility Settings",
                        description = "Enable or disable the system service",
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        },
                        trailing = {
                            SwissOutlinedButton(
                                text = "Open",
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("open_accessibility_settings_button")
                            )
                        }
                    )
                }
            }

            // Memory & Token Usage
            item {
                SwissSectionHeader(title = "Memory & Token Usage")
                SwissSurfaceCard(padding = PaddingValues(0.dp)) {
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.Brain,
                        title = "Inject Long-Term Memory",
                        description = "Include approved Room facts when Agent Tools Mode is active",
                        trailing = {
                            Switch(
                                checked = settings.longTermMemoryEnabled,
                                onCheckedChange = { viewModel.setMemoryPreferences(it, settings.autoSummarizeTasks) }
                            )
                        }
                    )
                    SwissDivider()
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.Brain,
                        title = "Auto-Save Task Summaries",
                        description = "Store completed agent outcomes in Task Memory",
                        trailing = {
                            Switch(
                                checked = settings.autoSummarizeTasks,
                                onCheckedChange = { viewModel.setMemoryPreferences(settings.longTermMemoryEnabled, it) }
                            )
                        }
                    )
                    SwissDivider()
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.Brain,
                        title = "Context Mate (Same-Model History)",
                        description = "Optionally include context from at least the last ${settings.contextMateChatCount} chats using the same model",
                        currentValue = if (settings.contextMateEnabled) "Last ${settings.contextMateChatCount} chats" else "Disabled",
                        trailing = {
                            Switch(
                                checked = settings.contextMateEnabled,
                                onCheckedChange = {
                                    viewModel.setContextMatePreferences(it, settings.contextMateChatCount)
                                },
                                modifier = Modifier.testTag("settings_context_mate_switch")
                            )
                        }
                    )
                    if (settings.contextMateEnabled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(start = SwissGeometry.cardPadding, end = SwissGeometry.cardPadding, bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(10, 15, 20, 25).forEach { count ->
                                val selected = settings.contextMateChatCount == count
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.setContextMatePreferences(true, count) },
                                    label = { Text("Last $count chats", style = MaterialTheme.typography.labelSmall) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = tokens.surface2,
                                        selectedContainerColor = tokens.primaryAccent.copy(alpha = 0.14f),
                                        selectedLabelColor = tokens.primaryAccent
                                    )
                                )
                            }
                        }
                    }
                    SwissDivider()
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.ChartBar,
                        title = "Token Usage & Estimates",
                        description = "Per-provider and per-model input/output & thinking breakdown",
                        currentValue = "${tokenUsage.overall.totalTokens} total tokens",
                        onClick = { showTokenUsageSheet = true },
                        trailing = {
                            SwissOutlinedButton(
                                text = "View",
                                onClick = { showTokenUsageSheet = true }
                            )
                        }
                    )
                }
            }

            // Tool Permissions (kept separate from skill descriptions)
            item {
                SwissSectionHeader(
                    title = "Runtime Tool Capabilities",
                    trailingText = "${toolDefinitions.size} registered"
                )
            }

            items(toolDefinitions, key = { it.name }) { tool ->
                val enabled = tool.name !in settings.disabledTools
                SwissSurfaceCard(padding = PaddingValues(0.dp)) {
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.Wrench,
                        title = tool.name,
                        description = tool.description,
                        currentValue = "${tool.category} · ${tool.riskLevel.label}",
                        trailing = {
                            Switch(
                                checked = enabled,
                                onCheckedChange = { viewModel.setToolEnabled(tool.name, it) }
                            )
                        }
                    )
                }
            }

            // Data Management
            item {
                SwissSectionHeader(title = "Data Management")
                SwissSurfaceCard(padding = PaddingValues(0.dp)) {
                    SwissSettingRow(
                        icon = PhosphorIcons.Regular.Trash,
                        title = "Clear Local History & Memory",
                        description = "Removes threads, task plans, logs, and stored memories",
                        trailing = {
                            SwissOutlinedButton(
                                text = "Clear",
                                onClick = { showClearDataDialog = true },
                                tint = tokens.error,
                                modifier = Modifier.testTag("clear_all_data_button")
                            )
                        }
                    )
                }
            }
        }
    }

    if (showClearDataDialog) {
        AlertDialog(
            onDismissRequest = { showClearDataDialog = false },
            containerColor = tokens.surface1,
            shape = RoundedCornerShape(SwissGeometry.radiusDialog),
            title = { Text("Clear Local Data?", style = MaterialTheme.typography.titleLarge, color = tokens.primaryText) },
            text = {
                Text(
                    "This deletes all conversation threads, task plans, execution logs, and stored memories from this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.secondaryText
                )
            },
            confirmButton = {
                SwissPrimaryButton(
                    text = "Delete All",
                    onClick = {
                        viewModel.clearAllLocalData()
                        showClearDataDialog = false
                    }
                )
            },
            dismissButton = {
                SwissOutlinedButton(text = "Cancel", onClick = { showClearDataDialog = false })
            }
        )
    }

    if (showTokenUsageSheet) {
        TokenUsageSheet(
            snapshot = tokenUsage,
            onDismiss = { showTokenUsageSheet = false },
            onReset = { viewModel.resetTokenUsage() }
        )
    }

    if (showMcpSheet) {
        McpManagerSheet(
            servers = mcpServers,
            isSyncing = isSyncingMcp,
            hasTokenForServer = { id -> viewModel.hasMcpServerToken(id) },
            onDismiss = { showMcpSheet = false },
            onSaveServer = { id, name, url, transport, headerName, token, enabled ->
                viewModel.saveAndSyncMcpServer(id, name, url, transport, headerName, token, enabled)
            },
            onToggleServer = { id, enabled -> viewModel.toggleMcpServer(id, enabled) },
            onSyncServer = { id -> viewModel.syncMcpServer(id) },
            onDeleteServer = { id -> viewModel.deleteMcpServer(id) }
        )
    }

    if (showObscuraDialog) {
        ObscuraConfigDialog(
            currentMode = settings.obscuraMode,
            currentEndpointUrl = settings.obscuraEndpointUrl,
            currentStealth = settings.obscuraStealthEnabled,
            currentBlockTrackers = settings.obscuraBlockTrackers,
            hasStoredToken = viewModel.hasObscuraToken(),
            isTesting = isTestingObscura,
            testOutput = obscuraTestOutput,
            onDismiss = { showObscuraDialog = false },
            onSave = { mode, url, token, stealth, blockTrackers ->
                viewModel.setObscuraConfig(mode, url, token, stealth, blockTrackers)
            },
            onTestFetch = { url -> viewModel.testObscuraFetch(url) }
        )
    }
}
