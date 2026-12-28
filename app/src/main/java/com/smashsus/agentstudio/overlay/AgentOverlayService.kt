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
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.smashsus.agentstudio.MainActivity
import com.smashsus.agentstudio.R
import com.smashsus.agentstudio.agent.AgentEngine
import com.smashsus.agentstudio.agent.AgentListener
import com.smashsus.agentstudio.data.AgentStore
import com.smashsus.agentstudio.data.ModelPalette
import com.smashsus.agentstudio.data.OverlaySettings
import com.smashsus.agentstudio.data.OverlaySettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * Hosts the floating console and keeps the agent alive while the user switches between apps.
 * The overlay is non-focusable except while the command field is open, so touches outside the
 * console reach the app underneath and the agent can operate normally.
 */
class AgentOverlayService : Service(), OverlayPanel.Callbacks, AgentListener {

    private lateinit var windowManager: WindowManager
    private lateinit var engine: AgentEngine
    private lateinit var settingsStore: OverlaySettingsStore
    private var panel: OverlayPanel? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var typing = false
    private var collapsed = false
    private var settings = OverlaySettings.DEFAULT
    private var palette = ModelPalette.DEFAULT
    private var dragRemX = 0f
    private var dragRemY = 0f
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val density: Float get() = resources.displayMetrics.density
    private val screenWidth: Int get() = resources.displayMetrics.widthPixels
    private val screenHeight: Int get() = resources.displayMetrics.heightPixels

    private fun panelWidthFor(s: OverlaySettings): Int =
        minOf(dp(s.widthDp), screenWidth - dp(12)).coerceAtLeast(dp(200))

    private fun collapsedWidthFor(s: OverlaySettings): Int =
        minOf(dp(s.widthDp), dp(308), screenWidth - dp(12)).coerceAtLeast(dp(200))

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startAsForeground()
        OverlayRuntime.setRunning(true)

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        engine = AgentEngine(applicationContext, this)
        settingsStore = OverlaySettingsStore(this)
        settings = settingsStore.load()
        OverlayRuntime.setSettings(settings)
        palette = runCatching {
            AgentStore(applicationContext).activeProvider()?.let {
                ModelPalette.forModel(it.model, it.baseUrl)
            }
        }.getOrNull() ?: ModelPalette.DEFAULT
        OverlayRuntime.setPalette(palette)

        val width = panelWidthFor(settings)
        val newPanel = OverlayPanel(this, this, settings, palette)
        val params = WindowManager.LayoutParams(
            width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resolveX(settings, width)
            y = resolveY(settings)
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
        newPanel.playOpenAnimation()
        Toast.makeText(applicationContext, "Agent console opened", Toast.LENGTH_SHORT).show()

        serviceScope.launch {
            OverlayRuntime.settings.collect { next -> applySettings(next) }
        }
        serviceScope.launch {
            OverlayRuntime.palette.collect { next ->
                palette = next
                panel?.applySettings(settings, next)
            }
        }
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
        serviceScope.cancel()
        if (::engine.isInitialized) engine.destroy()
        if (panel != null) {
            panel?.let { p -> runCatching { windowManager.removeView(p.view) } }
            Toast.makeText(applicationContext, "Agent console closed", Toast.LENGTH_SHORT).show()
        }
        panel = null
        layoutParams = null
        OverlayRuntime.setRunning(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    // ---- OverlayPanel.Callbacks ----

    override fun onCollapseRequested() {
        collapsed = true
        panel?.setCollapsed(true)
        resize(collapsedWidthFor(settings))
    }

    override fun onExpandRequested() {
        collapsed = false
        panel?.setCollapsed(false)
        resize(panelWidthFor(settings))
    }

    override fun onTypingChanged(typing: Boolean) {
        this.typing = typing
        resize(panelWidthFor(settings))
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
        if (settings.autoCollapse) {
            collapsed = true
            currentPanel.setCollapsed(true)
            resize(collapsedWidthFor(settings))
        } else {
            collapsed = false
            currentPanel.setCollapsed(false)
            resize(panelWidthFor(settings))
        }
        updateNotification("Working on: ${text.take(70)}")
        engine.submit(text)
    }

    override fun onCloseRequested() {
        stopSelf()
    }

    override fun onDragBy(dx: Float, dy: Float) {
        val params = layoutParams ?: return
        val view = panel?.view ?: return
        dragRemX += dx
        dragRemY += dy
        val stepX = dragRemX.toInt()
        val stepY = dragRemY.toInt()
        if (stepX == 0 && stepY == 0) return
        dragRemX -= stepX
        dragRemY -= stepY
        val maxX = (screenWidth - params.width).coerceAtLeast(0)
        val maxY = (screenHeight - dp(56)).coerceAtLeast(0)
        params.x = (params.x + stepX).coerceIn(0, maxX)
        params.y = (params.y + stepY).coerceIn(0, maxY)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    override fun onDragEnd() {
        dragRemX = 0f
        dragRemY = 0f
        val params = layoutParams ?: return
        val next = settings.copy(offsetX = params.x, offsetY = params.y)
        if (next != settings) {
            settingsStore.save(next)
            OverlayRuntime.setSettings(next)
        }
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
        collapsed = false
        panel?.setCollapsed(false)
        resize(panelWidthFor(settings))
        updateNotification(getString(R.string.notification_text))
    }

    // ---- geometry & appearance ----

    private fun resolveX(s: OverlaySettings, width: Int): Int {
        val maxX = (screenWidth - width).coerceAtLeast(0)
        return if (s.offsetX >= 0) s.offsetX.coerceIn(0, maxX) else (maxX / 2)
    }

    private fun resolveY(s: OverlaySettings): Int {
        val maxY = (screenHeight - dp(56)).coerceAtLeast(0)
        return if (s.offsetY >= 0) {
            s.offsetY.coerceIn(0, maxY)
        } else if (s.startAtBottom) {
            (screenHeight - dp(330)).coerceAtLeast(statusBarHeight() + dp(8)).coerceAtMost(maxY)
        } else {
            (statusBarHeight() + dp(6)).coerceAtMost(maxY)
        }
    }

    private fun applySettings(raw: OverlaySettings) {
        val next = raw.sanitized()
        settings = next
        val currentPanel = panel ?: return
        val params = layoutParams ?: return
        currentPanel.applySettings(next, palette)
        val width = if (collapsed && !typing) collapsedWidthFor(next) else panelWidthFor(next)
        params.width = width
        params.x = resolveX(next, width)
        params.y = resolveY(next)
        runCatching { windowManager.updateViewLayout(currentPanel.view, params) }
    }

    private fun resize(width: Int) {
        val params = layoutParams ?: return
        val view = panel?.view ?: return
        val maxX = (screenWidth - width).coerceAtLeast(0)
        params.width = width
        params.x = params.x.coerceIn(0, maxX)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
    }

    private fun dp(value: Int): Int = (value * density).toInt().coerceAtLeast(1)

    // ---- notification ----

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
