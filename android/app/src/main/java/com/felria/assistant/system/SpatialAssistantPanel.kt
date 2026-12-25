package com.felria.assistant.system

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.felria.assistant.ParticleCoreView
import kotlin.math.min

/** Native spatial-style assistant sheet: shallow depth, luminous rings, layered glass and real routes. */
internal class SpatialAssistantPanel(
    context: Context,
    private val onRoute: (AssistRoute) -> Unit,
    private val onClose: () -> Unit
) : ScrollView(context) {
    private val lime = Color.rgb(210, 239, 143)
    private val ink = Color.rgb(243, 248, 237)
    private val muted = Color.rgb(166, 184, 164)
    private val core = ParticleCoreView(context)
    private val cards = ArrayList<View>()
    private val state = text("Identity required", 11f, lime, true)
    private val heading = text("I'm here.", 27f, ink, true)
    private val summary = text("Choose an action to continue securely.", 13f, muted)
    private var available = false

    init {
        isFillViewport = false
        clipToPadding = false
        isVerticalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_IF_CONTENT_SCROLLS
        setPadding(dp(12), dp(8), dp(12), dp(12))
        val surface = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = glass(28, 0xff344937.toInt(), 0xff111f17.toInt(), 0x907b9d75.toInt())
            setPadding(dp(14), dp(10), dp(14), dp(14))
            elevation = dp(8).toFloat()
        }
        val handle = View(context).apply { background = glass(6, 0xff718a75.toInt(), 0xff526b55.toInt(), Color.TRANSPARENT) }
        surface.addView(handle, LinearLayout.LayoutParams(dp(42), dp(4)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(11) })

        val top = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(text("F", 22f, 0xff203217.toInt(), true).apply {
            gravity = Gravity.CENTER
            background = glass(13, 0xffe5f7b2.toInt(), 0xffa6c66b.toInt(), 0xffd4eea2.toInt())
        }, LinearLayout.LayoutParams(dp(40), dp(40)))
        val brand = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(text("FELRIA", 18f, ink, true))
            addView(text("Personal assistant", 11f, muted))
        }
        top.addView(brand, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(9) })
        state.gravity = Gravity.CENTER
        state.background = glass(18, 0xff344b35.toInt(), 0xff203426.toInt(), 0x5576a265)
        state.setPadding(dp(9), dp(6), dp(9), dp(6))
        top.addView(state, LinearLayout.LayoutParams(-2, -2))
        top.addView(text("×", 24f, ink, true).apply {
            gravity = Gravity.CENTER
            contentDescription = "Close assistant"
            background = ripple(glass(18, 0xff3d5140.toInt(), 0xff263b2d.toInt(), 0x557b9971))
            filterTouchesWhenObscured = true
            isFocusable = true
            setOnClickListener { onClose() }
        }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { leftMargin = dp(4) })
        surface.addView(top)
        val orb = FrameLayout(context).apply {
            background = glass(22, 0xff20372d.toInt(), 0xff101a16.toInt(), 0x4978a78f)
            clipToOutline = true
            elevation = dp(2).toFloat()
            addView(OrbitRings(context), FrameLayout.LayoutParams(-1, -1))
            addView(core, FrameLayout.LayoutParams(-1, -1))
        }
        surface.addView(orb, LinearLayout.LayoutParams(-1, dp(170)).apply { topMargin = dp(11) })
        heading.gravity = Gravity.CENTER
        summary.gravity = Gravity.CENTER
        surface.addView(heading, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(11) })
        surface.addView(summary, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4); bottomMargin = dp(12) })

        val first = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        addTile(first, tile("◉", "Talk to FELRIA", "Offline voice", AssistRoute.TALK, true), true)
        addTile(first, tile("⌨", "Type a request", "Private text", AssistRoute.TYPE), false)
        surface.addView(first, LinearLayout.LayoutParams(-1, -2))
        surface.addView(text("Explore", 13f, ink, true), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(13); bottomMargin = dp(7) })
        addPair(surface, tile("⌕", "Research", "Public sources", AssistRoute.RESEARCH),
            tile("✦", "Capabilities", "What I can do", AssistRoute.CAPABILITIES))
        addPair(surface, tile("▦", "Tools", "Phone actions", AssistRoute.TOOLS),
            tile("◇", "Privacy", "Access & data", AssistRoute.PRIVACY))
        addPair(surface, tile("◖", "Voice setup", "Language models", AssistRoute.VOICE_SETUP),
            tile("⚙", "Settings", "Preferences", AssistRoute.SETTINGS))
        val home = text("Open full FELRIA dashboard  ›", 13f, lime, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(12), dp(10), dp(12))
            minHeight = dp(48)
            background = ripple(glass(16, 0xff273c2a.toInt(), 0xff172b20.toInt(), 0x557c9a70))
            filterTouchesWhenObscured = true
            isFocusable = true
            setOnClickListener { if (available) onRoute(AssistRoute.HOME) }
        }
        cards.add(home)
        surface.addView(home, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) })
        addView(surface, LayoutParams(-1, -2))
        updateAvailability(false)
    }

    private fun addPair(surface: LinearLayout, a: View, b: View) {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        addTile(row, a, true)
        addTile(row, b, false)
        surface.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })
    }

    private fun addTile(row: LinearLayout, view: View, start: Boolean) {
        row.addView(view, LinearLayout.LayoutParams(0, -2, 1f).apply {
            if (start) rightMargin = dp(4) else leftMargin = dp(4)
        })
    }

    private fun tile(icon: String, title: String, subtitle: String, route: AssistRoute, primary: Boolean = false): View {
        val tile = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(9), dp(10), dp(9), dp(10))
            minimumHeight = dp(64)
            elevation = dp(if (primary) 3 else 1).toFloat()
            background = ripple(if (primary) glass(16, 0xffe2f7a9.toInt(), 0xffadca72.toInt(), 0xffcfe99a.toInt())
                else glass(16, 0xff3a513c.toInt(), 0xff1c3125.toInt(), 0x70738f6c))
            isFocusable = true
            filterTouchesWhenObscured = true
            contentDescription = "$title, $subtitle"
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            setOnClickListener { if (available) onRoute(route) }
        }
        val symbol = text(icon, 19f, if (primary) 0xff2a4019.toInt() else lime, true).apply {
            gravity = Gravity.CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            background = glass(10, if (primary) 0xffc3df8d.toInt() else 0xff2a4634.toInt(),
                if (primary) 0xffa7c86c.toInt() else 0xff1b3023.toInt(), Color.TRANSPARENT)
        }
        tile.addView(symbol, LinearLayout.LayoutParams(dp(30), dp(30)))
        val labels = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            addView(text(title, 13f, if (primary) 0xff1b2d11.toInt() else ink, true))
            addView(text(subtitle, 11f, if (primary) 0xff394c26.toInt() else muted))
        }
        tile.addView(labels, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(7) })
        cards.add(tile)
        return tile
    }

    internal fun updateAvailability(value: Boolean) {
        available = value
        state.text = if (value) "Identity required" else "Locked"
        heading.text = if (value) "I'm here, Master." else "Private access locked"
        summary.text = if (value) "Choose an action. Verify your identity in FELRIA."
            else "Unlock your phone, or open FELRIA manually."
        cards.forEach {
            it.isEnabled = value
            it.alpha = if (value) 1f else 0.48f
        }
    }

    internal fun setActive(active: Boolean) { core.setForeground(active) }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Retain legible controls on a compact screen; scroll instead of clipping.
        val cap = (resources.displayMetrics.heightPixels * 0.86f).toInt().coerceAtLeast(dp(180))
        val mode = MeasureSpec.getMode(heightMeasureSpec)
        val size = MeasureSpec.getSize(heightMeasureSpec)
        val constrained = if (mode == MeasureSpec.UNSPECIFIED) cap else min(size, cap)
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(constrained,
            if (mode == MeasureSpec.EXACTLY) MeasureSpec.EXACTLY else MeasureSpec.AT_MOST))
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(context).apply {
            text = value
            textSize = size
            setTextColor(color)
            typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.NORMAL)
                else Typeface.create("sans-serif", Typeface.NORMAL)
            includeFontPadding = true
        }

    private fun glass(radius: Int, a: Int, b: Int, stroke: Int): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(a, b)).apply {
            cornerRadius = dp(radius).toFloat()
            if (stroke != Color.TRANSPARENT) setStroke(dp(1), stroke)
        }

    private fun ripple(base: GradientDrawable) =
        RippleDrawable(ColorStateList.valueOf(0x35d2ef8f), base, null)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    /** Lightweight static rings add depth behind the existing animated particle core. */
    private class OrbitRings(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val r = min(width, height) * 0.44f
            paint.strokeWidth = resources.displayMetrics.density * 0.7f
            paint.color = 0x3979c29b
            canvas.drawCircle(cx, cy, r, paint)
            paint.color = 0x276bc6a0
            canvas.drawCircle(cx, cy, r * 0.86f, paint)
            paint.color = 0x4484bda3
            canvas.drawOval(cx - r * 1.24f, cy - r * 0.37f,
                cx + r * 1.24f, cy + r * 0.37f, paint)
        }
    }
}
