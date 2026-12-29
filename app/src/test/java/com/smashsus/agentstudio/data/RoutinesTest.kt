package com.smashsus.agentstudio.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutinesTest {
    private fun vec(vararg values: Float): List<Float> = values.toList()

    private fun routine(id: String, command: String, vector: List<Float>, uses: Int = 1) = Routine(
        id = id,
        command = command,
        steps = listOf("Tap #4", "Type \"lofi hip hop\" + Enter"),
        vector = vector,
        createdAt = 1L,
        uses = uses
    )

    // ---- VectorMath ----

    @Test
    fun cosineHandlesIdenticalOrthogonalOppositeAndInvalidVectors() {
        assertEquals(1f, VectorMath.cosine(vec(1f, 2f, 3f), vec(1f, 2f, 3f)), 0.0001f)
        assertEquals(0f, VectorMath.cosine(vec(1f, 0f), vec(0f, 1f)), 0.0001f)
        assertEquals(-1f, VectorMath.cosine(vec(1f, 0f), vec(-1f, 0f)), 0.0001f)
        assertEquals(0f, VectorMath.cosine(vec(1f, 0f), vec(0f, 1f, 2f)), 0.0001f)
        assertEquals(0f, VectorMath.cosine(emptyList(), emptyList()), 0.0001f)
        assertEquals(0f, VectorMath.cosine(vec(0f, 0f), vec(1f, 2f)), 0.0001f)
    }

    // ---- RoutineRecall ----

    @Test
    fun bestMatchPicksTheClosestRoutineAboveThreshold() {
        val routines = listOf(
            routine("wifi", "turn on office wifi", vec(1f, 0f, 0f)),
            routine("coffee", "order my usual coffee", vec(0f, 1f, 0f))
        )
        val coffee = RoutineRecall.bestMatch(routines, vec(0.1f, 0.95f, 0f))
        assertNotNull(coffee)
        assertEquals("coffee", coffee!!.first.id)
        assertTrue(coffee.second > 0.9f)

        assertNull(RoutineRecall.bestMatch(routines, vec(0f, 0f, 1f)))
        assertNull(RoutineRecall.bestMatch(emptyList(), vec(1f, 0f, 0f)))
    }

    @Test
    fun formatHintListsStepsAndWarnsThatIdsAreStale() {
        val hint = RoutineRecall.formatHint(routine("a", "search cats", vec(1f, 0f)))
        assertTrue(hint.contains("search cats"))
        assertTrue(hint.contains("- Tap #4"))
        assertTrue(hint.contains("Type \"lofi hip hop\" + Enter"))
        assertTrue(hint.contains("node ids", ignoreCase = true))
    }

    // ---- RoutineMemory ----

    @Test
    fun recordAddsNewRoutineAndRefreshesSimilarOne() {
        val first = RoutineMemory.record(
            existing = emptyList(),
            command = "order my usual from Swiggy",
            steps = listOf("Open Swiggy", "Tap #3"),
            vector = vec(0f, 1f, 0f),
            now = 10L
        )
        assertEquals(1, first.size)
        assertEquals(1, first[0].uses)
        assertEquals(10L, first[0].createdAt)
        assertEquals(listOf("Open Swiggy", "Tap #3"), first[0].steps)

        // A near-identical command refreshes the same routine instead of adding another.
        val second = RoutineMemory.record(
            existing = first,
            command = "get my regular Swiggy order",
            steps = listOf("Open Swiggy", "Tap Reorder", "Tap #5"),
            vector = vec(0.05f, 0.99f, 0f),
            now = 20L
        )
        assertEquals(1, second.size)
        assertEquals(first[0].id, second[0].id)
        assertEquals(2, second[0].uses)
        assertEquals(10L, second[0].createdAt)
        assertEquals(3, second[0].steps.size)
        assertEquals("get my regular Swiggy order", second[0].command)
    }

    @Test
    fun recordAddsDistinctRoutineAndIgnoresEmptyRuns() {
        val existing = listOf(routine("wifi", "turn on wifi", vec(1f, 0f, 0f)))
        val added = RoutineMemory.record(existing, "play music", listOf("Open Music"), vec(0f, 0f, 1f), 30L)
        assertEquals(2, added.size)
        assertEquals("play music", added[1].command)
        assertEquals(1, added[1].uses)

        assertEquals(existing, RoutineMemory.record(existing, "  ", listOf("Tap #1"), vec(0f, 0f, 1f), 40L))
        assertEquals(existing, RoutineMemory.record(existing, "do thing", emptyList(), vec(0f, 0f, 1f), 40L))
        assertEquals(existing, RoutineMemory.record(existing, "do thing", listOf("Tap #1"), emptyList(), 40L))
    }

    @Test
    fun recordKeepsOnlyTheNewestRoutines() {
        var distinct = emptyList<Routine>()
        for (i in 1..5) {
            // Orthogonal vectors are far below the duplicate threshold, so each run adds a routine.
            val axis = FloatArray(5) { if (it == i - 1) 1f else 0f }.toList()
            distinct = RoutineMemory.record(
                existing = distinct,
                command = "task $i",
                steps = listOf("Tap #$i"),
                vector = axis,
                now = i.toLong(),
                maxRoutines = 3
            )
        }
        assertEquals(3, distinct.size)
        assertEquals(listOf("task 3", "task 4", "task 5"), distinct.map { it.command })
    }

    // ---- RoutineCodec ----

    @Test
    fun codecRoundTripsRoutines() {
        val routines = listOf(
            routine("a", "search cats", vec(0.1f, -0.2f, 0.3f), uses = 4)
        )
        val raw = RoutineCodec.encode(routines)
        val decoded = RoutineCodec.decode(raw)
        assertEquals(1, decoded.size)
        assertEquals("a", decoded[0].id)
        assertEquals("search cats", decoded[0].command)
        assertEquals(routines[0].steps, decoded[0].steps)
        assertEquals(4, decoded[0].uses)
        assertEquals(1L, decoded[0].createdAt)
        assertEquals(routines[0].vector.size, decoded[0].vector.size)
        routines[0].vector.indices.forEach { i ->
            assertEquals(routines[0].vector[i], decoded[0].vector[i], 0.00001f)
        }
    }

    @Test
    fun codecHandlesBlankCorruptAndIncompleteEntries() {
        assertEquals(emptyList<Routine>(), RoutineCodec.decode(""))
        assertEquals(emptyList<Routine>(), RoutineCodec.decode("not json"))
        val raw = """[
            {"id":"x","command":"","steps":["Tap #1"],"vector":[1,0]},
            {"id":"y","command":"no steps","steps":[],"vector":[1,0]},
            {"id":"z","command":"no vector","steps":["Tap #1"],"vector":[]},
            {"id":"ok","command":"keep me","steps":["Tap #2"],"vector":[0.5,0.5],"uses":0}
        ]"""
        val decoded = RoutineCodec.decode(raw)
        assertEquals(1, decoded.size)
        assertEquals("ok", decoded[0].id)
        assertEquals(1, decoded[0].uses)
    }

    // ---- ProviderRules ----

    @Test
    fun embeddingIsOptionalAndFallsBackToChatEndpointAndKey() {
        assertNull(ProviderRules.embeddingError("", "", "", false, "https://api.openai.com/v1", "sk-chat"))
        assertNull(ProviderRules.embeddingError("", "nomic-embed-text", "", false, "http://192.168.1.20:11434/v1", ""))

        val missingKey = ProviderRules.embeddingError("", "text-embedding-3-small", "", false, "https://api.openai.com/v1", "")
        assertTrue(missingKey!!.contains("API key"))

        // Reusing the stored chat key is enough for a remote embedding model.
        assertNull(ProviderRules.embeddingError("", "text-embedding-3-small", "", false, "https://api.openai.com/v1", "stored"))

        val remoteHttp = ProviderRules.embeddingError("http://example.com/v1", "nomic-embed-text", "", false, "https://api.openai.com/v1", "sk")
        assertTrue(remoteHttp!!.contains("https://"))

        val orphanEndpoint = ProviderRules.embeddingError("https://example.com/v1", "", "", false, "https://api.openai.com/v1", "sk")
        assertTrue(orphanEndpoint!!.contains("model ID"))

        val ownEndpoint = ProviderRules.embeddingError("http://192.168.1.20:11434/v1", "nomic-embed-text", "", false, "https://api.openai.com/v1", "sk")
        assertNull(ownEndpoint)
    }

    @Test
    fun providerEmbeddingConfigUsesFallbacks() {
        assertNull(Provider(baseUrl = "https://api.openai.com/v1", model = "gpt", apiKey = "k").embeddingConfig())

        val local = Provider(
            baseUrl = "http://192.168.1.20:11434/v1",
            model = "qwen3",
            embedModel = "nomic-embed-text"
        )
        val config = local.embeddingConfig()!!
        assertEquals("http://192.168.1.20:11434/v1", config.baseUrl)
        assertEquals("nomic-embed-text", config.model)
        assertEquals("", config.apiKey)
        assertTrue(local.embeddingReady)
        assertTrue(local.hasEmbedding)

        val remote = Provider(
            baseUrl = "https://api.openai.com/v1",
            model = "gpt-4.1-mini",
            apiKey = "sk-chat",
            embedBaseUrl = "https://embed.example.com/v1",
            embedModel = "text-embedding-3-small",
            embedApiKey = "sk-embed"
        )
        val remoteConfig = remote.embeddingConfig()!!
        assertEquals("https://embed.example.com/v1", remoteConfig.baseUrl)
        assertEquals("sk-embed", remoteConfig.apiKey)
    }

    @Test
    fun chatValidationStillRejectsMissingFields() {
        assertNotNull(ProviderRules.chatError("", "m", "k", false))
        assertNotNull(ProviderRules.chatError("https://api.openai.com/v1", "", "k", false))
        assertNotNull(ProviderRules.chatError("https://api.openai.com/v1", "m", "", false))
        assertNull(ProviderRules.chatError("https://api.openai.com/v1", "m", "", true))
        assertNull(ProviderRules.chatError("http://127.0.0.1:11434/v1", "m", "", false))
    }
}
