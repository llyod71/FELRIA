package com.felria.assistant

/** Deterministic local dialogue, not a generative language model. Nothing is written to disk. */
internal class ConversationCore {
    enum class Topic { NONE, HAPPY, WORRIED, DAY, CHOICE, CLARIFY }
    data class Turn(val text: String, val publicSpeech: Boolean = true)
    private var topic = Topic.NONE
    private var lastReply: String? = null
    private var lastPublic = false

    fun reset() { topic = Topic.NONE; lastReply = null; lastPublic = false }
    fun record(text: String, publicSpeech: Boolean) {
        lastReply = text.take(4000)
        lastPublic = publicSpeech
    }

    private fun say(l: TalkLanguage, en: String, hi: String, bn: String, next: Topic = Topic.NONE): Turn {
        topic = next
        return Turn(l.text(en, hi, bn))
    }

    fun respond(command: String, raw: String, l: TalkLanguage): Turn? {
        val q = command.lowercase().trim().replace(Regex("[.!?,]+$"), "").trim()
        val r = raw.lowercase().trim().replace(Regex("[.!?,]+$"), "").trim()
        if (q in listOf("repeat that", "repeat your last answer", "say that again", "repeat")) {
            return lastReply?.let { Turn(it, lastPublic) } ?: say(l, "There isn't an earlier reply yet.", "अभी कोई पिछला जवाब नहीं है।", "এখনও আগের কোনও উত্তর নেই।")
        }
        if (q in listOf("hello", "hi", "hey", "hello felria", "hi felria", "good morning", "good evening", "good afternoon", "namaste", "নমস্কার", "হ্যালো", "नमस्ते")) {
            return say(l, "Hey, Master! How's your day going?", "नमस्ते! आज तुम्हारा दिन कैसा जा रहा है?", "হ্যালো! আজ তোমার দিন কেমন যাচ্ছে?", Topic.DAY)
        }
        if (q in listOf("how are you", "how are you doing", "how are you feeling", "how's it going", "कैसी हो", "কেমন আছো", "কেমন আছ")) {
            return say(l, "I'm ready to chat, Master. How has your day been?", "मैं बात करने के लिए तैयार हूँ। तुम्हारा दिन कैसा रहा?", "আমি কথা বলতে প্রস্তুত। তোমার দিন কেমন কাটল?", Topic.DAY)
        }
        if (q in listOf("who are you", "what are you", "tell me about yourself", "what is your name", "how old are you", "are you human", "तुम कौन हो", "তুমি কে")) {
            return say(l, "I'm FELRIA, your personal AI assistant. I don't have a human age, but I can chat, help with phone tasks and look up public information. What shall we talk about?", "मैं FELRIA हूँ, तुम्हारी निजी AI सहायक। मेरी इंसानी उम्र नहीं है। हम बात कर सकते हैं, फ़ोन के काम कर सकते हैं और सार्वजनिक जानकारी खोज सकते हैं।", "আমি FELRIA, তোমার ব্যক্তিগত AI সহকারী। আমার মানুষের মতো বয়স নেই। আমরা কথা বলতে পারি, ফোনের কাজে সাহায্য করতে পারি ও প্রকাশ্য তথ্য খুঁজতে পারি।")
        }
        if (q in listOf("talk to me", "talk with me", "chat with me", "let's talk", "lets talk", "can we talk", "be my friend", "i want to talk", "मेरे साथ बात करो", "আমার সাথে কথা বলো") ||
            r in listOf("can you talk with me", "can you talk to me", "can you chat with me")) {
            return say(l, "Of course, Master. Tell me what's on your mind. We can talk about your day, your plans, or something fun.", "ज़रूर। बताओ तुम्हारे मन में क्या है। हम तुम्हारे दिन, योजनाओं या किसी मज़ेदार बात पर चर्चा कर सकते हैं।", "অবশ্যই। তোমার মনে কী আছে বলো। দিনের কথা, পরিকল্পনা বা মজার কিছু নিয়ে কথা বলতে পারি।", Topic.DAY)
        }
        if (q in listOf("thank you", "thanks", "thanks felria", "thank you felria", "धन्यवाद", "ধন্যবাদ")) {
            return say(l, "You're welcome, Master. Anything else you'd like to talk about?", "कोई बात नहीं। और कुछ बात करना चाहोगे?", "স্বাগতম। আর কিছু নিয়ে কথা বলতে চাও?")
        }
        if (q in listOf("tell me a joke", "tell a joke", "another joke", "make me laugh", "चुटकुला सुनाओ", "একটা জোক বলো")) {
            return say(l, "Why did the phone need glasses? It lost its contacts!", "फ़ोन को चश्मे की ज़रूरत क्यों पड़ी? क्योंकि उसके कॉन्टैक्ट्स खो गए!", "ফোনের চশমা লাগল কেন? কারণ সে তার কন্ট্যাক্ট হারিয়ে ফেলেছে!")
        }
        // Match emotional statements, not commands or public questions about emotional topics.
        if (Regex("^(i (am|feel|felt|have been)|i'm|i’ve been|i am feeling|i feel very|i'm feeling) (really |so |very |a little |quite )?(sad|stressed|worried|upset|lonely|tired|nervous|anxious|unhappy|angry|exhausted|not okay)\\b").containsMatchIn(q) ||
            q in listOf("i had a bad day", "today was hard", "not good", "not great", "मुझे दुख हो रहा है", "मैं उदास हूँ", "আমার মন খারাপ", "আমি দুঃখিত")) {
            return say(l, "That sounds difficult, Master. Do you want to talk about what happened, or would you rather take a moment to relax?", "यह मुश्किल लग रहा है। क्या तुम बताना चाहोगे क्या हुआ, या कुछ देर आराम करना चाहोगे?", "শুনে মনে হচ্ছে কঠিন সময় যাচ্ছে। কী হয়েছে বলতে চাও, নাকি একটু বিশ্রাম নিতে চাও?", Topic.WORRIED)
        }
        if (Regex("^(i (am|feel)|i'm|i am feeling|i'm feeling) (very |really |so )?(happy|excited|great|good|proud)\\b").containsMatchIn(q) ||
            q in listOf("i had a great day", "i had a good day", "pretty good", "मैं खुश हूँ", "আমি খুশি")) {
            return say(l, "That's wonderful! What was the best part of your day?", "बहुत अच्छी बात है! आज की सबसे अच्छी बात क्या थी?", "দারুণ! আজকের দিনের সবচেয়ে ভালো মুহূর্ত কী ছিল?", Topic.HAPPY)
        }
        if (q in listOf("i am bored", "i'm bored", "i feel bored", "i don't know what to do", "i am feeling bored")) {
            return say(l, "Let's find something enjoyable. Would you prefer a joke, a little quiz, or planning something to do?", "कुछ मज़ेदार करते हैं। चुटकुला, छोटा क्विज़, या कोई योजना?", "চলো মজার কিছু করি। জোক, ছোট কুইজ, নাকি কিছু করার পরিকল্পনা?", Topic.CHOICE)
        }
        if (topic == Topic.CHOICE && q in listOf("joke", "a joke", "the joke")) return say(l, "Why did the phone need glasses? It lost its contacts!", "फ़ोन के कॉन्टैक्ट्स खो गए!", "ফোন তার কন্ট্যাক্ট হারিয়েছে!")
        if (topic == Topic.CHOICE && q in listOf("quiz", "a quiz", "the quiz")) return say(l, "Here's one: which planet is known as the Red Planet?", "कौन-सा ग्रह लाल ग्रह कहलाता है?", "কোন গ্রহকে লাল গ্রহ বলা হয়?", Topic.CLARIFY)
        if (q == "mars") return say(l, "Mars is the Red Planet. Nice!", "मंगल लाल ग्रह है। सही!", "মঙ্গল লাল গ্রহ। ঠিক!")
        if (topic != Topic.NONE && q in listOf("yes", "yeah", "yep", "sure", "okay", "ok", "no", "not now", "maybe", "हाँ", "না", "হ্যাঁ")) {
            return if (q in listOf("no", "not now", "না")) say(l, "No problem. We can change the subject whenever you like.", "कोई बात नहीं। हम विषय बदल सकते हैं।", "কোনও সমস্যা নেই। চাইলে অন্য বিষয়ে কথা বলি।")
            else say(l, "Go ahead, Master. Tell me a little more.", "बताओ, मैं सुन रही हूँ।", "বলো, আমি শুনছি।", Topic.CLARIFY)
        }
        // Follow-ups that clearly remain personal are handled locally; unrelated questions
        // are passed to the existing device/public-query router.
        if (topic != Topic.NONE && Regex("^(because|well,? i |i (went|met|got|had|did|was|passed|failed|studied|played|worked|tried)|my (day|exam|school|friend))\\b").containsMatchIn(r)) {
            return when (topic) {
                Topic.HAPPY -> say(l, "It sounds like that meant a lot to you. What did you enjoy most?", "लगता है यह तुम्हारे लिए खास था। सबसे अच्छा क्या लगा?", "মনে হচ্ছে এটা তোমার কাছে বিশেষ ছিল। সবচেয়ে ভালো কী লেগেছে?", Topic.HAPPY)
                Topic.WORRIED -> say(l, "Thanks for telling me. What would help right now: talking it through or working out a small next step?", "बताने के लिए धन्यवाद। अभी क्या मदद करेगा—बात करना या अगला छोटा कदम सोचना?", "বলার জন্য ধন্যবাদ। এখন কী সাহায্য করবে—কথা বলা নাকি পরের ছোট পদক্ষেপ ভাবা?", Topic.WORRIED)
                else -> say(l, "I hear you. How did that go for you?", "समझ रही हूँ। तुम्हारे लिए वह कैसा रहा?", "বুঝতে পারছি। তোমার জন্য সেটা কেমন ছিল?", Topic.DAY)
            }
        }
        if (q in listOf("what do you mean", "i don't understand", "i did not understand", "explain again")) {
            return say(l, "Which part should I explain? You can ask me to repeat the last answer or ask a more specific question.", "कौन-सा हिस्सा समझाऊँ? पिछला जवाब दोहराने या किसी खास सवाल के लिए कह सकते हो।", "কোন অংশটা বুঝিয়ে বলব? আগের উত্তর আবার বলতে বা নির্দিষ্ট প্রশ্ন করতে বলো।", Topic.CLARIFY)
        }
        return null
    }

