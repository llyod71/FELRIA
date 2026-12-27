package com.felria.assistant

internal data class PersonalShortcut(val names:List<String>, val script:String) {
    fun plan():CommandQueue {
        val parts = CommandQueue.split(script) ?: listOf(script)
        val plan = CommandQueue.parse(parts, allowSingle = true)
        require(plan.steps.none { it.update != null }) { "Numbered tasks can change. Use task updates in one-time routines only." }
        return plan
    }
    companion object {
        fun normalize(s:String) = s.trim().lowercase(java.util.Locale.ROOT).replace(Regex("""\s+""")," ")
        fun invocation(s:String):String? {
            val q = normalize(s).replaceFirst(Regex("""^(?:(?:hey )?felria[,! ]+)?(?:please )?"""),"").trimEnd('.','!','?','।')
            return Regex("""^(?:run(?: my)?(?: shortcut| routine)?|start routine|shortcut) (.+)$""").matchEntire(q)?.groupValues?.get(1)
        }
        fun create(names:String, script:String, others:List<PersonalShortcut>):PersonalShortcut {
            val aliases=names.split(',').map { normalize(it) }
            require(aliases.size in 1..3 && aliases.all { it.length in 2..40 && Regex("""[\p{L}\p{N}][\p{L}\p{M}\p{N} ]+""").matches(it) }) {
                "Use one to three names of 2–40 letters, numbers or spaces, separated by commas."
            }
            require(!LiveConversation.privateCredential(names) && !LiveConversation.privateCredential(script)) { "Keep credentials out of shortcuts." }
            require(aliases.distinct().size==aliases.size && others.none { it.names.any { n -> n in aliases } }) { "Each name must be unique." }
            require(others.size<20) { "Remove a shortcut to make space." }
            val body=script.trim().replace(Regex("""\s+""")," ").trimEnd('.','?','!')
            require(body.length in 1..500) { "Enter a command up to 500 characters." }
            require(invocation(body)==null) { "Use the steps themselves instead of another shortcut." }
            return PersonalShortcut(aliases,body).also { it.plan() }
        }
    }
}
