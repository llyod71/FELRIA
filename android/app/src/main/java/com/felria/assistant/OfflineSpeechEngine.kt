package com.felria.assistant

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipInputStream
import javax.net.ssl.HttpsURLConnection

/** Fixed, Apache-2.0 Vosk model catalog. Only public model downloads use a network. */
internal enum class SpeechModelSpec(val id: String, val label: String, val approxMb: Int, val sha256: String) {
    EN_IN("vosk-model-small-en-in-0.4", "English (India)", 36, "20663dcac4d5cb783a579c54d98339344a688e4ec6e1b4a4b059fd1235454cc7"),
    EN_US("vosk-model-small-en-us-0.15", "English (US)", 40, "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498"),
    HI("vosk-model-small-hi-0.22", "हिन्दी / Hindi", 42, "7c50a10866889f0ac21d912c20537a055a597ed09fc1d3e5bcd798f9f0017e48");
    val url: String get() = "https://alphacephei.com/vosk/models/" + id + ".zip"
}

/**
 * Model assets contain no user recordings. Installed models and temporary downloads stay
 * in app-private, no-backup storage. Native recognition receives only foreground PCM.
 */
internal object OfflineSpeechEngine {
    private const val MAX_COMPRESSED = 80L * 1024 * 1024
    private const val MAX_EXPANDED = 250L * 1024 * 1024
    private const val MAX_FILES = 2500
    private val busy = AtomicBoolean(false)

    private fun root(ctx: Context) = File(ctx.noBackupFilesDir, "offline-speech-models-v1")
    private fun folder(ctx: Context, model: SpeechModelSpec) = File(root(ctx), model.id)
    private fun ready(dir: File) = File(dir, ".felria-ready.json")
    private fun structurallyValid(dir: File): Boolean =
        File(dir, "am/final.mdl").isFile &&
            File(dir, "conf/model.conf").isFile &&
            (File(dir, "graph/HCLr.fst").isFile || File(dir, "graph/HCLG.fst").isFile)

    fun installed(ctx: Context, model: SpeechModelSpec): Boolean {
        val dir = folder(ctx, model)
        return dir.isDirectory && ready(dir).isFile && structurallyValid(dir)
    }

    fun install(ctx: Context, model: SpeechModelSpec, network: Network, progress: (Int) -> Unit = {}) {
        check(busy.compareAndSet(false, true)) { "Speech engine busy" }
        val base = root(ctx)
        val stage = File(base, ".stage-" + UUID.randomUUID().toString())
        try {
            check(!PrivacyPolicy.networkLocked(ctx) && !Thread.currentThread().isInterrupted)
            val caps = ctx.getSystemService(ConnectivityManager::class.java).getNetworkCapabilities(network) ?: error("No network")
            check(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
            if (installed(ctx, model)) { progress(100); return }
            check(base.isDirectory || base.mkdirs())
            // Previous interrupted install folders contain only public artifacts.
            base.listFiles()?.filter { it.name.startsWith(".stage-") }?.forEach { it.deleteRecursively() }
            check(base.usableSpace >= MAX_COMPRESSED + MAX_EXPANDED + 20L * 1024 * 1024) { "Not enough free storage" }
            check(stage.mkdirs())
            val zip = File(stage, "model.zip")
            val digest = download(ctx, network, model, zip, progress)
            progress(90)
            check(digest == model.sha256) { "Model archive digest mismatch" }
            val content = File(stage, "content")
            check(content.mkdirs())
            unpack(zip, content, model)
            val extracted = File(content, model.id)
            check(structurallyValid(extracted))
            check(!PrivacyPolicy.networkLocked(ctx) && !Thread.currentThread().isInterrupted)
            ready(extracted).writeText(JSONObject().put("version", 1).put("id", model.id)
                .put("source", model.url).put("downloadSha256", digest)
                .put("license", "Apache-2.0").toString())
            val target = folder(ctx, model)
            if (target.exists()) check(target.deleteRecursively())
            check(extracted.renameTo(target)) { "Model could not be activated" }
            progress(100)
        } finally {
            stage.deleteRecursively()
            busy.set(false)
        }
    }

    /** Local approved archive import only. Never accepts arbitrary code or unidentified models. */
    fun importArchive(ctx: Context, model: SpeechModelSpec, uri: Uri) {
        check(busy.compareAndSet(false, true)) { "Speech engine busy" }
        val base = root(ctx)
        val stage = File(base, ".stage-" + UUID.randomUUID().toString())
        try {
            check(uri.scheme == "content" && !Thread.currentThread().isInterrupted)
            check(base.isDirectory || base.mkdirs())
            check(base.usableSpace >= MAX_COMPRESSED + MAX_EXPANDED + 20L * 1024 * 1024)
            check(stage.mkdirs())
            val zip = File(stage, "model.zip")
            val hash = MessageDigest.getInstance("SHA-256")
            var total = 0L
            requireNotNull(ctx.contentResolver.openInputStream(uri)).use { input ->
                FileOutputStream(zip).use { out ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        check(!Thread.currentThread().isInterrupted)
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        check(total <= MAX_COMPRESSED)
                        out.write(buf, 0, n)
                        hash.update(buf, 0, n)
                    }
                    out.fd.sync()
                }
            }
            val digest = hash.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
            check(total > 0 && digest == model.sha256) { "Unapproved archive" }
            val content = File(stage, "content")
            check(content.mkdirs())
            unpack(zip, content, model)
            val extracted = File(content, model.id)
            check(structurallyValid(extracted) && !Thread.currentThread().isInterrupted)
            ready(extracted).writeText(JSONObject().put("version", 1).put("id", model.id)
                .put("source", "verified local import").put("downloadSha256", digest).put("license", "Apache-2.0").toString())
            val target = folder(ctx, model)
            if (installed(ctx, model)) return
            if (target.exists()) check(target.deleteRecursively())
            check(extracted.renameTo(target))
        } finally {
            stage.deleteRecursively()
            busy.set(false)
        }
    }

