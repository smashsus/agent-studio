package com.smashsus.agentstudio.data

import com.smashsus.agentstudio.net.AgentConfig
import com.smashsus.agentstudio.net.EmbeddingConfig
import com.smashsus.agentstudio.net.EndpointUrls
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** One saved OpenAI-compatible endpoint. The API keys are kept decrypted only in memory. */
data class Provider(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val baseUrl: String = "",
    val model: String = "",
    val apiKey: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    /** Optional embedding settings for loop detection and routine recall. Off when model is blank. */
    val embedBaseUrl: String = "",
    val embedModel: String = "",
    val embedApiKey: String = ""
) {
    val isComplete: Boolean
        get() = baseUrl.isNotBlank() && model.isNotBlank() &&
            (apiKey.isNotBlank() || EndpointUrls.isLocalEndpoint(baseUrl))

    val displayName: String
        get() = name.trim().ifBlank { model.trim().ifBlank { host ?: "Provider" } }

    val host: String?
        get() = baseUrl.trim().toHttpUrlOrNull()?.host

    val hasEmbedding: Boolean
        get() = embedModel.isNotBlank()

    fun toConfig(): AgentConfig = AgentConfig(baseUrl.trim(), model.trim(), apiKey.trim())

    /**
     * Embedding config, or null when no embedding model is set. The endpoint and key fall back to
     * the chat endpoint and key, so a local Ollama setup only needs the model name.
     */
    fun embeddingConfig(): EmbeddingConfig? {
        val model = embedModel.trim()
        if (model.isEmpty()) return null
        return EmbeddingConfig(
            baseUrl = embedBaseUrl.trim().ifBlank { baseUrl.trim() },
            model = model,
            apiKey = embedApiKey.trim().ifBlank { apiKey.trim() }
        )
    }

    val embeddingReady: Boolean
        get() = embeddingConfig()?.isComplete == true
}

/** Pure validation shared by [AgentStore] and unit tests. */
object ProviderRules {
    fun chatError(
        baseUrl: String,
        model: String,
        apiKeyInput: String,
        hasExistingKey: Boolean
    ): String? {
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
        val hasKey = apiKeyInput.isNotBlank() || hasExistingKey
        if (!hasKey && !EndpointUrls.isLocalEndpoint(cleanUrl)) {
            return "Add an API key for this endpoint."
        }
        return null
    }

    /**
     * Validates the optional embedding settings. Returns null when no embedding model is set or
     * when the settings resolve to a usable /embeddings endpoint.
     */
    fun embeddingError(
        embedBaseUrl: String,
        embedModel: String,
        embedApiKeyInput: String,
        hasExistingEmbedKey: Boolean,
        chatBaseUrl: String,
        chatApiKey: String
    ): String? {
        val model = embedModel.trim()
        val endpoint = embedBaseUrl.trim()
        val keyInput = embedApiKeyInput.trim()
        if (model.isEmpty()) {
            return if (endpoint.isEmpty() && keyInput.isEmpty()) {
                null
            } else {
                "Add an embedding model ID, or clear the embedding endpoint and key to keep embeddings off."
            }
        }
        val effectiveUrl = endpoint.ifBlank { chatBaseUrl.trim() }
        if (effectiveUrl.isEmpty()) return "Add an endpoint for the embedding model."
        if (EndpointUrls.isRemoteHttp(effectiveUrl)) {
            return "Use https:// for remote embedding endpoints. Plain http:// is only allowed on localhost or your LAN."
        }
        runCatching { EndpointUrls.embeddings(effectiveUrl) }.onFailure {
            return it.message ?: "That embedding endpoint is not valid."
        }
        val hasKey = keyInput.isNotBlank() || hasExistingEmbedKey || chatApiKey.isNotBlank()
        if (!hasKey && !EndpointUrls.isLocalEndpoint(effectiveUrl)) {
            return "Add an API key for the embedding endpoint."
        }
        return null
    }
}

/**
 * Serializes providers for SharedPreferences. API keys go through the supplied encrypt/decrypt
 * lambdas so plaintext keys never touch disk.
 */
object ProviderCodec {
    fun encode(providers: List<Provider>, encrypt: (String) -> String): String {
        val array = JSONArray()
        providers.forEach { provider ->
            array.put(
                JSONObject()
                    .put("id", provider.id)
                    .put("name", provider.name)
                    .put("baseUrl", provider.baseUrl)
                    .put("model", provider.model)
                    .put("createdAt", provider.createdAt)
                    .put("secret", if (provider.apiKey.isBlank()) "" else encrypt(provider.apiKey))
                    .put("embedBaseUrl", provider.embedBaseUrl)
                    .put("embedModel", provider.embedModel)
                    .put("embedSecret", if (provider.embedApiKey.isBlank()) "" else encrypt(provider.embedApiKey))
            )
        }
        return array.toString()
    }

    fun decode(raw: String, decrypt: (String) -> String): List<Provider> {
        if (raw.isBlank()) return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val result = ArrayList<Provider>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val secret = obj.optString("secret", "")
            val key = if (secret.isBlank()) "" else runCatching { decrypt(secret) }.getOrDefault("")
            val embedSecret = obj.optString("embedSecret", "")
            val embedKey = if (embedSecret.isBlank()) "" else runCatching { decrypt(embedSecret) }.getOrDefault("")
            result.add(
                Provider(
                    id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() },
                    name = obj.optString("name", ""),
                    baseUrl = obj.optString("baseUrl", ""),
                    model = obj.optString("model", ""),
                    apiKey = key,
                    createdAt = obj.optLong("createdAt", 0L),
                    embedBaseUrl = obj.optString("embedBaseUrl", ""),
                    embedModel = obj.optString("embedModel", ""),
                    embedApiKey = embedKey
                )
            )
        }
        return result
    }
}
