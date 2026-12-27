package com.example.agent

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TodoStatus(val label: String) {
    PENDING("Pending"),
    IN_PROGRESS("In progress"),
    COMPLETED("Done"),
    CANCELLED("Cancelled");

    companion object {
        fun parse(raw: String?): TodoStatus = when (raw?.trim()?.lowercase()?.replace("-", "_")?.replace(" ", "_")) {
            "in_progress", "running", "active" -> IN_PROGRESS
            "completed", "complete", "done" -> COMPLETED
            "cancelled", "canceled" -> CANCELLED
            else -> PENDING
        }
    }
}

data class TodoItem(
    val id: String,
    val content: String,
    val status: TodoStatus,
    val priority: String = "medium"
)

/**
 * OpenCode-style live task checklist. Written by the model through the
 * `todowrite` tool and rendered above the composer while a mission runs.
 */
object TodoStore {
    private val _todos = MutableStateFlow<List<TodoItem>>(emptyList())
    val todos: StateFlow<List<TodoItem>> = _todos.asStateFlow()

    fun replace(items: List<TodoItem>) {
        _todos.value = items
    }

    fun clear() {
        _todos.value = emptyList()
    }

    fun snapshotText(): String =
        _todos.value.joinToString("\n") { "- [${it.status.name.lowercase()}] ${it.content}" }
            .ifBlank { "(no todos)" }
}
