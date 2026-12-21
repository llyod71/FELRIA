package com.felria.assistant

import java.util.Locale

internal enum class TalkLanguage(val code: String, val display: String) {
    EN("en", "English"), HI("hi", "हिन्दी"), BN("bn", "বাংলা");

    fun text(en: String, hi: String, bn: String): String = when (this) {
        EN -> en
        HI -> hi
        BN -> bn
    }

    companion object {
        fun detect(text: String): TalkLanguage = when {
            text.any { it in '\u0980'..'\u09ff' } -> BN
            text.any { it in '\u0900'..'\u097f' } -> HI
            else -> EN
        }
    }
}

/** Deterministic starter aliases, not full multilingual natural-language understanding. */
internal object ConversationLanguage {
    fun canonical(input: String): String = input.lowercase(Locale.ROOT)
        .replace(Regex("^\\s*(hey\\s+|हे\\s+|হে\\s+)?(felria|फेलरिया|ফেলরিয়া)[\\s,!:.-]*"), "")
        .trim().trimEnd('।', '?', '!', '.')

    private val aliases = mapOf(
        "नमस्ते" to "hello", "नमस्कार" to "hello", "হ্যালো" to "hello", "নমস্কার" to "hello",
        "धन्यवाद" to "thanks", "शुक्रिया" to "thanks", "ধন্যবাদ" to "thanks",
        "यूट्यूब खोलो" to "open youtube", "youtube खोलो" to "open youtube",
        "ইউটিউব খোলো" to "open youtube", "youtube খোলো" to "open youtube", "ইউটিউব চালু করো" to "open youtube",
        "सेटिंग्स खोलो" to "open settings", "সেটিংস খোলো" to "open settings",
        "ब्लूटूथ सेटिंग्स खोलो" to "open bluetooth settings", "ব্লুটুথ সেটিংস খোলো" to "open bluetooth settings",
        "आवाज़ बढ़ाओ" to "volume up", "आवाज बढ़ाओ" to "volume up", "ভলিউম বাড়াও" to "volume up",
        "आवाज़ कम करो" to "volume down", "आवाज कम करो" to "volume down", "ভলিউম কমাও" to "volume down",
        "म्यूजिक म्यूट करो" to "mute music", "গান মিউট করো" to "mute music",
        "जोक सुनाओ" to "tell me a joke", "चुटकुला सुनाओ" to "tell me a joke",
        "একটা জোক বলো" to "tell me a joke", "একটা কৌতুক বলো" to "tell me a joke",
        "मैं खुश हूँ" to "i am happy", "আমি খুশি" to "i am happy",
        "मैं उदास हूँ" to "i am sad", "मेरा मन उदास है" to "i am sad", "আমার মন খারাপ" to "i am sad",
        "আমি দুঃখিত" to "i am sad"
    )
    fun resolve(canonical: String): String = aliases[canonical] ?: canonical

    fun weather(text: String): Boolean = text.contains(Regex("weather|temperature|how cold|cold today|cold day|mausam|kitni thand|मौसम|तापमान|कितनी ठंड|আবহাওয়া|আবহাওয়া|তাপমাত্রা|আজ কত ঠান্ডা"))
    fun webTopic(text: String): Boolean =
        (text.contains(Regex("kkr|mi\\b|ipl|cricket|match|स्कोर|मैच|আইপিএল|ম্যাচ|স্কোর")) &&
            text.contains(Regex("score|win|won|wins|winning|result|आज|जीत|स्कोर|আজ|জিত|স্কোর|ফলাফল"))) ||
            text.startsWith("search web ") || text.startsWith("google ") ||
            text.startsWith("इंटरनेट पर खोजो ") || text.startsWith("ইন্টারনেটে খোঁজো ")
    fun weatherCity(text: String): String? =
        Regex("(?:weather|temperature|how cold)(?: is it| today)? in (.+?)(?: today| now)?$").find(text)
            ?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() && it.length <= 120 }

    fun webQuery(text: String): String = listOf("search web ", "google ", "इंटरनेट पर खोजो ", "ইন্টারনেটে খোঁজো ")
        .firstOrNull { text.startsWith(it) }?.let { text.removePrefix(it).trim() } ?: text

    fun wikiTopic(text: String): Boolean = listOf("who is ", "what is ", "tell me about ", "search wikipedia ",
        "विकिपीडिया ", "क्या है ", "कौन है ", "উইকিপিডিয়া ", "সম্পর্কে বলো ").any { text.startsWith(it) }

    fun wikiQuery(text: String): String = listOf("search wikipedia ", "who is ", "what is ", "tell me about ",
        "विकिपीडिया ", "क्या है ", "कौन है ", "উইকিপিডিয়া ", "সম্পর্কে বলো ").firstOrNull { text.startsWith(it) }
        ?.let { text.removePrefix(it).trim() } ?: text
}
