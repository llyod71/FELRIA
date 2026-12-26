package com.felria.assistant.voice

import kotlin.math.max
import com.felria.assistant.LiveConversation

/** Bounded, offline endpoint detection. RMS is a heuristic, not emotion recognition. */
internal enum class PauseMode(val label: String, val quietMs: Long, val limitMs: Long) {
    QUICK("Quick · 0.9 second pause", 900L, 18000L),
    BALANCED("Natural · 1.7 second pause", 1700L, 24000L),
    PATIENT("Patient · 2.8 second pause", 2800L, 30000L);
    companion object {
        fun fromKey(value: String?) = values().firstOrNull { it.name == value } ?: BALANCED
    }
}

internal class TurnEndpoint(private val mode: PauseMode, private val started: Long) {
    private var floor = .003f
    private var lastVoice = started
    private var hasWords = false
    private var lastPartial = ""
    private var finalizedAt = started
    private var incompletePhrase = false

    /** Caller supplies monotonic time and Vosk transcript evidence. */
    fun observe(now: Long, rms: Float, partial: String, finalized: Boolean, combined: String = partial): Boolean {
        val level = rms.coerceIn(0f, 1f)
        val gate = max(.009f, floor * 2.7f)
        // Adapt to quiet background, not the user's louder speech.
        if (level < gate && partial.isBlank() && !finalized)
            floor = (floor * .95f + level * .05f).coerceIn(.001f, .028f)
        val newWords = partial.isNotBlank() && partial != lastPartial
        if (newWords || (finalized && (!hasWords || lastPartial.isBlank() || !combined.endsWith(lastPartial, true)))) {
            hasWords = true
            lastVoice = now

        }
        // Audio alone cannot start a recognized turn; noisy environments have a hard limit.
        if (hasWords && level > gate) lastVoice = now
        lastPartial = partial
        if (combined.isNotBlank()) incompletePhrase = unfinished(combined)
        if (!hasWords) return now - started >= 8500L
        // Credit silence already observed before the recognizer finalized the words.
        if (finalized) finalizedAt = now
        val quiet = mode.quietMs + if (incompletePhrase) 850L else 0L
        return (now - lastVoice >= quiet && now - finalizedAt >= 320L) || now - started >= mode.limitMs
    }

    private fun unfinished(words: String): Boolean {
        val tail = words.trim().lowercase().trimEnd(',', '.', '!', '?').substringAfterLast(' ')
        return words.trim().equals("tell me", true) || LiveConversation.isIncomplete(words) || tail in setOf("and", "but", "because", "then", "if", "or", "the", "a", "to", "with", "for", "about", "um", "uh",
            "और", "लेकिन", "क्योंकि", "अगर", "এবং", "কিন্তু", "কারণ", "যদি")
    }

    fun energy(rms: Float): Float = ((rms - floor).coerceAtLeast(0f) * 6f).coerceIn(0f, 1f)
}

/** Preserve multiple finalized segments, but never send partial guesses automatically. */
internal class TurnTranscript {
    private val text = StringBuilder()
    fun add(segment: String) {
        val clean = segment.trim()
        if (clean.isBlank() || text.length >= 500) return
        if (text.isNotEmpty()) text.append(' ')
        text.append(clean.take(500 - text.length))
    }
    fun preview(partial: String = ""): String = (text.toString() +
        if (partial.isNotBlank()) (if (text.isNotEmpty()) " " else "") + partial.trim() else "").take(500).trim()
    fun full() = text.toString().trim()
    fun fullLimit() = text.length >= 500
}

/** A stable partial may prompt the owner to open FELRIA, never authorize an action. */
internal class StandbyCandidate {
    private var candidate = ""
    private var since = 0L
    private var quietSince = -1L
    fun reset() { candidate = ""; quietSince = -1L }
    fun observe(now: Long, acceptedPhrase: String, rms: Float): Boolean {
        if (acceptedPhrase.isBlank() || acceptedPhrase.contains("[unk]", true)) {
            reset()
            return false
        }
        if (candidate != acceptedPhrase) {
            candidate = acceptedPhrase
            since = now
            quietSince = -1L
        }
        if (rms >= .009f) quietSince = -1L
        else if (quietSince < 0L) quietSince = now
        return now - since >= 480L && quietSince >= 0L && now - quietSince >= 320L
    }
}

internal fun PauseMode.resumeDelayMs(): Long = when (this) {
    PauseMode.QUICK -> 320L
    PauseMode.BALANCED -> 480L
    PauseMode.PATIENT -> 700L
}
