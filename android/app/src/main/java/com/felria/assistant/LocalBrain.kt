package com.felria.assistant

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import dev.ffmpegkit.llama.Llama
import dev.ffmpegkit.llama.LlamaConfig
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * One in-process CPU model, one worker. Only the explicitly approved model file
 * is downloaded. Prompts and replies are never submitted to an HTTP endpoint.
 * No model output can call a device tool. Native inference is bounded in tokens;
 * cancellation discards output and releases the model when inference returns.
 */
internal object LocalBrain {
    const val MODEL_URL = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/872f8a96064a1242ac3a3359cad77c3042548405/qwen2.5-0.5b-instruct-q4_k_m.gguf"
    const val MODEL_SHA = "74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db"
    private const val MAX_BYTES = 520_000_000L
    private const val MIN_BYTES = 450_000_000L
    private const val STORAGE_REQUIRED = 750_000_000L
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "felria-local-brain").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    private val active = AtomicBoolean(false)
    private val epoch = AtomicLong(0)
    @Volatile private var transfer: HttpURLConnection? = null

    private fun directory(c: Context) = File(c.noBackupFilesDir, "local-brain")
    private fun file(c: Context) = File(directory(c), "verified-q4.gguf")
    private fun prefs(c: Context) = c.getSharedPreferences("local_brain_verified_v1", Context.MODE_PRIVATE)
    fun supported() = Build.SUPPORTED_64_BIT_ABIS.contains("arm64-v8a")
    fun busy() = active.get()
    fun installed(c: Context): Boolean {
        val f = file(c)
        return f.isFile && f.length() in MIN_BYTES..MAX_BYTES &&
            prefs(c).getString("sha", null) == MODEL_SHA &&
            prefs(c).getLong("length", -1L) == f.length() &&
            prefs(c).getLong("modified", -1L) == f.lastModified()
    }
    fun remove(c: Context): Boolean {
        if (busy()) return false
        prefs(c).edit().clear().commit()
        val f = file(c)
        return (!f.exists() || f.delete())
    }
    fun cancel() {
        epoch.incrementAndGet()
        // Native decoding cannot be forcibly interrupted; do not race releaseModel.
        // A network transfer can be interrupted safely.
        transfer?.disconnect()
    }

    private fun <T> start(done: (Result<T>) -> Unit, operation: (Long) -> T): Boolean {
        if (!active.compareAndSet(false, true)) return false
        val id = epoch.incrementAndGet()
        worker.execute {
            val result = try {
                check(epoch.get() == id)
                Result.success(operation(id))
            } catch (e: Exception) { Result.failure(e) }
              catch (e: LinkageError) { Result.failure(e) }
              catch (e: OutOfMemoryError) { Result.failure(e) }
            finally { active.set(false) }
            main.post { if (epoch.get() == id) done(result) }
        }
        return true
    }

    private fun verifyCurrent(id: Long) { check(epoch.get() == id) { "Canceled" } }

    /** Redirect only to known HTTPS model distribution hosts, without credentials. */
    private fun openDownload(id: Long): HttpURLConnection {
        var url = URL(MODEL_URL)
        repeat(7) {
            verifyCurrent(id)
            val host = url.host.lowercase()
            check(url.protocol == "https" && url.userInfo == null &&
                (host == "huggingface.co" || host.endsWith(".huggingface.co") ||
                 host == "hf.co" || host.endsWith(".hf.co") || host.endsWith(".xethub.hf.co")))
            val con = url.openConnection() as HttpURLConnection
            transfer = con
            con.instanceFollowRedirects = false
            con.connectTimeout = 20000
            con.readTimeout = 30000
            con.setRequestProperty("Accept-Encoding", "identity")
            val status = con.responseCode
            if (status in listOf(301, 302, 303, 307, 308)) {
                val target = con.getHeaderField("Location")
                con.disconnect()
                transfer = null
                check(!target.isNullOrBlank())
                url = URL(url, target)
            } else {
                check(status == 200) { "Download unavailable" }
                return con
            }
        }
        error("Too many download redirects")
    }

    fun install(c: Context, source: Uri?, onProgress: (Int) -> Unit, done: (Result<Unit>) -> Unit): Boolean {
        val app = c.applicationContext
        return start(done) { id ->
            check(supported()) { "64-bit ARM required" }
            check(app.noBackupFilesDir.usableSpace > STORAGE_REQUIRED) { "Not enough free storage" }
            val dir = directory(app)
            check(dir.isDirectory || dir.mkdirs())
            val stage = File(dir, "model.download")
            val target = file(app)
            if (stage.exists()) check(stage.delete())
            try {
                val input: InputStream = if (source != null) {
                    check(source.scheme == "content")
                    app.contentResolver.openInputStream(source) ?: error("Cannot open chosen model")
                } else {
                    check(!PrivacyPolicy.networkLocked(app)) { "Network lockdown" }
                    openDownload(id).inputStream
                }
                val digest = MessageDigest.getInstance("SHA-256")
                var size = 0L
                var lastPercent = -1
                input.buffered(131072).use { stream ->
                    stage.outputStream().use { output ->
                        val buffer = ByteArray(131072)
                        while (true) {
                            verifyCurrent(id)
                            if (source == null) check(!PrivacyPolicy.networkLocked(app))
                            val read = stream.read(buffer)
                            if (read < 0) break
                            size += read
                            check(size <= MAX_BYTES) { "Model exceeds size limit" }
                            digest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                            val percent = (size * 100 / 491_000_000L).toInt().coerceIn(0, 99)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                main.post { if (epoch.get() == id) onProgress(percent) }
                            }
                        }
                        output.fd.sync()
                    }
                }
                verifyCurrent(id)
                val actual = digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
                check(size in MIN_BYTES..MAX_BYTES && actual == MODEL_SHA) { "Model integrity verification failed" }
                // Same-directory rename replaces the file atomically on Android.
                check(stage.renameTo(target)) { "Could not install model" }
                check(prefs(app).edit().putString("sha", MODEL_SHA).putLong("length", target.length())
                    .putLong("modified", target.lastModified()).commit())
            } finally {
                transfer?.disconnect()
                transfer = null
                stage.delete()
            }
        }
    }

    fun generate(c: Context, system: String, prompt: String, done: (Result<String>) -> Unit): Boolean {
        val app = c.applicationContext
        return start(done) { id ->
            check(supported() && installed(app)) { "Verified model is missing" }
            val memory = ActivityManager.MemoryInfo()
            app.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
            check(!memory.lowMemory && memory.availMem >= 900_000_000L) { "Available memory is too low" }
            runBlocking {
                verifyCurrent(id)
                val model = Llama.loadModel(file(app).absolutePath, LlamaConfig(contextSize = 1024, threads = 3))
                try {
                    verifyCurrent(id)
                    val result = Llama.complete(model, prompt = prompt, systemPrompt = system, maxTokens = 144)
                    verifyCurrent(id)
                    // Drop special chat-control strings; treat remaining text as inert UI content.
                    val out = result.text.replace(Regex("<\\|[^<>]{1,80}\\|>"), "").trim().take(1800)
                    check(out.isNotBlank()) { "Empty model response" }
                    out
                } finally { Llama.releaseModel(model) }
            }
        }
    }
}
