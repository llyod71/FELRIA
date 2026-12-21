package com.felria.assistant

import android.app.Activity
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal

/**
 * Platform-owned authentication. No app-managed PIN, face image or fingerprint template.
 * Future owner speaker verification is a separate layer, not an alternative to this gate.
 */
internal class OwnerAccessGate(private val activity: Activity) {
    private val allowed = BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL
    private var active: CancellationSignal? = null

    fun request(onSuccess: () -> Unit, onDenied: (String) -> Unit) {
        if (active != null) return
        val keyguard = activity.getSystemService(KeyguardManager::class.java)
        val manager = activity.getSystemService(BiometricManager::class.java)
        if (!keyguard.isDeviceSecure || manager.canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) {
            onDenied("Access denied. Set up a secure Android screen lock and try again.")
            return
        }
        val signal = CancellationSignal()
        active = signal
        try {
            BiometricPrompt.Builder(activity)
                .setTitle("Unlock FELRIA")
                .setSubtitle("Verify your identity")
                .setAllowedAuthenticators(allowed)
                .build()
                .authenticate(signal, activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        if (active !== signal) return
                        active = null
                        onSuccess()
                    }
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (active !== signal) return
                        active = null
                        onDenied("Identity not verified. Access denied. Try again.")
                    }
                    override fun onAuthenticationFailed() {
                        if (active === signal) onDenied("Identity not verified. Access remains locked.")
                    }
                })
        } catch (_: RuntimeException) {
            if (active === signal) active = null
            onDenied("Authentication unavailable. Access denied.")
        }
    }

    fun cancel() {
        val signal = active
        active = null
        signal?.cancel()
    }
}
