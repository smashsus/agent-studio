package com.smashsus.agentstudio.data

import android.content.Context
import com.smashsus.agentstudio.net.AgentConfig

/**
 * Stores any number of model providers in SharedPreferences. API keys are encrypted individually
 * with [SecretVault]; everything else is plain JSON.
 */
class AgentStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val vault = SecretVault()

    fun providers(): List<Provider> = synchronized(LOCK) {
        migrateLegacyIfNeeded()
        ProviderCodec.decode(prefs.getString(KEY_PROVIDERS, "").orEmpty(), vault::decrypt)
    }

    fun activeProvider(): Provider? = synchronized(LOCK) {
        val all = providers()
        val activeId = prefs.getString(KEY_ACTIVE_ID, "").orEmpty()
        all.firstOrNull { it.id == activeId } ?: all.firstOrNull()
    }

    fun setActive(id: String) = synchronized(LOCK) {
        if (providers().any { it.id == id }) {
            prefs.edit().putString(KEY_ACTIVE_ID, id).apply()
        }
    }

    /**
     * Adds or updates a provider. A blank [Provider.apiKey] keeps the already stored key when the
     * provider exists, so endpoint or model can change without re-entering the secret.
     */
    fun upsert(provider: Provider): Provider = synchronized(LOCK) {
        val all = providers().toMutableList()
        val existing = all.firstOrNull { it.id == provider.id }
        val effective = if (existing != null) {
            val merged = provider.copy(
                apiKey = provider.apiKey.ifBlank { existing.apiKey },
                embedApiKey = provider.embedApiKey.ifBlank { existing.embedApiKey }
            )
            // Turning embeddings off also drops the embedding endpoint and its stored key.
            if (merged.embedModel.isBlank()) merged.copy(embedBaseUrl = "", embedApiKey = "") else merged
        } else {
            provider
        }
        val index = all.indexOfFirst { it.id == effective.id }
        if (index >= 0) all[index] = effective else all.add(effective)
        saveProviders(all)
        val active = prefs.getString(KEY_ACTIVE_ID, "").orEmpty()
        if (active.isBlank() || all.none { it.id == active }) {
            prefs.edit().putString(KEY_ACTIVE_ID, effective.id).apply()
        }
        effective
    }

    fun delete(id: String) = synchronized(LOCK) {
        val all = providers().filterNot { it.id == id }
        saveProviders(all)
        if (prefs.getString(KEY_ACTIVE_ID, "").orEmpty() == id) {
            prefs.edit().putString(KEY_ACTIVE_ID, all.firstOrNull()?.id.orEmpty()).apply()
        }
    }

    /** Config of the active provider, or an empty config when none is saved. */
    fun load(): AgentConfig = activeProvider()?.toConfig() ?: AgentConfig()

    fun validationError(
        baseUrl: String,
        model: String,
        apiKeyInput: String,
        hasExistingKey: Boolean = false,
        embedBaseUrl: String = "",
        embedModel: String = "",
        embedApiKeyInput: String = "",
        hasExistingEmbedKey: Boolean = false
    ): String? {
        ProviderRules.chatError(baseUrl, model, apiKeyInput, hasExistingKey)?.let { return it }
        return ProviderRules.embeddingError(
            embedBaseUrl = embedBaseUrl,
            embedModel = embedModel,
            embedApiKeyInput = embedApiKeyInput,
            hasExistingEmbedKey = hasExistingEmbedKey,
            chatBaseUrl = baseUrl,
            chatApiKey = apiKeyInput.ifBlank { if (hasExistingKey) "stored" else "" }
        )
    }

    // ---- Routines: command + action trace + embedding, used for routine recall ----

    fun routines(): List<Routine> = synchronized(LOCK) {
        RoutineCodec.decode(prefs.getString(KEY_ROUTINES, "").orEmpty())
    }

    fun recordRoutine(command: String, steps: List<String>, vector: FloatArray): List<Routine> =
        synchronized(LOCK) {
            val next = RoutineMemory.record(
                existing = routines(),
                command = command,
                steps = steps,
                vector = vector.toList(),
                now = System.currentTimeMillis()
            )
            prefs.edit().putString(KEY_ROUTINES, RoutineCodec.encode(next)).apply()
            next
        }

    fun deleteRoutine(id: String) = synchronized(LOCK) {
        val next = routines().filterNot { it.id == id }
        prefs.edit().putString(KEY_ROUTINES, RoutineCodec.encode(next)).apply()
    }

    fun clearRoutines() = synchronized(LOCK) {
        prefs.edit().remove(KEY_ROUTINES).apply()
    }

    private fun saveProviders(all: List<Provider>) {
        prefs.edit()
            .putString(KEY_PROVIDERS, ProviderCodec.encode(all, vault::encrypt))
            .apply()
    }

    /** Copies a pre-provider-list install (single endpoint/model/key) into the new list format. */
    private fun migrateLegacyIfNeeded() {
        if (prefs.contains(KEY_PROVIDERS)) return
        val baseUrl = prefs.getString(KEY_OLD_BASE_URL, "").orEmpty()
        val model = prefs.getString(KEY_OLD_MODEL, "").orEmpty()
        if (baseUrl.isBlank() && model.isBlank()) return
        val oldKey = runCatching { vault.decrypt(prefs.getString(KEY_OLD_API_KEY, "").orEmpty()) }
            .getOrDefault("")
        val migrated = Provider(name = "My provider", baseUrl = baseUrl, model = model, apiKey = oldKey)
        prefs.edit()
            .putString(KEY_PROVIDERS, ProviderCodec.encode(listOf(migrated), vault::encrypt))
            .putString(KEY_ACTIVE_ID, migrated.id)
            .remove(KEY_OLD_BASE_URL)
            .remove(KEY_OLD_MODEL)
            .remove(KEY_OLD_API_KEY)
            .apply()
    }

    private companion object {
        val LOCK = Any()
        const val PREFS_NAME = "agent_studio_prefs"
        const val KEY_PROVIDERS = "providers_v2"
        const val KEY_ACTIVE_ID = "active_provider_id"
        const val KEY_ROUTINES = "routines_v1"
        const val KEY_OLD_BASE_URL = "base_url"
        const val KEY_OLD_MODEL = "model"
        const val KEY_OLD_API_KEY = "api_key"
    }
}
