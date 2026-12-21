package com.felria.assistant

import android.os.SystemClock

/** Exactly one explicitly approved read-only question, kept in process memory only.
 * A screen rotation or return from Android Internet controls must not require retyping.
 * No periodic timer, disk persistence, service, or credentials. */
internal object PendingResearchQueue {
    data class Entry(val request: ResearchRequest, val createdAt: Long)
    private var entry: Entry? = null
    const val AUTO_RETRY_WINDOW_MS = 30 * 60 * 1000L

    @Synchronized
    fun replace(request: ResearchRequest): Entry = Entry(request, SystemClock.elapsedRealtime()).also { entry = it }

    @Synchronized
    fun peek(): Entry? = entry

    @Synchronized
    fun consume(expected: Entry): ResearchRequest? {
        if (entry !== expected) return null
        entry = null
        return expected.request
    }

    @Synchronized
    fun clear() { entry = null }

    fun requiresReconfirmation(entry: Entry): Boolean =
        SystemClock.elapsedRealtime() - entry.createdAt > AUTO_RETRY_WINDOW_MS
}
