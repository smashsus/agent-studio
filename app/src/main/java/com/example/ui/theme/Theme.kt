package com.example.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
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
    GLASS_LIGHT("Glass Light", GlassLightPrimaryAccent, isDark = false),
    GLASS_DARK("Glass Dark", GlassDarkPrimaryAccent, isDark = true),
    WHITE("Pure White", WhitePrimaryAccent, isDark = false),
    LINEN("Warm Paper", LinenPrimaryAccent, isDark = false),
    SAGE("Soft Sage", SagePrimaryAccent, isDark = false),
    SKY("Pale Mist", SkyPrimaryAccent, isDark = false),
    LAVENDER("Soft Lilac", LavenderPrimaryAccent, isDark = false);

    companion object {
        fun fromStored(raw: String?): ThemeMode {
            if (raw.isNullOrBlank()) return GLASS_LIGHT
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: WHITE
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
    val glassBackdropTop: Color = background,
    val glassBackdropBottom: Color = surface2,
    val glassOrbPrimary: Color = primaryAccent.copy(alpha = 0.14f),
    val glassOrbSecondary: Color = secondaryAccent.copy(alpha = 0.12f),
    val glassHighlightBorder: Color = Color.White.copy(alpha = 0.65f),
    val glassTranslucency: Float = 0.78f,
    val glassBlurEnabled: Boolean = true
) {
    fun glassSurface(useSurface2: Boolean = false): Color {
        val base = if (useSurface2) surface2 else surface1
        val alpha = if (useSurface2) (glassTranslucency - 0.06f).coerceIn(0.42f, 0.95f) else glassTranslucency.coerceIn(0.48f, 0.96f)
        return base.copy(alpha = alpha)
    }

    fun glassBorder(custom: Color? = null): Color {
        return custom ?: if (isDark) glassHighlightBorder else border.copy(alpha = 0.72f)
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
    const val metadata = 0.58f
    const val disabled = 0.38f
    const val placeholder = 0.52f
    const val divider = 0.50f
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

private val GlassLightTokens = SwissTokens(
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
    glassBackdropTop = GlassLightBackdropTop,
    glassBackdropBottom = GlassLightBackdropBottom,
    glassOrbPrimary = Color(0xFF7FA8E8).copy(alpha = 0.20f),
    glassOrbSecondary = Color(0xFF7BC7CF).copy(alpha = 0.16f),
    glassHighlightBorder = Color.White.copy(alpha = 0.76f)
)

private val GlassDarkTokens = SwissTokens(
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
    glassBackdropTop = GlassDarkBackdropTop,
    glassBackdropBottom = GlassDarkBackdropBottom,
    glassOrbPrimary = Color(0xFF3E6AC2).copy(alpha = 0.25f),
    glassOrbSecondary = Color(0xFF2B8D86).copy(alpha = 0.20f),
    glassHighlightBorder = Color(0xFF9BB6E6).copy(alpha = 0.24f)
)

private val WhiteTokens = SwissTokens(
    background = WhiteBackground,
    surface1 = WhiteSurface1,
    surface2 = WhiteSurface2,
    surface3 = WhiteSurface3,
    border = WhiteBorder,
    primaryText = WhitePrimaryText,
    secondaryText = WhiteSecondaryText,
    mutedText = WhiteMutedText,
    primaryAccent = WhitePrimaryAccent,
    secondaryAccent = WhiteSecondaryAccent,
    success = SoftSuccess,
    warning = SoftWarning,
    error = SoftError,
    glassOrbPrimary = WhitePrimaryAccent.copy(alpha = 0.10f),
    glassOrbSecondary = WhiteSecondaryAccent.copy(alpha = 0.08f)
)

private val LinenTokens = SwissTokens(
    background = LinenBackground,
    surface1 = LinenSurface1,
    surface2 = LinenSurface2,
    surface3 = LinenSurface3,
    border = LinenBorder,
    primaryText = LinenPrimaryText,
    secondaryText = LinenSecondaryText,
    mutedText = LinenMutedText,
    primaryAccent = LinenPrimaryAccent,
    secondaryAccent = LinenSecondaryAccent,
    success = SoftSuccess,
    warning = SoftWarning,
    error = SoftError,
    glassOrbPrimary = LinenPrimaryAccent.copy(alpha = 0.10f),
    glassOrbSecondary = LinenSecondaryAccent.copy(alpha = 0.08f)
)

private val SageTokens = SwissTokens(
    background = SageBackground,
    surface1 = SageSurface1,
    surface2 = SageSurface2,
    surface3 = SageSurface3,
    border = SageBorder,
    primaryText = SagePrimaryText,
    secondaryText = SageSecondaryText,
    mutedText = SageMutedText,
    primaryAccent = SagePrimaryAccent,
    secondaryAccent = SageSecondaryAccent,
    success = SoftSuccess,
    warning = SoftWarning,
    error = SoftError,
    glassOrbPrimary = SagePrimaryAccent.copy(alpha = 0.12f),
    glassOrbSecondary = SageSecondaryAccent.copy(alpha = 0.10f)
)

private val SkyTokens = SwissTokens(
    background = SkyBackground,
    surface1 = SkySurface1,
    surface2 = SkySurface2,
    surface3 = SkySurface3,
    border = SkyBorder,
    primaryText = SkyPrimaryText,
    secondaryText = SkySecondaryText,
    mutedText = SkyMutedText,
    primaryAccent = SkyPrimaryAccent,
    secondaryAccent = SkySecondaryAccent,
    success = SoftSuccess,
    warning = SoftWarning,
    error = SoftError,
    glassOrbPrimary = SkyPrimaryAccent.copy(alpha = 0.12f),
    glassOrbSecondary = SkySecondaryAccent.copy(alpha = 0.10f)
)

private val LavenderTokens = SwissTokens(
    background = LavenderBackground,
    surface1 = LavenderSurface1,
    surface2 = LavenderSurface2,
    surface3 = LavenderSurface3,
    border = LavenderBorder,
    primaryText = LavenderPrimaryText,
    secondaryText = LavenderSecondaryText,
    mutedText = LavenderMutedText,
    primaryAccent = LavenderPrimaryAccent,
    secondaryAccent = LavenderSecondaryAccent,
    success = SoftSuccess,
    warning = SoftWarning,
    error = SoftError,
    glassOrbPrimary = LavenderPrimaryAccent.copy(alpha = 0.12f),
    glassOrbSecondary = LavenderSecondaryAccent.copy(alpha = 0.10f)
)

fun tokensForTheme(mode: ThemeMode): SwissTokens = when (mode) {
    ThemeMode.GLASS_LIGHT -> GlassLightTokens
    ThemeMode.GLASS_DARK -> GlassDarkTokens
    ThemeMode.WHITE -> WhiteTokens
    ThemeMode.LINEN -> LinenTokens
    ThemeMode.SAGE -> SageTokens
    ThemeMode.SKY -> SkyTokens
    ThemeMode.LAVENDER -> LavenderTokens
}

val LocalSwissTokens = staticCompositionLocalOf { GlassLightTokens }

val SwissShapes: Shapes = GlassShapes

@Composable
fun AgentStudioTheme(
    themeMode: ThemeMode = ThemeMode.GLASS_LIGHT,
    glassBlurEnabled: Boolean = true,
    glassTranslucency: Float = 0.78f,
    content: @Composable () -> Unit
) {
    val clampedTranslucency = glassTranslucency.coerceIn(0.45f, 0.96f)
    val baseTokens = tokensForTheme(themeMode)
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
