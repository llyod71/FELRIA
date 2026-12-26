package com.felria.assistant

/** Only predefined public titles are ever submitted by automatic learning. */
internal object LearningTopics {
    val categories = linkedMapOf(
        "Science" to listOf("Photosynthesis", "Gravity", "Rainbow", "Cell (biology)", "Solar System", "Electromagnetic radiation", "Water cycle", "Plate tectonics"),
        "Technology" to listOf("Computer network", "Artificial intelligence", "Data compression", "Algorithm", "Computer graphics", "Programming language", "Database", "Cryptography"),
        "History & geography" to listOf("Indus Valley Civilisation", "Silk Road", "Bengal", "Indian Ocean", "Himalayas", "Ancient Egypt", "History of mathematics", "Printing press"),
        "Arts & language" to listOf("Bengali language", "Hindi", "English language", "Literature", "Animation", "Architecture", "Colour theory", "Poetry"),
        "Mathematics" to listOf("Geometry", "Algebra", "Probability", "Prime number", "Pythagorean theorem", "Calculus", "Statistics", "Trigonometry"))
    fun next(category: String, cursor: Int): String? = categories[category]?.let { it[Math.floorMod(cursor, it.size)] }
}
