package com.example.live

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.app.AgentStudioApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Foreground overlay service for Live mode: draggable HUD pill, live captions, click-through ink layer,
 * optional always-listening voice input and spoken replies. Runs while the user is in other apps.
 */
class LiveOverlayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var windowManager: WindowManager
    private lateinit var manager: LiveSessionManager

    private var inkView: InkOverlayView? = null
    private var hudRoot: LinearLayout? = null
    private var hudParams: WindowManager.LayoutParams? = null
    private var pillRow: LinearLayout? = null
    private var captionView: TextView? = null
    private var statusDot: TextView? = null
    private var statusText: TextView? = null
    private var micButton: TextView? = null
    private var typeButton: TextView? = null

    private var inputPanel: LinearLayout? = null
    private var inputEdit: EditText? = null
    private var inputParams: WindowManager.LayoutParams? = null
    private var inputShown = false

    private var speechRecognizer: SpeechRecognizer? = null
    private var speechListening = false
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var wasActive = false
    private var errorStopping = false

    private val density: Float get() = resources.displayMetrics.density
    private fun dp(v: Int): Int = (v * density).toInt()

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        manager = (application as AgentStudioApp).container.liveSessionManager
        initTts()
        scope.launch {
            manager.state.collect { state -> render(state) }
        }
        scope.launch {
            manager.inkCommands.collect { command ->
                when (command) {
                    is InkCommand.Add -> inkView?.addMark(command.mark)
                    InkCommand.Clear -> inkView?.clear()
                }
            }
        }
        scope.launch {
            manager.speakRequests.collect { text -> speak(text) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                manager.stopSession()
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val notification = buildNotification()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceCompat.startForeground(
                        this,
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
            }
        }
        if (!ensureOverlays()) {
            stopSelf()
            return START_NOT_STICKY
        }
        manager.startSession()
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopListening()
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        handler.removeCallbacksAndMessages(null)
        removeOverlay(inkView)
        removeOverlay(hudRoot)
        removeOverlay(inputPanel)
        inkView = null
        hudRoot = null
        inputPanel = null
        scope.cancel()
        super.onDestroy()
    }

    private fun removeOverlay(view: View?) {
        view ?: return
        runCatching { windowManager.removeViewImmediate(view) }
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun ensureOverlays(): Boolean {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Grant \"Display over other apps\" to use Live overlay.", Toast.LENGTH_LONG).show()
            return false
        }
        if (inkView != null && hudRoot != null) return true
        return try {
            // Click-through ink layer under the HUD.
            val ink = InkOverlayView(this)
            val inkParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
            }
            windowManager.addView(ink, inkParams)
            inkView = ink

            val hud = buildHud()
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = dp(12)
                y = dp(104)
            }
            windowManager.addView(hud, params)
            hudRoot = hud
            hudParams = params

            buildInputPanel()
            true
        } catch (t: Throwable) {
            Toast.makeText(this, "Could not show Live overlay: ${t.message ?: "unknown error"}", Toast.LENGTH_LONG).show()
            false
        }
    }

    private fun roundedBg(fill: Int, stroke: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(fill)
            setStroke(dp(1), stroke)
        }

    private fun actionButton(label: String, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(TEXT_COLOR)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(5), dp(8), dp(5))
            background = roundedBg(0x331E3A4D, 0x6600E5FF, 14)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

    private fun buildHud(): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(2))
            clipChildren = false
            clipToPadding = false
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(0xF20A1220.toInt(), 0xAA00E5FF.toInt(), 28)
            setPadding(dp(12), dp(7), dp(8), dp(7))
        }
        statusDot = TextView(this).apply {
            text = "●"
            textSize = 12f
            setTextColor(ACCENT)
            setPadding(0, 0, dp(6), 0)
        }
        statusText = TextView(this).apply {
            text = "LIVE"
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(TEXT_COLOR)
            setPadding(0, 0, dp(8), 0)
        }
        micButton = actionButton("MIC") {
            manager.setVoiceEnabled(!manager.state.value.voiceEnabled)
        }
        typeButton = actionButton("TYPE") {
            toggleInput()
        }
        val stopButton = actionButton("STOP") {
            manager.stopSession()
            stopSelf()
        }.apply {
            setTextColor(STOP_COLOR)
            background = roundedBg(0x33FF5A6E, 0x88FF5A6E.toInt(), 14)
        }
        row.addView(statusDot, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        row.addView(statusText, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        listOf(micButton!!, typeButton!!, stopButton).forEach { button ->
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.marginStart = dp(4)
            row.addView(button, lp)
        }

        // Drag the pill (buttons still receive their own clicks).
        row.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var downRawX = 0f
            private var downRawY = 0f
            override fun onTouch(v: View, event: MotionEvent): Boolean {
                val params = hudParams ?: return false
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        downRawX = event.rawX
                        downRawY = event.rawY
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = startX + (event.rawX - downRawX).toInt()
                        params.y = startY + (event.rawY - downRawY).toInt().coerceAtLeast(0)
                        runCatching { windowManager.updateViewLayout(hudRoot, params) }
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return true
                }
                return false
            }
        })

        captionView = TextView(this).apply {
            textSize = 13f
            setTextColor(TEXT_COLOR)
            background = roundedBg(0xD9050B14.toInt(), 0x8800E5FF.toInt(), 16)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            maxWidth = dp(310)
            maxLines = 5
            visibility = View.GONE
        }
        val rowLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        root.addView(row, rowLp)
        val captionLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6)
        }
        root.addView(captionView, captionLp)
        return root
    }

    private fun buildInputPanel() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(0xF50A1220.toInt(), 0xAA00E5FF.toInt(), 24)
            setPadding(dp(10), dp(6), dp(6), dp(6))
            visibility = View.GONE
        }
        val edit = EditText(this).apply {
            hint = "Ask Live..."
            setTextColor(TEXT_COLOR)
            setHintTextColor(MUTED_COLOR)
            textSize = 14f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            maxLines = 2
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(dp(6), dp(8), dp(6), dp(8))
        }
        val send = actionButton("SEND") {
            val text = edit.text?.toString().orEmpty().trim()
            if (text.isNotEmpty()) {
                manager.sendCommand(text)
                edit.setText("")
                hideInput()
            }
        }
        panel.addView(edit, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        panel.addView(send, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(4)
        })
        val metrics = resources.displayMetrics
        val params = WindowManager.LayoutParams(
            (metrics.widthPixels - dp(24)).coerceAtLeast(dp(220)),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            x = dp(12)
            y = dp(96)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        runCatching { windowManager.addView(panel, params) }
        inputPanel = panel
        inputEdit = edit
        inputParams = params
    }

    private fun toggleInput() {
        if (inputShown) hideInput() else showInput()
    }

    private fun showInput() {
        val panel = inputPanel ?: return
        val edit = inputEdit ?: return
        val params = inputParams ?: return
        params.flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        panel.visibility = View.VISIBLE
        runCatching { windowManager.updateViewLayout(panel, params) }
        inputShown = true
        edit.requestFocus()
        edit.postDelayed({
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT)
        }, 120)
    }

    private fun hideInput() {
        val panel = inputPanel ?: return
        val edit = inputEdit ?: return
        val params = inputParams ?: return
        inputShown = false
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(edit.windowToken, 0)
        edit.clearFocus()
        panel.visibility = View.GONE
        params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        runCatching { windowManager.updateViewLayout(panel, params) }
    }

    private fun render(state: LiveUiState) {
        val dotColor = when (state.status) {
            LiveStatus.LISTENING -> ACCENT
            LiveStatus.THINKING -> WARN_COLOR
            LiveStatus.ACTING -> OK_COLOR
            LiveStatus.ERROR -> STOP_COLOR
            else -> MUTED_COLOR
        }
        statusDot?.setTextColor(dotColor)
        statusText?.text = when (state.status) {
            LiveStatus.LISTENING -> "LIVE"
            LiveStatus.THINKING -> "THINKING"
            LiveStatus.ACTING -> "ACTING"
            LiveStatus.ERROR -> "ERROR"
            else -> state.status.label.uppercase()
        }
        micButton?.text = if (state.voiceEnabled) "MIC ON" else "MIC OFF"
        micButton?.setTextColor(if (state.voiceEnabled) ACCENT else MUTED_COLOR)
        typeButton?.setTextColor(if (inputShown) ACCENT else TEXT_COLOR)

        val shown = when {
            state.error != null -> "Error: ${state.error}"
            state.status == LiveStatus.THINKING -> state.caption.ifBlank { "Thinking…" }
            state.status == LiveStatus.ACTING -> state.caption.ifBlank { "Acting…" }
            state.userText.isNotBlank() -> "You: ${state.userText}"
            else -> state.caption
        }
        captionView?.text = shown
        captionView?.visibility = if (shown.isBlank()) View.GONE else View.VISIBLE

        if (state.active && state.voiceEnabled) startListening() else stopListening()
        if (!state.speakReplies) runCatching { tts?.stop() }
        if (state.active) {
            wasActive = true
        } else if (!wasActive && state.error != null && !errorStopping) {
            // Session failed pre-flight (missing consent / accessibility / provider). Tell the user, then close.
            errorStopping = true
            Toast.makeText(this, state.error, Toast.LENGTH_LONG).show()
            handler.postDelayed({ stopSelf() }, 2600L)
        } else if (!state.active && wasActive) {
            stopSelf()
        }
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun startListening() {
        if (!hasMicPermission()) return
        if (speechListening) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return
        val recognizer = speechRecognizer ?: runCatching {
            SpeechRecognizer.createSpeechRecognizer(this).also {
                it.setRecognitionListener(recognitionListener)
                speechRecognizer = it
            }
        }.getOrNull() ?: return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
        }
        speechListening = true
        runCatching { recognizer.startListening(intent) }.onFailure { speechListening = false }
    }

    private fun stopListening() {
        if (!speechListening && speechRecognizer == null) return
        speechListening = false
        runCatching { speechRecognizer?.cancel() }
        handler.removeCallbacks(restartSpeech)
    }

    private val restartSpeech = Runnable {
        val state = manager.state.value
        if (state.active && state.voiceEnabled && !speechListening) startListening()
    }

    private fun scheduleSpeechRestart(delayMs: Long = 450L) {
        handler.removeCallbacks(restartSpeech)
        handler.postDelayed(restartSpeech, delayMs)
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (!text.isNullOrBlank()) manager.updatePartialTranscript(text)
        }

        override fun onResults(results: Bundle?) {
            speechListening = false
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
            if (text.isNotEmpty()) {
                manager.updatePartialTranscript("")
                manager.sendCommand(text)
            }
            scheduleSpeechRestart(500L)
        }

        override fun onError(error: Int) {
            speechListening = false
            val state = manager.state.value
            if (state.active && state.voiceEnabled) {
                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    manager.updatePartialTranscript("")
                } else {
                    scheduleSpeechRestart(if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1200L else 550L)
                }
            }
        }
    }

    private fun initTts() {
        runCatching {
            tts = TextToSpeech(this) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                if (ttsReady) {
                    runCatching { tts?.language = Locale.US }
                }
            }
        }
    }

    private fun speak(text: String) {
        if (!manager.state.value.speakReplies) return
        if (!ttsReady) return
        val clean = text.replace(Regex("[*_`#]"), "").trim()
        if (clean.isEmpty()) return
        runCatching {
            tts?.speak(clean.take(600), TextToSpeech.QUEUE_FLUSH, null, "live_${System.currentTimeMillis()}")
        }
    }

    private fun buildNotification(): Notification {
        ensureChannel()
        val stopIntent = Intent(this, LiveOverlayService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Agent Studio Live")
            .setContentText("Real-time screen copilot active. Tap Stop to end.")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "Stop", stopPending)
        packageManager.getLaunchIntentForPackage(packageName)?.let { launch ->
            val contentPending = PendingIntent.getActivity(
                this,
                1,
                launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.setContentIntent(contentPending)
        }
        return builder.build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Agent Studio Live",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Ongoing notification while Skydive-style Live mode is active."
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        const val ACTION_START = "com.example.live.action.START"
        const val ACTION_STOP = "com.example.live.action.STOP"
        private const val CHANNEL_ID = "agent_studio_live"
        private const val NOTIFICATION_ID = 4781

        private val ACCENT = Color.parseColor("#00E5FF")
        private val TEXT_COLOR = Color.parseColor("#EAF7FF")
        private val MUTED_COLOR = Color.parseColor("#9BB3C7")
        private val WARN_COLOR = Color.parseColor("#FFD166")
        private val OK_COLOR = Color.parseColor("#5EF2A6")
        private val STOP_COLOR = Color.parseColor("#FF5A6E")

        fun start(context: Context) {
            val intent = Intent(context, LiveOverlayService::class.java).setAction(ACTION_START)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, LiveOverlayService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
        }
    }
}
