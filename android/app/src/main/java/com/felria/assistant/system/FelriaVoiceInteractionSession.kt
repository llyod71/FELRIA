package com.felria.assistant.system

import android.app.KeyguardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.view.View
import android.view.WindowManager
import android.widget.Toast

/** Real system-managed assistant window; no overlay permission and no microphone before authentication. */
internal class FelriaVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {
    private var panel: SpatialAssistantPanel? = null
    private var visible = false
    private var handoffInProgress = false

    override fun onCreate() {
        super.onCreate()
        setDisabledShowContext(SHOW_WITH_ASSIST or SHOW_WITH_SCREENSHOT)
    }

    override fun onCreateContentView(): View =
        SpatialAssistantPanel(context, ::openRoute, ::closeSession).also {
            panel = it
            it.setActive(visible)
            it.updateAvailability(canOpen())
        }

    override fun onShow(args: Bundle?, showFlags: Int) {
        // Never use the content or command of any calling application.
        super.onShow(null, showFlags)
        visible = true
        handoffInProgress = false
        setDisabledShowContext(SHOW_WITH_ASSIST or SHOW_WITH_SCREENSHOT)
        window?.window?.apply {
            addFlags(WindowManager.LayoutParams.FLAG_SECURE or WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.30f)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            // Requires existing HIDE_OVERLAY_WINDOWS permission; system session is not an application overlay.
            setHideOverlayWindows(true)
            decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            decorView.importantForContentCapture = View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS
        }
        panel?.setActive(true)
        panel?.updateAvailability(canOpen())
    }

    override fun onHandleAssist(state: AssistState) {
        // Intentionally not collected, rendered, stored or forwarded.
    }

    override fun onHandleScreenshot(screenshot: Bitmap?) {
        // Intentionally not collected, rendered, stored or forwarded.
    }

    private fun canOpen(): Boolean = try {
        val guard = context.getSystemService(KeyguardManager::class.java)
        FelriaVoiceInteractionService.isSelected(context) &&
            guard != null && guard.isDeviceSecure && !guard.isDeviceLocked
    } catch (_: RuntimeException) { false }

    private fun openRoute(route: AssistRoute) {
        if (!visible || handoffInProgress) return
        if (!canOpen()) {
            panel?.updateAvailability(false)
            return
        }
        handoffInProgress = true
        val intent = AssistantLaunchRequest.issue(context, route)
        try {
            // System-supported assistant activity launch. A new or reused MainActivity
            // still performs its own fresh Android owner authentication before navigation.
            startAssistantActivity(intent)
            hide()
        } catch (_: RuntimeException) {
            AssistantLaunchRequest.revoke()
            handoffInProgress = false
            panel?.updateAvailability(canOpen())
            Toast.makeText(context, "Could not open FELRIA. Open the app manually.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun closeSession() {
        handoffInProgress = false
        panel?.setActive(false)
        hide()
    }

    override fun onHide() {
        visible = false
        panel?.setActive(false)
        super.onHide()
    }

    override fun onDestroy() {
        visible = false
        panel?.setActive(false)
        panel = null
        super.onDestroy()
    }
}
