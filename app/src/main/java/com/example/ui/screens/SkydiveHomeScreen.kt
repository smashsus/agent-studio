package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.Bell
import com.adamglin.phosphoricons.regular.Eye
import com.adamglin.phosphoricons.regular.HandTap
import com.adamglin.phosphoricons.regular.Key
import com.adamglin.phosphoricons.regular.LockSimple
import com.adamglin.phosphoricons.regular.Microphone
import com.adamglin.phosphoricons.regular.Play
import com.adamglin.phosphoricons.regular.SlidersHorizontal
import com.example.live.LiveOverlayService
import com.example.model.OpenAiCompatibleModelProvider
import com.example.settings.ProviderRegistryStore
import com.example.ui.MainViewModel
import com.example.ui.components.Fluent2Chip
import com.example.ui.components.Fluent2Switch
import com.example.ui.components.Fluent2TextField
import com.example.ui.components.SwissDivider
import com.example.ui.components.SwissOutlinedButton
import com.example.ui.components.SwissPrimaryButton
import com.example.ui.components.SwissSectionHeader
import com.example.ui.components.SwissSettingRow
import com.example.ui.components.SwissSurfaceCard
import com.example.ui.theme.LocalSwissTokens

/**
 * Skydive-only root: model provider + access toggles + one big LIVE button.
 * No chat, workspace, agents, tools, swarm, GitHub or settings maze.
 */
