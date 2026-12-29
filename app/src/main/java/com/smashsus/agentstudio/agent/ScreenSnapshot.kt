package com.smashsus.agentstudio.agent

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

data class UiNode(
    val id: Int,
    val text: String,
    val hint: String?,
    val className: String,
    val viewId: String?,
    val bounds: Rect?,
    val clickable: Boolean,
    val longClickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val checkable: Boolean,
    val checked: Boolean,
    val enabled: Boolean,
    val focused: Boolean
)

data class ScreenSnapshot(
    val packageName: String,
    val appLabel: String,
    val nodes: List<UiNode>,
    val truncated: Boolean = false
) {
    /**
     * Plain text used for embeddings: app name plus the visible labels, hints and view ids. Kept
     * short so a local embedding model answers quickly.
     */
    fun embeddingText(): String = buildString {
        append("App: ").append(appLabel.ifBlank { packageName.ifBlank { "unknown" } })
        for (node in nodes) {
            if (node.text.isNotBlank()) append('\n').append(node.text.replace('"', ' '))
            node.hint?.takeIf { it.isNotBlank() && it != node.text }?.let { append(" (").append(it).append(')') }
            node.viewId?.takeIf { it.isNotBlank() }?.let { append(" #").append(it) }
        }
    }.take(4000)

    /** Compact text representation sent to the model. */
    fun render(): String = buildString {
        append("App: ")
        append(packageName.ifBlank { "unknown" })
        if (appLabel.isNotBlank() && appLabel != packageName) {
            append(" · ")
            append(appLabel)
        }
        append("\nNodes (")
        append(nodes.size)
        if (truncated) append("+, truncated")
        append("):")
        if (nodes.isEmpty()) {
            append("\n(no accessible controls on this screen)")
        }
        for (node in nodes) {
            append("\n[")
            append(node.id)
            append("] ")
            append(node.className.substringAfterLast('.').ifBlank { "View" })
            append(" \"")
            append(node.text.replace("\"", "'"))
            append("\"")
            node.hint?.takeIf { it.isNotBlank() && it != node.text }?.let {
                append(" hint=\"")
                append(it.replace("\"", "'"))
                append("\"")
            }
            node.viewId?.takeIf { it.isNotBlank() }?.let {
                append(" id=")
                append(it)
            }
            val flags = buildList {
                if (node.clickable) add("click")
                if (node.longClickable) add("long")
                if (node.editable) add("edit")
                if (node.scrollable) add("scroll")
                if (node.checkable) add(if (node.checked) "checked" else "unchecked")
                if (node.focused) add("focused")
                if (!node.enabled) add("disabled")
            }
            if (flags.isNotEmpty()) {
                append(" ")
                append(flags.joinToString(" "))
            }
            node.bounds?.let {
                append(" bounds=[")
                append(it.left).append(',').append(it.top).append("][")
                append(it.right).append(',').append(it.bottom).append("]")
            }
        }
    }
}

/** Builds the model-visible snapshot from an accessibility node tree. */
internal object SnapshotBuilder {
    const val MAX_NODES = 140
    const val MAX_DEPTH = 40
    private const val MAX_TEXT = 140

    fun build(
        packageName: String,
        appLabel: String,
        root: AccessibilityNodeInfo?
    ): Pair<ScreenSnapshot, Map<Int, AccessibilityNodeInfo>> {
        if (root == null) {
            return ScreenSnapshot(packageName, appLabel, emptyList()) to emptyMap()
        }
        val nodes = ArrayList<UiNode>()
        val handles = HashMap<Int, AccessibilityNodeInfo>()
        var truncated = false
        val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        queue.add(root to 0)

        while (queue.isNotEmpty()) {
            val (node, depth) = queue.removeFirst()
            if (depth > MAX_DEPTH) continue

            if (shouldOffer(node)) {
                if (nodes.size >= MAX_NODES) {
                    truncated = true
                    break
                }
                val id = nodes.size + 1
                nodes.add(node.toUiNode(id))
                handles[id] = node
            }

            for (i in 0 until node.childCount) {
                val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                queue.add(child to depth + 1)
            }
        }
        return ScreenSnapshot(packageName, appLabel, nodes, truncated) to handles
    }

    private fun shouldOffer(node: AccessibilityNodeInfo): Boolean {
        if (!node.isVisibleToUser) return false
        if (node.isPassword) return false
        val hasText = !node.text.isNullOrBlank() || !node.contentDescription.isNullOrBlank()
        val editable = !node.className.isNullOrBlank() &&
            (node.isEditable || node.className.contains("EditText", ignoreCase = true))
        return hasText || editable || node.isClickable || node.isLongClickable ||
            node.isScrollable || node.isCheckable
    }

    private fun AccessibilityNodeInfo.toUiNode(id: Int): UiNode {
        val rawText = listOfNotNull(
            text?.toString()?.trim()?.takeIf { it.isNotEmpty() },
            contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        ).distinct().joinToString(" · ")
        val normalizedText = rawText.replace(Regex("\\s+"), " ").take(MAX_TEXT)
        val editable = isEditable || (className?.toString()?.contains("EditText", ignoreCase = true) == true)
        val rect = Rect().also { getBoundsInScreen(it) }
        return UiNode(
            id = id,
            text = normalizedText,
            hint = if (editable) hintText?.toString()?.replace(Regex("\\s+"), " ")?.take(80) else null,
            className = className?.toString().orEmpty(),
            viewId = viewIdResourceName?.substringAfterLast('/'),
            bounds = rect.takeIf { it.width() > 0 && it.height() > 0 },
            clickable = isClickable,
            longClickable = isLongClickable,
            editable = editable,
            scrollable = isScrollable,
            checkable = isCheckable,
            checked = isChecked,
            enabled = isEnabled,
            focused = isFocused
        )
    }
}
