package com.smashsus.agentstudio.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.smashsus.agentstudio.R
import com.smashsus.agentstudio.data.ModelPalette
import com.smashsus.agentstudio.data.OverlaySettings
import kotlin.math.abs

/**
 * Programmatic floating console with a glass, model-tinted look. It has three visual states:
 *  - collapsed top bar (small footprint while the agent works),
 *  - expanded console (read progress, type a command),
 *  - typing mode (the overlay window becomes focusable so the keyboard can open).
 *
 * The header doubles as a drag handle; position is owned by the service.
 */
class OverlayPanel(
    private val context: Context,
    private val callbacks: Callbacks,
    initialSettings: OverlaySettings = OverlaySettings.DEFAULT,
    initialPalette: ModelPalette = ModelPalette.DEFAULT
) {
    interface Callbacks {
        fun onCollapseRequested()
        fun onExpandRequested()
        fun onTypingChanged(typing: Boolean)
        fun onSubmit(text: String)
        fun onCloseRequested()
        fun onDragBy(dx: Float, dy: Float)
        fun onDragEnd()
    }

    val view: View
    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val sans: Typeface = ResourcesCompat.getFont(context, R.font.space_grotesk)
        ?: Typeface.SANS_SERIF
    private val mono: Typeface = ResourcesCompat.getFont(context, R.font.jetbrains_mono)
        ?: Typeface.MONOSPACE

    private var appearance = initialSettings.sanitized()
    private var palette = initialPalette
    private var currentStatus = "READY"

    private val card: LinearLayout
    private val sheen: View
    private val mark: GooeyPlusView
    private val statusView: TextView
    private val collapsedDetail: TextView
    private val detailView: TextView
    private val logView: TextView
    private val expandedContent: LinearLayout
    private val promptRow: TextView
    private val inputRow: LinearLayout
    private val editText: EditText
    private val minimizeRow: TextView
    private val headerRow: LinearLayout
    private val sendButton: TextView

    private var collapsed = false
    private var typing = false
    private var logCount = 0
    private var lastDetail = DEFAULT_DETAIL

    init {
        val root = FrameLayout(context).apply {
            setPadding(dp(6), dp(4), dp(6), dp(6))
            clipToPadding = false
        }
        card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            elevation = dp(8).toFloat()
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }

        sheen = View(context)
        card.addView(sheen, LinearLayout.LayoutParams(MATCH, dp(3)).apply { bottomMargin = dp(10) })

        headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(30)
        }
        mark = GooeyPlusView(context, initialPalette, dp(24))
        headerRow.addView(mark, LinearLayout.LayoutParams(dp(24), dp(24)))
        val brand = label("AGENT STUDIO", 10f, mono, 0.16f).apply {
            setTextColor(MUTED)
        }
        headerRow.addView(brand, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(8) })
        statusView = label("READY", 10f, mono, 0.10f).apply {
            setTypeface(Typeface.create(mono, Typeface.BOLD))
        }
        headerRow.addView(statusView, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(8) })
        collapsedDetail = label("", 12f, sans, 0f).apply {
            setTextColor(SOFT_TEXT)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        headerRow.addView(
            collapsedDetail,
            LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(10) }
        )
        val grip = GripView(context, dp(2), MUTED).apply {
            contentDescription = "Drag to move the console"
        }
        headerRow.addView(grip, LinearLayout.LayoutParams(dp(18), dp(28)).apply { marginStart = dp(4) })
        val close = label("×", 20f, sans, 0f).apply {
            setTextColor(MUTED)
            gravity = Gravity.CENTER
            contentDescription = "Stop agent and close overlay"
            setOnClickListener { callbacks.onCloseRequested() }
        }
        headerRow.addView(close, LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginStart = dp(2) })
        card.addView(headerRow, LinearLayout.LayoutParams(MATCH, WRAP))

        expandedContent = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        detailView = label(DEFAULT_DETAIL, 14f, sans, 0f).apply {
            setTextColor(INK_TEXT)
            setLineSpacing(dp(2).toFloat(), 1f)
            maxLines = 5
            ellipsize = TextUtils.TruncateAt.END
        }
        expandedContent.addView(detailView, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) })

        logView = label("", 10f, mono, 0f).apply {
            setTextColor(MUTED)
            setLineSpacing(dp(3).toFloat(), 1f)
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.START
            visibility = View.GONE
        }
        expandedContent.addView(logView, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })

        promptRow = label("Type a command…", 14f, sans, 0f).apply {
            setTextColor(SOFT_TEXT)
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(46)
            setPadding(dp(13), 0, dp(13), 0)
            setOnClickListener { beginTyping() }
        }
        expandedContent.addView(promptRow, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(12) })

        inputRow = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        editText = EditText(context).apply {
            typeface = sans
            textSize = 14f
            setTextColor(INK_TEXT)
            setHintTextColor(MUTED)
            hint = "Tell the agent what to do…"
            setPadding(dp(12), dp(10), dp(12), dp(10))
            minHeight = dp(46)
            maxLines = 3
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE
            imeOptions = EditorInfo.IME_ACTION_SEND
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    submitTyping()
                    true
                } else {
                    false
                }
            }
        }
        inputRow.addView(editText, LinearLayout.LayoutParams(MATCH, WRAP))
        val inputButtons = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        val cancel = label("Cancel", 12f, mono, 0.06f).apply {
            setTextColor(MUTED)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setOnClickListener { endTyping(clearText = false) }
        }
        inputButtons.addView(cancel, LinearLayout.LayoutParams(WRAP, WRAP))
        sendButton = label("SEND", 12f, mono, 0.08f).apply {
            setTypeface(Typeface.create(mono, Typeface.BOLD))
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(10), dp(20), dp(10))
            setOnClickListener { submitTyping() }
        }
        inputButtons.addView(sendButton, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(4) })
        inputRow.addView(inputButtons, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(4) })
        expandedContent.addView(inputRow, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(12) })

        minimizeRow = label("MINIMIZE", 10f, mono, 0.12f).apply {
            setTextColor(MUTED)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(10), dp(8), dp(2))
            setOnClickListener { collapse() }
        }
        expandedContent.addView(minimizeRow, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(2) })

        card.addView(expandedContent, LinearLayout.LayoutParams(MATCH, WRAP))
        root.addView(card, FrameLayout.LayoutParams(MATCH, WRAP))
        view = root

        applySettings(initialSettings, initialPalette)
        setupHeaderDrag()
        setCollapsed(false)
    }

    fun applySettings(settings: OverlaySettings, nextPalette: ModelPalette = palette) {
        appearance = settings.sanitized()
        palette = nextPalette
        val accent = effectiveAccent()
        val alpha = appearance.opacityPercent * 255 / 100

        val cardColors: IntArray = if (palette.rainbow) {
            (palette.colors.map { tintArgb(it, 0.24f, alpha) } + Color.argb(alpha, 7, 9, 11)).toIntArray()
        } else {
            intArrayOf(
                tintArgb(accent, 0.28f, alpha),
                tintArgb(palette.secondary, 0.15f, alpha),
                Color.argb(alpha, 7, 9, 11)
            )
        }
        card.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, cardColors).apply {
            cornerRadius = dp(appearance.cornerDp).toFloat()
            setStroke(dp(1), Color.argb(0x47, 255, 255, 255))
        }

        val sheenColors = if (palette.rainbow) {
            palette.colors.toIntArray()
        } else {
            intArrayOf(palette.primary, palette.secondary, palette.tertiary)
        }
        sheen.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, sheenColors).apply {
            cornerRadius = dp(2).toFloat()
        }

        mark.setPalette(palette)
        statusView.setTextColor(statusColor(currentStatus))
        promptRow.background = roundedBox(FIELD_FILL, FIELD_STROKE)
        editText.background = roundedBox(FIELD_FILL, accent)
        val sendColors = if (palette.rainbow) {
            palette.colors.toIntArray()
        } else {
            intArrayOf(palette.primary, palette.secondary)
        }
        sendButton.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, sendColors).apply {
            cornerRadius = dp(14).toFloat()
        }
        sendButton.setTextColor(onAccentColor(accent))
    }

    fun playOpenAnimation() {
        view.alpha = 0f
        view.scaleX = 0.88f
        view.scaleY = 0.88f
        view.translationY = -dp(14).toFloat()
        view.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setDuration(380L)
            .setInterpolator(DecelerateInterpolator(1.8f))
            .start()
    }

    fun playCloseAnimation(onEnd: () -> Unit) {
        view.animate()
            .alpha(0f)
            .scaleX(0.9f)
            .scaleY(0.9f)
            .translationY(-dp(10).toFloat())
            .setDuration(150L)
            .setInterpolator(AccelerateInterpolator())
            .withEndAction(onEnd)
            .start()
    }

    fun setCollapsed(collapsed: Boolean) {
        this.collapsed = collapsed
        expandedContent.visibility = if (collapsed) View.GONE else View.VISIBLE
        collapsedDetail.visibility = if (collapsed) View.VISIBLE else View.GONE
        if (collapsed) {
            collapsedDetail.text = buildCollapsedText()
        }
        headerRow.contentDescription = if (collapsed) "Expand Agent Studio console" else "Agent Studio"
    }

    fun showWorking(status: String, detail: String) {
        lastDetail = detail
        currentStatus = status
        statusView.text = status.uppercase()
        statusView.setTextColor(statusColor(status))
        detailView.text = detail
        if (collapsed) collapsedDetail.text = buildCollapsedText()
    }

    fun showLog(entries: List<String>) {
        logCount = entries.size
        logView.text = entries.joinToString("\n")
        logView.visibility = if (entries.isEmpty()) View.GONE else View.VISIBLE
    }

    fun showFinished(message: String) {
        lastDetail = message
        currentStatus = "DONE"
        statusView.text = "DONE"
        statusView.setTextColor(SUCCESS)
        detailView.setTextColor(INK_TEXT)
        detailView.text = message
        collapsedDetail.text = "Done"
    }

    fun showFailed(message: String) {
        lastDetail = message
        currentStatus = "ERROR"
        statusView.text = "ERROR"
        statusView.setTextColor(ERROR)
        detailView.setTextColor(INK_TEXT)
        detailView.text = message
        collapsedDetail.text = "Error"
    }

    fun resetForNewCommand() {
        detailView.setTextColor(INK_TEXT)
        logView.visibility = View.GONE
        logView.text = ""
        logCount = 0
    }

    fun logCount(): Int = logCount

    @SuppressLint("ClickableViewAccessibility")
    private fun setupHeaderDrag() {
        var downRawX = 0f
        var downRawY = 0f
        var lastRawX = 0f
        var lastRawY = 0f
        var dragging = false
        headerRow.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    lastRawX = downRawX
                    lastRawY = downRawY
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!dragging && (abs(event.rawX - downRawX) > touchSlop || abs(event.rawY - downRawY) > touchSlop)) {
                        dragging = true
                    }
                    if (dragging) {
                        callbacks.onDragBy(event.rawX - lastRawX, event.rawY - lastRawY)
                        lastRawX = event.rawX
                        lastRawY = event.rawY
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        callbacks.onDragEnd()
                    } else if (collapsed && !typing) {
                        callbacks.onExpandRequested()
                    }
                    dragging = false
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (dragging) callbacks.onDragEnd()
                    dragging = false
                    true
                }
                else -> false
            }
        }
    }

    private fun collapse() {
        if (typing) endTyping(clearText = false)
        callbacks.onCollapseRequested()
    }

    private fun beginTyping() {
        if (typing) return
        typing = true
        promptRow.visibility = View.GONE
        minimizeRow.visibility = View.GONE
        inputRow.visibility = View.VISIBLE
        callbacks.onTypingChanged(true)
        editText.post {
            editText.requestFocus()
            editText.setSelection(editText.text.length)
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(editText, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun submitTyping() {
        val command = editText.text?.toString()?.trim().orEmpty()
        if (command.isEmpty()) return
        endTyping(clearText = true)
        callbacks.onSubmit(command)
    }

    private fun endTyping(clearText: Boolean) {
        if (!typing) return
        typing = false
        if (clearText) editText.setText("")
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(editText.windowToken, 0)
        editText.clearFocus()
        inputRow.visibility = View.GONE
        promptRow.visibility = View.VISIBLE
        minimizeRow.visibility = View.VISIBLE
        callbacks.onTypingChanged(false)
    }

    private fun buildCollapsedText(): String {
        val status = statusView.text.toString().lowercase()
        return when (status) {
            "done", "error" -> status.replaceFirstChar { it.uppercase() }
            else -> "$status: ${lastDetail.replace('\n', ' ')}"
        }
    }

    private fun effectiveAccent(): Int =
        if (appearance.followModel) palette.primary else appearance.accentArgb

    private fun statusColor(status: String): Int = when (status.uppercase()) {
        "RETRYING" -> WARN
        "DONE" -> SUCCESS
        "ERROR" -> ERROR
        else -> effectiveAccent()
    }

    private fun onAccentColor(accent: Int): Int {
        if (palette.rainbow) return Color.WHITE
        return if (Color.luminance(accent) > 0.26f) Color.parseColor("#14110C") else Color.WHITE
    }

    private fun tintArgb(color: Int, amount: Float, alpha: Int): Int {
        val r = Color.red(color) * amount + 14f * (1f - amount)
        val g = Color.green(color) * amount + 17f * (1f - amount)
        val b = Color.blue(color) * amount + 20f * (1f - amount)
        return Color.argb(alpha, r.toInt().coerceIn(0, 255), g.toInt().coerceIn(0, 255), b.toInt().coerceIn(0, 255))
    }

    private fun label(text: String, sp: Float, face: Typeface, letterSpacing: Float): TextView =
        TextView(context).apply {
            this.text = text
            textSize = sp
            typeface = face
            if (letterSpacing != 0f) this.letterSpacing = letterSpacing
            includeFontPadding = false
        }

    private fun roundedBox(fill: Int, stroke: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(14).toFloat()
            setColor(fill)
            setStroke(dp(1), stroke)
        }

    private fun dp(value: Int): Int = (value * density).toInt().coerceAtLeast(1)

    /** Six-dot drag handle drawn without glyph or icon dependencies. */
    private class GripView(context: Context, private val dotRadius: Int, dotColor: Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dotColor
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val colX = floatArrayOf(width * 0.30f, width * 0.70f)
            val rowY = floatArrayOf(height * 0.24f, height * 0.50f, height * 0.76f)
            for (y in rowY) {
                for (x in colX) {
                    canvas.drawCircle(x, y, dotRadius.toFloat(), paint)
                }
            }
        }
    }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        const val DEFAULT_DETAIL = "Type a command and watch the agent work. Press × to stop."

        val WARN = Color.parseColor("#F2C14E")
        val SUCCESS = Color.parseColor("#8BD450")
        val ERROR = Color.parseColor("#FF6B6B")
        val INK_TEXT = Color.parseColor("#F5F2EA")
        val SOFT_TEXT = Color.parseColor("#C6CDCD")
        val MUTED = Color.parseColor("#9AA5A8")
        val FIELD_FILL = Color.argb(0x1F, 255, 255, 255)
        val FIELD_STROKE = Color.argb(0x2E, 255, 255, 255)
    }
}
