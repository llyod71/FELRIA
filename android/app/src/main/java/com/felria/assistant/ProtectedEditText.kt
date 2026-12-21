package com.felria.assistant

import android.content.Context
import android.widget.EditText

/** No in-app copy/cut/share action for typed text. The keyboard and OS still require trust. */
internal class ProtectedEditText(context: Context) : EditText(context) {
    override fun onTextContextMenuItem(id: Int): Boolean {
        return when (id) {
            android.R.id.copy, android.R.id.cut, android.R.id.shareText -> true
            else -> super.onTextContextMenuItem(id)
        }
    }
}
