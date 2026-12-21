package com.felria.assistant

import android.app.Activity
import android.app.AlertDialog
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale
import kotlin.math.min

class MainActivity : Activity() {
    private val cyan = Color.rgb(109, 232, 255)
    private val muted = Color.rgb(145, 173, 193)
    private val background = Color.rgb(8, 18, 29)
    private lateinit var transcript: TextView
    private lateinit var response: TextView
    private lateinit var field: EditText
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    // Never persist an unlocked session. Every foreground entry starts with the gate.
    private lateinit var ownerAccess: OwnerAccessGate
    private lateinit var lockStatus: TextView
    private var unlocked = false
    private var resumed = false
    private var firstPrompt = true
    private var pendingSuccessAt: Long? = null
    private var activeDialog: AlertDialog? = null
    private val memory by lazy { LocalMemoryStore(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ownerAccess = OwnerAccessGate(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.statusBarColor = background
        window.navigationBarColor = background
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts
                if (engine != null) {
                    val locale = Locale.getDefault()
                    val localVoices = engine.voices.orEmpty().filter { !it.isNetworkConnectionRequired }
                    val voice = localVoices.firstOrNull { it.locale == locale }
                        ?: localVoices.firstOrNull { it.locale.language == locale.language }
                        ?: localVoices.firstOrNull { it.locale.language == "en" }
                    ttsReady = voice != null && engine.setVoice(voice) == TextToSpeech.SUCCESS
                }
            }
        }
        showLocked()
    }

    override fun onPostResume() {
        super.onPostResume()
        resumed = true
        val success = pendingSuccessAt
        pendingSuccessAt = null
        if (success != null && SystemClock.elapsedRealtime() - success <= 5000L &&
            getSystemService(KeyguardManager::class.java).isDeviceSecure) {
            unlockAssistant()
        } else if (firstPrompt && !unlocked) {
            firstPrompt = false
            window.decorView.post { if (resumed && !unlocked) requestOwnerAccess() }
        }
    }

    override fun onPause() {
        resumed = false
        pendingSuccessAt = null
        if (unlocked) {
            unlocked = false
            activeDialog?.dismiss()
            activeDialog = null
            tts?.stop()
            field.text.clear()
            transcript.text = ""
            response.text = ""
            showLocked()
        }
        super.onPause()
    }

