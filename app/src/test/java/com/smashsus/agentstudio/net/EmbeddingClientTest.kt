package com.smashsus.agentstudio.net

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbeddingClientTest {
    @Test
    fun resolvesEmbeddingsUrlFromBaseAndChatUrls() {
        assertEquals(
            "https://api.openai.com/v1/embeddings",
            EndpointUrls.embeddings("https://api.openai.com/v1")
        )
        assertEquals(
            "https://api.openai.com/v1/embeddings",
            EndpointUrls.embeddings("https://api.openai.com/v1/")
        )
        assertEquals(
            "https://api.openai.com/v1/embeddings",
            EndpointUrls.embeddings("https://api.openai.com/v1/chat/completions")
        )
        assertEquals(
            "https://api.openai.com/v1/embeddings",
            EndpointUrls.embeddings("https://api.openai.com/v1/embeddings")
        )
        assertEquals(
            "http://192.168.1.20:11434/v1/embeddings",
            EndpointUrls.embeddings("http://192.168.1.20:11434/v1")
        )
    }

    @Test(expected = AgentApiException::class)
    fun rejectsRemotePlainHttpEmbeddings() {
        EndpointUrls.embeddings("http://api.example.com/v1")
    }

    @Test(expected = AgentApiException::class)
    fun rejectsBlankEmbeddingUrl() {
        EndpointUrls.embeddings("  ")
    }

    @Test
    fun embeddingConfigIsCompleteLikeChatConfig() {
        assertTrue(EmbeddingConfig("http://192.168.1.20:11434/v1", "nomic-embed-text", "").isComplete)
        assertTrue(EmbeddingConfig("https://api.openai.com/v1", "text-embedding-3-small", "sk-x").isComplete)
        assertFalse(EmbeddingConfig("https://api.openai.com/v1", "text-embedding-3-small", "").isComplete)
        assertFalse(EmbeddingConfig("https://api.openai.com/v1", "", "sk-x").isComplete)
        assertFalse(EmbeddingConfig("", "nomic-embed-text", "").isComplete)
    }

    @Test
    fun parsesEmbeddingVector() {
        val raw = """{"object":"list","data":[{"object":"embedding","index":0,"embedding":[0.25,-0.5,0.75]}],"model":"nomic-embed-text"}"""
        val vectors = OpenAiClient.parseEmbeddings(raw, expected = 1)
        assertEquals(1, vectors.size)
        assertArrayEquals(floatArrayOf(0.25f, -0.5f, 0.75f), vectors[0], 0.0001f)
    }

    @Test
    fun parsesMultipleVectorsAndRejectsRaggedOnes() {
        val ok = """{"data":[{"embedding":[1,0]},{"embedding":[0,1]}]}"""
        assertEquals(2, OpenAiClient.parseEmbeddings(ok, expected = 2).size)

        val ragged = """{"data":[{"embedding":[1,0]},{"embedding":[0,1,2]}]}"""
        try {
            OpenAiClient.parseEmbeddings(ragged, expected = 2)
            throw AssertionError("ragged vectors should be rejected")
        } catch (expected: AgentApiException) {
            assertTrue(expected.message!!.contains("different sizes"))
        }
    }

    @Test
    fun rejectsMalformedEmbeddingResponses() {
        val bad = listOf(
            "<html>gateway error</html>",
            """{"object":"list"}""",
            """{"data":[]}""",
            """{"data":[{"index":0}]}""",
            """{"data":[{"embedding":[]}]}""",
            """{"data":[{"embedding":[0.1,"x"]}]}"""
        )
        bad.forEach { raw ->
            try {
                OpenAiClient.parseEmbeddings(raw, expected = 1)
                throw AssertionError("should reject: $raw")
            } catch (expected: AgentApiException) {
                // expected
            }
        }
    }
}
