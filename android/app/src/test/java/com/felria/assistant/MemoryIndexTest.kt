package com.felria.assistant
import org.junit.Assert.*
import org.junit.Test
class MemoryIndexTest {
    @Test fun keepsIndicesAfterFiltering() {
        val notes=listOf("I run every morning","My favourite colour is emerald","June 3 is my exam date","I study every Friday")
        assertEquals(listOf(3,0),MemoryIndex.indices(notes,"Routines",""))
        assertEquals(listOf(1),MemoryIndex.indices(notes,"Preferences","favorite color"))
        assertEquals(listOf(2),MemoryIndex.indices(notes,"Dates","exam"))
        assertTrue(MemoryIndex.indices(notes,"All","password").isEmpty())
        assertTrue(MemoryIndex.indices(notes,"All","my").isEmpty())
    }
    @Test fun reviewedExchanges() {
        assertNull(MemoryIndex.exchange(null,"ok"))
        assertNull(MemoryIndex.exchange("secret","My password is secret"))
        assertNull(MemoryIndex.exchange("a".repeat(300),"b".repeat(300)))
        val s=MemoryIndex.exchange("Can we talk?","Of course.")!!
        assertEquals(listOf(0),MemoryIndex.indices(listOf(s),"Chats","talk"))
        assertEquals("birthday",AdaptiveMemory.recallQuery("When is my birthday?"))
    }
}
