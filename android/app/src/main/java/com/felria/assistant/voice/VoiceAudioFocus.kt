package com.felria.assistant.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/** Short speech output ducks other audio, stops on focus loss and releases focus. */
internal class VoiceAudioFocus(context: Context, private val onLost: () -> Unit) {
    private val manager = context.getSystemService(AudioManager::class.java)
    private var held = false
    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener({ change -> if (held && change < 0) { release(); onLost() } },
            Handler(Looper.getMainLooper()))
        .build()
    fun acquire(): Boolean {
        if (held) return true
        held = try { manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED }
            catch (_: RuntimeException) { false }
        return held
    }
    fun release() {
        if (!held) return
        held = false
        try { manager.abandonAudioFocusRequest(request) } catch (_: RuntimeException) {}
    }
}
