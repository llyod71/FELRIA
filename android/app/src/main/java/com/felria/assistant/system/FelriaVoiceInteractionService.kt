package com.felria.assistant.system

import android.content.ComponentName
import android.content.Context
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession

/** Lightweight framework entry, hosted independently of native speech/model/UI work. */
class FelriaVoiceInteractionService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        // Explicitly opt out of reading the app behind FELRIA, including screenshots.
        setDisabledShowContext(VoiceInteractionSession.SHOW_WITH_ASSIST or
            VoiceInteractionSession.SHOW_WITH_SCREENSHOT)
    }

    companion object {
        internal fun isSelected(context: Context): Boolean = try {
            VoiceInteractionService.isActiveService(context, ComponentName(context, FelriaVoiceInteractionService::class.java))
        } catch (_: RuntimeException) { false }
    }
}
