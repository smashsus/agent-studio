package com.smashsus.agentstudio.overlay

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.smashsus.agentstudio.MainActivity
import com.smashsus.agentstudio.R
import com.smashsus.agentstudio.agent.AgentEngine
import com.smashsus.agentstudio.agent.AgentListener

/**
 * Hosts the floating console and keeps the agent alive while the user switches between apps.
 * The overlay is non-focusable except while the command field is open, so touches outside the
 * console reach the app underneath and the agent can operate normally.
 */
class AgentOverlayService : Service(), OverlayPanel.Callbacks, AgentListener {

    private lateinit var windowManager: WindowManager
    private lateinit var engine: AgentEngine
    private var panel: OverlayPanel? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var typing = false

    private val density: Float get() = resources.displayMetrics.density
    private val panelWidth: Int
        get() = minOf(dp(360), resources.displayMetrics.widthPixels - dp(12)).coerceAtLeast(dp(240))
    private val collapsedWidth: Int
        get() = minOf(panelWidth, dp(308))

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startAsForeground()
        OverlayRuntime.setRunning(true)

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        engine = AgentEngine(applicationContext, this)

        val newPanel = OverlayPanel(this, this)
        val params = WindowManager.LayoutParams(
            panelWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = statusBarHeight() + dp(6)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED
        }
        val added = runCatching {
            windowManager.addView(newPanel.view, params)
        }.isSuccess
        if (!added) {
            OverlayRuntime.setRunning(false)
            stopSelf()
            return
        }
        panel = newPanel
        layoutParams = params
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        if (::engine.isInitialized) engine.destroy()
        panel?.let { p -> runCatching { windowManager.removeView(p.view) } }
        panel = null
        layoutParams = null
        OverlayRuntime.setRunning(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    // ---- OverlayPanel.Callbacks ----

    override fun onCollapseRequested() {
        panel?.setCollapsed(true)
        resize(collapsedWidth)
    }

    override fun onExpandRequested() {
        panel?.setCollapsed(false)
        resize(panelWidth)
    }

    override fun onTypingChanged(typing: Boolean) {
        this.typing = typing
        resize(panelWidth)
        val params = layoutParams ?: return
        if (typing) {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        } else {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
        }
        runCatching { windowManager.updateViewLayout(panel?.view ?: return, params) }
    }

    override fun onSubmit(text: String) {
        val currentPanel = panel ?: return
        typing = false
        currentPanel.resetForNewCommand()
        currentPanel.showWorking("Starting", "Reading the current screen…")
        currentPanel.setCollapsed(true)
        resize(collapsedWidth)
        updateNotification("Working on: ${text.take(70)}")
        engine.submit(text)
    }

    override fun onCloseRequested() {
        stopSelf()
    }

    // ---- AgentListener ----

    override fun onWorking(status: String, detail: String) {
        panel?.showWorking(status, detail)
    }

    override fun onActionLog(entries: List<String>) {
        panel?.showLog(entries)
    }

    override fun onFinished(message: String) {
        expandAndShow()
        panel?.showFinished(message)
    }

    override fun onFailed(message: String) {
        expandAndShow()
        panel?.showFailed(message)
    }

    private fun expandAndShow() {
        panel?.setCollapsed(false)
        resize(panelWidth)
        updateNotification(getString(R.string.notification_text))
    }

    private fun resize(width: Int) {
        val params = layoutParams ?: return
        val view = panel?.view ?: return
        if (params.width == width) return
        params.width = width
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun applyIdleFlags() {
        val params = layoutParams ?: return
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING or
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
        runCatching { windowManager.updateViewLayout(panel?.view ?: return, params) }
    }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
    }

    private fun dp(value: Int): Int = (value * density).toInt().coerceAtLeast(1)

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun startAsForeground() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(getString(R.string.notification_text)), type)
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(text: String) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_agent)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, "Stop agent", stopIntent())
            .build()

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        )
        return PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun stopIntent(): PendingIntent {
        val intent = Intent(this, AgentOverlayService::class.java).setAction(ACTION_STOP)
        return PendingIntent.getService(
            this, 1, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_START = "com.smashsus.agentstudio.action.START_AGENT"
        const val ACTION_STOP = "com.smashsus.agentstudio.action.STOP_AGENT"
        private const val CHANNEL_ID = "agent_overlay"
        private const val NOTIFICATION_ID = 4101

        fun start(context: Context) {
            val intent = Intent(context, AgentOverlayService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AgentOverlayService::class.java))
        }
    }
}
