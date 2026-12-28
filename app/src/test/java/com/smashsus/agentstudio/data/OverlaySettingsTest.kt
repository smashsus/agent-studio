package com.smashsus.agentstudio.data

import org.junit.Assert.assertEquals
import org.junit.Test

class OverlaySettingsTest {
    @Test
    fun clampsOutOfRangeValues() {
        val clean = OverlaySettings(
            widthDp = 999,
            opacityPercent = 5,
            cornerDp = 100,
            accentArgb = 0x123456
        ).sanitized()

        assertEquals(OverlaySettings.MAX_WIDTH_DP, clean.widthDp)
        assertEquals(OverlaySettings.MIN_OPACITY, clean.opacityPercent)
        assertEquals(OverlaySettings.MAX_CORNER_DP, clean.cornerDp)
        assertEquals(0xFF123456.toInt(), clean.accentArgb)
    }

    @Test
    fun lowValuesAreRaisedToMinimums() {
        val clean = OverlaySettings(widthDp = 10, cornerDp = 0).sanitized()

        assertEquals(OverlaySettings.MIN_WIDTH_DP, clean.widthDp)
        assertEquals(OverlaySettings.MIN_CORNER_DP, clean.cornerDp)
    }

    @Test
    fun defaultsAreAlreadyValid() {
        assertEquals(OverlaySettings.DEFAULT, OverlaySettings.DEFAULT.sanitized())
        assertEquals(true, OverlaySettings.DEFAULT.followModel)
    }

    @Test
    fun manualAccentModeSurvivesSanitizing() {
        val clean = OverlaySettings(accentArgb = 0xFF59D6A6.toInt(), followModel = false).sanitized()

        assertEquals(0xFF59D6A6.toInt(), clean.accentArgb)
        assertEquals(false, clean.followModel)
    }
}
