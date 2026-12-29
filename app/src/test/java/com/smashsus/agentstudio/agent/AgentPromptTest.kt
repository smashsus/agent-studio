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
        assertTrue(prompt.contains("end the batch"))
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

    @Test
    fun promptExplainsMemoryNotesAndLoopNudges() {
        assertTrue(prompt.contains("MEMORY NOTES"))
        assertTrue(prompt.contains("Note from the engine"))
        assertTrue(prompt.contains("similar past task"))
        assertTrue(prompt.contains("stale"))
    }

    @Test
    fun userMessagesCarryOptionalRoutineHintAndLoopNote() {
        val snapshot = ScreenSnapshot(
            packageName = "com.example.app",
            appLabel = "Example",
            nodes = listOf(
                UiNode(
                    id = 4,
                    text = "Search",
                    hint = "Search",
                    className = "android.widget.EditText",
                    viewId = "search",
                    bounds = null,
                    clickable = true,
                    longClickable = false,
                    editable = true,
                    scrollable = false,
                    checkable = false,
                    checked = false,
                    enabled = true,
                    focused = false
                )
            )
        )

        val plain = AgentPrompt.initialUser("Search cats", snapshot)
        assertTrue(plain.contains("Task: Search cats"))
        assertTrue(plain.contains("[4] EditText \"Search\""))
        assertFalse(plain.contains("similar command"))

        val withHint = AgentPrompt.initialUser(
            "Search cats",
            snapshot,
            routineHint = "A similar command succeeded before: \"search dogs\"\n- Tap #2"
        )
        assertTrue(withHint.contains("A similar command succeeded before"))
        assertTrue(withHint.indexOf("Current screen:") < withHint.indexOf("A similar command succeeded before"))
        assertTrue(withHint.endsWith("Return the first JSON object."))

        val next = AgentPrompt.nextUser(snapshot, listOf("Tap #9: not found"), loopNote = "The screen barely changed.")
        assertTrue(next.contains("Action problems:"))
        assertTrue(next.contains("Note from the engine: The screen barely changed."))

        val nextPlain = AgentPrompt.nextUser(snapshot, emptyList())
        assertFalse(nextPlain.contains("Note from the engine"))
        assertFalse(nextPlain.contains("Action problems:"))
    }

    @Test
    fun snapshotEmbeddingTextIsShortAndKeepsLabels() {
        val snapshot = ScreenSnapshot(
            packageName = "com.example.app",
            appLabel = "Example",
            nodes = listOf(
                UiNode(1, "Settings", null, "android.widget.TextView", "title", null, false, false, false, false, false, false, true, false),
                UiNode(2, "Wi-Fi", null, "android.widget.TextView", "wifi_row", null, true, false, false, false, false, false, true, false),
                UiNode(3, "", "Search settings", "android.widget.EditText", "search", null, true, false, true, false, false, false, true, false)
            )
        )
        val text = snapshot.embeddingText()
        assertTrue(text.startsWith("App: Example"))
        assertTrue(text.contains("Settings"))
        assertTrue(text.contains("Wi-Fi #wifi_row"))
        assertTrue(text.contains("(Search settings) #search"))
        assertTrue(text.length <= 4000)
    }
}
