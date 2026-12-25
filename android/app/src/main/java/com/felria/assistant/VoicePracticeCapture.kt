package com.felria.assistant

import com.felria.assistant.voice.MicrophoneLease
import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max

/** Bounded foreground mic capture. No networking or file writes; cancellation discards audio. */
internal class VoicePracticeCapture(private val onLevel: (Float) -> Unit = {}, private val onComplete: (ByteArray?) -> Unit) {
    private val canceled = AtomicBoolean(false)
    @Volatile private var recorder: AudioRecord? = null

    @SuppressLint("MissingPermission") // caller checks runtime mic permission before starting
    fun start() {
        Thread {
            var audio: AudioRecord? = null
            var result: ByteArray? = null
            val buffer = ShortArray(1024)
            val pcm = ByteBuffer.allocate(VoicePracticeStore.MAX_BYTES).order(ByteOrder.LITTLE_ENDIAN)
            var held = false
            try {
                check(MicrophoneLease.acquire(this))
                held = true
                val rate = VoicePracticeStore.SAMPLE_RATE
                val minBuffer = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                check(minBuffer > 0 && !canceled.get())
                audio = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(minBuffer, 4096))
                recorder = audio
                check(audio.state == AudioRecord.STATE_INITIALIZED && !canceled.get())
                audio.startRecording()
                check(audio.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                var peak = 0
                while (pcm.remaining() >= 2 && !canceled.get()) {
                    val count = audio.read(buffer, 0, minOf(buffer.size, pcm.remaining() / 2), AudioRecord.READ_BLOCKING)
                    check(count > 0)
                    var squares = 0.0
                    for (i in 0 until count) {
                        val normalized = buffer[i] / 32768.0
                        squares += normalized * normalized
                        peak = max(peak, abs(buffer[i].toInt()))
                        pcm.putShort(buffer[i])
                    }
                    if (!canceled.get()) onLevel((kotlin.math.sqrt(squares / count) * 4).toFloat().coerceIn(0f, 1f))
                }
                if (!canceled.get() && pcm.position() >= rate * 2 && peak >= 250) {
                    result = pcm.array().copyOf(pcm.position())
                }
            } catch (_: Exception) {
                result?.fill(0)
                result = null
            } finally {
                try { audio?.stop() } catch (_: Exception) {}
                try { audio?.release() } catch (_: Exception) {}
                recorder = null
                if (held) MicrophoneLease.release(this)
                buffer.fill(0)
                pcm.array().fill(0)
                if (canceled.get()) { result?.fill(0); result = null }
                onComplete(result)
            }
        }.start()
    }

    fun cancel() {
        canceled.set(true)
        try { recorder?.stop() } catch (_: Exception) {}
    }
}

