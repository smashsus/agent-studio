package com.smashsus.agentstudio.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenAiClientTest {
    @Test
    fun buildsChatCompletionsUrlFromCommonBaseFormats() {
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            EndpointUrls.chatCompletions("https://api.openai.com/v1")
        )
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            EndpointUrls.chatCompletions("https://api.openai.com/v1/")
        )
        assertEquals(
            "https://openrouter.ai/api/v1/chat/completions",
            EndpointUrls.chatCompletions("https://openrouter.ai/api/v1")
        )
        assertEquals(
            "https://example.com/chat/completions",
            EndpointUrls.chatCompletions("https://example.com")
        )
        assertEquals(
            "https://example.com/v1/chat/completions",
            EndpointUrls.chatCompletions("https://example.com/v1/chat/completions")
        )
    }

    @Test
    fun allowsHttpOnlyForLocalHosts() {
        assertEquals(
            "http://192.168.1.20:11434/v1/chat/completions",
            EndpointUrls.chatCompletions("http://192.168.1.20:11434/v1")
        )
        assertTrue(EndpointUrls.isLocalHost("10.0.2.2"))
        assertTrue(EndpointUrls.isLocalHost("172.20.1.5"))
        assertTrue(EndpointUrls.isLocalHost("my-pc.local"))
        assertFalse(EndpointUrls.isLocalHost("172.32.0.1"))
        assertFalse(EndpointUrls.isLocalEndpoint("https://api.openai.com/v1"))
        assertTrue(EndpointUrls.isRemoteHttp("http://api.example.com/v1"))
    }

    @Test(expected = AgentApiException::class)
    fun rejectsRemotePlainHttp() {
        EndpointUrls.chatCompletions("http://api.example.com/v1")
    }

    @Test(expected = AgentApiException::class)
    fun rejectsMissingScheme() {
        EndpointUrls.chatCompletions("api.openai.com/v1")
    }

    @Test
    fun parsesStringContent() {
        val raw = """{"choices":[{"message":{"role":"assistant","content":"{\"done\":true}"}}]}"""
        assertEquals("{\"done\":true}", OpenAiClient.parseChatContent(raw))
    }

    @Test
    fun parsesArrayContentParts() {
        val raw = """{"choices":[{"message":{"content":[{"type":"text","text":"hello "},{"type":"text","text":"world"}]}}]}"""
        assertEquals("hello world", OpenAiClient.parseChatContent(raw))
    }

    @Test(expected = AgentApiException::class)
    fun rejectsNonJsonResponse() {
        OpenAiClient.parseChatContent("<html>gateway error</html>")
    }

    @Test
    fun configIsCompleteForRemoteWithKeyOrLocalWithoutKey() {
        assertTrue(AgentConfig("https://api.openai.com/v1", "gpt-4.1-mini", "sk-test").isComplete)
        assertFalse(AgentConfig("https://api.openai.com/v1", "gpt-4.1-mini", "").isComplete)
        assertTrue(AgentConfig("http://127.0.0.1:11434/v1", "qwen", "").isComplete)
        assertFalse(AgentConfig("", "qwen", "key").isComplete)
    }
}
