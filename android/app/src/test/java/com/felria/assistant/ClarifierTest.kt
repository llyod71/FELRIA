package com.felria.assistant
import org.junit.Assert.*
import org.junit.Test

class ClarifierTest {
    private val d = LiveConversation()
    private fun ask(q:String) = d.quickReply(q,TalkLanguage.EN,ConversationStyle.NATURAL)?.also { d.remember(q,it) }
    @Test fun lesson() {
        assertTrue(ask("Tell me about...")!!.contains("explain"))
        assertTrue(ask("Active recall")!!.contains("closing"))
        assertTrue(ask("Why?")!!.contains("familiar"))
        assertTrue(ask("Give me an example")!!.contains("photosynthesis"))
        assertTrue(ask("Make it shorter")!!.contains("Check"))
        d.clear()
        assertTrue(ask("Why?")!!.contains("topic"))
    }
    @Test fun localContinuation() {
        assertTrue(ask("Compare")!!.contains("two"))
        assertNull(ask("Saturn and Jupiter"))
        assertTrue(d.isFollowUp("Saturn and Jupiter"))
        assertNull(ask("Open YouTube"))
        assertFalse(d.isFollowUp("Open YouTube"))
    }
    @Test fun cancellation() {
        ask("Can you explain")
        assertNotNull(ask("Never mind"))
        assertNull(ask("active recall"))
        assertFalse(d.isFollowUp("active recall"))
    }
    @Test fun secretsReset() {
        ask("What is")
        ask("my password is example")
        assertNull(ask("active recall"))
    }
}
