package com.felria.assistant
import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId
class LearningReviewTest {
    @Test fun midnightAndAge() {
        val now=java.time.Instant.parse("2026-12-26T18:31:00Z").toEpochMilli()
        assertFalse(LearningReview.today(now-120000,now,ZoneId.of("Asia/Kolkata")))
        assertTrue(LearningReview.today(now-1000,now,ZoneId.of("Asia/Kolkata")))
        assertFalse(LearningReview.today(now+1,now))
        assertTrue(LearningReview.stale(now-31L*86400000,now))
        assertFalse(LearningReview.stale(now-30L*86400000,now))
    }
    @Test fun suggestionsAndChanges() {
        assertEquals("Gravity",LearningReview.suggest("Science",listOf("photosynthesis")))
        assertNull(LearningReview.suggest("Science",LearningTopics.categories.getValue("Science")))
        assertTrue(LearningReview.same("A  word","A word"))
        assertFalse(LearningReview.same("A","a"))
        assertEquals("Correction • en/3f • ",LearningReview.prefix("en",123))
    }
}
