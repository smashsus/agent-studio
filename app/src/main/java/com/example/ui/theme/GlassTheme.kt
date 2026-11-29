package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * Centralized Glassmorphism theme primitives:
 * - Material 3 light & dark glass ColorSchemes
 * - GlassShapes for cards, inputs, dialogs, chips, and sheets
 * - Shared translucency, border sheen, and ambient blur configuration
 */
@Immutable
data class GlassThemeConfig(
    val blurEnabled: Boolean = true,
    val translucency: Float = 0.78f,
    val surfaceBlurRadius: Dp = 20.dp,
    val orbBlurRadius: Dp = 64.dp,
    val borderWidth: Dp = 0.75.dp,
    val isDark: Boolean = false
) {
    fun panelAlpha(elevated: Boolean = false): Float {
        val clamped = translucency.coerceIn(0.45f, 0.96f)
        return if (elevated) {
            (clamped - 0.06f).coerceIn(0.40f, 0.94f)
        } else {
            clamped
        }
    }

    fun highlightBorderBrush(tokens: SwissTokens, customBorderColor: Color? = null): Brush {
        val base = tokens.glassBorder(customBorderColor)
        val topHighlight = if (customBorderColor != null) {
            customBorderColor
        } else if (tokens.isDark) {
            tokens.glassHighlightBorder.copy(alpha = if (tokens.hasAmbientOrbs) 0.34f else 0.55f)
        } else {
            Color.White.copy(alpha = 0.88f)
        }
        return Brush.linearGradient(
            colors = listOf(topHighlight, base)
        )
    }

    fun frostedFillBrush(tokens: SwissTokens, elevated: Boolean = false): Brush {
        val baseColor = if (elevated) tokens.surface2 else tokens.surface1
        val topAlpha = (panelAlpha(elevated) + 0.06f).coerceIn(0.46f, 0.97f)
        val bottomAlpha = panelAlpha(elevated)
        return Brush.verticalGradient(
            colors = listOf(
                baseColor.copy(alpha = topAlpha),
                baseColor.copy(alpha = bottomAlpha)
            )
        )
    }
}

val GlassShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

val GlassLightColorScheme: ColorScheme = lightColorScheme(
    primary = GlassLightPrimaryAccent,
    onPrimary = Color.White,
    primaryContainer = GlassLightSurface2,
    onPrimaryContainer = GlassLightPrimaryText,
    secondary = GlassLightSecondaryAccent,
    onSecondary = Color.White,
    secondaryContainer = GlassLightSurface3,
    onSecondaryContainer = GlassLightPrimaryText,
    tertiary = SoftSuccess,
    onTertiary = Color.White,
    background = GlassLightBackground,
    onBackground = GlassLightPrimaryText,
    surface = GlassLightSurface1,
    onSurface = GlassLightPrimaryText,
    surfaceVariant = GlassLightSurface2,
    onSurfaceVariant = GlassLightSecondaryText,
    surfaceContainerLowest = GlassLightSurface1,
    surfaceContainerLow = GlassLightSurface1,
    surfaceContainer = GlassLightSurface2,
    surfaceContainerHigh = GlassLightSurface3,
    surfaceContainerHighest = GlassLightSurface3,
    outline = GlassLightBorder,
    outlineVariant = GlassLightBorder,
    error = SoftError,
    onError = Color.White,
    errorContainer = GlassLightSurface2,
    onErrorContainer = SoftError
)

val GlassDarkColorScheme: ColorScheme = darkColorScheme(
    primary = GlassDarkPrimaryAccent,
    onPrimary = Color(0xFF091224),
    primaryContainer = GlassDarkSurface2,
    onPrimaryContainer = GlassDarkPrimaryText,
    secondary = GlassDarkSecondaryAccent,
    onSecondary = Color(0xFF091224),
    secondaryContainer = GlassDarkSurface3,
    onSecondaryContainer = GlassDarkPrimaryText,
    tertiary = GlassDarkSuccess,
    onTertiary = Color(0xFF061E14),
    background = GlassDarkBackground,
    onBackground = GlassDarkPrimaryText,
    surface = GlassDarkSurface1,
    onSurface = GlassDarkPrimaryText,
    surfaceVariant = GlassDarkSurface2,
    onSurfaceVariant = GlassDarkSecondaryText,
    surfaceContainerLowest = GlassDarkSurface1,
    surfaceContainerLow = GlassDarkSurface1,
    surfaceContainer = GlassDarkSurface2,
    surfaceContainerHigh = GlassDarkSurface3,
    surfaceContainerHighest = GlassDarkSurface3,
    outline = GlassDarkBorder,
    outlineVariant = GlassDarkBorder,
    error = GlassDarkError,
    onError = Color(0xFF280808),
    errorContainer = GlassDarkSurface2,
    onErrorContainer = GlassDarkError
)

