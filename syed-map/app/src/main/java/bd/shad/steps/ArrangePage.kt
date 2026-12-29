package bd.shad.steps

import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import com.shad.syed.core.*

/** Rows that change places when one is dragged by its dots. All rows have the same height. */
class DragList(private val a: Context, private val moved: (Int, Int) -> Unit) : LinearLayout(a) {
    private var v: View? = null; private var from = 0; private var to = 0; private var y0 = 0f; private var s0 = 0; private var raw = 0f; private val d = resources.displayMetrics.density
    init { orientation = VERTICAL; clipChildren = false; clipToPadding = false }
    private fun page(): ScrollView? { var p = parent; while (p != null) { if (p is ScrollView) return p; p = p.parent }; return null }
    private fun follow() { val r = v ?: return; val dy = (raw - y0 + (page()?.scrollY ?: 0) - s0).coerceIn(-r.top.toFloat(), (height - r.bottom).toFloat()); r.translationY = dy; val k = Math.round((r.top + dy) / r.height).coerceIn(0, childCount - 1); if (k == to) return; to = k; r.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        for (i in 0 until childCount) { val o = getChildAt(i); if (o === r) continue; o.animate().translationY(if (i in (from + 1)..to) -r.height.toFloat() else if (i in to until from) r.height.toFloat() else 0f).setDuration(170).start() } }
    /** near the upper or lower edge the page moves on under the finger */
    private val pump: Runnable = object : Runnable { override fun run() { if (v == null) return; val s = page() ?: return; val o = IntArray(2); s.getLocationOnScreen(o); val y = raw - o[1]; val e = 90 * d; val low = s.height - s.paddingBottom; val by = if (y < e) -(e - y) / e else if (y > low - e) (y - low + e) / e else 0f
        if (by != 0f) { s.scrollBy(0, (by.coerceIn(-1f, 1f) * 13 * d).toInt()); follow() }; postOnAnimation(this) } }
    fun grip(row: View, g: View) { @android.annotation.SuppressLint("ClickableViewAccessibility") val t = OnTouchListener { _, e -> raw = e.rawY; when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { v = row; from = indexOfChild(row); to = from; y0 = raw; s0 = page()?.scrollY ?: 0; parent.requestDisallowInterceptTouchEvent(true); row.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); row.translationZ = 8 * d; row.outlineProvider = null; row.scaleX = 1.02f; row.scaleY = 1.02f; postOnAnimation(pump) }
            MotionEvent.ACTION_MOVE -> follow()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v?.let { r -> v = null; removeCallbacks(pump); for (i in 0 until childCount) getChildAt(i).let { it.animate().cancel(); it.translationY = 0f }; r.translationZ = 0f; r.scaleX = 1f; r.scaleY = 1f; if (to != from) moved(from, to) } }
        true }
        g.setOnTouchListener(t) }
}

/** Settings, Arrange boxes: order, half or full, small or normal, on or off. What it changes is in Board.kt. */
class ArrangePage(private val a: StepsActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box)
    private fun changed() { Board.save(); draw() }
    private fun draw() {
        box.removeAllViews(); box.clipChildren = false; box.addView(Ui.label(a, "Hold the dots and move a box up or down.", 12.5f, Ui.muted).apply { setPadding(Ui.dp(a, 4), 0, 0, Ui.dp(a, 12)) })
        val list = DragList(a) { f, t -> Board.move(f, t); draw() }; box.addView(list, LinearLayout.LayoutParams(-1, -2)); val l = Board.all()
        l.forEachIndexed { i, p -> val row = vbox(a).apply { clipChildren = false; clipToPadding = false; setPadding(0, 0, 0, Ui.dp(a, 11)) }
            val grip = android.widget.FrameLayout(a).apply { contentDescription = "Move ${p.name}"; addView(IcoView(a, "grip", Ui.muted, 24, 9f), android.widget.FrameLayout.LayoutParams(Ui.dp(a, 24), Ui.dp(a, 24), android.view.Gravity.CENTER)) }
            row.addView(hbox(a).apply { background = Ui.cardBg(a); clipChildren = false; setPadding(0, Ui.dp(a, 10), Ui.dp(a, 13), Ui.dp(a, 12)); addView(grip, LinearLayout.LayoutParams(Ui.dp(a, 42), Ui.dp(a, 72)))
                addView(grow(vbox(a).apply { clipChildren = false; addView(hbox(a).apply { addView(Ui.label(a, "${i + 1}", 13f, Ui.accent, true).apply { minWidth = Ui.dp(a, 19) }); addView(grow(fit(a, p.name, 15f, 32).apply { typeface = Draw.bold; if (!p.on) setTextColor(Ui.muted) }).apply { layoutParams.height = Ui.dp(a, 32) }); addView(Toggle(a, p.on) { p.on = it; Board.save(); view.postDelayed({ draw() }, 180) }.apply { contentDescription = p.name }) })
                    addView(hbox(a).apply { clipChildren = false; alpha = if (p.on) 1f else 0.5f; setPadding(0, Ui.dp(a, 7), 0, 0); fun two(n: List<String>, s: Int, m: Int, go: (Int) -> Unit) = addView(Pick4(a, n, s) { if (p.on && it != s) { go(it); changed() } }, LinearLayout.LayoutParams(0, Ui.dp(a, 34), 1f).apply { leftMargin = Ui.dp(a, m) })
                        two(listOf("Half", "Full"), if (p.wide) 1 else 0, 0) { p.wide = it == 1 }; two(listOf("Small", "Normal"), if (p.small) 0 else 1, 10) { p.small = it == 0 } }) })) }, LinearLayout.LayoutParams(-1, -2))
            list.addView(row, LinearLayout.LayoutParams(-1, -2)); list.grip(row, grip) }
        if (Board.changed) box.addView(hbox(a).apply { clipChildren = false; gravity = android.view.Gravity.CENTER; setPadding(0, Ui.dp(a, 6), 0, 0); addView(Ui.button(a, "Back to the first order", false) { Board.reset(); draw() }) }) }
    override fun start() { draw() }
}
