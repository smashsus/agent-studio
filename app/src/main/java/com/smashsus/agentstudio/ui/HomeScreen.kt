package com.smashsus.agentstudio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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

    ProvideModelPalette(palette) {
        Box(Modifier.fillMaxSize().background(Ink)) {
            when (tab) {
                AppTab.Agent -> AgentTab(
                    running = running,
                    activeProvider = activeProvider,
                    palette = palette,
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

            if (!(tab == AppTab.Models && editorOpen)) {
                Dock(
                    current = tab,
                    onSelect = { tab = it },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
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
    val accent = LocalAccent.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.10f) else Ink)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TabGlyph(
            kind = item.glyph,
            color = if (selected) accent else Muted,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = item.label,
            color = if (selected) accent else Muted,
            fontFamily = JetBrainsMono,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            fontSize = 9.sp,
            letterSpacing = 0.7.sp,
            maxLines = 1
        )
    }
}
