package com.smashsus.agentstudio.agent

import java.util.Locale

/**
 * Turns per-step screen similarity scores into a stuck signal. Embeddings are optional, so this
 * only sees a score when the engine was able to embed both consecutive snapshots.
 */
class LoopDetector(
    private val threshold: Float = DEFAULT_THRESHOLD,
    private val maxStuck: Int = DEFAULT_MAX_STUCK
) {
    var streak: Int = 0
        private set

    /** Feeds the similarity to the previous screen (null when it could not be computed). */
    fun observe(similarity: Float?): Int {
        streak = if (similarity != null && similarity >= threshold) streak + 1 else 0
        return streak
    }

    fun shouldStop(): Boolean = streak >= maxStuck

    fun reset() {
        streak = 0
    }

    fun nudge(similarity: Float): String = String.format(
        Locale.US,
        "The screen barely changed since the last step (similarity %.2f). " +
            "The last actions had little effect. Try a different control, scroll, or press Back instead of repeating them.",
        similarity
    )

    fun stoppedMessage(): String =
        "Stopped: the screen stayed nearly the same for $streak steps, so the agent was stuck. " +
            "Try rephrasing the command or doing the first step yourself."

    companion object {
        const val DEFAULT_THRESHOLD = 0.975f
        const val DEFAULT_MAX_STUCK = 3
    }
}
