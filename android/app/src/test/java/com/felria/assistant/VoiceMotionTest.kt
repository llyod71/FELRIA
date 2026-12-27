package com.felria.assistant

import org.junit.Assert.*
import org.junit.Test

class VoiceMotionTest {
    @Test fun naturalPhrasing() {
        val text = "Wonderful! Take your time. How was school?"
        val parts = NaturalSpeechPlan.segments(text, VoicePace.NATURAL, true)
        assertEquals(text, parts.joinToString(" ") { it.text })
        assertEquals(listOf(120L,260L,0L),parts.map { it.pauseAfterMs })
        assertTrue(parts[0].speed > parts[1].speed)
        assertEquals(1,NaturalSpeechPlan.segments(text, VoicePace.NATURAL, false).size)
        assertEquals("Hello Dr. Roy, it's 3.14.",NaturalSpeechPlan.segments("Hello Dr. Roy, it's 3.14. Let's start.",VoicePace.CALM,true).first().text)
    }
    @Test fun envelopeAndMute() {
        val m=VoiceMotion()
        val loud=m.sample(0L,1f,false)
        assertTrue(loud > .6f && m.accent > 0f)
        val quiet=m.sample(32L,0f,false)
        assertTrue(quiet in .3f..loud)
        assertEquals(0f,m.sample(64L,1f,true),0f)
        assertEquals(0f,m.accent,0f)
        assertEquals(0f,m.sample(96L,Float.NaN,false),0f)
    }
    @Test fun handoffRequiresCurrentActiveTurn() {
        assertTrue(VoiceHandoff.permitted(2,2,true,100,200,1,12))
        assertFalse(VoiceHandoff.permitted(1,2,true,100,200,1,12))
        assertFalse(VoiceHandoff.permitted(2,2,false,100,200,1,12))
        assertFalse(VoiceHandoff.permitted(2,2,true,200,200,1,12))
        assertFalse(VoiceHandoff.permitted(2,2,true,100,200,12,12))
    }
}
