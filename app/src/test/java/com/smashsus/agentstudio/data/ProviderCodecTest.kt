package com.smashsus.agentstudio.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderCodecTest {
    private val encrypt: (String) -> String = { "enc:${it.reversed()}" }
    private val decrypt: (String) -> String = { it.removePrefix("enc:").reversed() }

    @Test
    fun roundTripsProvidersWithoutStoringPlaintextKeys() {
        val providers = listOf(
            Provider(
                id = "a",
                name = "OpenAI",
                baseUrl = "https://api.openai.com/v1",
                model = "gpt-4.1-mini",
                apiKey = "sk-secret-one",
                createdAt = 1L
            ),
            Provider(
                id = "b",
                name = "Local Ollama",
                baseUrl = "http://192.168.1.5:11434/v1",
                model = "qwen3",
                apiKey = "",
                createdAt = 2L
            )
        )

        val raw = ProviderCodec.encode(providers, encrypt)

        assertFalse(raw.contains("sk-secret-one"))
        assertTrue(raw.contains("enc:"))
        assertEquals(providers, ProviderCodec.decode(raw, decrypt))
    }

    @Test
    fun handlesBlankAndCorruptPayloads() {
        assertEquals(emptyList<Provider>(), ProviderCodec.decode("", decrypt))
        assertEquals(emptyList<Provider>(), ProviderCodec.decode("not json", decrypt))
    }

    @Test
    fun failedDecryptionDoesNotDropTheProvider() {
        val raw = ProviderCodec.encode(
            listOf(Provider(id = "x", baseUrl = "https://example.com/v1", model = "m", apiKey = "sk-1")),
            encrypt
        )
        val decoded = ProviderCodec.decode(raw) { error("keystore unavailable") }
        assertEquals(1, decoded.size)
        assertEquals("x", decoded[0].id)
        assertEquals("", decoded[0].apiKey)
    }

    @Test
    fun displayNameFallsBackToModelThenHost() {
        assertEquals("OpenAI", Provider(name = "OpenAI", baseUrl = "https://api.openai.com/v1", model = "gpt").displayName)
        assertEquals("gpt-4.1-mini", Provider(name = "  ", baseUrl = "https://api.openai.com/v1", model = "gpt-4.1-mini").displayName)
        assertEquals("api.openai.com", Provider(baseUrl = "https://api.openai.com/v1").displayName)
        assertEquals("Provider", Provider().displayName)
    }

    @Test
    fun completenessMatchesClientRules() {
        assertTrue(Provider(baseUrl = "https://api.openai.com/v1", model = "m", apiKey = "k").isComplete)
        assertFalse(Provider(baseUrl = "https://api.openai.com/v1", model = "m").isComplete)
        assertFalse(Provider(baseUrl = "https://api.openai.com/v1", apiKey = "k").isComplete)
        assertTrue(Provider(baseUrl = "http://127.0.0.1:11434/v1", model = "m").isComplete)
        assertFalse(Provider(baseUrl = "http://example.com/v1", model = "m").isComplete)
    }

    @Test
    fun roundTripsEmbeddingSettingsWithoutStoringPlaintextKeys() {
        val providers = listOf(
            Provider(
                id = "a",
                name = "OpenAI",
                baseUrl = "https://api.openai.com/v1",
                model = "gpt-4.1-mini",
                apiKey = "sk-chat-secret",
                embedBaseUrl = "https://api.openai.com/v1",
                embedModel = "text-embedding-3-small",
                embedApiKey = "sk-embed-secret"
            ),
            Provider(
                id = "b",
                name = "Ollama",
                baseUrl = "http://192.168.1.5:11434/v1",
                model = "qwen3",
                embedModel = "nomic-embed-text"
            )
        )

        val raw = ProviderCodec.encode(providers, encrypt)

        assertFalse(raw.contains("sk-chat-secret"))
        assertFalse(raw.contains("sk-embed-secret"))
        assertEquals(providers, ProviderCodec.decode(raw, decrypt))
    }

    @Test
    fun decodesProvidersSavedBeforeEmbeddingExisted() {
        val legacy = """[{"id":"old","name":"Old","baseUrl":"https://api.openai.com/v1","model":"gpt","createdAt":5,"secret":"enc:abc"}]"""
        val decoded = ProviderCodec.decode(legacy, decrypt)
        assertEquals(1, decoded.size)
        assertEquals("Old", decoded[0].name)
        assertEquals("cba", decoded[0].apiKey)
        assertEquals("", decoded[0].embedBaseUrl)
        assertEquals("", decoded[0].embedModel)
        assertEquals("", decoded[0].embedApiKey)
        assertFalse(decoded[0].hasEmbedding)
    }
}
