package com.felria.assistant.system

import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

/** Android binds and creates the actual assistant window in the regular app process. */
class FelriaVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession =
        FelriaVoiceInteractionSession(this)
}
