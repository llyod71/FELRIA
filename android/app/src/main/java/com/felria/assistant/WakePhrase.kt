package com.felria.assistant

import java.util.Locale

/** Exact word boundaries. A wake phrase is an activation hint, never proof of identity. */
internal object WakePhrase {
    private val defaults = setOf("hey felria", "hey fel ria", "hey fell ria", "hey fell rhea",
        "hey fel rhea", "hey fell rear", "hey fel rear", "hey fell rea", "hey fell ree uh",
        "hey fel ree uh", "hey fell reah", "hey fell real")
    fun normalize(text: String): String = text.lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9 ]"), " ").trim().replace(Regex(" +"), " ")
    fun validCalibration(text: String): Boolean {
        val n = normalize(text)
        return n.matches(Regex("[a-z ]+")) && n.length in 7..45 && n.startsWith("hey ") && n.split(" ").size in 2..6
    }
    /** null = no wake; empty = wake only; nonempty = draft command in same utterance. */
    fun command(text: String, calibrated: String?): String? {
        val n = normalize(text)
        val phrases = (defaults + listOfNotNull(calibrated?.let(::normalize)?.takeIf(::validCalibration)))
            .sortedByDescending { it.length }
        for (phrase in phrases) {
            if (n == phrase) return ""
            if (n.startsWith("$phrase ")) return n.substring(phrase.length + 1).take(500)
        }
        return null
    }
}
