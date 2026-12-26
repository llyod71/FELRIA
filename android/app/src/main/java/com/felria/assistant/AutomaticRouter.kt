package com.felria.assistant

/** Deliberately deterministic local intent routing; remote output never executes device actions. */
internal object AutomaticRouter {
    enum class Route { PRIVATE, DEVICE, WEATHER, REFERENCE, WEB, REASONING, UNKNOWN }

    fun command(text: String): String {
        val t = text.replace(Regex("^(please +|could you +|can you +|would you +)+"), "")
            .replace(Regex("^what[’']s +"), "what is ")
            .replace(Regex("^who[’']s +"), "who is ")
            .replace(Regex(" +please$"), "").trim()
        return when (t) {
            "open the youtube app", "open youtube app", "launch the youtube app", "start youtube" -> "open youtube"
            "turn down the volume", "turn volume down", "lower the volume", "decrease the volume" -> "volume down"
            "turn up the volume", "turn volume up", "raise the volume", "increase the volume" -> "volume up"
            "mute the music", "mute the media" -> "mute music"
            "unmute the music", "unmute the media" -> "unmute music"
            "open the settings", "open phone settings" -> "open settings"
            else -> t
        }
    }

    private val personal = Regex(
        "\\b(my|mine|myself|i am|i'm|i feel|i have|i need|we are|our|remember|password|passcode|otp|api key|private message|bank account|contact list|phone number|address)\\b|मेरा|मेरी|मेरे|मुझे|मेरा पासवर्ड|আমার|আমাকে",
        RegexOption.IGNORE_CASE)
    private val device = Regex(
        "^(open|launch|start|stop|close|install|uninstall|delete|remove|unlock|lock|send|text|message|call|dial|answer|accept|decline|reject|mute|unmute|turn on|turn off|turn up|turn down|connect|disconnect|play|pause|set|change|enable|disable|read my|show my|take a screenshot)\\b",
        RegexOption.IGNORE_CASE)
    private val fresh = Regex("\\b(latest|breaking|live|current|currently|today|tonight|yesterday|recent|news|score|scores|price now|right now|this week|tomorrow|won|winning|wins|result)\\b|আজ|গতকাল|সর্বশেষ|লাইভ|আজকের|आज|ताज़ा|ताजा|नवीनतम|लाइव|कल", RegexOption.IGNORE_CASE)
    private val creative = Regex("^(write|draft|compose|create|generate|solve|calculate|compare|summarize|summarise|translate|help me understand|explain how to|explain why|why |how (can|should|would|to) )\\b|लिखो|समझाओ|অনুবাদ|লিখে দাও|ব্যাখ্যা করো", RegexOption.IGNORE_CASE)
    private val reference = Regex("^(define|explain|describe|what (is|are|was|were)|who (is|was|were)|where (is|was)|when (was|did)|how (does|do)|tell me about|give me information about|search wikipedia|wikipedia)\\b|क्या है|कौन है|সম্পর্কে বলো|কী|কি|কে|উইকিপিডিয়া|विकिपीडिया", RegexOption.IGNORE_CASE)

    fun classify(canonical: String, publicSearch: Boolean = false): Route {
        val q = command(canonical)
        if (q.isBlank()) return Route.UNKNOWN
        if (device.containsMatchIn(q)) return Route.DEVICE
        if (personal.containsMatchIn(q)) return Route.PRIVATE
        if (Regex("^(write|draft|compose|create|generate|solve|calculate|compare|translate)\\b").containsMatchIn(q)) return Route.REASONING
        // Weather commands may need a city; no user location is silently obtained.
        if (ConversationLanguage.weather(q) && !Regex("^(what is|define|explain) (weathering|temperature scale|temperature in physics|weather patterns)").containsMatchIn(q)) return Route.WEATHER
        // Explicit Wikipedia requests are respected even if a topic mentions recent events.
        if (q.startsWith("search wikipedia ") || q.startsWith("wikipedia ") ||
            q.startsWith("विकिपीडिया ") || q.startsWith("উইকিপিডিয়া ")) return Route.REFERENCE
        if (ResearchBrief.sports(q) || Regex("""\b(headlines|breaking news)\b|খবর|সংবাদ|समाचार|खबर""").containsMatchIn(q) || ConversationLanguage.webTopic(q) || fresh.containsMatchIn(q) ||
            q.startsWith("search ") || q.startsWith("look up ") || q.startsWith("find information ")) return Route.WEB
        if (creative.containsMatchIn(q)) return Route.REASONING
        if (ConversationLanguage.wikiTopic(q) || reference.containsMatchIn(q)) return Route.REFERENCE
        if (publicSearch) return Route.REFERENCE
        // A clear public-looking question can be reviewed for reasoning; an
        // unsupported imperative or unclassified personal chat is not forwarded.
        if (Regex("^(what|who|when|where|why|how|is|are|does|do|can|could|would|should) +").containsMatchIn(q)) return Route.REASONING
        return Route.UNKNOWN
    }

    fun referenceTopic(q: String): String {
        val text = command(q)
        val stripped = ConversationLanguage.wikiQuery(text)
        return if (stripped != text) stripped.removePrefix("for ").trim()
        else text.replace(Regex("^(wikipedia|define|explain|describe|what are|what was|what were|who was|who were|where is|when was|when did|give me information about) +"), "").trim()
    }
}

