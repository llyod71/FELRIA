package com.felria.assistant.voice

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Enrollment is explicit and owner-authenticated by the Activity. Ciphertext only
 * lives in noBackupFilesDir. Voice templates are sensitive, even without raw audio. */
internal class OwnerVoiceProfile(private val context: Context) {
    private val file = File(context.noBackupFilesDir, "owner_voice_profile_v1")
    private val atomic = AtomicFile(file)
    private val alias = "felria_owner_voice_profile_v1"
    private fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        check(create)
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build())
        return g.generateKey()
    }
    /** Presence is separate from successful decryption: a bad profile must fail closed. */
    fun exists(): Boolean = file.exists() || File(file.path + ".bak").exists() ||
        File(file.path + ".new").exists() ||
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.containsAlias(alias) }.getOrDefault(true)
    fun save(samples: List<FloatArray>) {
        check(SpeakerMatch.consistent(samples))
        val plain = ByteBuffer.allocate(4 + SpeakerMatch.ENROLL_COUNT * SpeakerMatch.DIM * 4)
        plain.putInt(1)
        samples.forEach { row -> row.forEach { plain.putFloat(it) } }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(true))
        val encrypted = try { cipher.doFinal(plain.array()) } finally { plain.array().fill(0) }
        val stream = atomic.startWrite()
        try {
            stream.write(cipher.iv)
            stream.write(encrypted)
            atomic.finishWrite(stream)
        } catch (e: Exception) { atomic.failWrite(stream); throw e }
        finally { encrypted.fill(0) }
    }
    fun read(): List<FloatArray> {
        val bytes = atomic.readFully()
        check(bytes.size == 12 + 4 + SpeakerMatch.ENROLL_COUNT * SpeakerMatch.DIM * 4 + 16)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        val plain = cipher.doFinal(bytes, 12, bytes.size - 12)
        try {
            val buffer = ByteBuffer.wrap(plain)
            check(buffer.int == 1)
            val samples = List(SpeakerMatch.ENROLL_COUNT) { FloatArray(SpeakerMatch.DIM) { buffer.float } }
            if (!SpeakerMatch.consistent(samples)) { samples.forEach { it.fill(0f) }; error("Invalid profile") }
            return samples
        } finally { plain.fill(0); bytes.fill(0) }
    }
    fun delete() {
        atomic.delete()
        KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
        check(!exists())
    }
}
