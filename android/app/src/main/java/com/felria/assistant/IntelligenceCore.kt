package com.felria.assistant

import android.content.Context
import android.net.Network
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URL
import java.security.KeyStore
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection

internal enum class IntelligenceProvider(val id: String, val label: String, val model: String) {
    OPENAI("openai", "Online Core 1", "gpt-6-luna"),
    GEMINI("gemini", "Online Core 2", "gemini-helium"),
    CLAUDE("claude", "Online Core 3", "claude-haiku-5-5")
}

internal class IntelligenceConfigStore(context: Context) {
    private val prefs = context.getSharedPreferences("intelligence_gateway_v1", Context.MODE_PRIVATE)
    private val alias = "felria.intelligence.gateway.v1"
    class Config(val origin: String, val token: String)
    companion object {
        fun origin(input: String): String? = try {
            val uri = URI(input.trim())
            val host = uri.host
            if (uri.scheme == "https" && host != null &&
                Regex("[a-z0-9-]+\\.[a-z0-9-]+\\.workers\\.dev").matches(host) &&
                uri.rawUserInfo == null && uri.port == -1 && uri.rawQuery == null &&
                uri.rawFragment == null && uri.rawPath in listOf("", "/")) "https://$host" else null
        } catch (_: Exception) { null }
        fun validToken(token: String) = Regex("[a-f0-9]{64}").matches(token)
    }
    private fun key(create: Boolean): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        check(create)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
            generateKey()
        }
    }
    fun configured(): Boolean = prefs.contains("ciphertext")
    fun load(): Config? {
        return try {
            val origin = origin(prefs.getString("origin", "") ?: "") ?: return null
            val packed = Base64.decode(prefs.getString("ciphertext", "") ?: "", Base64.NO_WRAP)
            if (packed.size != 12 + 64 + 16) return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, packed.copyOfRange(0, 12)))
            cipher.updateAAD(origin.toByteArray(Charsets.UTF_8))
            val plain = cipher.doFinal(packed.copyOfRange(12, packed.size))
            val token = try { plain.toString(Charsets.UTF_8) } finally { plain.fill(0) }
            if (!validToken(token)) null else Config(origin, token)
        } catch (_: Exception) { null }
    }
    fun save(rawOrigin: String, token: String) {
        val origin = requireNotNull(origin(rawOrigin))
        require(validToken(token))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(true))
        cipher.updateAAD(origin.toByteArray(Charsets.UTF_8))
        val plain = token.toByteArray(Charsets.UTF_8)
        val encrypted = try { cipher.doFinal(plain) } finally { plain.fill(0) }
        check(cipher.iv.size == 12)
        check(prefs.edit().putString("origin", origin)
            .putString("ciphertext", Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)).commit())
    }
    fun clear() {
        check(prefs.edit().clear().commit())
        KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
    }
}

internal class IntelligenceClient(private val context: Context, private val network: Network,
                                  private val config: IntelligenceConfigStore.Config) {
    private val cancelled = AtomicBoolean(false)
    @Volatile private var connection: HttpsURLConnection? = null
    fun cancel() {
        cancelled.set(true)
        // Closing a network stream can block. Keep cancellation off the UI thread.
        connection?.let { conn -> Thread { runCatching { conn.disconnect() } }.start() }
    }
    private fun active() {
        check(!cancelled.get() && !Thread.currentThread().isInterrupted && !PrivacyPolicy.networkLocked(context))
    }
    // Verify the gateway's available routes without sending the question, then make
    // exactly one generation request. No retry/failover after a possibly billed call.
    fun requestAutomatically(question: String): JSONObject {
        require(PublicQueryGuard.allowed(question))
        val status = request(null)
        if (status.has("error")) return status
        val flags = status.optJSONObject("providers")
        if (status.optInt("version") != 1 || flags == null)
            return JSONObject().put("error", "Unexpected gateway response.")
        val q = question.lowercase(java.util.Locale.ROOT)
        val order = when {
            Regex("\\b(code|program|calculate|solve|math|debug|formula)\\b").containsMatchIn(q) ->
                listOf(IntelligenceProvider.OPENAI, IntelligenceProvider.CLAUDE, IntelligenceProvider.GEMINI)
            Regex("\\b(write|draft|compare|analy[sz]e|summari[sz]e|poem|story)\\b").containsMatchIn(q) ->
                listOf(IntelligenceProvider.CLAUDE, IntelligenceProvider.GEMINI, IntelligenceProvider.OPENAI)
            else -> listOf(IntelligenceProvider.GEMINI, IntelligenceProvider.OPENAI, IntelligenceProvider.CLAUDE)
        }
        val chosen = order.firstOrNull { flags.optBoolean(it.id) }
            ?: return JSONObject().put("error", "No online reasoning route is configured. Configure your gateway.")
        return request(chosen, question)
    }

    fun request(provider: IntelligenceProvider?, question: String? = null): JSONObject {
        active()
        if (provider != null) require(question != null && PublicQueryGuard.allowed(question))
        val conn = network.openConnection(URL(config.origin + if (provider == null) "/v1/status" else "/v1/ask")) as HttpsURLConnection
        connection = conn
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 12000
            conn.readTimeout = 40000
            conn.useCaches = false
            conn.requestMethod = if (provider == null) "GET" else "POST"
            conn.setRequestProperty("Authorization", "Bearer " + config.token)
            conn.setRequestProperty("Accept", "application/json")
            active()
            if (provider != null) {
                val bytes = JSONObject().put("provider", provider.id).put("question", question).toString().toByteArray(Charsets.UTF_8)
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { active(); it.write(bytes) }
            }
            active()
            val status = conn.responseCode
            if (status != 200) {
                return JSONObject().put("error", when (status) {
                    401, 403 -> "Gateway authorization failed. Check the connection token."
                    429 -> "Request limit reached. Check provider usage and billing."
                    503 -> "This provider is not configured or is temporarily unavailable."
                    400 -> "The gateway rejected the request."
                    else -> "The provider could not answer. Check model access, API billing, and gateway settings."
                })
            }
            val bytes = ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val buffer = ByteArray(4096)
                while (true) {
                    active()
                    val n = input.read(buffer)
                    if (n < 0) break
                    check(bytes.size() + n <= 65536)
                    bytes.write(buffer, 0, n)
                }
            }
            active()
            return JSONObject(bytes.toString("UTF-8"))
        } finally {
            connection = null
            conn.disconnect()
        }
    }
}
