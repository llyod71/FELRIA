package com.felria.assistant.voice

import java.util.concurrent.atomic.AtomicReference

/** One app-process microphone owner. Release only by the holder, after AudioRecord.release(). */
internal object MicrophoneLease {
    private val current = AtomicReference<Any?>(null)
    fun acquire(owner: Any): Boolean = current.compareAndSet(null, owner)
    fun release(owner: Any) { current.compareAndSet(owner, null) }
    fun available(): Boolean = current.get() == null
}
