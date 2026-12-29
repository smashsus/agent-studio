package com.smashsus.agentstudio.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smashsus.agentstudio.data.AgentStore
import com.smashsus.agentstudio.data.ModelPalette
import com.smashsus.agentstudio.data.OverlaySettings
import com.smashsus.agentstudio.data.OverlaySettingsStore
import com.smashsus.agentstudio.overlay.OverlayRuntime

enum class AppTab(val label: String, val glyph: TabIconKind) {
    Agent("AGENT", TabIconKind.Agent),
    Models("MODELS", TabIconKind.Models),
    Overlay("OVERLAY", TabIconKind.Overlay),
    Prompt("PROMPT", TabIconKind.Prompt)
}

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    val store = remember { AgentStore(context) }
    val overlayStore = remember { OverlaySettingsStore(context) }
    var tab by rememberSaveable { mutableStateOf(AppTab.Agent) }
    var providers by remember { mutableStateOf(store.providers()) }
    var activeProvider by remember { mutableStateOf(store.activeProvider()) }
    var overlaySettings by remember { mutableStateOf(overlayStore.load()) }
    var editorOpen by remember { mutableStateOf(false) }
    val running by OverlayRuntime.running.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        OverlayRuntime.setSettings(overlayStore.load())
    }

    // The app chrome stays black and white. The active model's palette is only pushed to the
    // floating console and shown in the Overlay tab preview.
    val palette = remember(activeProvider) {
        activeProvider?.let { ModelPalette.forModel(it.model, it.baseUrl) } ?: ModelPalette.DEFAULT
    }
    LaunchedEffect(palette) {
        OverlayRuntime.setPalette(palette)
    }

    fun refreshProviders() {
        providers = store.providers()
        activeProvider = store.activeProvider()
    }

    fun applyOverlay(next: OverlaySettings) {
        val clean = next.sanitized()
        overlaySettings = clean
        overlayStore.save(clean)
        OverlayRuntime.setSettings(clean)
    }

    Box(Modifier.fillMaxSize().background(Ink)) {
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                val direction = if (forward) 1 else -1
                (
                    fadeIn(animationSpec = tween(durationMillis = 200, delayMillis = 30)) +
                        slideInHorizontally(animationSpec = tween(durationMillis = 260)) { width ->
                            (width * 0.05f * direction).toInt()
                        }
                    ) togetherWith (
                    fadeOut(animationSpec = tween(durationMillis = 130)) +
                        slideOutHorizontally(animationSpec = tween(durationMillis = 150)) { width ->
                            (-width * 0.04f * direction).toInt()
                        }
                    )
            },
            label = "tab",
            modifier = Modifier.fillMaxSize()
        ) { current ->
            when (current) {
                AppTab.Agent -> AgentTab(
                    running = running,
                    activeProvider = activeProvider,
                    loadRoutines = { store.routines() },
                    onDeleteRoutine = { id -> store.deleteRoutine(id) },
                    onOpenModels = { tab = AppTab.Models },
                    onOpenOverlay = { tab = AppTab.Overlay }
                )
                AppTab.Models -> ModelsTab(
                    providers = providers,
                    activeId = activeProvider?.id,
                    onEditorOpenChange = { editorOpen = it },
                    onActivate = { id ->
                        store.setActive(id)
                        refreshProviders()
                    },
                    onDelete = { id ->
                        store.delete(id)
                        refreshProviders()
                    },
                    onSave = { provider ->
                        store.upsert(provider)
                        refreshProviders()
                    }
                )
                AppTab.Overlay -> OverlayTab(
                    settings = overlaySettings,
                    palette = palette,
                    running = running,
                    onChange = { applyOverlay(it) }
                )
                AppTab.Prompt -> PromptTab()
            }
        }

        if (!(tab == AppTab.Models && editorOpen)) {
            Dock(
                current = tab,
                onSelect = { tab = it },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
private fun Dock(
    current: AppTab,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Ink)
            .navigationBarsPadding()
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppTab.entries.forEach { item ->
                DockItem(
                    item = item,
                    selected = item == current,
                    onClick = { onSelect(item) }
                )
            }
        }
    }
}

@Composable
private fun RowScope.DockItem(
    item: AppTab,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction)
    Column(
        modifier = Modifier
            .weight(1f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(if (selected) SoftFill else Ink)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TabGlyph(
            kind = item.glyph,
            color = if (selected) InkText else Muted,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = item.label,
            color = if (selected) InkText else Muted,
            fontFamily = JetBrainsMono,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            fontSize = 9.sp,
            letterSpacing = 0.7.sp,
            maxLines = 1
        )
    }
}
