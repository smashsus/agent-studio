package com.smashsus.agentstudio.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoopDetectorTest {
    @Test
    fun countsConsecutiveNearIdenticalScreens() {
        val detector = LoopDetector(threshold = 0.97f, maxStuck = 3)
        assertFalse(detector.shouldStop())

        assertEquals(0, detector.observe(null))
        assertEquals(1, detector.observe(0.98f))
        assertEquals(2, detector.observe(0.975f))
        assertFalse(detector.shouldStop())
        assertEquals(3, detector.observe(0.99f))
        assertTrue(detector.shouldStop())
    }

    @Test
    fun aChangedScreenResetsTheStreak() {
        val detector = LoopDetector(threshold = 0.97f, maxStuck = 3)
        detector.observe(0.99f)
        detector.observe(0.99f)
        assertEquals(2, detector.streak)

        assertEquals(0, detector.observe(0.80f))
        assertFalse(detector.shouldStop())
        assertEquals(0, detector.observe(null))
        assertFalse(detector.shouldStop())
    }

    @Test
    fun nudgeAndStopMessagesAreReadable() {
        val detector = LoopDetector()
        val nudge = detector.nudge(0.987f)
        assertTrue(nudge.contains("0.99"))
        assertTrue(nudge.contains("barely changed"))
        assertTrue(nudge.contains("Back"))

        detector.observe(0.99f)
        detector.observe(0.99f)
        detector.observe(0.99f)
        val stop = detector.stoppedMessage()
        assertTrue(stop.contains("3 steps"))
        assertTrue(stop.contains("stuck"))

        detector.reset()
        assertEquals(0, detector.streak)
        assertFalse(detector.shouldStop())
    }
}
