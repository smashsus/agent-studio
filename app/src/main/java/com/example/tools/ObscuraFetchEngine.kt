package com.example.tools

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.authentication.SecretVault
import com.example.model.OpenAiCompatibleModelProvider
import com.example.permissions.PermissionManager
import com.example.settings.AgentSettings
import com.example.settings.ObscuraMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.ByteArrayInputStream
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class ObscuraFetchResult(
    val success: Boolean,
    val url: String,
    val title: String = "",
    val content: String = "",
    val engineUsed: String = "",
    val blockedTrackersCount: Int = 0,
    val elapsedMs: Long = 0L,
    val error: String? = null
)

/**
 * Obscura-powered Web Fetch & JS-Rendered Extraction Engine (inspired by h4ckf0r0day/obscura).
 *
 * Supports:
 * 1. Remote Obscura CDP WebSocket (`wss://api.obscura.sh/cdp?token=...`, self-hosted `ws://...:9222`,
 *    or `/json/version` discovery + Obscura REST `/fetch` endpoints).
 * 2. On-Device Obscura Stealth V8/WebView Headless Engine with isolated sessions,
 *    tracker domain blocking, `navigator.webdriver` stealth masking, and live DOM-to-Markdown extraction.
 */
class ObscuraFetchEngine(
    private val context: Context,
    private val permissionManager: PermissionManager,
    private val vault: SecretVault
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun getStoredToken(): String? = vault.getSecret(VAULT_KEY_OBSCURA_TOKEN)

    fun hasStoredToken(): Boolean = vault.hasSecret(VAULT_KEY_OBSCURA_TOKEN)

    fun saveToken(token: String) {
        if (token.isBlank()) vault.removeSecret(VAULT_KEY_OBSCURA_TOKEN)
        else vault.putSecret(VAULT_KEY_OBSCURA_TOKEN, token.trim())
    }

    suspend fun fetch(
        rawUrl: String,
        settings: AgentSettings,
        outputFormat: String = "markdown",
        waitMs: Long = 550L
    ): ObscuraFetchResult {
        val targetUrl = rawUrl.trim()
        val permitted = permissionManager.isUrlPermitted(targetUrl, settings)
        if (permitted.isFailure) {
            return ObscuraFetchResult(
                success = false,
                url = targetUrl,
                error = permitted.exceptionOrNull()?.message ?: "URL not permitted."
            )
        }

        val normalizedFormat = outputFormat.lowercase().trim().let {
            if (it in setOf("markdown", "text", "links", "html")) it else "markdown"
        }
        val clampedWait = waitMs.coerceIn(0L, 5_000L)
        val started = System.currentTimeMillis()
        val remoteEndpoint = settings.obscuraEndpointUrl.trim()

        // Fast-path for explicit non-HTML raw data feeds (JSON / Markdown / Plain Text)
        if (looksLikePlainDataUrl(targetUrl) && settings.obscuraMode != ObscuraMode.REMOTE_CDP) {
            val rawResult = fetchPlainDataViaHttp(targetUrl, settings, started)
            if (rawResult != null) return rawResult
        }

        val useRemoteFirst = settings.obscuraMode == ObscuraMode.REMOTE_CDP ||
            (settings.obscuraMode == ObscuraMode.AUTO && remoteEndpoint.isNotBlank())

        if (useRemoteFirst) {
            val remoteResult = fetchViaRemoteObscura(
                endpoint = remoteEndpoint,
                targetUrl = targetUrl,
                outputFormat = normalizedFormat,
                waitMs = clampedWait,
                settings = settings,
                startedAt = started
            )
            if (remoteResult.success || settings.obscuraMode == ObscuraMode.REMOTE_CDP) {
                return remoteResult
            }
        }

        // On-Device Obscura Stealth V8/WebView Engine
        val localResult = runCatching {
            fetchViaLocalStealthWebView(
                targetUrl = targetUrl,
                outputFormat = normalizedFormat,
                waitMs = clampedWait,
                settings = settings,
                startedAt = started
            )
        }.getOrElse { err ->
            // Fallback for headless JVM/test environments without Android WebView
            val httpFallback = fetchStaticHtmlAsMarkdownFallback(targetUrl, normalizedFormat, settings, started)
            if (httpFallback.success) httpFallback
            else ObscuraFetchResult(
                success = false,
                url = targetUrl,
                error = err.message ?: "Obscura local engine unavailable."
            )
        }
        return localResult
    }

    private fun fetchPlainDataViaHttp(
        targetUrl: String,
        settings: AgentSettings,
        startedAt: Long
    ): ObscuraFetchResult? {
        return runCatching {
            val timeout = settings.timeoutSeconds.toLong().coerceIn(8L, 60L)
            val request = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", selectUserAgent(settings.obscuraStealthEnabled))
                .get()
                .build()
            OpenAiCompatibleModelProvider.executeRequestWithTlsFallback(request, timeout).use { resp ->
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("text/html")) return null
                if (!resp.isSuccessful) {
                    return ObscuraFetchResult(
                        success = false,
                        url = targetUrl,
                        error = "HTTP ${resp.code} fetching $targetUrl"
                    )
                }
                val body = resp.body?.string()?.take(18_000).orEmpty()
                ObscuraFetchResult(
                    success = true,
                    url = targetUrl,
                    title = targetUrl.substringAfterLast('/').ifBlank { targetUrl },
                    content = body,
                    engineUsed = "Obscura Direct ($contentType)",
                    elapsedMs = System.currentTimeMillis() - startedAt
                )
            }
        }.getOrNull()
    }

    private suspend fun fetchViaRemoteObscura(
        endpoint: String,
        targetUrl: String,
        outputFormat: String,
        waitMs: Long,
        settings: AgentSettings,
        startedAt: Long
    ): ObscuraFetchResult = withContext(Dispatchers.IO) {
        if (endpoint.isBlank()) {
            return@withContext ObscuraFetchResult(
                success = false,
                url = targetUrl,
                error = "Remote Obscura endpoint URL is not configured in Settings."
            )
        }
        if (!isObscuraEndpointPermitted(endpoint)) {
            return@withContext ObscuraFetchResult(
                success = false,
                url = targetUrl,
                error = "Insecure public HTTP/WS Obscura URL rejected. Use wss://, https://, or localhost/LAN."
            )
        }

        val token = getStoredToken().orEmpty()
        val trimmed = endpoint.trim().trimEnd('/')

        // If user configured an HTTP(S) REST wrapper (/fetch or /scrape), call it directly
        if (trimmed.startsWith("http", ignoreCase = true) &&
            (trimmed.endsWith("/fetch", true) || trimmed.endsWith("/scrape", true))
        ) {
            return@withContext fetchViaObscuraHttpApi(trimmed, token, targetUrl, outputFormat, settings, startedAt)
        }

        // Resolve ws:// or wss:// CDP WebSocket URL (discovering /json/version if http(s)://host:port)
        val wsUrl = resolveCdpWebSocketUrl(trimmed, token, settings)
            ?: return@withContext ObscuraFetchResult(
                success = false,
                url = targetUrl,
                error = "Could not resolve Obscura CDP WebSocket URL from '$trimmed'."
            )

        fetchViaCdpWebSocket(
            wsUrl = wsUrl,
            targetUrl = targetUrl,
            outputFormat = outputFormat,
            waitMs = waitMs,
            settings = settings,
            startedAt = startedAt
        )
    }

    private fun fetchViaObscuraHttpApi(
        apiUrl: String,
        token: String,
        targetUrl: String,
        outputFormat: String,
        settings: AgentSettings,
        startedAt: Long
    ): ObscuraFetchResult {
        val payload = buildJsonObject {
            put("url", targetUrl)
            put("format", outputFormat)
            put("stealth", settings.obscuraStealthEnabled)
            put("blockTrackers", settings.obscuraBlockTrackers)
        }
        val reqBuilder = Request.Builder()
            .url(apiUrl)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
        if (token.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $token")
        }
        return runCatching {
            val timeout = settings.timeoutSeconds.toLong().coerceIn(10L, 60L)
            OpenAiCompatibleModelProvider.executeRequestWithTlsFallback(reqBuilder.build(), timeout).use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return ObscuraFetchResult(
                        success = false,
                        url = targetUrl,
                        error = "Obscura HTTP ${resp.code}: ${raw.take(240)}"
                    )
                }
                val parsed = parseExtractionPayload(raw, targetUrl, outputFormat)
                ObscuraFetchResult(
                    success = true,
                    url = targetUrl,
                    title = parsed.first,
                    content = parsed.second,
                    engineUsed = "Obscura Remote HTTP",
                    elapsedMs = System.currentTimeMillis() - startedAt
                )
            }
        }.getOrElse { err ->
            ObscuraFetchResult(
                success = false,
                url = targetUrl,
                error = "Obscura HTTP failed: ${err.message}"
            )
        }
    }

    private fun resolveCdpWebSocketUrl(
        endpoint: String,
        token: String,
        settings: AgentSettings
    ): String? {
        if (endpoint.startsWith("ws://", true) || endpoint.startsWith("wss://", true)) {
            return appendTokenQueryIfNeeded(endpoint, token)
        }
        if (endpoint.startsWith("http://", true) || endpoint.startsWith("https://", true)) {
            val versionUrl = "$endpoint/json/version"
            val req = Request.Builder().url(versionUrl).get().apply {
                if (token.isNotBlank()) header("Authorization", "Bearer $token")
            }.build()
            val discovered = runCatching {
                OpenAiCompatibleModelProvider.executeRequestWithTlsFallback(
                    req,
                    settings.timeoutSeconds.toLong().coerceIn(5L, 20L)
                ).use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val obj = json.parseToJsonElement(resp.body?.string().orEmpty()) as? JsonObject
                    (obj?.get("webSocketDebuggerUrl") as? JsonPrimitive)?.contentOrNull
                }
            }.getOrNull()
            if (!discovered.isNullOrBlank()) return appendTokenQueryIfNeeded(discovered, token)

            val wsScheme = if (endpoint.startsWith("https://", true)) "wss://" else "ws://"
            val wsFallback = wsScheme + endpoint.substringAfter("://") + "/cdp"
            return appendTokenQueryIfNeeded(wsFallback, token)
        }
        return null
    }

    private suspend fun fetchViaCdpWebSocket(
        wsUrl: String,
        targetUrl: String,
        outputFormat: String,
        waitMs: Long,
        settings: AgentSettings,
        startedAt: Long
    ): ObscuraFetchResult {
        val timeoutSec = settings.timeoutSeconds.toLong().coerceIn(12L, 60L)
        val client = OkHttpClient.Builder()
            .connectTimeout(timeoutSec, TimeUnit.SECONDS)
            .readTimeout(timeoutSec, TimeUnit.SECONDS)
            .writeTimeout(timeoutSec, TimeUnit.SECONDS)
            .build()

        val idCounter = AtomicInteger(1)
        val pendingCalls = ConcurrentHashMap<Int, CompletableDeferred<JsonObject>>()
        val opened = CompletableDeferred<Unit>()
        val loadFired = CompletableDeferred<Unit>()
        val socketFailure = CompletableDeferred<String>()

        val wsRequest = Request.Builder().url(wsUrl).build()
        val ws = client.newWebSocket(wsRequest, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (!opened.isCompleted) opened.complete(Unit)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching {
                    val obj = json.parseToJsonElement(text) as? JsonObject ?: return
                    val msgId = (obj["id"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
                    if (msgId != null) {
                        pendingCalls.remove(msgId)?.complete(obj)
                    } else {
                        val method = (obj["method"] as? JsonPrimitive)?.contentOrNull
                        if (method == "Page.loadEventFired" || method == "Page.domContentEventFired") {
                            if (!loadFired.isCompleted) loadFired.complete(Unit)
                        }
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val msg = t.message ?: response?.message ?: "CDP WebSocket failure"
                if (!opened.isCompleted) opened.completeExceptionally(IllegalStateException(msg))
                if (!socketFailure.isCompleted) socketFailure.complete(msg)
                pendingCalls.values.forEach { it.completeExceptionally(IllegalStateException(msg)) }
                pendingCalls.clear()
            }
        })

        suspend fun sendCdp(
            method: String,
            params: JsonObject = JsonObject(emptyMap()),
            sessionId: String? = null
        ): JsonObject {
            val id = idCounter.getAndIncrement()
            val deferred = CompletableDeferred<JsonObject>()
            pendingCalls[id] = deferred
            val msg = buildJsonObject {
                put("id", id)
                put("method", method)
                put("params", params)
                if (!sessionId.isNullOrBlank()) put("sessionId", sessionId)
            }
            if (!ws.send(msg.toString())) {
                pendingCalls.remove(id)
                error("Failed sending CDP command $method")
            }
            return withTimeoutOrNull(timeoutSec * 1000L) { deferred.await() }
                ?: error("Timed out waiting for CDP $method")
        }

        var targetId: String? = null
        return try {
            withTimeoutOrNull(12_000L) { opened.await() }
                ?: return ObscuraFetchResult(
                    success = false,
                    url = targetUrl,
                    error = "Timed out connecting to Obscura CDP endpoint."
                )

            val createResp = sendCdp(
                "Target.createTarget",
                buildJsonObject { put("url", "about:blank") }
            )
            targetId = (createResp["result"] as? JsonObject)
                ?.get("targetId")?.jsonPrimitive?.contentOrNull
                ?: return ObscuraFetchResult(
                    success = false,
                    url = targetUrl,
                    error = "Obscura CDP did not return targetId."
                )

            val attachResp = sendCdp(
                "Target.attachToTarget",
                buildJsonObject {
                    put("targetId", targetId)
                    put("flatten", true)
                }
            )
            val sessionId = (attachResp["result"] as? JsonObject)
                ?.get("sessionId")?.jsonPrimitive?.contentOrNull
                ?: return ObscuraFetchResult(
                    success = false,
                    url = targetUrl,
                    error = "Obscura CDP failed to attach session."
                )

            sendCdp("Page.enable", sessionId = sessionId)
            if (settings.obscuraStealthEnabled) {
                sendCdp(
                    "Page.addScriptToEvaluateOnNewDocument",
                    buildJsonObject { put("source", OBSCURA_STEALTH_JS) },
                    sessionId = sessionId
                )
            }
            sendCdp(
                "Page.navigate",
                buildJsonObject { put("url", targetUrl) },
                sessionId = sessionId
            )

            withTimeoutOrNull((timeoutSec * 700L).coerceIn(5_000L, 25_000L)) {
                loadFired.await()
            }
            if (waitMs > 0L) delay(waitMs)

            val evalResp = sendCdp(
                "Runtime.evaluate",
                buildJsonObject {
                    put("expression", buildObscuraExtractScript(outputFormat))
                    put("returnByValue", true)
                },
                sessionId = sessionId
            )
            val rawValue = (evalResp["result"] as? JsonObject)
                ?.get("result")?.let { it as? JsonObject }
                ?.get("value")?.jsonPrimitive?.contentOrNull
                .orEmpty()

            val parsed = parseExtractionPayload(rawValue, targetUrl, outputFormat)
            ObscuraFetchResult(
                success = parsed.second.isNotBlank(),
                url = targetUrl,
                title = parsed.first,
                content = parsed.second.ifBlank { "(Page rendered empty content)" },
                engineUsed = "Obscura Remote CDP",
                elapsedMs = System.currentTimeMillis() - startedAt
            )
        } catch (t: Throwable) {
            ObscuraFetchResult(
                success = false,
                url = targetUrl,
                error = "Obscura CDP error: ${t.message ?: "Connection failed"}"
            )
        } finally {
            if (!targetId.isNullOrBlank()) {
                runCatching {
                    val closeMsg = buildJsonObject {
                        put("id", idCounter.getAndIncrement())
                        put("method", "Target.closeTarget")
                        putJsonObject("params") { put("targetId", targetId) }
                    }
                    ws.send(closeMsg.toString())
                }
            }
            runCatching { ws.close(1000, "Done") }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun fetchViaLocalStealthWebView(
        targetUrl: String,
        outputFormat: String,
        waitMs: Long,
        settings: AgentSettings,
        startedAt: Long
    ): ObscuraFetchResult {
        val pageLoaded = CompletableDeferred<Result<Unit>>()
        val blockedTrackers = AtomicInteger(0)

        val webView = withContext(Dispatchers.Main) {
            runCatching {
                CookieManager.getInstance().removeAllCookies(null)
            }
            WebView(context.applicationContext).apply {
                this.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    @Suppress("DEPRECATION")
                    databaseEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    loadsImagesAutomatically = false
                    blockNetworkImage = true
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    userAgentString = selectUserAgent(settings.obscuraStealthEnabled)
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val nextUrl = request?.url?.toString().orEmpty()
                        if (nextUrl.isBlank()) return true
                        val check = permissionManager.isUrlPermitted(nextUrl, settings)
                        if (check.isFailure) {
                            if (!pageLoaded.isCompleted) {
                                pageLoaded.complete(
                                    Result.failure(
                                        SecurityException(
                                            check.exceptionOrNull()?.message ?: "Redirect URL blocked."
                                        )
                                    )
                                )
                            }
                            return true
                        }
                        return false
                    }

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val reqHost = request?.url?.host?.lowercase() ?: return null
                        if (settings.obscuraBlockTrackers && isTrackerHost(reqHost)) {
                            blockedTrackers.incrementAndGet()
                            return WebResourceResponse(
                                "text/plain",
                                "utf-8",
                                ByteArrayInputStream(ByteArray(0))
                            )
                        }
                        return null
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                        if (settings.obscuraStealthEnabled) {
                            view?.evaluateJavascript(OBSCURA_STEALTH_JS, null)
                        }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (settings.obscuraStealthEnabled) {
                            view?.evaluateJavascript(OBSCURA_STEALTH_JS, null)
                        }
                        if (!pageLoaded.isCompleted) {
                            pageLoaded.complete(Result.success(Unit))
                        }
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: android.webkit.WebResourceError?
                    ) {
                        if (request?.isForMainFrame == true && !pageLoaded.isCompleted) {
                            pageLoaded.complete(
                                Result.failure(
                                    IllegalStateException(
                                        error?.description?.toString() ?: "Failed to load webpage."
                                    )
                                )
                            )
                        }
                    }
                }
                loadUrl(targetUrl)
            }
        }

        return try {
            val loadTimeoutMs = (settings.timeoutSeconds.toLong().coerceIn(10L, 60L)) * 1000L
            val loadOutcome = withTimeoutOrNull(loadTimeoutMs) { pageLoaded.await() }
            if (loadOutcome == null) {
                return ObscuraFetchResult(
                    success = false,
                    url = targetUrl,
                    error = "Obscura Stealth WebView timed out loading $targetUrl."
                )
            }
            if (loadOutcome.isFailure) {
                return ObscuraFetchResult(
                    success = false,
                    url = targetUrl,
                    error = loadOutcome.exceptionOrNull()?.message ?: "Failed loading $targetUrl"
                )
            }

            // Allow React/Vue/SPA hydration to settle after onload
            delay(waitMs.coerceIn(250L, 5_000L))

            val evalDeferred = CompletableDeferred<String>()
            withContext(Dispatchers.Main) {
                webView.evaluateJavascript(buildObscuraExtractScript(outputFormat)) { raw ->
                    if (!evalDeferred.isCompleted) evalDeferred.complete(raw ?: "{}")
                }
            }
            val rawEval = withTimeoutOrNull(8_000L) { evalDeferred.await() } ?: "{}"
            val unescaped = runCatching { json.decodeFromString<String>(rawEval) }.getOrDefault(rawEval)
            val parsed = parseExtractionPayload(unescaped, targetUrl, outputFormat)
            val trackersBlocked = blockedTrackers.get()

            ObscuraFetchResult(
                success = parsed.second.isNotBlank(),
                url = targetUrl,
                title = parsed.first,
                content = parsed.second.ifBlank { "(Page rendered no extractable content)" },
                engineUsed = buildString {
                    append("Obscura Local Stealth V8")
                    if (trackersBlocked > 0) append(" ($trackersBlocked trackers blocked)")
                },
                blockedTrackersCount = trackersBlocked,
                elapsedMs = System.currentTimeMillis() - startedAt
            )
        } finally {
            withContext(Dispatchers.Main) {
                runCatching {
                    webView.stopLoading()
                    webView.loadUrl("about:blank")
                    webView.clearHistory()
                    webView.clearCache(true)
                    webView.removeAllViews()
                    webView.destroy()
                    CookieManager.getInstance().removeAllCookies(null)
                }
            }
        }
    }

    private fun fetchStaticHtmlAsMarkdownFallback(
        targetUrl: String,
        outputFormat: String,
        settings: AgentSettings,
        startedAt: Long
    ): ObscuraFetchResult {
        val req = Request.Builder()
            .url(targetUrl)
            .header("User-Agent", selectUserAgent(settings.obscuraStealthEnabled))
            .get()
            .build()
        return runCatching {
            val timeout = settings.timeoutSeconds.toLong().coerceIn(8L, 45L)
            OpenAiCompatibleModelProvider.executeRequestWithTlsFallback(req, timeout).use { resp ->
                if (!resp.isSuccessful) {
                    return ObscuraFetchResult(
                        success = false,
                        url = targetUrl,
                        error = "HTTP ${resp.code} fetching $targetUrl"
                    )
                }
                val raw = resp.body?.string()?.take(250_000).orEmpty()
                val title = Regex(
                    "<title[^>]*>(.*?)</title>",
                    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
                ).find(raw)?.groupValues?.getOrNull(1)?.let { cleanText(it) } ?: targetUrl
                val content = if (outputFormat == "html") {
                    raw.take(14_000)
                } else {
                    htmlToReadableMarkdown(raw).take(12_000)
                }
                ObscuraFetchResult(
                    success = true,
                    url = targetUrl,
                    title = title,
                    content = content,
                    engineUsed = "Obscura HTTP Fallback",
                    elapsedMs = System.currentTimeMillis() - startedAt
                )
            }
        }.getOrElse { err ->
            ObscuraFetchResult(
                success = false,
                url = targetUrl,
                error = err.message ?: "Failed to fetch webpage."
            )
        }
    }

    private fun parseExtractionPayload(
        rawJson: String,
        fallbackTitle: String,
        outputFormat: String
    ): Pair<String, String> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return fallbackTitle to ""
        return runCatching {
            val obj = json.parseToJsonElement(trimmed) as? JsonObject
            if (obj != null) {
                val title = (obj["title"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: fallbackTitle
                val content = when (outputFormat) {
                    "html" -> (obj["html"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                    "text" -> (obj["text"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                    "links" -> {
                        val linksArr = obj["links"] as? JsonArray
                        linksArr?.joinToString("\n") { el ->
                            val item = el as? JsonObject
                            val label = item?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty()
                            val href = item?.get("href")?.jsonPrimitive?.contentOrNull.orEmpty()
                            "- [$label]($href)"
                        }.orEmpty()
                    }
                    else -> (obj["markdown"] as? JsonPrimitive)?.contentOrNull
                        ?: (obj["text"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                }
                title to content.take(14_000)
            } else {
                fallbackTitle to trimmed.take(14_000)
            }
        }.getOrElse {
            fallbackTitle to trimmed.take(14_000)
        }
    }

    companion object {
        const val VAULT_KEY_OBSCURA_TOKEN = "obscura_api_token"
        const val DEFAULT_OBSCURA_CLOUD_CDP = "wss://api.obscura.sh/cdp"

        private val STEALTH_USER_AGENTS = listOf(
            "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"
        )

        private val TRACKER_DOMAINS = setOf(
            "doubleclick.net",
            "googletagmanager.com",
            "google-analytics.com",
            "analytics.google.com",
            "googlesyndication.com",
            "googleadservices.com",
            "connect.facebook.net",
            "facebook.com",
            "hotjar.com",
            "mixpanel.com",
            "segment.io",
            "segment.com",
            "amplitude.com",
            "fullstory.com",
            "clarity.ms",
            "scorecardresearch.com",
            "quantserve.com",
            "taboola.com",
            "outbrain.com",
            "adnxs.com",
            "criteo.com",
            "sentry.io"
        )

        private val OBSCURA_STEALTH_JS = """
            (function() {
              try {
                Object.defineProperty(navigator, 'webdriver', { get: () => undefined });
                if (!window.chrome) {
                  Object.defineProperty(window, 'chrome', { value: { runtime: {} }, configurable: true });
                }
                Object.defineProperty(navigator, 'languages', { get: () => ['en-US', 'en'] });
              } catch (e) {}
            })();
        """.trimIndent()

        internal fun selectUserAgent(stealthEnabled: Boolean): String {
            return if (stealthEnabled) {
                STEALTH_USER_AGENTS[(System.currentTimeMillis() % STEALTH_USER_AGENTS.size).toInt()]
            } else {
                "Mozilla/5.0 (Linux; Android 15) AgentStudio-Obscura/1.2"
            }
        }

        internal fun isTrackerHost(host: String): Boolean {
            val clean = host.lowercase().trim()
            return TRACKER_DOMAINS.any { tracker ->
                clean == tracker || clean.endsWith(".$tracker")
            }
        }

        internal fun isObscuraEndpointPermitted(rawUrl: String): Boolean {
            val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
            val scheme = uri.scheme?.lowercase() ?: return false
            val host = uri.host?.lowercase() ?: return false
            if (scheme == "wss" || scheme == "https") return true
            if (scheme == "ws" || scheme == "http") {
                return host == "localhost" ||
                    host == "127.0.0.1" ||
                    host == "10.0.2.2" ||
                    host.startsWith("192.168.") ||
                    host.endsWith(".local")
            }
            return false
        }

        internal fun appendTokenQueryIfNeeded(wsUrl: String, token: String): String {
            if (token.isBlank() || wsUrl.contains("token=", ignoreCase = true)) return wsUrl
            val sep = if ('?' in wsUrl) '&' else '?'
            return "$wsUrl${sep}token=${java.net.URLEncoder.encode(token, "UTF-8")}"
        }

        private fun looksLikePlainDataUrl(url: String): Boolean {
            val path = runCatching { URI(url).path?.lowercase().orEmpty() }.getOrDefault("")
            return path.endsWith(".json") ||
                path.endsWith(".txt") ||
                path.endsWith(".md") ||
                path.endsWith(".xml") ||
                path.endsWith(".csv") ||
                path.endsWith(".yaml") ||
                path.endsWith(".yml")
        }

        internal fun htmlToReadableMarkdown(rawHtml: String): String {
            var md = rawHtml
                .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("<noscript[\\s\\S]*?</noscript>", RegexOption.IGNORE_CASE), "\n")
            md = md.replace(Regex("<h1[^>]*>(.*?)</h1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))) {
                "\n# ${cleanText(it.groupValues[1])}\n\n"
            }
            md = md.replace(Regex("<h2[^>]*>(.*?)</h2>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))) {
                "\n## ${cleanText(it.groupValues[1])}\n\n"
            }
            md = md.replace(Regex("<h3[^>]*>(.*?)</h3>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))) {
                "\n### ${cleanText(it.groupValues[1])}\n\n"
            }
            md = md.replace(Regex("<li[^>]*>(.*?)</li>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))) {
                "- ${cleanText(it.groupValues[1])}\n"
            }
            md = md.replace(Regex("</?(p|div|section|article|br|tr)[^>]*>", RegexOption.IGNORE_CASE), "\n")
            return cleanTextPreserveNewlines(md)
        }

        private fun cleanText(input: String): String {
            return input
                .replace(Regex("<[^>]+>"), " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&nbsp;", " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        private fun cleanTextPreserveNewlines(input: String): String {
            return input
                .replace(Regex("<[^>]+>"), " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&nbsp;", " ")
                .lines()
                .map { it.replace(Regex("[ \\t]+"), " ").trim() }
                .joinToString("\n")
                .replace(Regex("\\n{3,}"), "\n\n")
                .trim()
        }

        private fun buildObscuraExtractScript(outputFormat: String): String {
            return """
                (function() {
                  try {
                    var ct = (document.contentType || '').toLowerCase();
                    if (ct.indexOf('json') >= 0 || ct.indexOf('text/plain') >= 0 || ct.indexOf('markdown') >= 0) {
                      var rawTxt = document.body ? (document.body.innerText || document.body.textContent || '') : '';
                      return JSON.stringify({
                        title: document.title || location.href,
                        markdown: rawTxt,
                        text: rawTxt,
                        links: [],
                        html: rawTxt
                      });
                    }
                    var title = document.title || location.href;
                    var clone = document.body ? document.body.cloneNode(true) : null;
                    if (!clone) {
                      return JSON.stringify({ title: title, markdown: '', text: '', links: [], html: '' });
                    }
                    var junk = clone.querySelectorAll('script, style, noscript, svg, iframe');
                    for (var i = 0; i < junk.length; i++) junk[i].remove();

                    function inlineText(node) {
                      if (!node) return '';
                      if (node.nodeType === 3) return node.nodeValue.replace(/\s+/g, ' ');
                      if (node.nodeType !== 1) return '';
                      var tag = node.tagName.toLowerCase();
                      if (tag === 'br') return '\n';
                      if (tag === 'code' && (!node.parentElement || node.parentElement.tagName.toLowerCase() !== 'pre')) {
                        return '`' + (node.textContent || '').trim() + '`';
                      }
                      if (tag === 'a') {
                        var href = node.getAttribute('href') || '';
                        var label = (node.textContent || '').replace(/\s+/g, ' ').trim();
                        if (href && /^https?:/i.test(href) && label) return '[' + label + '](' + href + ')';
                        return label;
                      }
                      var out = '';
                      for (var c = 0; c < node.childNodes.length; c++) out += inlineText(node.childNodes[c]);
                      return out;
                    }

                    function toMd(node) {
                      if (!node) return '';
                      if (node.nodeType === 3) return node.nodeValue.replace(/\s+/g, ' ');
                      if (node.nodeType !== 1) return '';
                      var tag = node.tagName.toLowerCase();
                      if (tag === 'script' || tag === 'style' || tag === 'noscript') return '';
                      if (tag === 'h1' || tag === 'h2' || tag === 'h3' || tag === 'h4') {
                        var lvl = parseInt(tag.substring(1), 10);
                        var txt = inlineText(node).trim();
                        return txt ? ('\n' + '#'.repeat(lvl) + ' ' + txt + '\n\n') : '';
                      }
                      if (tag === 'pre') {
                        var code = (node.textContent || '').trim();
                        return code ? ('\n```\n' + code + '\n```\n\n') : '';
                      }
                      if (tag === 'blockquote') {
                        var qt = inlineText(node).trim();
                        return qt ? ('\n> ' + qt.replace(/\n/g, '\n> ') + '\n\n') : '';
                      }
                      if (tag === 'li') {
                        var liTxt = inlineText(node).trim();
                        return liTxt ? ('- ' + liTxt + '\n') : '';
                      }
                      if (tag === 'ul' || tag === 'ol') {
                        var listOut = '\n';
                        for (var c = 0; c < node.children.length; c++) listOut += toMd(node.children[c]);
                        return listOut + '\n';
                      }
                      if (tag === 'table') {
                        var rows = node.querySelectorAll('tr');
                        if (!rows.length) return '';
                        var tbl = '\n';
                        for (var r = 0; r < rows.length && r < 40; r++) {
                          var cells = rows[r].querySelectorAll('th, td');
                          var line = '|';
                          for (var k = 0; k < cells.length; k++) {
                            line += ' ' + (cells[k].textContent || '').replace(/\s+/g, ' ').replace(/\|/g, '\\|').trim() + ' |';
                          }
                          tbl += line + '\n';
                          if (r === 0 && cells.length > 0) {
                            tbl += '|' + ' --- |'.repeat(cells.length) + '\n';
                          }
                        }
                        return tbl + '\n';
                      }
                      if (tag === 'p' || tag === 'article' || tag === 'section' || tag === 'div') {
                        var blockOut = '';
                        for (var c = 0; c < node.childNodes.length; c++) blockOut += toMd(node.childNodes[c]);
                        var trimmed = blockOut.trim();
                        return trimmed ? (trimmed + (tag === 'p' ? '\n\n' : '\n')) : '';
                      }
                      var rest = '';
                      for (var c = 0; c < node.childNodes.length; c++) rest += toMd(node.childNodes[c]);
                      return rest;
                    }

                    var md = toMd(clone).replace(/\n{3,}/g, '\n\n').trim();
                    var plain = (document.body.innerText || '').replace(/\n{3,}/g, '\n\n').trim();
                    var links = [];
                    var anchors = document.querySelectorAll('a[href]');
                    for (var i = 0; i < anchors.length && links.length < 40; i++) {
                      var href = anchors[i].href || '';
                      var lbl = (anchors[i].textContent || '').replace(/\s+/g, ' ').trim();
                      if (/^https?:/i.test(href) && lbl) links.push({ text: lbl.slice(0, 100), href: href });
                    }
                    return JSON.stringify({
                      title: title,
                      markdown: md || plain,
                      text: plain,
                      links: links,
                      html: '${outputFormat}' === 'html' ? (document.documentElement ? document.documentElement.outerHTML.slice(0, 14000) : '') : ''
                    });
                  } catch (e) {
                    return JSON.stringify({
                      title: document.title || location.href,
                      markdown: (document.body && document.body.innerText) || '',
                      text: (document.body && document.body.innerText) || '',
                      links: [],
                      html: ''
                    });
                  }
                })();
            """.trimIndent()
        }
    }
}
