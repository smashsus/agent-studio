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
    val onPrimaryAccent: Color = if (isDark) Color(0xFF091224) else Color.White,
    val glassBackdropTop: Color = background,
    val glassBackdropBottom: Color = surface2,
    val glassOrbPrimary: Color = primaryAccent.copy(alpha = 0.12f),
    val glassOrbSecondary: Color = secondaryAccent.copy(alpha = 0.10f),
    val glassHighlightBorder: Color = Color.White.copy(alpha = 0.65f),
    val glassTranslucency: Float = 0.82f,
    val glassBlurEnabled: Boolean = true
) {
    fun glassSurface(useSurface2: Boolean = false): Color {
        val base = if (useSurface2) surface2 else surface1
        val effectiveTranslucency = if (glassBlurEnabled) {
            glassTranslucency
        } else {
            maxOf(glassTranslucency, 0.96f)
        }
        val alpha = if (useSurface2) {
            (effectiveTranslucency - 0.04f).coerceIn(0.45f, 1.0f)
        } else {
            effectiveTranslucency.coerceIn(0.50f, 1.0f)
        }
        return base.copy(alpha = alpha)
    }

    fun glassBorder(custom: Color? = null): Color {
        return custom ?: if (isDark) {
            border.copy(alpha = 0.72f)
        } else {
            border.copy(alpha = 0.68f)
        }
    }
}

object SwissGeometry {
    val screenPadding = 16.dp
    val minTouchTarget = 48.dp
    val spacing = 8.dp
    val sectionSpacing = 20.dp
    val cardPadding = 16.dp
    val radiusSmall = 10.dp
    val radiusStandard = 14.dp
    val radiusCard = 18.dp
    val radiusComposer = 24.dp
    val radiusLarge = 20.dp
    val radiusDialog = 24.dp
    val borderWidth = 0.75.dp
    val iconSize = 21.dp
    val bottomNavHeight = 74.dp
}

object SwissOpacity {
    const val primaryText = 1.00f
    const val secondaryText = 0.76f
    const val metadata = 0.65f
    const val disabled = 0.38f
    const val placeholder = 0.62f
    const val divider = 0.45f
    const val pressOverlay = 0.08f
    const val modalBackdrop = 0.55f
}

object SwissMotion {
    val standardEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
    const val pressDurationMs = 120
    const val fadeDurationMs = 160
    const val expandDurationMs = 200
    const val screenDurationMs = 220
    const val dialogDurationMs = 180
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
    glassBackdropTop = GlassLightBackdropTop,
    glassBackdropBottom = GlassLightBackdropBottom,
    glassOrbPrimary = Color(0xFF7FA8E8).copy(alpha = 0.14f),
    glassOrbSecondary = Color(0xFF8AA8D8).copy(alpha = 0.10f),
    glassHighlightBorder = Color.White.copy(alpha = 0.76f)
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
    onPrimaryAccent = Color(0xFF091224),
    glassBackdropTop = GlassDarkBackdropTop,
    glassBackdropBottom = GlassDarkBackdropBottom,
    glassOrbPrimary = Color(0xFF3E6AC2).copy(alpha = 0.18f),
    glassOrbSecondary = Color(0xFF355FA8).copy(alpha = 0.14f),
    glassHighlightBorder = Color(0xFF9BB6E6).copy(alpha = 0.22f)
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
    onPrimaryAccent = Color(0xFF091224),
    glassBackdropTop = OledBackground,
    glassBackdropBottom = OledBackground,
    glassOrbPrimary = Color.Transparent,
    glassOrbSecondary = Color.Transparent,
    glassHighlightBorder = Color(0xFF3F3F46).copy(alpha = 0.45f)
)

fun tokensForTheme(mode: ThemeMode, systemIsDark: Boolean = false): SwissTokens = when (mode) {
    ThemeMode.SYSTEM -> if (systemIsDark) DarkTokens else LightTokens
    ThemeMode.LIGHT -> LightTokens
    ThemeMode.DARK -> DarkTokens
    ThemeMode.OLED -> OledTokens
}

val LocalSwissTokens = staticCompositionLocalOf { LightTokens }

val SwissShapes: Shapes = GlassShapes

@Composable
fun AgentStudioTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    glassBlurEnabled: Boolean = true,
    glassTranslucency: Float = 0.78f,
    content: @Composable () -> Unit
) {
    val systemIsDark = isSystemInDarkTheme()
    val clampedTranslucency = glassTranslucency.coerceIn(0.45f, 0.96f)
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
        LocalGlassConfig provides glassConfig
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SwissTypography,
            shapes = GlassShapes,
            content = content
        )
    }
}
