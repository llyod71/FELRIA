package com.felria.assistant

import java.text.Normalizer
import java.util.Locale

/** Conservative local reference matching. Never used for phone commands or remote instructions. */
internal object KnowledgeLookup {
    private const val MAX_AGE = 30L * 24 * 60 * 60 * 1000
    private val explicit = Regex("^(search wikipedia|wikipedia|विकिपीडिया|উইকিপিডিয়া)\\b", RegexOption.IGNORE_CASE)
    private val fresh = Regex("\\b(latest|current|today|now|recent|news|live|forecast|score|result|price|winner|202[0-9]|refresh|update)\\b|আজ|সর্বশেষ|বর্তমান|এখন|आज|वर्तमान|ताजा|ताज़ा", RegexOption.IGNORE_CASE)
    private val prefixes = listOf("what is ", "what are ", "define ", "explain ", "describe ", "tell me about ",
        "क्या है ", "কী ", "কি ", "সম্পর্কে বলো ")
    private fun normalize(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT).trim().trimEnd('?', '!', '.', '।').replace(Regex("\\s+"), " ")

    fun validSource(source: String, language: String): Boolean =
        language in listOf("en", "hi", "bn") &&
            Regex("https://" + language + "\\.wikipedia\\.org/w/index\\.php\\?oldid=[1-9][0-9]{0,19}").matches(source)

    fun searchTitle(query: String, title: String): Boolean {
        val q = normalize(query)
        val t = normalize(title)
        if (q.isBlank() || q.length > 180 || fresh.containsMatchIn(q)) return false
        val words = q.split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.length >= 2 }.toSet()
        val titleWords = t.split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).toSet()
        return q == t || (words.isNotEmpty() && titleWords.containsAll(words))
    }

    fun matches(canonical: String, topic: String, title: String, retrievedAt: Long, now: Long): Boolean {
        val q = normalize(canonical)
        if (retrievedAt <= 0 || retrievedAt > now || now - retrievedAt > MAX_AGE) return false
        if (explicit.containsMatchIn(q) || fresh.containsMatchIn(q) || prefixes.none { q.startsWith(it) }) return false
        val t = normalize(topic)
        return t.isNotBlank() && t.length <= 180 && t == normalize(title)
    }
}
