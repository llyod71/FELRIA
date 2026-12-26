package com.felria.assistant.voice

import org.junit.Assert.*
import org.junit.Test

class VoiceTimingTest {
    @Test fun rejectUnstableAndNoisyWake() {
        val w = StandbyCandidate()
        assertFalse(w.observe(0, "hey felria", .04f))
        assertFalse(w.observe(500, "hey felria", .04f))
        assertFalse(w.observe(660, "[unk]", 0f))
        assertFalse(w.observe(820, "hey felria", 0f))
        assertFalse(w.observe(1140, "hey felria", 0f))
        assertTrue(w.observe(1300, "hey felria", 0f))
    }
    @Test fun creditAcousticPauseButWaitForUnfinishedThought() {
        for (tail in listOf("hello", "tell me about")) {
            val ep = TurnEndpoint(PauseMode.BALANCED, 0)
            ep.observe(100, .07f, tail, false)
            assertFalse(ep.observe(1000, 0f, "", true, tail))
            assertEquals(tail == "hello", ep.observe(1800, 0f, "", false, tail))
            assertTrue(ep.observe(2700, 0f, "", false, tail))
        }
        assertTrue(PauseMode.QUICK.resumeDelayMs() < PauseMode.BALANCED.resumeDelayMs())
    }
}
