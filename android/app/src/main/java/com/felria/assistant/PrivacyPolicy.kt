package com.felria.assistant

import android.content.Context
import java.util.Locale

/** Local application policy. No private history is accepted by any network provider. */
internal object PrivacyPolicy {
    private fun settings(context: Context) = context.getSharedPreferences("privacy_policy_v1", Context.MODE_PRIVATE)
    fun networkLocked(context: Context): Boolean = settings(context).getBoolean("network_locked", false)
    fun setNetworkLocked(context: Context, locked: Boolean) {
        check(settings(context).edit().putBoolean("network_locked", locked).commit())
    }
}

/** Guard obvious accidental disclosure. This is not a comprehensive DLP or identity detector. */
internal object PublicQueryGuard {
    private val email = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val longNumber = Regex("(?<!\\p{Nd})(?:\\p{Nd}[ .()-]?){9,}\\p{Nd}(?!\\p{Nd})")
    private val credential = Regex("(?:password|passcode|passwd|api[ _-]?key|access[ _-]?token|private[ _-]?key|otp|pin|secret)\\s*(?:[:=]|\\bis\\b)\\s*\\S+", RegexOption.IGNORE_CASE)
    private val privatePhrases = listOf("my password", "my passcode", "my pin", "my otp", "my api key", "my private key",
        "my phone number", "my home address", "my bank account", "my credit card", "my aadhaar", "my private notes",
        "our private conversation", "my private conversation", "my chat history", "what did i tell you", "my private memory",
        "मेरा पासवर्ड", "मेरा पिन", "मेरा ओटीपी", "मेरा फ़ोन नंबर", "मेरी निजी बातचीत", "मेरा पता",
        "আমার পাসওয়ার্ড", "আমার পিন", "আমার ওটিপি", "আমার ফোন নম্বর", "আমার ব্যক্তিগত কথোপকথন", "আমার ঠিকানা")

    fun allowed(query: String): Boolean {
        val q = query.trim()
        val lower = q.lowercase(Locale.ROOT)
        if (q.isEmpty() || q.length > 180 || q.any { it.isISOControl() }) return false
        if (email.containsMatchIn(q) || longNumber.containsMatchIn(q) || credential.containsMatchIn(q)) return false
        return privatePhrases.none { lower.contains(it) }
    }
}
