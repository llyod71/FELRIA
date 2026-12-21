package com.felria.assistant

import android.app.Activity
import android.Manifest
import android.content.pm.PackageManager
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
import android.text.InputFilter
import android.text.InputType
import android.text.method.PasswordTransformationMethod
import java.text.DateFormat
import java.util.Date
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
    private lateinit var voiceCore: VoiceCore
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    // Never persist an unlocked session. Every foreground entry starts with the gate.
    private lateinit var ownerAccess: OwnerAccessGate
    private lateinit var lockStatus: TextView
    private var unlocked = false
    private var versionApproved = false
    private val appVersion by lazy { packageManager.getPackageInfo(packageName, 0).longVersionCode }
    private var resumed = false
    private var firstPrompt = true
    private var pendingSuccessAt: Long? = null
    private var pendingAfterAuth: (() -> Unit)? = null
    private var activeDialog: AlertDialog? = null
    private val memory by lazy { LocalMemoryStore(this) }
    private val upgradeKey by lazy { UpgradeKeyStore(this) }
    private val voicePrefs by lazy { getSharedPreferences("voice_style_v1", MODE_PRIVATE) }
    private val voicePractice by lazy { VoicePracticeStore(this) }
    private var voiceCapture: VoicePracticeCapture? = null
    private var captureSerial = 0L
    private var pendingVoiceSample: ByteArray? = null
    private val practicePrompts = listOf(
        "Hey FELRIA, how are you today?",
        "Open YouTube and play my favorite song.",
        "Tell me something new you learned today.",
        "Please wait a moment. Now continue.",
        "When I finish speaking, give me a reply.",
        "What is the weather like this morning?",
        "FELRIA, help me remember my appointment.",
        "Turn the media volume down a little.",
        "Let's talk about something interesting.",
        "Can you understand me when I speak softly?"
    )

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
                    val chosen = voicePrefs.getString("voice", null)
                    val voice = localVoices.firstOrNull { it.name == chosen }
                        ?: localVoices.firstOrNull { it.locale == locale }
                        ?: localVoices.firstOrNull { it.locale.language == locale.language }
                        ?: localVoices.firstOrNull { it.locale.language == "en" }
                    ttsReady = voice != null && engine.setVoice(voice) == TextToSpeech.SUCCESS
                    engine.setSpeechRate(0.94f)
                }
            }
        }
        showLocked()
    }

    override fun onPostResume() {
        super.onPostResume()
        resumed = true
        val success = pendingSuccessAt
        val action = pendingAfterAuth
        pendingSuccessAt = null
        pendingAfterAuth = null
        if (success != null && SystemClock.elapsedRealtime() - success <= 5000L &&
            getSystemService(KeyguardManager::class.java).isDeviceSecure) {
            unlockAssistant()
            if (unlocked) action?.invoke()
        } else if (firstPrompt && !unlocked) {
            firstPrompt = false
            window.decorView.post { if (resumed && !unlocked) requestOwnerAccess() }
        }
    }

    override fun onPause() {
        resumed = false
        pendingSuccessAt = null
        pendingAfterAuth = null
        cancelVoicePractice()
        if (unlocked) lockInterface()
        super.onPause()
    }

    private fun lockInterface() {
        unlocked = false
        versionApproved = false
        activeDialog?.dismiss()
        activeDialog = null
        tts?.stop()
        if (::field.isInitialized) field.text.clear()
        if (::transcript.isInitialized) transcript.text = ""
        if (::response.isInitialized) response.text = ""
        showLocked()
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

    private fun requestOwnerAccess(afterUnlock: (() -> Unit)? = null) {
        if (!resumed || unlocked || isFinishing || isDestroyed) return
        ownerAccess.request(
            onSuccess = {
                if (!isFinishing && !isDestroyed) {
                    if (resumed) {
                        unlockAssistant()
                        if (unlocked) afterUnlock?.invoke()
                    } else {
                        pendingSuccessAt = SystemClock.elapsedRealtime()
                        pendingAfterAuth = afterUnlock
                    }
                }
            },
            onDenied = { message ->
                pendingSuccessAt = null
                pendingAfterAuth = null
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
        versionApproved = try { !upgradeKey.requiresActivation(appVersion) } catch (_: Exception) { false }
        if (!versionApproved) {
            showActivationScreen()
            return
        }
        val scroll = ScrollView(this).apply { setBackgroundColor(this@MainActivity.background); isFillViewport = true }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(36), dp(24), dp(24))
        }
        scroll.addView(root)
        root.addView(label("FELRIA", 34f, Color.WHITE, true))
        root.addView(label("Android voice assistant", 15f, muted))
        voiceCore = VoiceCore(this)
        root.addView(voiceCore, LinearLayout.LayoutParams(-1, dp(210)).apply { topMargin = dp(14) })
        val learned = try { KnowledgeJournal.hasUnread(this) } catch (_: Exception) { false }
        response = label(if (learned) "I found something new! Shall we explore it?" else "How may I assist you?", 23f, Color.WHITE, true)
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
        root.addView(actionButton("Learning journal") { showLearningJournal() }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(6) })
        root.addView(actionButton("Upgrade key & features") { showUpgradeKey() }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(6) })
        root.addView(actionButton("Choose voice") { showVoiceOptions() }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(6) })
        root.addView(actionButton("Owner voice practice") { openVoicePractice() }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(6) })
        root.addView(label("Try: Open YouTube · Volume down · Remember that …", 14f, muted),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })
        setContentView(scroll)
    }

    private fun showActivationScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(this@MainActivity.background)
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        root.addView(label("FELRIA", 34f, Color.WHITE, true))
        root.addView(VoiceCore(this), LinearLayout.LayoutParams(-1, dp(170)))
        root.addView(label("Upgrade authorization", 23f, Color.WHITE, true))
        val has = try { upgradeKey.hasKey() } catch (_: Exception) { true }
        response = label(if (has) "Verify your upgrade key to activate this version." else "Create your private upgrade key to activate FELRIA.", 15f, muted)
        root.addView(response, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12); bottomMargin = dp(20) })
        root.addView(actionButton(if (has) "Verify upgrade key" else "Create upgrade key") { showUpgradeKey() },
            LinearLayout.LayoutParams(-1, dp(56)))
        setContentView(root)
    }

    private fun submit() {
        if (!unlocked || !resumed || !versionApproved) return
        val command = field.text.toString().trim()
        if (unlocked && command.isNotEmpty()) {
            field.text.clear()
            execute(command)
        }
    }

    private fun execute(raw: String) {
        if (!unlocked || !resumed || !versionApproved) return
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
            command in listOf("what did you learn", "what have you learned", "learning journal") -> showLearningJournal()
            command in listOf("upgrade", "upgrade key", "add features") -> showUpgradeKey()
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
            command in listOf("hello", "hi", "hey", "who are you") -> reply("Hi! I am FELRIA, your personal assistant. How can I help today?")
            command in listOf("thank you", "thanks", "thanks felria") -> {
                reply("You’re welcome! That was kind of you.")
                if (::voiceCore.isInitialized) voiceCore.blush()
            }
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
        if (!unlocked || !resumed || !versionApproved) return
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

    private fun reauthenticate(action: () -> Unit) {
        if (!unlocked || !resumed) return
        lockInterface()
        requestOwnerAccess(action)
    }

    private fun showUpgradeKey() {
        if (!unlocked || !resumed) return
        try {
            if (!upgradeKey.hasKey()) {
                present(AlertDialog.Builder(this)
                    .setTitle("Create your upgrade key")
                    .setMessage("Generate one private 10-letter key. It is shown only once and never exported. Your Android identity must be verified first.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Verify & generate") { _, _ -> reauthenticate { generateUpgradeKey(false) } }
                    .create())
                return
            }
            if (upgradeKey.isBlocked()) {
                offerKeyRecovery("Five failed attempts. Feature authorization is locked.")
                return
            }
            val input = EditText(this).apply {
                hint = "10 letters"
                setSingleLine(true)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                transformationMethod = PasswordTransformationMethod.getInstance()
                filters = arrayOf(InputFilter.LengthFilter(10))
                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
                imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_ACTION_DONE
                contextMenuDisabled(this)
            }
            val box = LinearLayout(this).apply {
                setPadding(dp(20), dp(8), dp(20), dp(4))
                addView(input, LinearLayout.LayoutParams(-1, -2))
            }
            present(AlertDialog.Builder(this)
                .setTitle("Authorize feature changes")
                .setMessage("Enter your private upgrade key. It is verified on this device.")
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Forgot key") { _, _ -> input.text.clear(); offerKeyRecovery("Generate a replacement key? The previous key will stop working.") }
                .setPositiveButton("Verify") { _, _ ->
                    if (!unlocked || !resumed) { input.text.clear(); return@setPositiveButton }
                    try {
                        val ok = upgradeKey.verify(input.text.toString())
                        input.text.clear()
                        if (ok && upgradeKey.requiresActivation(appVersion)) confirmVersionActivation()
                        else if (ok) showFeatureAuthorization()
                        else reply("Upgrade key not accepted. Try again or recover your key.")
                    } catch (_: Exception) {
                        input.text.clear()
                        reply("Upgrade key unavailable. Access denied.")
                    }
                }.create())
        } catch (_: Exception) { reply("Upgrade authorization unavailable. Access denied.") }
    }

    private fun contextMenuDisabled(input: EditText) {
        input.isLongClickable = false
        input.setTextIsSelectable(false)
    }

    private fun offerKeyRecovery(description: String) {
        present(AlertDialog.Builder(this)
            .setTitle("Recover upgrade key")
            .setMessage(description + "\n\nFresh Android authentication is required. The old key cannot be retrieved.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Verify & replace") { _, _ -> reauthenticate { generateUpgradeKey(true) } }
            .create())
    }

    private fun generateUpgradeKey(rotate: Boolean) {
        if (!unlocked || !resumed) return
        try {
            val key = upgradeKey.generate(rotate, appVersion)
            present(AlertDialog.Builder(this)
                .setTitle("Your private upgrade key")
                .setMessage(key + "\n\nWrite this down somewhere secure. It is displayed only once. Never say it aloud, send it in a chat, or share it. You may generate a replacement after identity verification.")
                .setPositiveButton("I have saved it") { _, _ -> if (unlocked && resumed) showAssistant() }
                .create())
        } catch (_: Exception) { reply("The upgrade key could not be generated. No features were changed.") }
    }

    private fun confirmVersionActivation() {
        if (!unlocked || !resumed) return
        present(AlertDialog.Builder(this)
            .setTitle("Activate this version")
            .setMessage("Your key was verified. Approve this installed version of FELRIA? Android handles APK signature validation; the key controls in-app activation.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Activate") { _, _ ->
                if (unlocked && resumed) {
                    try { upgradeKey.approveVersion(appVersion); showAssistant() }
                    catch (_: Exception) { reply("Could not activate this version.") }
                }
            }.create())
    }

    private fun showFeatureAuthorization() {
        if (!unlocked || !resumed || !versionApproved) return
        val enable = !KnowledgeJournal.enabled(this)
        present(AlertDialog.Builder(this)
            .setTitle("Upgrade authorization granted")
            .setMessage(if (enable) "Enable automatic knowledge collection? FELRIA will request one random Wikipedia article extract roughly twice daily when unmetered internet and sufficient battery are available. Only public content, source and date are saved locally. No personal data is included, no cloud backup, and no model retraining. Android may delay scheduled work."
                else "Disable automatic knowledge collection? Existing public knowledge remains in the local journal.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton(if (enable) "Enable learning" else "Disable learning") { _, _ ->
                if (!unlocked || !resumed) return@setPositiveButton
                try {
                    if (KnowledgeJournal.configure(this, enable)) reply(if (enable) "Learning is enabled. I'll let you know when I find something new." else "Automatic learning is paused.")
                    else reply("The learning schedule could not be set.")
                } catch (_: Exception) { reply("The learning setting could not be changed.") }
            }.create())
    }

    private fun showLearningJournal() {
        if (!unlocked || !resumed || !versionApproved) return
        try {
            val entries = KnowledgeJournal.read(this)
            val status = if (KnowledgeJournal.enabled(this)) "Automatic collection enabled." else "Automatic collection off. Enable it using your upgrade key."
            val text = if (entries.isEmpty()) "Nothing collected yet." else entries.take(10).joinToString("\n\n") { entry ->
                val date = DateFormat.getDateTimeInstance().format(Date(entry.getLong("retrievedAt")))
                entry.getString("title") + "\n" + entry.getString("extract") + "\nWikipedia • " + date +
                    "\n" + entry.getString("source") + "\n" + entry.getString("license")
            }
            val builder = AlertDialog.Builder(this)
                .setTitle("What I learned")
                .setMessage(status + "\n\n" + text + "\n\nPublic reference extracts are not independently verified or model training.")
                .setPositiveButton("Close", null)
                .setNeutralButton("Clear journal") { _, _ ->
                    present(AlertDialog.Builder(this)
                        .setTitle("Delete collected knowledge?")
                        .setMessage("Deletes stored public extracts, not private memories. Automatic learning, if enabled, may refill the journal.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete") { _, _ ->
                            if (unlocked && resumed) {
                                try { KnowledgeJournal.clear(this); reply("Learning journal cleared.") }
                                catch (_: Exception) { reply("Could not clear the journal.") }
                            }
                        }.create())
                }
            if (KnowledgeJournal.enabled(this)) builder.setNegativeButton("Pause learning") { _, _ ->
                if (unlocked && resumed) {
                    try { KnowledgeJournal.configure(this, false); reply("Automatic learning paused.") }
                    catch (_: Exception) { reply("Could not pause learning.") }
                }
            }
            present(builder.create())
            entries.firstOrNull()?.let { KnowledgeJournal.markRead(this, it.getLong("retrievedAt")) }
        } catch (_: Exception) { reply("Learning journal unavailable.") }
    }

    private fun showVoiceOptions() {
        if (!unlocked || !resumed || !versionApproved) return
        val engine = tts ?: return
        val voices = engine.voices.orEmpty().filter { !it.isNetworkConnectionRequired }
            .sortedWith(compareByDescending<android.speech.tts.Voice> { it.locale.language == Locale.getDefault().language }
                .thenByDescending { it.quality }.thenBy { it.name })
        if (voices.isEmpty()) { reply("No offline voices installed. You can add voices in Android text-to-speech settings."); return }
        val names = voices.map { it.locale.displayName + " • " + it.name }.toTypedArray()
        present(AlertDialog.Builder(this)
            .setTitle("Choose FELRIA's voice")
            .setItems(names) { _, index ->
                if (unlocked && resumed) {
                    val voice = voices[index]
                    ttsReady = engine.setVoice(voice) == TextToSpeech.SUCCESS
                    if (ttsReady) {
                        voicePrefs.edit().putString("voice", voice.name).apply()
                        reply("Hello! I'm FELRIA. It's lovely to hear from you. How can I help?")
                    } else reply("This voice could not be selected.")
                }
            }.setNegativeButton("Cancel", null).create())
    }

    private fun openVoicePractice() {
        if (!unlocked || !resumed || !versionApproved) return
        present(AlertDialog.Builder(this)
            .setTitle("Owner voice practice")
            .setMessage("Prepare FELRIA's independent speech recognition with your own recorded voice. Only record yourself; no calls or other people. Recordings are encrypted on this phone, never uploaded, and do not execute commands. This is sample collection, not trained voice verification yet.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Verify identity") { _, _ -> reauthenticate { showVoicePractice() } }
            .create())
    }

    private fun showVoicePractice() {
        if (!unlocked || !resumed || !versionApproved) return
        try {
            val count = voicePractice.count()
            val prompt = EditText(this).apply {
                setText(practicePrompts[count % practicePrompts.size])
                setSingleLine(false)
                filters = arrayOf(InputFilter.LengthFilter(160))
                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
                imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            }
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(8), dp(20), dp(4))
                addView(prompt, LinearLayout.LayoutParams(-1, -2))
            }
            val builder = AlertDialog.Builder(this)
                .setTitle("Voice practice • $count of ${VoicePracticeStore.MAX_SAMPLES}")
                .setMessage("Read this prompt aloud, or type your own words and read them exactly. Include natural pauses. Do not include passwords, private messages or other people's speech. Each recording lasts up to six seconds.")
                .setView(box)
                .setNegativeButton("Close", null)
                .setNeutralButton("Delete samples") { _, _ -> confirmDeleteVoiceSamples() }
            if (count < VoicePracticeStore.MAX_SAMPLES) builder.setPositiveButton("Record sample") { _, _ ->
                if (!unlocked || !resumed || !versionApproved) return@setPositiveButton
                val text = prompt.text.toString().trim()
                if (text.isBlank()) { reply("Please enter a practice prompt first."); return@setPositiveButton }
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    present(AlertDialog.Builder(this)
                        .setTitle("Microphone access")
                        .setMessage("Allow the microphone only for deliberate practice recordings. After granting access, reopen Owner voice practice. Recording never begins automatically.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Request permission") { _, _ ->
                            if (unlocked && resumed && versionApproved) requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 702)
                        }.create())
                } else recordVoicePractice(text)
            }
            present(builder.create())
        } catch (_: Exception) { reply("Voice practice is unavailable.") }
    }

    private fun recordVoicePractice(prompt: String) {
        if (!unlocked || !resumed || !versionApproved ||
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        cancelVoicePractice()
        tts?.stop()
        val serial = ++captureSerial
        present(AlertDialog.Builder(this)
            .setTitle("Recording your voice")
            .setMessage("Read aloud now:\n\n" + prompt + "\n\nMicrophone active for up to six seconds.")
            .setCancelable(false)
            .setNegativeButton("Cancel") { _, _ -> cancelVoicePractice(); reply("Recording discarded.") }
            .create())
        val capture = VoicePracticeCapture { data ->
            runOnUiThread {
                if (serial != captureSerial || !unlocked || !resumed || !versionApproved || isDestroyed || isFinishing) {
                    data?.fill(0)
                    return@runOnUiThread
                }
                voiceCapture = null
                if (data == null) {
                    activeDialog?.dismiss()
                    reply("No usable audio detected. Try again in a quiet room.")
                } else {
                    pendingVoiceSample = data
                    present(AlertDialog.Builder(this)
                        .setTitle("Save this private recording?")
                        .setMessage("Save only if you read the prompt exactly and no one else spoke. The recording and manually supplied label will be encrypted locally for future authorized speech development. No upload, no automatic training and no command execution.")
                        .setCancelable(false)
                        .setNegativeButton("Discard") { _, _ -> cancelVoicePractice(); reply("Recording discarded.") }
                        .setPositiveButton("Save locally") { _, _ ->
                            if (!unlocked || !resumed || !versionApproved || pendingVoiceSample !== data) {
                                data.fill(0)
                                return@setPositiveButton
                            }
                            try { voicePractice.save(prompt, data); reply("Voice sample saved privately. Thank you!") }
                            catch (_: Exception) { reply("I could not save the recording.") }
                            finally { data.fill(0); pendingVoiceSample = null }
                        }.create())
                }
            }
        }
        voiceCapture = capture
        capture.start()
    }

    private fun cancelVoicePractice() {
        captureSerial++
        voiceCapture?.cancel()
        voiceCapture = null
        pendingVoiceSample?.fill(0)
        pendingVoiceSample = null
    }

    private fun confirmDeleteVoiceSamples() {
        if (!unlocked || !resumed || !versionApproved) return
        present(AlertDialog.Builder(this)
            .setTitle("Delete all your voice samples?")
            .setMessage("This permanently deletes the locally saved practice audio and its encryption key. Private memory and the upgrade key are not affected.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ ->
                if (unlocked && resumed && versionApproved) {
                    cancelVoicePractice()
                    try { voicePractice.clear(); reply("Voice practice recordings deleted.") }
                    catch (_: Exception) { reply("Could not delete all voice practice recordings.") }
                }
            }.create())
    }

    private fun securityCheck() {
        if (!unlocked || !resumed || !versionApproved) return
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
        if (!unlocked || !resumed || !versionApproved) return
        val audio = getSystemService(AudioManager::class.java)
        try {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            reply(message)
        } catch (_: RuntimeException) { reply("Media volume couldn't be changed.") }
    }

    private fun open(intent: Intent, message: String) {
        if (!unlocked || !resumed || !versionApproved) return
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
        cancelVoicePractice()
        ownerAccess.cancel()
        activeDialog?.dismiss()
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    private class VoiceCore(context: android.content.Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var blushing = false
        fun blush() {
            blushing = true
            invalidate()
            postDelayed({ blushing = false; invalidate() }, 3500L)
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = min(width, height) * .36f
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            for (i in 0..3) {
                paint.color = if (blushing) Color.argb(235 - i * 45, 255, 143, 183) else Color.argb(235 - i * 45, 109, 232, 255)
                canvas.drawCircle(cx, cy, radius * (0.52f + i * .16f), paint)
            }
            paint.strokeWidth = 3f
            paint.color = if (blushing) Color.rgb(255, 204, 223) else Color.rgb(190, 247, 255)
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
