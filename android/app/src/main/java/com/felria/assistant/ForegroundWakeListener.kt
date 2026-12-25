package com.felria.assistant

import com.felria.assistant.voice.MicrophoneLease
import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import org.json.JSONObject
import org.vosk.Recognizer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Experimental wake recognition using the existing local English Vosk model, not a
 * dedicated always-on hotword DSP. One explicit foreground session; no file writes,
 * network calls, wake locks, microphone service or automatic execution.
 */
internal class ForegroundWakeListener(
    private val context: Context,
    private val spec: SpeechModelSpec,
    private val calibrated: String?,
    private val calibrate: Boolean,
    private val onState: (String) -> Unit,
    private val onLevel: (Int) -> Unit,
    private val onFinish: (String?, String) -> Unit
) {
    private val canceled = AtomicBoolean(false)
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var worker: Thread? = null

    @SuppressLint("MissingPermission") // runtime permission checked by authenticated UI
    fun start() {
        val task = Thread {
            var result: String? = null
            var message = "Listening session ended. Tap Start to listen again."
            val samples = ShortArray(1600)
            var held = false
            try {
                check(MicrophoneLease.acquire(this))
                held = true
                OfflineSpeechEngine.withInstalledModel(context, spec) { model ->
                    check(!canceled.get())
                    val rate = 16000
                    val minimum = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                    check(minimum > 0)
                    val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate,
                        AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(minimum, 6400))
                    recorder = mic
                    try {
                        check(!canceled.get() && mic.state == AudioRecord.STATE_INITIALIZED)
                        mic.startRecording()
                        check(mic.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                        val deadline = SystemClock.elapsedRealtime() + if (calibrate) 12000L else 180000L
                        var commandDeadline = if (calibrate) deadline else 0L
                        var commandMode = calibrate
                        onState(if (calibrate) "Say Hey FELRIA once, then pause." else "Standby • Say Hey FELRIA")
                        Recognizer(model, rate.toFloat()).use { recognition ->
                            while (!canceled.get() && SystemClock.elapsedRealtime() < deadline) {
                                val n = mic.read(samples, 0, samples.size, AudioRecord.READ_BLOCKING)
                                check(n > 0)
                                if (canceled.get()) break
                                run {
                                    var squares = 0.0
                                    for (i in 0 until n) { val v = samples[i] / 32768.0; squares += v * v }
                                    onLevel((sqrt(squares / n) * 400).toInt().coerceIn(0, 100))
                                }
                                // Vosk's streaming endpoint detects pauses without a fixed six-second recording.
                                val ended = recognition.acceptWaveForm(samples, n)
                                samples.fill(0)
                                val timedOut = commandMode && SystemClock.elapsedRealtime() >= commandDeadline
                                if (!ended && !timedOut) continue
                                val json = if (timedOut && !ended) recognition.finalResult else recognition.result
                                val words = JSONObject(json).optString("text").trim().take(500)
                                if (commandMode) {
                                    if (words.isNotBlank()) {
                                        result = words
                                        break
                                    }
                                    if (timedOut) {
                                        if (calibrate) { message = "No usable calibration phrase. Try again."; break }
                                        // The command window expired; return to standby with a fresh recognizer.
                                        commandMode = false
                                        commandDeadline = 0L
                                        recognition.reset()
                                        onLevel(0)
                                        onState("Standby • Say Hey FELRIA")
                                    }
                                } else {
                                    val command = WakePhrase.command(words, calibrated)
                                    if (command != null) {
                                        if (command.isNotBlank()) { result = command; break }
                                        commandMode = true
                                        commandDeadline = minOf(deadline, SystemClock.elapsedRealtime() + 12000L)
                                        recognition.reset()
                                        onState("Listening • Say your command")
                                    }
                                }
                            }
                        }
                    } finally {
                        try { mic.stop() } catch (_: RuntimeException) {}
                        try { mic.release() } catch (_: RuntimeException) {}
                        recorder = null
                    }
                }
            } catch (_: Exception) {
                result = null
                message = "Offline listener could not start or was interrupted. Check microphone permission and the English model."
            } catch (_: LinkageError) {
                result = null
                message = "Offline speech library is unavailable. Check the Vosk dependency."
            } finally {
                samples.fill(0)
                if (held) MicrophoneLease.release(this)
                worker = null
                if (!canceled.get()) onFinish(result, message)
            }
        }
        worker = task
        task.start()
    }

    fun cancel() {
        canceled.set(true)
        try { recorder?.stop() } catch (_: RuntimeException) {}
        worker?.interrupt()
    }
}
