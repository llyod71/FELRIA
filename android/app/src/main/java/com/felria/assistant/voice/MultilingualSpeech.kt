package com.felria.assistant.voice

import android.content.Context
import android.net.Network
import com.felria.assistant.PrivacyPolicy
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import java.io.File
import java.net.URL
import java.net.HttpURLConnection
import java.security.MessageDigest
import kotlin.math.max

/** Public pinned-revision ONNX pack. Captured PCM stays in RAM. */
internal object MultilingualSpeech {
    private const val revision = "65176e2deb88badc814a94058666cadccc29b61c"
    private const val base = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny/resolve/" + revision + "/"
    private val limits = linkedMapOf("tiny-encoder.int8.onnx" to (12_000_000L..14_000_000L),
        "tiny-decoder.int8.onnx" to (88_000_000L..92_000_000L), "tiny-tokens.txt" to (700_000L..950_000L))
    private const val encoderSha = "d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434"
    private fun dir(c: Context) = File(c.noBackupFilesDir, "multilingual-speech-tiny-v1")
    private fun digest(file: File): String {
        val sha = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buf = ByteArray(65536)
            while (true) { val n = input.read(buf); if (n < 0) break; sha.update(buf, 0, n) }
        }
        return sha.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }
    private fun valid(folder: File, hashes: Boolean): Boolean = runCatching {
        val marker = File(folder, "installed.sha256")
        if (!marker.isFile || marker.length() !in 100L..2048L) return@runCatching false
        val rows = marker.readLines().associate { it.substringBefore(' ') to it.substringAfter(' ') }
        rows.keys == limits.keys && rows["tiny-encoder.int8.onnx"] == encoderSha &&
            limits.all { (name, range) ->
                val file = File(folder, name)
                file.isFile && file.length() in range && rows[name]?.matches(Regex("[a-f0-9]{64}")) == true &&
                    (!hashes || digest(file) == rows[name])
            }
    }.getOrDefault(false)
    fun installed(c: Context) = valid(dir(c), false)
    private fun active(c: Context) = check(!Thread.currentThread().isInterrupted && !PrivacyPolicy.networkLocked(c))
    private fun allowed(url: URL): Boolean = url.protocol == "https" && url.userInfo == null &&
        (url.host == "huggingface.co" || url.host.endsWith(".huggingface.co") ||
            url.host.endsWith(".hf.co") || url.host == "hf.co")
    @Synchronized
    fun install(c: Context, network: Network, progress: (Int) -> Unit) {
        if (valid(dir(c), true)) { progress(100); return }
        active(c)
        check(c.noBackupFilesDir.usableSpace > 230_000_000L)
        val stage = File(c.noBackupFilesDir, "multilingual-stage-" + java.util.UUID.randomUUID())
        check(stage.mkdir())
        var total = 0L
        try {
            for ((name, range) in limits) {
                var url = URL(base + name)
                var conn: HttpURLConnection? = null
                try {
                    for (hop in 0..5) {
                        active(c); check(allowed(url))
                        val client = network.openConnection(url) as HttpURLConnection
                        conn = client
                        client.instanceFollowRedirects = false
                        client.connectTimeout = 20000; client.readTimeout = 20000
                        client.setRequestProperty("Accept-Encoding", "identity")
                        val code = client.responseCode
                        if (code in 300..399) {
                            url = URL(url, checkNotNull(client.getHeaderField("Location")))
                            client.disconnect(); conn = null; continue
                        }
                        check(code == 200); break
                    }
                    val client = checkNotNull(conn)
                    check(client.contentLengthLong <= range.last)
                    val file = File(stage, name)
                    var count = 0L
                    client.inputStream.use { input ->
                        file.outputStream().use { output ->
                            val buf = ByteArray(65536)
                            var last = -1
                            while (true) {
                                active(c)
                                val n = input.read(buf); if (n < 0) break
                                count += n; total += n
                                check(count <= range.last)
                                output.write(buf, 0, n)
                                val pct = (total * 95 / 104_000_000L).toInt().coerceAtMost(95)
                                if (pct != last) { progress(pct); last = pct }
                            }
                        }
                    }
                    check(count in range)
                } finally { conn?.disconnect() }
            }
            active(c)
            File(stage, "installed.sha256").writeText(limits.keys.joinToString("\n") { "$it ${digest(File(stage, it))}" })
            check(valid(stage, true))
            val target = dir(c)
            if (target.exists()) check(target.deleteRecursively())
            check(stage.renameTo(target)); progress(100)
        } finally { stage.deleteRecursively() }
    }
    @Synchronized
    fun remove(c: Context) = !dir(c).exists() || dir(c).deleteRecursively()
    /** No speaker authorization here: only call after capture guard passes. */
    @Synchronized
    fun transcribe(c: Context, audio: FloatArray, language: String): String {
        val folder = dir(c)
        check(valid(folder, true))
        check(audio.size in 6400..480000 && language in setOf("", "en", "hi", "bn"))
        val recognizer = OfflineRecognizer(config = OfflineRecognizerConfig(modelConfig = OfflineModelConfig(
            whisper = OfflineWhisperModelConfig(
                encoder = File(folder, "tiny-encoder.int8.onnx").absolutePath,
                decoder = File(folder, "tiny-decoder.int8.onnx").absolutePath,
                language = language, task = "transcribe"),
            tokens = File(folder, "tiny-tokens.txt").absolutePath,
            modelType = "whisper", numThreads = 2, provider = "cpu", debug = false)))
        try {
            val stream = recognizer.createStream()
            try {
                stream.acceptWaveform(audio, 16000)
                recognizer.decode(stream)
                return recognizer.getResult(stream).text.trim().take(500)
            } finally { stream.release() }
        } finally { recognizer.release() }
    }
}

/** Energy endpoint, not emotion detection. Requires sustained speech-like sound, never decodes silence. */
internal class MultilingualEndpoint(private val mode: PauseMode, private val started: Long) {
    private var floor = .003f
    private var lastVoice = started
    private var voicedFrames = 0
    fun observe(now: Long, rms: Float): Boolean {
        val gate = max(.010f, floor * 3f)
        if (rms > gate) { voicedFrames++; lastVoice = now }
        else floor = (floor * .96f + rms * .04f).coerceIn(.001f, .025f)
        return now - started >= mode.limitMs ||
            (if (enough()) now - lastVoice >= mode.quietMs else now - started >= 8500L)
    }
    fun enough() = voicedFrames >= 6
    fun energy(rms: Float) = ((rms - floor).coerceAtLeast(0f) * 6f).coerceIn(0f, 1f)
}
