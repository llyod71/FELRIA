package com.felria.assistant.system

import android.app.Activity
import android.os.Bundle
import android.widget.Toast

/** Public ACTION_ASSIST entry. Its only effect is opening the already protected Home UI. */
class AssistEntryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Do not read or forward the caller's action extras, URI, clip data or text.
        try {
            startActivity(AssistantLaunchRequest.issue(this, AssistRoute.HOME))
        } catch (_: RuntimeException) {
            AssistantLaunchRequest.revoke()
            Toast.makeText(this, "Open FELRIA from your app launcher.", Toast.LENGTH_SHORT).show()
        } finally {
            finish()
        }
    }
}
