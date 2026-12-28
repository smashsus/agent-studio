package com.smashsus.agentstudio.data

/** User-tunable look and behaviour of the floating console. Pure Kotlin so it is unit-testable. */
data class OverlaySettings(
    val widthDp: Int = 360,
    val opacityPercent: Int = 92,
    val cornerDp: Int = 22,
    val accentArgb: Int = DEFAULT_ACCENT,
    /** When true the console uses the active model's palette instead of [accentArgb]. */
    val followModel: Boolean = true,
    val autoCollapse: Boolean = true,
    val startAtBottom: Boolean = false,
    val offsetX: Int = NO_OFFSET,
    val offsetY: Int = NO_OFFSET
) {
    fun sanitized(): OverlaySettings = copy(
        widthDp = widthDp.coerceIn(MIN_WIDTH_DP, MAX_WIDTH_DP),
        opacityPercent = opacityPercent.coerceIn(MIN_OPACITY, MAX_OPACITY),
        cornerDp = cornerDp.coerceIn(MIN_CORNER_DP, MAX_CORNER_DP),
        accentArgb = accentArgb or 0xFF000000.toInt()
    )

    companion object {
        const val MIN_WIDTH_DP = 240
        const val MAX_WIDTH_DP = 420
        const val MIN_OPACITY = 55
        const val MAX_OPACITY = 100
        const val MIN_CORNER_DP = 8
        const val MAX_CORNER_DP = 32
        const val NO_OFFSET = -1
        val DEFAULT_ACCENT: Int = 0xFFFF6B35.toInt()

        val ACCENTS: List<Int> = listOf(
            0xFFFF6B35, // ember
            0xFF59D6A6, // mint
            0xFF5EB1FF, // sky
            0xFFFF6F91, // rose
            0xFFF2C14E, // amber
            0xFFA78BFA  // violet
        ).map { it.toInt() }

        val DEFAULT = OverlaySettings()
    }
}
