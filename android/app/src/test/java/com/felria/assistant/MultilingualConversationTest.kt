package com.felria.assistant

import com.felria.assistant.voice.MultilingualEndpoint
import com.felria.assistant.voice.PauseMode
import org.junit.Assert.*
import org.junit.Test

class MultilingualConversationTest {
    @Test fun detectsNativeAndRomanizedInput() {
        assertEquals(TalkLanguage.BN, TalkLanguage.detect("আজকের weather কেমন?"))
        assertEquals(TalkLanguage.HI, TalkLanguage.detect("मुझे एक joke सुनाओ"))
        assertEquals(TalkLanguage.BN, TalkLanguage.detect("Kemon acho?"))
        assertEquals(TalkLanguage.HI, TalkLanguage.detect("YouTube khol do"))
        assertEquals(TalkLanguage.EN, TalkLanguage.detect("How are you?"))
    }
    @Test fun responsePreferenceAndShortContinuation() {
        assertEquals(TalkLanguage.BN, ConversationLanguage.replyLanguage("auto", "okay", TalkLanguage.BN))
        assertEquals(TalkLanguage.HI, ConversationLanguage.replyLanguage("hi", "What is your name?", TalkLanguage.EN))
        assertEquals(TalkLanguage.EN, ConversationLanguage.replyLanguage("auto", "Tell me a joke", TalkLanguage.BN))
        assertEquals("bn", ConversationLanguage.requestedReply(ConversationLanguage.resolve("বাংলায় বলো")))
    }
    @Test fun supportedCommandsAreExactAliases() {
        assertEquals("open youtube", ConversationLanguage.resolve(ConversationLanguage.canonical("Hey FELRIA, YouTube khule dao!")))
        assertEquals("open youtube", ConversationLanguage.resolve("यूट्यूब खोल दो"))
        assertEquals("don't open youtube", ConversationLanguage.resolve("don't open youtube"))
    }
    @Test fun acousticEndpointRejectsSilenceAndWaitsForPause() {
        val silent = MultilingualEndpoint(PauseMode.BALANCED, 0L)
        repeat(70) { assertFalse(silent.observe(it * 80L, .001f)) }
        assertTrue(silent.observe(8500L, .001f))
        assertFalse(silent.enough())
        val speaking = MultilingualEndpoint(PauseMode.BALANCED, 0L)
        repeat(10) { assertFalse(speaking.observe(100L + it * 80L, .08f)) }
        assertTrue(speaking.enough())
        assertFalse(speaking.observe(1500L, .001f))
        assertTrue(speaking.observe(2700L, .001f))
    }
}
