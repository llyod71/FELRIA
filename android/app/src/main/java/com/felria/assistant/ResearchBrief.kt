package com.felria.assistant

internal data class ResearchBrief(val sources: List<WebResult>, val text: String) {
    companion object {
        private val fixture = Regex("""\b([a-z]{2,5}) +(?:vs\.?|versus|v\.) +([a-z]{2,5})\b""", RegexOption.IGNORE_CASE)
        private val teams = setOf("KKR","MI","CSK","RCB","PBKS","SRH","DC","RR","GT","LSG")
        private fun pair(query:String):List<String> {
            val match = fixture.find(query) ?: return emptyList()
            return match.groupValues.drop(1).map { it.uppercase() }.distinct().filter { it in teams }
        }
        fun sports(query:String) = pair(query).size == 2 || Regex("""\b(scorecard|standings|fixtures|match results|sports headlines)\b|স্কোর|स्कोर""", RegexOption.IGNORE_CASE).containsMatchIn(query)
        fun window(query:String):String {
            val q=query.lowercase()
            if (Regex("""\b(?:19|20)\d\d\b""").containsMatchIn(q)) return ""
            if (Regex("""\b(live|today|tonight|breaking|right now)\b|আজ|আজকের|लाइव|आज""").containsMatchIn(q)) return "pd"
            return if (sports(q) || Regex("""\b(latest|news|yesterday|this week|recent|score|scores)\b|খবর|সংবাদ|समाचार|खबर""").containsMatchIn(q)) "pw" else ""
        }
        private fun winner(title:String, sides:List<String>):String? {
            if (sides.size != 2 || '?' in title || Regex("""\b(will|could|may|predict\w*|can|if|must|would|should|preview|might|did|to beat|how to|needs? to)\b""",RegexOption.IGNORE_CASE).containsMatchIn(title)) return null
            return sides.singleOrNull { a ->
                val b=sides.first { it!=a }
                Regex("""\b$a\s+(?:beat|beats|defeat|defeated|defeats|won against)\s+$b\b""",RegexOption.IGNORE_CASE).containsMatchIn(title)
            }
        }
        fun make(query:String,rows:List<WebResult>):ResearchBrief {
            val hosts=mutableSetOf<String>()
            val titles=mutableSetOf<String>()
            val sources=rows.filter {
                val host=it.host.lowercase().removePrefix("www.").trimEnd('.')
                val title=it.title.lowercase().replace(Regex("""[\p{P}\s]+""")," ").trim()
                if(host.isBlank() || title.isBlank() || host in hosts || title in titles) false
                else { hosts.add(host); titles.add(title); true }
            }.take(5)
            val sides=pair(query)
            val claims=sources.mapNotNull { winner(it.title,sides) }
            val text=when {
                sources.isEmpty() -> "No matching sources were available. Try a different search or a wider date range."
                claims.distinct().size>1 -> "Headlines name different winners. Check the match dates and official scorecard before relying on a result."
                sources.size==1 -> "Only one distinct result was available. I couldn't cross-check it."
                claims.size>=2 -> "${claims.size} headlines report ${claims.first()} as the winner. Check the fixture date and final scorecard."
                sports(query) -> "I found ${sources.size} sites, but couldn't establish a matching result. Check the scorecard and match date."
                else -> "I found ${sources.size} sites. Compare the excerpts and dates below. They may share the same original report."
            }
            return ResearchBrief(sources,text)
        }
    }
}
