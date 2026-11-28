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
            tokens.glassHighlightBorder.copy(alpha = 0.34f)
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
    primaryContainer = GlassLightSurface2.copy(alpha = 0.86f),
    onPrimaryContainer = GlassLightPrimaryText,
    secondary = GlassLightSecondaryAccent,
    onSecondary = Color.White,
    secondaryContainer = GlassLightSurface3.copy(alpha = 0.84f),
    onSecondaryContainer = GlassLightPrimaryText,
    tertiary = SoftSuccess,
    onTertiary = Color.White,
    background = GlassLightBackground,
    onBackground = GlassLightPrimaryText,
    surface = GlassLightSurface1.copy(alpha = 0.78f),
    onSurface = GlassLightPrimaryText,
    surfaceVariant = GlassLightSurface2.copy(alpha = 0.74f),
    onSurfaceVariant = GlassLightSecondaryText,
    surfaceContainerLowest = GlassLightSurface1.copy(alpha = 0.86f),
    surfaceContainerLow = GlassLightSurface1.copy(alpha = 0.80f),
    surfaceContainer = GlassLightSurface2.copy(alpha = 0.76f),
    surfaceContainerHigh = GlassLightSurface3.copy(alpha = 0.80f),
    surfaceContainerHighest = GlassLightSurface3.copy(alpha = 0.88f),
    outline = GlassLightBorder.copy(alpha = 0.80f),
    outlineVariant = GlassLightBorder.copy(alpha = 0.45f),
    error = SoftError,
    onError = Color.White,
    errorContainer = GlassLightSurface2,
    onErrorContainer = SoftError
)

val GlassDarkColorScheme: ColorScheme = darkColorScheme(
    primary = GlassDarkPrimaryAccent,
    onPrimary = Color(0xFF091224),
    primaryContainer = GlassDarkSurface2.copy(alpha = 0.84f),
    onPrimaryContainer = GlassDarkPrimaryText,
    secondary = GlassDarkSecondaryAccent,
    onSecondary = Color(0xFF071B18),
    secondaryContainer = GlassDarkSurface3.copy(alpha = 0.84f),
    onSecondaryContainer = GlassDarkPrimaryText,
    tertiary = GlassDarkSuccess,
    onTertiary = Color(0xFF061E14),
    background = GlassDarkBackground,
    onBackground = GlassDarkPrimaryText,
    surface = GlassDarkSurface1.copy(alpha = 0.78f),
    onSurface = GlassDarkPrimaryText,
    surfaceVariant = GlassDarkSurface2.copy(alpha = 0.72f),
    onSurfaceVariant = GlassDarkSecondaryText,
    surfaceContainerLowest = GlassDarkSurface1.copy(alpha = 0.84f),
    surfaceContainerLow = GlassDarkSurface1.copy(alpha = 0.78f),
    surfaceContainer = GlassDarkSurface2.copy(alpha = 0.74f),
    surfaceContainerHigh = GlassDarkSurface3.copy(alpha = 0.78f),
    surfaceContainerHighest = GlassDarkSurface3.copy(alpha = 0.86f),
    outline = GlassDarkBorder.copy(alpha = 0.80f),
    outlineVariant = GlassDarkBorder.copy(alpha = 0.45f),
    error = GlassDarkError,
    onError = Color(0xFF280808),
    errorContainer = GlassDarkSurface2,
    onErrorContainer = GlassDarkError
)

