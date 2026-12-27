package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.ui.glass.GlassEffectConfig
import com.example.ui.glass.GlassStyle
import com.example.ui.glass.liquidGlass

/**
 * Square's refracting liquid glass, wired to Agent Studio's theme.
 *
 * The material samples the app backdrop (provided at the root with
 * [com.example.ui.glass.LocalAppBackdrop]); on devices without RenderEffect or
 * AGSL shader support the vendored engine falls back to a translucent film
 * with a specular rim.
 */
@Composable
fun rememberAgentGlassConfig(
    darkGlass: Boolean = false,
    sheet: Boolean = false,
    clear: Boolean = false
): GlassEffectConfig {
    val light = LocalLightTheme.current
    return remember(light, darkGlass, sheet, clear) {
        GlassEffectConfig(
            globalEnabled = true,
            ios27 = true,
            frost = true,
            darkGlass = darkGlass,
            sheet = sheet,
            style = if (clear) GlassStyle.TRANSPARENT else GlassStyle.LIQUID,
            chromaticAberration = true,
            depthEffect = true,
            vibrancy = 1.2f,
            blurRadius = 2f,
            highlightOpacity = if (light && !darkGlass) 0.70f else 0.55f
        )
    }
}

@Composable
fun Modifier.liquidGlassSurface(
    shape: CornerBasedShape = RoundedCornerShape(24.dp),
    config: GlassEffectConfig = rememberAgentGlassConfig(),
    highlightAlpha: Float = 0.55f,
    applyEdgeEffects: Boolean = true
): Modifier {
    val tokens = LocalSwissTokens.current
    val glassConfig = LocalGlassConfig.current
    if (!tokens.glassBlurEnabled || !glassConfig.blurEnabled) {
        val top = if (tokens.isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.72f)
        val bottom = if (tokens.isDark) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.50f)
        val rim = if (tokens.isDark) Color.White.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.90f)
        return this
            .clip(shape)
            .background(Brush.verticalGradient(listOf(top, bottom)), shape)
            .border(1.dp, rim, shape)
    }
    return this.liquidGlass(
        config = config,
        shape = shape,
        applyEdgeEffects = applyEdgeEffects,
        highlightAlpha = highlightAlpha
    )
}
