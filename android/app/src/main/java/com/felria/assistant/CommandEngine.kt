package com.felria.assistant

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.StatFs
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import java.util.Locale

/** Bounded, local command registry. No arbitrary intents, shell, AI-generated actions or UI scraping. */
internal object CommandEngine {
    sealed interface Command {
        data class Status(val kind: String) : Command
        data class Panel(val key: String) : Command
        data class Tool(val key: String) : Command
        data class MapSearch(val query: String) : Command
        data class Contact(val name: String) : Command
        data class TextDraft(val number: String, val message: String) : Command
        data class Delivery(val app: String) : Command
        data class Core(val action: PhoneActionCore.Action) : Command
        data class Routine(val steps: List<PhoneActionCore.Action>) : Command
        data class Help(val message: String) : Command
        object Files : Command
        object Apps : Command
        object Catalog : Command
    }

    private val smallNumbers = listOf("zero","one","two","three","four","five","six","seven","eight","nine",
        "ten","eleven","twelve","thirteen","fourteen","fifteen","sixteen","seventeen","eighteen","nineteen")
    private val tens = listOf("twenty","thirty","forty","fifty","sixty","seventy","eighty","ninety")

    private fun number(text: String): Int? {
        val s = text.trim().lowercase(Locale.ROOT).replace('-', ' ').replace(Regex("\\s+"), " ")
        s.toIntOrNull()?.let { return it.takeIf { n -> n in 0..99999 } }
        if (s == "a" || s == "an") return 1
        if (s == "one hundred" || s == "hundred") return 100
        val single = smallNumbers.indexOf(s)
        if (single >= 0) return single
        val parts = s.split(' ')
        val ten = tens.indexOf(parts.first())
        if (ten >= 0 && parts.size == 1) return (ten + 2) * 10
        if (ten >= 0 && parts.size == 2) {
            val unit = smallNumbers.indexOf(parts[1])
            if (unit in 1..9) return (ten + 2) * 10 + unit
        }
        return null
    }

    private fun clean(text: String) = text.trim().lowercase(Locale.ROOT)
        .replaceFirst(Regex("^(please +|could you +|can you +|would you +)+"), "")
        .replace(Regex(" +please$"), "").trimEnd('.', '?', '!', ' ').trim()
    private fun rawClean(raw: String) = raw.trim()
        .replaceFirst(Regex("^\\s*(?:hey\\s+)?felria[\\s,!:.-]+", RegexOption.IGNORE_CASE), "")
        .replaceFirst(Regex("^(please +|could you +|can you +|would you +)+", RegexOption.IGNORE_CASE), "")
    private fun tail(raw: String, pattern: String) = rawClean(raw)
        .replaceFirst(Regex(pattern, RegexOption.IGNORE_CASE), "").trim().take(300)
    private fun coreText(text: String): String {
        val c = clean(text)
        val timer = Regex("^set (?:a )?timer (?:for )?(.+?) (seconds?|minutes?|hours?)$").matchEntire(c)
        if (timer != null) number(timer.groupValues[1])?.let { return "set timer for $it ${timer.groupValues[2]}" }
        val volume = Regex("^(?:set |change )?(?:the )?(?:media )?volume(?: to)? (.+?)(?:\\s*(?:%|percent|per cent))?$").matchEntire(c)
        if (volume != null) number(volume.groupValues[1])?.let { return "set volume to $it percent" }
        val hour = Regex("^set (?:an? )?alarm (?:for |at )?([a-z -]+) (am|pm)$").matchEntire(c)
        if (hour != null) number(hour.groupValues[1])?.let { return "set alarm for $it ${hour.groupValues[2]}" }
        return when (c) {
            "skip to the next song", "skip to next song", "play next song", "play the next song", "skip this song" -> "next song"
            "play the previous song", "go back one song" -> "previous song"
            "pause the music", "pause this song" -> "pause music"
            "resume the music", "continue music", "continue the music" -> "resume music"
            "stop the music" -> "stop music"
            "turn up the media volume", "turn up the volume", "volume up" -> "volume up"
            "turn down the media volume", "turn down the volume", "volume down" -> "volume down"
            else -> c
        }
    }

    private fun parseCore(text: String, raw: String): PhoneActionCore.Action? =
        PhoneActionCore.parse(coreText(text), raw)

