package com.shad.photosearch

import android.annotation.SuppressLint
import android.graphics.Rect
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import kotlin.math.max
import kotlin.math.roundToInt

/** where the touch works and how the floating button looks */
class SpotPage(private val a: MainActivity) : Screen {
    override val title = "Where to touch"; override val tag = "spot"; private val box = vbox(a); override val view: View = scroll(a, box)
    override fun start() { CaptureTouch.editing = !Spot.button; CaptureTouch.moved = { draw() }; CaptureTouch.me?.lay(); draw() }
    override fun stop() { CaptureTouch.editing = false; CaptureTouch.moved = null; CaptureTouch.me?.lay() }
    private fun put(f: android.content.SharedPreferences.Editor.() -> Unit) { Api.sp.edit().apply(f).apply(); CaptureTouch.me?.lay() }
    private fun slide(p: LinearLayout, name: String, now: Int, from: Int, to: Int, unit: String, f: (Int) -> Unit) { val t = Ui.label(a, "$name  $now$unit", 14f, Ui.text).apply { setPadding(0, Ui.dp(a, 12), 0, 0) }; p.addView(t); p.addView(android.widget.SeekBar(a).apply { max = to - from; progress = now - from; contentDescription = name; progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent); thumbTintList = progressTintList; minimumHeight = Ui.dp(a, 44); Soft.seek(this)
        setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(x: android.widget.SeekBar, v: Int, u: Boolean) { if (u) { t.text = "$name  ${v + from}$unit"; f(v + from) } }; override fun onStartTrackingTouch(x: android.widget.SeekBar) {}; override fun onStopTrackingTouch(x: android.widget.SeekBar) {} }) }) }
    /** a field to push the place around with a finger: at the top edge the phone itself takes the finger and opens the notifications */
    @SuppressLint("ViewConstructor")
    private inner class Pad(private val go: (Int, Int, Boolean) -> Unit) : FrameLayout(a) { private var lx = 0f; private var ly = 0f
        init { background = Ui.roundBg(a, Ui.track, 20, 0); addView(IconView(a, "hand", Ui.accent, 30), FrameLayout.LayoutParams(Ui.dp(a, 30), Ui.dp(a, 30), Gravity.CENTER).apply { bottomMargin = Ui.dp(a, 16) }); addView(Ui.label(a, "Push here to move it", 13.5f, Ui.muted, true), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER).apply { topMargin = Ui.dp(a, 24) }); contentDescription = "Push here to move it" }
        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { parent.requestDisallowInterceptTouchEvent(true); lx = e.rawX; ly = e.rawY }
                MotionEvent.ACTION_MOVE -> { val x = ((e.rawX - lx) * 1.6f).toInt(); val y = ((e.rawY - ly) * 1.6f).toInt(); if (x != 0 || y != 0) { lx = e.rawX; ly = e.rawY; go(x, y, false) } }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> go(0, 0, true)
            }
            return true } }
    private fun draw() { box.removeAllViews(); val me = CaptureTouch.me; box.addView(Ui.card(a).apply { addView(Ui.title(a, "Touch")); addView(flow(a).apply { for ((k, s) in listOf("hole" to "A place on the screen", "button" to "A floating button")) addView(Ui.chip(a, s, (k == "button") == Spot.button) { Api.sp.edit().putString("cap_where", k).apply(); start() }) }); if (me == null) addView(Ui.label(a, "Turn the helper on first, on the page before this one.", 13f, Ui.bad).apply { setPadding(0, Ui.dp(a, 10), 0, 0) }) })
        if (me == null) return
        if (!Spot.button) { val d = a.resources.displayMetrics.density; val m = a.windowManager.currentWindowMetrics.bounds; val r = me.area(); fun set(x: Rect) { Spot.put(Spot.fit(x, m.width(), m.height(), d), m.width(), m.height(), d); me.lay() }
            box.addView(Ui.card(a).apply { addView(Ui.title(a, "Size and place")); addView(Ui.label(a, "The coloured place on the screen is what feels your finger. Make it bigger or smaller with the lines below, or pull its white corner. Nobody sees it later.", 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f) })
                fun now() = me.area()
                slide(this, "Wide", (r.width() / d).roundToInt(), 24, (m.width() / d).toInt(), "") { v -> val o = now(); val w = (v * d).toInt(); set(Rect(o.centerX() - w / 2, o.top, o.centerX() - w / 2 + w, o.bottom)) }
                slide(this, "High", (r.height() / d).roundToInt(), 16, (m.height() / d / 3).toInt(), "") { v -> val o = now(); set(Rect(o.left, o.top, o.right, o.top + (v * d).toInt())) }
                slide(this, "Left or right", (r.centerX() * 100f / m.width()).roundToInt(), 0, 100, "%") { v -> val o = now(); o.offset(m.width() * v / 100 - o.centerX(), 0); set(o) }
                slide(this, "Up or down", (r.centerY() * 100f / m.height()).roundToInt(), 0, 100, "%") { v -> val o = now(); o.offset(0, m.height() * v / 100 - o.centerY()); set(o) }
                addView(Pad { x, y, done -> val o = now(); o.offset(x, y); set(o); if (done) box.post { draw() } }, LinearLayout.LayoutParams(-1, Ui.dp(a, 170)).apply { topMargin = Ui.dp(a, 10) })
                addView(Ui.button(a, "Back to the usual place", false) { Spot.reset(); me.lay(); draw() }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(a, 10) } }); addView(Ui.label(a, "What lies under this place cannot be touched, so keep it small.", 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 12), 0, 0) }) }) }
        else box.addView(Ui.card(a).apply { addView(Ui.title(a, "The button")); addView(Ui.label(a, "Move it with a finger to any place. It is never in a screenshot.", 13f, Ui.muted).apply { setPadding(0, 0, 0, Ui.dp(a, 12)) })
            addView(flow(a).apply { for (k in Spot.ICONS) addView(FrameLayout(a).apply { val s = Ui.dp(a, 50); layoutParams = android.view.ViewGroup.MarginLayoutParams(s, s).apply { setMargins(0, 0, Ui.dp(a, 8), Ui.dp(a, 8)) }; val on = k == Spot.icon; background = if (on) Ui.fillBg(a, 16) else Ui.choiceBg(a, 16); addView(IconView(a, k, if (on) Ui.onFill else Ui.text, 24), FrameLayout.LayoutParams(Ui.dp(a, 24), Ui.dp(a, 24), Gravity.CENTER)); contentDescription = "Icon $k"; isFocusable = true; Ui.pressable(this); setOnClickListener { put { putString("cap_bicon", k) }; draw() } }) })
            slide(this, "Size", Spot.size, 28, 96, "") { v -> put { putInt("cap_bsize", v) } }; slide(this, "How clearly it shows", Spot.clear, 15, 100, "%") { v -> put { putInt("cap_bclear", v) } } }) }
}
