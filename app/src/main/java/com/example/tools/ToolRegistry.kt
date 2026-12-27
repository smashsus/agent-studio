package com.example.tools

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.util.concurrent.ConcurrentHashMap

class ToolRegistry(builtInTools: List<AgentTool>) {
    private val builtInMap: Map<String, AgentTool> = builtInTools.associateBy { it.definition.name }
    private val dynamicMap = ConcurrentHashMap<String, AgentTool>()

    fun setDynamicTools(tools: List<AgentTool>) {
        dynamicMap.clear()
        tools.forEach { tool ->
            val name = tool.definition.name
            if (name !in builtInMap) {
                dynamicMap[name] = tool
            }
        }
    }

    fun allDefinitions(): List<ToolDefinition> =
        builtInMap.values.map { it.definition } + dynamicMap.values.map { it.definition }

    fun getTool(name: String): AgentTool? = builtInMap[name] ?: dynamicMap[name]

    fun validateArguments(toolName: String, rawArgsJson: String): Result<JsonObject> {
        val tool = getTool(toolName)
            ?: return Result.failure(IllegalArgumentException("Unknown tool '$toolName'."))

        val parsed = runCatching {
            val trimmed = rawArgsJson.trim()
            if (trimmed.isEmpty()) JsonObject(emptyMap())
            else Json.parseToJsonElement(trimmed) as JsonObject
        }.getOrElse {
            return Result.failure(IllegalArgumentException("Invalid JSON arguments for '$toolName'."))
        }

        // Validate required parameters and enforce basic safety bounds
        for (param in tool.definition.parameters) {
            if (param.required && !parsed.containsKey(param.name)) {
                return Result.failure(
                    IllegalArgumentException("Missing required parameter '${param.name}' for '$toolName'.")
                )
            }
        }
        val serializedSize = parsed.toString().length
        if (serializedSize > 256_000) {
            return Result.failure(IllegalArgumentException("Tool argument payload exceeds 256KB limit."))
        }
        return Result.success(parsed)
    }

    fun toOpenAiToolsSchemaJson(disabledTools: Set<String>): JsonArray {
        return buildJsonArray {
            (builtInMap.values + dynamicMap.values)
                .filter { it.definition.name !in disabledTools }
                .forEach { tool ->
                    val def = tool.definition
                    val rawSchemaObj = def.rawParametersSchemaJson?.let { raw ->
                        runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
                    }
                    add(buildJsonObject {
                        put("type", "function")
                        putJsonObject("function") {
                            put("name", def.name)
                            put("description", def.description)
                            if (rawSchemaObj != null && rawSchemaObj["type"] != null) {
                                put("parameters", rawSchemaObj)
                            } else {
                                putJsonObject("parameters") {
                                    put("type", "object")
                                    putJsonObject("properties") {
                                        def.parameters.forEach { param ->
                                            putJsonObject(param.name) {
                                                put("type", param.type)
                                                put("description", param.description)
                                            }
                                        }
                                    }
                                    put("required", buildJsonArray {
                                        def.parameters.filter { it.required }.forEach { add(JsonPrimitive(it.name)) }
                                    })
                                }
                            }
                        }
                    })
                }
        }
    }

    fun buildPromptToolCatalog(disabledTools: Set<String>): String {
        return (builtInMap.values + dynamicMap.values)
            .filter { it.definition.name !in disabledTools }
            .joinToString("\n") { tool ->
                val params = tool.definition.parameters.joinToString(", ") {
                    "${it.name}:${it.type}${if (it.required) "*" else ""}"
                }
                "- ${tool.definition.name}($params): ${tool.definition.description}"
            }
    }
}