    // Only unambiguous playback/volume steps may precede another step. A handoff must be last,
    // because FELRIA relinquishes the foreground and cannot know what another app did.
    private fun routine(command: String): Command? {
        if (!Regex("\\b(?:and then|then)\\b").containsMatchIn(command)) return null
        val pieces = command.split(Regex("\\s*,?\\s+and then\\s+|\\s*,?\\s+then\\s+"))
        if (pieces.size < 2) return null
        val first = parseCore(pieces.first(), pieces.first())
        if (first !is PhoneActionCore.Action.Media && first !is PhoneActionCore.Action.Volume) return null
        if (pieces.size > 4) return Command.Help("Use at most four steps per routine.")
        val parsed = pieces.map { parseCore(it, it) }
        if (parsed.any { it == null || it is PhoneActionCore.Action.Help })
            return Command.Help("I couldn't recognize every step. Nothing has been run.")
        val steps = parsed.filterNotNull()
        if (steps.dropLast(1).any { it !is PhoneActionCore.Action.Volume && it !is PhoneActionCore.Action.Media })
            return Command.Help("Only media and volume controls can precede another action. Nothing has been run.")
        if (steps.last() !is PhoneActionCore.Action.Volume && steps.last() !is PhoneActionCore.Action.Media &&
            steps.last() !is PhoneActionCore.Action.Launch && steps.last() !is PhoneActionCore.Action.Timer &&
            steps.last() !is PhoneActionCore.Action.Alarm)
            return Command.Help("Finish a routine with a media control, app launch, timer or alarm. Nothing has been run.")
        return Command.Routine(steps)
    }

    fun parse(command: String, raw: String): Command? {
        val c = clean(command)
        routine(c)?.let { return it }
        val alias = coreText(c)
        if (alias != c && alias !in listOf("volume up", "volume down")) {
            parseCore(alias, raw)?.let { return Command.Core(it) }
        }
        return when {
            c in setOf("command center","command engine","command library","what can you do","show commands","all commands") -> Command.Catalog
            c in setOf("list apps","show installed apps","show my apps","installed apps","what apps are installed") -> Command.Apps
            c in setOf("battery status","battery percentage","check battery","check my battery","how much battery is left","what is my battery percentage","what is the battery level","what is my battery level") -> Command.Status("battery")
            c in setOf("storage status","check storage","check my storage","how much storage is left","how much space is left","free storage","phone storage") -> Command.Status("storage")
            c in setOf("internet status","check connection","am i online","is my internet on","check internet","check my internet","network status") -> Command.Status("network")
            c in setOf("phone status","device status","check phone status","system status") -> Command.Status("all")
            c in setOf("wifi settings","wi-fi settings","open wifi settings","open wi-fi settings","turn on wifi","turn off wifi","enable wifi","disable wifi","connect to wifi") -> Command.Panel("wifi")
            c in setOf("internet settings","mobile data settings","turn on internet","turn off internet","turn on mobile data","turn off mobile data","enable mobile data","disable mobile data") -> Command.Panel("internet")
            c in setOf("bluetooth settings","open bluetooth settings","turn on bluetooth","turn off bluetooth","enable bluetooth","disable bluetooth","connect bluetooth","connect my bluetooth","connect my headphones") -> Command.Panel("bluetooth")
            c in setOf("brightness settings","display settings","open display settings","change brightness","increase brightness","decrease brightness","turn up brightness","turn down brightness") ||
                c.startsWith("set brightness") -> Command.Panel("display")
            c in setOf("battery saver","turn on battery saver","turn off battery saver","enable battery saver","disable battery saver","battery settings") -> Command.Panel("battery")
            c in setOf("sound settings","open sound settings","ringtone settings","do not disturb","turn on do not disturb","turn off do not disturb","enable do not disturb","disable do not disturb") -> Command.Panel("sound")
            c in setOf("airplane mode","turn on airplane mode","turn off airplane mode","enable airplane mode","disable airplane mode") -> Command.Panel("airplane")
            c in setOf("location settings","turn on location","turn off location","enable location","disable location","gps settings","turn on gps","turn off gps") -> Command.Panel("location")
            c in setOf("open camera","launch camera","take a photo","take a picture","take a selfie") -> Command.Tool("camera")
            c in setOf("record video","take a video","open video camera") -> Command.Tool("video")
            c in setOf("open downloads","show downloads","open my downloads","show my downloads") -> Command.Tool("downloads")
            c in setOf("open contacts","show contacts","open my contacts","show my contacts") -> Command.Tool("contacts")
            c in setOf("open dialer","open phone","open phone app") -> Command.Tool("dialer")
            c in setOf("open files","open my files","show files","file manager") -> Command.Tool("files")
            c in setOf("read a text file","read text file","open text document","read a document","read document","inspect file","read a file","read file") -> Command.Files
            c in setOf("open maps","launch maps","open map") -> Command.MapSearch("")
            c.startsWith("navigate to ") || c.startsWith("directions to ") || c.startsWith("find on maps ") || c.startsWith("show me on map ") ->
                Command.MapSearch(tail(raw, "^(?:navigate to|directions to|find on maps|show me on map)\\s+"))
            c.matches(Regex("^(?:call|dial) .+")) && !c.substringAfter(' ').matches(Regex("[+0-9 ()-]{3,25}")) ->
                Command.Contact(tail(raw, "^(?:call|dial)\\s+").take(80))
            c.matches(Regex("^(?:draft|write|compose|send)(?: an?)? (?:text message|text|sms|message)(?:\\b.*)?$")) ||
                c.startsWith("text ") || c.startsWith("message ") -> {
                val text = tail(raw, "^(?:(?:draft|write|compose|send)(?: an?)? (?:text message|text|sms|message)|text|message)\\s*")
                val match = Regex("^(?:to )?(\\+?[0-9 ()-]{3,25})\\s+(?:saying|that says)\\s+(.+)$", RegexOption.IGNORE_CASE).matchEntire(text)
                Command.TextDraft(match?.groupValues?.get(1)?.trim().orEmpty(), match?.groupValues?.get(2) ?: text)
            }
            c.startsWith("order ") || c.startsWith("buy ") || c.startsWith("book ") -> {
                val app = when {
                    c.endsWith(" on swiggy") || c == "order food" -> "Swiggy"
                    c.endsWith(" on zomato") -> "Zomato"
                    else -> null
                }
                if (app != null) Command.Delivery(app)
                else Command.Help("I can open an installed service for you, but I cannot submit orders, bookings or payments. Say the app you want to open.")
            }
            c in setOf("answer call","accept call","decline call","reject call","end call","mute call","unmute call","who is calling me") ->
                Command.Help("Phone-call controls and caller announcement need a separate Android calling integration. They are not enabled yet.")
            c in setOf("edit video","edit my video","edit photo","edit my photo") ->
                Command.Help("Open an installed editor by name. Automated photo and video editing isn't installed.")
            c in setOf("turn on flashlight","turn off flashlight","enable flashlight","disable flashlight","flashlight on","flashlight off","turn on torch","turn off torch") ->
                Command.Help("Flashlight control is not enabled in this build. Use Android Quick Settings.")
            else -> null
        }
    }

