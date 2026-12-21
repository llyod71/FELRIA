package com.felria.assistant

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.app.job.JobService
import android.app.job.JobParameters
import android.content.ComponentName
import android.content.Context
import android.net.Network
import android.os.Handler
import android.os.BatteryManager
import android.os.Looper
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** Public, attributed reference material only. Never read private memory or credentials. */
internal object KnowledgeJournal {
    private const val JOB = 47031
    private const val PERIOD = 12 * 60 * 60 * 1000L
    private const val ENDPOINT = "https://en.wikipedia.org/w/api.php?action=query&generator=random&grnnamespace=0&grnlimit=1&prop=extracts%7Cinfo&exintro=1&explaintext=1&exchars=700&format=json&formatversion=2"
    private fun settings(ctx: Context) = ctx.getSharedPreferences("knowledge_settings_v1", Context.MODE_PRIVATE)
    private fun file(ctx: Context) = AtomicFile(File(ctx.noBackupFilesDir, "public-knowledge-v1.json"))
    fun enabled(ctx: Context) = settings(ctx).getBoolean("enabled", false)

    @Synchronized
    fun configure(ctx: Context, enable: Boolean): Boolean {
        val scheduler = ctx.getSystemService(JobScheduler::class.java)
        if (enable && PrivacyPolicy.networkLocked(ctx)) return false
        if (!enable) {
            check(settings(ctx).edit().putBoolean("enabled", false).commit())
            scheduler.cancel(JOB)
            return true
        }
        val job = JobInfo.Builder(JOB, ComponentName(ctx, KnowledgeLearningJob::class.java))
            .setPeriodic(PERIOD)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
            .setRequiresBatteryNotLow(true)
            .setRequiresCharging(true)
            .setPersisted(true)
            .build()
        if (scheduler.schedule(job) != JobScheduler.RESULT_SUCCESS) return false
        if (!settings(ctx).edit().putBoolean("enabled", true).commit()) {
            scheduler.cancel(JOB)
            return false
        }
        return true
    }

    /** Upgrade existing opted-in schedules without touching their saved knowledge. */
    @Synchronized
    fun ensureLowPowerSchedule(ctx: Context) {
        if (!enabled(ctx) || PrivacyPolicy.networkLocked(ctx)) return
        val scheduler = ctx.getSystemService(JobScheduler::class.java)
        if (scheduler.getPendingJob(JOB)?.isRequireCharging != true) configure(ctx, true)
    }

    @Synchronized
    fun read(ctx: Context): List<JSONObject> {
        val f = file(ctx)
        val data = try { JSONArray(f.readFully().toString(Charsets.UTF_8)) }
        catch (_: java.io.FileNotFoundException) { return emptyList() }
        return List(data.length()) { data.getJSONObject(it) }
    }

    @Synchronized
    fun save(ctx: Context, entry: JSONObject) {
        if (!enabled(ctx)) return
        val old = read(ctx).filter { it.optLong("pageId") != entry.optLong("pageId") }
        val list = (listOf(entry) + old).take(40)
        val data = JSONArray()
        list.forEach { data.put(it) }
        val f = file(ctx)
        val out = f.startWrite()
        try {
            out.write(data.toString().toByteArray(Charsets.UTF_8))
            f.finishWrite(out)
        } catch (e: Exception) {
            f.failWrite(out)
            throw e
        }
    }

    fun hasUnread(ctx: Context): Boolean {
        val time = read(ctx).firstOrNull()?.optLong("retrievedAt") ?: return false
        return time > settings(ctx).getLong("seenAt", 0)
    }

    fun markRead(ctx: Context, timestamp: Long) {
        settings(ctx).edit().putLong("seenAt", timestamp).apply()
    }

    @Synchronized
    fun clear(ctx: Context) {
        file(ctx).delete()
        settings(ctx).edit().remove("seenAt").apply()
    }

    fun fetch(context: Context, network: Network): JSONObject {
        check(!PrivacyPolicy.networkLocked(context) && !Thread.currentThread().isInterrupted)
        val connection = network.openConnection(URL(ENDPOINT)) as HttpsURLConnection
        connection.connectTimeout = 10000
        connection.readTimeout = 15000
        connection.instanceFollowRedirects = false
        connection.requestMethod = "GET"
        connection.setRequestProperty("User-Agent", "FELRIA/0.4.0 (https://github.com/llyod71/FELRIA)")
        connection.setRequestProperty("Accept", "application/json")
        try {
            check(!PrivacyPolicy.networkLocked(context) && !Thread.currentThread().isInterrupted)
            check(connection.responseCode == 200) { "Source unavailable" }
            val bytes = ByteArrayOutputStream()
            connection.inputStream.use { stream ->
                val buffer = ByteArray(4096)
                while (true) {
                    if (Thread.currentThread().isInterrupted) throw InterruptedException()
                    val n = stream.read(buffer)
                    if (n < 0) break
                    check(bytes.size() + n <= 96 * 1024) { "Response too large" }
                    bytes.write(buffer, 0, n)
                }
            }
            val page = JSONObject(bytes.toString("UTF-8")).getJSONObject("query")
                .getJSONArray("pages").getJSONObject(0)
            val pageId = page.getLong("pageid")
            val rev = page.getLong("lastrevid")
            val title = page.getString("title").trim().take(180)
            val extract = page.getString("extract").trim().take(700)
            check(pageId > 0 && rev > 0 && title.isNotBlank() && extract.length >= 40)
            return JSONObject().put("pageId", pageId).put("title", title).put("extract", extract)
                .put("source", "https://en.wikipedia.org/w/index.php?oldid=" + rev)
                .put("license", "CC BY-SA 4.0 (see article/history for attribution and applicable terms)")
                .put("retrievedAt", System.currentTimeMillis())
        } finally { connection.disconnect() }
    }
}

/** Inexact, system-managed background collection; no model training or command execution. */
class KnowledgeLearningJob : JobService() {
    private var running: Thread? = null
    private val main = Handler(Looper.getMainLooper())
    override fun onStartJob(params: JobParameters): Boolean {
        if (PrivacyPolicy.networkLocked(this) || !KnowledgeJournal.enabled(this) || !getSystemService(BatteryManager::class.java).isCharging) return false
        val approved = try {
            !UpgradeKeyStore(this).requiresActivation(packageManager.getPackageInfo(packageName, 0).longVersionCode)
        } catch (_: Exception) { false }
        if (!approved) return false
        val network = params.network ?: return false
        val thread = Thread {
            val self = Thread.currentThread()
            try {
                val entry = KnowledgeJournal.fetch(applicationContext, network)
                if (!self.isInterrupted) KnowledgeJournal.save(this, entry)
            } catch (_: Exception) {
                // Keep the previous journal intact on network or parsing failures.
            } finally {
                main.post {
                    if (running === self) {
                        running = null
                        // Periodic job already has its next opportunity; no rapid retry loop.
                        jobFinished(params, false)
                    }
                }
            }
        }
        running = thread
        thread.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.interrupt()
        running = null
        return false
    }

    override fun onDestroy() {
        running?.interrupt()
        running = null
        super.onDestroy()
    }
}
