package com.smashsus.agentstudio.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelPaletteTest {
    @Test
    fun hostedFamiliesMapToTheirBrandPalettes() {
        assertEquals(ModelPalette.OPENAI, ModelPalette.forModel("gpt-4.1-mini"))
        assertEquals(ModelPalette.OPENAI, ModelPalette.forModel("o3-mini"))
        assertEquals(ModelPalette.OPENAI, ModelPalette.forModel("chatgpt-4o-latest"))
        assertEquals(ModelPalette.OPENAI, ModelPalette.forModel("some-model", "https://api.openai.com/v1"))
        assertEquals(ModelPalette.ANTHROPIC, ModelPalette.forModel("claude-sonnet-4"))
        assertEquals(ModelPalette.ANTHROPIC, ModelPalette.forModel("ai/claude-3.5", "https://openrouter.ai/api/v1"))
        assertEquals(ModelPalette.GEMINI, ModelPalette.forModel("gemini-2.5-pro"))
        assertEquals(ModelPalette.GEMMA, ModelPalette.forModel("gemma-3-27b"))
        assertEquals(ModelPalette.DEEPSEEK, ModelPalette.forModel("deepseek-chat"))
        assertEquals(ModelPalette.DEEPSEEK, ModelPalette.forModel("deepseek-reasoner"))
        assertEquals(ModelPalette.GROK, ModelPalette.forModel("grok-3"))
    }

    @Test
    fun geminiPaletteIsRainbow() {
        assertTrue(ModelPalette.GEMINI.rainbow)
        assertTrue(ModelPalette.GEMINI.colors.size >= 4)
        assertFalse(ModelPalette.OPENAI.colors.size > 3)
    }

    @Test
    fun openWeightFamiliesGetDistinctPalettes() {
        assertEquals(ModelPalette.LLAMA, ModelPalette.forModel("meta-llama/llama-3.3-70b-instruct"))
        assertEquals(ModelPalette.MISTRAL, ModelPalette.forModel("mistral-large-latest"))
        assertEquals(ModelPalette.MISTRAL, ModelPalette.forModel("mixtral-8x7b"))
        assertEquals(ModelPalette.QWEN, ModelPalette.forModel("qwen2.5-coder:32b"))
        assertEquals(ModelPalette.PHI, ModelPalette.forModel("phi-4"))
        assertEquals(ModelPalette.COHERE, ModelPalette.forModel("command-r-plus"))
        assertEquals(ModelPalette.GLM, ModelPalette.forModel("glm-4.5"))
        assertEquals(ModelPalette.KIMI, ModelPalette.forModel("kimi-k2"))
    }

    @Test
    fun unknownOrBlankModelsFallBack() {
        assertEquals(ModelPalette.NEUTRAL, ModelPalette.forModel(""))
        assertEquals(ModelPalette.NEUTRAL, ModelPalette.forModel("   ", ""))
        assertEquals(ModelPalette.COMMUNITY, ModelPalette.forModel("my-custom-model"))
        assertEquals(ModelPalette.COMMUNITY, ModelPalette.forModel("", "http://192.168.1.5:11434/v1"))
    }

    @Test
    fun textIsReadableOnEachPrimary() {
        // ChatGPT white takes dark ink, the darker primaries take white ink.
        assertEquals(0xFF14110C.toInt(), ModelPalette.OPENAI.onPrimary)
        assertEquals(0xFFFFFFFF.toInt(), ModelPalette.ANTHROPIC.onPrimary)
        assertEquals(0xFFFFFFFF.toInt(), ModelPalette.DEEPSEEK.onPrimary)
    }

    @Test
    fun everyPaletteExposesAtLeastTwoStops() {
        val all = listOf(
            ModelPalette.OPENAI, ModelPalette.ANTHROPIC, ModelPalette.GEMINI, ModelPalette.DEEPSEEK,
            ModelPalette.GROK, ModelPalette.LLAMA, ModelPalette.MISTRAL, ModelPalette.QWEN,
            ModelPalette.GEMMA, ModelPalette.PHI, ModelPalette.GLM, ModelPalette.KIMI,
            ModelPalette.COHERE, ModelPalette.COMMUNITY, ModelPalette.NEUTRAL
        )
        all.forEach { palette ->
            assertTrue(palette.label.isNotBlank())
            assertTrue(palette.colors.size >= 2)
        }
    }

    @Test
    fun whiteBackgroundAccentsStayReadable() {
        // OpenAI's near-white primary falls back to charcoal for ink, and to silver for fills.
        assertEquals(ModelPalette.OPENAI.tertiary, ModelPalette.OPENAI.inkAccent)
        assertEquals(ModelPalette.OPENAI.secondary, ModelPalette.OPENAI.surfaceColors.first())
        assertTrue(ModelPalette.channelLuminance(ModelPalette.OPENAI.surfaceColors.first()) <= 0.72f)

        // Brand primaries are darkened for text so they read on white.
        assertEquals(0xFF2E66D0.toInt(), ModelPalette.GEMINI.inkAccent)
        assertTrue(ModelPalette.channelLuminance(ModelPalette.ANTHROPIC.inkAccent) < ModelPalette.channelLuminance(ModelPalette.ANTHROPIC.primary))
        assertTrue(ModelPalette.channelLuminance(ModelPalette.DEEPSEEK.inkAccent) < ModelPalette.channelLuminance(ModelPalette.DEEPSEEK.primary))
        assertTrue(ModelPalette.channelLuminance(ModelPalette.COMMUNITY.inkAccent) < ModelPalette.channelLuminance(ModelPalette.COMMUNITY.primary))
        assertEquals(ModelPalette.scaleRgb(ModelPalette.NEUTRAL.primary, 0.68f), ModelPalette.NEUTRAL.inkAccent)
    }

    @Test
    fun noSurfaceFillIsInvisibleOnWhite() {
        val all = listOf(
            ModelPalette.OPENAI, ModelPalette.ANTHROPIC, ModelPalette.GEMINI, ModelPalette.DEEPSEEK,
            ModelPalette.GROK, ModelPalette.LLAMA, ModelPalette.MISTRAL, ModelPalette.QWEN,
            ModelPalette.GEMMA, ModelPalette.PHI, ModelPalette.GLM, ModelPalette.KIMI,
            ModelPalette.COHERE, ModelPalette.COMMUNITY, ModelPalette.NEUTRAL
        )
        all.forEach { palette ->
            val first = palette.surfaceColors.first()
            assertTrue("${palette.id} fill is too light", ModelPalette.channelLuminance(first) <= 0.72f)
            val ink = palette.inkAccent
            assertTrue("${palette.id} ink is too light", ModelPalette.channelLuminance(ink) <= 0.50f)
        }
    }
}
