package com.felria.assistant

import java.util.Locale

/** Ephemeral, on-device dialogue only. No tools, network, storage or speaker authorization. */
internal class LiveConversation {
    private val turns = ArrayDeque<Pair<String, String>>()

    fun clear() = turns.clear()

    fun remember(question: String, response: String) {
        if (privateCredential(question) || privateCredential(response)) {
            clear()
            return
        }
        if (turns.size >= 4) turns.removeFirst()
        turns.addLast(clean(question, 180) to clean(response, 230))
    }

    fun context(): String {
        val selected = ArrayDeque<String>()
        var used = 0
        for ((q, a) in turns.reversed()) {
            val item = "Owner: $q\nFELRIA: $a"
            if (used + item.length + 1 > 820) break
            selected.addFirst(item)
            used += item.length + 1
        }
        return selected.joinToString("\n")
    }

    companion object {
        const val MAX_TURNS = 12
        const val SESSION_MS = 300_000L
        private val credential = Regex("\\b(password|passcode|otp|api key|secret key|pin number)\\b", RegexOption.IGNORE_CASE)
        fun privateCredential(text: String) = credential.containsMatchIn(text)
        fun stopRequested(text: String): Boolean = text.lowercase(Locale.ROOT).trim()
            .replace(Regex("[.!?,]+$"), "").trim() in setOf(
                "stop conversation", "end conversation", "stop talking", "goodbye felria",
                "बातचीत बंद करो", "কথা বলা বন্ধ করো", "baat band karo", "kotha bola bondho koro")
        fun identity(text: String): Boolean = text.lowercase(Locale.ROOT).trim()
            .replace(Regex("[.!?,]+$"), "").trim() in setOf("who are you", "what are you", "are you human",
                "how old are you", "what is your name", "तुम कौन हो", "তুমি কে")
        fun clean(text: String, limit: Int): String = text.replace(Regex("<\\|[^<>]{1,80}\\|>"), "")
            .replace(Regex("[\\r\\n\\t]+"), " ").trim().take(limit)
        fun system(language: String, live: Boolean): String =
            "You are FELRIA, a friendly female AI assistant, not human. Reply in $language. Understand native-script and Romanized Hindi/Bengali, including natural mixed-language phrasing. Use the selected language and its usual script; do not translate unless asked. " +
                (if (live) "Speak naturally in 1 to 3 short sentences. Respond directly to what the owner just said. Use earlier turns to understand references and corrections. Ask one useful follow-up only when appropriate. Vary your phrasing. If words are unclear, ask specifically what was meant. Do not correct grammar unless asked. " else
                    "Answer directly and naturally. Use earlier turns to understand follow-ups. Avoid boilerplate and repetitive questions. ") +
                "Use Master or Llyod occasionally, not every sentence. Be honest when unsure. This dialogue has no tools, internet or device control. Never claim an action happened. For a phone action or current web information, ask the owner to use reviewed mode. Do not request secrets or give dangerous or illegal instructions."
    }
}
