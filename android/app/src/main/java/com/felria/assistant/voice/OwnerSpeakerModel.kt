package com.felria.assistant.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.felria.assistant.PrivacyPolicy
import org.vosk.SpeakerModel
import java.io.File
import java.net.URL
import java.net.HttpURLConnection
import java.util.zip.ZipInputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/** Downloads only the public model from the publisher's HTTPS server.
 * Exact archive entries, limits and local hashes protect against partial/corrupt files.
 * The publisher does not publish a digest in its model catalog; HTTPS authenticity
 * is not a signed-model guarantee. No voice data participates in the download. */
internal object OwnerSpeakerModel {
    private const val ROOT = "vosk-model-spk-0.4"
    private const val URL_TEXT = "https://alphacephei.com/vosk/models/vosk-model-spk-0.4.zip"
    private const val MAX_BYTES = 50_000_000L
    private val expected = setOf("mfcc.conf", "final.ext.raw", "mean.vec", "transform.mat")
    private val busy = AtomicBoolean(false)
    @Volatile private var connection: HttpURLConnection? = null
    @Volatile private var canceled = false
    fun directory(context: Context) = File(context.noBackupFilesDir, "speaker-model-0.4")
    private fun digest(file: File): String {
        val sha = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buf = ByteArray(32768)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                sha.update(buf, 0, n)
            }
        }
        return sha.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }
    fun ready(context: Context): Boolean = runCatching {
        val dir = directory(context)
        val manifest = File(dir, "installed.sha256")
        if (!manifest.isFile || manifest.length() > 1024) return@runCatching false
        val rows = manifest.readLines().associate { it.substringBefore(' ') to it.substringAfter(' ') }
        rows.keys == expected && expected.all { name ->
            val file = File(dir, name)
            file.isFile && file.length() in 1..MAX_BYTES && digest(file) == rows[name]
        }
    }.getOrDefault(false)
    fun open(context: Context): SpeakerModel {
        check(ready(context))
        return SpeakerModel(directory(context).absolutePath)
    }
    fun cancel() { canceled = true; connection?.disconnect() }
    fun install(context: Context, done: (Boolean) -> Unit): Boolean {
        if (!busy.compareAndSet(false, true)) return false
        canceled = false
        val app = context.applicationContext
        Thread({
            val stage = File(app.noBackupFilesDir, "speaker-model-stage")
            val zip = File(app.noBackupFilesDir, "speaker-model-download.zip")
            var ok = false
            try {
                check(!PrivacyPolicy.networkLocked(app) && app.noBackupFilesDir.usableSpace > 90_000_000)
                stage.deleteRecursively(); check(stage.mkdirs())
                val conn = URL(URL_TEXT).openConnection() as HttpURLConnection
                connection = conn
                conn.instanceFollowRedirects = false
                conn.connectTimeout = 20000
                conn.readTimeout = 20000
                conn.setRequestProperty("Accept-Encoding", "identity")
                check(conn.responseCode == 200)
                conn.inputStream.use { input ->
                    zip.outputStream().use { output ->
                        val buf = ByteArray(32768); var total = 0L
                        while (true) {
                            check(!canceled && !PrivacyPolicy.networkLocked(app))
                            val n = input.read(buf); if (n < 0) break
                            total += n; check(total <= MAX_BYTES); output.write(buf, 0, n)
                        }
                    }
                }
                val found = mutableSetOf<String>(); var total = 0L; var entries = 0
                ZipInputStream(zip.inputStream().buffered()).use { stream ->
                    while (true) {
                        check(!canceled && !PrivacyPolicy.networkLocked(app))
                        val entry = stream.nextEntry ?: break
                        check(++entries <= 64)
                        val name = entry.name.removePrefix("$ROOT/")
                        val keep = !entry.isDirectory && entry.name == "$ROOT/$name" && name in expected
                        val buf = ByteArray(32768)
                        if (keep) {
                            check(found.add(name))
                            File(stage, name).outputStream().use { out ->
                                while (true) {
                                    check(!canceled)
                                    val n = stream.read(buf); if (n < 0) break
                                    total += n; check(total <= MAX_BYTES); out.write(buf, 0, n)
                                }
                            }
                        } else {
                            while (true) {
                                check(!canceled)
                                val n = stream.read(buf); if (n < 0) break
                                total += n; check(total <= MAX_BYTES)
                            }
                        }
                        stream.closeEntry()
                    }
                }
                check(found == expected && expected.all { File(stage, it).length() > 0 })
                check(File(stage, "final.ext.raw").length() > 1_000_000)
                File(stage, "installed.sha256").writeText(expected.sorted().joinToString("\n") { "$it ${digest(File(stage, it))}" })
                check(!canceled && !PrivacyPolicy.networkLocked(app))
                val target = directory(app)
                target.deleteRecursively()
                check(stage.renameTo(target))
                ok = ready(app)
            } catch (_: Exception) { ok = false }
              catch (_: LinkageError) { ok = false }
            finally {
                connection?.disconnect(); connection = null
                stage.deleteRecursively(); zip.delete(); busy.set(false)
                Handler(Looper.getMainLooper()).post { done(ok && !canceled) }
            }
        }, "felria-speaker-model-download").start()
        return true
    }
}
