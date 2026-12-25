package com.felria.assistant.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import com.felria.assistant.OfflineSpeechEngine
import com.felria.assistant.SpeechModelSpec
import org.json.JSONObject
import org.vosk.Recognizer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.sqrt

/** Streaming, local recognition: wake grammar or one conversational utterance.
 * The microphone/model lease is released BEFORE completion is delivered. */
internal class LocalSpeechStream(
    private val context: Context,
    private val model: SpeechModelSpec,
    private val grammar: String? = null,
    private val limitMs: Long,
    private val keepRunning: () -> Boolean = { true },
    private val accept: (String) -> Boolean = { it.isNotBlank() },
    private val onReady: () -> Unit = {},
    private val onLevel: (Float) -> Unit = {},
    private val onComplete: (String?, String) -> Unit
) {
    private val cancelled = AtomicBoolean(false)
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var worker: Thread? = null

    @SuppressLint("MissingPermission") // verified by activity or foreground service
    fun start() {
        val task = Thread({
            var result: String? = null
            var reason = "No speech recognized."
            val samples = ShortArray(1600)
            var held = false
            try {
                check(!cancelled.get() && MicrophoneLease.acquire(this)) { "Microphone busy" }
                held = true
                OfflineSpeechEngine.withInstalledModel(context, model) { localModel ->
                    check(!cancelled.get() && keepRunning())
                    val rate = 16000
                    val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                    check(min > 0)
                    val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate,
                        AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(min, 6400))
                    recorder = mic
                    try {
                        check(mic.state == AudioRecord.STATE_INITIALIZED && !cancelled.get())
                        val recognizer = if (grammar == null) Recognizer(localModel, rate.toFloat())
                            else Recognizer(localModel, rate.toFloat(), grammar)
                        recognizer.use { r ->
                            mic.startRecording()
                            check(mic.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                            onReady()
                            val until = SystemClock.elapsedRealtime() + limitMs
                            var nextGuard = 0L
                            var loudAt = 0L
                            while (!cancelled.get() && SystemClock.elapsedRealtime() < until) {
                                val now = SystemClock.elapsedRealtime()
                                if (now >= nextGuard) {
                                    if (!keepRunning()) { reason = "Listener paused by power or permission policy."; break }
                                    nextGuard = now + 2000L
                                }
                                val n = mic.read(samples, 0, samples.size, AudioRecord.READ_BLOCKING)
                                check(n > 0)
                                if (cancelled.get()) break
                                if (grammar == null) {
                                    var sum = 0.0
                                    for (i in 0 until n) {
                                        val sample = samples[i] / 32768.0
                                        sum += sample * sample
                                    }
                                    val energy = sqrt(sum / n)
                                    if (energy > .012) loudAt = now
                                    onLevel((energy * 5).toFloat().coerceIn(0f, 1f))
                                }
                                val end = r.acceptWaveForm(samples, n)
                                samples.fill(0)
                                if (end) {
                                    val words = JSONObject(r.result).optString("text").trim().take(500)
                                    if (accept(words)) { result = words; break }
                                    if (grammar != null) r.reset()
                                }
                                // In conversational mode, a quiet pause after speech ends the turn.
                                if (grammar == null && loudAt > 0 && now - loudAt >= 1200L) {
                                    val words = JSONObject(r.finalResult).optString("text").trim().take(500)
                                    if (accept(words)) { result = words; break }
                                    loudAt = 0L
                                    r.reset()
                                }
                            }
                            if (result == null && grammar == null && !cancelled.get() && keepRunning()) {
                                val words = JSONObject(r.finalResult).optString("text").trim().take(500)
                                if (accept(words)) result = words
                            }
                            if (grammar != null && result == null && reason == "No speech recognized.")
                                reason = "Standby session ended."
                        }
                    } finally {
                        try { mic.stop() } catch (_: RuntimeException) {}
                        try { mic.release() } catch (_: RuntimeException) {}
                        recorder = null
                    }
                }
            } catch (_: Exception) { result = null; reason = "Microphone or offline model unavailable. Try again." }
            catch (_: LinkageError) { result = null; reason = "The offline speech library could not load." }
            finally {
                samples.fill(0)
                if (held) MicrophoneLease.release(this)
                worker = null
                onComplete(if (cancelled.get()) null else result, if (cancelled.get()) "Stopped." else reason)
            }
        }, if (grammar == null) "felria-local-speech" else "felria-wake")
        worker = task
        task.start()
    }
    fun stop() {
        cancelled.set(true)
        try { recorder?.stop() } catch (_: RuntimeException) {}
        worker?.interrupt()
    }
}
