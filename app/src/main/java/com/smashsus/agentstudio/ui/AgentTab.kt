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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.smashsus.agentstudio.data.ModelPalette
import com.smashsus.agentstudio.data.Provider
import com.smashsus.agentstudio.overlay.AgentOverlayService

@Composable
fun AgentTab(
    running: Boolean,
    activeProvider: Provider?,
    palette: ModelPalette,
    onOpenModels: () -> Unit,
    onOpenOverlay: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val accent = LocalAccent.current
    val onAccent = LocalOnAccent.current
    val paletteStops = palette.composeColors()
    val heroRevealKey = "${palette.id}:${activeProvider?.id}"

    var refreshTick by remember { mutableIntStateOf(0) }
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
            .padding(horizontal = 18.dp)
            .navigationBarsPadding()
    ) {
        Spacer(Modifier.height(14.dp))
        PageHeader(overline = "AGENT STUDIO", title = "Command") {
            StatusCapsule(
                text = if (running) "RUNNING" else "IDLE",
                color = if (running) Success else Muted
            )
        }
        Spacer(Modifier.height(18.dp))

        GlassCard(shape = RoundedCornerShape(30.dp), padding = PaddingValues(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "ON-DEVICE SCREEN CONTROL",
                        color = Muted,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        letterSpacing = 1.2.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "PALETTE ${palette.label.uppercase()}",
                        color = accent,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        letterSpacing = 1.0.sp,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.width(10.dp))
                GooeyPlus(
                    palette = palette,
                    animated = true,
                    revealKey = heroRevealKey,
                    modifier = Modifier.size(46.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Tell your phone\nwhat to do.",
                color = InkText,
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.Bold,
                fontSize = 36.sp,
                lineHeight = 38.sp,
                letterSpacing = (-1).sp
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Connect an OpenAI-compatible model. The agent reads the visible screen, decides the next move and operates apps through Android Accessibility.",
                color = SoftText,
                fontFamily = SpaceGrotesk,
                fontSize = 14.sp,
                lineHeight = 21.sp
            )
            Spacer(Modifier.height(18.dp))
            val buttonShape = RoundedCornerShape(20.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(buttonShape)
                    .then(
                        if (running) Modifier.background(Color(0x26FFFFFF))
                        else Modifier.background(Brush.horizontalGradient(paletteStops))
                    )
                    .then(if (running) Modifier.border(1.dp, Color(0x47FFFFFF), buttonShape) else Modifier)
                    .clickable(onClick = onStartOrStop),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (running) {
                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(Danger))
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        text = if (running) "Stop agent" else "Start agent",
                        color = if (running) InkText else onAccent,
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
        }

        notice?.let { message ->
            Spacer(Modifier.height(12.dp))
            NoticeStrip(message)
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel("SETUP", "$readyCount of 3 ready")
        Spacer(Modifier.height(6.dp))
        GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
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
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel("FLOATING CONSOLE")
        Spacer(Modifier.height(6.dp))
        GlassCard(padding = PaddingValues(16.dp)) {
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
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel("WHAT IT CAN DO")
        Spacer(Modifier.height(6.dp))
        GlassCard {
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
        }

        Spacer(Modifier.height(18.dp))
        Text(
            text = "Screens and commands are sent to the provider you select. The agent can make mistakes; review its actions and stop it from the console, the notification or this screen.",
            color = Muted,
            fontFamily = SpaceGrotesk,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Spacer(Modifier.height(118.dp))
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
    val accent = LocalAccent.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = number,
            color = if (active) Success else accent,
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
