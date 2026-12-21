package com.felria.assistant

import android.content.Context
import android.net.Network
import android.os.StatFs
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Public catalog download only. No utterance, account, recording or identifier is sent. */
internal object NeuralVoiceModel {
    const val archiveBytes = 132353410L
    private const val archiveHash = "72c347230107ef8a31098ec4d468a605244beef5f1ed00db97efa13518800653"
    private const val top = "kokoro-int8-multi-lang-v1_0"
    private const val source = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-int8-multi-lang-v1_0.tar.bz2"
    private const val maxExtract = 210_000_000L
    private const val marker = ".verified-catalog-sha256"
    private val required = listOf("model.int8.onnx", "voices.bin", "tokens.txt", "lexicon-us-en.txt", "lexicon-zh.txt")

    private fun root(context: Context) = File(context.noBackupFilesDir, "neural-voice-v1")
    fun directory(context: Context) = File(root(context), top)
    fun installed(context: Context): Boolean = try {
        val dir = directory(context)
        File(dir, marker).readText() == archiveHash &&
            required.all { File(dir, it).isFile && File(dir, it).length() > 0L } &&
            File(dir, "espeak-ng-data").isDirectory
    } catch (_: Exception) { false }

    private fun checkActive(context: Context) {
        if (Thread.currentThread().isInterrupted || PrivacyPolicy.networkLocked(context)) {
            throw IOException("Canceled or network disabled")
        }
    }

    @Synchronized
    fun install(context: Context, network: Network, progress: (Int) -> Unit) {
        if (installed(context)) { progress(100); return }
        checkActive(context)
        val base = root(context)
        check(base.mkdirs() || base.isDirectory)
        check(StatFs(base.absolutePath).availableBytes >= 400_000_000L) { "Free storage is insufficient" }
        val download = File.createTempFile("voice-", ".tar.bz2", base)
        val staging = File(base, "stage-" + java.util.UUID.randomUUID().toString())
        check(staging.mkdir())
        try {
            var url = URL(source)
            var connection: HttpURLConnection? = null
            try {
                for (hop in 0..5) {
                    checkActive(context)
                    val host = url.host.lowercase(java.util.Locale.ROOT)
                    check(url.protocol == "https" && (host == "github.com" || host.endsWith(".githubusercontent.com")))
                    val c = network.openConnection(url) as HttpURLConnection
                    c.instanceFollowRedirects = false
                    c.connectTimeout = 20_000
                    c.readTimeout = 20_000
                    c.requestMethod = "GET"
                    c.setRequestProperty("Accept-Encoding", "identity")
                    connection = c
                    val status = c.responseCode
                    if (status in 300..399) {
                        val next = c.getHeaderField("Location") ?: throw IOException("Redirect missing")
                        url = URL(url, next)
                        c.disconnect()
                        connection = null
                        continue
                    }
                    check(status == 200)
                    break
                }
                val c = connection ?: throw IOException("Too many redirects")
                check(c.contentLengthLong <= archiveBytes)
                val sha = MessageDigest.getInstance("SHA-256")
                var count = 0L
                var last = -1
                c.inputStream.use { input ->
                    FileOutputStream(download).use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            checkActive(context)
                            val n = input.read(buf)
                            if (n < 0) break
                            count += n
                            check(count <= archiveBytes)
                            sha.update(buf, 0, n)
                            output.write(buf, 0, n)
                            val percent = (count * 90 / archiveBytes).toInt()
                            if (percent != last) { last = percent; progress(percent) }
                        }
                    }
                }
                check(count == archiveBytes)
                check(sha.digest().joinToString("") { "%02x".format(it.toInt() and 255) } == archiveHash)
            } finally { connection?.disconnect() }
            checkActive(context)
            // Verify every path and size after the publisher archive hash is verified.
            var extracted = 0L
            var entries = 0
            val stagePath = staging.canonicalPath + File.separator
            BufferedInputStream(download.inputStream()).use { raw ->
                BZip2CompressorInputStream(raw).use { bz ->
                    TarArchiveInputStream(bz).use { tar ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            checkActive(context)
                            val entry = tar.nextTarEntry ?: break
                            check(++entries <= 800)
                            val name = entry.name.trimEnd('/')
                            check(name == top || name.startsWith("$top/"))
                            check(name.split('/').none { it == ".." || it == "." || it.isEmpty() })
                            check(entry.isDirectory || entry.isFile)
                            check(!entry.isSymbolicLink && !entry.isLink)
                            val out = File(staging, name)
                            check(out.canonicalPath.startsWith(stagePath))
                            if (entry.isDirectory) {
                                check(out.mkdirs() || out.isDirectory)
                            } else {
                                check(entry.size in 0..maxExtract && extracted + entry.size <= maxExtract)
                                check(out.parentFile?.let { it.mkdirs() || it.isDirectory } == true)
                                check(!out.exists())
                                FileOutputStream(out).use { stream ->
                                    var remaining = entry.size
                                    while (remaining > 0) {
                                        checkActive(context)
                                        val n = tar.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                                        check(n > 0)
                                        stream.write(buffer, 0, n)
                                        remaining -= n
                                        extracted += n
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val ready = File(staging, top)
            check(required.all { File(ready, it).isFile && File(ready, it).length() > 0L })
            check(File(ready, "espeak-ng-data").isDirectory)
            checkActive(context)
            File(ready, marker).writeText(archiveHash)
            val dest = directory(context)
            if (dest.exists()) check(dest.deleteRecursively())
            check(ready.renameTo(dest))
            check(installed(context))
            progress(100)
        } finally {
            download.delete()
            staging.deleteRecursively()
        }
    }

    @Synchronized
    fun remove(context: Context): Boolean = directory(context).let { !it.exists() || it.deleteRecursively() }
}