fun glassColorSchemeFor(tokens: SwissTokens): ColorScheme {
    val surfaceAlpha = tokens.glassTranslucency.coerceIn(0.48f, 0.96f)
    val elevatedAlpha = (surfaceAlpha - 0.06f).coerceIn(0.42f, 0.94f)
    return if (tokens.isDark) {
        darkColorScheme(
            primary = tokens.primaryAccent,
            onPrimary = Color(0xFF091224),
            primaryContainer = tokens.surface2.copy(alpha = elevatedAlpha),
            onPrimaryContainer = tokens.primaryText,
            secondary = tokens.secondaryAccent,
            onSecondary = Color(0xFF071B18),
            secondaryContainer = tokens.surface3.copy(alpha = elevatedAlpha),
            onSecondaryContainer = tokens.primaryText,
            tertiary = tokens.success,
            onTertiary = Color(0xFF061E14),
            background = tokens.background,
            onBackground = tokens.primaryText,
            surface = tokens.surface1.copy(alpha = surfaceAlpha),
            onSurface = tokens.primaryText,
            surfaceVariant = tokens.surface2.copy(alpha = elevatedAlpha),
            onSurfaceVariant = tokens.secondaryText,
            surfaceContainerLowest = tokens.surface1.copy(alpha = surfaceAlpha),
            surfaceContainerLow = tokens.surface1.copy(alpha = surfaceAlpha),
            surfaceContainer = tokens.surface2.copy(alpha = elevatedAlpha),
            surfaceContainerHigh = tokens.surface3.copy(alpha = surfaceAlpha),
            surfaceContainerHighest = tokens.surface3,
            outline = tokens.border.copy(alpha = 0.78f),
            outlineVariant = tokens.border.copy(alpha = 0.45f),
            error = tokens.error,
            onError = Color(0xFF280808),
            errorContainer = tokens.surface2,
            onErrorContainer = tokens.error
        )
    } else {
        lightColorScheme(
            primary = tokens.primaryAccent,
            onPrimary = Color.White,
            primaryContainer = tokens.surface2.copy(alpha = elevatedAlpha),
            onPrimaryContainer = tokens.primaryText,
            secondary = tokens.secondaryAccent,
            onSecondary = Color.White,
            secondaryContainer = tokens.surface3.copy(alpha = elevatedAlpha),
            onSecondaryContainer = tokens.primaryText,
            tertiary = tokens.success,
            onTertiary = Color.White,
            background = tokens.background,
            onBackground = tokens.primaryText,
            surface = tokens.surface1.copy(alpha = surfaceAlpha),
            onSurface = tokens.primaryText,
            surfaceVariant = tokens.surface2.copy(alpha = elevatedAlpha),
            onSurfaceVariant = tokens.secondaryText,
            surfaceContainerLowest = tokens.surface1.copy(alpha = surfaceAlpha),
            surfaceContainerLow = tokens.surface1.copy(alpha = surfaceAlpha),
            surfaceContainer = tokens.surface2.copy(alpha = elevatedAlpha),
            surfaceContainerHigh = tokens.surface3.copy(alpha = surfaceAlpha),
            surfaceContainerHighest = tokens.surface3,
            outline = tokens.border.copy(alpha = 0.78f),
            outlineVariant = tokens.border.copy(alpha = 0.45f),
            error = tokens.error,
            onError = Color.White,
            errorContainer = tokens.surface2,
            onErrorContainer = tokens.error
        )
    }
}

val LocalGlassConfig = staticCompositionLocalOf { GlassThemeConfig() }

/**
 * Applies soft Gaussian blur cleanly to decorative/ambient backdrop layers without blurring foreground text.
 */
fun Modifier.glassBlurLayer(
    enabled: Boolean,
    radius: Dp = 64.dp
): Modifier = if (enabled && radius > 0.dp) this.blur(radius) else this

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
    val mode = if (darkTheme) ThemeMode.GLASS_DARK else ThemeMode.GLASS_LIGHT
    val tokens = tokensForTheme(mode).copy(
        glassBlurEnabled = glassBlurEnabled,
        glassTranslucency = clampedTranslucency
    )
    val glassConfig = GlassThemeConfig(
        blurEnabled = glassBlurEnabled,
        translucency = clampedTranslucency,
        isDark = darkTheme
    )
    val colorScheme = if (darkTheme && clampedTranslucency == 0.78f) {
        GlassDarkColorScheme
    } else if (!darkTheme && clampedTranslucency == 0.78f) {
        GlassLightColorScheme
    } else {
        glassColorSchemeFor(tokens)
    }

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
