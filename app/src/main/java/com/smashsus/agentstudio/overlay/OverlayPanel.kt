package com.smashsus.agentstudio.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.smashsus.agentstudio.R

/**
 * Programmatic overlay console. It has three visual states:
 *  - collapsed top bar (small footprint while the agent works),
 *  - expanded console (read progress, type a command),
 *  - typing mode (the overlay window becomes focusable so the keyboard can open).
 */
class OverlayPanel(
    private val context: Context,
    private val callbacks: Callbacks
) {
    interface Callbacks {
        fun onCollapseRequested()
        fun onExpandRequested()
        fun onTypingChanged(typing: Boolean)
        fun onSubmit(text: String)
        fun onCloseRequested()
    }

    val view: View
    private val density = context.resources.displayMetrics.density
    private val sans: Typeface = ResourcesCompat.getFont(context, R.font.space_grotesk)
        ?: Typeface.SANS_SERIF
    private val mono: Typeface = ResourcesCompat.getFont(context, R.font.jetbrains_mono)
        ?: Typeface.MONOSPACE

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

    private var collapsed = false
    private var typing = false
    private var logCount = 0
    private var lastDetail = DEFAULT_DETAIL

    init {
        val root = FrameLayout(context).apply {
            setPadding(dp(6), dp(4), dp(6), dp(6))
            clipToPadding = false
        }
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(22).toFloat()
                setColor(Color.parseColor("#F50B0D0F"))
                setStroke(dp(1), Color.parseColor("#3A4348"))
            }
            elevation = dp(14).toFloat()
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }

        headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(28)
        }
        val mark = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(3).toFloat()
                setColor(ACCENT)
            }
        }
        headerRow.addView(mark, LinearLayout.LayoutParams(dp(8), dp(8)))
        val brand = label("AGENT STUDIO", 10f, mono, 0.16f).apply {
            setTextColor(MUTED)
        }
        headerRow.addView(brand, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(8) })
        statusView = label("READY", 10f, mono, 0.10f).apply {
            setTypeface(Typeface.create(mono, Typeface.BOLD))
            setTextColor(ACCENT)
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
        val close = label("×", 20f, sans, 0f).apply {
            setTextColor(MUTED)
            gravity = Gravity.CENTER
            contentDescription = "Stop agent and close overlay"
            setOnClickListener { callbacks.onCloseRequested() }
        }
        headerRow.addView(close, LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginStart = dp(4) })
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
            background = roundedBox(FIELD_BG, BORDER)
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
            background = roundedBox(FIELD_BG, ACCENT)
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
        val send = label("SEND", 12f, mono, 0.08f).apply {
            setTypeface(Typeface.create(mono, Typeface.BOLD))
            setTextColor(Color.parseColor("#1B0B04"))
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(10), dp(20), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(ACCENT)
            }
            setOnClickListener { submitTyping() }
        }
        inputButtons.addView(send, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(4) })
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

        headerRow.setOnClickListener {
            if (collapsed && !typing) callbacks.onExpandRequested()
        }
        setCollapsed(false)
    }

    fun setCollapsed(collapsed: Boolean) {
        this.collapsed = collapsed
        expandedContent.visibility = if (collapsed) View.GONE else View.VISIBLE
        collapsedDetail.visibility = if (collapsed) View.VISIBLE else View.GONE
        if (collapsed) {
            headerRow.isClickable = true
            collapsedDetail.text = buildCollapsedText()
        }
        headerRow.contentDescription = if (collapsed) "Expand Agent Studio console" else "Agent Studio"
    }

    fun showWorking(status: String, detail: String) {
        lastDetail = detail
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
        statusView.text = "DONE"
        statusView.setTextColor(SUCCESS)
        detailView.setTextColor(INK_TEXT)
        detailView.text = message
        collapsedDetail.text = "Done"
    }

    fun showFailed(message: String) {
        lastDetail = message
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
            "done", "error" -> statusView.text.toString().lowercase().replaceFirstChar { it.uppercase() }
            else -> "$status · ${lastDetail.replace('\n', ' ')}"
        }
    }

    private fun statusColor(status: String): Int = when (status.uppercase()) {
        "THINKING", "RETRYING" -> WARN
        "DONE" -> SUCCESS
        "ERROR" -> ERROR
        else -> ACCENT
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

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        const val DEFAULT_DETAIL = "Type a command and watch the agent work. Press × to stop."

        val ACCENT = Color.parseColor("#FF6B35")
        val WARN = Color.parseColor("#F2C14E")
        val SUCCESS = Color.parseColor("#8BD450")
        val ERROR = Color.parseColor("#FF6B6B")
        val INK_TEXT = Color.parseColor("#F3F0E8")
        val SOFT_TEXT = Color.parseColor("#C5CCCD")
        val MUTED = Color.parseColor("#95A0A4")
        val FIELD_BG = Color.parseColor("#1B2024")
        val BORDER = Color.parseColor("#313A3F")
    }
}