    private fun download(ctx: Context, network: Network, model: SpeechModelSpec, dest: File, progress: (Int) -> Unit): String {
        val conn = network.openConnection(URL(model.url)) as HttpsURLConnection
        conn.connectTimeout = 12000
        conn.readTimeout = 15000
        conn.instanceFollowRedirects = false
        conn.requestMethod = "GET"
        conn.setRequestProperty("User-Agent", "FELRIA/0.9.0 (https://github.com/llyod71/FELRIA)")
        val hash = MessageDigest.getInstance("SHA-256")
        try {
            check(!PrivacyPolicy.networkLocked(ctx) && !Thread.currentThread().isInterrupted)
            check(conn.responseCode == 200) { "Model server unavailable" }
            val advertised = conn.contentLengthLong
            check(advertised < 0 || advertised in 1..MAX_COMPRESSED)
            var total = 0L
            var lastProgress = -1
            conn.inputStream.use { input ->
                FileOutputStream(dest).use { out ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        check(!PrivacyPolicy.networkLocked(ctx) && !Thread.currentThread().isInterrupted)
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        check(total <= MAX_COMPRESSED)
                        out.write(buf, 0, n)
                        hash.update(buf, 0, n)
                        val estimated = if (advertised > 0) advertised else model.approxMb * 1024L * 1024
                        val percent = (total * 89 / estimated.coerceAtLeast(1L)).toInt().coerceIn(0, 89)
                        if (percent != lastProgress) { lastProgress = percent; progress(percent) }
                    }
                    check(total > 0 && (advertised < 0 || advertised == total))
                    out.fd.sync()
                }
            }
            return hash.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
        } finally { conn.disconnect() }
    }

    private fun unpack(zip: File, base: File, model: SpeechModelSpec) {
        val prefix = base.canonicalPath + File.separator
        var total = 0L
        var entries = 0
        val seen = HashSet<String>()
        ZipInputStream(zip.inputStream().buffered()).use { input ->
            val buf = ByteArray(32 * 1024)
            while (true) {
                check(!Thread.currentThread().isInterrupted)
                val entry = input.nextEntry ?: break
                val name = entry.name
                check(++entries <= MAX_FILES && name.length <= 512 && !name.contains('\\') && !name.startsWith("/"))
                check(name == model.id + "/" || name.startsWith(model.id + "/"))
                check(name.split('/').none { it == ".." || it == "." })
                val output = File(base, name)
                check(output.canonicalPath.startsWith(prefix) && seen.add(output.canonicalPath))
                if (entry.isDirectory) {
                    check(output.isDirectory || output.mkdirs())
                } else {
                    check(output.parentFile?.let { it.isDirectory || it.mkdirs() } == true)
                    check(!output.exists())
                    output.outputStream().buffered().use { out ->
                        while (true) {
                            check(!Thread.currentThread().isInterrupted)
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            check(total <= MAX_EXPANDED)
                            out.write(buf, 0, n)
                        }
                    }
                }
                input.closeEntry()
            }
        }
    }

    /** No Context network access, no speech-service delegation, no transcript logging or storage. */
    fun transcribe(ctx: Context, model: SpeechModelSpec, audio: ByteArray): String {
        check(busy.compareAndSet(false, true)) { "Speech engine busy" }
        val chunk = ByteArray(4096)
        try {
            require(audio.size in 2..VoicePracticeStore.MAX_BYTES && audio.size % 2 == 0)
            check(installed(ctx, model) && !Thread.currentThread().isInterrupted)
            LibVosk.setLogLevel(LogLevel.WARNINGS)
            val parts = mutableListOf<String>()
            Model(folder(ctx, model).absolutePath).use { m ->
                Recognizer(m, VoicePracticeStore.SAMPLE_RATE.toFloat()).use { recognizer ->
                    var at = 0
                    while (at < audio.size) {
                        check(!Thread.currentThread().isInterrupted)
                        val n = minOf(chunk.size, audio.size - at)
                        audio.copyInto(chunk, 0, at, at + n)
                        if (recognizer.acceptWaveForm(chunk, n)) {
                            val part = JSONObject(recognizer.result).optString("text").trim()
                            if (part.isNotEmpty()) parts.add(part)
                        }
                        at += n
                        chunk.fill(0)
                    }
                    check(!Thread.currentThread().isInterrupted)
                    val last = JSONObject(recognizer.finalResult).optString("text").trim()
                    if (last.isNotEmpty()) parts.add(last)
                }
            }
            return parts.joinToString(" ").take(1000)
        } finally {
            chunk.fill(0)
            audio.fill(0)
            busy.set(false)
        }
    }

    /** Share the existing verified model and exclusive engine lock with foreground wake recognition. */
    fun <T> withInstalledModel(ctx: Context, model: SpeechModelSpec, block: (Model) -> T): T {
        check(busy.compareAndSet(false, true)) { "Speech engine busy" }
        try {
            check(installed(ctx, model) && !Thread.currentThread().isInterrupted)
            LibVosk.setLogLevel(LogLevel.WARNINGS)
            return Model(folder(ctx, model).absolutePath).use(block)
        } finally {
            busy.set(false)
        }
    }

    fun delete(ctx: Context, model: SpeechModelSpec) {
        check(busy.compareAndSet(false, true)) { "Speech engine busy" }
        try {
            val dir = folder(ctx, model)
            if (dir.exists()) check(dir.deleteRecursively())
        } finally { busy.set(false) }
    }
}

