package com.felria.assistant.voice

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import com.felria.assistant.OfflineSpeechEngine
import com.felria.assistant.SpeechModelSpec
import com.felria.assistant.WakePhrase
import com.felria.assistant.system.AssistRoute
import com.felria.assistant.system.AssistantLaunchRequest
import org.json.JSONArray
import java.util.UUID

/** Explicit opt-in, never starts at boot, never executes a wake or stores background words. */
internal object WakeStandby {
    const val SERVICE_ID = 7031
    const val WAKE_ID = 7032
    const val CHANNEL = "felria_wake_standby"
    const val DETECTION_CHANNEL = "felria_wake_detected"
    private const val TOKEN = "felria.wake.signal"
    enum class State { OFF, STARTING, IDLE, STOPPING, DETECTED, ERROR }
    @Volatile var state = State.OFF
        private set
    @Volatile var message = "Standby off"
        private set
    @Volatile var lastEvent = "No standby session yet"
    @Volatile var untilMs = 0L
    private var signal: Pair<String, Long>? = null

    @Synchronized fun update(value: State, detail: String) {
        state = value
        message = detail
    }
    fun active() = state in setOf(State.STARTING, State.IDLE, State.STOPPING)
    fun powerAllowed(c: Context): Boolean {
        val battery = c.getSystemService(BatteryManager::class.java)
        val pct = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return battery.isCharging || (pct !in 0..15 && !c.getSystemService(PowerManager::class.java).isPowerSaveMode)
    }
    fun mayRecord(c: Context): Boolean =
        c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED &&
            (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    @Synchronized fun signal(c: Context) {
        val key = UUID.randomUUID().toString()
        signal = key to (SystemClock.elapsedRealtime() + 90_000L)
        update(State.DETECTED, "Wake heard • verify to continue")
        val nm = c.getSystemService(NotificationManager::class.java)
        val open = PendingIntent.getActivity(c, 7032, Intent(c, WakeNotificationActivity::class.java)
            .putExtra(TOKEN, key), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        try {
            nm.notify(WAKE_ID, Notification.Builder(c, DETECTION_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("FELRIA heard her wake phrase")
                .setContentText("Tap to verify your identity and speak.")
                .setContentIntent(open).setAutoCancel(true).setTimeoutAfter(90_000L)
                .setVisibility(Notification.VISIBILITY_PRIVATE).build())
        } catch (_: RuntimeException) {}
    }
    @Synchronized fun consume(c: Context, token: String? = null, foreground: Boolean = false): Boolean {
        val s = signal ?: return false
        if (SystemClock.elapsedRealtime() > s.second) {
            clear(c); return false
        }
        if (!foreground && token != s.first) return false
        clear(c)
        return true
    }
    @Synchronized fun clear(c: Context) {
        signal = null
        c.getSystemService(NotificationManager::class.java).cancel(WAKE_ID)
        if (state == State.DETECTED) update(State.OFF, "Standby off")
    }
    fun consumeNotification(c: Context, intent: Intent): Boolean = consume(c, intent.getStringExtra(TOKEN))
    fun start(c: Context, model: SpeechModelSpec, alias: String?, minutes:Int, strict:Boolean) {
        check(!active() && mayRecord(c) && powerAllowed(c) && MicrophoneLease.available())
        clear(c)
        update(State.STARTING, "Loading local wake model")
        try {
            c.startForegroundService(Intent(c, FelriaWakeService::class.java)
                .setAction(FelriaWakeService.START).putExtra("model", model.id).putExtra("alias", alias).putExtra("minutes",minutes).putExtra("strict",strict))
        } catch (e: RuntimeException) { update(State.ERROR, "Android blocked standby start"); throw e }
    }
    fun stop(c: Context) {
        clear(c)
        if (active()) update(State.STOPPING, "Releasing microphone")
        c.stopService(Intent(c, FelriaWakeService::class.java))
        if (MicrophoneLease.available() && state == State.STOPPING) update(State.OFF, "Standby off")
    }
}

/** Background activation is a notification handed to the existing authenticated route.
 * Non-exported; notifications carry only a single-use random token, never recorded speech. */
class WakeNotificationActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (WakeStandby.consumeNotification(this, intent))
            startActivity(AssistantLaunchRequest.issue(this, AssistRoute.TALK))
        else startActivity(AssistantLaunchRequest.issue(this, AssistRoute.HOME))
        finish()
    }
}

class FelriaWakeService : Service() {
    companion object {
        const val START = "com.felria.assistant.wake.START"
        private const val STOP = "com.felria.assistant.wake.STOP"
    }
    private val ui = Handler(Looper.getMainLooper())
    private var stream: LocalSpeechStream? = null
    private var closed = false

    override fun onBind(intent: Intent?): IBinder? = null

