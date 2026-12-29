package bd.shad.steps

import android.content.Context
import android.graphics.*
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*

/** The chosen look, for the tools and the boxes on the home screen. The looks themselves and where the choice is kept: core/Look.kt, Style. */
object Themes {
    fun id(): String = Style.look().id
    fun load(c: Context) { Style.load(c.applicationContext ?: c); val l = Style.look(); AppTheme.look = l; AppTheme.roomy = false; Ui.dark = l.dark }
    fun set(c: Context, style: Int, mode: Int) { Style.set(c.applicationContext, style, mode); load(c); Widgets.now(c) }
    /** open the page of themes again after the app has put on the new one */
    var again = false
    val hit get() = AppTheme.look!!.c1 to AppTheme.look!!.c2
    val plain get() = AppTheme.look!!.c3 to AppTheme.look!!.c4
}
fun dialogs() = if (Ui.dark) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert

class ThemePage(private val a: Host) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box)
    private fun put(s: Int, m: Int) { if (s == Style.style && m == Style.mode) return; Themes.set(a, s, m); Themes.again = true; a.recreate() }
    init {
        box.addView(Pick4(a, Style.MODES, Style.mode) { put(Style.style, it) }.apply { (layoutParams as LinearLayout.LayoutParams).bottomMargin = Ui.dp(a, 18) })
        box.addView(LinearLayout(a).apply { Style.STYLES.forEachIndexed { i, n -> addView(Tile(a, Style.of(i, Style.dark()), n, i == Style.style) { put(i, Style.mode) }, LinearLayout.LayoutParams(0, Ui.dp(a, 150), 1f).apply { if (i > 0) leftMargin = Ui.dp(a, 10) }) } })
        box.addView(Ui.label(a, "The map, the tools and the boxes on the home screen follow it.", 12.5f, Ui.muted).apply { setPadding(Ui.dp(a, 4), Ui.dp(a, 16), 0, 0) })
    }
    private class Tile(c: Context, val t: Look, val name: String, val on: Boolean, go: () -> Unit) : View(c) {
        init { setOnClickListener { go() }; contentDescription = name + if (on) ", chosen" else ""; Ui.pressable(this) }
        override fun onDraw(cv: Canvas) { val d = resources.displayMetrics.density; val w = width.toFloat(); val h = height.toFloat(); val p = Draw.paint(); val i = 1.5f * d
            p.color = t.bg1; cv.drawRoundRect(i, i, w - i, h - i, 20 * d, 20 * d, p); p.style = Paint.Style.STROKE; p.strokeWidth = if (on) 2.4f * d else d; p.color = if (on) Ui.accent else Ui.stroke; cv.drawRoundRect(i, i, w - i, h - i, 20 * d, 20 * d, p); p.style = Paint.Style.FILL
            Soft.up(cv, RectF(13 * d, 13 * d, w - 13 * d, h - 41 * d), 14 * d, 3.5f * d, t)
            val v = floatArrayOf(.45f, .8f, .35f, 1f, .6f); val cw = (w - 40 * d) / 5; val bot = h - 52 * d; val top = 24 * d
            for (k in 0..4) { val x = 20 * d + cw * (k + .5f); val y = bot - (bot - top) * v[k]; Draw.bar(cv, x - cw * .26f, y, x + cw * .26f, bot, 4 * d, if (v[k] >= 1f) t.c1 else t.c3, if (v[k] >= 1f) t.c2 else t.c4) }
            Draw.text(cv, name, w / 2, h - 16 * d, 13 * d, if (on) t.accent else t.text, w - 14 * d, f = Draw.bold) }
    }
}
