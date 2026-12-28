package com.smashsus.agentstudio.overlay

import com.smashsus.agentstudio.data.OverlaySettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared between the overlay service and the app UI: whether the console is running and the
 * overlay appearance that is currently applied. The service collects [settings] and restyles live.
 */
object OverlayRuntime {
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _settings = MutableStateFlow(OverlaySettings.DEFAULT)
    val settings: StateFlow<OverlaySettings> = _settings.asStateFlow()

    internal fun setRunning(running: Boolean) {
        _running.value = running
    }

    fun setSettings(settings: OverlaySettings) {
        _settings.value = settings.sanitized()
    }
}
