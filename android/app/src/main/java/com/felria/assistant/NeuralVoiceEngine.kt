package com.felria.assistant

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Performs in-process CPU inference on one worker. No external TTS service, HTTP, files
 * for generated speech, or transcript logging. Only the downloaded public model persists.
 */
internal class NeuralVoiceEngine(private val context: Context) {
    private val app = context.applicationContext
    private val worker = Executors.newSingleThreadExecutor { task -> Thread(task, "felria-neural-voice") }
    private val main = Handler(Looper.getMainLooper())
    private val epoch = AtomicLong()
    private var engine: OfflineTts? = null // Only accessed by worker.
    @Volatile private var closed = false

    class PreparedSpeech(val track: AudioTrack, val frames: Int, val rate: Int, val levels: FloatArray, val intervalMs: Int) {
        private var released = false
        fun milliseconds(): Int = try {
            ((track.playbackHeadPosition.toLong() and 0xffffffffL) * 1000L / rate).toInt()
        } catch (_: RuntimeException) { 0 }
        fun finished(): Boolean = try { (track.playbackHeadPosition.toLong() and 0xffffffffL) >= frames } catch (_: RuntimeException) { true }
        fun release() {
            if (released) return
            released = true
            try { track.stop() } catch (_: RuntimeException) {}
            try { track.release() } catch (_: RuntimeException) {}
            levels.fill(0f)
        }
    }

    fun ready() = !closed && NeuralVoiceModel.installed(app)

    fun submit(text: String, profile: NaturalVoiceProfile, speed: Float, callback: (PreparedSpeech?) -> Unit) {
        if (closed) { callback(null); return }
        val id = epoch.incrementAndGet()
        worker.execute {
            if (closed || epoch.get() != id) return@execute
            val clip = try {
                check(NeuralVoiceModel.installed(app))
                val tts = engine ?: openEngine().also { engine = it }
                if (epoch.get() != id || closed) return@execute
                // Avoid the JNI callback ABI: CodeAssist's synthetic Kotlin lambda
                // lacks the typed invoke(float[]) bridge looked up by Sherpa 1.12.34.
                // A missing JNI method caused ART to abort rather than throw a recoverable error.
                // We already play only complete PCM; callback-free generation preserves that
                // behavior. Cancellation invalidates the epoch; stale audio is wiped below.
                val audio = tts.generate(text, sid = profile.speakerId, speed = speed.coerceIn(.88f, 1.12f))
                try {
                    if (epoch.get() != id || closed) return@execute
                    prepare(audio.samples, audio.sampleRate)
                } finally { audio.samples.fill(0f) }
            } catch (_: Exception) {
                releaseEngine()
                null
            } catch (_: LinkageError) {
                releaseEngine()
                null
            } catch (_: OutOfMemoryError) {
                releaseEngine()
                null
            }
            main.post {
                if (closed || epoch.get() != id) clip?.release()
                else callback(clip)
            }
        }
    }

    private fun openEngine(): OfflineTts {
        val dir = NeuralVoiceModel.directory(app)
        fun path(name: String) = File(dir, name).absolutePath
        val kokoro = OfflineTtsKokoroModelConfig(
            model = path("model.int8.onnx"),
            voices = path("voices.bin"),
            tokens = path("tokens.txt"),
            dataDir = path("espeak-ng-data"),
            lexicon = path("lexicon-us-en.txt") + "," + path("lexicon-zh.txt")
        )
        return OfflineTts(config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(kokoro = kokoro, numThreads = 2, debug = false, provider = "cpu"),
            maxNumSentences = 2, silenceScale = 0.7f
        ))
    }

    private fun prepare(samples: FloatArray, sampleRate: Int): PreparedSpeech {
        check(sampleRate in 16000..48000)
        check(samples.size in (sampleRate / 8)..(sampleRate * 55))
        val pcm = ShortArray(samples.size)
        val intervalMs = 40
        val step = sampleRate * intervalMs / 1000
        val levels = FloatArray((samples.size + step - 1) / step)
        var clipped = 0
        var peak = 0f
        try {
            for (i in samples.indices) {
                val v = samples[i]
                check(v.isFinite())
                val a = abs(v)
                if (a > .98f) clipped++
                if (a > peak) peak = a
            }
            // Reject failed inference producing near-silence or rail-pinned garbage.
            check(peak > 0.015f && clipped.toDouble() / samples.size < .08)
            // Gentle peak normalization and eight-millisecond fades avoid harsh transitions.
            // No pitch shifting, compression or synthetic gender/age conversion.
            val gain = (.88f / peak).coerceIn(.5f, 1.6f)
            val fade = (sampleRate * .008f).toInt().coerceAtLeast(1)
            for (i in samples.indices) {
                val envelope = minOf(1f, i.toFloat() / fade, (samples.lastIndex - i).toFloat() / fade)
                pcm[i] = (samples[i].times(gain * envelope).coerceIn(-1f, 1f) * 32767f).toInt().toShort()
            }
            var maxRms = 0f
            for (i in levels.indices) {
                val start = i * step
                val end = minOf(start + step, samples.size)
                var sum = 0.0
                for (j in start until end) {
                    val v = pcm[j] / 32768.0
                    sum += v * v
                }
                levels[i] = sqrt(sum / (end - start)).toFloat()
                maxRms = maxOf(maxRms, levels[i])
            }
            check(maxRms > .001f)
            for (i in levels.indices) {
                val normalized = (levels[i] / maxRms).coerceIn(0f, 1f)
                levels[i] = if (normalized < .035f) 0f else sqrt(normalized)
            }
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size * 2)
                .build()
            try {
                check(track.state != AudioTrack.STATE_UNINITIALIZED)
                check(track.write(pcm, 0, pcm.size) == pcm.size)
                check(track.state == AudioTrack.STATE_INITIALIZED)
                return PreparedSpeech(track, pcm.size, sampleRate, levels, intervalMs)
            } catch (t: Throwable) {
                track.release()
                throw t
            }
        } finally { pcm.fill(0) }
    }

    fun cancel() { epoch.incrementAndGet() }

    fun unload() {
        cancel()
        if (!closed) worker.execute { releaseEngine() }
    }

    fun removeModel(callback: (Boolean) -> Unit) {
        cancel()
        if (closed) { callback(false); return }
        worker.execute {
            releaseEngine()
            val result = try { NeuralVoiceModel.remove(app) } catch (_: Exception) { false }
            main.post { if (!closed) callback(result) }
        }
    }

    fun close() {
        cancel()
        closed = true
        worker.execute { releaseEngine() }
        worker.shutdown()
    }

    private fun releaseEngine() {
        val tts = engine
        engine = null
        try { tts?.release() } catch (_: Exception) {} catch (_: LinkageError) {}
    }
}

