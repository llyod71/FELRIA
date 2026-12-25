package com.felria.assistant

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.view.KeyEvent
import java.util.Locale
import kotlin.math.roundToInt

/** Only explicit owner-reviewed commands reach these local Android APIs, never generated AI text. */
internal object PhoneActionCore {
    sealed interface Action {
        data class Launch(val label: String) : Action
        data class PlaySearch(val query: String) : Action
        data class Media(val key: Int, val description: String) : Action
        data class Volume(val percent: Int) : Action
        data class Alarm(val hour: Int, val minute: Int) : Action
        data class Timer(val seconds: Int) : Action
        data class Calendar(val title: String?) : Action
        data class Email(val body: String) : Action
        data class Help(val description: String) : Action
        object Screen : Action
        object Menu : Action
    }

    private fun originalText(raw: String) = raw.trim()
        .replaceFirst(Regex("^\\s*(?:hey\\s+)?felria[\\s,!:.-]+", RegexOption.IGNORE_CASE), "")
    private fun suffix(raw: String, pattern: String): String =
        originalText(raw).replaceFirst(Regex(pattern, RegexOption.IGNORE_CASE), "").trim().take(4000)

    fun parse(command: String, raw: String): Action? {
        val c = command.trim().lowercase(Locale.ROOT)
        return when {
            c in setOf("action core", "phone actions", "device controls") -> Action.Menu
            c in setOf("read screen", "read my screen", "what's on my screen", "what is on my screen", "read screenshot", "understand my screen") -> Action.Screen
            c in setOf("read gmail", "read email", "read emails", "read my emails", "read my email", "check my email", "check email") ->
                Action.Help("I can open your mail app and prepare drafts. Inbox access is not connected; use the mail app to choose what to share.")
            c.matches(Regex("^(?:draft|write|compose|send)(?: an?)? (?:email|mail)(?:\\b.*)?$")) ->
                Action.Email(suffix(raw, "^(?:draft|write|compose|send)(?: an?)? (?:email|mail)(?:\\s+|$)"))
            c in setOf("show calendar", "show my calendar", "open calendar", "my calendar") -> Action.Calendar(null)
            c.startsWith("remind me to ") -> Action.Calendar(suffix(raw, "^remind me to\\s+"))
            c.startsWith("add calendar event ") -> Action.Calendar(suffix(raw, "^add calendar event\\s+"))
            c in setOf("new calendar event", "add calendar event", "set reminder", "create reminder") -> Action.Calendar("")
            c.startsWith("set alarm") || c.startsWith("set an alarm") -> parseAlarm(c)
            c.startsWith("set timer") || c.startsWith("set a timer") -> parseTimer(c)
            c.matches(Regex("^(?:set )?(?:media )?volume(?: to)? \\d{1,3}(?:\\s*(?:%|percent))?$")) -> {
                val n = Regex("\\d+").find(c)!!.value.toInt()
                if (n in 0..100) Action.Volume(n) else Action.Help("Choose a media volume between 0 and 100 percent.")
            }
            c in setOf("play music", "resume music", "resume playback", "play song") -> Action.Media(KeyEvent.KEYCODE_MEDIA_PLAY, "Play")
            c in setOf("pause music", "pause song", "pause playback") -> Action.Media(KeyEvent.KEYCODE_MEDIA_PAUSE, "Pause")
            c in setOf("next song", "next track", "skip song", "skip track") -> Action.Media(KeyEvent.KEYCODE_MEDIA_NEXT, "Next track")
            c in setOf("previous song", "previous track", "last song") -> Action.Media(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Previous track")
            c in setOf("stop music", "stop playback") -> Action.Media(KeyEvent.KEYCODE_MEDIA_STOP, "Stop")
            c == "open spotify and play music" -> Action.Launch("spotify")
            c.startsWith("play ") && c.endsWith(" on spotify") -> {
                val query = originalText(raw).replaceFirst(Regex("^play\\s+", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("\\s+on spotify[.?!]*$", RegexOption.IGNORE_CASE), "").trim().take(200)
                if (query.isEmpty()) Action.Launch("spotify") else Action.PlaySearch(query)
            }
            c.startsWith("open ") || c.startsWith("launch ") ->
                Action.Launch(c.substringAfter(' ').trim().take(80))
            else -> null
        }
    }

    private fun parseAlarm(c: String): Action {
        val match = Regex("^set (?:an? )?alarm (?:for |at )?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?$").matchEntire(c)
            ?: return Action.Help("Try: set alarm for 7:30 am, or set alarm for 19:30.")
        var hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].ifEmpty { "0" }.toInt()
        val period = match.groupValues[3]
        if (minute !in 0..59 || (period.isNotEmpty() && hour !in 1..12) || hour !in 0..23)
            return Action.Help("That time is invalid. Try: set alarm for 7:30 am.")
        if (period.isNotEmpty()) hour = hour % 12 + if (period == "pm") 12 else 0
        return Action.Alarm(hour, minute)
    }

    private fun parseTimer(c: String): Action {
        val match = Regex("^set (?:a )?timer (?:for )?(\\d{1,5})\\s*(seconds?|minutes?|hours?)$").matchEntire(c)
            ?: return Action.Help("Try: set timer for 5 minutes.")
        val unit = match.groupValues[2]
        val seconds = match.groupValues[1].toLong() * when {
            unit.startsWith("hour") -> 3600
            unit.startsWith("minute") -> 60
            else -> 1
        }
        return if (seconds in 1L..86400L) Action.Timer(seconds.toInt()) else Action.Help("Choose a duration from one second to 24 hours.")
    }

    fun appIntent(context: Context, label: String): Intent? {
        val aliases = mapOf("spotify" to "com.spotify.music", "gmail" to "com.google.android.gm",
            "youtube" to "com.google.android.youtube", "whatsapp" to "com.whatsapp")
        val normalize: (String) -> String = { it.trim().lowercase(Locale.ROOT).removeSuffix(" app").trim() }
        val requested = normalize(label)
        val pm = context.packageManager
        aliases[requested]?.let { pm.getLaunchIntentForPackage(it)?.let { intent -> return intent } }
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = pm.queryIntentActivities(launcher, 0)
            .filter { normalize(it.loadLabel(pm).toString()) == requested }
            .map { it.activityInfo.packageName }.distinct()
        return if (matches.size == 1) pm.getLaunchIntentForPackage(matches.first()) else null
    }

    fun media(context: Context, action: Action.Media) {
        val audio = context.getSystemService(AudioManager::class.java)
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, action.key))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, action.key))
    }

    fun volume(context: Context, percent: Int): Int {
        val audio = context.getSystemService(AudioManager::class.java)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        require(max > 0)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (max * percent / 100f).roundToInt(), AudioManager.FLAG_SHOW_UI)
        return (audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max).roundToInt()
    }

    fun playIntent(query: String) = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
        .setPackage("com.spotify.music").putExtra(SearchManager.QUERY, query)
    fun spotifySearch(query: String) = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + Uri.encode(query)))
        .setPackage("com.spotify.music")
    fun alarmIntent(a: Action.Alarm) = Intent(AlarmClock.ACTION_SET_ALARM)
        .putExtra(AlarmClock.EXTRA_HOUR, a.hour).putExtra(AlarmClock.EXTRA_MINUTES, a.minute)
        .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
    fun timerIntent(a: Action.Timer) = Intent(AlarmClock.ACTION_SET_TIMER)
        .putExtra(AlarmClock.EXTRA_LENGTH, a.seconds).putExtra(AlarmClock.EXTRA_SKIP_UI, false)
    fun calendarIntent(a: Action.Calendar): Intent = if (a.title == null)
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)
    else Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.Events.TITLE, a.title)
    fun emailIntent(to: String, subject: String, body: String) =
        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(to, "@") +
            "?subject=" + Uri.encode(subject) + "&body=" + Uri.encode(body)))
}
