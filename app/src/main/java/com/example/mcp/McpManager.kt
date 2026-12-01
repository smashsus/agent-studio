package com.example.mcp

import android.content.Context
import com.example.authentication.SecretVault
import com.example.permissions.ToolRiskLevel
import com.example.settings.AgentSettings
import com.example.tools.AgentTool
import com.example.tools.ToolDefinition
import com.example.tools.ToolParameter
import com.example.tools.ToolRegistry
import com.example.tools.ToolResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

/**
 * Persists user-configured MCP servers, stores auth tokens encrypted in KeystoreVault,
 * syncs remote MCP tool/resource catalogs, and bridges enabled MCP tools into ToolRegistry.
 */
class McpManager(
    context: Context,
    private val vault: SecretVault,
    private val mcpClient: McpClient,
    private val toolRegistry: ToolRegistry
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; isLenient = true }

    private val _servers = MutableStateFlow<List<McpServerConfig>>(emptyList())
    val servers: StateFlow<List<McpServerConfig>> = _servers.asStateFlow()

    private val _allToolDefinitions = MutableStateFlow<List<ToolDefinition>>(emptyList())
    val allToolDefinitions: StateFlow<List<ToolDefinition>> = _allToolDefinitions.asStateFlow()

    init {
        loadFromPrefs()
    }

    private fun loadFromPrefs() {
        val raw = prefs.getString(KEY_SERVERS_JSON, null)
        val parsed = if (!raw.isNullOrBlank()) {
            runCatching { json.decodeFromString<List<McpServerConfig>>(raw) }.getOrDefault(emptyList())
        } else emptyList()
        _servers.value = parsed
        rebuildDynamicTools(parsed)
    }

    private fun persist(list: List<McpServerConfig>) {
        _servers.value = list
        prefs.edit().putString(KEY_SERVERS_JSON, json.encodeToString(list)).apply()
        rebuildDynamicTools(list)
    }

    fun hasServerToken(serverId: String): Boolean = vault.hasSecret(vaultKeyFor(serverId))

    fun getServerToken(serverId: String): String? = vault.getSecret(vaultKeyFor(serverId))

    fun saveOrUpdateServer(
        existingId: String?,
        name: String,
        url: String,
        transport: McpTransport,
        authHeaderName: String,
        authToken: String?,
        enabled: Boolean = true
    ): McpServerConfig {
        val cleanId = existingId?.takeIf { it.isNotBlank() }
            ?: "mcp_${UUID.randomUUID().toString().take(8)}"
        val existing = _servers.value.firstOrNull { it.id == cleanId }
        val cleanUrl = url.trim()
        val cleanName = name.trim().ifBlank { deriveServerName(cleanUrl) }
        val updated = McpServerConfig(
            id = cleanId,
            name = cleanName,
            url = cleanUrl,
            transport = transport,
            authHeaderName = authHeaderName.trim().ifBlank { "Authorization" },
            enabled = enabled,
            serverName = existing?.serverName.orEmpty(),
            serverVersion = existing?.serverVersion.orEmpty(),
            protocolVersion = existing?.protocolVersion.orEmpty(),
            tools = existing?.tools.orEmpty().map {
                it.copy(qualifiedName = McpClient.qualifyMcpToolName(cleanName, it.name))
            },
            resources = existing?.resources.orEmpty(),
            lastSyncedAt = existing?.lastSyncedAt,
            lastError = null
        )

        val cleanToken = authToken?.trim().orEmpty()
        if (cleanToken.isNotEmpty()) {
            vault.putSecret(vaultKeyFor(cleanId), cleanToken)
        }

        val nextList = _servers.value.toMutableList().apply {
            val idx = indexOfFirst { it.id == cleanId }
            if (idx >= 0) set(idx, updated) else add(0, updated)
        }
        persist(nextList)
        return updated
    }

    fun setServerEnabled(serverId: String, enabled: Boolean) {
        val next = _servers.value.map {
            if (it.id == serverId) it.copy(enabled = enabled) else it
        }
        persist(next)
    }

    fun deleteServer(serverId: String) {
        vault.removeSecret(vaultKeyFor(serverId))
        persist(_servers.value.filterNot { it.id == serverId })
    }

    suspend fun syncServer(serverId: String, timeoutSeconds: Int = 25): McpSyncResult {
        val server = _servers.value.firstOrNull { it.id == serverId }
            ?: return McpSyncResult(false, error = "MCP server not found.")
        val token = getServerToken(serverId)
        val result = mcpClient.syncServer(server, token, timeoutSeconds)
        val now = System.currentTimeMillis()
        val nextList = _servers.value.map { current ->
            if (current.id != serverId) current
            else if (result.success) {
                current.copy(
                    serverName = result.serverName,
                    serverVersion = result.serverVersion,
                    protocolVersion = result.protocolVersion,
                    tools = result.tools,
                    resources = result.resources,
                    lastSyncedAt = now,
                    lastError = null
                )
            } else {
                current.copy(lastError = result.error ?: "Sync failed")
            }
        }
        persist(nextList)
        return result
    }

    suspend fun readResourceByUri(uri: String, serverIdHint: String? = null, settings: AgentSettings): McpToolCallResult {
        val enabledServers = _servers.value.filter { it.enabled }
        val target = serverIdHint?.let { id -> enabledServers.firstOrNull { it.id == id || it.name.equals(id, true) } }
            ?: enabledServers.firstOrNull { s -> s.resources.any { it.uri == uri } }
            ?: enabledServers.firstOrNull()
            ?: return McpToolCallResult(false, error = "No enabled MCP server available to read '$uri'.")
        return mcpClient.readResource(target, getServerToken(target.id), uri, settings.timeoutSeconds)
    }

    fun listConnectedResourcesSummary(): String {
        val enabled = _servers.value.filter { it.enabled }
        if (enabled.isEmpty()) return "No MCP servers are currently enabled."
        return buildString {
            enabled.forEach { srv ->
                appendLine("MCP Server: ${srv.name} (${srv.tools.size} tools, ${srv.resources.size} resources)")
                srv.resources.take(25).forEach { res ->
                    appendLine("  - ${res.uri} (${res.name.ifBlank { res.mimeType }})")
                }
            }
        }.trimEnd()
    }

    private fun rebuildDynamicTools(serverList: List<McpServerConfig>) {
        val dynamicTools = mutableListOf<AgentTool>()
        val usedNames = mutableSetOf<String>()
        for (server in serverList) {
            if (!server.enabled) continue
            for (toolInfo in server.tools) {
                var qName = toolInfo.qualifiedName.ifBlank {
                    McpClient.qualifyMcpToolName(server.name, toolInfo.name)
                }
                if (qName in usedNames) {
                    qName = "${qName.take(58)}_${server.id.takeLast(4)}"
                }
                usedNames.add(qName)
                val params = extractToolParameters(toolInfo.inputSchemaJson)
                val def = ToolDefinition(
                    name = qName,
                    category = "MCP · ${server.name}",
                    description = "[MCP: ${server.name}] ${toolInfo.description}",
                    riskLevel = ToolRiskLevel.SENSITIVE,
                    parameters = params,
                    rawParametersSchemaJson = toolInfo.inputSchemaJson.takeIf { it.isNotBlank() && it != "{}" }
                )
                dynamicTools.add(
                    McpDynamicTool(
                        definition = def,
                        serverId = server.id,
                        remoteToolName = toolInfo.name
                    )
                )
            }
        }
        if (serverList.any { it.enabled }) {
            dynamicTools.add(McpReadResourceTool(this))
        }
        toolRegistry.setDynamicTools(dynamicTools)
        _allToolDefinitions.value = toolRegistry.allDefinitions()
    }

    private inner class McpDynamicTool(
        override val definition: ToolDefinition,
        private val serverId: String,
        private val remoteToolName: String
    ) : AgentTool {
        override suspend fun execute(args: JsonObject, settings: AgentSettings): ToolResult {
            val server = _servers.value.firstOrNull { it.id == serverId && it.enabled }
                ?: return ToolResult(false, "", error = "MCP server is disabled or removed.")
            val token = getServerToken(serverId)
            val res = mcpClient.callTool(
                config = server,
                authToken = token,
                remoteToolName = remoteToolName,
                arguments = args,
                timeoutSeconds = settings.timeoutSeconds
            )
            return if (res.success) {
                ToolResult(true, res.contentText)
            } else {
                ToolResult(false, "", error = res.error ?: "MCP tool call failed.")
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "agent_studio_mcp_servers"
        private const val KEY_SERVERS_JSON = "mcp_servers_json"

        private fun vaultKeyFor(serverId: String): String = "mcp_token_$serverId"

        val builtInPresets: List<McpServerPreset> = listOf(
            McpServerPreset(
                id = "obscura_mcp",
                name = "Obscura MCP",
                description = "Stealth headless browser & DOM-to-Markdown tools via Obscura MCP.",
                url = "https://mcp.obscura.sh/mcp",
                transport = McpTransport.STREAMABLE_HTTP
            ),
            McpServerPreset(
                id = "custom_https_mcp",
                name = "Remote MCP (HTTPS)",
                description = "Any remote Streamable HTTP or SSE Model Context Protocol server.",
                url = "https://",
                transport = McpTransport.AUTO
            ),
            McpServerPreset(
                id = "local_dev_mcp",
                name = "Local Dev MCP",
                description = "Local MCP server bridged over emulator/LAN (http://10.0.2.2:8080/mcp).",
                url = "http://10.0.2.2:8080/mcp",
                transport = McpTransport.AUTO
            )
        )

        internal fun deriveServerName(url: String): String {
            val host = runCatching { java.net.URI(url).host.orEmpty() }.getOrDefault("")
            return host.removePrefix("www.").removePrefix("mcp.").substringBefore('.')
                .replaceFirstChar { it.uppercase() }
                .ifBlank { "MCP Server" }
        }

        internal fun extractToolParameters(inputSchemaJson: String): List<ToolParameter> {
            return runCatching {
                val obj = Json.parseToJsonElement(inputSchemaJson) as? JsonObject ?: return emptyList()
                val props = obj["properties"] as? JsonObject ?: return emptyList()
                val requiredSet = (obj["required"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    ?.toSet()
                    ?: emptySet()

                props.entries.map { (paramName, schemaEl) ->
                    val paramObj = schemaEl as? JsonObject
                    val type = (paramObj?.get("type") as? JsonPrimitive)?.contentOrNull ?: "string"
                    val desc = (paramObj?.get("description") as? JsonPrimitive)?.contentOrNull.orEmpty()
                    ToolParameter(
                        name = paramName,
                        type = type,
                        description = desc.ifBlank { "$paramName ($type)" },
                        required = paramName in requiredSet
                    )
                }
            }.getOrDefault(emptyList())
        }
    }
}

/**
 * Built-in helper tool allowing agents to inspect connected MCP resources or read an MCP resource URI.
 */
class McpReadResourceTool(
    private val mcpManager: McpManager
) : AgentTool {
    override val definition = ToolDefinition(
        name = "mcp_read_resource",
        category = "MCP",
        description = "Lists connected MCP servers/resources or reads a specific MCP resource URI (e.g. file://, docs://).",
        riskLevel = ToolRiskLevel.SAFE,
        parameters = listOf(
            ToolParameter("uri", "string", "Resource URI to read (leave empty to list available MCP resources).", required = false),
            ToolParameter("server", "string", "Optional MCP server name or ID.", required = false)
        )
    )

    override suspend fun execute(args: JsonObject, settings: AgentSettings): ToolResult {
        val uri = args["uri"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val server = args["server"]?.jsonPrimitive?.contentOrNull?.trim()
        if (uri.isEmpty()) {
            return ToolResult(true, mcpManager.listConnectedResourcesSummary())
        }
        val res = mcpManager.readResourceByUri(uri, server, settings)
        return if (res.success) {
            ToolResult(true, res.contentText)
        } else {
            ToolResult(false, "", error = res.error ?: "Could not read MCP resource '$uri'.")
        }
    }
}
