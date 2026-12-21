package com.felria.assistant

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/** An additional, local feature-authorization secret; not an Android APK signing key. */
internal class UpgradeKeyStore(context: Context) {
    private val prefs = context.getSharedPreferences("upgrade_key_v1", Context.MODE_PRIVATE)
    private val alias = "felria_upgrade_verifier_v1"
    private val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private val random = SecureRandom()

    fun hasKey(): Boolean = prefs.contains("verifier")
    fun isBlocked(): Boolean = prefs.getInt("failures", 0) >= 5
    fun requiresActivation(version: Long): Boolean = !hasKey() || prefs.getLong("approved_version", -1L) != version

    /** Called only after the current key and platform authentication succeeded. */
    @Synchronized
    fun approveVersion(version: Long) {
        check(hasKey())
        check(prefs.edit().putLong("approved_version", version).commit())
    }

    private fun secret(create: Boolean): SecretKey {
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        check(create) { "Verifier unavailable" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                .setKeySize(256).setDigests(KeyProperties.DIGEST_SHA256).build())
            generateKey()
        }
    }

    private fun verifier(value: String, create: Boolean): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(secret(create))
            doFinal(("FELRIA:upgrade:v1:" + value).toByteArray(Charsets.UTF_8))
        }

    /** Call only after fresh platform authentication and explicit setup or recovery. */
    @Synchronized
    fun generate(rotate: Boolean, version: Long): String {
        check(rotate || !hasKey()) { "Key already exists" }
        val value = CharArray(10) { ('A'.code + random.nextInt(26)).toChar() }.concatToString()
        val encoded = Base64.encodeToString(verifier(value, true), Base64.NO_WRAP)
        val edit = prefs.edit().putString("verifier", encoded).putInt("failures", 0)
        if (!rotate) edit.putLong("approved_version", version)
        check(edit.commit())
        return value
    }

    @Synchronized
    fun verify(input: String): Boolean {
        if (!hasKey() || isBlocked()) return false
        // Persist the attempt before evaluating; restarting the app cannot reset the limit.
        val count = prefs.getInt("failures", 0) + 1
        check(prefs.edit().putInt("failures", count).commit())
        val normalized = input.trim().uppercase(Locale.ROOT)
        if (!normalized.matches(Regex("[A-Z]{10}"))) return false
        val expected = Base64.decode(prefs.getString("verifier", "") ?: "", Base64.NO_WRAP)
        val valid = MessageDigest.isEqual(expected, verifier(normalized, false))
        if (valid) check(prefs.edit().putInt("failures", 0).commit())
        return valid
    }
}
