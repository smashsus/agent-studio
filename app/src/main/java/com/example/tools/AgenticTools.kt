package com.example.tools

import com.example.agent.SubagentRunner
import com.example.agent.TodoItem
import com.example.agent.TodoStatus
import com.example.agent.TodoStore
import com.example.permissions.ToolRiskLevel
import com.example.settings.AgentSettings
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * OpenCode-style todo list tool. The model rewrites the whole checklist each
 * time progress changes; the UI renders it live and it survives between steps
 * of an unlimited agent loop.
 */
class TodoWriteTool : AgentTool {
    override val definition = ToolDefinition(
        name = "todowrite",
        category = "Agent Workflow",
        description = "Create or update the task checklist shown to the user. Send the complete list of todos every time, with at most one item in_progress. Use it to track multi-step work.",
        riskLevel = ToolRiskLevel.SAFE,
        parameters = listOf(
            ToolParameter("todos", "array", "Complete todo list: [{content, status: pending|in_progress|completed|cancelled, priority: high|medium|low}].")
        ),
        rawParametersSchemaJson = """
            {
              "type": "object",
              "properties": {
                "todos": {
                  "type": "array",
                  "items": {
                    "type": "object",
                    "properties": {
                      "content": {"type": "string", "description": "Short imperative description of the task."},
                      "status": {"type": "string", "enum": ["pending", "in_progress", "completed", "cancelled"]},
                      "priority": {"type": "string", "enum": ["high", "medium", "low"]}
                    },
                    "required": ["content", "status"]
                  }
                }
              },
              "required": ["todos"]
            }
        """.trimIndent()
    )

    override suspend fun execute(args: JsonObject, settings: AgentSettings): ToolResult {
        val array = args["todos"] as? JsonArray
            ?: return ToolResult(false, "", error = "Missing 'todos' array.")
        val items = array.mapIndexedNotNull { index, element ->
            val obj = element as? JsonObject ?: return@mapIndexedNotNull null
            val content = obj["content"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (content.isEmpty()) return@mapIndexedNotNull null
            TodoItem(
                id = "todo-${index + 1}",
                content = content,
                status = TodoStatus.parse(obj["status"]?.jsonPrimitive?.contentOrNull),
                priority = obj["priority"]?.jsonPrimitive?.contentOrNull?.lowercase() ?: "medium"
            )
        }
        TodoStore.replace(items)
        val done = items.count { it.status == TodoStatus.COMPLETED }
        return ToolResult(true, "Todo list updated ($done/${items.size} completed):\n${TodoStore.snapshotText()}")
    }
}

class TodoReadTool : AgentTool {
    override val definition = ToolDefinition(
        name = "todoread",
        category = "Agent Workflow",
        description = "Read the current task checklist.",
        riskLevel = ToolRiskLevel.SAFE,
        parameters = emptyList()
    )

    override suspend fun execute(args: JsonObject, settings: AgentSettings): ToolResult {
        return ToolResult(true, TodoStore.snapshotText())
    }
}

/**
 * Sub-agent delegation, like OpenCode's `task` tool. The subagent gets its own
 * fresh context window, a restricted toolset and returns a single report —
 * keeping the main conversation clean during large searches or analyses.
 */
class TaskTool(
    private val runnerRef: () -> SubagentRunner
) : AgentTool {
    override val definition = ToolDefinition(
        name = "task",
        category = "Agent Workflow",
        description = "Delegate a self-contained subtask to a fresh subagent. Types: 'general' (full tools) or 'explore' (read-only search/read tools). Returns the subagent's final report. Use for broad codebase exploration, research, or parallelizable analysis.",
        riskLevel = ToolRiskLevel.SENSITIVE,
        parameters = listOf(
            ToolParameter("description", "string", "Short 3-6 word task label."),
            ToolParameter("prompt", "string", "Complete, self-contained instructions for the subagent."),
            ToolParameter("subagent_type", "string", "general or explore.", required = false)
        )
    )

    override suspend fun execute(args: JsonObject, settings: AgentSettings): ToolResult {
        val description = args["description"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "Subtask" }
        val prompt = args["prompt"]?.jsonPrimitive?.contentOrNull?.trim()
            ?: return ToolResult(false, "", error = "Missing prompt for subagent.")
        val type = args["subagent_type"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase() ?: "general"
        return runnerRef().runTask(description = description, prompt = prompt, agentType = type)
    }
}

/** Formatting helper used by the execution log to show a compact todo count. */
internal fun JsonObject.todoCountOrNull(): Int? =
    (this["todos"] as? JsonArray)?.size
