package com.felria.assistant

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** Explicit, owner-approved practice recordings; separate from memory and vendor transcripts. */
internal class VoicePracticeStore(context: Context) {
    companion object {
        const val MAX_SAMPLES = 24
        const val SAMPLE_RATE = 16000
        const val MAX_SECONDS = 6
        const val MAX_BYTES = SAMPLE_RATE * MAX_SECONDS * 2
    }
    private val dir = File(context.noBackupFilesDir, "voice-practice-v1")
    private val alias = "felria_voice_practice_v1"
    private val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun key(): SecretKey {
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        check(count() == 0) { "Practice encryption key missing" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).build())
            generateKey()
        }
    }

    @Synchronized
    fun count(): Int = dir.listFiles()?.count { it.isFile && it.name.endsWith(".sample") } ?: 0

    /** Label is the user's own, manually supplied prompt, not a third-party AI output. */
    @Synchronized
    fun save(label: String, pcm: ByteArray) {
        require(label.isNotBlank() && label.length <= 160)
        require(pcm.size in (SAMPLE_RATE * 2)..MAX_BYTES && pcm.size % 2 == 0)
        check(count() < MAX_SAMPLES)
        check(dir.isDirectory || dir.mkdirs())
        val payload = JSONObject().put("version", 1).put("provenance", "owner_read_prompt")
            .put("label", label).put("sampleRate", SAMPLE_RATE).put("encoding", "pcm_s16le_mono")
            .put("recordedAt", System.currentTimeMillis()).put("pcm", Base64.encodeToString(pcm, Base64.NO_WRAP))
            .toString().toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val encrypted: ByteArray
        try {
            cipher.init(Cipher.ENCRYPT_MODE, key())
            encrypted = cipher.doFinal(payload)
        } finally { payload.fill(0) }
        val envelope = JSONObject().put("version", 1)
            .put("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .put("ciphertext", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .toString().toByteArray(Charsets.UTF_8)
        val file = AtomicFile(File(dir, UUID.randomUUID().toString() + ".sample"))
        val stream = file.startWrite()
        try {
            stream.write(envelope)
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
    }

    @Synchronized
    fun clear() {
        dir.listFiles()?.forEach { check(it.delete()) { "Unable to delete sample" } }
        if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
    }
}
