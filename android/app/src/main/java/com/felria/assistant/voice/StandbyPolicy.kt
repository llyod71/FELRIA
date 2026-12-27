package com.felria.assistant.voice

/** Only the partial result snapshots are throttled. Every audio frame reaches the recognizer. */
internal class StandbyPolicy(private val strict:Boolean) {
    private var next = 0L
    private var activeUntil = -1L
    private var last = -1L
    fun poll(now:Long, rms:Float):Boolean {
        if(strict) return false
        if(rms.isFinite() && rms >= .006f) {
            if(now > activeUntil) next = minOf(next,now)
            activeUntil = now + 1600L
        }
        if(now < next || (last >= 0 && now-last < 150)) return false
        next = now + if(now <= activeUntil) 150L else 640L
        last = now
        return true
    }
    companion object {
        fun minutes(value:Int) = if(value in setOf(15,30,60,120)) value else 120
        fun canSignal(active:Boolean, allowed:Boolean, now:Long, until:Long) =
            active && allowed && now < until
    }
}
