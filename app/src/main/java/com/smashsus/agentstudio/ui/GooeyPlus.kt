package com.smashsus.agentstudio.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import com.smashsus.agentstudio.data.ModelPalette
import kotlin.math.cos
import kotlin.math.sin

/**
 * Gooey Plus mark: a soft plus built from rounded arms and fillet circles, filled with the
 * model palette's gradient. Two droplets swing in and merge with the arms, and each new
 * [revealKey] replays the reveal (droplets fly in, plus springs up).
 */
@Composable
fun GooeyPlus(
    palette: ModelPalette,
    modifier: Modifier = Modifier,
    animated: Boolean = true,
    revealKey: Any? = Unit
) {
    val reveal = remember { Animatable(1f) }
    LaunchedEffect(revealKey) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(durationMillis = 760, easing = FastOutSlowInEasing))
    }
    val drift: Float
    if (animated) {
        val transition = rememberInfiniteTransition(label = "gooey-plus")
        drift = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "gooey-phase"
        ).value
    } else {
        drift = 0.18f
    }

    val colors = palette.composeColors()
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val side = minOf(w, h)
        if (side <= 0f) return@Canvas
        val t = reveal.value.coerceIn(0f, 1f)
        val cx = w / 2f
        val cy = h / 2f
        val twoPi = (2.0 * Math.PI).toFloat()
        val breathe = 0.5f + 0.5f * sin(drift * twoPi * 2f)
        val halfArm = side * (0.16f + 0.022f * breathe)
        val armLength = side * (0.40f + 0.04f * breathe)
        val fillet = halfArm * 0.62f
        val gradient = Brush.linearGradient(
            colors = colors,
            start = Offset(0f, 0f),
            end = Offset(w, h)
        )

        val angle = drift * twoPi
        val orbitX = side * (0.95f - 0.51f * t)
        val orbitY = side * (0.64f - 0.38f * t)
        val dropRadius = side * 0.058f * (0.45f + 0.55f * t)
        drawCircle(
            brush = gradient,
            radius = dropRadius,
            center = Offset(cx + cos(angle) * orbitX, cy + sin(angle) * orbitY),
            alpha = t
        )
        drawCircle(
            brush = gradient,
            radius = dropRadius * 0.82f,
            center = Offset(cx - cos(angle) * orbitX, cy - sin(angle) * orbitY),
            alpha = t
        )

        scale(scale = 0.82f + 0.18f * t, pivot = Offset(cx, cy)) {
            val shape = Path().apply {
                fillType = PathFillType.NonZero
                val corner = CornerRadius(halfArm * 0.8f, halfArm * 0.8f)
                addRoundRect(
                    RoundRect(cx - armLength, cy - halfArm, cx + armLength, cy + halfArm, corner)
                )
                addRoundRect(
                    RoundRect(cx - halfArm, cy - armLength, cx + halfArm, cy + armLength, corner)
                )
                val corners = listOf(
                    Offset(cx - halfArm, cy - halfArm),
                    Offset(cx + halfArm, cy - halfArm),
                    Offset(cx - halfArm, cy + halfArm),
                    Offset(cx + halfArm, cy + halfArm)
                )
                corners.forEach { c ->
                    addOval(Rect(c.x - fillet, c.y - fillet, c.x + fillet, c.y + fillet))
                }
            }
            drawPath(path = shape, brush = gradient, alpha = t)
            drawPath(
                path = shape,
                color = Color.White.copy(alpha = 0.42f * t),
                style = Stroke(
                    width = (side * 0.03f).coerceAtLeast(1f),
                    join = StrokeJoin.Round
                )
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.55f * t),
                radius = side * 0.032f,
                center = Offset(cx - halfArm * 0.25f, cy - armLength * 0.52f)
            )
        }
    }
}
