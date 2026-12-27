package com.example.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.agentSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "deepseek_agent_settings"
)

enum class AutonomyLevel(val label: String, val description: String) {
    AUTONOMOUS(
        "Autonomous",
        "Executes all permitted tools in multi-step loops without pausing."
    ),
    BALANCED(
        "Balanced",
        "Auto-runs safe read/search tools; requests approval for file writes, Intents, or UI automation."
    ),
    STRICT(
        "Strict",
        "Requires explicit human approval before every tool execution step."
    )
}

enum class ObscuraMode(val label: String, val description: String) {
    AUTO(
        "Auto (Remote -> Local Stealth)",
        "Uses Remote Obscura CDP/HTTP when configured, otherwise runs the on-device Obscura Stealth V8 engine."
    ),
    LOCAL_STEALTH(
        "On-Device Stealth V8",
        "Renders JS locally in an isolated headless WebView with tracker blocking, anti-bot masking, and DOM-to-Markdown."
    ),
    REMOTE_CDP(
        "Remote Obscura CDP",
        "Connects to Obscura Cloud (wss://api.obscura.sh/cdp) or your self-hosted Obscura instance."
    )
}

data class AgentSettings(
    val autonomyLevel: AutonomyLevel = AutonomyLevel.AUTONOMOUS,
    val modelId: String = "",
    val customBaseUrl: String = "",
    val retryLimit: Int = 2,
    val timeoutSeconds: Int = 120,
    /** 0 means unlimited: the agent loop runs until the model finishes or the user stops it. */
    val maxSteps: Int = 0,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val restrictNetworkDomains: Boolean = false,
    val allowedDomainsCsv: String = "duckduckgo.com,en.wikipedia.org,github.com,arxiv.org",
    val longTermMemoryEnabled: Boolean = false,
    val autoSummarizeTasks: Boolean = false,
    val contextMateEnabled: Boolean = false,
    val contextMateChatCount: Int = 10,
    val accessibilityUserConsent: Boolean = false,
    val disabledTools: Set<String> = emptySet(),
    // OpenCode-style modes: Raw Chat (no tools), Plan (read-only), Build (full agent loop)
    val rawChatMode: Boolean = false,
    val planMode: Boolean = false,
    val contextCompactionEnabled: Boolean = true,
    val localContextAutoRetrieve: Boolean = false,
    val localContextTokenBudget: Int = 1200,
    val localContextMaxDocs: Int = 5,
    val skillsAutoMatch: Boolean = false,
    val glassBlurEnabled: Boolean = true,
    val glassTranslucency: Float = 0.78f,
    val githubDirectAgentAccess: Boolean = true,
    // Obscura Web Engine Settings
    val obscuraMode: ObscuraMode = ObscuraMode.AUTO,
    val obscuraEndpointUrl: String = "",
    val obscuraStealthEnabled: Boolean = true,
    val obscuraBlockTrackers: Boolean = true
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val AUTONOMY_LEVEL = stringPreferencesKey("autonomy_level")
        val MODEL_ID = stringPreferencesKey("model_id")
        val CUSTOM_BASE_URL = stringPreferencesKey("custom_base_url")
        val RETRY_LIMIT = intPreferencesKey("retry_limit")
        val TIMEOUT_SECONDS = intPreferencesKey("timeout_seconds")
        val MAX_STEPS = intPreferencesKey("max_steps")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val RESTRICT_DOMAINS = booleanPreferencesKey("restrict_domains")
        val ALLOWED_DOMAINS = stringPreferencesKey("allowed_domains")
        val LONG_TERM_MEMORY = booleanPreferencesKey("long_term_memory")
        val AUTO_SUMMARIZE_TASKS = booleanPreferencesKey("auto_summarize_tasks")
        val CONTEXT_MATE_ENABLED = booleanPreferencesKey("context_mate_enabled")
        val CONTEXT_MATE_CHAT_COUNT = intPreferencesKey("context_mate_chat_count")
        val ACCESSIBILITY_CONSENT = booleanPreferencesKey("accessibility_consent")
        val DISABLED_TOOLS = stringSetPreferencesKey("disabled_tools")

        val RAW_CHAT_MODE = booleanPreferencesKey("raw_chat_mode")
        val PLAN_MODE = booleanPreferencesKey("plan_mode")
        val CONTEXT_COMPACTION = booleanPreferencesKey("context_compaction")
        val LOCAL_CONTEXT_AUTO_RETRIEVE = booleanPreferencesKey("local_context_auto_retrieve")
        val LOCAL_CONTEXT_TOKEN_BUDGET = intPreferencesKey("local_context_token_budget")
        val LOCAL_CONTEXT_MAX_DOCS = intPreferencesKey("local_context_max_docs")
        val SKILLS_AUTO_MATCH = booleanPreferencesKey("skills_auto_match")
        val GLASS_BLUR_ENABLED = booleanPreferencesKey("glass_blur_enabled")
        val GLASS_TRANSLUCENCY = floatPreferencesKey("glass_translucency")
        val GITHUB_DIRECT_AGENT_ACCESS = booleanPreferencesKey("github_direct_agent_access")
        val OBSCURA_MODE = stringPreferencesKey("obscura_mode")
        val OBSCURA_ENDPOINT_URL = stringPreferencesKey("obscura_endpoint_url")
        val OBSCURA_STEALTH = booleanPreferencesKey("obscura_stealth")
        val OBSCURA_BLOCK_TRACKERS = booleanPreferencesKey("obscura_block_trackers")
    }

    val settings: Flow<AgentSettings> = context.agentSettingsDataStore.data.map { prefs ->
        val autonomy = prefs[Keys.AUTONOMY_LEVEL]
            ?.let { runCatching { AutonomyLevel.valueOf(it) }.getOrNull() }
            ?: AutonomyLevel.AUTONOMOUS
        val theme = ThemeMode.fromStored(prefs[Keys.THEME_MODE])
        AgentSettings(
            autonomyLevel = autonomy,
            modelId = prefs[Keys.MODEL_ID].orEmpty(),
            customBaseUrl = prefs[Keys.CUSTOM_BASE_URL].orEmpty(),
            retryLimit = (prefs[Keys.RETRY_LIMIT] ?: 2).coerceIn(0, 10),
            timeoutSeconds = (prefs[Keys.TIMEOUT_SECONDS] ?: 120).coerceIn(10, 3600),
            maxSteps = (prefs[Keys.MAX_STEPS] ?: 0).coerceIn(0, 1000),
            themeMode = theme,
            restrictNetworkDomains = prefs[Keys.RESTRICT_DOMAINS] ?: false,
            allowedDomainsCsv = prefs[Keys.ALLOWED_DOMAINS]
                ?: "duckduckgo.com,en.wikipedia.org,github.com,arxiv.org",
            longTermMemoryEnabled = prefs[Keys.LONG_TERM_MEMORY] ?: false,
            autoSummarizeTasks = prefs[Keys.AUTO_SUMMARIZE_TASKS] ?: false,
            contextMateEnabled = prefs[Keys.CONTEXT_MATE_ENABLED] ?: false,
            contextMateChatCount = (prefs[Keys.CONTEXT_MATE_CHAT_COUNT] ?: 10).coerceIn(10, 25),
            accessibilityUserConsent = prefs[Keys.ACCESSIBILITY_CONSENT] ?: false,
            disabledTools = prefs[Keys.DISABLED_TOOLS] ?: emptySet(),
            rawChatMode = prefs[Keys.RAW_CHAT_MODE] ?: false,
            planMode = prefs[Keys.PLAN_MODE] ?: false,
            contextCompactionEnabled = prefs[Keys.CONTEXT_COMPACTION] ?: true,
            localContextAutoRetrieve = prefs[Keys.LOCAL_CONTEXT_AUTO_RETRIEVE] ?: false,
            localContextTokenBudget = (prefs[Keys.LOCAL_CONTEXT_TOKEN_BUDGET] ?: 1200).coerceIn(200, 8000),
            localContextMaxDocs = (prefs[Keys.LOCAL_CONTEXT_MAX_DOCS] ?: 5).coerceIn(1, 15),
            skillsAutoMatch = prefs[Keys.SKILLS_AUTO_MATCH] ?: false,
            glassBlurEnabled = prefs[Keys.GLASS_BLUR_ENABLED] ?: true,
            glassTranslucency = (prefs[Keys.GLASS_TRANSLUCENCY] ?: 0.55f).coerceIn(0.08f, 1f),
            githubDirectAgentAccess = prefs[Keys.GITHUB_DIRECT_AGENT_ACCESS] ?: true,
            obscuraMode = prefs[Keys.OBSCURA_MODE]
                ?.let { runCatching { ObscuraMode.valueOf(it) }.getOrNull() }
                ?: ObscuraMode.AUTO,
            obscuraEndpointUrl = prefs[Keys.OBSCURA_ENDPOINT_URL].orEmpty(),
            obscuraStealthEnabled = prefs[Keys.OBSCURA_STEALTH] ?: true,
            obscuraBlockTrackers = prefs[Keys.OBSCURA_BLOCK_TRACKERS] ?: true
        )
    }

    suspend fun setAutonomyLevel(level: AutonomyLevel) {
        context.agentSettingsDataStore.edit { it[Keys.AUTONOMY_LEVEL] = level.name }
    }

    suspend fun setModelConfig(modelId: String, customBaseUrl: String) {
        context.agentSettingsDataStore.edit {
            it[Keys.MODEL_ID] = modelId.trim()
            it[Keys.CUSTOM_BASE_URL] = customBaseUrl.trim()
        }
    }

    suspend fun setExecutionLimits(retryLimit: Int, timeoutSeconds: Int, maxSteps: Int) {
        context.agentSettingsDataStore.edit {
            it[Keys.RETRY_LIMIT] = retryLimit.coerceIn(0, 10)
            it[Keys.TIMEOUT_SECONDS] = timeoutSeconds.coerceIn(10, 3600)
            it[Keys.MAX_STEPS] = maxSteps.coerceIn(0, 1000)
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.agentSettingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setNetworkPolicy(restrict: Boolean, allowedDomainsCsv: String) {
        context.agentSettingsDataStore.edit {
            it[Keys.RESTRICT_DOMAINS] = restrict
            it[Keys.ALLOWED_DOMAINS] = allowedDomainsCsv
        }
    }

    suspend fun setMemoryPreferences(longTermEnabled: Boolean, autoSummarize: Boolean) {
        context.agentSettingsDataStore.edit {
            it[Keys.LONG_TERM_MEMORY] = longTermEnabled
            it[Keys.AUTO_SUMMARIZE_TASKS] = autoSummarize
        }
    }

    suspend fun setContextMatePreferences(enabled: Boolean, chatCount: Int) {
        context.agentSettingsDataStore.edit {
            it[Keys.CONTEXT_MATE_ENABLED] = enabled
            it[Keys.CONTEXT_MATE_CHAT_COUNT] = chatCount.coerceIn(10, 25)
        }
    }

    suspend fun setAccessibilityConsent(consented: Boolean) {
        context.agentSettingsDataStore.edit { it[Keys.ACCESSIBILITY_CONSENT] = consented }
    }

    suspend fun setToolEnabled(toolName: String, enabled: Boolean) {
        context.agentSettingsDataStore.edit { prefs ->
            val current = prefs[Keys.DISABLED_TOOLS]?.toMutableSet() ?: mutableSetOf()
            if (enabled) current.remove(toolName) else current.add(toolName)
            prefs[Keys.DISABLED_TOOLS] = current
        }
    }

    suspend fun setRawChatMode(enabled: Boolean) {
        context.agentSettingsDataStore.edit {
            it[Keys.RAW_CHAT_MODE] = enabled
            if (enabled) it[Keys.PLAN_MODE] = false
        }
    }

    suspend fun setPlanMode(enabled: Boolean) {
        context.agentSettingsDataStore.edit {
            it[Keys.PLAN_MODE] = enabled
            if (enabled) it[Keys.RAW_CHAT_MODE] = false
        }
    }

    suspend fun setContextCompaction(enabled: Boolean) {
        context.agentSettingsDataStore.edit { it[Keys.CONTEXT_COMPACTION] = enabled }
    }

    suspend fun setLocalContextPreferences(
        autoRetrieve: Boolean,
        tokenBudget: Int,
        maxDocs: Int
    ) {
        context.agentSettingsDataStore.edit {
            it[Keys.LOCAL_CONTEXT_AUTO_RETRIEVE] = autoRetrieve
            it[Keys.LOCAL_CONTEXT_TOKEN_BUDGET] = tokenBudget.coerceIn(200, 8000)
            it[Keys.LOCAL_CONTEXT_MAX_DOCS] = maxDocs.coerceIn(1, 15)
        }
    }

    suspend fun setSkillsAutoMatch(enabled: Boolean) {
        context.agentSettingsDataStore.edit { it[Keys.SKILLS_AUTO_MATCH] = enabled }
    }

    suspend fun setGlassAppearance(blurEnabled: Boolean, translucency: Float) {
        context.agentSettingsDataStore.edit {
            it[Keys.GLASS_BLUR_ENABLED] = blurEnabled
            it[Keys.GLASS_TRANSLUCENCY] = translucency.coerceIn(0.08f, 1f)
        }
    }

    suspend fun setGitHubDirectAgentAccess(enabled: Boolean) {
        context.agentSettingsDataStore.edit {
            it[Keys.GITHUB_DIRECT_AGENT_ACCESS] = enabled
        }
    }

    suspend fun setObscuraSettings(
        mode: ObscuraMode,
        endpointUrl: String,
        stealthEnabled: Boolean,
        blockTrackers: Boolean
    ) {
        context.agentSettingsDataStore.edit {
            it[Keys.OBSCURA_MODE] = mode.name
            it[Keys.OBSCURA_ENDPOINT_URL] = endpointUrl.trim()
            it[Keys.OBSCURA_STEALTH] = stealthEnabled
            it[Keys.OBSCURA_BLOCK_TRACKERS] = blockTrackers
        }
    }

    suspend fun resetDefaults() {
        context.agentSettingsDataStore.edit { it.clear() }
    }
}
