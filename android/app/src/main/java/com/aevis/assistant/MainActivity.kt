package com.aevis.assistant

import android.app.Activity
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
import android.provider.Settings
import android.speech.RecognizerIntent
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
    private val voiceRequest = 101

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = background
        window.navigationBarColor = background
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts
                if (engine != null) ttsReady = engine.setLanguage(Locale.getDefault()) >= TextToSpeech.LANG_AVAILABLE
            }
        }
        val scroll = ScrollView(this).apply { setBackgroundColor(this@MainActivity.background); isFillViewport = true }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(36), dp(24), dp(24))
        }
        scroll.addView(root)
        root.addView(label("AEVIS", 34f, Color.WHITE, true))
        root.addView(label("Android voice assistant", 15f, muted))
        root.addView(VoiceCore(this), LinearLayout.LayoutParams(-1, dp(210)).apply { topMargin = dp(14) })
        response = label("How may I assist you, sir?", 23f, Color.WHITE, true)
        root.addView(response)
        transcript = label("Ready for a command", 15f, muted)
        root.addView(transcript, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12); bottomMargin = dp(22) })
        root.addView(actionButton("Speak a command") { listen() }, LinearLayout.LayoutParams(-1, dp(56)))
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
        root.addView(label("Try: Open YouTube · Open Bluetooth settings · Volume down", 14f, muted),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })
        setContentView(scroll)
    }

    private fun submit() {
        val command = field.text.toString().trim()
        if (command.isNotEmpty()) {
            field.text.clear()
            execute(command)
        }
    }

    private fun listen() {
        tts?.stop()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to AEVIS")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try { startActivityForResult(intent, voiceRequest) }
        catch (_: ActivityNotFoundException) { reply("Voice recognition isn't available. Please type your command.") }
    }

    @Deprecated("Uses the platform speech activity to support a lightweight first prototype.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == voiceRequest && resultCode == RESULT_OK) {
            data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(::execute)
        }
    }

    private fun execute(raw: String) {
        transcript.text = raw
        val command = raw.lowercase(Locale.ROOT)
            .replace(Regex("^\\s*(hey\\s+)?aevis[\\s,!:.-]*"), "")
            .trim()
        when {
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
            command in listOf("hello", "hi", "hey", "who are you") -> reply("I am AEVIS, your personal voice assistant.")
            else -> reply("That command isn't available yet. Try opening YouTube or asking me to adjust media volume.")
        }
    }

    private fun volume(direction: Int, message: String) {
        val audio = getSystemService(AudioManager::class.java)
        try {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            reply(message)
        } catch (_: RuntimeException) { reply("Media volume couldn't be changed.") }
    }

    private fun open(intent: Intent, message: String) {
        try {
            startActivity(intent)
            reply(message)
        } catch (_: ActivityNotFoundException) { reply("That application isn't available.") }
        catch (_: SecurityException) { reply("Android blocked this action.") }
    }

    private fun reply(message: String) {
        response.text = message
        if (ttsReady) tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "aevis-reply")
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
