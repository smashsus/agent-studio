package com.example.mcp

import kotlinx.serialization.Serializable

@Serializable
enum class McpTransport(val label: String) {
    AUTO("Auto (HTTP / SSE)"),
    STREAMABLE_HTTP("Streamable HTTP"),
    SSE("HTTP + SSE")
}

@Serializable
data class McpToolInfo(
    val name: String,
    val qualifiedName: String,
    val description: String = "",
    val inputSchemaJson: String = "{}"
)

@Serializable
data class McpResourceInfo(
    val uri: String,
    val name: String = "",
    val description: String = "",
    val mimeType: String = ""
)

@Serializable
data class McpServerConfig(
    val id: String,
    val name: String,
    val url: String,
    val transport: McpTransport = McpTransport.AUTO,
    val authHeaderName: String = "Authorization",
    val enabled: Boolean = true,
    val serverName: String = "",
    val serverVersion: String = "",
    val protocolVersion: String = "",
    val tools: List<McpToolInfo> = emptyList(),
    val resources: List<McpResourceInfo> = emptyList(),
    val lastSyncedAt: Long? = null,
    val lastError: String? = null
)

data class McpServerPreset(
    val id: String,
    val name: String,
    val description: String,
    val url: String,
    val transport: McpTransport,
    val authHeaderName: String = "Authorization"
)

data class McpSyncResult(
    val success: Boolean,
    val serverName: String = "",
    val serverVersion: String = "",
    val protocolVersion: String = "",
    val tools: List<McpToolInfo> = emptyList(),
    val resources: List<McpResourceInfo> = emptyList(),
    val error: String? = null
)

data class McpToolCallResult(
    val success: Boolean,
    val contentText: String = "",
    val error: String? = null
)
