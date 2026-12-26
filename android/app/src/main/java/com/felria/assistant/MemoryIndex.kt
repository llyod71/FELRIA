package com.felria.assistant

/** A view over existing encrypted strings. Never persist a separate search index. */
internal object MemoryIndex {
    private const val marker = "Chat • You — "
    val groups = listOf("All", "Preferences", "Dates", "Routines", "Chats")
    private val preferences = Regex("""\b(favou?rite|prefer|prefers|like|love|dislike|call me)\b|पसंद|পছন্দ""", RegexOption.IGNORE_CASE)
    private val dates = Regex("""\b(birthday|anniversary|exam|appointment|deadline|date|january|february|march|april|may|june|july|august|september|october|november|december|\d{1,4}[-/]\d{1,2}[-/]\d{1,4})\b|जन्मदिन|तारीख|জন্মদিন|তারিখ""", RegexOption.IGNORE_CASE)
    private val routines = Regex("""\b(routine|daily|weekly|every|usually|habit|morning|nightly|monthly|weekdays|weekends)\b|रोज|हर दिन|প্রতিদিন""", RegexOption.IGNORE_CASE)
    fun exchange(question:String?, answer:String?):String? {
        if(question.isNullOrBlank() || answer.isNullOrBlank()) return null
        val note = marker + question + " • FELRIA — " + answer
        return note.takeIf(AdaptiveMemory::safeNote)
    }
    fun indices(notes:List<String>, group:String, query:String):List<Int> =
        notes.indices.reversed().filter { i ->
            val note=notes[i]
            val matches=when(group) {
                "All" -> true
                "Preferences" -> preferences.containsMatchIn(note)
                "Dates" -> dates.containsMatchIn(note)
                "Routines" -> routines.containsMatchIn(note)
                "Chats" -> note.startsWith(marker)
                else -> false
            }
            matches && (query.isBlank() || AdaptiveMemory.recall(listOf(note),query).isNotEmpty())
        }
}
