package com.felria.assistant

import kotlin.math.exp
import kotlin.math.sqrt

/** A fast attack and a slower release, independent of frame rate. */
internal class VoiceMotion {
    private var previous = -1L
    private var level = 0f
    var accent = 0f
        private set
    fun reset() { previous = -1L; level = 0f; accent = 0f }
    fun sample(now: Long, amplitude: Float, muted: Boolean): Float {
        if (muted || !amplitude.isFinite()) { reset(); return 0f }
        val dt = if (previous < 0) 32f else (now-previous).coerceIn(0L,500L).toFloat()
        previous = now
        val input = amplitude.coerceIn(0f,1f)
        val target = .62f * sqrt(input) + .38f * input
        val change = target - level
        accent = maxOf(accent * exp(-dt / 95f), change.coerceAtLeast(0f))
        level += change * (1f - exp(-dt / if (change > 0f) 23f else 125f))
        return level
    }
}

internal object VoiceHandoff {
    const val GUARD_MS = 150L
    fun permitted(request: Long, current: Long, live: Boolean, now: Long, deadline: Long,
                  count: Int, limit: Int) = request == current && live && now < deadline && count < limit
}
