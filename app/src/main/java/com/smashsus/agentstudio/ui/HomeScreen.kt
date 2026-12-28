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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smashsus.agentstudio.accessibility.AgentAccessibilityService
import com.smashsus.agentstudio.data.AgentStore
import com.smashsus.agentstudio.overlay.AgentOverlayService
import com.smashsus.agentstudio.overlay.OverlayRuntime

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    val store = remember { AgentStore(context) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current

    val initialConfig = remember { store.load() }
    var baseUrl by rememberSaveable { mutableStateOf(initialConfig.baseUrl) }
    var modelId by rememberSaveable { mutableStateOf(initialConfig.model) }
    var apiKeyInput by rememberSaveable { mutableStateOf("") }
    var savedConfig by remember { mutableStateOf(initialConfig) }
    var notice by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var pendingStart by remember { mutableStateOf(false) }

    val running by OverlayRuntime.running.collectAsStateWithLifecycle()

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

    val openAccessibilitySettings: () -> Unit = {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }.onFailure {
            notice = "Open Android Settings > Accessibility > Installed apps > Agent Studio."
        }
    }

    val overlayLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshTick++
        notice = if (Settings.canDrawOverlays(context)) {
            "Overlay access allowed. Tap Start agent."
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

    fun saveProvider(showNotice: Boolean): Boolean {
        val error = store.validationError(baseUrl, modelId, apiKeyInput)
        if (error != null) {
            notice = error
            return false
        }
        focusManager.clearFocus()
        savedConfig = store.save(baseUrl, modelId, apiKeyInput)
        apiKeyInput = ""
        if (showNotice) notice = "Model connection saved. The API key is encrypted on this device."
        return true
    }

    val onStartOrStop: () -> Unit = {
        if (running) {
            AgentOverlayService.stop(context)
            notice = "Agent stopped."
        } else if (saveProvider(false)) {
            when {
                !AgentAccessibilityService.isConnected() -> {
                    notice = "Turn on Agent Studio under Accessibility, then come back and tap Start."
                    openAccessibilitySettings()
                }
                !Settings.canDrawOverlays(context) -> {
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
    }

    val readyCount = listOf(screenAccess, overlayAccess, savedConfig.isComplete).count { it }

    Box(modifier = Modifier.fillMaxSize().background(Ink)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(22.dp))
            Header()

            Spacer(Modifier.height(38.dp))
            Text(
                text = "Tell your phone\nwhat to do.",
                color = InkText,
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.Bold,
                fontSize = 42.sp,
                lineHeight = 44.sp,
                letterSpacing = (-1.2).sp
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Agent Studio reads the screen and operates apps for you through Android Accessibility. Connect an OpenAI-compatible model, type a command, and watch every tap.",
                color = SoftText,
                fontFamily = SpaceGrotesk,
                fontSize = 15.sp,
                lineHeight = 22.sp
            )

            Spacer(Modifier.height(26.dp))
            StatusStrip(screenAccess = screenAccess, overlayAccess = overlayAccess, modelReady = savedConfig.isComplete)

            if (running) {
                Spacer(Modifier.height(20.dp))
                RunningNote()
            }

            Spacer(Modifier.height(28.dp))
            SectionTitle(title = "SETUP", trailing = "$readyCount of 3 ready")
            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Panel)
                    .border(1.dp, Border, RoundedCornerShape(18.dp))
            ) {
                SetupRow(
                    number = "01",
                    title = "Screen access",
                    subtitle = if (screenAccess) {
                        "Accessibility service is on. Password fields stay excluded."
                    } else {
                        "Reads visible controls and performs taps, typing and scrolling."
                    },
                    active = screenAccess,
                    actionLabel = if (screenAccess) "MANAGE" else "ENABLE",
                    onAction = openAccessibilitySettings
                )
                Hairline()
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
                    onAction = {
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
                )
            }

            Spacer(Modifier.height(26.dp))
            SectionTitle(
                title = "MODEL CONNECTION",
                trailing = if (savedConfig.isComplete) "READY" else "NOT SET",
                trailingColor = if (savedConfig.isComplete) Success else Muted
            )
            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Panel)
                    .border(1.dp, Border, RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                AgentField(
                    label = "API ENDPOINT",
                    value = baseUrl,
                    onValueChange = { baseUrl = it; notice = null },
                    placeholder = "https://api.openai.com/v1",
                    mono = true,
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next
                )
                Spacer(Modifier.height(14.dp))
                AgentField(
                    label = "MODEL",
                    value = modelId,
                    onValueChange = { modelId = it; notice = null },
                    placeholder = "Model ID, e.g. gpt-4.1-mini",
                    mono = true,
                    imeAction = ImeAction.Next
                )
                Spacer(Modifier.height(14.dp))
                AgentField(
                    label = "API KEY",
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it; notice = null },
                    placeholder = if (store.hasStoredKey()) "Saved. Leave blank to keep it." else "sk-…",
                    mono = true,
                    secret = true,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                    onDone = { saveProvider(true) }
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Encrypted with Android Keystore and sent only to this endpoint.",
                        color = Muted,
                        fontFamily = SpaceGrotesk,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(10.dp))
                    PillButton(
                        text = "SAVE",
                        onClick = { saveProvider(true) },
                        filled = false,
                        accent = Accent
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            ActionButton(
                text = if (running) "Stop agent" else "Start agent",
                onClick = onStartOrStop,
                background = if (running) PanelRaised else Accent,
                foreground = if (running) InkText else OnAccent,
                borderColor = if (running) BorderBright else null
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (running) {
                    "The console is on your screen. Switch to any app, tap the console, and type what you want done."
                } else {
                    "Starts a floating console. Type a command there and the agent takes over from the first tap."
                },
                color = Muted,
                fontFamily = SpaceGrotesk,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            )

            notice?.let { message ->
                Spacer(Modifier.height(12.dp))
                Text(
                    text = message,
                    color = Warn,
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PanelRaised)
                        .padding(horizontal = 14.dp, vertical = 11.dp)
                )
            }

            Spacer(Modifier.height(30.dp))
            Text(
                text = "WHAT IT CAN DO",
                color = Muted,
                fontFamily = JetBrainsMono,
                fontSize = 10.sp,
                letterSpacing = 1.4.sp
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Tap and long-press controls, type into fields, submit searches, scroll, navigate Back / Home / Recents, open installed apps and launch links.",
                color = SoftText,
                fontFamily = SpaceGrotesk,
                fontSize = 14.sp,
                lineHeight = 21.sp
            )

            Spacer(Modifier.height(22.dp))
            Hairline()
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Screens and commands are sent to the model endpoint you configure. The agent can make mistakes and act faster than you can read; review what it is doing and stop it with the × on the console.",
                color = Muted,
                fontFamily = SpaceGrotesk,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
            Spacer(Modifier.height(34.dp))
        }
    }
}

