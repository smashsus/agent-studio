package com.smashsus.agentstudio.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.smashsus.agentstudio.accessibility.AgentAccessibilityService
import com.smashsus.agentstudio.data.Provider
import com.smashsus.agentstudio.data.Routine
import com.smashsus.agentstudio.overlay.AgentOverlayService

@Composable
fun AgentTab(
    running: Boolean,
    activeProvider: Provider?,
    loadRoutines: () -> List<Routine>,
    onDeleteRoutine: (String) -> Unit,
    onOpenModels: () -> Unit,
    onOpenOverlay: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val startInteraction = remember { MutableInteractionSource() }
    val startScale = rememberPressScale(startInteraction)

    var refreshTick by remember { mutableIntStateOf(0) }
    var routinesVersion by remember { mutableIntStateOf(0) }
    var pendingStart by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val screenAccess = remember(refreshTick) { AgentAccessibilityService.isConnected() }
    val overlayAccess = remember(refreshTick) { Settings.canDrawOverlays(context) }
    val notificationsAllowed = remember(refreshTick) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }
    val active = activeProvider
    val routines = remember(refreshTick, routinesVersion, active?.id) { loadRoutines() }
    val embeddingReady = active?.embeddingReady == true
    val modelReady = active?.isComplete == true
    val readyCount = listOf(screenAccess, overlayAccess, modelReady).count { it }

    val overlayLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshTick++
        notice = if (Settings.canDrawOverlays(context)) {
            "Display over other apps is allowed. Tap Start agent."
        } else {
            "Overlay access is still off."
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        refreshTick++
        if (pendingStart) {
            pendingStart = false
            notice = null
            AgentOverlayService.start(context)
        }
    }

    fun openAccessibility() {
        notice = "Turn on Agent Studio under Accessibility, then come back and tap Start agent."
        runCatching {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }.onFailure {
            notice = "Open Android Settings > Accessibility > Installed apps > Agent Studio."
        }
    }

    fun openOverlaySettings() {
        notice = "Allow Display over other apps, then tap Start agent again."
        runCatching {
            overlayLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
            )
        }.onFailure {
            notice = "Open Android Settings > Apps > Agent Studio > Display over other apps."
        }
    }

    val onStartOrStop: () -> Unit = {
        when {
            running -> {
                AgentOverlayService.stop(context)
                notice = "Agent stopped."
            }
            !modelReady -> {
                notice = "Add and activate a model provider first."
                onOpenModels()
            }
            !AgentAccessibilityService.isConnected() -> openAccessibility()
            !Settings.canDrawOverlays(context) -> openOverlaySettings()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsAllowed -> {
                pendingStart = true
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> {
                notice = null
                AgentOverlayService.start(context)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
    ) {
        Spacer(Modifier.height(14.dp))
        PageHeader(overline = "AGENT STUDIO", title = "Command") {
            StatusCapsule(
                text = if (running) "RUNNING" else "IDLE",
                color = if (running) InkText else Muted
            )
        }
        Spacer(Modifier.height(22.dp))

        Text(
            text = "ON-DEVICE SCREEN CONTROL",
            color = Muted,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            letterSpacing = 1.2.sp
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Tell your phone\nwhat to do.",
            color = InkText,
            fontFamily = SpaceGrotesk,
            fontWeight = FontWeight.Bold,
            fontSize = 38.sp,
            lineHeight = 40.sp,
            letterSpacing = (-1.1).sp
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Connect an OpenAI-compatible model. The agent reads the visible screen, decides the next move and operates apps through Android Accessibility.",
            color = SoftText,
            fontFamily = SpaceGrotesk,
            fontSize = 14.sp,
            lineHeight = 21.sp
        )
        Spacer(Modifier.height(20.dp))
        val buttonShape = RoundedCornerShape(18.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { scaleX = startScale; scaleY = startScale }
                .height(58.dp)
                .clip(buttonShape)
                .background(if (running) SoftFill else InkText)
                .clickable(
                    interactionSource = startInteraction,
                    indication = null,
                    onClick = onStartOrStop
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (running) {
                    Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(Danger))
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = if (running) "Stop agent" else "Start agent",
                    color = if (running) InkText else OnAccent,
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (running) {
                "The console is on your screen. Switch to any app, open the console and type a command."
            } else {
                "Starts the floating console. Type a command there and the agent takes over from the first tap."
            },
            color = Muted,
            fontFamily = SpaceGrotesk,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        notice?.let { message ->
            Spacer(Modifier.height(12.dp))
            NoticeStrip(message)
        }

        Spacer(Modifier.height(26.dp))
        GlassDivider()
        Spacer(Modifier.height(22.dp))
        SectionLabel("SETUP", "$readyCount of 3 ready")
        Spacer(Modifier.height(8.dp))
        SetupRow(
            number = "01",
            title = "Screen access",
            subtitle = if (screenAccess) {
                "Accessibility service is on. Password fields are skipped."
            } else {
                "Reads visible controls and performs taps, typing and scrolling."
            },
            active = screenAccess,
            actionLabel = if (screenAccess) "MANAGE" else "ENABLE",
            onClick = { openAccessibility() }
        )
        GlassDivider()
        SetupRow(
            number = "02",
            title = "Display over other apps",
            subtitle = if (overlayAccess) {
                "The floating console can sit above the app being controlled."
            } else {
                "Lets the console and command box stay visible over other apps."
            },
            active = overlayAccess,
            actionLabel = if (overlayAccess) "MANAGE" else "ALLOW",
            onClick = { openOverlaySettings() }
        )
        GlassDivider()
        SetupRow(
            number = "03",
            title = "Model provider",
            subtitle = when {
                active == null -> "No provider saved yet. Add an OpenAI-compatible endpoint."
                active.isComplete -> "${active.displayName} / ${active.model}"
                else -> "${active.displayName} is missing its endpoint, model or key."
            },
            active = modelReady,
            actionLabel = if (modelReady) "MODELS" else "SET UP",
            onClick = onOpenModels
        )

        Spacer(Modifier.height(22.dp))
        GlassDivider()
        Spacer(Modifier.height(22.dp))
        SectionLabel("FLOATING CONSOLE")
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Look, size and position",
                    color = InkText,
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "Tune width, opacity, corner radius, accent color and auto-collapse.",
                    color = Muted,
                    fontFamily = SpaceGrotesk,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
            Spacer(Modifier.width(10.dp))
            TagButton(text = "CUSTOMIZE", onClick = onOpenOverlay)
        }

        Spacer(Modifier.height(22.dp))
        GlassDivider()
        Spacer(Modifier.height(22.dp))
        SectionLabel("WHAT IT CAN DO")
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Tap and long-press controls, type into fields, submit searches, scroll, navigate Back / Home / Recents, open installed apps and launch links.",
            color = SoftText,
            fontFamily = SpaceGrotesk,
            fontSize = 14.sp,
            lineHeight = 21.sp
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            InfoChip("TAP")
            InfoChip("TYPE")
            InfoChip("SCROLL")
            InfoChip("OPEN APP")
        }

        Spacer(Modifier.height(22.dp))
        GlassDivider()
        Spacer(Modifier.height(22.dp))
        SectionLabel("MEMORY", if (embeddingReady) "ON" else "OFF")
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (embeddingReady) {
                "Loop detection and routine recall use ${active?.embedModel.orEmpty()}. Each command and screen label is embedded to spot stuck screens and to replay plans from similar past commands."
            } else {
                "Add an embedding model such as nomic-embed-text to the active provider to turn on loop detection and routine recall. The agent works the same without it."
            },
            color = SoftText,
            fontFamily = SpaceGrotesk,
            fontSize = 14.sp,
            lineHeight = 21.sp
        )
        if (!embeddingReady) {
            Spacer(Modifier.height(10.dp))
            TagButton(text = "ADD EMBEDDING MODEL", onClick = onOpenModels)
        }
        if (routines.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            SectionLabel("SAVED ROUTINES", "${routines.size} ON DEVICE")
            Spacer(Modifier.height(4.dp))
            routines.asReversed().forEach { routine ->
                RoutineRow(routine = routine, onDelete = {
                    onDeleteRoutine(routine.id)
                    routinesVersion++
                })
                GlassDivider()
            }
        }

        Spacer(Modifier.height(22.dp))
        GlassDivider()
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Screens and commands are sent to the provider you select. Saved routines stay on this device. The agent can make mistakes; review its actions and stop it from the console, the notification or this screen.",
            color = Muted,
            fontFamily = SpaceGrotesk,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )
        Spacer(Modifier.height(118.dp))
    }
}

@Composable
private fun RoutineRow(routine: Routine, onDelete: () -> Unit) {
    var confirming by remember(routine.id) { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = routine.command,
                color = InkText,
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 2
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "${routine.steps.size} steps, used ${routine.uses}x",
                color = Muted,
                fontFamily = JetBrainsMono,
                fontSize = 11.sp
            )
        }
        Spacer(Modifier.width(10.dp))
        if (confirming) {
            TagButton(text = "CANCEL", onClick = { confirming = false })
            Spacer(Modifier.width(6.dp))
            TagButton(
                text = "REMOVE",
                onClick = {
                    confirming = false
                    onDelete()
                },
                danger = true
            )
        } else {
            TagButton(text = "DELETE", onClick = { confirming = true })
        }
    }
}

@Composable
private fun SetupRow(
    number: String,
    title: String,
    subtitle: String,
    active: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = number,
            color = if (active) InkText else Muted,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            modifier = Modifier.width(28.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = InkText,
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = subtitle,
                color = Muted,
                fontFamily = SpaceGrotesk,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
        Spacer(Modifier.width(10.dp))
        TagButton(text = actionLabel, onClick = onClick, filled = !active)
    }
}
