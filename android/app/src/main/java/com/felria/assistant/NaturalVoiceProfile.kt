package com.felria.assistant

/** IDs from sherpa-onnx's pinned Kokoro v1.0 voice catalog, not cloned real identities. */
internal enum class NaturalVoiceProfile(val speakerId: Int, val label: String) {
    HEART(3, "Heart · American English"),
    BELLA(2, "Bella · American English"),
    NOVA(7, "Nova · American English"),
    SKY(10, "Sky · American English"),
    EMMA(21, "Emma · British English");

    companion object {
        fun fromId(id: Int): NaturalVoiceProfile = values().firstOrNull { it.speakerId == id } ?: HEART
    }
}

internal enum class VoicePace(val speed: Float, val label: String) {
    CALM(.93f, "Calm · 0.93×"),
    NATURAL(1f, "Natural · 1.00×"),
    LIVELY(1.07f, "Lively · 1.07×");

    companion object {
        fun fromKey(key: String?): VoicePace = values().firstOrNull { it.name == key } ?: NATURAL
    }
}

/** Bounded, punctuation-aware first phrase for faster startup. No invented words. */
internal object NaturalSpeechPlan {
    private const val LIMIT = 155
    private const val FIRST_LIMIT = 92
    private const val MAX_SEGMENTS = 4
    private const val REMAINDER = "The rest is on your screen."
    data class Segment(val text: String, val pauseAfterMs: Long, val speed: Float)

    fun segments(message: String, pace: VoicePace, adaptive: Boolean): List<Segment> {
        val normalized = message.trim().replace(Regex("\\bFELRIA\\b"), "Felria")
            .replace(Regex("[\\r\\n]+"), ". ")
            .replace(Regex("[\\t ]+"), " ")
            .replace(Regex("[.]{2,}"), ".")
        if (normalized.isBlank()) return emptyList()
        val result = ArrayList<Segment>(MAX_SEGMENTS)
        val gentlePattern = Regex("\\b(sorry|take your time|that sounds difficult|i hear you|no rush|stress|worried)\\b", RegexOption.IGNORE_CASE)
        val brightPattern = Regex("\\b(great|wonderful|lovely|nice work|well done|congratulations|fantastic|excellent)\\b", RegexOption.IGNORE_CASE)
        // Short replies have room for separate intonation without sacrificing the reading budget.
        val boundary = Regex("""[.!?]+(?=\s+[A-Z])""")
        val abbreviation = Regex("""(?i)(?:\b(?:mr|mrs|ms|dr|prof|sr|jr|st|vs|etc)|\b[A-Z]|(?:[a-z]\.)+[a-z])\.$""")
        var rest = normalized
        while (rest.isNotBlank() && result.size < MAX_SEGMENTS) {
            val last = result.size == MAX_SEGMENTS - 1
            val cap = if (last) LIMIT - REMAINDER.length - 2 else if (result.isEmpty()) FIRST_LIMIT else LIMIT
            val phrase: String
            val split = if (adaptive && normalized.length <= LIMIT && result.size < 2)
                boundary.findAll(rest).map { it.range.last + 1 }.firstOrNull {
                    it in 6..cap && rest.length - it >= 6 && !abbreviation.containsMatchIn(rest.take(it))
                } else null
            if (split != null) {
                phrase = rest.take(split)
                rest = rest.drop(split).trimStart()
            } else if (rest.length <= (if (last) LIMIT else cap)) {
                phrase = rest
                rest = ""
            } else {
                val prefix = rest.take(cap)
                val punctuation = prefix.indexOfLast { it in ".?!;:" }
                val comma = prefix.indexOfLast { it == ',' }
                val word = prefix.indexOfLast { it.isWhitespace() }
                val n = if (punctuation >= 18) punctuation + 1 else if (comma >= 32) comma + 1 else if (word > 20) word else prefix.length
                phrase = rest.take(n).trim()
                rest = rest.drop(n).trimStart()
            }
            val spoken = if (last && rest.isNotBlank()) phrase.trimEnd(',', ':', ';', '.', '?', '!') + ". " + REMAINDER else phrase
            val gentle = adaptive && gentlePattern.containsMatchIn(phrase)
            val bright = adaptive && brightPattern.containsMatchIn(phrase)
            val pause = if (rest.isBlank() || last) 0L else when (phrase.lastOrNull()) {
                '.', '?', '!' -> when {
                    gentle -> 260L
                    bright -> 120L
                    adaptive && phrase.endsWith('?') -> 230L
                    adaptive && phrase.endsWith('!') -> 145L
                    else -> 180L
                }
                ';', ':' -> 110L
                ',' -> 80L
                else -> 35L
            }
            val emphasis = when {
                !adaptive -> 1f
                gentle -> .96f
                bright -> 1.035f
                phrase.endsWith('!') -> 1.025f
                phrase.endsWith('?') -> .98f
                else -> 1f
            }
            result.add(Segment(spoken, pause, (pace.speed * emphasis).coerceIn(.88f, 1.12f)))
        }
        return result.filter { it.text.isNotBlank() }
    }
}
