package com.felria.assistant

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Owner-managed task ledger. Saving a task never grants execution permission. */
internal class TaskLedger(context: Context) {
    private val prefs = context.getSharedPreferences("felria_task_ledger_v1", Context.MODE_PRIVATE)
    private val alias = "felria_task_ledger_key_v1"
    data class Task(val id: Int, val title: String, val status: String, val at: Long)

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        check(!prefs.contains("data")) { "Task key unavailable" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).setKeySize(256).build())
        }.generateKey()
    }

    fun read(): List<Task> {
        val encoded = prefs.getString("data", null) ?: return emptyList()
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        check(packed.size > 28)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, packed.copyOfRange(0, 12)))
        val bytes = cipher.doFinal(packed.copyOfRange(12, packed.size))
        try {
            val array = JSONArray(String(bytes, Charsets.UTF_8))
            return (0 until array.length()).map { i ->
                val item = array.getJSONObject(i)
                Task(item.getInt("id"), item.getString("title"), item.getString("status"), item.getLong("at"))
            }
        } finally { bytes.fill(0) }
    }

    private fun save(tasks: List<Task>) {
        val array = JSONArray()
        tasks.forEach { array.put(JSONObject().put("id", it.id).put("title", it.title).put("status", it.status).put("at", it.at)) }
        val bytes = array.toString().toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        try {
            check(cipher.iv.size == 12)
            val encoded = Base64.encodeToString(cipher.iv + cipher.doFinal(bytes), Base64.NO_WRAP)
            check(prefs.edit().putString("data", encoded).commit())
        } finally { bytes.fill(0) }
    }
    fun add(title: String): Task {
        val current = read()
        val cleaned = title.trim()
        require(cleaned.isNotBlank() && cleaned.length <= 180 && cleaned.none { it.isISOControl() })
        check(current.size < 60) { "Task list full" }
        val item = Task((current.maxOfOrNull { it.id } ?: 0) + 1, cleaned, "Planned", System.currentTimeMillis())
        save(current + item)
        return item
    }
    fun update(id: Int, status: String): Boolean {
        require(status in listOf("Planned", "Needs review", "Done"))
        val current = read()
        if (current.none { it.id == id }) return false
        save(current.map { if (it.id == id) it.copy(status = status, at = System.currentTimeMillis()) else it })
        return true
    }
    fun remove(id: Int) {
        save(read().filterNot { it.id == id })
    }
}
