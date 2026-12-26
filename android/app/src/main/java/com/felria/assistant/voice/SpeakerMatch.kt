package com.felria.assistant.voice

import kotlin.math.sqrt

/** Vosk x-vectors; no audio or text is retained by this class. Thresholds are
 * experimental and must not be considered certified biometric authentication. */
internal object SpeakerMatch {
    const val DIM = 128
    const val MIN_FRAMES = 180
    const val ENROLL_COUNT = 3
    const val MATCH_THRESHOLD = .72
    const val CONSISTENCY_THRESHOLD = .60
    data class Evidence(val vector: FloatArray, val frames: Int)
    enum class Verdict { MATCH, NO_MATCH, INSUFFICIENT }

    fun normalize(vector: FloatArray): FloatArray? {
        if (vector.size != DIM || vector.any { !it.isFinite() }) return null
        val norm = sqrt(vector.sumOf { it.toDouble() * it })
        if (norm < 1e-8 || !norm.isFinite()) return null
        return FloatArray(DIM) { (vector[it] / norm).toFloat() }
    }
    fun similarity(a: FloatArray, b: FloatArray): Double {
        val x = normalize(a) ?: return -1.0
        val y = normalize(b) ?: return -1.0
        return try { x.indices.sumOf { x[it].toDouble() * y[it] }.coerceIn(-1.0, 1.0) }
        finally { x.fill(0f); y.fill(0f) }
    }
    fun usable(e: Evidence): Boolean = e.frames >= MIN_FRAMES && normalize(e.vector)?.let { it.fill(0f); true } == true
    fun consistent(samples: List<FloatArray>): Boolean =
        samples.size == ENROLL_COUNT && samples.all { normalize(it)?.let { n -> n.fill(0f); true } == true } &&
            samples.indices.all { i -> (i + 1 until samples.size).all { j -> similarity(samples[i], samples[j]) >= CONSISTENCY_THRESHOLD } }

    /** Every usable segment must match at least two of three profiles. Missing/short
     * segment evidence is insufficient, never treated as a successful match. */
    fun verify(profile: List<FloatArray>, evidence: List<Evidence>, incomplete: Boolean): Verdict {
        if (!consistent(profile) || incomplete || evidence.isEmpty() || evidence.any { !usable(it) })
            return Verdict.INSUFFICIENT
        return if (evidence.all { e -> profile.count { similarity(it, e.vector) >= MATCH_THRESHOLD } >= 2 })
            Verdict.MATCH else Verdict.NO_MATCH
    }

    /** Longest valid segment for enrollment; compare all other segments to it. */
    fun enrollment(evidence: List<Evidence>, incomplete: Boolean): FloatArray? {
        if (incomplete || evidence.isEmpty() || evidence.any { !usable(it) }) return null
        val best = evidence.maxByOrNull { it.frames } ?: return null
        if (evidence.any { similarity(it.vector, best.vector) < CONSISTENCY_THRESHOLD }) return null
        return normalize(best.vector)
    }
}