@Composable
private fun Header() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(28.dp).clip(RoundedCornerShape(7.dp)).background(Accent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "A",
                color = OnAccent,
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = "AGENT STUDIO",
            color = InkText,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            letterSpacing = 1.8.sp
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = "ANDROID",
            color = Muted,
            fontFamily = JetBrainsMono,
            fontSize = 10.sp,
            letterSpacing = 1.4.sp
        )
    }
}

@Composable
private fun StatusStrip(screenAccess: Boolean, overlayAccess: Boolean, modelReady: Boolean) {
    Column {
        Hairline()
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusCell(label = "SCREEN", value = if (screenAccess) "ON" else "OFF", ok = screenAccess, modifier = Modifier.weight(1f))
            StatusDivider()
            StatusCell(label = "OVERLAY", value = if (overlayAccess) "ALLOWED" else "OFF", ok = overlayAccess, modifier = Modifier.weight(1f))
            StatusDivider()
            StatusCell(label = "MODEL", value = if (modelReady) "READY" else "NOT SET", ok = modelReady, modifier = Modifier.weight(1f))
        }
        Hairline()
    }
}

@Composable
private fun StatusCell(label: String, value: String, ok: Boolean, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(horizontal = 10.dp)) {
        Text(
            text = label,
            color = Muted,
            fontFamily = JetBrainsMono,
            fontSize = 9.sp,
            letterSpacing = 1.2.sp
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            color = if (ok) Success else SoftText,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 0.6.sp
        )
    }
}

@Composable
private fun StatusDivider() {
    Box(Modifier.width(1.dp).height(28.dp).background(Border))
}

@Composable
private fun SectionTitle(title: String, trailing: String, trailingColor: Color = Muted) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = InkText,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            letterSpacing = 1.4.sp
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = trailing,
            color = trailingColor,
            fontFamily = JetBrainsMono,
            fontSize = 10.sp,
            letterSpacing = 0.9.sp
        )
    }
}

@Composable
private fun SetupRow(
    number: String,
    title: String,
    subtitle: String,
    active: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = number,
            color = if (active) Success else Accent,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            letterSpacing = 0.8.sp,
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
        Spacer(Modifier.width(12.dp))
        PillButton(
            text = actionLabel,
            onClick = onAction,
            filled = !active,
            accent = Accent
        )
    }
}

@Composable
private fun PillButton(text: String, onClick: () -> Unit, filled: Boolean, accent: Color) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .widthIn(min = 68.dp)
            .clip(shape)
            .background(if (filled) accent else Color.Transparent)
            .then(if (filled) Modifier else Modifier.border(1.dp, BorderBright, shape))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (filled) OnAccent else InkText,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            letterSpacing = 0.8.sp
        )
    }
}

@Composable
private fun ActionButton(
    text: String,
    onClick: () -> Unit,
    background: Color,
    foreground: Color,
    borderColor: Color?
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(shape)
            .background(background)
            .then(if (borderColor != null) Modifier.border(1.dp, borderColor, shape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = foreground,
            fontFamily = SpaceGrotesk,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            letterSpacing = 0.1.sp
        )
    }
}

@Composable
private fun AgentField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    mono: Boolean = false,
    secret: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    onDone: (() -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = Muted,
            fontFamily = JetBrainsMono,
            fontSize = 10.sp,
            letterSpacing = 1.2.sp
        )
        Spacer(Modifier.height(7.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                color = InkText,
                fontFamily = if (mono) JetBrainsMono else SpaceGrotesk,
                fontSize = 14.sp
            ),
            cursorBrush = SolidColor(Accent),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = imeAction
            ),
            keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PanelRaised)
                        .border(1.dp, Border, RoundedCornerShape(12.dp))
                        .padding(horizontal = 13.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = Muted.copy(alpha = 0.75f),
                            fontFamily = if (mono) JetBrainsMono else SpaceGrotesk,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                    innerTextField()
                }
            }
        )
    }
}

@Composable
private fun RunningNote() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF1D241B))
            .border(1.dp, Color(0xFF36452D), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(Success))
        Spacer(Modifier.width(10.dp))
        Text(
            text = "Agent overlay is live on screen.",
            color = InkText,
            fontFamily = SpaceGrotesk,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp
        )
    }
}

@Composable
private fun Hairline() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Border))
}
