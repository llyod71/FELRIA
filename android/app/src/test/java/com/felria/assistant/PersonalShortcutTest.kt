package com.felria.assistant

import org.junit.Assert.*
import org.junit.Test

class PersonalShortcutTest {
    private fun make(name:String,body:String="Check battery",others:List<PersonalShortcut> = emptyList()) =
        PersonalShortcut.create(name,body,others)
    @Test fun matchAndNormalize() {
        val saved=make("Study   mode, Focus, পড়াশোনা")
        assertTrue(PersonalShortcut.invocation("Hey FELRIA, please run Study mode!") in saved.names)
        assertEquals("focus",PersonalShortcut.invocation("Start routine FOCUS"))
        assertEquals("পড়াশোনা",PersonalShortcut.invocation("run পড়াশোনা"))
        assertNull(PersonalShortcut.invocation("Who can run focus?"))
        assertFalse("study" in saved.names)
    }
    @Test fun freshPlans() {
        val s=make("Study","Add task Read and revise then check battery then today's date")
        val plan=s.plan()
        assertEquals(3,plan.steps.size)
        plan.record(0,"OK")
        assertEquals(0,s.plan().index)
        assertEquals(1,make("charge").plan().steps.size)
    }
    @Test fun invalid() {
        val old=make("focus")
        assertTrue(runCatching { make("work, FOCUS",others=listOf(old)) }.isFailure)
        for(command in listOf("complete task 2","run focus","open YouTube then check battery","add task my password","send mail","")) {
            assertTrue(runCatching { make("wrong",command) }.isFailure)
        }
    }
}
