package com.example.mcp

import com.example.model.OpenAiCompatibleModelProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Lightweight JSON-RPC 2.0 client for the Model Context Protocol (MCP).
 *
 * Supports:
 * - Streamable HTTP transport (`POST` JSON-RPC returning `application/json` or `text/event-stream`, tracking `Mcp-Session-Id`)
 * - Legacy HTTP + SSE transport (`GET` SSE `endpoint` discovery + `POST` + SSE event stream responses)
 */
class McpClient {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val idCounter = AtomicInteger(1)

    suspend fun syncServer(
        config: McpServerConfig,
        authToken: String?,
        timeoutSeconds: Int = 25
    ): McpSyncResult = withContext(Dispatchers.IO) {
        val url = config.url.trim()
        if (!isMcpUrlPermitted(url)) {
            return@withContext McpSyncResult(
                success = false,
                error = "Invalid or insecure MCP URL. Use https:// (or http://localhost / LAN for local dev)."
            )
        }

        val session = McpSession(config, authToken, timeoutSeconds)
        try {
            val initResp = session.initialize()
            val serverInfo = (initResp["serverInfo"] as? JsonObject)
            val remoteName = (serverInfo?.get("name") as? JsonPrimitive)?.contentOrNull.orEmpty()
            val remoteVersion = (serverInfo?.get("version") as? JsonPrimitive)?.contentOrNull.orEmpty()
            val protocol = (initResp["protocolVersion"] as? JsonPrimitive)?.contentOrNull.orEmpty()

            session.sendInitializedNotification()

            val allTools = mutableListOf<McpToolInfo>()
            var cursor: String? = null
            var pages = 0
            do {
                val params = buildJsonObject {
                    if (!cursor.isNullOrBlank()) put("cursor", cursor)
                }
                val toolsResp = session.request("tools/list", params)
                allTools.addAll(parseMcpToolsList(config.name, toolsResp))
                cursor = (toolsResp["nextCursor"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                pages++
            } while (cursor != null && pages < 5)

            val resources = runCatching {
                val resResp = session.request("resources/list", JsonObject(emptyMap()))
                parseMcpResourcesList(resResp)
            }.getOrDefault(emptyList())

            McpSyncResult(
                success = true,
                serverName = remoteName,
                serverVersion = remoteVersion,
                protocolVersion = protocol,
                tools = allTools.distinctBy { it.qualifiedName },
                resources = resources
            )
        } catch (t: Throwable) {
            McpSyncResult(
                success = false,
                error = t.message ?: "Failed syncing MCP server."
            )
        } finally {
            session.close()
        }
    }

    suspend fun callTool(
        config: McpServerConfig,
        authToken: String?,
        remoteToolName: String,
        arguments: JsonObject,
        timeoutSeconds: Int = 30
    ): McpToolCallResult = withContext(Dispatchers.IO) {
        val url = config.url.trim()
        if (!isMcpUrlPermitted(url)) {
            return@withContext McpToolCallResult(false, error = "MCP server URL is not permitted.")
        }

        val session = McpSession(config, authToken, timeoutSeconds)
        try {
            session.initialize()
            session.sendInitializedNotification()
            val params = buildJsonObject {
                put("name", remoteToolName)
                put("arguments", arguments)
            }
            val resultObj = session.request("tools/call", params)
            parseMcpToolCallResult(resultObj)
        } catch (t: Throwable) {
            McpToolCallResult(false, error = t.message ?: "MCP tool call failed.")
        } finally {
            session.close()
        }
    }

    suspend fun readResource(
        config: McpServerConfig,
        authToken: String?,
        resourceUri: String,
        timeoutSeconds: Int = 25
    ): McpToolCallResult = withContext(Dispatchers.IO) {
        val url = config.url.trim()
        if (!isMcpUrlPermitted(url)) {
            return@withContext McpToolCallResult(false, error = "MCP server URL is not permitted.")
        }

        val session = McpSession(config, authToken, timeoutSeconds)
        try {
            session.initialize()
            session.sendInitializedNotification()
            val params = buildJsonObject { put("uri", resourceUri) }
            val resultObj = session.request("resources/read", params)
            val contents = (resultObj["contents"] as? JsonArray).orEmpty()
            val rendered = contents.mapNotNull { item ->
                val obj = item as? JsonObject ?: return@mapNotNull null
                val text = (obj["text"] as? JsonPrimitive)?.contentOrNull
                val mime = (obj["mimeType"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                val uri = (obj["uri"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                when {
                    text != null -> text
                    else -> "[Binary MCP resource $uri (${mime.ifBlank { "octet-stream" }})]"
                }
            }.joinToString("\n\n")
            McpToolCallResult(
                success = rendered.isNotBlank(),
                contentText = rendered.ifBlank { resultObj.toString() }
            )
        } catch (t: Throwable) {
            McpToolCallResult(false, error = t.message ?: "Failed reading MCP resource.")
        } finally {
            session.close()
        }
    }

    private inner class McpSession(
        private val config: McpServerConfig,
        private val authToken: String?,
        timeoutSeconds: Int
    ) {
        private val timeoutSec = timeoutSeconds.toLong().coerceIn(8L, 90L)
        private val serverUrl = config.url.trim()
        private var sessionId: String? = null
        private var activeTransport: McpTransport = config.transport

        // Legacy SSE fields
        private var sseEndpointUrl: String? = null
        private var sseCall: okhttp3.Call? = null
        private val ssePending = ConcurrentHashMap<Int, CompletableDeferred<JsonObject>>()

        suspend fun initialize(): JsonObject {
            val initParams = buildJsonObject {
                put("protocolVersion", MCP_PROTOCOL_VERSION)
                putJsonObject("capabilities") {
                    putJsonObject("tools") {}
                    putJsonObject("resources") {}
                }
                putJsonObject("clientInfo") {
                    put("name", "AgentStudio")
                    put("version", "1.2")
                }
            }

            if (activeTransport == McpTransport.SSE) {
                openLegacySseStream()
                return request("initialize", initParams)
            }

            return try {
                activeTransport = McpTransport.STREAMABLE_HTTP
                request("initialize", initParams)
            } catch (t: HttpStatusException) {
                if (config.transport == McpTransport.AUTO && t.code in setOf(404, 405, 406)) {
                    activeTransport = McpTransport.SSE
                    openLegacySseStream()
                    request("initialize", initParams)
                } else {
                    throw t
                }
            }
        }

        suspend fun sendInitializedNotification() {
            val payload = buildJsonObject {
                put("jsonrpc", "2.0")
                put("method", "notifications/initialized")
                putJsonObject("params") {}
            }
            runCatching {
                val targetUrl = if (activeTransport == McpTransport.SSE) {
                    sseEndpointUrl ?: serverUrl
                } else {
                    serverUrl
                }
                val req = buildPostRequest(targetUrl, payload.toString())
                OpenAiCompatibleModelProvider.executeRequestWithTlsFallback(req, timeoutSec).close()
            }
        }

        suspend fun request(method: String, params: JsonObject): JsonObject {
            val reqId = idCounter.getAndIncrement()
            val payload = buildJsonObject {
                put("jsonrpc", "2.0")
                put("id", reqId)
                put("method", method)
                put("params", params)
            }

            if (activeTransport == McpTransport.SSE) {
                val postUrl = sseEndpointUrl ?: error("SSE endpoint not established.")
                val deferred = CompletableDeferred<JsonObject>()
                ssePending[reqId] = deferred
                val req = buildPostRequest(postUrl, payload.toString())
                OpenAiCompatibleModelProvider.executeRequestWithTlsFallback(req, timeoutSec).use { resp ->
                    if (!resp.isSuccessful) {
                        ssePending.remove(reqId)
                        throw HttpStatusException(resp.code, "MCP SSE POST HTTP ${resp.code}")
                    }
                    // Some SSE servers also reply directly in POST body
                    val body = resp.body?.string().orEmpty().trim()
                    if (body.startsWith("{")) {
                        val directObj = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
                        if (directObj != null && (directObj.containsKey("result") || directObj.containsKey("error"))) {
                            ssePending.remove(reqId)
                            return extractJsonRpcResult(directObj)
                        }
                    }
                }
                val msg = withTimeoutOrNull(timeoutSec * 1000L) { deferred.await() }
                    ?: run {
                        ssePending.remove(reqId)
                        error("Timed out waiting for MCP SSE response ($method)")
                    }
                return extractJsonRpcResult(msg)
            }

            val req = buildPostRequest(serverUrl, payload.toString())
            OpenAiCompatibleModelProvider.executeRequestWithTlsFallback(req, timeoutSec).use { resp ->
                resp.header("Mcp-Session-Id")?.takeIf { it.isNotBlank() }?.let {
                    sessionId = it
                }
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty().take(240)
                    throw HttpStatusException(
                        resp.code,
                        "MCP HTTP ${resp.code}${if (errBody.isNotBlank()) ": $errBody" else ""}"
                    )
                }
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                val rawBody = resp.body?.string().orEmpty()
                val rpcObj = if (contentType.contains("text/event-stream") || rawBody.trimStart().startsWith("data:") || rawBody.trimStart().startsWith("event:")) {
                    parseSseJsonRpcResponse(rawBody, reqId)
                        ?: error("No JSON-RPC payload in MCP event stream for $method.")
                } else {
                    json.parseToJsonElement(rawBody) as? JsonObject
                        ?: error("Invalid JSON-RPC object from MCP server.")
                }
                return extractJsonRpcResult(rpcObj)
            }
        }

        private suspend fun openLegacySseStream() = coroutineScope {
            val endpointReady = CompletableDeferred<String>()
            val client = OkHttpClient.Builder()
                .connectTimeout(timeoutSec, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.SECONDS)
                .build()
            val reqBuilder = Request.Builder()
                .url(serverUrl)
                .header("Accept", "text/event-stream")
                .header("Cache-Control", "no-cache")
                .get()
            applyAuthHeader(reqBuilder)

            val call = client.newCall(reqBuilder.build())
            sseCall = call

            val readerJob = async(Dispatchers.IO) {
                runCatching {
                    call.execute().use { resp ->
                        if (!resp.isSuccessful) {
                            endpointReady.completeExceptionally(
                                HttpStatusException(resp.code, "MCP SSE GET HTTP ${resp.code}")
                            )
                            return@use
                        }
                        val source = resp.body?.byteStream() ?: return@use
                        BufferedReader(InputStreamReader(source, Charsets.UTF_8)).use { reader ->
                            var eventName = "message"
                            val dataBuf = StringBuilder()
                            while (true) {
                                val line = reader.readLine() ?: break
                                when {
                                    line.isEmpty() -> {
                                        val dataStr = dataBuf.toString().trim()
                                        dataBuf.clear()
                                        if (dataStr.isNotEmpty()) {
                                            if (eventName == "endpoint") {
                                                val resolved = resolveRelativeEndpoint(serverUrl, dataStr)
                                                if (!endpointReady.isCompleted) endpointReady.complete(resolved)
                                            } else {
                                                runCatching {
                                                    val obj = json.parseToJsonElement(dataStr) as? JsonObject
                                                    val id = (obj?.get("id") as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
                                                    if (id != null && obj != null) {
                                                        ssePending.remove(id)?.complete(obj)
                                                    }
                                                }
                                            }
                                        }
                                        eventName = "message"
                                    }
                                    line.startsWith("event:") -> eventName = line.removePrefix("event:").trim()
                                    line.startsWith("data:") -> {
                                        if (dataBuf.isNotEmpty()) dataBuf.append('\n')
                                        dataBuf.append(line.removePrefix("data:").trim())
                                    }
                                }
                            }
                        }
                    }
                }.onFailure { err ->
                    if (!endpointReady.isCompleted) endpointReady.completeExceptionally(err)
                    ssePending.values.forEach { it.completeExceptionally(err) }
                    ssePending.clear()
                }
            }

            val resolved = withTimeoutOrNull(12_000L) { endpointReady.await() }
            if (resolved == null) {
                readerJob.cancel()
                error("Timed out waiting for MCP SSE 'endpoint' event.")
            }
            sseEndpointUrl = resolved
        }

        private fun buildPostRequest(url: String, jsonBody: String): Request {
            val builder = Request.Builder()
                .url(url)
                .header("Accept", "application/json, text/event-stream")
                .header("Content-Type", "application/json")
                .post(jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
            sessionId?.takeIf { it.isNotBlank() }?.let {
                builder.header("Mcp-Session-Id", it)
            }
            applyAuthHeader(builder)
            return builder.build()
        }

        private fun applyAuthHeader(builder: Request.Builder) {
            val token = authToken?.trim().orEmpty()
            if (token.isBlank()) return
            val headerName = config.authHeaderName.trim().ifBlank { "Authorization" }
            val headerValue = if (headerName.equals("Authorization", ignoreCase = true) &&
                !token.startsWith("Bearer ", ignoreCase = true)
            ) {
                "Bearer $token"
            } else {
                token
            }
            builder.header(headerName, headerValue)
        }

        fun close() {
            runCatching { sseCall?.cancel() }
            ssePending.clear()
        }
    }

    private class HttpStatusException(val code: Int, message: String) : RuntimeException(message)

    companion object {
        const val MCP_PROTOCOL_VERSION = "2025-03-26"
        private val rpcJson = Json { ignoreUnknownKeys = true; isLenient = true }

        internal fun isMcpUrlPermitted(rawUrl: String): Boolean {
            val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
            val scheme = uri.scheme?.lowercase() ?: return false
            val host = uri.host?.lowercase() ?: return false
            if (scheme == "https") return true
            if (scheme == "http") {
                return host == "localhost" ||
                    host == "127.0.0.1" ||
                    host == "10.0.2.2" ||
                    host.startsWith("192.168.") ||
                    host.endsWith(".local")
            }
            return false
        }

        internal fun resolveRelativeEndpoint(baseUrl: String, endpoint: String): String {
            val clean = endpoint.trim()
            if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) {
                return clean
            }
            return runCatching { URI(baseUrl).resolve(clean).toString() }.getOrDefault(clean)
        }

        internal fun qualifyMcpToolName(serverName: String, toolName: String): String {
            val serverSlug = serverName.lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifBlank { "srv" }
                .take(18)
            val toolSlug = toolName.lowercase()
                .replace(Regex("[^a-z0-9_-]+"), "_")
                .trim('_')
                .ifBlank { "tool" }
                .take(36)
            return "mcp__${serverSlug}__${toolSlug}".take(64)
        }

        internal fun parseSseJsonRpcResponse(sseBody: String, expectedId: Int? = null): JsonObject? {
            val lines = sseBody.replace("\r\n", "\n").lines()
            val dataBuf = StringBuilder()
            val candidates = mutableListOf<JsonObject>()

            fun flushEvent() {
                val raw = dataBuf.toString().trim()
                dataBuf.clear()
                if (raw.isEmpty() || raw == "[DONE]") return
                runCatching {
                    val obj = rpcJson.parseToJsonElement(raw) as? JsonObject
                    if (obj != null && (obj.containsKey("result") || obj.containsKey("error"))) {
                        candidates.add(obj)
                    }
                }
            }

            for (line in lines) {
                when {
                    line.isBlank() -> flushEvent()
                    line.startsWith("data:") -> {
                        if (dataBuf.isNotEmpty()) dataBuf.append('\n')
                        dataBuf.append(line.removePrefix("data:").trim())
                    }
                }
            }
            flushEvent()

            if (expectedId != null) {
                candidates.firstOrNull { obj ->
                    (obj["id"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() == expectedId
                }?.let { return it }
            }
            return candidates.lastOrNull()
        }

        internal fun extractJsonRpcResult(rpcObj: JsonObject): JsonObject {
            val errObj = rpcObj["error"] as? JsonObject
            if (errObj != null) {
                val code = (errObj["code"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                val msg = (errObj["message"] as? JsonPrimitive)?.contentOrNull ?: errObj.toString()
                error("MCP Error ${if (code.isNotBlank()) "($code) " else ""}$msg")
            }
            return rpcObj["result"] as? JsonObject ?: JsonObject(emptyMap())
        }

        internal fun parseMcpToolsList(serverName: String, resultObj: JsonObject): List<McpToolInfo> {
            val arr = resultObj["tools"] as? JsonArray ?: return emptyList()
            return arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val name = (obj["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (name.isEmpty()) return@mapNotNull null
                val desc = (obj["description"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                val schemaStr = (obj["inputSchema"] as? JsonObject)?.toString() ?: "{}"
                McpToolInfo(
                    name = name,
                    qualifiedName = qualifyMcpToolName(serverName, name),
                    description = desc.ifBlank { "Remote MCP tool '$name' on $serverName." },
                    inputSchemaJson = schemaStr
                )
            }
        }

        internal fun parseMcpResourcesList(resultObj: JsonObject): List<McpResourceInfo> {
            val arr = resultObj["resources"] as? JsonArray ?: return emptyList()
            return arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val uri = (obj["uri"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (uri.isEmpty()) return@mapNotNull null
                McpResourceInfo(
                    uri = uri,
                    name = (obj["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty(),
                    description = (obj["description"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty(),
                    mimeType = (obj["mimeType"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                )
            }
        }

        internal fun parseMcpToolCallResult(resultObj: JsonObject): McpToolCallResult {
            val isErr = (resultObj["isError"] as? JsonPrimitive)?.booleanOrNull == true
            val contents = resultObj["contents"] as? JsonArray ?: resultObj["content"] as? JsonArray
            val textParts = contents?.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val type = (obj["type"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                when (type) {
                    "text" -> (obj["text"] as? JsonPrimitive)?.contentOrNull
                    "resource" -> {
                        val resObj = obj["resource"] as? JsonObject
                        val uri = (resObj?.get("uri") as? JsonPrimitive)?.contentOrNull.orEmpty()
                        val txt = (resObj?.get("text") as? JsonPrimitive)?.contentOrNull
                        txt ?: "[Resource: $uri]"
                    }
                    "image" -> {
                        val mime = (obj["mimeType"] as? JsonPrimitive)?.contentOrNull ?: "image"
                        "[MCP Image payload ($mime)]"
                    }
                    else -> (obj["text"] as? JsonPrimitive)?.contentOrNull ?: obj.toString()
                }
            }.orEmpty()

            val joined = textParts.joinToString("\n\n").ifBlank {
                resultObj["structuredContent"]?.toString() ?: resultObj.toString()
            }
            return if (isErr) {
                McpToolCallResult(success = false, contentText = joined, error = joined)
            } else {
                McpToolCallResult(success = true, contentText = joined)
            }
        }
    }
}
