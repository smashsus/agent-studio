package com.smashsus.agentstudio.agent

import android.content.Context
import android.os.SystemClock
import com.smashsus.agentstudio.accessibility.AgentAccessibilityService
import com.smashsus.agentstudio.data.AgentStore
import com.smashsus.agentstudio.data.RoutineRecall
import com.smashsus.agentstudio.data.VectorMath
import com.smashsus.agentstudio.net.AgentApiException
import com.smashsus.agentstudio.net.AgentConfig
import com.smashsus.agentstudio.net.ChatMessage
import com.smashsus.agentstudio.net.EmbeddingConfig
import com.smashsus.agentstudio.net.OpenAiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/** Receives progress updates on the main thread. */
interface AgentListener {
    fun onWorking(status: String, detail: String)
    fun onActionLog(entries: List<String>)
    fun onFinished(message: String)
    fun onFailed(message: String)
}

/**
 * The whole agent runtime: snapshot -> model -> parse -> act -> snapshot, repeated until the model
 * finishes, the step cap is reached, the user stops it, or a new command replaces the current run.
 */
class AgentEngine(
    context: Context,
    private val listener: AgentListener
) {
    private val store = AgentStore(context)
    private val client = OpenAiClient()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val log = ArrayDeque<String>()
    private var runJob: Job? = null

    fun submit(command: String) {
        val clean = command.trim()
        if (clean.isEmpty()) return
        cancelCurrent()
        log.clear()
        listener.onActionLog(emptyList())
        runJob = scope.launch {
            try {
                runCommand(clean)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AgentApiException) {
                listener.onFailed(e.message ?: "The model request failed.")
            } catch (e: Exception) {
                listener.onFailed("Agent error: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun cancelCurrent() {
        client.cancel()
        runJob?.cancel()
        runJob = null
    }

    fun destroy() {
        cancelCurrent()
        scope.coroutineContext.cancelChildren()
    }

    private suspend fun runCommand(command: String) {
        val provider = store.activeProvider()
        val config = provider?.toConfig() ?: AgentConfig()
        if (!config.isComplete) {
            listener.onFailed("Add and activate a model provider in Agent Studio first.")
            return
        }
        if (!AgentAccessibilityService.isConnected()) {
            listener.onFailed("Screen access is off. Enable Agent Studio in Accessibility settings.")
            return
        }
        // Embeddings are optional: without them the agent runs exactly as before.
        val embedConfig = provider?.embeddingConfig()?.takeIf { it.isComplete }

        listener.onWorking("Starting", "Reading the current screen…")
        delay(180)
        val firstSnapshot = readScreen() ?: return

        var commandVector: FloatArray? = null
        var routineHint: String? = null
        if (embedConfig != null) {
            commandVector = embedQuietly(embedConfig, command)
            if (commandVector != null) {
                val match = RoutineRecall.bestMatch(store.routines(), commandVector.toList())
                if (match != null) {
                    routineHint = RoutineRecall.formatHint(match.first)
                    pushLog("Recalled a ${match.first.steps.size}-step routine for a similar task")
                }
            }
        }

        val history = mutableListOf(
            ChatMessage("system", AgentPrompt.SYSTEM),
            ChatMessage("user", AgentPrompt.initialUser(command, firstSnapshot, routineHint))
        )
        var snapshot = firstSnapshot
        var screenVector: FloatArray? =
            if (embedConfig != null) embedQuietly(embedConfig, firstSnapshot.embeddingText()) else null
        val loopDetector = LoopDetector()
        val trace = ArrayList<String>()

        for (step in 1..AgentPrompt.MAX_STEPS) {
            currentCoroutineContext().ensureActive()
            listener.onWorking(
                "Thinking",
                if (step == 1) "Planning the first move…" else "Deciding the next move…"
            )

            val (plan, rawReply) = requestPlan(config, history, snapshot)
            history.add(ChatMessage("assistant", rawReply.take(MAX_REPLY_CHARS)))

            if (plan.thinking.isNotBlank()) {
                listener.onWorking("Acting", plan.thinking)
            }
            val errors = ArrayList<String>()
            var endedBatch = false
            for ((index, action) in plan.actions.withIndex()) {
                currentCoroutineContext().ensureActive()
                listener.onWorking("Acting", action.label())
                pushLog("${clockLabel()}  ${action.label()}")
                trace.add(action.label())
                val outcome = AgentAccessibilityService.runAction(action)
                if (!outcome.ok) {
                    errors.add("${action.label()}: ${outcome.message}")
                    pushLog("         ↳ ${outcome.message}")
                }
                if (action.endsBatch()) {
                    if (index < plan.actions.lastIndex) {
                        errors.add("Skipped the rest of that batch after ${action.label()} so the new screen can be read.")
                    }
                    endedBatch = true
                    break
                }
            }

            if (plan.done) {
                if (embedConfig != null && commandVector != null && trace.isNotEmpty()) {
                    rememberRoutine(command, trace, commandVector)
                }
                listener.onFinished(plan.message.ifBlank { "Done." })
                return
            }

            if (!endedBatch) delay(280)
            val nextSnapshot = readScreen() ?: return
            snapshot = nextSnapshot

            var loopNote: String? = null
            if (embedConfig != null) {
                val nextVector = embedQuietly(embedConfig, nextSnapshot.embeddingText())
                if (nextVector != null) {
                    val similarity = screenVector?.let {
                        VectorMath.cosine(it.toList(), nextVector.toList())
                    }
                    loopDetector.observe(similarity)
                    if (similarity != null && loopDetector.streak > 0) {
                        if (loopDetector.shouldStop()) {
                            listener.onFailed(loopDetector.stoppedMessage())
                            return
                        }
                        loopNote = loopDetector.nudge(similarity)
                        listener.onWorking("Adjusting", "Screen barely changed. Trying another approach…")
                        pushLog(
                            "         ↳ Screen barely changed (" +
                                String.format(Locale.US, "%.2f", similarity) +
                                "), asking for a different approach"
                        )
                    }
                    screenVector = nextVector
                } else {
                    loopDetector.observe(null)
                }
            }

            history.add(ChatMessage("user", AgentPrompt.nextUser(nextSnapshot, errors, loopNote)))
            AgentPrompt.trimHistory(history)
        }

        listener.onFailed("Stopped after ${AgentPrompt.MAX_STEPS} steps. Send a more specific command or try again.")
    }

    /** Embeds text with a short timeout. Any failure degrades to null so the run continues. */
    private suspend fun embedQuietly(config: EmbeddingConfig, text: String): FloatArray? {
        if (text.isBlank()) return null
        return try {
            withTimeoutOrNull(EMBED_TIMEOUT_MS) { client.embed(config, text) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun rememberRoutine(command: String, trace: List<String>, vector: FloatArray) {
        try {
            withContext(Dispatchers.IO) {
                store.recordRoutine(command, trace.take(MAX_ROUTINE_STEPS), vector)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Routine storage is best-effort and never fails the run.
        }
    }

    /**
     * Asks the model for a plan and retries exactly once with a correction message when the reply
     * is not usable JSON. The second failure ends the run with a readable message.
     */
    private suspend fun requestPlan(
        config: AgentConfig,
        history: MutableList<ChatMessage>,
        snapshot: ScreenSnapshot
    ): Pair<AgentPlan, String> {
        currentCoroutineContext().ensureActive()
        val firstRaw = client.complete(config, history)
        try {
            return AgentPlanParser.parse(firstRaw) to firstRaw
        } catch (first: PlanParseException) {
            listener.onWorking("Retrying", "Reply was not valid JSON. Asking once more…")
            val retryMessages = history + listOf(
                ChatMessage("assistant", firstRaw.take(MAX_REPLY_CHARS)),
                ChatMessage("user", AgentPrompt.retryUser(first.message ?: "invalid reply", snapshot))
            )
            val secondRaw = client.complete(config, retryMessages)
            try {
                return AgentPlanParser.parse(secondRaw) to secondRaw
            } catch (second: PlanParseException) {
                throw AgentApiException("The model did not return a usable action: ${second.message ?: "invalid reply"}")
            }
        }
    }

    private suspend fun readScreen(): ScreenSnapshot? {
        val snapshot = AgentAccessibilityService.capture()
        if (snapshot == null || snapshot.packageName.isBlank()) {
            listener.onFailed("Could not read the screen. Make sure screen access is still enabled, then try again.")
            return null
        }
        return snapshot
    }

    private fun pushLog(entry: String) {
        log.addLast(entry)
        while (log.size > 4) log.removeFirst()
        listener.onActionLog(log.toList())
    }

    private fun clockLabel(): String {
        val seconds = SystemClock.elapsedRealtime() / 1000
        val minutes = (seconds / 60) % 60
        return "%02d:%02d".format(minutes, seconds % 60)
    }

    private companion object {
        const val MAX_REPLY_CHARS = 6000
        const val EMBED_TIMEOUT_MS = 8_000L
        const val MAX_ROUTINE_STEPS = 24
    }
}
