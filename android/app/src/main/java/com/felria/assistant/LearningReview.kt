package com.felria.assistant

import java.time.Instant
import java.time.ZoneId

internal object LearningReview {
    fun today(time:Long, now:Long, zone:ZoneId=ZoneId.systemDefault()):Boolean =
        time in 1..now && Instant.ofEpochMilli(time).atZone(zone).toLocalDate() ==
            Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    fun stale(time:Long, now:Long) = time <= 0 || time > now || now-time > 30L*86400000
    fun suggest(category:String, saved:List<String>) = LearningTopics.categories[category]
        ?.firstOrNull { title -> saved.none { it.equals(title,true) } }
    fun same(a:String,b:String) = a.trim().replace(Regex("\\s+")," ") == b.trim().replace(Regex("\\s+")," ")
    fun prefix(lang:String,id:Long) = "Correction • $lang/" + id.toString(36) + " • "
}
