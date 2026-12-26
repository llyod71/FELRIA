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
        fun detect(text: String): TalkLanguage = identify(text) ?: EN
        fun identify(text: String): TalkLanguage? {
            val bn = text.count { it in '\u0980'..'\u09ff' }
            val hi = text.count { it in '\u0900'..'\u097f' }
            if (bn > 0 || hi > 0) return if (bn >= hi) BN else HI
            val normalized = text.lowercase(Locale.ROOT).trim()
            if (Regex("\\b(kemon ach[ho]+|ami bhalo|amar mon kharap|amar sathe|ajke|aajker|ki korcho|khule dao|koto baje|banglay bolo)\\b").containsMatchIn(normalized)) return BN
            if (Regex("\\b(kaisi ho|kaise ho|main thik|main theek|mera mann|mera man|mujhe|khol do|kholna|kitne baje|aaj ka mausam|hindi mein|hindi me|namaste)\\b").containsMatchIn(normalized)) return HI
            return if (normalized.matches(Regex("(ok|okay|yes|no|yeah|sure|thanks|hmm)[.!?]*"))) null
                else if (normalized.any { it in 'a'..'z' }) EN else null
        }
    }
}

/** Deterministic starter aliases, not full multilingual natural-language understanding. */
internal object ConversationLanguage {
    fun canonical(input: String): String = input.lowercase(Locale.ROOT)
        .replace(Regex("^\\s*(hey\\s+|हे\\s+|হে\\s+)?(felria|फेलरिया|ফেলরিয়া)[\\s,!:.-]*"), "")
        .trim().trimEnd('।', '?', '!', '.')

    private val aliases = mapOf(
        "kaisi ho" to "how are you", "kaise ho" to "how are you",
        "kemon acho" to "how are you", "kemon achho" to "how are you",
        "কি করছো" to "how are you", "কি করছ" to "how are you",
        "youtube khol do" to "open youtube", "youtube khule dao" to "open youtube",
        "youtube chalu karo" to "open youtube", "youtube চালু করো" to "open youtube",
        "ইউটিউব খুলে দাও" to "open youtube", "यूट्यूब खोल दो" to "open youtube",
        "volume kam karo" to "volume down", "volume barhao" to "volume up",
        "volume komao" to "volume down", "volume barao" to "volume up",
        "kitne baje" to "what time is it", "koto baje" to "what time is it",
        "क्या समय हुआ है" to "what time is it", "কটা বাজে" to "what time is it",
        "amar mon kharap" to "i am sad", "mera man udas hai" to "i am sad",
        "ami bhalo achi" to "i am happy", "main khush hoon" to "i am happy",
        "amar sathe kotha bolo" to "talk to me", "mere saath baat karo" to "talk to me",
        "abar bolo" to "repeat that", "ফির বলো" to "repeat that", "फिर से बोलो" to "repeat that",
        "আবার বলো" to "repeat that", "phir se bolo" to "repeat that",
        "hindi mein baat karo" to "speak in hindi", "banglay bolo" to "speak in bengali",
        "বাংলায় বলো" to "speak in bengali", "हिंदी में बोलो" to "speak in hindi",
        "हिन्दी में बोलो" to "speak in hindi", "ইংরেজিতে বলো" to "speak in english",
        "अंग्रेज़ी में बोलो" to "speak in english",
        "ধন্যবাদ ফেলরিয়া" to "thanks", "শুভ সকাল" to "good morning", "सुप्रभात" to "good morning",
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

    /** Explicit language settings affect replies, not whether a request is authorized. */
    fun requestedReply(command: String): String? = when (command) {
        "speak in english", "reply in english", "talk in english" -> "en"
        "speak in hindi", "reply in hindi", "talk in hindi" -> "hi"
        "speak in bengali", "reply in bengali", "talk in bengali", "speak in bangla", "reply in bangla" -> "bn"
        "automatic language", "auto language", "reply in my language" -> "auto"
        else -> null
    }

    fun replyLanguage(mode: String?, words: String, previous: TalkLanguage?): TalkLanguage =
        TalkLanguage.values().firstOrNull { it.code == mode } ?: TalkLanguage.identify(words) ?: previous ?: TalkLanguage.EN

    fun weather(text: String): Boolean = text.contains(Regex("weather|temperature|how cold|cold today|cold day|mausam|kitni thand|abohawa|aajker weather|ajker weather|koto thanda|मौसम|तापमान|कितनी ठंड|আবহাওয়া|আবহাওয়া|তাপমাত্রা|আজ কত ঠান্ডা"))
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

