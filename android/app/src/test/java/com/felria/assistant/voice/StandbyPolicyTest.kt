package com.felria.assistant.voice
import org.junit.Assert.*
import org.junit.Test
class StandbyPolicyTest {
    @Test fun idleAndSpeech() {
        val p=StandbyPolicy(false)
        assertEquals(10,(0L until 6400L step 80L).count { p.poll(it,0f) })
        assertTrue(p.poll(6400,.002f))
        assertTrue(p.poll(6560,.02f))
        assertFalse(p.poll(6640,.02f))
        assertTrue(p.poll(6720,0f))
    }
    @Test fun strictNeverUsesPartialResults() {
        val p=StandbyPolicy(true)
        assertFalse((0L..6400L step 80L).any { p.poll(it,.04f) })
    }
    @Test fun expiryAndStop() {
        assertFalse(StandbyPolicy.canSignal(false,true,1,10))
        assertFalse(StandbyPolicy.canSignal(true,false,1,10))
        assertFalse(StandbyPolicy.canSignal(true,true,10,10))
        assertTrue(StandbyPolicy.canSignal(true,true,9,10))
        assertEquals(120,StandbyPolicy.minutes(500))
        assertEquals(15,StandbyPolicy.minutes(15))
    }
}