@Composable
fun SkydiveAppRoot(viewModel: MainViewModel) {
    val tokens = LocalSwissTokens.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val savedProviders by viewModel.savedProviders.collectAsStateWithLifecycle()
    val activeProviderId by viewModel.activeProviderId.collectAsStateWithLifecycle()
    val isFetchingModels by viewModel.isFetchingModels.collectAsStateWithLifecycle()
    val liveState by viewModel.liveState.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMsg) {
        snackbarMsg?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeSnackbar()
        }
    }

    // Re-check system permission/service state whenever we come back from Android settings.
    var refreshTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val a11yConnected = remember(refreshTick) { viewModel.isAccessibilityServiceConnected() }
    val overlayGranted = remember(refreshTick) { Settings.canDrawOverlays(context) }
    val micGranted = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val notifGranted = remember(refreshTick) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    val activeProfile = savedProviders.firstOrNull { it.id == activeProviderId } ?: savedProviders.firstOrNull()

    var baseUrlInput by rememberSaveable {
        mutableStateOf(
            viewModel.getSavedApiBaseUrl().ifBlank { OpenCodePresetBaseUrl }
        )
    }
    var modelIdInput by rememberSaveable {
        mutableStateOf(
            settings.modelId.ifBlank { OpenCodePresetDefaultModel }
        )
    }
    var apiKeyInput by rememberSaveable { mutableStateOf("") }
    var hasLocalEdits by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(settings.customBaseUrl, settings.modelId) {
        if (!hasLocalEdits) {
            if (settings.customBaseUrl.isNotBlank()) baseUrlInput = settings.customBaseUrl
            if (settings.modelId.isNotBlank()) modelIdInput = settings.modelId
        }
    }

    var pendingLiveStart by remember { mutableStateOf(false) }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        refreshTick++
        if (pendingLiveStart) {
            pendingLiveStart = false
            // Voice just stays off when denied; Live still runs without the mic.
            if (granted || Settings.canDrawOverlays(context)) {
                LiveOverlayService.start(context)
            }
        }
    }

    val overlayLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        refreshTick++
        if (pendingLiveStart) {
            val micNow = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            if (!micNow) {
                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } else if (Settings.canDrawOverlays(context)) {
                pendingLiveStart = false
                LiveOverlayService.start(context)
            } else {
                pendingLiveStart = false
                viewModel.postMessage("Display over other apps permission is required for Live.")
            }
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        refreshTick++
    }

    val openA11ySettings = {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        Unit
    }

    val requestOverlay = {
        runCatching {
            overlayLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
            )
        }.onFailure {
            viewModel.postMessage("Open Android Settings > Display over other apps and allow Skydive.")
        }
        Unit
    }

    val hasProvider = activeProfile != null ||
        (settings.modelId.isNotBlank() && settings.customBaseUrl.isNotBlank())
    val canStart = settings.accessibilityUserConsent && a11yConnected && hasProvider && overlayGranted

    val startOrStopLive = {
        if (liveState.active) {
            LiveOverlayService.stop(context)
        } else {
            when {
                !settings.accessibilityUserConsent ->
                    viewModel.postMessage("Turn on Screen access consent first.")
                !a11yConnected -> {
                    viewModel.postMessage("Enable Skydive in Android Accessibility settings.")
                    openA11ySettings()
                }
                !hasProvider ->
                    viewModel.postMessage("Save a model provider first.")
                !overlayGranted -> {
                    pendingLiveStart = true
                    requestOverlay()
                }
                !micGranted -> {
                    pendingLiveStart = true
                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
                else -> LiveOverlayService.start(context)
            }
        }
        Unit
    }

    val quickEnabled = (apiKeyInput.isNotBlank() || viewModel.hasApiFallback() ||
        OpenAiCompatibleModelProvider.isLocalEndpointUrl(baseUrlInput)) &&
        baseUrlInput.isNotBlank() && modelIdInput.isNotBlank()

    Scaffold(
        containerColor = tokens.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "SKYDIVE",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = tokens.primaryText
                    )
                    Text(
                        text = "Sees your screen. Talks. Acts. Floats over any app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.secondaryText
                    )
                }
                Surface(
                    color = tokens.primaryAccent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.5f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (liveState.active) tokens.primaryAccent else tokens.mutedText)
                        )
                        Text(
                            text = if (liveState.active) "LIVE" else "OFF",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (liveState.active) tokens.primaryAccent else tokens.secondaryText,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }
            }

            // MODEL PROVIDER
            SwissSectionHeader(title = "Model Provider", trailingText = "OpenAI-compatible")
            SwissSurfaceCard(padding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProviderRegistryStore.builtInPresets.forEach { preset ->
                            val selected = baseUrlInput.trimEnd('/') == preset.baseUrl.trimEnd('/')
                            Fluent2Chip(
                                label = preset.name,
                                selected = selected,
                                onClick = {
                                    hasLocalEdits = true
                                    baseUrlInput = preset.baseUrl
                                    modelIdInput = preset.defaultModelId
                                }
                            )
                        }
                    }

                    Fluent2TextField(
                        value = baseUrlInput,
                        onValueChange = {
                            hasLocalEdits = true
                            baseUrlInput = it
                        },
                        label = "Base URL",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Fluent2TextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = if (viewModel.hasApiFallback()) "API Key (saved — leave blank to keep)" else "API Key",
                        leadingIcon = {
                            Icon(
                                PhosphorIcons.Regular.Key,
                                contentDescription = null,
                                tint = tokens.secondaryText,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Fluent2TextField(
                        value = modelIdInput,
                        onValueChange = {
                            hasLocalEdits = true
                            modelIdInput = it
                        },
                        label = "Model ID",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (baseUrlInput.contains("opencode.ai", ignoreCase = true)) {
                        Text(
                            text = "Free key: opencode.ai/auth · free models end in -free (deepseek-v4.1-flash-free, mimo-v2.6-flash-free, nemotron-3.5-super-vl-free…)",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.secondaryText
                        )
                    }

                    SwissPrimaryButton(
                        text = if (isFetchingModels) "Connecting…" else "Save Provider",
                        onClick = {
                            hasLocalEdits = false
                            viewModel.saveApiFallback(
                                apiKey = apiKeyInput,
                                baseUrl = baseUrlInput.trim(),
                                modelId = modelIdInput.trim(),
                                isCustom = true
                            )
                            apiKeyInput = ""
                        },
                        enabled = quickEnabled && !isFetchingModels,
                        icon = PhosphorIcons.Regular.LockSimple,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("skydive_save_provider_button")
                    )

                    if (activeProfile != null) {
                        Text(
                            text = "Active: ${activeProfile.name} · ${activeProfile.selectedModelId}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.primaryAccent
                        )
                        if (activeProfile.modelIds.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                activeProfile.modelIds.forEach { id ->
                                    Fluent2Chip(
                                        label = id,
                                        selected = id == activeProfile.selectedModelId,
                                        onClick = {
                                            hasLocalEdits = false
                                            viewModel.selectModelIdForProvider(activeProfile.id, id)
                                        }
                                    )
                                }
                            }
                        }
                        if (savedProviders.size > 1) {
                            SwissDivider()
                            Text(
                                text = "Saved providers",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.secondaryText
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                savedProviders.forEach { profile ->
                                    Fluent2Chip(
                                        label = profile.name,
                                        selected = profile.id == activeProviderId,
                                        onClick = {
                                            hasLocalEdits = false
                                            viewModel.activateSavedProvider(profile.id)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ACCESS
            SwissSectionHeader(title = "Access")
            SwissSurfaceCard(padding = PaddingValues(0.dp)) {
                SwissSettingRow(
                    icon = PhosphorIcons.Regular.Eye,
                    title = "Screen access consent",
                    description = "Reads visible non-password text and screenshots only while Live is on",
                    trailing = {
                        Fluent2Switch(
                            checked = settings.accessibilityUserConsent,
                            onCheckedChange = { viewModel.setAccessibilityConsent(it) },
                            modifier = Modifier.testTag("skydive_consent_switch")
                        )
                    }
                )
                SwissDivider()
                SwissSettingRow(
                    icon = PhosphorIcons.Regular.HandTap,
                    title = "Accessibility service",
                    description = "Tap, type, scroll and read the screen",
                    currentValue = if (a11yConnected) "Connected" else "Not enabled",
                    trailing = {
                        SwissOutlinedButton(
                            text = if (a11yConnected) "Settings" else "Enable",
                            onClick = openA11ySettings,
                            modifier = Modifier.testTag("skydive_a11y_button")
                        )
                    }
                )
                SwissDivider()
                SwissSettingRow(
                    icon = PhosphorIcons.Regular.SlidersHorizontal,
                    title = "Display over other apps",
                    description = "Floating LIVE pill, captions and ink hints",
                    currentValue = if (overlayGranted) "Allowed" else "Not allowed",
                    trailing = {
                        SwissOutlinedButton(
                            text = if (overlayGranted) "Settings" else "Allow",
                            onClick = requestOverlay,
                            modifier = Modifier.testTag("skydive_overlay_button")
                        )
                    }
                )
                SwissDivider()
                SwissSettingRow(
                    icon = PhosphorIcons.Regular.Microphone,
                    title = "Microphone",
                    description = "Talk to Live instead of typing",
                    currentValue = if (micGranted) "Allowed" else "Not allowed",
                    trailing = {
                        if (!micGranted) {
                            SwissOutlinedButton(
                                text = "Allow",
                                onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                modifier = Modifier.testTag("skydive_mic_button")
                            )
                        } else {
                            Text(
                                text = "On",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.primaryAccent
                            )
                        }
                    }
                )
                SwissDivider()
                SwissSettingRow(
                    icon = PhosphorIcons.Regular.Bell,
                    title = "Notifications",
                    description = "Required for the ongoing Live notification",
                    currentValue = if (notifGranted) "Allowed" else "Not allowed",
                    trailing = {
                        if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            SwissOutlinedButton(
                                text = "Allow",
                                onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                modifier = Modifier.testTag("skydive_notif_button")
                            )
                        } else {
                            Text(
                                text = "On",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.primaryAccent
                            )
                        }
                    }
                )
            }

            // LIVE OPTIONS
            SwissSectionHeader(title = "Live Options")
            SwissSurfaceCard(padding = PaddingValues(0.dp)) {
                SwissSettingRow(
                    icon = PhosphorIcons.Regular.Microphone,
                    title = "Hands-free voice",
                    description = "Keep the mic listening while Live is active",
                    trailing = {
                        Fluent2Switch(
                            checked = liveState.voiceEnabled,
                            onCheckedChange = { viewModel.setLiveVoiceEnabled(it) }
                        )
                    }
                )
                SwissDivider()
                SwissSettingRow(
                    icon = PhosphorIcons.Regular.Eye,
                    title = "Watch screen",
                    description = "Offer a short hint when the screen changes",
                    trailing = {
                        Fluent2Switch(
                            checked = liveState.watchEnabled,
                            onCheckedChange = { viewModel.setLiveWatchEnabled(it) }
                        )
                    }
                )
                SwissDivider()
                SwissSettingRow(
                    icon = PhosphorIcons.Regular.Play,
                    title = "Speak replies",
                    description = "Read answers aloud",
                    trailing = {
                        Fluent2Switch(
                            checked = liveState.speakReplies,
                            onCheckedChange = { viewModel.setLiveSpeakReplies(it) }
                        )
                    }
                )
            }

            Spacer(Modifier.height(2.dp))

            val startBlockReason = when {
                !settings.accessibilityUserConsent -> "Turn on Screen access consent"
                !a11yConnected -> "Enable the Accessibility service"
                !hasProvider -> "Save a model provider"
                !overlayGranted -> "Allow Display over other apps"
                else -> null
            }

            SwissPrimaryButton(
                text = when {
                    liveState.active -> "STOP LIVE"
                    else -> "START LIVE"
                },
                onClick = startOrStopLive,
                enabled = liveState.active || canStart,
                icon = if (liveState.active) null else PhosphorIcons.Regular.Play,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("skydive_start_live_button")
            )

            Text(
                text = when {
                    liveState.active -> "Live is running. Use the floating pill over other apps; stop it here or from the pill."
                    startBlockReason != null -> "To start: $startBlockReason."
                    else -> "Ready. Tap START LIVE, then switch to any app — the pill floats on top."
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (liveState.active) tokens.primaryAccent else tokens.secondaryText,
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }
    }
}

private const val OpenCodePresetBaseUrl = "https://opencode.ai/inference/openai/v1"
private const val OpenCodePresetDefaultModel = "deepseek-v4.1-flash-free"
