package com.smashsus.agentstudio.agent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentPromptTest {
    private val prompt = AgentPrompt.SYSTEM

    @Test
    fun promptDocumentsEveryExecutableAction() {
        val actions = listOf(
            "tap", "long_press", "type", "press_enter", "scroll", "back",
            "home", "recents", "notifications", "open_app", "open_url", "wait"
        )
        actions.forEach { action ->
            assertTrue("missing action $action", prompt.contains("\"type\":\"$action\""))
        }
    }

    @Test
    fun promptKeepsTheJsonContractStrict() {
        assertTrue(prompt.contains("exactly one JSON object"))
        assertTrue(prompt.contains("no markdown fences"))
        assertTrue(prompt.contains("{\"thinking\":"))
        assertTrue(prompt.contains("\"actions\""))
        assertTrue(prompt.contains("\"done\""))
        assertTrue(prompt.contains("\"message\""))
        assertFalse(prompt.contains("```"))
    }

    @Test
    fun promptExplainsSnapshotFormatAndBatchRules() {
        assertTrue(prompt.contains("SNAPSHOT FORMAT"))
        assertTrue(prompt.contains("click, long (long-press), edit"))
        assertTrue(prompt.contains("ends the batch"))
        assertTrue(prompt.contains("scroll, back, home, recents, notifications, open_app, open_url"))
    }

    @Test
    fun promptKeepsSafetyAndFinishingRules() {
        assertTrue(prompt.contains("Never type passwords"))
        assertTrue(prompt.contains("Do not confirm purchases"))
        assertTrue(prompt.contains("Never claim success you did not see"))
        assertTrue(prompt.contains("done true"))
        assertTrue(prompt.contains("12 steps"))
    }

    @Test
    fun promptHasWorkedExamples() {
        val exampleCount = Regex("\\{\"thinking\":\"[^\"]+\",\"actions\":").findAll(prompt).count()
        assertTrue("expected the schema line plus at least three examples, found $exampleCount", exampleCount >= 4)
    }
}
