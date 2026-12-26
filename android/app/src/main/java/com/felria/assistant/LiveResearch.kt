package com.felria.assistant

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

internal data class ResearchPlace(val name: String, val region: String, val country: String,
    val lat: Double, val lon: Double) {
    val display: String get() = listOf(name, region, country).filter { it.isNotBlank() }.distinct().joinToString(", ")
}
internal data class WeatherResult(val place: ResearchPlace, val time: String, val day: String,
    val current: Double, val low: Double, val high: Double)
internal data class ReferenceResult(val title: String, val extract: String, val source: String, val pageId: Long = 0L)

internal data class WebResult(val title: String, val description: String, val url: String, val host: String, val age: String = "")
internal enum class ResearchKind { WIKIPEDIA, WEB, CITY, WEATHER, BRAVE, INTELLIGENCE }
internal data class ResearchRequest(val kind: ResearchKind, val query: String, val language: TalkLanguage,
    val place: ResearchPlace? = null, val gatewayOrigin: String? = null)

/** Bounded, fixed-provider, foreground research. No user profile, memories or command execution. */
internal object LiveResearch {
    fun network(context: Context): Network? {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val active = cm.activeNetwork ?: return null
        val caps = cm.getNetworkCapabilities(active) ?: return null
        return if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) active else null
    }

    private fun encode(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun get(context: Context, network: Network, url: String, token: String? = null): JSONObject {
        check(!PrivacyPolicy.networkLocked(context) && !Thread.currentThread().isInterrupted)
        val connection = network.openConnection(URL(url)) as HttpsURLConnection
        connection.connectTimeout = 10000
        connection.readTimeout = 12000
        connection.instanceFollowRedirects = false
        connection.requestMethod = "GET"
        connection.setRequestProperty("Accept", "application/json")
        if (token != null) {
            require(URL(url).host == "api.search.brave.com")
            connection.setRequestProperty("X-Subscription-Token", token)
        }
        connection.setRequestProperty("User-Agent", "FELRIA/0.11.0 (https://github.com/llyod71/FELRIA)")
        try {
            check(!PrivacyPolicy.networkLocked(context) && !Thread.currentThread().isInterrupted)
            check(connection.responseCode == 200)
            val bytes = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buf = ByteArray(4096)
                while (true) {
                    if (Thread.currentThread().isInterrupted) throw InterruptedException()
                    val n = input.read(buf)
                    if (n == -1) break
                    check(bytes.size() + n <= 512 * 1024)
                    bytes.write(buf, 0, n)
                }
            }
            return JSONObject(bytes.toString("UTF-8"))
        } finally { connection.disconnect() }
    }

    fun places(context: Context, network: Network, req: ResearchRequest): List<ResearchPlace> {
        require(PublicQueryGuard.allowed(req.query))
        val data = get(context, network, "https://geocoding-api.open-meteo.com/v1/search?name=" +
            encode(req.query) + "&count=5&language=" + req.language.code + "&format=json")
        val places = data.optJSONArray("results") ?: return emptyList()
        return (0 until places.length()).mapNotNull { i ->
            val x = places.getJSONObject(i)
            val lat = x.optDouble("latitude")
            val lon = x.optDouble("longitude")
            if (lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0)
                ResearchPlace(x.getString("name"), x.optString("admin1"), x.optString("country"), lat, lon)
            else null
        }.take(5)
    }

    fun weather(context: Context, network: Network, place: ResearchPlace): WeatherResult {
        val data = get(context, network, "https://api.open-meteo.com/v1/forecast?latitude=" + place.lat +
            "&longitude=" + place.lon + "&current=temperature_2m&daily=temperature_2m_max%2Ctemperature_2m_min" +
            "&timezone=auto&forecast_days=1")
        val now = data.getJSONObject("current")
        val day = data.getJSONObject("daily")
        val current = now.getDouble("temperature_2m")
        val low = day.getJSONArray("temperature_2m_min").getDouble(0)
        val high = day.getJSONArray("temperature_2m_max").getDouble(0)
        check(current.isFinite() && low.isFinite() && high.isFinite())
        return WeatherResult(place, now.getString("time"), day.getJSONArray("time").getString(0), current, low, high)
    }

    fun wiki(context: Context, network: Network, req: ResearchRequest): ReferenceResult? =
        references(context, network, req, 1).firstOrNull()

    /** Plain text from the public MediaWiki API; no web scraping, HTML or executable content. */
    fun references(context: Context, network: Network, req: ResearchRequest, limit: Int): List<ReferenceResult> {
        require(PublicQueryGuard.allowed(req.query))
        val count = limit.coerceIn(1, 4)
        val host = req.language.code + ".wikipedia.org"
        val data = get(context, network, "https://" + host + "/w/api.php?action=query&generator=search&gsrnamespace=0&gsrlimit=" + count + "&gsrsearch=" +
            encode(req.query) + "&prop=extracts%7Cinfo&exintro=1&explaintext=1&exchars=700&exlimit=" + count + "&format=json&formatversion=2")
        val pages = data.optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
        return (0 until pages.length()).mapNotNull { i ->
            val page = pages.optJSONObject(i) ?: return@mapNotNull null
            val rev = page.optLong("lastrevid")
            val pageId = page.optLong("pageid")
            val extract = page.optString("extract").trim().take(700)
            val title = page.optString("title").trim().take(180)
            if (rev <= 0 || pageId <= 0 || extract.isBlank() || title.isBlank()) null
            else page.optInt("index", i + 1) to ReferenceResult(title, extract, "https://" + host + "/w/index.php?oldid=" + rev, pageId)
        }.sortedBy { it.first }.take(count).map { it.second }
    }

    fun web(context: Context, network: Network, req: ResearchRequest, token: String): List<WebResult> {
        require(PublicQueryGuard.allowed(req.query) && token.isNotBlank())
        val url = "https://api.search.brave.com/res/v1/web/search?q=" + encode(req.query) +
            "&count=10&country=IN&text_decorations=false" +
            ResearchBrief.window(req.query).let { if (it.isEmpty()) "" else "&freshness=$it" }
        val data = get(context, network, url, token)
        val items = data.optJSONObject("web")?.optJSONArray("results") ?: return emptyList()
        return (0 until items.length()).mapNotNull { i ->
            val item = items.optJSONObject(i) ?: return@mapNotNull null
            val link = item.optString("url")
            val parsed = try { java.net.URI(link) } catch (_: Exception) { return@mapNotNull null }
            val host = parsed.host ?: return@mapNotNull null
            if (parsed.scheme != "https" || parsed.userInfo != null || link.length > 2048) return@mapNotNull null
            val title = android.text.Html.fromHtml(item.optString("title"), android.text.Html.FROM_HTML_MODE_LEGACY).toString().trim().take(180)
            val description = android.text.Html.fromHtml(item.optString("description"), android.text.Html.FROM_HTML_MODE_LEGACY).toString().trim().take(700)
            if (title.isBlank()) null else WebResult(title, description, link, host, item.optString("age").take(40))
        }.take(10)
    }
}
