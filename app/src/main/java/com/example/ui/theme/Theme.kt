package com.example.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ThemeMode(
    val label: String,
    val swatchColor: Color,
    val isDark: Boolean = false
) {
    SYSTEM("Follow System", GlassLightPrimaryAccent, isDark = false),
    LIGHT("Light", GlassLightPrimaryAccent, isDark = false),
    DARK("Dark", GlassDarkPrimaryAccent, isDark = true),
    OLED("Pure Black", Color(0xFF000000), isDark = true);

    companion object {
        fun fromStored(raw: String?): ThemeMode {
            if (raw.isNullOrBlank()) return SYSTEM
            return when (raw.trim().uppercase()) {
                "SYSTEM" -> SYSTEM
                "LIGHT", "WHITE", "GLASS_LIGHT", "LINEN", "SAGE", "SKY", "LAVENDER" -> LIGHT
                "DARK", "GLASS_DARK" -> DARK
                "OLED", "OBSIDIAN" -> OLED
                else -> SYSTEM
            }
        }
    }
}

@Immutable
data class SwissTokens(
    val background: Color,
    val surface1: Color,
    val surface2: Color,
    val surface3: Color,
    val border: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val mutedText: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val isDark: Boolean = false,
    val hasAmbientOrbs: Boolean = false,
    val onPrimaryAccent: Color = if (isDark) Color(0xFF041A30) else Color.White,
    val brandTint: Color = if (isDark) GlassDarkBrandTint else GlassLightBrandTint,
    val brandBorder: Color = if (isDark) GlassDarkBrandBorder else GlassLightBrandBorder,
    val strokeAccessible: Color = if (isDark) GlassDarkStrokeAccessible else GlassLightStrokeAccessible,
    val glassBackdropTop: Color = background,
    val glassBackdropBottom: Color = background,
    val glassOrbPrimary: Color = Color.Transparent,
    val glassOrbSecondary: Color = Color.Transparent,
    val glassHighlightBorder: Color = border,
    val glassTranslucency: Float = 0.92f,
    val glassBlurEnabled: Boolean = false
) {
    fun glassSurface(useSurface2: Boolean = false): Color {
        val base = if (useSurface2) surface2 else surface1
        if (!glassBlurEnabled) return base
        val alpha = glassTranslucency.coerceIn(0.08f, 1.0f)
        return base.copy(alpha = alpha)
    }

    fun glassBorder(custom: Color? = null): Color {
        return custom ?: border
    }
}

object SwissGeometry {
    val screenPadding = 16.dp
    val minTouchTarget = 48.dp
    val spacing = 8.dp
    val sectionSpacing = 20.dp
    val cardPadding = 16.dp
    val radiusSmall = 4.dp
    val radiusStandard = 8.dp
    val radiusCard = 12.dp
    val radiusComposer = 16.dp
    val radiusLarge = 12.dp
    val radiusDialog = 12.dp
    val borderWidth = 1.dp
    val iconSize = 20.dp
    val bottomNavHeight = 64.dp
}

object SwissOpacity {
    const val primaryText = 1.00f
    const val secondaryText = 0.78f
    const val metadata = 0.65f
    const val disabled = 0.38f
    const val placeholder = 0.65f
    const val divider = 0.85f
    const val pressOverlay = 0.08f
    const val modalBackdrop = 0.45f
}

object SwissMotion {
    val standardEasing = CubicBezierEasing(0.1f, 0.9f, 0.2f, 1.0f)
    const val pressDurationMs = 100
    const val fadeDurationMs = 150
    const val expandDurationMs = 180
    const val screenDurationMs = 180
    const val dialogDurationMs = 150
}

private val LightTokens = SwissTokens(
    background = GlassLightBackground,
    surface1 = GlassLightSurface1,
    surface2 = GlassLightSurface2,
    surface3 = GlassLightSurface3,
    border = GlassLightBorder,
    primaryText = GlassLightPrimaryText,
    secondaryText = GlassLightSecondaryText,
    mutedText = GlassLightMutedText,
    primaryAccent = GlassLightPrimaryAccent,
    secondaryAccent = GlassLightSecondaryAccent,
    success = SoftSuccess,
    warning = SoftWarning,
    error = SoftError,
    isDark = false,
    hasAmbientOrbs = false,
    onPrimaryAccent = Color.White,
    brandTint = GlassLightBrandTint,
    brandBorder = GlassLightBrandBorder,
    strokeAccessible = GlassLightStrokeAccessible,
    glassBackdropTop = GlassLightBackdropTop,
    glassBackdropBottom = GlassLightBackdropBottom,
    glassOrbPrimary = Color(0x556D4FD8),
    glassOrbSecondary = Color(0x4422B8D8),
    glassHighlightBorder = Color(0x99FFFFFF),
    glassTranslucency = 0.55f,
    glassBlurEnabled = true
)

