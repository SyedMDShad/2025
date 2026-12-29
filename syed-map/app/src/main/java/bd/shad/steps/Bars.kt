package bd.shad.steps

import android.content.Context
import android.graphics.*
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*

/** Bars; the highest one is strong. A touch picks a bar; sliding goes along them. No line goes across them: it cut through the numbers. */
class Bars(c: Context, private val h: Int = 150) : View(c) {
    class B(val v: Double, val label: String, val hit: Boolean = false, val now: Boolean = false, /** has not come yet */ val later: Boolean = false)
    private var list: List<B> = emptyList(); private var sel = -1; var onPick: ((Int) -> Unit)? = null; var numbers = false; /** labels are already few: draw each one */ var few = false; /** thin bars, for hours and small boxes */ var thin = false
    private var downX = 0f; private var downY = 0f; private var slide = false; private val slop = android.view.ViewConfiguration.get(c).scaledTouchSlop
    init { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(c, h)) }
    fun set(l: List<B>, picked: Int = -1) { list = l; sel = picked; invalidate() }
    override fun onDraw(cv: Canvas) {
        if (list.isEmpty()) return
        val d = resources.displayMetrics.density; val top = if (numbers) 19 * d else 6 * d; val bot = height - 18 * d; val cw = width.toFloat() / list.size; val bw = minOf(cw * 0.66f, (if (thin) 11 else 30) * d); val p = Draw.paint()
        val mx = maxOf(list.maxOf { it.v }, 1.0); val every = Math.ceil(30.0 * d / cw).toInt().coerceAtLeast(1); val q = minOf(bw / 2, 8 * d)
        list.forEachIndexed { i, b -> val x = cw * (i + 0.5f)
            Draw.groove(cv, x - bw / 2, top, x + bw / 2, bot, q)
            if (b.v > 0) { val y = bot - maxOf(((bot - top) * b.v / mx).toFloat(), minOf(bw, 8 * d))
                val g = if (b.hit) Themes.hit else Themes.plain; Draw.bar(cv, x - bw / 2, y, x + bw / 2, bot, q, g.first, g.second)
                if (numbers) Draw.text(cv, Draw.k(b.v), x, y - (if (i == sel && y < top + 14 * d) 7 else 5) * d, 11 * d, if (i == sel || sel < 0 && b.now) Ui.text else Ui.muted, if (i == sel && y >= top + 14 * d) bw - 2 * d else cw * 0.98f, if (i == sel) Draw.bold else Draw.medium) }
            if (i == sel) { val o = minOf(2.5f * d, (cw - bw) / 2); p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * d; p.color = Ui.accent; cv.drawRoundRect(x - bw / 2 - o, top - o, x + bw / 2 + o, bot + o, q + o, q + o, p); p.style = Paint.Style.FILL }
            if (b.label.isNotEmpty() && (few || (list.size - 1 - i) % every == 0)) { p.shader = null; p.typeface = Draw.medium; p.textSize = 10.5f * d; val half = p.measureText(b.label) / 2 + 1; Draw.text(cv, b.label, x.coerceIn(half, maxOf(half, width - half)), height - 4 * d, (if (b.now) 11f else 10.5f) * d, if (i == sel) Ui.accent else if (b.now) Ui.text else Ui.muted, if (few) 60 * d else maxOf(cw * every * 0.98f, half * 2), if (b.now) Draw.bold else Draw.medium) } }
    }
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val f = onPick ?: return false; if (list.isEmpty()) return false
        fun pick() { val i = (e.x / (width.toFloat() / list.size)).toInt().coerceIn(0, list.size - 1); if (i != sel && !list[i].later) { sel = i; performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); f(i); invalidate() } }
        // up and down belongs to the page: a bar is chosen by a touch, or by sliding sideways
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; slide = false }
            MotionEvent.ACTION_MOVE -> { if (!slide && kotlin.math.abs(e.x - downX) > slop && kotlin.math.abs(e.x - downX) > kotlin.math.abs(e.y - downY)) { slide = true; parent?.requestDisallowInterceptTouchEvent(true) }; if (slide) pick() }
            MotionEvent.ACTION_UP -> if (!slide) pick()
        }
        return true
    }
}
