package com.felria.assistant
import org.junit.Assert.*
import org.junit.Test
class ResearchBriefTest {
    private fun row(host:String,title:String) = WebResult(title,"","https://$host",host)
    @Test fun filtersRepeatHostsAndCopies() {
        val b=ResearchBrief.make("KKR vs MI", listOf(row("a.org","KKR beat MI"),row("www.a.org","MI beat KKR"),row("b.org","KKR beat MI")))
        assertEquals(1,b.sources.size)
        assertTrue(b.text.contains("one",true))
    }
    @Test fun detectsDisagreementAndRepeatedClaim() {
        val rows=listOf(row("a.org","KKR beat MI by 5 runs"),row("b.org","MI defeated KKR last night"))
        assertTrue(ResearchBrief.make("KKR vs MI",rows).text.contains("different winners"))
        assertTrue(ResearchBrief.make("KKR vs MI",listOf(rows.first(),row("c.org","KKR defeated MI in Kolkata"))).text.contains("report KKR"))
        assertFalse(ResearchBrief.make("KKR vs MI",listOf(rows.first(),row("d.org","Will KKR beat MI?"))).text.contains("report KKR"))
    }
    @Test fun dateFiltersAndIntent() {
        assertEquals("pd",ResearchBrief.window("live score"))
        assertEquals("pw",ResearchBrief.window("latest news"))
        assertEquals("",ResearchBrief.window("IPL results 2022"))
        assertEquals(AutomaticRouter.Route.WEB,AutomaticRouter.classify("kkr vs mi"))
        assertEquals(AutomaticRouter.Route.PRIVATE,AutomaticRouter.classify("my score"))
        assertTrue(ResearchBrief.make("news",emptyList()).sources.isEmpty())
    }
}
