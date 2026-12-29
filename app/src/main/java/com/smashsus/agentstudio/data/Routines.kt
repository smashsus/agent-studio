package com.smashsus.agentstudio.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * One successful command and the action trace that completed it, plus the embedding of the
 * command. Routines are stored locally and used only as a hint for similar future commands.
 */
data class Routine(
    val id: String,
    val command: String,
    val steps: List<String>,
    val vector: List<Float>,
    val createdAt: Long,
    val uses: Int = 1
)

object VectorMath {
    /** Cosine similarity in [-1, 1]. Returns 0 for ragged, empty or zero vectors. */
    fun cosine(a: List<Float>, b: List<Float>): Float {
        if (a.isEmpty() || a.size != b.size) return 0f
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            val x = a[i].toDouble()
            val y = b[i].toDouble()
            dot += x * y
            normA += x * x
            normB += y * y
        }
        if (normA <= 0.0 || normB <= 0.0) return 0f
        return (dot / (kotlin.math.sqrt(normA) * kotlin.math.sqrt(normB))).toFloat()
    }
}

object RoutineRecall {
    /** Minimum command similarity before a stored routine is offered as a hint. */
    const val MATCH_THRESHOLD = 0.72f

    /** At or above this similarity a finished run updates the routine instead of adding one. */
    const val DUPLICATE_THRESHOLD = 0.90f

    fun bestMatch(
        routines: List<Routine>,
        query: List<Float>,
        threshold: Float = MATCH_THRESHOLD
    ): Pair<Routine, Float>? {
        var best: Routine? = null
        var bestScore = threshold
        for (routine in routines) {
            val score = VectorMath.cosine(routine.vector, query)
            if (score >= threshold && (best == null || score > bestScore)) {
                best = routine
                bestScore = score
            }
        }
        return best?.let { it to bestScore }
    }

    /** Prompt text describing a recalled routine. Node ids in it are from the old screen. */
    fun formatHint(routine: Routine): String = buildString {
        append("A similar command succeeded before: \"")
        append(routine.command.replace("\"", "'").take(120))
        append("\"\nIts action trace was:\n")
        routine.steps.forEach { append("- ").append(it).append('\n') }
        append("Use this only as a strategy hint. The screens and node ids may differ now, so re-read the current snapshot before acting.")
    }
}

object RoutineMemory {
    const val MAX_ROUTINES = 24

    /**
     * Adds a finished run or refreshes the closest existing routine. Keeps the newest
     * [maxRoutines] routines.
     */
    fun record(
        existing: List<Routine>,
        command: String,
        steps: List<String>,
        vector: List<Float>,
        now: Long,
        maxRoutines: Int = MAX_ROUTINES
    ): List<Routine> {
        val cleanCommand = command.trim()
        val cleanSteps = steps.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanCommand.isEmpty() || cleanSteps.isEmpty() || vector.isEmpty()) return existing
        val match = RoutineRecall.bestMatch(existing, vector, RoutineRecall.DUPLICATE_THRESHOLD)
        val next = if (match != null) {
            existing.map { routine ->
                if (routine.id == match.first.id) {
                    routine.copy(
                        command = cleanCommand,
                        steps = cleanSteps,
                        vector = vector,
                        uses = routine.uses + 1
                    )
                } else {
                    routine
                }
            }
        } else {
            existing + Routine(
                id = UUID.randomUUID().toString(),
                command = cleanCommand,
                steps = cleanSteps,
                vector = vector,
                createdAt = now,
                uses = 1
            )
        }
        return if (next.size > maxRoutines) next.takeLast(maxRoutines) else next
    }
}

object RoutineCodec {
    fun encode(routines: List<Routine>): String {
        val array = JSONArray()
        routines.forEach { routine ->
            val steps = JSONArray()
            routine.steps.forEach { steps.put(it) }
            val vector = JSONArray()
            routine.vector.forEach { vector.put(it.toDouble()) }
            array.put(
                JSONObject()
                    .put("id", routine.id)
                    .put("command", routine.command)
                    .put("steps", steps)
                    .put("vector", vector)
                    .put("createdAt", routine.createdAt)
                    .put("uses", routine.uses)
            )
        }
        return array.toString()
    }

    fun decode(raw: String): List<Routine> {
        if (raw.isBlank()) return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val result = ArrayList<Routine>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val command = obj.optString("command", "").trim()
            if (command.isEmpty()) continue
            val stepsJson = obj.optJSONArray("steps") ?: JSONArray()
            val steps = ArrayList<String>(stepsJson.length())
            for (s in 0 until stepsJson.length()) {
                val step = stepsJson.optString(s, "").trim()
                if (step.isNotEmpty()) steps.add(step)
            }
            val vectorJson = obj.optJSONArray("vector") ?: JSONArray()
            val vector = ArrayList<Float>(vectorJson.length())
            for (v in 0 until vectorJson.length()) {
                val value = vectorJson.optDouble(v, Double.NaN)
                if (!value.isNaN()) vector.add(value.toFloat())
            }
            if (steps.isEmpty() || vector.isEmpty()) continue
            result.add(
                Routine(
                    id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() },
                    command = command,
                    steps = steps,
                    vector = vector,
                    createdAt = obj.optLong("createdAt", 0L),
                    uses = obj.optInt("uses", 1).coerceAtLeast(1)
                )
            )
        }
        return result
    }
}
