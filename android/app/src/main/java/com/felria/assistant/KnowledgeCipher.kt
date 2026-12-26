package com.felria.assistant

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Separate Android Keystore key; encryption at rest, not a claim of independent fact verification. */
internal object KnowledgeCipher {
    private const val ALIAS = "felria_public_knowledge_v2"
    private fun key(create: Boolean): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        check(create) { "Knowledge key missing" }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build())
        return gen.generateKey()
    }
    fun seal(text: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(true))
        val payload = c.doFinal(text.toByteArray(Charsets.UTF_8))
        return JSONObject().put("version", 2).put("iv", Base64.encodeToString(c.iv, Base64.NO_WRAP))
            .put("data", Base64.encodeToString(payload, Base64.NO_WRAP)).toString()
    }
    fun open(text: String): String {
        val e = JSONObject(text)
        check(e.getInt("version") == 2)
        val iv = Base64.decode(e.getString("iv"), Base64.NO_WRAP)
        check(iv.size == 12)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, iv))
        return c.doFinal(Base64.decode(e.getString("data"), Base64.NO_WRAP)).toString(Charsets.UTF_8)
    }
}
