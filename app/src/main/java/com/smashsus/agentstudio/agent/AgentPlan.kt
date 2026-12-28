package com.smashsus.agentstudio.agent

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * One low-level action the model can ask the accessibility executor to perform.
 * Actions are deliberately small and deterministic; the model never runs code on the device.
 */
sealed interface AgentAction {
    data class Tap(val id: Int) : AgentAction
    data class LongPress(val id: Int) : AgentAction
    data class TypeText(val id: Int?, val text: String, val submit: Boolean) : AgentAction
    data class PressEnter(val id: Int?) : AgentAction
    data class Scroll(val direction: String, val id: Int?) : AgentAction
    data object Back : AgentAction
    data object Home : AgentAction
    data object Recents : AgentAction
    data object Notifications : AgentAction
    data class OpenApp(val app: String) : AgentAction
    data class OpenUrl(val url: String) : AgentAction
    data class Wait(val ms: Long) : AgentAction
}

data class AgentPlan(
    val thinking: String,
    val actions: List<AgentAction>,
    val done: Boolean,
    val message: String
)

class PlanParseException(message: String) : Exception(message)

object AgentPlanParser {
    const val MAX_ACTIONS_PER_PLAN = 8

    /**
     * Models are inconsistent about surrounding prose and code fences, so find the first complete
     * JSON object by tracking brace depth and string state instead of trusting the whole reply.
     */
    fun parse(raw: String, maxActions: Int = MAX_ACTIONS_PER_PLAN): AgentPlan {
        val jsonText = extractJsonObject(raw)
            ?: throw PlanParseException("The model did not return a JSON object.")
        val root = try {
            JSONObject(jsonText)
        } catch (e: JSONException) {
            throw PlanParseException("The model returned invalid JSON: ${e.message ?: "parse error"}")
        }

        val thinking = root.optString("thinking", "").trim().take(280)
        val message = root.optString("message", "").trim().take(600)
        val done = root.optBoolean("done", false)
        val actionsJson = root.optJSONArray("actions") ?: JSONArray()
        val actions = ArrayList<AgentAction>(minOf(actionsJson.length(), maxActions))
        val limit = minOf(actionsJson.length(), maxActions)
        for (i in 0 until limit) {
            val obj = actionsJson.optJSONObject(i)
                ?: throw PlanParseException("Action ${i + 1} is not a JSON object.")
            parseAction(obj)?.let { actions.add(it) }
        }
        if (!done && actions.isEmpty()) {
            throw PlanParseException("The model returned no usable actions.")
        }
        return AgentPlan(thinking, actions, done, message)
    }

    fun extractJsonObject(raw: String): String? {
        var searchFrom = 0
        while (searchFrom < raw.length) {
            val start = raw.indexOf('{', searchFrom)
            if (start < 0) return null
            val end = matchingBrace(raw, start)
            if (end < 0) {
                // An unfinished object cannot be used, but a later complete one still might be.
                searchFrom = start + 1
                continue
            }
            val candidate = raw.substring(start, end + 1)
            val parsed = runCatching { JSONObject(candidate) }.getOrNull()
            if (parsed != null && (parsed.has("actions") || parsed.has("done") || parsed.has("thinking"))) {
                return candidate
            }
            searchFrom = start + 1
        }
        return null
    }

    private fun matchingBrace(raw: String, start: Int): Int {
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until raw.length) {
            val c = raw[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    private fun parseAction(obj: JSONObject): AgentAction? {
        val type = obj.optString("type", "").trim().lowercase()
        val id = optionalId(obj)
        return when (type) {
            "tap", "click" -> AgentAction.Tap(requireId(obj, type))
            "long_press", "longpress", "long_click" -> AgentAction.LongPress(requireId(obj, type))
            "type", "set_text", "input_text" -> {
                val text = obj.optString("text", "")
                if (text.isEmpty()) throw PlanParseException("A type action needs non-empty text.")
                AgentAction.TypeText(
                    id = id,
                    text = text,
                    submit = obj.optBoolean("submit", false) || obj.optBoolean("enter", false)
                )
            }
            "press_enter", "enter", "ime_enter" -> AgentAction.PressEnter(id)
            "scroll", "swipe" -> {
                val direction = obj.optString("direction", "down").trim().lowercase()
                if (direction !in setOf("up", "down", "left", "right")) {
                    throw PlanParseException("Scroll direction must be up, down, left or right.")
                }
                AgentAction.Scroll(direction, id)
            }
            "back" -> AgentAction.Back
            "home" -> AgentAction.Home
            "recents", "recent_apps" -> AgentAction.Recents
            "notifications", "notification_shade" -> AgentAction.Notifications
            "open_app", "launch_app" -> {
                val app = obj.optString("app", obj.optString("name", "")).trim()
                if (app.isEmpty()) throw PlanParseException("open_app needs an app name.")
                AgentAction.OpenApp(app)
            }
            "open_url", "launch_url" -> {
                val url = obj.optString("url", "").trim()
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    throw PlanParseException("open_url needs an http:// or https:// URL.")
                }
                AgentAction.OpenUrl(url)
            }
            "wait", "sleep" -> {
                val ms = obj.optLong("ms", 500L).coerceIn(100L, 3000L)
                AgentAction.Wait(ms)
            }
            else -> null
        }
    }

    private fun optionalId(obj: JSONObject): Int? {
        if (!obj.has("id") || obj.isNull("id")) return null
        val value = obj.optInt("id", -1)
        return if (value >= 0) value else null
    }

    private fun requireId(obj: JSONObject, type: String): Int {
        return optionalId(obj) ?: throw PlanParseException("The $type action needs a valid node id.")
    }
}

fun AgentAction.label(): String = when (this) {
    is AgentAction.Tap -> "Tap #$id"
    is AgentAction.LongPress -> "Long-press #$id"
    is AgentAction.TypeText -> buildString {
        append("Type \"")
        append(text.take(32).replace("\n", " "))
        if (text.length > 32) append("…")
        append("\"")
        if (submit) append(" + Enter")
    }
    is AgentAction.PressEnter -> if (id != null) "Press Enter on #$id" else "Press Enter"
    is AgentAction.Scroll -> "Scroll $direction"
    AgentAction.Back -> "Back"
    AgentAction.Home -> "Home"
    AgentAction.Recents -> "Recents"
    AgentAction.Notifications -> "Notifications"
    is AgentAction.OpenApp -> "Open $app"
    is AgentAction.OpenUrl -> "Open URL"
    is AgentAction.Wait -> "Wait ${ms}ms"
}

/** Actions after which node IDs are no longer trustworthy, so the loop takes a new snapshot. */
fun AgentAction.endsBatch(): Boolean = when (this) {
    is AgentAction.Scroll,
    is AgentAction.Back,
    is AgentAction.Home,
    is AgentAction.Recents,
    is AgentAction.Notifications,
    is AgentAction.OpenApp,
    is AgentAction.OpenUrl -> true
    else -> false
}
