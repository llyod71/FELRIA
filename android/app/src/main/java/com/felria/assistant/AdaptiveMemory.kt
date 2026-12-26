package com.felria.assistant

import java.text.Normalizer
import java.util.Locale

/** Pure, bounded retrieval. Private data never participates in public search. */
internal object AdaptiveMemory {
    private val secret = Regex("\\b(password|passcode|passwd|otp|api[ _-]?key|access[ _-]?token|secret[ _-]?key|private[ _-]?key|recovery[ _-]?(phrase|code)|pin|cvv|credit card|bank account)\\b|पासवर्ड|ओटीपी|পাসওয়ার্ড|ওটিপি", RegexOption.IGNORE_CASE)
    private val number = Regex("(?<!\\p{Nd})(?:\\p{Nd}[ .()-]?){8,}\\p{Nd}(?!\\p{Nd})")
    private val mail = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val controls = Regex("[\\p{Cc}\\p{Cf}]")
    private val stop = setOf("i","me","my","mine","a","an","the","you","your","is","am","are","was","were","of","to","in","for","with","and","or","what","who","when","where","how","do","does","did","tell","remember","recall","about","please","that","this","felria","hey","can","would","should","like","write","create","make","give","know","some","it","on","have","has")
    private fun norm(s: String) = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        .replace("favorite", "favourite").replace("color", "colour").replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ").trim()
    private fun tokens(s: String) = norm(s).split(' ').filter { it.length >= 2 && it !in stop }.toSet()
    fun safeNote(note: String): Boolean = note.isNotBlank() && note.length <= 500 &&
        !secret.containsMatchIn(note) && !number.containsMatchIn(note) && !mail.containsMatchIn(note) &&
        !controls.containsMatchIn(note)
    fun sensitiveQuery(q: String) = secret.containsMatchIn(q) || number.containsMatchIn(q) || mail.containsMatchIn(q)

    /** Explicit recall or supported natural-language queries; no fuzzy guessing of values. */
    fun recallQuery(q: String): String? {
        val n = norm(q)
        val prefix = listOf("when is my ", "when was my ", "when do i usually ", "what is my usual ", "what do you remember about ", "what did i tell you about ", "do you remember my ",
            "recall my ", "recall ", "what is my ", "what are my ", "what was my ", "who is my ",
            "what do i like about ", "what is my favourite ", "whats my ")
        if (sensitiveQuery(q)) return null
        return prefix.firstOrNull { n.startsWith(it) }?.let { n.removePrefix(it).trim() }?.takeIf { it.isNotBlank() }
    }

    fun recall(notes: List<String>, query: String): List<String> {
        val q = tokens(query)
        if (q.isEmpty() || sensitiveQuery(query)) return emptyList()
        return notes.asReversed().filter { safeNote(it) && tokens(it).containsAll(q) }.distinct().take(3)
    }

    /** At most two approved notes; relevance requires strong token overlap. */
    fun context(notes: List<String>, question: String): String {
        if (sensitiveQuery(question)) return ""
        val q = tokens(question)
        if (q.isEmpty()) return ""
        return notes.asReversed().filter(::safeNote).map { it to tokens(it).intersect(q).size }
            .filter { (_, overlap) -> overlap >= 2 || (q.size == 1 && overlap == 1) }
            .sortedByDescending { it.second }.distinctBy { it.first }.take(2)
            .joinToString("\n") { "- " + it.first.take(150) }.take(310)
    }
}
