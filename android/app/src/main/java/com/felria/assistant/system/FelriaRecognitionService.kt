package com.felria.assistant.system

import android.content.Intent
import android.os.RemoteException
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/**
 * Assistant-role recognition component. Phase 2 uses FELRIA's existing real
 * offline microphone route in the owner-authenticated activity, NOT this
 * framework endpoint. The endpoint deliberately rejects direct requests,
 * because a framework caller has no FELRIA owner session or mic consent.
 * This is a security boundary, not a silent microphone or false result.
 */
class FelriaRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback) {
        try {
            listener.error(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
        } catch (_: RemoteException) {
            // Client disconnected. No microphone or worker was acquired.
        }
    }

    override fun onStopListening(listener: Callback) {
        // Nothing has been started by this endpoint.
    }

    override fun onCancel(listener: Callback) {
        // All framework start requests are denied; no capture exists to cancel.
    }
}
