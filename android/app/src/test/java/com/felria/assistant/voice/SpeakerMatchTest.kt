package com.felria.assistant.voice

import org.junit.Assert.*
import org.junit.Test

class SpeakerMatchTest {
    private fun v(first: Float = 1f, second: Float = 0f) =
        FloatArray(SpeakerMatch.DIM).apply { this[0] = first; this[1] = second }
    private val owner = listOf(v(), v(.99f,.05f), v(.98f,-.05f))
    private fun evidence(vector: FloatArray, frames: Int = 450) = SpeakerMatch.Evidence(vector, frames)

    @Test fun ownerMatchesThreeConsistentTemplates() {
        assertTrue(SpeakerMatch.consistent(owner))
        assertEquals(SpeakerMatch.Verdict.MATCH, SpeakerMatch.verify(owner, listOf(evidence(v(.97f,.1f))), false))
    }
    @Test fun differentOrOppositeVectorDeclined() {
        assertEquals(SpeakerMatch.Verdict.NO_MATCH, SpeakerMatch.verify(owner, listOf(evidence(v(0f,1f))), false))
        assertEquals(SpeakerMatch.Verdict.NO_MATCH, SpeakerMatch.verify(owner, listOf(evidence(v(-1f,0f))), false))
    }
    @Test fun mixedSpeakersDeclined() {
        assertEquals(SpeakerMatch.Verdict.NO_MATCH, SpeakerMatch.verify(owner,
            listOf(evidence(v()), evidence(v(0f,1f))), false))
    }
    @Test fun incompleteAndShortFailClosed() {
        assertEquals(SpeakerMatch.Verdict.INSUFFICIENT, SpeakerMatch.verify(owner, emptyList(), false))
        assertEquals(SpeakerMatch.Verdict.INSUFFICIENT, SpeakerMatch.verify(owner, listOf(evidence(v(), 50)), false))
        assertEquals(SpeakerMatch.Verdict.INSUFFICIENT, SpeakerMatch.verify(owner, listOf(evidence(v())), true))
    }
    @Test fun invalidVectorsAndProfilesAreRejected() {
        assertNull(SpeakerMatch.normalize(FloatArray(1)))
        assertNull(SpeakerMatch.normalize(FloatArray(SpeakerMatch.DIM)))
        assertNull(SpeakerMatch.normalize(v(Float.NaN)))
        assertFalse(SpeakerMatch.consistent(listOf(v(),v(),v(0f,1f))))
        assertEquals(SpeakerMatch.Verdict.INSUFFICIENT, SpeakerMatch.verify(listOf(v()), listOf(evidence(v())), false))
    }
    @Test fun enrollmentRequiresClearConsistentSegments() {
        assertNotNull(SpeakerMatch.enrollment(listOf(evidence(v())), false))
        assertNull(SpeakerMatch.enrollment(listOf(evidence(v()), evidence(v(0f,1f))), false))
        assertNull(SpeakerMatch.enrollment(listOf(evidence(v(),12)), false))
        assertNull(SpeakerMatch.enrollment(listOf(evidence(v())), true))
    }
    @Test fun enrollmentNormalizesWithoutChangingSource() {
        val source = v(3f,4f)
        val result = SpeakerMatch.enrollment(listOf(evidence(source)), false)!!
        assertEquals(.6f, result[0], .001f)
        assertEquals(.8f, result[1], .001f)
        assertEquals(3f, source[0], .001f)
    }
}
