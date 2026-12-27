package com.felria.assistant
import org.junit.Test
import org.junit.Assert.*
class CommandQueueTest {
    private fun plan(s:String) = CommandQueue.parse(requireNotNull(CommandQueue.split(s)))
    @Test fun preserveTaskWords() {
        val p=plan("Hey FELRIA, add task Read and revise and then check battery then task report")
        assertEquals("Read and revise",p.current?.title)
        assertEquals(3,p.steps.size)
        assertNull(CommandQueue.split("add task Read and revise"))
        assertNull(CommandQueue.split("I thought about school then went home"))
    }
    @Test fun checkpoint() {
        val p=plan("check battery then complete task 999 and show tasks")
        assertTrue(p.record(0,"60%"))
        assertFalse(p.record(0,"duplicate"))
        assertEquals(999,p.current?.update?.first)
        assertTrue(p.record(1,"Skipped"))
        assertTrue(p.record(2,"report"))
        assertTrue(p.done)
        assertFalse(p.record(3,"again"))
    }
    @Test fun validateBeforeRunning() {
        for (s in listOf("open YouTube then check battery","check battery then send email","add task password then task report",List(7){"task report"}.joinToString(" then "))) {
            assertTrue(runCatching { plan(s) }.isFailure)
        }
        assertEquals(3,plan("set volume to thirty percent then pause music then open YouTube").steps.size)
    }
}