private val DarkTokens = SwissTokens(
    background = GlassDarkBackground,
    surface1 = GlassDarkSurface1,
    surface2 = GlassDarkSurface2,
    surface3 = GlassDarkSurface3,
    border = GlassDarkBorder,
    primaryText = GlassDarkPrimaryText,
    secondaryText = GlassDarkSecondaryText,
    mutedText = GlassDarkMutedText,
    primaryAccent = GlassDarkPrimaryAccent,
    secondaryAccent = GlassDarkSecondaryAccent,
    success = GlassDarkSuccess,
    warning = GlassDarkWarning,
    error = GlassDarkError,
    isDark = true,
    hasAmbientOrbs = false,
    onPrimaryAccent = Color(0xFF041A30),
    brandTint = GlassDarkBrandTint,
    brandBorder = GlassDarkBrandBorder,
    strokeAccessible = GlassDarkStrokeAccessible,
    glassBackdropTop = GlassDarkBackdropTop,
    glassBackdropBottom = GlassDarkBackdropBottom,
    glassOrbPrimary = Color(0x667C5CE6),
    glassOrbSecondary = Color(0x4422B8D8),
    glassHighlightBorder = Color(0x40FFFFFF),
    glassTranslucency = 0.14f,
    glassBlurEnabled = true
)

private val OledTokens = SwissTokens(
    background = OledBackground,
    surface1 = OledSurface1,
    surface2 = OledSurface2,
    surface3 = OledSurface3,
    border = OledBorder,
    primaryText = OledPrimaryText,
    secondaryText = OledSecondaryText,
    mutedText = OledMutedText,
    primaryAccent = OledPrimaryAccent,
    secondaryAccent = OledSecondaryAccent,
    success = GlassDarkSuccess,
    warning = GlassDarkWarning,
    error = GlassDarkError,
    isDark = true,
    hasAmbientOrbs = false,
    onPrimaryAccent = Color(0xFF041A30),
    brandTint = GlassDarkBrandTint,
    brandBorder = GlassDarkBrandBorder,
    strokeAccessible = GlassDarkStrokeAccessible,
    glassBackdropTop = Color(0xFF0B0917),
    glassBackdropBottom = OledBackground,
    glassOrbPrimary = Color(0x557C5CE6),
    glassOrbSecondary = Color(0x3322B8D8),
    glassHighlightBorder = Color(0x38FFFFFF),
    glassTranslucency = 0.12f,
    glassBlurEnabled = true
)

fun tokensForTheme(mode: ThemeMode, systemIsDark: Boolean = false): SwissTokens = when (mode) {
    ThemeMode.SYSTEM -> if (systemIsDark) DarkTokens else LightTokens
    ThemeMode.LIGHT -> LightTokens
    ThemeMode.DARK -> DarkTokens
    ThemeMode.OLED -> OledTokens
}

val LocalSwissTokens = staticCompositionLocalOf { LightTokens }

/** Square's glass engine asks which side the page is on and what ink covers it. */
val LocalLightTheme = staticCompositionLocalOf { false }
val LocalInkOverride = staticCompositionLocalOf<Color?> { null }

val SwissShapes: Shapes = GlassShapes

@Composable
fun AgentStudioTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    glassBlurEnabled: Boolean = true,
    glassTranslucency: Float = 0.78f,
    content: @Composable () -> Unit
) {
    val systemIsDark = isSystemInDarkTheme()
    val clampedTranslucency = glassTranslucency.coerceIn(0.08f, 1f)
    val baseTokens = tokensForTheme(themeMode, systemIsDark = systemIsDark)
    val tokens = baseTokens.copy(
        glassBlurEnabled = glassBlurEnabled,
        glassTranslucency = clampedTranslucency
    )
    val glassConfig = GlassThemeConfig(
        blurEnabled = glassBlurEnabled,
        translucency = clampedTranslucency,
        isDark = tokens.isDark
    )
    val colorScheme = glassColorSchemeFor(tokens)

    CompositionLocalProvider(
        LocalSwissTokens provides tokens,
        LocalGlassConfig provides glassConfig,
        LocalLightTheme provides !tokens.isDark,
        LocalInkOverride provides null
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SwissTypography,
            shapes = GlassShapes,
            content = content
        )
    }
}
