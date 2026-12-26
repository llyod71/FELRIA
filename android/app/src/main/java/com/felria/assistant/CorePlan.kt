package com.felria.assistant

internal object CorePlan {
    fun validModel(id: String) = Regex("[a-zA-Z0-9][a-zA-Z0-9._-]{0,119}").matches(id)
    fun order(question: String): List<IntelligenceProvider> {
        val q = question.lowercase(java.util.Locale.ROOT)
        val (technical, general, writing) = IntelligenceProvider.values()
        return when {
            Regex("""\b(code|program|calculate|solve|math|debug|formula|equation|algorithm|kotlin|python)\b|गणित|हल करो|कोड|গণিত|সমাধান|কোড""").containsMatchIn(q) -> listOf(technical, writing, general)
            Regex("""\b(write|draft|compare|analy[sz]e|summari[sz]e|poem|story|rewrite|essay)\b|लिखो|कहानी|कविता|লিখে দাও|গল্প|কবিতা""").containsMatchIn(q) -> listOf(writing, general, technical)
            else -> listOf(general, technical, writing)
        }
    }
}
