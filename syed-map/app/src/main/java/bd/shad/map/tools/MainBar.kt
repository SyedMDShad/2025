package bd.shad.map.tools

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import bd.shad.map.MapActivity
import bd.shad.steps.StepsActivity
import com.shad.syed.core.*

/**
 * The five main tabs at the bottom. Steps run in the process of the tools and the other four in the map's, so each of the two windows
 * draws this same view, and going from one to the other shows no change in it.
 */
class MainBar(c: Context) : FrameLayout(c) {
    companion object {
        const val STEPS = 0; const val MAP = 1; const val RIDES = 2; const val TOOLS = 3; const val MORE = 4
        private val NAMES = listOf("Steps" to "walk", "Map" to "map", "Bus, train" to "bus", "Tools" to "apps", "More" to "more")
        /** opens the window of a tab without any movement; a window that is there already only comes to the front */
        fun go(c: Context, tab: Int) { c.startActivity(open(c, tab)); (c as? Activity)?.overridePendingTransition(0, 0) }
        fun open(c: Context, tab: Int): Intent = Intent(c, if (tab == STEPS) StepsActivity::class.java else MapActivity::class.java).setAction("tab$tab").putExtra("tab", tab)
            .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NO_ANIMATION or if (c is Activity) 0 else Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    private val d = resources.displayMetrics.density
    private val roomTop = 22 * d; private val h = 62 * d; private val below = 10 * d; private val side = 16 * d
    private var at = STEPS; private var inset = 0; private var map = false; private var news = false
    var pick: (Int) -> Unit = {}
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val tabs = NAMES.mapIndexed { i, (n, k) -> Tab(i, n, k).also { addView(it) } }
    init { setWillNotDraw(false); clipChildren = false; clipToPadding = false }
    /** [over]: it lies on the map itself. [dot]: a newer app waits in More */
    fun set(tab: Int, over: Boolean, dot: Boolean) { if (tab == at && over == map && dot == news && drawn === AppTheme.look) return; drawn = AppTheme.look; at = tab; map = over; news = dot; invalidate(); for (t in tabs) { t.isSelected = t.i == at; t.invalidate() } }
    private var drawn: Look? = AppTheme.look
    fun under(px: Int) { if (px != inset) { inset = px; requestLayout() } }
    val tall get() = (roomTop + h + below).toInt() + inset
    override fun onMeasure(wm: Int, hm: Int) { val w = MeasureSpec.getSize(wm); setMeasuredDimension(w, tall); val cw = ((w - 2 * side - 10 * d) / 5).toInt(); for (t in tabs) t.measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec((50 * d).toInt(), MeasureSpec.EXACTLY)) }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) { var x = side + 5 * d; val y = (roomTop + 6 * d).toInt(); for (k in tabs) { k.layout(x.toInt(), y, x.toInt() + k.measuredWidth, y + k.measuredHeight); x += k.measuredWidth } }
    override fun onDraw(c: Canvas) {
        val l = AppTheme.look ?: return; val b = RectF(side, roomTop, width - side, roomTop + h); val r = h / 2
        if (map) { p.color = l.card1; p.setShadowLayer(9 * d, 0f, 3 * d, 0x70000000); c.drawRoundRect(b, r, r, p); p.clearShadowLayer(); Soft.up(c, b, r, 0.8f * d, l) }
        else { p.shader = LinearGradient(0f, 0f, 0f, roomTop + h * 0.62f, Look.alpha(l.bg2, 0), l.bg2, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p); p.shader = null
            if (l.lens) { p.color = Look.alpha(l.card1, 226); c.drawRoundRect(b, r, r, p); Soft.shine(c, b, r, l) } else Soft.up(c, b, r, 5 * d, l) }
        if (!l.neon && !l.lens) { b.inset(3.5f * d, 3.5f * d); Soft.well(c, b, r, 3.2f * d, l) }
    }
    override fun onTouchEvent(e: MotionEvent) = e.y > roomTop && e.y < roomTop + h   // beside a tab nothing happens, and above the bar the page is touched
    private inner class Tab(val i: Int, val name: String, val icon: String) : View(context) {
        private val f = minOf(resources.configuration.fontScale, 1.08f)
        init { contentDescription = name; isSelected = i == at; setOnClickListener { pick(i) }; if (Soft.lens) Ui.pressable(this) }
        override fun onDraw(c: Canvas) { val l = AppTheme.look ?: return; val on = i == at; val b = RectF(d, 0f, width - d, height.toFloat())
            if (on) { if (l.neon) Soft.up(c, b, 25 * d, 3 * d, l, l.fill1) else if (l.lens) { p.color = Look.alpha(if (l.dark) 0xFFFFFF else 0xFFFFFF, if (l.dark) 34 else 150); c.drawRoundRect(b, 25 * d, 25 * d, p); Soft.shine(c, b, 25 * d, l) } else Soft.up(c, b, 25 * d, 2.5f * d, l) }
            val col = if (on) (if (l.neon) l.onFill else l.accent) else l.muted; val x = width / 2f; Ico.draw(c, icon, x, 17 * d, 8.4f * d, col, 1.9f * d)
            if (i == MORE && news) { p.color = l.hot; c.drawCircle(x + 11 * d, 9 * d, 4 * d, p) }
            p.color = col; p.typeface = Soft.face("SemiBold"); p.textAlign = Paint.Align.CENTER; p.textSize = 11.5f * d * f; val w = p.measureText(name); val room = width - 6 * d; if (w > room) p.textSize *= room / w; c.drawText(name, x, 44 * d, p) }
    }
}
