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

/** Local streaming recognition; wake grammar is separate from multi-segment speech.
 * Microphone/model lease is released BEFORE the reviewed result is delivered. */
internal class LocalSpeechStream(
    private val context: Context,
    private val model: SpeechModelSpec,
    private val grammar: String? = null,
    private val limitMs: Long,
    private val keepRunning: () -> Boolean = { true },
    private val accept: (String) -> Boolean = { it.isNotBlank() },
    private val onReady: () -> Unit = {},
    private val onLevel: (Float) -> Unit = {},
    private val pauseMode: PauseMode = PauseMode.BALANCED,
    private val onPartial: (String) -> Unit = {},
    private val speakerProfile: List<FloatArray>? = null,
    private val multilingualLanguage: String? = null,
    private val onDecoding: () -> Unit = {},
    private val onEnrollment: ((FloatArray?) -> Unit)? = null,
    private val strictWake: Boolean = false,
    private val onComplete: (String?, String) -> Unit
) {
    private val cancelled = AtomicBoolean(false)
    private val finishing = AtomicBoolean(false)
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var worker: Thread? = null

    @SuppressLint("MissingPermission")
    fun start() {
        val task = Thread({
            var result: String? = null
            var reason = "No speech recognized. Try again or choose another language."
            val samples = ShortArray(1280) // 80 ms at 16 kHz
            var held = false
            val evidence = mutableListOf<SpeakerMatch.Evidence>()
            var incomplete = false
            var enrolled: FloatArray? = null
            val multilingual = multilingualLanguage != null && grammar == null && onEnrollment == null
            val pcm = if (multilingual) FloatArray(480000) else null
            var pcmCount = 0
            var decodeMultilingual = false
            val protected = speakerProfile != null || onEnrollment != null
            var voicedSinceFinal = 0
            fun collect(json: JSONObject): String {
                val words = json.optString("text").trim()
                if (protected && (words.isNotBlank() || (multilingual && (json.has("spk") || voicedSinceFinal >= 3)))) {
                    val array = json.optJSONArray("spk")
                    val frames = json.optInt("spk_frames", 0)
                    if (array == null || array.length() != SpeakerMatch.DIM || evidence.size >= 24) incomplete = true
                    else {
                        val vector = FloatArray(SpeakerMatch.DIM) { array.optDouble(it, Double.NaN).toFloat() }
                        evidence.add(SpeakerMatch.Evidence(vector, frames))
                    }
                }
                voicedSinceFinal = 0
                return words
            }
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
                        val speaker = if (protected) OwnerSpeakerModel.open(context) else null
                        try {
                        val recognizer = if (grammar == null) Recognizer(localModel, rate.toFloat())
                            else Recognizer(localModel, rate.toFloat(), grammar)
                        recognizer.use { r ->
                            if (speaker != null) r.setSpeakerModel(speaker)
                            mic.startRecording()
                            check(mic.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                            onReady()
                            val started = SystemClock.elapsedRealtime()
                            val until = started + limitMs
                            val endpoint = TurnEndpoint(pauseMode, started)
                            val multiEndpoint = MultilingualEndpoint(pauseMode, started)
                            val transcript = TurnTranscript()
                            val candidate = StandbyCandidate()
                            val standbyPolicy = StandbyPolicy(strictWake)
                            var nextGuard = 0L
                            var nextPartial = 0L
                            var preview = ""
                            var partial = ""
                            var allowed = true
                            while (!cancelled.get() && !finishing.get() && SystemClock.elapsedRealtime() < until) {
                                val before = SystemClock.elapsedRealtime()
                                if (before >= nextGuard) {
                                    if (!keepRunning()) { allowed = false; reason = "Listener paused by power or permission policy."; break }
                                    nextGuard = before + 1000L
                                }
                                val n = mic.read(samples, 0, samples.size, AudioRecord.READ_BLOCKING)
                                if (cancelled.get()) break
                                check(n > 0)
                                var rms = 0f
                                run {
                                    var sum = 0.0
                                    for (i in 0 until n) {
                                        val sample = samples[i] / 32768.0
                                        sum += sample * sample
                                    }
                                    rms = sqrt(sum / n).toFloat()
                                }
                                if (pcm != null) {
                                    if (rms > .010f) voicedSinceFinal++
                                    val keep = minOf(n, pcm.size - pcmCount)
                                    for (i in 0 until keep) pcm[pcmCount + i] = samples[i] / 32768f
                                    pcmCount += keep
                                }
                                val end = r.acceptWaveForm(samples, n)
                                samples.fill(0)
                                val now = SystemClock.elapsedRealtime()
                                if (grammar != null) {
                                    if (end) {
                                        val words = JSONObject(r.result).optString("text").trim().take(500)
                                        if (accept(words) && now < until && keepRunning() && !cancelled.get()) { result = words; break }
                                        candidate.reset()
                                        r.reset()
                                    } else if (standbyPolicy.poll(now,rms)) {
                                        val phrase = JSONObject(r.partialResult).optString("partial").trim().take(500)
                                        if (candidate.observe(now, if (accept(phrase)) phrase else "", rms)
                                            && now < until && keepRunning() && !cancelled.get()) {
                                            result = phrase
                                            break
                                        }
                                    }
                                    continue
                                }
                                var finalized = false
                                if (end) {
                                    val words = collect(JSONObject(r.result))
                                    if (words.isNotBlank()) { transcript.add(words); finalized = true }
                                    partial = ""
                                } else if (now >= nextPartial) {
                                    partial = JSONObject(r.partialResult).optString("partial").trim().take(500)
                                    nextPartial = now + 160L
                                }
                                val combined = transcript.preview(partial)
                                if (combined != preview) { preview = combined; if (!protected && !multilingual) onPartial(combined) }
                                if (multilingual) {
                                    onLevel(multiEndpoint.energy(rms))
                                    if (multiEndpoint.observe(now, rms) || pcmCount >= 480000) break
                                } else {
                                    onLevel(endpoint.energy(rms))
                                    if (endpoint.observe(now, rms, partial, finalized, combined) || transcript.fullLimit()) break
                                }
                            }
                            if (grammar != null && result == null && allowed && !cancelled.get())
                                reason = "Standby time limit reached"
                            if (grammar == null && !cancelled.get() && allowed && keepRunning()) {
                                transcript.add(collect(JSONObject(r.finalResult)))
                                val words = transcript.full()
                                if (onEnrollment != null) {
                                    enrolled = SpeakerMatch.enrollment(evidence, incomplete)
                                } else if (speakerProfile != null) {
                                    when (SpeakerMatch.verify(speakerProfile, evidence, incomplete)) {
                                        SpeakerMatch.Verdict.MATCH -> {
                                            if (multilingual) decodeMultilingual = multiEndpoint.enough()
                                            else if (accept(words)) result = words
                                        }
                                        SpeakerMatch.Verdict.NO_MATCH -> reason = "Voice did not match the enrolled owner."
                                        SpeakerMatch.Verdict.INSUFFICIENT -> reason = "Not enough clear owner speech. Speak a longer sentence."
                                    }
                                } else if (multilingual) decodeMultilingual = multiEndpoint.enough()
                                else if (accept(words)) result = words
                            }
                            if (grammar != null && result == null && reason.startsWith("No speech"))
                                reason = "Standby session ended."
                        }
                        } finally { speaker?.close() }
                    } finally {
                        try { mic.stop() } catch (_: RuntimeException) {}
                        try { mic.release() } catch (_: RuntimeException) {}
                        recorder = null
                    }
                }
                // Do not run neural inference until the recorder and Vosk have been released.
                if (decodeMultilingual && pcm != null && !cancelled.get() && keepRunning()) {
                    onDecoding()
                    val audio = pcm.copyOf(pcmCount)
                    try {
                        val words = MultilingualSpeech.transcribe(context, audio, multilingualLanguage!!)
                        if (!cancelled.get() && keepRunning() && accept(words)) result = words
                    } finally { audio.fill(0f) }
                }
            } catch (_: Exception) { result = null; reason = "Microphone or offline model unavailable. Try again." }
            catch (_: LinkageError) { result = null; reason = "The offline speech library could not load." }
            finally {
                samples.fill(0)
                pcm?.fill(0f)
                evidence.forEach { it.vector.fill(0f) }
                speakerProfile?.forEach { it.fill(0f) }
                if (cancelled.get()) { enrolled?.fill(0f); enrolled = null }
                if (held) MicrophoneLease.release(this)
                worker = null
                if (onEnrollment != null) onEnrollment.invoke(enrolled)
                onComplete(if (cancelled.get()) null else result, if (cancelled.get()) "Stopped." else reason)
            }
        }, if (grammar == null) "felria-local-speech" else "felria-wake")
        worker = task
        task.start()
    }

    /** Finish after the current audio frame, then flush Vosk and review. No command runs yet. */
    fun finish() { if (grammar == null && !cancelled.get()) finishing.set(true) }

    fun stop() {
        cancelled.set(true)
        try { recorder?.stop() } catch (_: RuntimeException) {}
        worker?.interrupt()
    }
}