    fun clarify(l: TalkLanguage, personal: Boolean): Turn = if (personal)
        say(l, "I'm listening, Master. Would you like to talk about how you're feeling, make a plan, or ask me a specific question? I can keep this conversation on your phone, but complex private questions need a local reasoning model.", "मैं सुन रही हूँ। क्या तुम अपनी भावनाओं के बारे में बात करना चाहते हो, कोई योजना बनाना चाहते हो, या कोई खास सवाल पूछना चाहते हो? जटिल निजी सवालों के लिए स्थानीय AI मॉडल चाहिए।", "আমি শুনছি। অনুভূতি নিয়ে কথা বলতে চাও, পরিকল্পনা করতে চাও, নাকি নির্দিষ্ট প্রশ্ন করতে চাও? জটিল ব্যক্তিগত প্রশ্নের জন্য স্থানীয় AI মডেল দরকার।", Topic.CLARIFY)
    else say(l, "I didn't quite catch that, Master. Is it something you want to talk about, a question you want answered, or a phone task?", "मैं ठीक से समझ नहीं पाई। क्या यह बातचीत है, कोई सवाल है, या फ़ोन का काम?", "ঠিক বুঝতে পারিনি। এটা কি কথাবার্তা, কোনও প্রশ্ন, নাকি ফোনের কাজ?", Topic.CLARIFY)
}
