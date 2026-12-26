package com.felria.assistant.voice

import kotlin.math.max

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

    /** Caller supplies monotonic time and Vosk transcript evidence. */
    fun observe(now: Long, rms: Float, partial: String, finalized: Boolean): Boolean {
        val level = rms.coerceIn(0f, 1f)
        val gate = max(.009f, floor * 2.7f)
        // Adapt to quiet background, not the user's louder speech.
        if (level < gate && partial.isBlank() && !finalized)
            floor = (floor * .95f + level * .05f).coerceIn(.001f, .028f)
        val newWords = partial.isNotBlank() && partial != lastPartial
        if (newWords || finalized) {
            hasWords = true
            lastVoice = now
            if (finalized) finalizedAt = now
        }
        // Audio alone cannot start a recognized turn; noisy environments have a hard limit.
        if (hasWords && level > gate) lastVoice = now
        lastPartial = partial
        if (!hasWords) return now - started >= 8500L
        return now - max(lastVoice, finalizedAt) >= mode.quietMs || now - started >= mode.limitMs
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
