package com.felria.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.SystemClock
import android.view.View
import kotlin.math.*

/**
 * Procedural audio-reactive sphere. No microphone, media capture, extra permissions,
 * image assets or network access. Bundled voice energy is indexed by playback position.
 */
internal class ParticleCoreView(context: Context) : View(context) {
    private data class Point(val x: Float, val y: Float, val z: Float, val phase: Float)
    private val points = ArrayList<Point>(3200)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var player: MediaPlayer? = null
    private var clip = ""
    private var generatedLevels: FloatArray? = null
    private var generatedPosition: (() -> Int)? = null
    private var generatedIntervalMs = 100
    private var lastMicUpdate = 0L
    private enum class State { READY, PREPARING, LISTENING, SPEAKING }
    private var state = State.READY
    private var microphoneLevel = 0f
    private var foreground = true
    private val visibleRect = Rect()
    private var startMs = 0L
    private var lastVolumeMs = 0L
    internal var onEnergyChanged: ((Float) -> Unit)? = null
    internal var onVolumeChanged: ((Int) -> Unit)? = null
    private var playbackVolume = 1f
    private var energy = 0f
    private var phase = 0f
    private val palette = IntArray(24) { i ->
        // Fixed screen-space gradient: icy blue, violet, rose, warm coral.
        val t = i / 23f
        val stops = intArrayOf(0xff74bfff.toInt(), 0xff8872f5.toInt(), 0xfff46ab6.toInt(), 0xffff9666.toInt())
        val band = min(2, (t * 3).toInt())
        val mix = t * 3 - band
        val a = stops[band]; val b = stops[band + 1]
        Color.rgb(
            (Color.red(a) + (Color.red(b) - Color.red(a)) * mix).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * mix).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * mix).toInt()
        )
    }
    // Draw in 24 colour / 5 opacity buckets. Reuse all buffers (no per-frame allocation).
    private val bins = Array(120) { FloatArray(6800) }
    private val used = IntArray(120)
    private val alphas = intArrayOf(38, 75, 127, 186, 245)
    init {
        contentDescription = "FELRIA particle sphere, ready"
        val rows = 49
        for (i in 1 until rows) {
            val lat = -PI / 2 + PI * i / rows
            val ring = cos(lat)
            val n = max(5, (ring * 103).roundToInt())
            for (j in 0 until n) {
                val lon = (j + (i % 2) * .5) * 2 * PI / n
                points.add(Point((ring * cos(lon)).toFloat(), sin(lat).toFloat(),
                    (ring * sin(lon)).toFloat(), (lon * 4 + lat * 7).toFloat()))
            }
        }
    }

    private fun activate(next: State, description: String) {
        state = next
        startMs = SystemClock.uptimeMillis()
        lastVolumeMs = 0
        contentDescription = description
        restart()
    }

    internal fun preparing() {
        player = null
        generatedLevels = null
        generatedPosition = null
        microphoneLevel = 0f
        energy = 0f
        activate(State.PREPARING, "FELRIA particle sphere, processing")
    }

    internal fun listening() {
        player = null
        generatedLevels = null
        generatedPosition = null
        microphoneLevel = 0f
        energy = 0f
        activate(State.LISTENING, "FELRIA particle sphere, listening")
    }

    internal fun inputLevel(level: Float) {
        if (state == State.LISTENING) {
            microphoneLevel = level.coerceIn(0f, 1f)
            lastMicUpdate = SystemClock.uptimeMillis()
        }
    }

    internal fun speak(resource: String, media: MediaPlayer?) {
        clip = resource
        player = media
        generatedLevels = null
        generatedPosition = null
        microphoneLevel = 0f
        activate(State.SPEAKING, "FELRIA particle sphere, speaking")
    }

    internal fun speakDynamic(levels: FloatArray, intervalMs: Int, position: () -> Int) {
        player = null
        generatedLevels = levels
        generatedIntervalMs = intervalMs.coerceAtLeast(1)
        generatedPosition = position
        microphoneLevel = 0f
        activate(State.SPEAKING, "FELRIA particle sphere, speaking locally")
    }

    internal fun stop() {
        player = null
        generatedLevels = null
        generatedPosition = null
        microphoneLevel = 0f
        energy = 0f
        onEnergyChanged?.invoke(0f)
        activate(State.READY, "FELRIA particle sphere, ready")
        invalidate()
    }

    internal fun setForeground(active: Boolean) {
        foreground = active
        if (active) restart() else removeCallbacks(frame)
    }

    private fun restart() {
        removeCallbacks(frame)
        if (foreground && isAttachedToWindow && isShown && windowVisibility == VISIBLE)
            postOnAnimation(frame)
    }

    private fun amplitude(position: Int): Float {
        val generated = generatedLevels
        if (generated != null) {
            val t = max(0, position) / generatedIntervalMs.toFloat()
            val i = t.toInt()
            val a = generated.getOrElse(i) { 0f }
            val b = generated.getOrElse(i + 1) { 0f }
            return a + (b - a) * (t - i)
        }
        val levels = HologramEnvelope.levels[clip]
        if (levels == null) {
            // Public system TTS has no local envelope; use a restrained timed pulse.
            return 0f // No measured signal from system TTS; do not fake audio energy.
        }
        val t = max(0, position) / 100f
        val i = t.toInt()
        val a = levels.getOrElse(i) { 0 } / 9f
        val b = levels.getOrElse(i + 1) { 0 } / 9f
        return a + (b - a) * (t - i)
    }

    private val frame = object : Runnable {
        override fun run() {
            if (!foreground || !isAttachedToWindow || !isShown || windowVisibility != VISIBLE) return
            // When scrolled out of view, cheaply check for re-entry rather than rendering particles.
            if (!getLocalVisibleRect(visibleRect)) { postDelayed(this, 250L); return }
            val now = SystemClock.uptimeMillis()
            val elapsed = (now - startMs).coerceAtLeast(0L).toInt()
            val position = try { generatedPosition?.invoke() ?: player?.currentPosition ?: elapsed } catch (_: RuntimeException) { elapsed }
            if (state == State.SPEAKING && now - lastVolumeMs >= 150) {
                playbackVolume = try {
                    if (audioManager.isStreamMute(AudioManager.STREAM_MUSIC)) 0f
                    else audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
                        max(1, audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
                } catch (_: RuntimeException) { 1f }
                try { onVolumeChanged?.invoke(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) } catch (_: RuntimeException) {}
                lastVolumeMs = now
            }
            val target = when (state) {
                State.READY -> 0f
                State.PREPARING -> 0f // motion, not fictitious audio energy
                State.LISTENING -> if (now - lastMicUpdate <= 350L) microphoneLevel else 0f
                State.SPEAKING -> amplitude(position) * playbackVolume
            }.coerceIn(0f, 1f)
            if (state == State.SPEAKING && playbackVolume == 0f) energy = 0f
            else {
                val response = kotlin.math.sqrt(target) * .62f + target * .38f
                energy += (response - energy) * if (response > energy) .84f else .24f
            }
            onEnergyChanged?.invoke(energy)
            phase = (now % 120000L) / 1000f
            invalidate()
            postDelayed(this, when (state) {
                State.READY -> 85L
                State.PREPARING -> 50L
                State.LISTENING -> 32L
                State.SPEAKING -> 32L
            })
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        restart()
    }
    override fun onDetachedFromWindow() {
        removeCallbacks(frame)
        super.onDetachedFromWindow()
    }
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) removeCallbacks(frame) else restart()
    }
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (!isVisible) removeCallbacks(frame) else restart()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return
        val size = min(width, height).toFloat()
        val radius = size * .388f
        val cx = width / 2f
        val cy = height / 2f
        val tilt = .18f
        val activity = when (state) {
            State.READY -> .20f
            State.PREPARING -> .68f
            State.LISTENING -> .42f
            State.SPEAKING -> .35f
        }
        val rotation = .35f + sin(phase * .37f) * (activity + .48f * energy)
        val ca = cos(rotation); val sa = sin(rotation)
        val cb = cos(tilt); val sb = sin(tilt)
        used.fill(0)
        for (p in points) {
            val rx = p.x * ca + p.z * sa
            val rz = -p.x * sa + p.z * ca
            val ry = p.y * cb - rz * sb
            val depth = p.y * sb + rz * cb
            val rim = (1f - abs(depth)).coerceIn(0f, 1f).pow(2.4f)
            // Smooth irregular surface at rest; extra vibration travels across its skin as speech gets louder.
            val base = .026f * sin(p.phase * 1.7f + p.y * 7) + .019f * cos(p.x * 13 + p.z * 9)
            val breathing = .023f * sin(phase * 1.8f) + activity * .045f * sin(p.phase * 1.3f - phase * 4f)
            val ripple = energy * (.085f + .095f * sin(p.phase * 2.1f - phase * 12) + .034f * cos(p.y * 23 - phase * 20))
            val r = radius * (1f + base + breathing + ripple)
            val perspective = 1f + depth * .057f
            val dx = cx + rx * r * perspective + energy * radius * .022f * sin(phase * 19)
            val dy = cy + ry * r * perspective + energy * radius * .016f * cos(phase * 22)
            val shade = if (depth > 0f) .17f else .065f
            val brightness = (shade + .78f * rim + (energy * .16f + activity * .10f) * rim).coerceIn(0f, .98f)
            val color = (((ry + 1f) * .5f) * 23).toInt().coerceIn(0, 23)
            val opacity = (brightness * 5).toInt().coerceIn(0, 4)
            val bin = color * 5 + opacity
            val n = used[bin]
            if (n + 1 < bins[bin].size) {
                bins[bin][n] = dx
                bins[bin][n + 1] = dy
                used[bin] += 2
            }
        }
        val baseWidth = (size / 240f).coerceAtLeast(0.8f)
        for (i in bins.indices) {
            if (used[i] == 0) continue
            val opacity = i % 5
            paint.color = palette[i / 5]
            paint.alpha = alphas[opacity]
            paint.strokeWidth = baseWidth * (.85f + opacity * .16f + energy * .12f)
            canvas.drawPoints(bins[i], 0, used[i], paint)
        }
    }
}
