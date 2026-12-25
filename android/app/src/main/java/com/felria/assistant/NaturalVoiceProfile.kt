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

/** Short, punctuation-aware chunks. Do not synthesize arbitrarily long private text.
 * The display always retains the complete reply; at most four chunks are spoken. */
internal object NaturalSpeechPlan {
    private const val LIMIT = 155
    private const val MAX_SEGMENTS = 4
    private const val REMAINDER = "The rest is on your screen."

    fun chunks(message: String): List<String> {
        val normalized = message.trim().replace(Regex("\\bFELRIA\\b"), "Felria")
            .replace(Regex("[\\r\\n]+"), ". ")
            .replace(Regex("[\\t ]+"), " ")
            .replace(Regex("[.]{2,}"), ".")
        if (normalized.isBlank()) return emptyList()
        var rest = normalized
        val result = ArrayList<String>(MAX_SEGMENTS)
        while (rest.isNotBlank() && result.size < MAX_SEGMENTS) {
            if (rest.length <= LIMIT) { result.add(rest); rest = ""; break }
            val cap = if (result.size == MAX_SEGMENTS - 1) LIMIT - REMAINDER.length - 2 else LIMIT
            val prefix = rest.take(cap)
            val punctuation = prefix.indexOfLast { it == '.' || it == '?' || it == '!' || it == ';' || it == ':' }
            val wordBreak = prefix.indexOfLast { it.isWhitespace() }
            val n = if (punctuation > 35) punctuation + 1 else if (wordBreak > 20) wordBreak else prefix.length
            val phrase = rest.take(n).trim()
            rest = rest.drop(n).trimStart()
            if (result.size == MAX_SEGMENTS - 1 && rest.isNotBlank()) {
                result.add(phrase.trimEnd(',', ':', ';', '.', '?', '!') + ". " + REMAINDER)
                break
            }
            result.add(phrase)
        }
        return result.filter { it.isNotBlank() }
    }
}
