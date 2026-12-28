package com.smashsus.agentstudio.data

import android.content.Context

class OverlaySettingsStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): OverlaySettings {
        val defaults = OverlaySettings.DEFAULT
        return OverlaySettings(
            widthDp = prefs.getInt(KEY_WIDTH, defaults.widthDp),
            opacityPercent = prefs.getInt(KEY_OPACITY, defaults.opacityPercent),
            cornerDp = prefs.getInt(KEY_CORNER, defaults.cornerDp),
            accentArgb = prefs.getInt(KEY_ACCENT, defaults.accentArgb),
            followModel = prefs.getBoolean(KEY_FOLLOW_MODEL, defaults.followModel),
            autoCollapse = prefs.getBoolean(KEY_AUTO_COLLAPSE, defaults.autoCollapse),
            startAtBottom = prefs.getBoolean(KEY_START_BOTTOM, defaults.startAtBottom),
            offsetX = prefs.getInt(KEY_OFFSET_X, defaults.offsetX),
            offsetY = prefs.getInt(KEY_OFFSET_Y, defaults.offsetY)
        ).sanitized()
    }

    fun save(settings: OverlaySettings) {
        val clean = settings.sanitized()
        prefs.edit()
            .putInt(KEY_WIDTH, clean.widthDp)
            .putInt(KEY_OPACITY, clean.opacityPercent)
            .putInt(KEY_CORNER, clean.cornerDp)
            .putInt(KEY_ACCENT, clean.accentArgb)
            .putBoolean(KEY_FOLLOW_MODEL, clean.followModel)
            .putBoolean(KEY_AUTO_COLLAPSE, clean.autoCollapse)
            .putBoolean(KEY_START_BOTTOM, clean.startAtBottom)
            .putInt(KEY_OFFSET_X, clean.offsetX)
            .putInt(KEY_OFFSET_Y, clean.offsetY)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "overlay_prefs"
        const val KEY_WIDTH = "width_dp"
        const val KEY_OPACITY = "opacity_percent"
        const val KEY_CORNER = "corner_dp"
        const val KEY_ACCENT = "accent_argb"
        const val KEY_FOLLOW_MODEL = "follow_model"
        const val KEY_AUTO_COLLAPSE = "auto_collapse"
        const val KEY_START_BOTTOM = "start_at_bottom"
        const val KEY_OFFSET_X = "offset_x"
        const val KEY_OFFSET_Y = "offset_y"
    }
}
