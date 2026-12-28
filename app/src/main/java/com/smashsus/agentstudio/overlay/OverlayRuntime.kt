package com.smashsus.agentstudio.overlay

import com.smashsus.agentstudio.data.ModelPalette
import com.smashsus.agentstudio.data.OverlaySettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared between the overlay service and the app UI: whether the console is running, the overlay
 * appearance currently applied, and the active model's colour palette. The service collects the
 * flows and restyles live.
 */
object OverlayRuntime {
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _settings = MutableStateFlow(OverlaySettings.DEFAULT)
    val settings: StateFlow<OverlaySettings> = _settings.asStateFlow()

    private val _palette = MutableStateFlow(ModelPalette.DEFAULT)
    val palette: StateFlow<ModelPalette> = _palette.asStateFlow()

    internal fun setRunning(running: Boolean) {
        _running.value = running
    }

    fun setSettings(settings: OverlaySettings) {
        _settings.value = settings.sanitized()
    }

    fun setPalette(palette: ModelPalette) {
        _palette.value = palette
    }
}
