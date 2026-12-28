package com.smashsus.agentstudio.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentPlanParserTest {
    @Test
    fun parsesFencedJsonWithBatchedActions() {
        val raw = """
            Here is my plan:
            ```json
            {"thinking":"Search for the query","actions":[
              {"type":"tap","id":3},
              {"type":"type","id":3,"text":"rust tutorial","submit":true},
              {"type":"press_enter"}
            ],"done":false,"message":""}
            ```
        """.trimIndent()

        val plan = AgentPlanParser.parse(raw)

        assertEquals("Search for the query", plan.thinking)
        assertFalse(plan.done)
        assertEquals(3, plan.actions.size)
        assertEquals(AgentAction.Tap(3), plan.actions[0])
        assertEquals(AgentAction.TypeText(3, "rust tutorial", true), plan.actions[1])
        assertEquals(AgentAction.PressEnter(null), plan.actions[2])
    }

    @Test
    fun findsBalancedObjectWhenProseHasBracesAndStrings() {
        val raw = """Sure {not json} -> {"thinking":"a } brace in text","actions":[{"type":"back"}],"done":false,"message":""} trailing }"""
        val plan = AgentPlanParser.parse(raw)
        assertEquals("a } brace in text", plan.thinking)
        assertEquals(AgentAction.Back, plan.actions.single())
        assertTrue(plan.actions.single().endsBatch())
    }

    @Test
    fun donePlanMayHaveNoActions() {
        val plan = AgentPlanParser.parse("""{"thinking":"","actions":[],"done":true,"message":"Opened Settings."}""")
        assertTrue(plan.done)
        assertEquals("Opened Settings.", plan.message)
        assertTrue(plan.actions.isEmpty())
    }

    @Test(expected = PlanParseException::class)
    fun rejectsUnfinishedPlanWithoutActions() {
        AgentPlanParser.parse("""{"thinking":"hmm","actions":[],"done":false,"message":""}""")
    }

    @Test(expected = PlanParseException::class)
    fun rejectsTapWithoutId() {
        AgentPlanParser.parse("""{"thinking":"","actions":[{"type":"tap"}],"done":false}""")
    }

    @Test
    fun capsActionsAndClampsWait() {
        val plan = AgentPlanParser.parse(
            """{"actions":[
                {"type":"wait","ms":999999},
                {"type":"scroll","direction":"up"},
                {"type":"back"},{"type":"home"},
                {"type":"open_app","app":"YouTube"},
                {"type":"open_url","url":"https://example.com"},
                {"type":"recents"},{"type":"notifications"},
                {"type":"long_press","id":2}
            ],"done":false}"""
        )
        assertEquals(AgentPlanParser.MAX_ACTIONS_PER_PLAN, plan.actions.size)
        assertEquals(AgentAction.Wait(3000), plan.actions[0])
        assertEquals(AgentAction.Scroll("up", null), plan.actions[1])
        assertEquals(AgentAction.OpenApp("YouTube"), plan.actions[4])
        assertTrue(plan.actions[5].endsBatch())
    }

    @Test(expected = PlanParseException::class)
    fun rejectsUnknownScrollDirection() {
        AgentPlanParser.parse("""{"actions":[{"type":"scroll","direction":"sideways"}],"done":false}""")
    }

    @Test
    fun trimsOldHistoryKeepingSystemAndInitialTask() {
        val history = mutableListOf(
            com.smashsus.agentstudio.net.ChatMessage("system", "sys"),
            com.smashsus.agentstudio.net.ChatMessage("user", "first")
        )
        repeat(8) { i ->
            history.add(com.smashsus.agentstudio.net.ChatMessage("assistant", "a$i"))
            history.add(com.smashsus.agentstudio.net.ChatMessage("user", "u$i"))
        }
        AgentPrompt.trimHistory(history)
        assertEquals(AgentPrompt.MAX_HISTORY_MESSAGES, history.size)
        assertEquals("sys", history[0].content)
        assertEquals("first", history[1].content)
        assertEquals("a4", history[2].content)
        assertEquals("u7", history.last().content)
    }
}
