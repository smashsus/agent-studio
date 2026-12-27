package com.example.live

enum class LiveStatus(val label: String) {
    IDLE("Idle"),
    LISTENING("Live"),
    THINKING("Thinking"),
    ACTING("Acting"),
    SPEAKING("Speaking"),
    ERROR("Error")
}

data class LiveUiState(
    val active: Boolean = false,
    val status: LiveStatus = LiveStatus.IDLE,
    val caption: String = "",
    val userText: String = "",
    val modelLabel: String = "",
    val voiceEnabled: Boolean = true,
    val watchEnabled: Boolean = true,
    val speakReplies: Boolean = true,
    val error: String? = null
)

enum class InkKind { BOX, CIRCLE, ARROW, LABEL, TAP }

data class InkMark(
    val id: Long,
    val kind: InkKind,
    val x1: Float,
    val y1: Float,
    val x2: Float = x1,
    val y2: Float = y1,
    val label: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

sealed interface InkCommand {
    data class Add(val mark: InkMark) : InkCommand
    data object Clear : InkCommand
}

data class ScreenSnapshot(
    val summary: String,
    val packageName: String,
    val width: Int,
    val height: Int,
    val changed: Boolean,
    val screenshot: ByteArray? = null,
    val timestamp: Long = 0L
)
