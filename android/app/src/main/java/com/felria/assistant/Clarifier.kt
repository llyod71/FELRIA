package com.felria.assistant

/** One turn of clarification. This class returns speech only, never a command. */
internal class Clarifier {
    private var pending = false
    private var lesson = false
    private var local = ""
    fun reset() { pending = false; lesson = false; local = "" }
    fun localOnly(q:String) = q.isNotEmpty() && local == q

    fun reply(q: String, l: TalkLanguage, hasHistory: Boolean): String? {
        val completing = pending
        val active = lesson
        reset()
        fun say(en:String,hi:String,bn:String) = l.text(en,hi,bn)
        if (q in prompts) {
            pending = true
            return say("What would you like me to explain?", "क्या समझाऊँ?", "কী বুঝিয়ে বলব?")
        }
        if (q in comparisons) {
            pending = true
            return say("Which two things should we compare, and what matters most to you?",
                "किन दो चीज़ों की तुलना करूँ और तुम्हारे लिए क्या ज़रूरी है?",
                "কোন দুটো জিনিসের তুলনা করব আর তোমার কাছে কোন বিষয়টা বেশি জরুরি?")
        }
        if ((active || completing) && q in setOf("cancel","never mind","nevermind","leave it","रहने दो","থাক"))
            return say("Okay, let's leave that there.", "ठीक है, छोड़ देते हैं।","আচ্ছা, থাক।")
        if (q in setOf("explain active recall","what is active recall","tell me about active recall") ||
            (completing && q in setOf("active recall","active recall vs rereading","rereading vs active recall"))) {
            lesson = true
            return say("Rereading shows you the answer. Active recall means closing the book, answering from memory, then checking what you missed.",
                "दोबारा पढ़ते समय जवाब सामने होता है। एक्टिव रिकॉल में किताब बंद करके याद से जवाब देते हो और फिर गलतियाँ जाँचते हो।",
                "আবার পড়লে উত্তরটা সামনে থাকে। অ্যাক্টিভ রিকলে বই বন্ধ করে মনে করে উত্তর বলো, তারপর মিলিয়ে দেখো।")
        }
        if (active && q in follow) {
            lesson = true
            return when(q) {
                "why","why does that work","क्यों","কেন" -> say("A familiar page can feel easy. Trying to answer without looking shows exactly where you get stuck.",
                    "पन्ना जाना-पहचाना लग सकता है। बिना देखे जवाब देने से पता चलता है कि कहाँ अटकते हो।",
                    "পাতাটা চেনা লাগতে পারে। না দেখে উত্তর দিলে বোঝা যায় কোথায় আটকে যাচ্ছ।")
                "make it shorter","in simpler words","explain it simply","आसान भाषा में बताओ","সহজ করে বলো" ->
                    say("Close the book. Answer from memory. Check your answer.","किताब बंद करो। याद से बोलो। फिर मिलाओ।","বই বন্ধ করো। মনে করে বলো। তারপর মিলিয়ে নাও।")
                else -> say("After reading about photosynthesis, close the book. What do plants need to make sugar? Try answering before you check the page.",
                    "प्रकाश संश्लेषण पढ़कर किताब बंद करो। पौधों को शर्करा बनाने के लिए क्या चाहिए? जवाब देकर मिलाओ।",
                    "সালোকসংশ্লেষ পড়ে বই বন্ধ করো। চিনি বানাতে গাছের কী লাগে? উত্তর দিয়ে মিলিয়ে দেখো।")
            }
        }
        if (!hasHistory && q in follow)
            return say("Which topic do you mean?", "किस विषय की बात कर रहे हो?", "কোন বিষয়ের কথা বলছ?")
        // Send a short continuation only to local reasoning. Never concatenate it into a routed request.
        val continuation = completing && q.length in 1..120 &&
            !Regex("^(open|call|send|delete|play|set|search|turn|launch|start|stop|what|who|when|where|how|is|can|tell|forget|remember)\\b").containsMatchIn(q) &&
            q.matches(Regex("[a-z0-9][a-z0-9 ',-]*"))
        if (continuation) local = q
        return null
    }
    companion object {
        val prompts = setOf("tell me about","can you explain","explain","what is","what are","मुझे समझाओ","বুঝিয়ে বলো")
        val comparisons = setOf("compare","what's the difference between","what is the difference between","तुलना करो","তুলনা করো")
        val follow = setOf("give me an example","for example","show me an example","can you give me an example","why does that work","why","how","make it shorter","in simpler words","explain it simply","एक उदाहरण दो","কিছু উদাহরণ দাও","একটা উদাহরণ দাও","क्यों","কেন","आसान भाषा में बताओ","সহজ করে বলো")
    }
}
