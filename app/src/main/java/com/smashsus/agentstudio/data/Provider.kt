package com.smashsus.agentstudio.data

import com.smashsus.agentstudio.net.AgentConfig
import com.smashsus.agentstudio.net.EndpointUrls
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** One saved OpenAI-compatible endpoint. The API key is kept decrypted only in memory. */
data class Provider(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val baseUrl: String = "",
    val model: String = "",
    val apiKey: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val isComplete: Boolean
        get() = baseUrl.isNotBlank() && model.isNotBlank() &&
            (apiKey.isNotBlank() || EndpointUrls.isLocalEndpoint(baseUrl))

    val displayName: String
        get() = name.trim().ifBlank { model.trim().ifBlank { host ?: "Provider" } }

    val host: String?
        get() = baseUrl.trim().toHttpUrlOrNull()?.host

    fun toConfig(): AgentConfig = AgentConfig(baseUrl.trim(), model.trim(), apiKey.trim())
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
            result.add(
                Provider(
                    id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() },
                    name = obj.optString("name", ""),
                    baseUrl = obj.optString("baseUrl", ""),
                    model = obj.optString("model", ""),
                    apiKey = key,
                    createdAt = obj.optLong("createdAt", 0L)
                )
            )
        }
        return result
    }
}
