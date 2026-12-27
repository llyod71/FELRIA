package com.felria.assistant

internal class CommandQueue(val steps: List<Step>) {
    data class Step(val label:String, val phone:PhoneActionCore.Action?=null,
                    val title:String?=null, val update:Pair<Int,String>?=null)
    private val results = mutableListOf<String>()
    val index get() = results.size
    val done get() = index == steps.size
    val current get() = steps.getOrNull(index)
    fun record(expected:Int, text:String):Boolean {
        if (done || expected != index) return false
        results.add(text)
        return true
    }
    fun report() = steps.mapIndexed { i, s ->
        "${i+1}. ${s.label}\n" + (results.getOrNull(i) ?: if(i==index) "Next" else "Waiting")
    }.joinToString("\n\n")
    companion object {
        private val separator = Regex("""(?i)\s*,?\s+(?:and\s+then|then)\s+|\s+and\s+(?=(?:add task|plan task|complete task|review task|reopen task|task report|show tasks|set |open |launch |pause |resume |play |stop |next |previous |check battery|tell me the time)\b)""")
        fun split(raw:String):List<String>? {
            val s=raw.trim().replaceFirst(Regex("""(?i)^(?:(?:hey +)?felria[,! ]+)?(?:please +)?"""),"").trimEnd('.','!','?')
            if(!Regex("""(?i)^(?:(?:add|plan|complete|review|reopen) task|task report|show tasks|set|change|media volume|volume|pause|resume|play|stop|skip|next|previous|open|launch|check battery|check my battery|battery level|battery status|tell me the time|what time is it|today's date|current date|what day is it|show my tasks)\b""").containsMatchIn(s)) return null
            val parts=separator.split(s).map { it.trim() }
            return parts.takeIf { it.size>1 }
        }
        fun parse(parts:List<String>, allowSingle:Boolean=false):CommandQueue {
            require(parts.size in 2..6 || (allowSingle && parts.size==1)) { "Use two to six steps." }
            val steps=parts.mapIndexed { i, words ->
                require(!LiveConversation.privateCredential(words)) { "Leave credentials out of routines." }
                val text=words.replaceFirst(Regex("(?i)^please +"),"")
                val cmd=text.lowercase(java.util.Locale.ROOT)
                val add=Regex("(?i)^(?:add|plan) task +(.+)$").matchEntire(text)
                val change=Regex("^(complete|review|reopen) task ([1-9][0-9]{0,4})$").matchEntire(cmd)
                when {
                    add!=null -> {
                        val title=add.groupValues[1].trim()
                        require(title.length in 1..180 && title.none { it.isISOControl() }) { "Check the title at step ${i+1}." }
                        Step("Add task • $title",title=title)
                    }
                    change!=null -> Step(text,update=change.groupValues[2].toInt() to when(change.groupValues[1]){
                        "complete" -> "Done"
                        "review" -> "Needs review"
                        else -> "Planned"
                    })
                    cmd in setOf("task report","show tasks","show my tasks") -> Step("Task report")
                    cmd in setOf("check battery","battery level","check my battery","battery status") -> Step("Battery level")
                    cmd in setOf("today's date","todays date","current date","what day is it","what is the date") -> Step("Local date")
                    cmd in setOf("tell me the time","what time is it","time") -> Step("Local time")
                    else -> {
                        val a=CommandEngine.parseCore(cmd,text)
                        when(a) {
                            is PhoneActionCore.Action.Media,is PhoneActionCore.Action.Volume -> Unit
                            is PhoneActionCore.Action.Timer,is PhoneActionCore.Action.Alarm,is PhoneActionCore.Action.Launch ->
                                require(i==parts.lastIndex) { "Place the app, timer or alarm last." }
                            else -> throw IllegalArgumentException("I couldn't understand step ${i+1}.")
                        }
                        Step(CommandEngine.describe(requireNotNull(a)),phone=a)
                    }
                }
            }
            return CommandQueue(steps)
        }
    }
}
