package com.smashsus.agentstudio.data

import android.content.Context
import com.smashsus.agentstudio.net.AgentConfig
import com.smashsus.agentstudio.net.EndpointUrls

class AgentStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val vault = SecretVault()

    fun load(): AgentConfig {
        val baseUrl = prefs.getString(KEY_BASE_URL, "").orEmpty()
        val model = prefs.getString(KEY_MODEL, "").orEmpty()
        val apiKey = runCatching { vault.decrypt(prefs.getString(KEY_API_KEY, "").orEmpty()) }
            .getOrDefault("")
        return AgentConfig(baseUrl, model, apiKey)
    }

    /**
     * Blank [newApiKey] keeps the already stored key, so the model can be changed without
     * re-entering it. Returns the config after saving.
     */
    fun save(baseUrl: String, model: String, newApiKey: String): AgentConfig {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        val cleanModel = model.trim()
        val editor = prefs.edit()
            .putString(KEY_BASE_URL, cleanUrl)
            .putString(KEY_MODEL, cleanModel)
        val cleanKey = newApiKey.trim()
        if (cleanKey.isNotEmpty()) {
            editor.putString(KEY_API_KEY, vault.encrypt(cleanKey))
        }
        editor.apply()
        return load()
    }

    fun hasStoredKey(): Boolean = prefs.getString(KEY_API_KEY, "").orEmpty().isNotEmpty()

    fun validationError(baseUrl: String, model: String, apiKeyInput: String): String? {
        val cleanUrl = baseUrl.trim()
        val cleanModel = model.trim()
        if (cleanUrl.isEmpty()) return "Add an API endpoint."
        if (EndpointUrls.isRemoteHttp(cleanUrl)) {
            return "Use https:// for remote endpoints. Plain http:// is only allowed on localhost or your LAN."
        }
        runCatching { EndpointUrls.chatCompletions(cleanUrl) }.onFailure {
            return it.message ?: "That API endpoint is not valid."
        }
        if (cleanModel.isEmpty()) return "Add a model ID."
        val hasKey = apiKeyInput.isNotBlank() || hasStoredKey()
        if (!hasKey && !EndpointUrls.isLocalEndpoint(cleanUrl)) {
            return "Add an API key for this endpoint."
        }
        return null
    }

    private companion object {
        const val PREFS_NAME = "agent_studio_prefs"
        const val KEY_BASE_URL = "base_url"
        const val KEY_MODEL = "model"
        const val KEY_API_KEY = "api_key"
    }
}
