package com.felria.assistant.voice

import com.felria.assistant.NaturalSpeechPlan
import com.felria.assistant.VoicePace
import org.junit.Assert.*
import org.junit.Test

class VoiceIntelligenceTest {
    @Test fun preservesSpeechAcrossShortPauses() {
        val endpoint = TurnEndpoint(PauseMode.BALANCED, 0)
        assertFalse(endpoint.observe(500, .06f, "tell me", false))
        assertFalse(endpoint.observe(1000, .002f, "", true))
        assertFalse(endpoint.observe(2200, .002f, "", false))
        assertFalse(endpoint.observe(2300, .08f, "about space", false))
        assertFalse(endpoint.observe(3900, .001f, "about space", false))
        assertTrue(endpoint.observe(4000, .001f, "about space", false))
    }
    @Test fun quickAndPatientModesDiffer() {
        val quick = TurnEndpoint(PauseMode.QUICK, 0)
        val patient = TurnEndpoint(PauseMode.PATIENT, 0)
        for (ep in listOf(quick, patient)) ep.observe(500, .05f, "hello", false)
        assertTrue(quick.observe(1400, 0f, "hello", false))
        assertFalse(patient.observe(1400, 0f, "hello", false))
        assertTrue(patient.observe(3300, 0f, "hello", false))
    }
    @Test fun noiseCannotCreateTranscriptAndWaitIsBounded() {
        val ep = TurnEndpoint(PauseMode.PATIENT, 0)
        assertFalse(ep.observe(1000, .3f, "", false))
        assertTrue(ep.observe(8500, .3f, "", false))
    }
    @Test fun transcriptRetainsFinalizedSegmentsButNotPartialGuess() {
        val t = TurnTranscript()
        t.add("tell me")
        assertEquals("tell me about", t.preview("about"))
        assertEquals("tell me", t.full())
        t.add("about astronomy")
        assertEquals("tell me about astronomy", t.full())
        t.add("x".repeat(600))
        assertEquals(500, t.full().length)
        assertTrue(t.fullLimit())
    }
    @Test fun shortFirstSegmentAndBoundedSpeech() {
        val s = NaturalSpeechPlan.segments("Hello, Master! " + "This is a longer sentence with enough words to test the planner. ".repeat(24), VoicePace.NATURAL, true)
        assertTrue(s.first().text.length <= 92)
        assertTrue(s.size <= 4)
        assertTrue(s.all { it.text.length <= 155 })
        assertTrue(s.last().text.endsWith("The rest is on your screen."))
    }
    @Test fun gentlePacingAndManualPace() {
        val gentle = NaturalSpeechPlan.segments("I'm sorry you are worried. " + "Let's take a little time together. ".repeat(5), VoicePace.NATURAL, true)
        assertTrue(gentle.first().speed < 1f)
        val manual = NaturalSpeechPlan.segments("I'm sorry you are worried.", VoicePace.LIVELY, false)
        assertEquals(VoicePace.LIVELY.speed, manual.first().speed, .0001f)
        assertEquals(0L, manual.last().pauseAfterMs)
    }
    @Test fun energyBoundedAndQuiet() {
        val ep = TurnEndpoint(PauseMode.BALANCED, 0)
        assertEquals(0f, ep.energy(0f), .0001f)
        assertTrue(ep.energy(.1f) in 0f..1f)
        assertEquals(1f, ep.energy(2f), .0001f)
    }
    @Test fun speechPlanHandlesEmptyAndSinglePhrase() {
        assertTrue(NaturalSpeechPlan.segments("   ", VoicePace.NATURAL, true).isEmpty())
        val s = NaturalSpeechPlan.segments("Hello, FELRIA!", VoicePace.NATURAL, true)
        assertEquals("Hello, Felria!", s.single().text)
    }
}
