package com.felria.assistant.system

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.felria.assistant.MainActivity
import java.util.UUID

/** In-process, single-use navigation ticket. Never carries a spoken command, query or credential. */
internal enum class AssistRoute {
    HOME, TALK, TYPE, RESEARCH, TOOLS, CAPABILITIES, PRIVACY, VOICE_SETUP, SETTINGS
}

internal object AssistantLaunchRequest {
    private const val EXTRA = "com.felria.assistant.internal.NAVIGATION_TICKET"
    private const val DELIVERY_MS = 20_000L
    private const val AUTH_MS = 90_000L

    internal data class Destination(val route: AssistRoute, val expiresAt: Long) {
        fun valid(): Boolean = SystemClock.elapsedRealtime() <= expiresAt
    }
    private data class Ticket(val id: String, val route: AssistRoute, val expiresAt: Long)
    private var pending: Ticket? = null

    @Synchronized
    fun issue(context: Context, route: AssistRoute): Intent {
        val ticket = Ticket(UUID.randomUUID().toString(), route,
            SystemClock.elapsedRealtime() + DELIVERY_MS)
        pending = ticket
        return Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA, ticket.id)
    }

    @Synchronized
    fun consume(intent: Intent?): Destination? {
        // Untrusted extras from exported activities are never interpreted as routes.
        val supplied = try { intent?.getStringExtra(EXTRA) } catch (_: RuntimeException) { null }
        val ticket = pending ?: return null
        if (SystemClock.elapsedRealtime() > ticket.expiresAt) {
            pending = null
            return null
        }
        if (supplied == null || supplied != ticket.id) return null
        pending = null
        return Destination(ticket.route, SystemClock.elapsedRealtime() + AUTH_MS)
    }

    @Synchronized
    fun revoke() { pending = null }
}
