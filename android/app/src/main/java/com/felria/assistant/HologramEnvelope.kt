package com.felria.assistant

// Peak-normalized RMS energy measured at 100 ms intervals in the bundled public clips.
// Values drive visual expression changes; they are not phoneme or viseme alignment.
internal object HologramEnvelope {
    val levels = mapOf(
        "felria_voice_happy" to intArrayOf(3, 9, 6, 6, 5, 2, 1, 4, 2, 1, 1, 1, 0, 8, 6, 5, 6, 4, 4, 2, 3, 1, 1, 0),
        "felria_voice_hello" to intArrayOf(0, 5, 6, 3, 2, 0, 7, 9, 9, 3, 5, 5, 2, 1, 8, 2, 7, 5, 6, 4, 3, 3, 2, 2, 1, 0, 1, 8, 4, 8, 6, 5, 2, 4, 5, 2, 1, 0),
        "felria_voice_joke" to intArrayOf(2, 9, 5, 5, 4, 4, 6, 5, 5, 4, 2, 4, 4, 2, 1, 2, 1, 0, 8, 8, 8, 3, 4, 1, 6, 6, 2, 2, 1, 1, 0, 0),
        "felria_voice_muted" to intArrayOf(2, 9, 4, 5, 4, 5, 3, 1, 1, 0),
        "felria_voice_sad" to intArrayOf(2, 9, 4, 4, 5, 3, 2, 3, 5, 4, 4, 3, 1, 1, 0, 0, 7, 6, 5, 6, 3, 1, 1, 4, 4, 3, 4, 3, 5, 4, 4, 2, 1, 1, 0, 0),
        "felria_voice_sample" to intArrayOf(0, 7, 7, 7, 5, 2, 2, 1, 0, 0, 9, 8, 4, 5, 4, 2, 1, 0, 5, 6, 6, 7, 4, 5, 3, 4, 6, 2, 5, 3, 1, 0, 0),
        "felria_voice_thanks" to intArrayOf(2, 9, 7, 4, 1, 3, 2, 0, 0, 7, 5, 4, 2, 7, 7, 2, 2, 1, 0),
        "felria_voice_unknown" to intArrayOf(2, 9, 7, 9, 5, 3, 7, 7, 5, 1, 5, 6, 6, 5, 2, 1, 0, 0, 1, 7, 8, 6, 7, 6, 3, 1, 6, 9, 8, 6, 8, 4, 5, 2, 7, 7, 4, 2, 3, 0, 3, 7, 8, 4, 7, 7, 7, 3, 2, 3, 1, 0, 0),
        "felria_voice_volume_down" to intArrayOf(2, 9, 7, 8, 8, 4, 4, 0, 2, 2, 2, 0, 0),
        "felria_voice_volume_up" to intArrayOf(2, 8, 6, 9, 7, 3, 3, 3, 1, 2, 1, 0),
        "felria_voice_youtube" to intArrayOf(4, 9, 6, 9, 7, 8, 2, 3, 2, 1, 0, 0)
    )
}
