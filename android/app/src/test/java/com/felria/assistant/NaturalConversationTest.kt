package com.felria.assistant

import com.felria.assistant.voice.PauseMode
import com.felria.assistant.voice.TurnEndpoint
import org.junit.Assert.*
import org.junit.Test

class NaturalConversationTest {
    private val en = TalkLanguage.EN
    private val style = ConversationStyle.NATURAL

    @Test fun stableContextAcrossFragmentsAndCorrections() {
        val d = LiveConversation()
        fun exchange(q: String): String {
            val a = requireNotNull(d.quickReply(q, en, style))
            d.remember(q, a); return a
        }
        assertTrue(exchange("I have an exam tomorrow").contains("subject"))
        assertTrue(exchange("History").contains("History"))
        assertTrue(exchange("What should I do?").contains("timeline"))
        assertTrue(exchange("Actually, math").contains("Math"))
        assertTrue(exchange("What should I do?").contains("problem"))
        assertTrue(d.context().contains("Actually, math"))
        assertEquals("What should I do?", d.lastQuestion())
    }
    @Test fun recognizedSocialTurnsDoNotRepeat() {
        val d = LiveConversation()
        assertNotEquals(d.quickReply("Hey FELRIA, hi!", en, style), d.quickReply("Hello", en, style))
        assertNotEquals(d.quickReply("Tell me a joke", en, style), d.quickReply("Another joke", en, style))
        assertTrue(d.quickReply("Hi", en, ConversationStyle.CONCISE)!!.contains("Llyod"))
    }
    @Test fun noActionCanBeReturnedFromQuickChat() {
        val d = LiveConversation()
        d.quickReply("I have an exam tomorrow", en, style)
        listOf("Open YouTube", "Call Mom", "Delete my files", "What is the weather today?").forEach {
            assertNull(d.quickReply(it, en, style))
            assertFalse(d.isFollowUp(it))
        }
    }
    @Test fun blankFollowupsOnlyAfterContext() {
        val d = LiveConversation()
        assertFalse(d.isFollowUp("why"))
        d.remember("My exam is tomorrow", "Which subject?")
        assertTrue(d.isFollowUp("why"))
        assertTrue(d.isFollowUp("make it shorter"))
        assertFalse(d.isFollowUp("what is photosynthesis"))
        assertTrue(d.quickReply("What did I ask?", en, style)!!.contains("exam"))
        d.remember("What did I ask?", "You asked about the exam.")
        assertEquals("My exam is tomorrow", d.lastQuestion())
    }
    @Test fun explicitForgetAndCredentialsClearContext() {
        val d = LiveConversation()
        d.remember("Hello", "Hi")
        assertTrue(LiveConversation.clearRequested("Forget this conversation"))
        d.quickReply("Forget this conversation", en, style)
        d.remember("Forget this conversation", "Cleared")
        assertEquals(0, d.count())
        d.remember("My exam", "Let's talk")
        assertTrue(LiveConversation.privateCredential("আমার পাসওয়ার্ড"))
        assertTrue(LiveConversation.sensitiveDisclosure("my password is 1234"))
        d.quickReply("আমার পাসওয়ার্ড", TalkLanguage.BN, style)
        assertEquals("", d.context())
    }
    @Test fun multilingualSocialResponseAndContext() {
        val d = LiveConversation()
        assertTrue(d.quickReply("Kemon acho?", TalkLanguage.BN, style)!!.contains("দিন"))
        assertTrue(d.quickReply("कैसी हो?", TalkLanguage.HI, style)!!.contains("बात"))
        assertNotNull(d.quickReply("আমার মন খারাপ", TalkLanguage.BN, ConversationStyle.SUPPORTIVE))
    }
    @Test fun extendedPauseForIncompleteThought() {
        val ep = TurnEndpoint(PauseMode.BALANCED, 0)
        ep.observe(100, .04f, "I wanted to", false)
        assertFalse(ep.observe(1950, 0f, "", false, "I wanted to"))
        assertTrue(ep.observe(2700, 0f, "", false, "I wanted to"))
        val d = LiveConversation()
        assertTrue(d.quickReply("I wanted to...", en, style)!!.contains("take your time"))
    }
    @Test fun boundedContextAndStylePrompt() {
        val d = LiveConversation()
        repeat(10) { d.remember("Question $it " + "x".repeat(250), "Answer $it " + "y".repeat(270)) }
        assertEquals(6, d.count())
        assertTrue(d.context(280).length <= 280)
        assertTrue(d.context(280).contains("Question 9"))
        assertTrue(d.context(280).contains("FELRIA:"))
        assertTrue(LiveConversation.system("Bengali", true, ConversationStyle.SUPPORTIVE).contains("no tools, internet or device control"))
        assertTrue(LiveConversation.system("English", false, ConversationStyle.CONCISE).contains("brief and practical"))
    }
    @Test fun differentPhrasePacingIsBounded() {
        val gentle = NaturalSpeechPlan.segments("I'm sorry you are worried. " + "Take your time. ".repeat(10), VoicePace.NATURAL, true)
        val bright = NaturalSpeechPlan.segments("Wonderful! " + "That was a really excellent day. ".repeat(7), VoicePace.NATURAL, true)
        assertTrue(gentle.first().speed < 1f)
        assertTrue(bright.first().speed > 1f)
        assertTrue((gentle + bright).all { it.speed in .88f..1.12f })
    }
}
