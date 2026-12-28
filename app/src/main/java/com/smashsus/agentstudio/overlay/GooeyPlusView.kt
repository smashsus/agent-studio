package com.smashsus.agentstudio.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import com.smashsus.agentstudio.data.ModelPalette
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animated gooey plus mark for the floating console. The plus is built from two rounded rects
 * plus four fillet circles, filled with the active model palette's gradient, with two orbiting
 * droplets that visually merge with the arms.
 */
class GooeyPlusView(
    context: Context,
    palette: ModelPalette,
    private val pixelSize: Int
) : View(context) {

    private var palette = palette
    private var phase = 0f
    private val shape = Path()
    private val rect = RectF()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(120, 255, 255, 255)
    }
    private val highlight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(140, 255, 255, 255)
    }
    private val droplet = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 5200L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        layoutParams = ViewGroup.LayoutParams(pixelSize, pixelSize)
        rim.strokeWidth = (pixelSize * 0.035f).coerceAtLeast(1f)
    }

    fun setPalette(next: ModelPalette) {
        if (next != palette) {
            palette = next
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!animator.isStarted) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val side = minOf(w, h)
        val cx = w / 2f
        val cy = h / 2f
        val twoPi = (2.0 * Math.PI).toFloat()
        val breathe = 0.5f + 0.5f * sin(phase * twoPi * 2f)
        val halfArm = side * (0.16f + 0.022f * breathe)
        val armLength = side * (0.40f + 0.04f * breathe)
        val fillet = halfArm * 0.62f

        val stops = if (palette.rainbow) palette.colors.toIntArray() else intArrayOf(palette.primary, palette.secondary, palette.tertiary)
        fill.shader = LinearGradient(0f, 0f, w, h, stops, null, Shader.TileMode.CLAMP)
        droplet.shader = fill.shader

        // Orbiting goo droplets that touch the arms on their inner swing.
        val angle = phase * twoPi
        val orbitX = side * 0.44f
        val orbitY = side * 0.26f
        val dotRadius = side * 0.058f
        canvas.drawCircle(cx + cos(angle) * orbitX, cy + sin(angle) * orbitY, dotRadius, droplet)
        canvas.drawCircle(cx - cos(angle) * orbitX, cy - sin(angle) * orbitY, dotRadius * 0.82f, droplet)

        shape.reset()
        shape.fillType = Path.FillType.NON_ZERO
        val corner = halfArm * 0.8f
        rect.set(cx - armLength, cy - halfArm, cx + armLength, cy + halfArm)
        shape.addRoundRect(rect, corner, corner, Path.Direction.CW)
        rect.set(cx - halfArm, cy - armLength, cx + halfArm, cy + armLength)
        shape.addRoundRect(rect, corner, corner, Path.Direction.CW)
        shape.addCircle(cx - halfArm, cy - halfArm, fillet, Path.Direction.CW)
        shape.addCircle(cx + halfArm, cy - halfArm, fillet, Path.Direction.CW)
        shape.addCircle(cx - halfArm, cy + halfArm, fillet, Path.Direction.CW)
        shape.addCircle(cx + halfArm, cy + halfArm, fillet, Path.Direction.CW)

        canvas.drawPath(shape, fill)
        canvas.drawPath(shape, rim)
        canvas.drawCircle(cx - halfArm * 0.25f, cy - armLength * 0.52f, side * 0.035f, highlight)
    }
}
