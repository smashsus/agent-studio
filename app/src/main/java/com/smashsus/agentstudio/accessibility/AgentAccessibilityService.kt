package com.smashsus.agentstudio.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.smashsus.agentstudio.agent.AgentAction
import com.smashsus.agentstudio.agent.ScreenSnapshot
import com.smashsus.agentstudio.agent.SnapshotBuilder
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class ActionOutcome(val ok: Boolean, val message: String)

/**
 * The only component allowed to read the screen or inject gestures. It is bound by Android only
 * after the user enables it in Accessibility settings, and only acts when the agent asks it to.
 */
class AgentAccessibilityService : AccessibilityService() {

    private var lastNodes: Map<Int, AccessibilityNodeInfo> = emptyMap()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        lastNodes = emptyMap()
        super.onDestroy()
    }

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    fun captureSnapshot(): ScreenSnapshot {
        val root = rootInActiveWindow
            ?: windows.firstOrNull { it.isActive }?.root
            ?: windows.firstOrNull { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION }?.root
        val packageName = root?.packageName?.toString().orEmpty()
        val appLabel = if (packageName.isBlank()) "" else runCatching {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault("")
        val (snapshot, handles) = SnapshotBuilder.build(packageName, appLabel, root)
        lastNodes = handles
        return snapshot
    }

    suspend fun execute(action: AgentAction): ActionOutcome = when (action) {
        is AgentAction.Tap -> tap(action.id, long = false)
        is AgentAction.LongPress -> tap(action.id, long = true)
        is AgentAction.TypeText -> typeText(action)
        is AgentAction.PressEnter -> pressEnter(action.id)
        is AgentAction.Scroll -> scroll(action.direction, action.id)
        AgentAction.Back -> global(GLOBAL_ACTION_BACK, "Back")
        AgentAction.Home -> global(GLOBAL_ACTION_HOME, "Home")
        AgentAction.Recents -> global(GLOBAL_ACTION_RECENTS, "Recents")
        AgentAction.Notifications -> global(GLOBAL_ACTION_NOTIFICATIONS, "Notifications")
        is AgentAction.OpenApp -> openApp(action.app)
        is AgentAction.OpenUrl -> openUrl(action.url)
        is AgentAction.Wait -> {
            delay(action.ms)
            ActionOutcome(true, "Waited ${action.ms}ms")
        }
    }

    private suspend fun tap(id: Int, long: Boolean): ActionOutcome {
        val node = lastNodes[id]
            ?: return ActionOutcome(false, "Node #$id is not on the current screen.")
        if (!node.isEnabled) return ActionOutcome(false, "Node #$id is disabled.")
        val actionId = if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK
        val handledByNode = if (long && node.isLongClickable) {
            runCatching { node.performAction(actionId) }.getOrDefault(false)
        } else if (!long && node.isClickable) {
            runCatching { node.performAction(actionId) }.getOrDefault(false)
        } else {
            false
        }
        if (handledByNode) {
            return ActionOutcome(true, if (long) "Long-pressed #$id" else "Tapped #$id")
        }
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0) {
            return ActionOutcome(false, "Node #$id has no tappable area.")
        }
        val ok = tapAt(bounds.exactCenterX(), bounds.exactCenterY(), long)
        return if (ok) {
            ActionOutcome(true, "Tapped #$id by gesture")
        } else {
            ActionOutcome(false, "Android refused the tap gesture.")
        }
    }

    private suspend fun typeText(action: AgentAction.TypeText): ActionOutcome {
        val node = editableNode(action.id)
            ?: return ActionOutcome(false, "No editable field found${action.id?.let { " at #$it" } ?: ""}.")
        runCatching { node.performAction(AccessibilityNodeInfo.ACTION_FOCUS) }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, action.text)
        }
        var ok = runCatching { node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) }.getOrDefault(false)
        if (!ok) {
            // Some custom text fields only accept text once they have real input focus.
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            if (bounds.width() > 0 && bounds.height() > 0) {
                tapAt(bounds.exactCenterX(), bounds.exactCenterY(), long = false)
                delay(180)
                node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                ok = runCatching { node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) }.getOrDefault(false)
            }
        }
        if (!ok) return ActionOutcome(false, "The field refused the text. Tap it first, then type.")
        if (action.submit) {
            pressEnterOn(node)
            return ActionOutcome(true, "Typed text and submitted")
        }
        return ActionOutcome(true, "Typed text")
    }

    private suspend fun pressEnter(id: Int?): ActionOutcome {
        val node = if (id != null) lastNodes[id] else focusedEditable()
        val target = node ?: return ActionOutcome(false, "No field to submit. Tap the field first.")
        pressEnterOn(target)
        return ActionOutcome(true, "Pressed Enter")
    }

    private suspend fun pressEnterOn(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val done = runCatching {
                node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            }.getOrDefault(false)
            if (done) return
        }
        if (runCatching { node.performAction(AccessibilityNodeInfo.ACTION_CLICK) }.getOrDefault(false)) return
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.width() > 0 && bounds.height() > 0) {
            tapAt(bounds.exactCenterX(), bounds.exactCenterY(), long = false)
        }
    }

    private suspend fun scroll(direction: String, id: Int?): ActionOutcome {
        val scrollNode = if (id != null) {
            lastNodes[id]?.takeIf { it.isScrollable }
        } else {
            lastNodes.values.firstOrNull { it.isScrollable }
        }
        if (scrollNode != null) {
            val forward = direction == "down" || direction == "right"
            val action = if (forward) {
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            } else {
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }
            if (runCatching { scrollNode.performAction(action) }.getOrDefault(false)) {
                return ActionOutcome(true, "Scrolled $direction")
            }
        }
        val metrics = resources.displayMetrics
        val w = metrics.widthPixels.toFloat()
        val h = metrics.heightPixels.toFloat()
        val ok = when (direction) {
            "down" -> swipe(w * 0.5f, h * 0.66f, w * 0.5f, h * 0.36f)
            "up" -> swipe(w * 0.5f, h * 0.40f, w * 0.5f, h * 0.70f)
            "left" -> swipe(w * 0.78f, h * 0.55f, w * 0.22f, h * 0.55f)
            else -> swipe(w * 0.22f, h * 0.55f, w * 0.78f, h * 0.55f)
        }
        return if (ok) ActionOutcome(true, "Scrolled $direction") else ActionOutcome(false, "Android refused the scroll gesture.")
    }

    private fun editableNode(id: Int?): AccessibilityNodeInfo? {
        if (id != null) {
            val node = lastNodes[id] ?: return null
            return node.takeIf { it.isEditable || it.className?.contains("EditText", ignoreCase = true) == true }
        }
        return focusedEditable() ?: lastNodes.values.lastOrNull {
            it.isEditable || it.className?.contains("EditText", ignoreCase = true) == true
        }
    }

    private fun focusedEditable(): AccessibilityNodeInfo? {
        val focused = runCatching { findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull() ?: return null
        return focused.takeIf { it.isEditable || it.className?.contains("EditText", ignoreCase = true) == true }
    }

    private fun global(action: Int, label: String): ActionOutcome =
        if (performGlobalAction(action)) ActionOutcome(true, label) else ActionOutcome(false, "Android refused $label.")

    private fun openApp(app: String): ActionOutcome {
        val wanted = app.trim().lowercase()
        if (wanted.isEmpty()) return ActionOutcome(false, "No app name given.")
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val candidates = runCatching { packageManager.queryIntentActivities(launchIntent, 0) }.getOrDefault(emptyList())
            .mapNotNull { info ->
                val activity = info.activityInfo ?: return@mapNotNull null
                val label = runCatching { info.loadLabel(packageManager).toString() }.getOrDefault(activity.packageName)
                AppTarget(label, activity.packageName, activity.name)
            }
        val match = candidates.firstOrNull { it.label.lowercase() == wanted || it.packageName.lowercase() == wanted }
            ?: candidates.firstOrNull { it.label.lowercase().startsWith(wanted) && wanted.length >= 2 }
            ?: candidates.firstOrNull { it.label.lowercase().contains(wanted) && wanted.length >= 3 }
        if (match == null) {
            val names = candidates.map { it.label }.distinct().sorted().takeLast(25).joinToString(", ")
            return ActionOutcome(false, "No installed app matches \"$app\". Available launcher apps include: $names")
        }
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(match.packageName, match.activityName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return try {
            startActivity(intent)
            ActionOutcome(true, "Opened ${match.label}")
        } catch (e: Exception) {
            ActionOutcome(false, "Could not open ${match.label}: ${e.message ?: "launch failed"}")
        }
    }

    private fun openUrl(url: String): ActionOutcome {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            ActionOutcome(true, "Opened $url")
        } catch (e: Exception) {
            ActionOutcome(false, "Could not open the URL: ${e.message ?: "no browser found"}")
        }
    }

    private suspend fun tapAt(x: Float, y: Float, long: Boolean): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val duration = if (long) 650L else 60L
        return dispatch(path, duration)
    }

    private suspend fun swipe(x1: Float, y1: Float, x2: Float, y2: Float): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        return dispatch(path, 280L)
    }

    private suspend fun dispatch(path: Path, durationMs: Long): Boolean {
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs))
            .build()
        return suspendCancellableCoroutine { continuation ->
            val callback = object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (continuation.isActive) continuation.resume(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (continuation.isActive) continuation.resume(false)
                }
            }
            val accepted = runCatching { dispatchGesture(gesture, callback, null) }.getOrDefault(false)
            if (!accepted && continuation.isActive) continuation.resume(false)
        }
    }

    private data class AppTarget(val label: String, val packageName: String, val activityName: String)

    companion object {
        @Volatile
        private var instance: AgentAccessibilityService? = null

        fun isConnected(): Boolean = instance != null

        suspend fun capture(): ScreenSnapshot? {
            val service = instance ?: return null
            return runCatching { service.captureSnapshot() }.getOrNull()
        }

        suspend fun runAction(action: AgentAction): ActionOutcome {
            val service = instance ?: return ActionOutcome(false, "Screen access is off. Enable Agent Studio in Accessibility settings.")
            return service.execute(action)
        }
    }
}
