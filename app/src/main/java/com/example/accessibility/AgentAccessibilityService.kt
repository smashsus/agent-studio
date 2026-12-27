package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Opt-in AccessibilityService for Agent Studio UI automation, screen reading and Live mode.
 * Runs in an isolated ':a11y' process so heavy tasks, WebViews, or shell commands in the
 * main app process cannot stall or destabilize the Accessibility binder.
 * Never reads password-masked nodes and performs work only on explicit user/agent request.
 */
class AgentAccessibilityService : AccessibilityService() {

    @Volatile
    private var lastEventAt: Long = 0L

    @Volatile
    private var lastWindowPackage: String? = null

    @Volatile
    private var lastSnapshotSignature: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()
        // Ignore our own overlay/HUD events so drawing captions doesn't look like a screen change.
        if (pkg == packageName) return
        lastEventAt = System.currentTimeMillis()
        if (!pkg.isNullOrBlank()) lastWindowPackage = pkg
    }

    override fun onInterrupt() {
        // Required override; no active speech/feedback streams to interrupt.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun readVisibleScreenSummary(maxItems: Int = 60): String {
        val root = runCatching { rootInActiveWindow }.getOrNull()
            ?: return "No active window accessible."
        val lines = mutableListOf<String>()
        val visited = intArrayOf(0)
        collectReadableText(root, lines, maxItems, depth = 0, visited = visited)
        return if (lines.isEmpty()) {
            "No readable non-sensitive text found on the current screen."
        } else {
            lines.joinToString("\n")
        }
    }

    private fun collectReadableText(
        node: AccessibilityNodeInfo?,
        out: MutableList<String>,
        maxItems: Int,
        depth: Int,
        visited: IntArray
    ) {
        if (node == null || out.size >= maxItems || depth > MAX_TREE_DEPTH || visited[0] >= MAX_VISITED_NODES) {
            return
        }
        visited[0]++

        val isPassword = runCatching { node.isPassword }.getOrDefault(true)
        if (isPassword) return // Strict security: never read password fields

        val isVisible = runCatching { node.isVisibleToUser }.getOrDefault(true)
        if (isVisible) {
            val text = runCatching { node.text?.toString()?.trim() }.getOrNull()
            val desc = runCatching { node.contentDescription?.toString()?.trim() }.getOrNull()
            val label = text?.takeIf { it.isNotEmpty() } ?: desc?.takeIf { it.isNotEmpty() }
            if (label != null) {
                val clickable = runCatching { node.isClickable }.getOrDefault(false)
                var tag = if (clickable) " [clickable]" else ""
                if (clickable) {
                    val bounds = Rect()
                    runCatching { node.getBoundsInScreen(bounds) }
                    if (!bounds.isEmpty) {
                        tag = " [clickable @${bounds.centerX()},${bounds.centerY()}]"
                    }
                }
                out.add("- $label$tag")
            }
        }

        val childCount = runCatching { node.childCount }.getOrDefault(0).coerceAtMost(MAX_CHILDREN_PER_NODE)
        for (i in 0 until childCount) {
            if (out.size >= maxItems || visited[0] >= MAX_VISITED_NODES) break
            val child = runCatching { node.getChild(i) }.getOrNull()
            if (child != null) {
                collectReadableText(child, out, maxItems, depth + 1, visited)
            }
        }
    }

    private fun isPasswordNode(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var hops = 0
        while (current != null && hops < 8) {
            val cur: AccessibilityNodeInfo = current
            if (runCatching { cur.isPassword }.getOrDefault(true)) return true
            current = runCatching { cur.parent }.getOrNull()
            hops++
        }
        return false
    }

    private fun findClickTarget(root: AccessibilityNodeInfo?, targetText: String): AccessibilityNodeInfo? {
        root ?: return null
        val matches = runCatching { root.findAccessibilityNodeInfosByText(targetText) }.getOrNull() ?: return null
        var fallback: AccessibilityNodeInfo? = null
        for (node in matches) {
            if (isPasswordNode(node)) continue
            var current: AccessibilityNodeInfo? = node
            var hops = 0
            while (current != null && hops < MAX_PARENT_HOPS) {
                val cur: AccessibilityNodeInfo = current
                if (isPasswordNode(cur)) break
                if (runCatching { cur.isClickable }.getOrDefault(false)) return cur
                if (fallback == null) fallback = node
                current = runCatching { cur.parent }.getOrNull()
                hops++
            }
        }
        return fallback
    }

    fun clickNodeByText(targetText: String): Boolean {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return false
        val node = findClickTarget(root, targetText) ?: return false
        val clickable = runCatching { node.isClickable }.getOrDefault(false)
        if (clickable) {
            val clicked = runCatching { node.performAction(AccessibilityNodeInfo.ACTION_CLICK) }.getOrDefault(false)
            if (clicked) return true
        }
        val bounds = Rect()
        runCatching { node.getBoundsInScreen(bounds) }
        if (!bounds.isEmpty) return dispatchTap(bounds.exactCenterX(), bounds.exactCenterY())
        return false
    }

    private fun findEditable(root: AccessibilityNodeInfo?, depth: Int = 0, visited: IntArray = intArrayOf(0)): AccessibilityNodeInfo? {
        if (root == null || depth > MAX_TREE_DEPTH || visited[0] >= MAX_VISITED_NODES) return null
        visited[0]++
        if (runCatching { root.isEditable }.getOrDefault(false)) return root
        val count = runCatching { root.childCount }.getOrDefault(0).coerceAtMost(MAX_CHILDREN_PER_NODE)
        for (i in 0 until count) {
            val child = runCatching { root.getChild(i) }.getOrNull() ?: continue
            val found = findEditable(child, depth + 1, visited)
            if (found != null) return found
        }
        return null
    }

    private fun typeFocusedText(
        text: String,
        append: Boolean,
        submit: Boolean
    ): Triple<Boolean, String, String?> {
        val root = runCatching { rootInActiveWindow }.getOrNull()
            ?: return Triple(false, "", "No active window accessible.")
        val focused = runCatching { root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
            ?: findEditable(root)
            ?: return Triple(false, "", "No focused text field. Tap the field first.")
        if (isPasswordNode(focused)) {
            return Triple(false, "", "Password fields are blocked in Live mode.")
        }
        val showingHint = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && runCatching { focused.isShowingHintText }.getOrDefault(false)
        val existing = if (append && !showingHint) runCatching { focused.text?.toString().orEmpty() }.getOrDefault("") else ""
        val desired = existing + text
        runCatching { focused.performAction(AccessibilityNodeInfo.ACTION_FOCUS) }
        val setOk = runCatching {
            focused.performAction(
                AccessibilityNodeInfo.ACTION_SET_TEXT,
                Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, desired)
                }
            )
        }.getOrDefault(false)
        var applied = false
        if (setOk) {
            runCatching { focused.refresh() }
            applied = runCatching { focused.text?.toString().orEmpty() == desired }.getOrDefault(false)
        }
        if (!applied) {
            // WebView/contenteditable fields often report success for ACTION_SET_TEXT without updating the page.
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return Triple(false, "", "The field did not accept text.")
            runCatching { clipboard.setPrimaryClip(ClipData.newPlainText("Agent Studio Live", desired)) }
            if (existing.isNotEmpty()) {
                runCatching {
                    focused.performAction(
                        AccessibilityNodeInfo.ACTION_SET_SELECTION,
                        Bundle().apply {
                            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
                            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, existing.length)
                        }
                    )
                }
            }
            val pasted = runCatching { focused.performAction(AccessibilityNodeInfo.ACTION_PASTE) }.getOrDefault(false)
            if (!pasted) return Triple(false, "", "The field did not accept text. Tap it first.")
        }
        if (submit) {
            var submitted = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                submitted = runCatching { focused.performAction(android.R.id.accessibilityActionImeEnter) }.getOrDefault(false)
            }
            if (!submitted) {
                runCatching { focused.refresh() }
            }
        }
        return Triple(true, "Typed ${text.length} characters${if (submit) " and pressed enter" else ""}.", null)
    }

    fun scrollForward(): Boolean {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return false
        val visited = intArrayOf(0)
        if (findAndScroll(root, depth = 0, visited = visited, forward = true)) return true
        val (w, h) = screenSize()
        return dispatchSwipe(w * 0.5f, h * 0.72f, w * 0.5f, h * 0.30f, 240L)
    }

    fun scrollBackward(): Boolean {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return false
        val visited = intArrayOf(0)
        if (findAndScroll(root, depth = 0, visited = visited, forward = false)) return true
        val (w, h) = screenSize()
        return dispatchSwipe(w * 0.5f, h * 0.30f, w * 0.5f, h * 0.72f, 240L)
    }

    private fun findAndScroll(
        node: AccessibilityNodeInfo?,
        depth: Int,
        visited: IntArray,
        forward: Boolean
    ): Boolean {
        if (node == null || depth > MAX_TREE_DEPTH || visited[0] >= MAX_VISITED_NODES) return false
        visited[0]++

        if (runCatching { node.isScrollable }.getOrDefault(false)) {
            val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            val scrolled = runCatching { node.performAction(action) }.getOrDefault(false)
            if (scrolled) return true
        }

        val childCount = runCatching { node.childCount }.getOrDefault(0).coerceAtMost(MAX_CHILDREN_PER_NODE)
        for (i in 0 until childCount) {
            if (visited[0] >= MAX_VISITED_NODES) break
            val child = runCatching { node.getChild(i) }.getOrNull()
            if (child != null && findAndScroll(child, depth + 1, visited, forward)) {
                return true
            }
        }
        return false
    }

    private fun dispatchTap(x: Float, y: Float, durationMs: Long = 60L): Boolean {
        return dispatchStroke(x, y, x, y, durationMs)
    }

    private fun dispatchSwipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): Boolean {
        return dispatchStroke(x1, y1, x2, y2, durationMs)
    }

    private fun dispatchStroke(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val (w, h) = screenSize()
        val sx = x1.coerceIn(0f, w.toFloat())
        val sy = y1.coerceIn(0f, h.toFloat())
        val ex = x2.coerceIn(0f, w.toFloat())
        val ey = y2.coerceIn(0f, h.toFloat())
        return runCatching {
            val path = Path().apply {
                moveTo(sx, sy)
                if (sx != ex || sy != ey) lineTo(ex, ey)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(1L, 3000L))
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            Handler(Looper.getMainLooper()).post {
                runCatching { dispatchGesture(gesture, null, null) }
            }
            true
        }.getOrDefault(false)
    }

    private fun screenSize(): Pair<Int, Int> {
        val metrics = resources.displayMetrics
        return metrics.widthPixels to metrics.heightPixels
    }

    private fun captureScreenshotJpeg(maxDim: Int, quality: Int): ByteArray? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val latch = CountDownLatch(1)
        val result = AtomicReference<Bitmap?>()
        val done = java.util.concurrent.atomic.AtomicBoolean(false)
        val callback = object : TakeScreenshotCallback {
            override fun onSuccess(screenshot: ScreenshotResult) {
                try {
                    val buffer = screenshot.hardwareBuffer
                    val bitmap = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                        ?.copy(Bitmap.Config.ARGB_8888, false)
                    buffer.close()
                    if (done.get()) bitmap?.recycle() else result.set(bitmap)
                } catch (_: Throwable) {
                } finally {
                    done.set(true)
                    latch.countDown()
                }
            }

            override fun onFailure(errorCode: Int) {
                done.set(true)
                latch.countDown()
            }
        }
        // Screenshot requests are safest on the service main thread; the caller waits on this binder thread.
        val posted = runCatching {
            Handler(Looper.getMainLooper()).post {
                runCatching {
                    takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, callback)
                }.onFailure {
                    done.set(true)
                    latch.countDown()
                }
            }
        }.isSuccess
        if (!posted) return null
        if (!runCatching { latch.await(2500, TimeUnit.MILLISECONDS) }.getOrDefault(false)) {
            done.set(true)
            return null
        }
        val source = result.getAndSet(null) ?: return null
        return try {
            val maxSide = maxOf(source.width, source.height).coerceAtLeast(1)
            val scale = maxDim.toFloat() / maxSide
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    source,
                    (source.width * scale).toInt().coerceAtLeast(1),
                    (source.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else source
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(20, 90), out)
            if (scaled !== source) scaled.recycle()
            out.toByteArray()
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { source.recycle() }
        }
    }

    /** Builds a live screen snapshot. Safe to call from a binder thread (not the main thread). */
    fun buildSnapshot(includeImage: Boolean): Bundle {
        val root = runCatching { rootInActiveWindow }.getOrNull()
        val summary = readVisibleScreenSummary()
        val pkg = root?.packageName?.toString() ?: lastWindowPackage.orEmpty()
        val (w, h) = screenSize()
        val signature = "$pkg|${summary.hashCode()}"
        val changed = signature != lastSnapshotSignature
        lastSnapshotSignature = signature
        val image = if (includeImage) captureScreenshotJpeg(900, 55) else null
        return Bundle().apply {
            putString(KEY_SUMMARY, summary)
            putString(KEY_PACKAGE, pkg)
            putInt(KEY_WIDTH, w)
            putInt(KEY_HEIGHT, h)
            putBoolean(KEY_CHANGED, changed)
            putLong(KEY_TIMESTAMP, System.currentTimeMillis())
            if (image != null) putByteArray(KEY_SCREENSHOT, image)
        }
    }

    companion object {
        private const val MAX_TREE_DEPTH = 24
        private const val MAX_VISITED_NODES = 280
        private const val MAX_CHILDREN_PER_NODE = 64
        private const val MAX_PARENT_HOPS = 12
        private const val PARENT_DISPATCH_TIMEOUT_MS = 4000L

        const val METHOD_PING = "ping"
        const val METHOD_ACTION = "action"
        const val METHOD_SNAPSHOT = "snapshot"
        const val KEY_ACTION = "action"
        const val KEY_TARGET_TEXT = "target_text"
        const val KEY_TEXT = "text"
        const val KEY_APPEND = "append"
        const val KEY_SUBMIT = "submit"
        const val KEY_X = "x"
        const val KEY_Y = "y"
        const val KEY_X2 = "x2"
        const val KEY_Y2 = "y2"
        const val KEY_DURATION = "duration"
        const val KEY_KEY = "key"
        const val KEY_INCLUDE_IMAGE = "include_image"
        const val KEY_CONNECTED = "connected"
        const val KEY_SUCCESS = "success"
        const val KEY_OUTPUT = "output"
        const val KEY_ERROR = "error"
        const val KEY_SUMMARY = "summary"
        const val KEY_PACKAGE = "package"
        const val KEY_WIDTH = "width"
        const val KEY_HEIGHT = "height"
        const val KEY_CHANGED = "changed"
        const val KEY_TIMESTAMP = "timestamp"
        const val KEY_SCREENSHOT = "screenshot"

        @Volatile
        var instance: AgentAccessibilityService? = null
            private set

        private fun bridgeUri(context: Context): Uri =
            Uri.parse("content://${context.packageName}.a11ybridge")

        fun isBridgeConnected(context: Context): Boolean {
            if (instance != null) return true
            return runCatching {
                val res = context.contentResolver.call(
                    bridgeUri(context),
                    METHOD_PING,
                    null,
                    null
                )
                res?.getBoolean(KEY_CONNECTED, false) == true
            }.getOrDefault(false)
        }

        /** Captures a screen snapshot through the accessibility bridge. Call from a background thread. */
        fun captureSnapshot(context: Context, includeImage: Boolean): Bundle? {
            return runCatching {
                val args = Bundle().apply { putBoolean(KEY_INCLUDE_IMAGE, includeImage) }
                context.contentResolver.call(bridgeUri(context), METHOD_SNAPSHOT, null, args)
            }.getOrNull()
        }

        fun executeRemoteAction(
            context: Context,
            action: String,
            targetText: String?,
            extras: Bundle? = null
        ): Triple<Boolean, String, String?> {
            val inProcess = instance
            if (inProcess != null) {
                return runOnServiceMainThread(inProcess, action, targetText, extras)
            }
            return runCatching {
                val args = Bundle().apply {
                    extras?.let { putAll(it) }
                    putString(KEY_ACTION, action)
                    if (!targetText.isNullOrBlank()) putString(KEY_TARGET_TEXT, targetText)
                }
                val res = context.contentResolver.call(
                    bridgeUri(context),
                    METHOD_ACTION,
                    action,
                    args
                ) ?: return Triple(false, "", "Accessibility bridge did not respond.")
                val ok = res.getBoolean(KEY_SUCCESS, false)
                val out = res.getString(KEY_OUTPUT).orEmpty()
                val err = res.getString(KEY_ERROR)
                Triple(ok, out, err)
            }.getOrElse { e ->
                Triple(false, "", "Accessibility IPC failed: ${e.message ?: "Service unavailable"}")
            }
        }

        internal fun runOnServiceMainThread(
            service: AgentAccessibilityService,
            action: String,
            targetText: String?,
            extras: Bundle? = null
        ): Triple<Boolean, String, String?> {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                return performActionInternal(service, action, targetText, extras)
            }
            val resultRef = AtomicReference<Triple<Boolean, String, String?>>()
            val latch = CountDownLatch(1)
            Handler(Looper.getMainLooper()).post {
                try {
                    resultRef.set(performActionInternal(service, action, targetText, extras))
                } catch (t: Throwable) {
                    resultRef.set(Triple(false, "", "Accessibility error: ${t.message ?: "Unknown"}"))
                } finally {
                    latch.countDown()
                }
            }
            val completed = runCatching {
                latch.await(PARENT_DISPATCH_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            }.getOrDefault(false)
            if (!completed) {
                return Triple(false, "", "Accessibility service timed out responding to '$action'.")
            }
            return resultRef.get() ?: Triple(false, "", "Accessibility action returned no result.")
        }

        private fun performActionInternal(
            service: AgentAccessibilityService,
            action: String,
            targetText: String?,
            extras: Bundle?
        ): Triple<Boolean, String, String?> {
            return when (action) {
                "read_screen" -> {
                    val summary = service.readVisibleScreenSummary()
                    Triple(true, "Visible Screen Content:\n$summary", null)
                }
                "click_text" -> {
                    val target = targetText?.trim()
                    if (target.isNullOrEmpty()) {
                        Triple(false, "", "Missing target_text for click_text.")
                    } else {
                        val clicked = service.clickNodeByText(target)
                        if (clicked) Triple(true, "Triggered click on '$target'.", null)
                        else Triple(false, "", "No element matching '$target' found.")
                    }
                }
                "tap" -> {
                    val x = extras?.getFloat(KEY_X) ?: return Triple(false, "", "Missing x for tap.")
                    val y = extras?.getFloat(KEY_Y) ?: return Triple(false, "", "Missing y for tap.")
                    if (service.dispatchTap(x, y)) Triple(true, "Tapped ($x, $y).", null)
                    else Triple(false, "", "Failed to tap ($x, $y).")
                }
                "long_press" -> {
                    val x = extras?.getFloat(KEY_X) ?: return Triple(false, "", "Missing x for long_press.")
                    val y = extras?.getFloat(KEY_Y) ?: return Triple(false, "", "Missing y for long_press.")
                    if (service.dispatchTap(x, y, 650L)) Triple(true, "Long-pressed ($x, $y).", null)
                    else Triple(false, "", "Failed to long-press ($x, $y).")
                }
                "swipe" -> {
                    val x1 = extras?.getFloat(KEY_X) ?: return Triple(false, "", "Missing x for swipe.")
                    val y1 = extras?.getFloat(KEY_Y) ?: return Triple(false, "", "Missing y for swipe.")
                    val x2 = extras?.getFloat(KEY_X2) ?: x1
                    val y2 = extras?.getFloat(KEY_Y2) ?: y1
                    val duration = extras?.getLong(KEY_DURATION, 250L) ?: 250L
                    if (service.dispatchSwipe(x1, y1, x2, y2, duration)) {
                        Triple(true, "Swiped ($x1,$y1) -> ($x2,$y2).", null)
                    } else {
                        Triple(false, "", "Failed to swipe.")
                    }
                }
                "type_text" -> {
                    val text = extras?.getString(KEY_TEXT)?.takeIf { it.isNotEmpty() }
                        ?: targetText?.takeIf { it.isNotEmpty() }
                        ?: return Triple(false, "", "Missing text for type_text.")
                    val append = extras?.getBoolean(KEY_APPEND, false) ?: false
                    val submit = extras?.getBoolean(KEY_SUBMIT, false) ?: false
                    service.typeFocusedText(text, append, submit)
                }
                "scroll_forward" -> {
                    val scrolled = service.scrollForward()
                    if (scrolled) Triple(true, "Scrolled forward.", null)
                    else Triple(false, "", "No scrollable container found on screen.")
                }
                "scroll_backward" -> {
                    val scrolled = service.scrollBackward()
                    if (scrolled) Triple(true, "Scrolled backward.", null)
                    else Triple(false, "", "No scrollable container found on screen.")
                }
                "back" -> {
                    val ok = runCatching { service.performGlobalAction(GLOBAL_ACTION_BACK) }.getOrDefault(false)
                    if (ok) Triple(true, "Performed global Back.", null)
                    else Triple(false, "", "Failed global Back.")
                }
                "home" -> {
                    val ok = runCatching { service.performGlobalAction(GLOBAL_ACTION_HOME) }.getOrDefault(false)
                    if (ok) Triple(true, "Performed global Home.", null)
                    else Triple(false, "", "Failed global Home.")
                }
                "recents" -> {
                    val ok = runCatching { service.performGlobalAction(GLOBAL_ACTION_RECENTS) }.getOrDefault(false)
                    if (ok) Triple(true, "Performed global Recents.", null)
                    else Triple(false, "", "Failed global Recents.")
                }
                "press_key" -> {
                    val key = (extras?.getString(KEY_KEY) ?: targetText.orEmpty()).trim().lowercase()
                    val ok = when (key) {
                        "back" -> runCatching { service.performGlobalAction(GLOBAL_ACTION_BACK) }.getOrDefault(false)
                        "home" -> runCatching { service.performGlobalAction(GLOBAL_ACTION_HOME) }.getOrDefault(false)
                        "recents", "overview" -> runCatching { service.performGlobalAction(GLOBAL_ACTION_RECENTS) }.getOrDefault(false)
                        "notifications" -> runCatching { service.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) }.getOrDefault(false)
                        "enter", "ime_enter" -> {
                            val root = runCatching { service.rootInActiveWindow }.getOrNull()
                            val focused = root?.let { runCatching { it.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull() }
                            if (focused != null && !service.isPasswordNode(focused) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                runCatching { focused.performAction(android.R.id.accessibilityActionImeEnter) }.getOrDefault(false)
                            } else false
                        }
                        else -> false
                    }
                    if (ok) Triple(true, "Pressed key '$key'.", null)
                    else Triple(false, "", "Unsupported or failed key '$key'.")
                }
                else -> Triple(false, "", "Unknown accessibility action '$action'.")
            }
        }
    }
}
