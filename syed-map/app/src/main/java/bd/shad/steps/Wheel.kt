package bd.shad.steps

import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.widget.LinearLayout
import android.widget.OverScroller
import com.shad.syed.core.*

/** A column of values that turns under the finger; the one in the middle is chosen. Nothing has to be typed. */
class Wheel(c: Context, private val items: List<String>, start: Int) : View(c) {
    private val d = resources.displayMetrics.density; private val row = 38 * d * resources.configuration.fontScale.coerceIn(1f, 1.2f); private var at = start.coerceIn(0, items.size - 1) * row
    private val run = OverScroller(c); private var vel: VelocityTracker? = null; private var y0 = 0f; private var moved = false; private var last = -1; private val slop = android.view.ViewConfiguration.get(c).scaledTouchSlop
    val index get() = Math.round(at / row).coerceIn(0, items.size - 1); private val end get() = (items.size - 1) * row
    init { layoutParams = LinearLayout.LayoutParams(0, (row * 5 + 8 * d).toInt(), 1f); isFocusable = true; contentDescription = items[index] }
    override fun onDraw(c: Canvas) { val w = width.toFloat(); val h = height.toFloat(); val l = AppTheme.look!!; val m = h / 2; Soft.well(c, RectF(0f, 0f, w, h), 18 * d, 3 * d, l); Soft.up(c, RectF(5 * d, m - row / 2 + 1 * d, w - 5 * d, m + row / 2 - 1 * d), 13 * d, 3 * d, l)
        c.save(); c.clipRect(0f, 4 * d, w, h - 4 * d); for (i in (index - 3)..(index + 3)) { if (i !in items.indices) continue; val y = m + i * row - at; val far = kotlin.math.abs(y - m) / row; val on = far < 0.5f
            Draw.text(c, items[i], w / 2, y + (if (on) 7 else 6) * d, (if (on) 20 else 16) * d, if (on) Ui.text else Look.alpha(Ui.muted, (255 * (1.15f - far * 0.33f)).toInt().coerceIn(40, 255)), w - 16 * d, if (on) Draw.bold else Draw.medium) }; c.restore() }
    private fun tick() { val i = index; if (i != last) { if (last >= 0) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); last = i; contentDescription = items[i] }; invalidate() }
    private fun rest(to: Int) { val t = (to.coerceIn(0, items.size - 1) * row).toInt(); run.startScroll(0, at.toInt(), 0, t - at.toInt(), 220); postInvalidateOnAnimation() }
    override fun computeScroll() { if (run.computeScrollOffset()) { at = run.currY.toFloat().coerceIn(0f, end); tick(); if (run.isFinished) { val t = index * row; if (kotlin.math.abs(at - t) > 1.5f) rest(index) else at = t }; postInvalidateOnAnimation() } }
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean { val v = vel ?: VelocityTracker.obtain().also { vel = it }; v.addMovement(e)
        when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { run.forceFinished(true); y0 = e.y; moved = false; last = index; parent?.requestDisallowInterceptTouchEvent(true) }
            MotionEvent.ACTION_MOVE -> { if (!moved && kotlin.math.abs(e.y - y0) > slop) { moved = true; y0 = e.y }; if (moved) { at = (at - (e.y - y0)).coerceIn(0f, end); y0 = e.y; tick() } }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { v.computeCurrentVelocity(1000); val s = v.yVelocity; v.recycle(); vel = null
                if (!moved) rest(index + Math.round((e.y - height / 2f) / row)) else rest(Math.round((at - s * 0.16f) / row)) } }
        return true }
    override fun onKeyDown(k: Int, e: android.view.KeyEvent): Boolean = when (k) { android.view.KeyEvent.KEYCODE_DPAD_UP -> { rest(index - 1); true }; android.view.KeyEvent.KEYCODE_DPAD_DOWN -> { rest(index + 1); true }; else -> super.onKeyDown(k, e) }
}

/** The sheet from below with one or two wheels. [done] gets the chosen places. */
fun wheels(c: Context, title: String, vararg cols: Pair<List<String>, Int>, done: (List<Int>) -> Unit): Dialog {
    val g = Dialog(c, android.R.style.Theme_DeviceDefault_NoActionBar); val ws = cols.map { (l, i) -> Wheel(c, l, i) }; val p = Ui.dp(c, 18); val r = 28 * c.resources.displayMetrics.density
    val box = vbox(c).apply { setPadding(p, Ui.dp(c, 10), p, Ui.dp(c, 18)); clipChildren = false; background = android.graphics.drawable.GradientDrawable().apply { setColor(Ui.bg1); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }
        addView(View(c).apply { background = android.graphics.drawable.GradientDrawable().apply { setColor(Look.alpha(Ui.muted, 90)); cornerRadius = r } }, LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 4)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = Ui.dp(c, 16) })
        addView(Ui.title(c, title)); addView(LinearLayout(c).apply { clipChildren = false; ws.forEachIndexed { i, w -> addView(w, (w.layoutParams as LinearLayout.LayoutParams).apply { if (i > 0) leftMargin = Ui.dp(c, 12) }) } }, LinearLayout.LayoutParams(-1, -2)); addView(gap(c, 18))
        addView(LinearLayout(c).apply { clipChildren = false; addView(Ui.button(c, "Cancel", false) { g.dismiss() }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = Ui.dp(c, 12) }); addView(Ui.button(c, "Done") { val r1 = ws.map { it.index }; g.dismiss(); done(r1) }, LinearLayout.LayoutParams(0, -2, 1f)) }) }
    g.setContentView(box); g.setCanceledOnTouchOutside(true)
    g.window?.apply { setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0)); setLayout(-1, -2); setGravity(Gravity.BOTTOM); addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND); setDimAmount(0.45f); @Suppress("DEPRECATION") run { navigationBarColor = Ui.bg1 }; isNavigationBarContrastEnforced = false; androidx.core.view.WindowCompat.getInsetsController(this, decorView).isAppearanceLightNavigationBars = !Ui.dark; setWindowAnimations(android.R.style.Animation_InputMethod) }
    androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(box) { v, i -> val b = i.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).bottom; v.setPadding(p, Ui.dp(c, 10), p, Ui.dp(c, 18) + b); i }
    g.show(); return g }
