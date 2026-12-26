package com.felria.assistant

import org.junit.Assert.*
import org.junit.Test
import com.felria.assistant.voice.PauseMode
import com.felria.assistant.voice.TurnEndpoint

class LiveConversationTest {
    @Test fun retainsOwnerAndAnswerForFollowups() {
        val dialog = LiveConversation()
        dialog.remember("My exam is tomorrow", "Which subject?")
        dialog.remember("History", "Let's review the important dates.")
        assertTrue(dialog.context().contains("Owner: My exam is tomorrow"))
        assertTrue(dialog.context().contains("FELRIA: Which subject?"))
        assertTrue(dialog.context().contains("History"))
    }
    @Test fun contextBoundedAndNewestRetained() {
        val dialog = LiveConversation()
        repeat(9) { dialog.remember("turn $it " + "x".repeat(190), "reply $it " + "y".repeat(240)) }
        assertTrue(dialog.context().length <= 820)
        assertTrue(dialog.context().contains("turn 8"))
        assertFalse(dialog.context().contains("turn 0"))
        dialog.clear()
        assertEquals("", dialog.context())
    }
    @Test fun credentialClearsContextAndNotRetained() {
        val dialog = LiveConversation()
        dialog.remember("hello", "hi")
        dialog.remember("my password is example", "don't share")
        assertTrue(dialog.context().isBlank())
    }
    @Test fun explicitStopsOnly() {
        assertTrue(LiveConversation.stopRequested("Stop conversation!"))
        assertFalse(LiveConversation.stopRequested("How can I stop talking too fast?"))
    }
    @Test fun trailingConjunctionGetsMoreTime() {
        val ep = TurnEndpoint(PauseMode.BALANCED, 0)
        ep.observe(100, .05f, "I went and", false)
        assertFalse(ep.observe(1900, .001f, "", false, "I went and"))
        assertTrue(ep.observe(2700, .001f, "", false, "I went and"))
    }
    @Test fun pauseExtensionCannotExceedHardLimit() {
        val ep = TurnEndpoint(PauseMode.QUICK, 0)
        ep.observe(17700, .05f, "because", false)
        assertTrue(ep.observe(18000, .05f, "because", false))
    }
    @Test fun liveInstructionsNeverAuthorizeTools() {
        val prompt = LiveConversation.system("English", true)
        assertTrue(prompt.contains("no tools, internet or device control"))
        assertTrue(prompt.contains("1 to 3 short sentences"))
    }
}
