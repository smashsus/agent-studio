package com.example.live

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import com.example.accessibility.AgentAccessibilityService
import com.example.agent.AgentProfileStore
import com.example.authentication.AuthManager
import com.example.model.ModelMessage
import com.example.model.ModelRequest
import com.example.model.ModelResponse
import com.example.model.OpenAiCompatibleModelProvider
import com.example.settings.AgentSettings
import com.example.settings.ProviderRegistryStore
import com.example.settings.SettingsStore
import com.example.tools.ToolCallRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.concurrent.atomic.AtomicLong

/**
 * Real-time "Skydive / Jarvis" controller: sees the screen, thinks fast, acts directly through
 * the accessibility bridge, and streams captions + ink annotations to the overlay service.
 * Deliberately not an agent loop: no plans, todos, subagents or approval gates.
 */
class LiveSessionManager(
    private val context: Context,
    private val authManager: AuthManager,
    private val providerRegistryStore: ProviderRegistryStore,
    private val agentProfileStore: AgentProfileStore,
    private val settingsStore: SettingsStore
) {
    private val appContext = context.applicationContext
    private val apiProvider = OpenAiCompatibleModelProvider(authManager)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val markIds = AtomicLong(1L)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val _state = MutableStateFlow(
        LiveUiState(
            voiceEnabled = prefs.getBoolean(KEY_VOICE, true),
            watchEnabled = prefs.getBoolean(KEY_WATCH, true),
            speakReplies = prefs.getBoolean(KEY_SPEAK, true)
        )
    )
    val state: StateFlow<LiveUiState> = _state.asStateFlow()

    private val _inkCommands = MutableSharedFlow<InkCommand>(extraBufferCapacity = 64)
    val inkCommands: SharedFlow<InkCommand> = _inkCommands.asSharedFlow()

    private val _speakRequests = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val speakRequests: SharedFlow<String> = _speakRequests.asSharedFlow()

    private val history = mutableListOf<ModelMessage>()
    private var turnJob: Job? = null
    private var watchJob: Job? = null
    private var lastCaptureError: String? = null

    private data class ResolvedLiveModel(
        val modelId: String,
        val baseUrl: String,
        val apiKey: String?,
        val providerId: String,
        val providerName: String,
        val settings: AgentSettings
    )

    private data class LiveToolOutcome(
        val ok: Boolean,
        val output: String,
        val changedScreen: Boolean
    )

    fun startSession(): Boolean {
        if (_state.value.active) return true
        scope.launch {
            val settings = runCatching { settingsStore.settings.first() }.getOrNull()
            if (settings?.accessibilityUserConsent != true) {
                _state.update {
                    it.copy(
                        active = false,
                        status = LiveStatus.ERROR,
                        error = "Enable \"On-Demand Screen Interaction\" consent in Agent Studio Settings before starting Live."
                    )
                }
                return@launch
            }
            if (!AgentAccessibilityService.isBridgeConnected(appContext)) {
                _state.update {
                    it.copy(
                        active = false,
                        status = LiveStatus.ERROR,
                        error = "Enable Agent Studio in Android Accessibility Settings before starting Live."
                    )
                }
                return@launch
            }
            val resolved = resolveModel()
            if (resolved == null) {
                _state.update {
                    it.copy(
                        active = false,
                        status = LiveStatus.ERROR,
                        error = NO_PROVIDER_ERROR
                    )
                }
                return@launch
            }
            history.clear()
            _inkCommands.tryEmit(InkCommand.Clear)
            _state.update {
                it.copy(
                    active = true,
                    status = LiveStatus.LISTENING,
                    caption = "Live. Say or type what you want.",
                    userText = "",
                    modelLabel = "${resolved.providerName} · ${resolved.modelId}",
                    error = null
                )
            }
            watchJob?.cancel()
            watchJob = scope.launch { watchLoop() }
        }
        return true
    }

    fun stopSession() {
        apiProvider.cancelActiveRequest()
        turnJob?.cancel()
        turnJob = null
        watchJob?.cancel()
        watchJob = null
        history.clear()
        _inkCommands.tryEmit(InkCommand.Clear)
        _state.update {
            it.copy(active = false, status = LiveStatus.IDLE, userText = "", error = null)
        }
    }

    fun sendCommand(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || !_state.value.active) return
        turnJob?.cancel()
        apiProvider.cancelActiveRequest()
        _state.update { it.copy(userText = clean, error = null) }
        turnJob = scope.launch {
            runCommandTurn(clean)
        }
    }

    fun updatePartialTranscript(text: String) {
        if (!_state.value.active) return
        _state.update { it.copy(userText = text.take(160)) }
    }

    fun setVoiceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VOICE, enabled).apply()
        _state.update { it.copy(voiceEnabled = enabled) }
    }

    fun setWatchEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WATCH, enabled).apply()
        _state.update { it.copy(watchEnabled = enabled) }
    }

    fun setSpeakReplies(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SPEAK, enabled).apply()
        _state.update { it.copy(speakReplies = enabled) }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    private suspend fun resolveModel(): ResolvedLiveModel? {
        val baseSettings = runCatching { settingsStore.settings.first() }.getOrDefault(AgentSettings())
        val agent = agentProfileStore.getActiveAgent()
        val providers = providerRegistryStore.providers.value
        val activeProvId = providerRegistryStore.activeProviderId.value
        val target = providers.firstOrNull { it.id == agent.preferredProviderId }
            ?: providers.firstOrNull { it.id == activeProvId }
            ?: providers.firstOrNull()
        val modelId = agent.preferredModelId.ifBlank {
            target?.selectedModelId.orEmpty()
        }.ifBlank { baseSettings.modelId }
        val baseUrl = target?.baseUrl?.takeIf { it.isNotBlank() } ?: baseSettings.customBaseUrl
        val apiKey = target?.id?.let { providerRegistryStore.getProviderKey(it) }
        val providerName = target?.name ?: ProviderRegistryStore.deriveProviderName(baseUrl)
        if (modelId.isBlank() || baseUrl.isBlank()) {
            return null
        }
        return ResolvedLiveModel(
            modelId = modelId,
            baseUrl = baseUrl,
            apiKey = apiKey,
            providerId = target?.id ?: "default",
            providerName = providerName,
            settings = baseSettings
        )
    }

    private suspend fun captureSnapshot(includeImage: Boolean): ScreenSnapshot? {
        val bundle = withContext(Dispatchers.IO) {
            AgentAccessibilityService.captureSnapshot(appContext, includeImage)
        }
        if (bundle == null) {
            lastCaptureError = "Screen snapshot unavailable (accessibility service disconnected)."
            return null
        }
        val err = bundle.getString(AgentAccessibilityService.KEY_ERROR)
        if (!err.isNullOrBlank()) {
            lastCaptureError = err
            return null
        }
        val metrics = appContext.resources.displayMetrics
        return ScreenSnapshot(
            summary = bundle.getString(AgentAccessibilityService.KEY_SUMMARY).orEmpty(),
            packageName = bundle.getString(AgentAccessibilityService.KEY_PACKAGE).orEmpty(),
            width = bundle.getInt(AgentAccessibilityService.KEY_WIDTH, metrics.widthPixels).takeIf { it > 0 } ?: metrics.widthPixels,
            height = bundle.getInt(AgentAccessibilityService.KEY_HEIGHT, metrics.heightPixels).takeIf { it > 0 } ?: metrics.heightPixels,
            changed = bundle.getBoolean(AgentAccessibilityService.KEY_CHANGED, false),
            screenshot = bundle.getByteArray(AgentAccessibilityService.KEY_SCREENSHOT),
            timestamp = bundle.getLong(AgentAccessibilityService.KEY_TIMESTAMP, System.currentTimeMillis())
        )
    }

    private suspend fun callModel(
        resolved: ResolvedLiveModel,
        systemPrompt: String,
        messages: List<ModelMessage>,
        toolsSchema: JsonArray,
        includeTools: Boolean,
        step: Int
    ): ModelResponse {
        val request = ModelRequest(
            systemPrompt = systemPrompt,
            messages = messages,
            toolsSchemaJson = if (includeTools) toolsSchema else buildJsonArray { },
            toolCatalogText = if (includeTools) LIVE_TOOL_CATALOG else "",
            settings = resolved.settings.copy(
                modelId = resolved.modelId,
                customBaseUrl = resolved.baseUrl,
                timeoutSeconds = resolved.settings.timeoutSeconds.coerceIn(10, 45)
            ),
            stepIndex = step,
            isFirstTurn = step == 0,
            providerId = resolved.providerId,
            providerName = resolved.providerName,
            providerBaseUrlOverride = resolved.baseUrl,
            providerApiKeyOverride = resolved.apiKey
        )
        return apiProvider.generateNextStep(request)
    }

    private suspend fun runCommandTurn(text: String) {
        try {
            val settings = settingsStore.settings.first()
            if (!settings.accessibilityUserConsent) {
                _state.update {
                    it.copy(status = LiveStatus.ERROR, error = "Screen consent was disabled. Live stopped.")
                }
                return
            }
            if (_state.value.modelLabel.isBlank()) {
                val resolvedLabel = resolveModel()
                if (resolvedLabel != null) {
                    _state.update { it.copy(modelLabel = "${resolvedLabel.providerName} · ${resolvedLabel.modelId}") }
                }
            }
            val resolved = resolveModel()
            if (resolved == null) {
                _state.update {
                    it.copy(status = LiveStatus.ERROR, error = NO_PROVIDER_ERROR, caption = NO_PROVIDER_ERROR)
                }
                return
            }
            _state.update { it.copy(status = LiveStatus.THINKING, error = null) }

            // Only send a screenshot to models that advertise image/vision input; text-only
            // endpoints (most OpenCode Zen free models) would reject image parts with HTTP 400.
            val snapshot = captureSnapshot(includeImage = supportsVision(resolved.modelId))
            if (snapshot == null) {
                _state.update {
                    it.copy(
                        status = LiveStatus.ERROR,
                        error = lastCaptureError ?: "Could not read the screen.",
                        caption = "Could not read the screen."
                    )
                }
                return
            }
            val imageUrl = snapshot.screenshot?.let {
                "data:image/jpeg;base64," + Base64.encodeToString(it, Base64.NO_WRAP)
            }
            val firstContent = buildString {
                append("[Screen: ${snapshot.packageName.ifBlank { "unknown" }} ${snapshot.width}x${snapshot.height}]\n")
                append(snapshot.summary.take(6000))
                append("\n\nUser: ")
                append(text)
            }
            val messages = mutableListOf<ModelMessage>()
            messages.addAll(history)
            messages.add(
                ModelMessage(
                    role = "user",
                    content = firstContent,
                    imageDataUrls = listOfNotNull(imageUrl)
                )
            )

            val toolsSchema = buildLiveToolsSchema()
            var step = 0
            var finalText: String? = null
            while (step < MAX_LIVE_STEPS) {
                if (!_state.value.active) return
                _state.update { it.copy(status = LiveStatus.THINKING, error = null) }
                val response = callModel(resolved, LIVE_SYSTEM_PROMPT, messages, toolsSchema, true, step)
                when (response) {
                    is ModelResponse.TextResponse -> {
                        finalText = response.content.trim().ifBlank {
                            response.reasoningSummary?.trim().orEmpty()
                        }
                        break
                    }
                    is ModelResponse.ToolCallsResponse -> {
                        val thought = response.assistantThought?.trim().orEmpty()
                        if (thought.isNotEmpty()) {
                            _state.update { it.copy(caption = thought) }
                        }
                        val calls = response.calls
                        if (calls.isEmpty()) {
                            finalText = thought.ifBlank { "Done." }
                            break
                        }
                        messages.add(ModelMessage(role = "assistant", content = thought, toolCalls = calls))
                        _state.update { it.copy(status = LiveStatus.ACTING) }
                        val outcomes = mutableListOf<LiveToolOutcome>()
                        var needsRefresh = false
                        for (call in calls) {
                            val outcome = executeLiveTool(call, snapshot)
                            outcomes.add(outcome)
                            if (outcome.changedScreen) needsRefresh = true
                        }
                        if (needsRefresh) delay(220)
                        val updated = if (needsRefresh) captureSnapshot(includeImage = false) else null
                        val screenBlock = if (updated != null) {
                            "[Screen now: ${updated.packageName.ifBlank { "unknown" }}]\n${updated.summary.take(6000)}"
                        } else {
                            ""
                        }
                        calls.forEachIndexed { index, call ->
                            val outcome = outcomes.getOrNull(index)
                            val base = "${call.toolName}: ${outcome?.output ?: "ok"}"
                            val content = if (index == calls.lastIndex && screenBlock.isNotBlank()) {
                                "$base\n\n$screenBlock"
                            } else {
                                base
                            }
                            messages.add(
                                ModelMessage(
                                    role = "tool",
                                    content = content,
                                    toolCallId = call.id,
                                    toolName = call.toolName
                                )
                            )
                        }
                        step++
                    }
                    is ModelResponse.ErrorResponse -> {
                        if (response.retryable && step < MAX_LIVE_STEPS - 1) {
                            delay(350)
                            step++
                            continue
                        }
                        _state.update {
                            it.copy(
                                status = LiveStatus.ERROR,
                                error = response.message,
                                caption = "Error: ${response.message}"
                            )
                        }
                        return
                    }
                    is ModelResponse.AwaitingWebBridge -> {
                        _state.update {
                            it.copy(
                                status = LiveStatus.ERROR,
                                error = "Live needs an API endpoint provider (OpenCode Zen free models work). Web Session mode is not supported.",
                                caption = "Configure an API provider first."
                            )
                        }
                        return
                    }
                }
            }
            if (!_state.value.active) return
            val reply = finalText?.takeIf { it.isNotBlank() } ?: "Done."
            _state.update { it.copy(status = LiveStatus.LISTENING, caption = reply, error = null) }
            history.add(ModelMessage(role = "user", content = text))
            history.add(ModelMessage(role = "assistant", content = reply))
            trimHistory()
            if (_state.value.speakReplies) _speakRequests.tryEmit(reply)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (_state.value.active) {
                _state.update {
                    it.copy(
                        status = LiveStatus.ERROR,
                        error = e.message ?: "Live turn failed",
                        caption = "Error: ${e.message ?: "Live turn failed"}"
                    )
                }
            }
        }
    }

    private suspend fun watchLoop() {
        var lastWatchAt = 0L
        while (currentCoroutineContext().isActive && _state.value.active) {
            delay(WATCH_POLL_MS)
            val st = _state.value
            if (!st.active || !st.watchEnabled) continue
            if (turnJob?.isActive == true) continue
            if (System.currentTimeMillis() - lastWatchAt < MIN_WATCH_INTERVAL_MS) continue
            if (!hasInteractionConsent()) continue
            val snap = captureSnapshot(includeImage = false) ?: continue
            if (!snap.changed) continue
            if (turnJob?.isActive == true) continue
            if (snap.summary.isBlank() || snap.summary.startsWith("No readable")) continue
            lastWatchAt = System.currentTimeMillis()
            turnJob = scope.launch { runWatchTurn(snap) }
        }
    }

    private suspend fun hasInteractionConsent(): Boolean =
        runCatching { settingsStore.settings.first().accessibilityUserConsent }.getOrDefault(false)

    private suspend fun runWatchTurn(snap: ScreenSnapshot) {
        try {
            val resolved = resolveModel() ?: return
            val prompt = buildString {
                append("[Screen changed: ${snap.packageName.ifBlank { "unknown" }}]\n")
                append(snap.summary.take(5000))
                append("\n\nYou are watching the user's screen in real time. If the user would benefit from a brief proactive hint, correction, or answer right now, reply in ONE short sentence. Otherwise reply exactly: NOTHING")
            }
            val messages = mutableListOf<ModelMessage>()
            messages.addAll(history.takeLast(6))
            messages.add(ModelMessage(role = "user", content = prompt))
            _state.update { it.copy(status = LiveStatus.THINKING) }
            val response = callModel(
                resolved = resolved,
                systemPrompt = WATCH_SYSTEM_PROMPT,
                messages = messages,
                toolsSchema = buildJsonArray { },
                includeTools = false,
                step = 0
            )
            if (!_state.value.active) return
            if (response is ModelResponse.TextResponse) {
                val text = response.content.trim()
                if (text.isNotEmpty() && !isNothingReply(text)) {
                    _state.update { it.copy(status = LiveStatus.LISTENING, caption = text, error = null) }
                    history.add(ModelMessage(role = "user", content = "[screen update: ${snap.packageName.ifBlank { "unknown" }}]"))
                    history.add(ModelMessage(role = "assistant", content = text))
                    trimHistory()
                    if (_state.value.speakReplies) _speakRequests.tryEmit(text)
                } else {
                    _state.update { it.copy(status = LiveStatus.LISTENING) }
                }
            } else {
                _state.update { it.copy(status = LiveStatus.LISTENING) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (_state.value.active) _state.update { it.copy(status = LiveStatus.LISTENING) }
        }
    }

    private fun isNothingReply(text: String): Boolean {
        val cleaned = text.trim().trim('"', '\'', '.', '!', '*', '(', ')', '[', ']').trim().uppercase()
        return cleaned == "NOTHING" || cleaned == "NONE" || cleaned == "NO" || cleaned.startsWith("NOTHING ")
    }

    private fun supportsVision(modelId: String): Boolean {
        val id = modelId.lowercase()
        return VISION_HINTS.any { id.contains(it) }
    }

    private fun trimHistory() {
        while (history.size > MAX_HISTORY_MESSAGES) {
            history.removeAt(0)
        }
    }

    private suspend fun executeLiveTool(call: ToolCallRequest, snapshot: ScreenSnapshot): LiveToolOutcome {
        val args: JsonObject = runCatching {
            val raw = call.argumentsJson.trim()
            if (raw.isEmpty()) JsonObject(emptyMap()) else json.parseToJsonElement(raw) as JsonObject
        }.getOrElse { JsonObject(emptyMap()) }

        fun str(name: String): String = args[name]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        fun flt(name: String, fallback: Float): Float = args[name]?.jsonPrimitive?.floatOrNull ?: fallback
        fun bool(name: String): Boolean = args[name]?.jsonPrimitive?.booleanOrNull ?: false
        fun int(name: String, fallback: Int): Int = args[name]?.jsonPrimitive?.intOrNull ?: fallback

        suspend fun bridge(action: String, targetText: String? = null, extras: Bundle? = null): Triple<Boolean, String, String?> =
            withContext(Dispatchers.IO) {
                AgentAccessibilityService.executeRemoteAction(appContext, action, targetText, extras)
            }

        fun px(normalized: Float, size: Int): Float {
            // Accept normalized 0..1 coordinates; be forgiving if a model sends raw pixels.
            val value = if (normalized > 1.5f) normalized else normalized * size
            return value.coerceIn(0f, size.toFloat())
        }

        return when (call.toolName) {
            "tap" -> {
                val x = px(flt("x", 0.5f), snapshot.width)
                val y = px(flt("y", 0.5f), snapshot.height)
                val (ok, out, err) = bridge(
                    "tap",
                    extras = Bundle().apply {
                        putFloat(AgentAccessibilityService.KEY_X, x)
                        putFloat(AgentAccessibilityService.KEY_Y, y)
                    }
                )
                LiveToolOutcome(ok, if (ok) out else (err ?: "tap failed"), ok)
            }
            "long_press" -> {
                val x = px(flt("x", 0.5f), snapshot.width)
                val y = px(flt("y", 0.5f), snapshot.height)
                val (ok, out, err) = bridge(
                    "long_press",
                    extras = Bundle().apply {
                        putFloat(AgentAccessibilityService.KEY_X, x)
                        putFloat(AgentAccessibilityService.KEY_Y, y)
                    }
                )
                LiveToolOutcome(ok, if (ok) out else (err ?: "long_press failed"), ok)
            }
            "tap_text" -> {
                val target = str("target_text").ifBlank { str("text") }
                if (target.isBlank()) {
                    LiveToolOutcome(false, "Missing target_text for tap_text.", false)
                } else {
                    val (ok, out, err) = bridge("click_text", target)
                    LiveToolOutcome(ok, if (ok) out else (err ?: "tap_text failed"), ok)
                }
            }
            "type_text" -> {
                val value = str("text")
                if (value.isEmpty()) {
                    LiveToolOutcome(false, "Missing text for type_text.", false)
                } else {
                    val (ok, out, err) = bridge(
                        "type_text",
                        extras = Bundle().apply {
                            putString(AgentAccessibilityService.KEY_TEXT, value)
                            putBoolean(AgentAccessibilityService.KEY_APPEND, bool("append"))
                            putBoolean(AgentAccessibilityService.KEY_SUBMIT, bool("submit"))
                        }
                    )
                    LiveToolOutcome(ok, if (ok) out else (err ?: "type_text failed"), ok)
                }
            }
            "scroll" -> {
                val backward = str("direction").equals("backward", true) || str("direction").equals("up", true)
                val (ok, out, err) = bridge(if (backward) "scroll_backward" else "scroll_forward")
                LiveToolOutcome(ok, if (ok) out else (err ?: "scroll failed"), ok)
            }
            "press_key" -> {
                val key = str("key").ifBlank { str("target_text") }
                if (key.isBlank()) {
                    LiveToolOutcome(false, "Missing key for press_key.", false)
                } else {
                    val (ok, out, err) = bridge(
                        "press_key",
                        extras = Bundle().apply { putString(AgentAccessibilityService.KEY_KEY, key) }
                    )
                    LiveToolOutcome(ok, if (ok) out else (err ?: "press_key failed"), ok)
                }
            }
            "open_app" -> {
                val query = str("app_query").ifBlank { str("app") }
                if (query.isBlank()) {
                    LiveToolOutcome(false, "Missing app_query.", false)
                } else {
                    val (ok, msg) = withContext(Dispatchers.Main) { launchApp(query) }
                    LiveToolOutcome(ok, msg, ok)
                }
            }
            "open_url" -> {
                val url = str("url")
                if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) {
                    LiveToolOutcome(false, "Only https/http URLs are allowed.", false)
                } else {
                    val ok = runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        appContext.startActivity(intent)
                    }.isSuccess
                    LiveToolOutcome(ok, if (ok) "Opened $url" else "Failed to open $url", ok)
                }
            }
            "draw_annotation" -> {
                val kind = when (str("kind").lowercase()) {
                    "circle", "oval" -> InkKind.CIRCLE
                    "arrow" -> InkKind.ARROW
                    "label", "text" -> InkKind.LABEL
                    "tap", "ripple" -> InkKind.TAP
                    else -> InkKind.BOX
                }
                val x1 = flt("x1", 0.5f).coerceIn(0f, 1f)
                val y1 = flt("y1", 0.5f).coerceIn(0f, 1f)
                val x2 = flt("x2", x1).coerceIn(0f, 1f)
                val y2 = flt("y2", y1).coerceIn(0f, 1f)
                val mark = InkMark(
                    id = markIds.getAndIncrement(),
                    kind = kind,
                    x1 = x1,
                    y1 = y1,
                    x2 = x2,
                    y2 = y2,
                    label = str("label").take(80)
                )
                _inkCommands.tryEmit(InkCommand.Add(mark))
                LiveToolOutcome(true, "Drew $kind annotation on screen.", false)
            }
            "clear_annotations" -> {
                _inkCommands.tryEmit(InkCommand.Clear)
                LiveToolOutcome(true, "Cleared annotations.", false)
            }
            "wait" -> {
                val ms = int("ms", 300).coerceIn(50, 2000)
                delay(ms.toLong())
                LiveToolOutcome(true, "Waited ${ms}ms.", false)
            }
            else -> LiveToolOutcome(false, "Unknown tool '${call.toolName}'.", false)
        }
    }

    private suspend fun launchApp(query: String): Pair<Boolean, String> {
        val pm = appContext.packageManager
        val direct = pm.getLaunchIntentForPackage(query)
        if (direct != null) {
            direct.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = runCatching { appContext.startActivity(direct) }.isSuccess
            return ok to if (ok) "Launched package $query" else "Failed to launch $query"
        }
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val apps = pm.queryIntentActivities(launcher, 0)
        val match = apps.firstOrNull { info ->
            val label = info.loadLabel(pm).toString()
            label.contains(query, ignoreCase = true) ||
                info.activityInfo.packageName.contains(query, ignoreCase = true)
        }
        if (match != null) {
            val pkg = match.activityInfo.packageName
            val launch = pm.getLaunchIntentForPackage(pkg)?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            if (launch != null) {
                val ok = runCatching { appContext.startActivity(launch) }.isSuccess
                return ok to if (ok) "Launched '${match.loadLabel(pm)}' ($pkg)" else "Failed to launch $pkg"
            }
        }
        return false to "No launchable app matching '$query'."
    }

    private fun buildLiveToolsSchema(): JsonArray = buildJsonArray {
        fun addTool(name: String, description: String, props: JsonObject, required: List<String>) {
            add(buildJsonObject {
                put("type", "function")
                put("function", buildJsonObject {
                    put("name", name)
                    put("description", description)
                    put("parameters", buildJsonObject {
                        put("type", "object")
                        put("properties", props)
                        put("required", buildJsonArray { required.forEach { add(JsonPrimitive(it)) } })
                    })
                })
            })
        }
        fun strProp(desc: String) = buildJsonObject {
            put("type", "string")
            put("description", desc)
        }
        fun numProp(desc: String) = buildJsonObject {
            put("type", "number")
            put("description", desc)
        }
        fun boolProp(desc: String) = buildJsonObject {
            put("type", "boolean")
            put("description", desc)
        }

        addTool(
            "tap",
            "Tap the screen at normalized coordinates (0..1). Prefer tap_text when a visible label exists; use tap for icons, images and WebView content.",
            buildJsonObject {
                put("x", numProp("Horizontal position 0 (left) to 1 (right)"))
                put("y", numProp("Vertical position 0 (top) to 1 (bottom)"))
            },
            listOf("x", "y")
        )
        addTool(
            "long_press",
            "Long-press the screen at normalized coordinates (0..1).",
            buildJsonObject {
                put("x", numProp("Horizontal position 0..1"))
                put("y", numProp("Vertical position 0..1"))
            },
            listOf("x", "y")
        )
        addTool(
            "tap_text",
            "Tap a visible non-password element by its exact text or content description.",
            buildJsonObject { put("target_text", strProp("Visible text or description to tap")) },
            listOf("target_text")
        )
        addTool(
            "type_text",
            "Type into the focused field (password fields are blocked). Set submit=true to press the keyboard action afterwards.",
            buildJsonObject {
                put("text", strProp("Text to type"))
                put("append", boolProp("Append to existing text instead of replacing"))
                put("submit", boolProp("Press enter/send after typing"))
            },
            listOf("text")
        )
        addTool(
            "scroll",
            "Scroll the current screen forward (down) or backward (up).",
            buildJsonObject {
                put("direction", buildJsonObject {
                    put("type", "string")
                    put("enum", buildJsonArray { add(JsonPrimitive("forward")); add(JsonPrimitive("backward")) })
                    put("description", "forward = down/next, backward = up/previous")
                })
            },
            emptyList()
        )
        addTool(
            "press_key",
            "Press a system/navigation key: back, home, recents, notifications, enter.",
            buildJsonObject { put("key", strProp("Key name")) },
            listOf("key")
        )
        addTool(
            "open_app",
            "Launch an installed app by package name or display name.",
            buildJsonObject { put("app_query", strProp("App name or package")) },
            listOf("app_query")
        )
        addTool(
            "open_url",
            "Open an http/https URL in the browser.",
            buildJsonObject { put("url", strProp("URL to open")) },
            listOf("url")
        )
        addTool(
            "draw_annotation",
            "Draw a click-through neon ink hint over the user's screen (Jarvis-style): box, circle, arrow, label or tap ripple. Coordinates are normalized 0..1.",
            buildJsonObject {
                put("kind", buildJsonObject {
                    put("type", "string")
                    put("enum", buildJsonArray {
                        listOf("box", "circle", "arrow", "label", "tap").forEach { add(JsonPrimitive(it)) }
                    })
                    put("description", "Annotation shape")
                })
                put("x1", numProp("Start/center X 0..1"))
                put("y1", numProp("Start/center Y 0..1"))
                put("x2", numProp("End/corner X 0..1 (for box/circle/arrow)"))
                put("y2", numProp("End/corner Y 0..1 (for box/circle/arrow)"))
                put("label", strProp("Short label text (optional)"))
            },
            listOf("kind", "x1", "y1")
        )
        addTool(
            "clear_annotations",
            "Remove all annotations from the user's screen.",
            buildJsonObject { },
            emptyList()
        )
        addTool(
            "wait",
            "Wait briefly for the UI to settle (50-2000 ms). Usually not needed; the screen refreshes automatically after actions.",
            buildJsonObject { put("ms", numProp("Milliseconds to wait")) },
            emptyList()
        )
    }

    companion object {
        private const val PREFS_NAME = "agent_studio_live"
        private const val KEY_VOICE = "voice_enabled"
        private const val KEY_WATCH = "watch_enabled"
        private const val KEY_SPEAK = "speak_replies"
        private const val MAX_LIVE_STEPS = 6
        private const val MAX_HISTORY_MESSAGES = 12
        private const val WATCH_POLL_MS = 1400L
        private const val NO_PROVIDER_ERROR =
            "Connect a model provider (OpenCode Zen free models work) in AI Providers first."
        private val VISION_HINTS = listOf("vl", "vision", "omni", "gpt-4o", "gpt-4.1", "gemini", "claude", "multimodal", "pixtral", "llava", "qvq")
        private const val MIN_WATCH_INTERVAL_MS = 1100L

        const val LIVE_SYSTEM_PROMPT =
            "You are Agent Studio Live, a real-time phone copilot (Skydive/Jarvis style). " +
                "You see the current phone screen as accessibility text plus an optional screenshot and can act on it immediately with tools. " +
                "Be fast and concise: reply in at most 1-2 short sentences. Do not ask for confirmation before acting; call tools directly. " +
                "Batch multiple tool calls in one turn when possible. Coordinates are normalized 0..1 relative to the screen. " +
                "Prefer tap_text for visible labels; use tap(x,y) for icons, images and WebView content. Password fields are blocked. " +
                "After tool calls the updated screen is provided automatically; keep going until the task is done, then give a short final reply."

        private const val WATCH_SYSTEM_PROMPT =
            "You are Agent Studio Live watching the phone screen in real time (Skydive/Jarvis style). " +
                "Only speak up when you can offer a genuinely useful brief hint, correction, answer or warning about what is on screen. " +
                "Reply in ONE short sentence, or reply exactly NOTHING if nothing is worth saying."

        const val LIVE_TOOL_CATALOG =
            "tap(x,y), long_press(x,y), tap_text(target_text), type_text(text,append,submit), " +
                "scroll(direction), press_key(key), open_app(app_query), open_url(url), " +
                "draw_annotation(kind,x1,y1,x2,y2,label), clear_annotations(), wait(ms)"
    }
}
