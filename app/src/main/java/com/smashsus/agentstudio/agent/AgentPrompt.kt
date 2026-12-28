package com.smashsus.agentstudio.agent

import com.smashsus.agentstudio.net.ChatMessage

object AgentPrompt {
    const val MAX_STEPS = 12
    const val MAX_HISTORY_MESSAGES = 10

    val SYSTEM = """
You are Agent Studio, a fast Android computer-use agent. You see the phone through a numbered accessibility snapshot and act by returning JSON. A local executor performs every action on the device.

Reply with ONE JSON object and nothing else. No markdown fences, no commentary outside the JSON.
Shape:
{"thinking":"one short sentence","actions":[],"done":false,"message":""}

Available actions:
{"type":"tap","id":12}
{"type":"long_press","id":12}
{"type":"type","id":12,"text":"hello","submit":false}
{"type":"press_enter","id":12}
{"type":"scroll","direction":"down","id":12}
{"type":"back"}
{"type":"home"}
{"type":"recents"}
{"type":"notifications"}
{"type":"open_app","app":"YouTube"}
{"type":"open_url","url":"https://example.com"}
{"type":"wait","ms":600}

Rules:
- Node IDs are valid only for the snapshot in the current user message.
- Prefer batched actions when they do not depend on a new screen, for example tap a search field, type the query, then submit it.
- scroll, back, home, recents, notifications, open_app and open_url end the batch. You will receive a fresh snapshot after them.
- Use "submit": true on a type action when pressing Enter should submit a search box or chat input.
- open_app takes an installed app's launcher label such as "YouTube" or "WhatsApp".
- If the screen did not change, try a different target or scroll. Never repeat an identical failing action.
- Never enter passwords or payment details. Do not confirm purchases, transfers, legal agreements, or account deletion unless the user explicitly asked for that exact action.
- If a password, OTP, CAPTCHA or permission prompt blocks you and cannot reasonably be handled, finish and explain.
- When the task is complete, or cannot proceed, return "done": true with [] actions and a short outcome in "message".
- If the screen already shows the task is complete, set "done": true immediately.
""".trim()

    fun initialUser(command: String, snapshot: ScreenSnapshot): String = buildString {
        append("Task: ")
        append(command.trim())
        append("\n\nCurrent screen:\n")
        append(snapshot.render())
        append("\n\nReturn the first JSON object.")
    }

    fun nextUser(snapshot: ScreenSnapshot, errors: List<String>): String = buildString {
        append("Current screen after your actions:\n")
        append(snapshot.render())
        if (errors.isNotEmpty()) {
            append("\n\nAction problems:\n")
            errors.forEach { append("- ").append(it).append('\n') }
        }
        append("\nContinue the task. Return the next JSON object.")
    }

    fun retryUser(problem: String, snapshot: ScreenSnapshot): String = buildString {
        append("Your previous reply could not be used: ")
        append(problem)
        append("\nReply with only one valid JSON object using the actions listed in the system prompt.")
        append("\n\nCurrent screen:\n")
        append(snapshot.render())
    }

    /**
     * Keeps the system prompt and original task, then only the most recent assistant/user pairs.
     */
    fun trimHistory(history: MutableList<ChatMessage>) {
        while (history.size > MAX_HISTORY_MESSAGES) {
            if (history.size <= 2) break
            history.removeAt(2)
        }
    }
}