    fun panel(key: String) = Intent(when (key) {
        "wifi" -> Settings.Panel.ACTION_WIFI
        "internet" -> Settings.Panel.ACTION_INTERNET_CONNECTIVITY
        "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
        "display" -> Settings.ACTION_DISPLAY_SETTINGS
        "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
        "sound" -> Settings.ACTION_SOUND_SETTINGS
        "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
        "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
        else -> Settings.ACTION_SETTINGS
    })

    fun tool(key: String): Intent = when (key) {
        "camera" -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        "video" -> Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA)
        "downloads" -> Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)
        "contacts" -> Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)
        "dialer" -> Intent(Intent.ACTION_DIAL)
        else -> Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)
    }

    fun map(query: String) = Intent(Intent.ACTION_VIEW, Uri.parse(if (query.isBlank()) "geo:0,0" else "geo:0,0?q=" + Uri.encode(query)))
    fun pickPhone() = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
    fun pickText() = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
        .setType("text/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    fun sms(number: String, message: String) = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
        .putExtra("sms_body", message)

    fun status(context: Context, kind: String): String {
        val messages = mutableListOf<String>()
        if (kind == "battery" || kind == "all") {
            val b = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = b?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level >= 0 && scale > 0) {
                val plugged = (b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
                messages += "Battery: ${(100L * level / scale)}% · " + if (plugged) "Plugged in" else "On battery"
            } else messages += "Battery level unavailable."
        }
        if (kind == "storage" || kind == "all") {
            val stat = StatFs(context.filesDir.absolutePath)
            val gb = stat.availableBytes / 1_000_000_000.0
            val total = stat.totalBytes / 1_000_000_000.0
            messages += String.format(Locale.ROOT, "Internal data partition: %.1f GB free of %.1f GB.", gb, total)
        }
        if (kind == "network" || kind == "all") {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            val transport = when {
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Mobile data"
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true -> "VPN"
                caps != null -> "Network"
                else -> "No active network"
            }
            messages += "Connection: $transport · " +
                if (caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true) "Internet validated" else "Internet not validated"
        }
        return messages.joinToString("\n")
    }

    fun describe(a: PhoneActionCore.Action): String = when (a) {
        is PhoneActionCore.Action.Volume -> "Set media volume to ${a.percent}%"
        is PhoneActionCore.Action.Media -> "${a.description} media (request)"
        is PhoneActionCore.Action.Launch -> "Open ${a.label}"
        is PhoneActionCore.Action.Timer -> "Prepare timer: ${a.seconds} seconds"
        is PhoneActionCore.Action.Alarm -> String.format(Locale.ROOT, "Prepare alarm: %02d:%02d", a.hour, a.minute)
        else -> "Unsupported routine step"
    }
}