    private fun showLocked() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(this@MainActivity.background)
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        root.addView(label("FELRIA", 34f, Color.WHITE, true))
        root.addView(VoiceCore(this), LinearLayout.LayoutParams(-1, dp(190)))
        root.addView(label("Private access locked", 23f, Color.WHITE, true))
        lockStatus = label("Verify your identity to continue. Voice verification is not yet available.", 15f, muted)
        root.addView(lockStatus, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12); bottomMargin = dp(22) })
        root.addView(actionButton("Verify identity") { requestOwnerAccess() }, LinearLayout.LayoutParams(-1, dp(56)))
        if (!getSystemService(KeyguardManager::class.java).isDeviceSecure) {
            root.addView(actionButton("Set up device security") {
                try { startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
                catch (_: Exception) { lockStatus.text = "Set up a secure screen lock in Android Settings." }
            }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(10) })
        }
        setContentView(root)
    }

    private fun requestOwnerAccess() {
        if (!resumed || unlocked || isFinishing || isDestroyed) return
        ownerAccess.request(
            onSuccess = {
                if (!isFinishing && !isDestroyed) {
                    if (resumed) unlockAssistant()
                    else pendingSuccessAt = SystemClock.elapsedRealtime()
                }
            },
            onDenied = { message ->
                pendingSuccessAt = null
                if (!unlocked && !isFinishing && !isDestroyed) lockStatus.text = message
            }
        )
    }

    private fun unlockAssistant() {
        if (!resumed || isFinishing || isDestroyed ||
            !getSystemService(KeyguardManager::class.java).isDeviceSecure) return
        unlocked = true
        showAssistant()
    }

    private fun showAssistant() {
        val scroll = ScrollView(this).apply { setBackgroundColor(this@MainActivity.background); isFillViewport = true }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(36), dp(24), dp(24))
        }
        scroll.addView(root)
        root.addView(label("FELRIA", 34f, Color.WHITE, true))
        root.addView(label("Android voice assistant", 15f, muted))
        root.addView(VoiceCore(this), LinearLayout.LayoutParams(-1, dp(210)).apply { topMargin = dp(14) })
        response = label("How may I assist you?", 23f, Color.WHITE, true)
        root.addView(response)
        transcript = label("Ready for a command", 15f, muted)
        root.addView(transcript, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12); bottomMargin = dp(22) })
        root.addView(label("Voice commands locked until owner voice verification is available.", 14f, muted))
        field = EditText(this).apply {
            hint = "Type a command"
            setHintTextColor(muted)
            setTextColor(Color.WHITE)
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEND
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = rounded(Color.rgb(18, 34, 47), dp(14), cyan)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) { submit(); true } else false
            }
        }
        root.addView(field, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(14) })
        root.addView(actionButton("Send") { submit() }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(6) })
        root.addView(actionButton("Private memory") { showMemory() }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(12) })
        root.addView(actionButton("Security check") { securityCheck() }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(6) })
        root.addView(label("Try: Open YouTube · Volume down · Remember that …", 14f, muted),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })
        setContentView(scroll)
    }

    private fun submit() {
        if (!unlocked || !resumed) return
        val command = field.text.toString().trim()
        if (unlocked && command.isNotEmpty()) {
            field.text.clear()
            execute(command)
        }
    }

    private fun execute(raw: String) {
        if (!unlocked || !resumed) return
        transcript.text = raw
        val command = raw.lowercase(Locale.ROOT)
            .replace(Regex("^\\s*(hey\\s+)?felria[\\s,!:.-]*"), "")
            .trim()
        when {
            command.startsWith("remember ") -> {
                // Only an explicit save command writes memory; do not echo the note in a notification.
                val note = raw.replace(Regex("^\\s*(hey\\s+)?felria[\\s,!:.-]*", RegexOption.IGNORE_CASE), "")
                    .replaceFirst(Regex("^remember( that)?\\s+", RegexOption.IGNORE_CASE), "").trim()
                transcript.text = "Private memory command"
                confirmMemory(note)
            }
            command in listOf("show memory", "private memory", "what do you remember") -> showMemory()
            command in listOf("security check", "check security", "check my phone security") -> securityCheck()
            command in listOf("open youtube", "launch youtube") -> {
                val intent = packageManager.getLaunchIntentForPackage("com.google.android.youtube")
                    ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/"))
                open(intent, "Opening YouTube.")
            }
            command in listOf("open bluetooth settings", "bluetooth settings") ->
                open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "Opening Bluetooth settings.")
            command in listOf("open settings", "phone settings") ->
                open(Intent(Settings.ACTION_SETTINGS), "Opening Settings.")
            command in listOf("volume up", "increase volume") -> volume(AudioManager.ADJUST_RAISE, "Volume increased.")
            command in listOf("volume down", "decrease volume") -> volume(AudioManager.ADJUST_LOWER, "Volume decreased.")
            command in listOf("mute music", "mute media") -> volume(AudioManager.ADJUST_MUTE, "Media muted.")
            command in listOf("unmute music", "unmute media") -> volume(AudioManager.ADJUST_UNMUTE, "Media unmuted.")
            command.startsWith("call ") || command.startsWith("dial ") -> {
                val input = command.substringAfter(' ').trim()
                if (input.matches(Regex("[+0-9 ()-]{3,25}"))) {
                    val number = input.replace(Regex("[ ()-]"), "")
                    if (!number.matches(Regex("\\+?[0-9]{3,20}"))) { reply("Please provide a valid phone number."); return }
                    open(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)), "Opening the dialer. Confirm the number to call.")
                } else reply("Contact name lookup isn't enabled yet. You can say a phone number.")
            }
            command in listOf("hello", "hi", "hey", "who are you") -> reply("I am FELRIA, your personal voice assistant.")
            else -> reply("That command isn't available yet. Try opening YouTube or asking me to adjust media volume.")
        }
    }

    private fun confirmMemory(note: String) {
        if (!unlocked || !resumed) return
        if (note.isBlank() || note.length > 500) {
            reply("Please enter a note between 1 and 500 characters.")
            return
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Save private memory?")
            .setMessage("This note will be encrypted on your phone. Do not store passwords, PINs or verification codes.\n\n" + note)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                if (!unlocked || !resumed) return@setPositiveButton
                try {
                    memory.add(note)
                    reply("Memory saved on your device.")
                } catch (_: Exception) {
                    reply("Memory could not be saved. Existing notes were not overwritten.")
                }
            }
        present(dialog.create())
    }

    private fun showMemory() {
        if (!unlocked || !resumed) return
        try {
            val notes = memory.read()
            val message = if (notes.isEmpty()) "No saved notes. Type: Remember that followed by a preference or fact."
                else notes.mapIndexed { index, value -> "${index + 1}. $value" }.joinToString("\n\n")
            val dialog = AlertDialog.Builder(this)
                .setTitle("Private memory")
                .setMessage(message)
                .setPositiveButton("Close", null)
                .setNegativeButton("Clear memory") { _, _ ->
                    present(AlertDialog.Builder(this)
                        .setTitle("Delete all private notes?")
                        .setMessage("This cannot be undone. There is no cloud backup.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete") { _, _ ->
                            if (!unlocked || !resumed) return@setPositiveButton
                            try {
                                memory.clear()
                                reply("Private memory cleared.")
                            } catch (_: Exception) {
                                reply("Memory could not be cleared.")
                            }
                        }
                        .create())
                }.create()
            present(dialog)
        } catch (_: Exception) {
            reply("The private memory vault could not be opened. No notes were changed.")
        }
    }

    private fun securityCheck() {
        if (!unlocked || !resumed) return
        val locked = getSystemService(KeyguardManager::class.java).isDeviceSecure
        val patch = Build.VERSION.SECURITY_PATCH.ifBlank { "Unavailable" }
        val lockStatus = if (locked) "A secure screen lock is set." else "No secure screen lock detected. Configure one before saving sensitive data."
        present(AlertDialog.Builder(this)
            .setTitle("Device security check")
            .setMessage("$lockStatus\nAndroid security patch: $patch\n\nThis is a limited settings check, not a malware scan. No conclusion about compromise can be made. Keep Android updates and Play Protect enabled.")
            .setNegativeButton("Close", null)
            .setPositiveButton("Security settings") { _, _ ->
                open(Intent(Settings.ACTION_SECURITY_SETTINGS), "Opening security settings.")
            }.create())
    }

    private fun present(dialog: AlertDialog) {
        if (!unlocked || !resumed) return
        activeDialog?.dismiss()
        activeDialog = dialog
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.setOnDismissListener { if (activeDialog === dialog) activeDialog = null }
        dialog.show()
    }

    private fun volume(direction: Int, message: String) {
        if (!unlocked || !resumed) return
        val audio = getSystemService(AudioManager::class.java)
        try {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            reply(message)
        } catch (_: RuntimeException) { reply("Media volume couldn't be changed.") }
    }

    private fun open(intent: Intent, message: String) {
        if (!unlocked || !resumed) return
        try {
            startActivity(intent)
            reply(message)
        } catch (_: ActivityNotFoundException) { reply("That application isn't available.") }
        catch (_: SecurityException) { reply("Android blocked this action.") }
    }

    private fun reply(message: String) {
        if (!unlocked || !resumed) return
        response.text = message
        if (ttsReady) tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "felria-reply")
    }

    private fun actionButton(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        setTextColor(Color.rgb(5, 22, 34))
        textSize = 16f
        background = rounded(cyan, dp(14))
        setOnClickListener { action() }
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        gravity = Gravity.CENTER
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun rounded(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        ownerAccess.cancel()
        activeDialog?.dismiss()
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    private class VoiceCore(context: android.content.Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = min(width, height) * .36f
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            for (i in 0..3) {
                paint.color = Color.argb(235 - i * 45, 109, 232, 255)
                canvas.drawCircle(cx, cy, radius * (0.52f + i * .16f), paint)
            }
            paint.strokeWidth = 3f
            paint.color = Color.rgb(190, 247, 255)
            val wave = android.graphics.Path()
            val points = floatArrayOf(0f, 0f, -.18f, .2f, -.44f, .42f, -.24f, .16f, 0f, 0f)
            points.forEachIndexed { index, value ->
                val x = cx - radius * .54f + index * radius * .12f
                if (index == 0) wave.moveTo(x, cy) else wave.lineTo(x, cy + value * radius)
            }
            canvas.drawPath(wave, paint)
        }
    }
}