fun glassColorSchemeFor(tokens: SwissTokens): ColorScheme {
    return if (tokens.isDark) {
        darkColorScheme(
            primary = tokens.primaryAccent,
            onPrimary = tokens.onPrimaryAccent,
            primaryContainer = tokens.surface2,
            onPrimaryContainer = tokens.primaryText,
            secondary = tokens.secondaryAccent,
            onSecondary = tokens.onPrimaryAccent,
            secondaryContainer = tokens.surface3,
            onSecondaryContainer = tokens.primaryText,
            tertiary = tokens.success,
            onTertiary = Color(0xFF061E14),
            background = tokens.background,
            onBackground = tokens.primaryText,
            surface = tokens.surface1,
            onSurface = tokens.primaryText,
            surfaceVariant = tokens.surface2,
            onSurfaceVariant = tokens.secondaryText,
            surfaceContainerLowest = tokens.surface1,
            surfaceContainerLow = tokens.surface1,
            surfaceContainer = tokens.surface2,
            surfaceContainerHigh = tokens.surface3,
            surfaceContainerHighest = tokens.surface3,
            outline = tokens.border,
            outlineVariant = tokens.border,
            error = tokens.error,
            onError = Color(0xFF280808),
            errorContainer = tokens.surface2,
            onErrorContainer = tokens.error
        )
    } else {
        lightColorScheme(
            primary = tokens.primaryAccent,
            onPrimary = Color.White,
            primaryContainer = tokens.surface2,
            onPrimaryContainer = tokens.primaryText,
            secondary = tokens.secondaryAccent,
            onSecondary = Color.White,
            secondaryContainer = tokens.surface3,
            onSecondaryContainer = tokens.primaryText,
            tertiary = tokens.success,
            onTertiary = Color.White,
            background = tokens.background,
            onBackground = tokens.primaryText,
            surface = tokens.surface1,
            onSurface = tokens.primaryText,
            surfaceVariant = tokens.surface2,
            onSurfaceVariant = tokens.secondaryText,
            surfaceContainerLowest = tokens.surface1,
            surfaceContainerLow = tokens.surface1,
            surfaceContainer = tokens.surface2,
            surfaceContainerHigh = tokens.surface3,
            surfaceContainerHighest = tokens.surface3,
            outline = tokens.border,
            outlineVariant = tokens.border,
            error = tokens.error,
            onError = Color.White,
            errorContainer = tokens.surface2,
            onErrorContainer = tokens.error
        )
    }
}

val LocalGlassConfig = staticCompositionLocalOf { GlassThemeConfig() }

val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/**
 * Applies soft Gaussian blur cleanly to decorative/ambient backdrop layers without blurring foreground text.
 */
fun Modifier.glassBlurLayer(
    enabled: Boolean,
    radius: Dp = 64.dp
): Modifier = if (enabled && radius > 0.dp) this.blur(radius) else this

/**
 * Applies real RenderEffect backdrop blur (via Haze on Android 12+, clean translucent fallback on API 24-30)
 * selectively to floating chrome such as top bars, bottom dock, chat composer, and navigation drawer sheet.
 */
@Composable
fun Modifier.glassChromeBlur(
    hazeState: HazeState? = LocalHazeState.current,
    useSurface2: Boolean = false,
    fallbackAlphaOverride: Float? = null
): Modifier {
    val tokens = LocalSwissTokens.current
    val glassConfig = LocalGlassConfig.current
    val baseColor = if (useSurface2) tokens.surface2 else tokens.surface1
    val tintAlpha = fallbackAlphaOverride ?: tokens.glassSurface(useSurface2 = useSurface2).alpha

    return if (tokens.glassBlurEnabled && glassConfig.blurEnabled && hazeState != null) {
        this.hazeEffect(
            state = hazeState,
            style = HazeStyle(
                backgroundColor = baseColor,
                tint = HazeTint(color = baseColor.copy(alpha = (tintAlpha - 0.14f).coerceIn(0.36f, 0.88f))),
                blurRadius = glassConfig.surfaceBlurRadius,
                noiseFactor = if (tokens.isDark) 0.03f else 0.015f
            )
        )
    } else {
        this.background(baseColor.copy(alpha = tintAlpha))
    }
}

/**
 * Applies consistent frosted glass translucent fill, luminous edge highlight border, and clipping.
 */
@Composable
fun Modifier.glassSurface(
    shape: Shape = GlassShapes.large,
    elevated: Boolean = false,
    borderWidth: Dp = SwissGeometry.borderWidth,
    customBorderColor: Color? = null
): Modifier {
    val tokens = LocalSwissTokens.current
    val glassConfig = LocalGlassConfig.current
    return this
        .clip(shape)
        .background(
            brush = glassConfig.frostedFillBrush(tokens = tokens, elevated = elevated),
            shape = shape
        )
        .border(
            width = borderWidth,
            brush = glassConfig.highlightBorderBrush(tokens = tokens, customBorderColor = customBorderColor),
            shape = shape
        )
}

@Composable
fun GlassTheme(
    darkTheme: Boolean = false,
    glassBlurEnabled: Boolean = true,
    glassTranslucency: Float = 0.78f,
    content: @Composable () -> Unit
) {
    val clampedTranslucency = glassTranslucency.coerceIn(0.45f, 0.96f)
    val mode = if (darkTheme) ThemeMode.DARK else ThemeMode.LIGHT
    val tokens = tokensForTheme(mode, systemIsDark = darkTheme).copy(
        glassBlurEnabled = glassBlurEnabled,
        glassTranslucency = clampedTranslucency
    )
    val glassConfig = GlassThemeConfig(
        blurEnabled = glassBlurEnabled,
        translucency = clampedTranslucency,
        isDark = darkTheme
    )
    val colorScheme = if (darkTheme) GlassDarkColorScheme else GlassLightColorScheme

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
