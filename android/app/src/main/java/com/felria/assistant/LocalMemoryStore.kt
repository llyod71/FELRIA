package com.felria.assistant

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Explicitly saved user notes; no network, automatic transcript capture or cloud backup. */
internal class LocalMemoryStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "memory-v1.json"))
    private val alias = "felria_private_memory_v1"
    private val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun key(create: Boolean): SecretKey {
        val existing = keyStore.getKey(alias, null) as? SecretKey
        if (existing != null) return existing
        check(create) { "Memory key missing" }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build())
        return generator.generateKey()
    }

    @Synchronized
    fun read(): List<String> {
        if (!file.baseFile.exists()) return emptyList()
        val envelope = JSONObject(file.readFully().toString(Charsets.UTF_8))
        check(envelope.getInt("version") == 1)
        val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
        val ciphertext = Base64.decode(envelope.getString("data"), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, iv))
        val notes = JSONArray(cipher.doFinal(ciphertext).toString(Charsets.UTF_8))
        return List(notes.length()) { notes.getString(it) }
    }

    @Synchronized
    fun add(note: String) {
        require(note.isNotBlank() && note.length <= 500)
        require(AdaptiveMemory.safeNote(note))
        val old = read()
        if (old.any { it.equals(note, ignoreCase = true) }) return
        check(old.size < 100) { "Memory vault full" }
        write(old + note)
    }

    @Synchronized
    fun update(index: Int, expected: String, replacement: String?) {
        val old = read().toMutableList()
        check(old.getOrNull(index) == expected) { "Memory changed" }
        if (replacement == null) old.removeAt(index)
        else {
            require(AdaptiveMemory.safeNote(replacement))
            old[index] = replacement
        }
        write(old)
    }

    private fun write(notes: List<String>) {
        val array = JSONArray()
        notes.forEach { array.put(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(true))
        val ciphertext = cipher.doFinal(array.toString().toByteArray(Charsets.UTF_8))
        val envelope = JSONObject()
            .put("version", 1)
            .put("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .put("data", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .toString().toByteArray(Charsets.UTF_8)
        val output = file.startWrite()
        try {
            output.write(envelope)
            file.finishWrite(output)
        } catch (e: Exception) {
            file.failWrite(output)
            throw e
        }
    }

    @Synchronized
    fun clear() {
        file.delete()
        check(!file.baseFile.exists()) { "Could not clear memory file" }
        if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
    }
}
