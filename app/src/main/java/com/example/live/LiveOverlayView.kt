package com.example.live

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Full-screen click-through neon "ink" layer: boxes, circles, arrows, labels and tap ripples. */
class InkOverlayView(context: Context) : View(context) {
    private val marks = mutableListOf<InkMark>()
    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity
    private var animating = false

    private val cyan = Color.parseColor("#00E5FF")
    private val outerGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(70, 0, 229, 255)
        strokeWidth = 10f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val innerStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = cyan
        strokeWidth = 3.2f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val labelBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(225, 6, 14, 24)
    }
    private val labelBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(200, 0, 229, 255)
        strokeWidth = 1.4f * density
    }
    private val labelText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EAF7FF")
        textSize = 12.5f * scaledDensity
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
    }
    private val rippleFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rippleStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private val animator = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            marks.removeAll { mark ->
                if (mark.kind == InkKind.TAP) now - mark.createdAt > 850L else now - mark.createdAt > 6000L
            }
            invalidate()
            if (marks.isNotEmpty()) {
                postOnAnimation(this)
            } else {
                animating = false
            }
        }
    }

    fun addMark(mark: InkMark) {
        marks.add(mark)
        if (marks.size > 40) marks.removeAt(0)
        invalidate()
        if (!animating) {
            animating = true
            postOnAnimation(animator)
        }
    }

    fun clear() {
        marks.clear()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val now = System.currentTimeMillis()
        for (mark in marks) {
            val x1 = mark.x1 * w
            val y1 = mark.y1 * h
            val x2 = mark.x2 * w
            val y2 = mark.y2 * h
            when (mark.kind) {
                InkKind.BOX -> drawBox(canvas, x1, y1, x2, y2, mark.label, w, h)
                InkKind.CIRCLE -> drawCircleMark(canvas, x1, y1, x2, y2, mark.label, w, h)
                InkKind.ARROW -> drawArrow(canvas, x1, y1, x2, y2, mark.label, w, h)
                InkKind.LABEL -> drawLabel(canvas, x1, y1, mark.label.ifBlank { "Here" }, w, h)
                InkKind.TAP -> drawTap(canvas, x1, y1, now - mark.createdAt)
            }
        }
    }

    private fun drawBox(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, label: String, w: Float, h: Float) {
        val left = min(x1, x2)
        val top = min(y1, y2)
        val right = max(x1, x2)
        val bottom = max(y1, y2)
        val rect = RectF(
            if (right - left < 12f * density) left - 22f * density else left,
            if (bottom - top < 12f * density) top - 22f * density else top,
            if (right - left < 12f * density) right + 22f * density else right,
            if (bottom - top < 12f * density) bottom + 22f * density else bottom
        )
        val radius = 14f * density
        canvas.drawRoundRect(rect, radius, radius, outerGlow)
        canvas.drawRoundRect(rect, radius, radius, innerStroke)
        if (label.isNotBlank()) drawLabel(canvas, rect.left / w, (rect.top - 34f * density).coerceAtLeast(8f * density) / h, label, w, h)
    }

    private fun drawCircleMark(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, label: String, w: Float, h: Float) {
        val rect = if (hypot(x2 - x1, y2 - y1) < 10f * density) {
            val r = 44f * density
            RectF(x1 - r, y1 - r, x1 + r, y1 + r)
        } else {
            RectF(min(x1, x2), min(y1, y2), max(x1, x2), max(y1, y2))
        }
        canvas.drawOval(rect, outerGlow)
        canvas.drawOval(rect, innerStroke)
        if (label.isNotBlank()) drawLabel(canvas, rect.left / w, (rect.top - 34f * density).coerceAtLeast(8f * density) / h, label, w, h)
    }

    private fun drawArrow(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, label: String, w: Float, h: Float) {
        val dx = x2 - x1
        val dy = y2 - y1
        if (hypot(dx, dy) < 2f) return
        canvas.drawLine(x1, y1, x2, y2, outerGlow)
        canvas.drawLine(x1, y1, x2, y2, innerStroke)
        val angle = atan2(dy.toDouble(), dx.toDouble())
        val head = 26f * density
        val spread = Math.toRadians(28.0)
        val ax1 = x2 - (head * cos(angle - spread)).toFloat()
        val ay1 = y2 - (head * sin(angle - spread)).toFloat()
        val ax2 = x2 - (head * cos(angle + spread)).toFloat()
        val ay2 = y2 - (head * sin(angle + spread)).toFloat()
        canvas.drawLine(x2, y2, ax1, ay1, outerGlow)
        canvas.drawLine(x2, y2, ax2, ay2, outerGlow)
        canvas.drawLine(x2, y2, ax1, ay1, innerStroke)
        canvas.drawLine(x2, y2, ax2, ay2, innerStroke)
        if (label.isNotBlank()) drawLabel(canvas, x2 / w, (y2 - 44f * density).coerceAtLeast(8f * density) / h, label, w, h)
    }

    private fun drawLabel(canvas: Canvas, nx: Float, ny: Float, text: String, w: Float, h: Float) {
        val padH = 10f * density
        val padV = 6f * density
        val textWidth = labelText.measureText(text)
        val fm = labelText.fontMetrics
        val textHeight = fm.descent - fm.ascent
        val boxWidth = textWidth + padH * 2
        val boxHeight = textHeight + padV * 2
        var left = nx * w
        var top = ny * h
        if (left + boxWidth > w - 8f * density) left = (w - boxWidth - 8f * density).coerceAtLeast(8f * density)
        if (top + boxHeight > h - 8f * density) top = (h - boxHeight - 8f * density).coerceAtLeast(8f * density)
        left = left.coerceAtLeast(8f * density)
        top = top.coerceAtLeast(8f * density)
        val rect = RectF(left, top, left + boxWidth, top + boxHeight)
        canvas.drawRoundRect(rect, 12f * density, 12f * density, labelBg)
        canvas.drawRoundRect(rect, 12f * density, 12f * density, labelBorder)
        val baseline = top + padV - fm.ascent
        canvas.drawText(text, left + padH, baseline, labelText)
    }

    private fun drawTap(canvas: Canvas, x: Float, y: Float, elapsedMs: Long) {
        val progress = (elapsedMs / 750f).coerceIn(0f, 1f)
        val radius = 18f * density + 74f * density * progress
        val alpha = ((1f - progress) * 230f).toInt().coerceIn(0, 255)
        val fillColor = Color.argb((alpha * 0.35f).toInt(), 0, 229, 255)
        val strokeColor = Color.argb(alpha, 0, 229, 255)
        rippleFill.color = fillColor
        rippleStroke.color = strokeColor
        rippleStroke.strokeWidth = 3f * density
        canvas.drawCircle(x, y, radius, rippleStroke)
        canvas.drawCircle(x, y, max(6f * density, radius * 0.35f), rippleFill)
    }
}