    private fun channels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(WakeStandby.CHANNEL, "FELRIA standby", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(WakeStandby.DETECTION_CHANNEL, "FELRIA wake requests", NotificationManager.IMPORTANCE_DEFAULT))
    }
    private fun notification(): Notification {
        val stop = PendingIntent.getService(this, 7031, Intent(this, FelriaWakeService::class.java).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, WakeStandby.CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("FELRIA • Offline wake standby")
            .setContentText("Microphone active for Hey FELRIA. Tap Stop to end.")
            .setOngoing(true).setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build()).build()
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { WakeStandby.stop(this); stopSelf(); return START_NOT_STICKY }
        if (stream != null) return START_NOT_STICKY
        if (intent?.action != START) { stopSelf(); return START_NOT_STICKY }
        try {
            channels()
            // The only foreground service type used by standby is microphone.
            // TTS plays in the authenticated visible activity, not this service.
            startForeground(WakeStandby.SERVICE_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            if (WakeStandby.state != WakeStandby.State.STARTING) {
                stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY
            }
            check(WakeStandby.mayRecord(this) && WakeStandby.powerAllowed(this))
            val nm = getSystemService(NotificationManager::class.java)
            check(nm.getNotificationChannel(WakeStandby.CHANNEL).importance != NotificationManager.IMPORTANCE_NONE &&
                nm.getNotificationChannel(WakeStandby.DETECTION_CHANNEL).importance != NotificationManager.IMPORTANCE_NONE)
            val model = SpeechModelSpec.values().firstOrNull {
                it.id == intent.getStringExtra("model") && it != SpeechModelSpec.HI
            } ?: error("English model required")
            check(OfflineSpeechEngine.installed(this, model))
            val alias = intent.getStringExtra("alias")?.takeIf(WakePhrase::validCalibration)
            val aliases = listOfNotNull(alias, "hey felria", "hey fel ria", "hey fell ria", "hey fell rhea",
                "hey fel rhea", "hey fell rear", "hey fel rear", "hey fell rea", "hey fell ree uh",
                "hey fel ree uh", "[unk]").distinct()
            val grammar = JSONArray(aliases).toString()
            val duration = StandbyPolicy.minutes(intent.getIntExtra("minutes",120)) * 60_000L
            val strict = intent.getBooleanExtra("strict",false)
            val until = SystemClock.elapsedRealtime() + duration
            WakeStandby.untilMs = until
            WakeStandby.lastEvent = if(strict) "Starting • final phrase only" else "Starting • balanced"
            stream = LocalSpeechStream(applicationContext, model, grammar, duration, strictWake = strict,
                keepRunning = { SystemClock.elapsedRealtime() < until && WakeStandby.active() && WakeStandby.state != WakeStandby.State.STOPPING && WakeStandby.powerAllowed(this) && WakeStandby.mayRecord(this) },
                accept = { WakePhrase.command(it, alias) == "" && !it.contains("[unk]", true) },
                onReady = { ui.post { if (!closed && WakeStandby.state == WakeStandby.State.STARTING) {
                    WakeStandby.lastEvent = if(strict) "Listening • final phrase only" else "Listening • balanced"
                    WakeStandby.update(WakeStandby.State.IDLE, "Offline standby • Say Hey FELRIA")
                } } },
                onComplete = { words, reason -> ui.post {
                    if (!closed) {
                        stream = null
                        val now = SystemClock.elapsedRealtime()
                        val allowed = runCatching { WakeStandby.powerAllowed(this) && WakeStandby.mayRecord(this) }.getOrDefault(false)
                        val ready = WakeStandby.state == WakeStandby.State.IDLE
                        if (words != null && StandbyPolicy.canSignal(ready,allowed,now,until)) {
                            WakeStandby.lastEvent = "Wake phrase detected"
                            WakeStandby.signal(this)
                        } else {
                            val detail = when {
                                now >= until -> "Standby time limit reached"
                                !allowed -> "Stopped for power or permissions"
                                !ready && WakeStandby.state == WakeStandby.State.STOPPING -> "Stopped by request"
                                else -> reason
                            }
                            WakeStandby.lastEvent = detail
                            WakeStandby.update(WakeStandby.State.OFF, detail)
                        }
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else if (WakeStandby.state == WakeStandby.State.STOPPING)
                        WakeStandby.update(WakeStandby.State.OFF, "Standby off")
                } })
            stream!!.start()
        } catch (_: Exception) {
            WakeStandby.update(WakeStandby.State.ERROR, "Standby unavailable. Check permissions, power and speech model.")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        } catch (_: LinkageError) {
            WakeStandby.update(WakeStandby.State.ERROR, "Speech library unavailable")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        closed = true
        val hadStream = stream != null
        if (hadStream) WakeStandby.lastEvent = "Standby stopped"
        WakeStandby.untilMs = 0L
        stream?.stop()
        stream = null
        if (WakeStandby.state != WakeStandby.State.DETECTED && WakeStandby.state != WakeStandby.State.ERROR) {
            WakeStandby.update(if (!hadStream || MicrophoneLease.available()) WakeStandby.State.OFF else WakeStandby.State.STOPPING, "Standby stopped")
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
