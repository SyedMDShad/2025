package bd.shad.steps

import android.content.Context
import android.graphics.*
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*

/** The styles of the app. Every colour on every page of the tools, every box and picture comes from the chosen one. */
object Themes {
    private fun c(s: Long) = s.toInt()
    private fun look(id: String, name: String, dark: Boolean, bg: Long, card: Long, line: Long, text: Long, muted: Long, accent: Long, f1: Long, f2: Long, onFill: Long, hitTop: Long, hitLow: Long, top: Long, low: Long, track: Long) =
        Look(id, name, dark, c(bg), c(bg), 0, 0, 0, 0, c(card), c(card), c(line), 1, c(text), c(muted), c(accent), c(accent), c(f1), c(f2), c(onFill), if (dark) c(0xFF5BD68A) else c(0xFF1B8A4B), if (dark) c(0xFFFFC45C) else c(0xFFB26A00), if (dark) c(0xFFFF7B7B) else c(0xFFC62828),
            22, 14, 14, 0, c(track), false, c(hitTop), c(hitLow), c(top), c(low), false)
    /** raised and recessed surfaces (Soft.kt); with [glass] a control turns to glass under the finger (Lens.kt) */
    private fun soft(id: String, name: String, dark: Boolean, glass: Boolean) =
        if (dark) Look(id, name, true, c(0xFF2D313A), c(0xFF24272F), 0, 0, 0, 0, c(0xFF2D313A), c(0xFF24272F), c(0x1AFFFFFF), 0, c(0xFFECEFF5), c(0xFF969EAF), c(0xFFFF8A58), c(0xFFFFB591), c(0xFFFF7033), c(0xFFFF7033), -1, c(0xFF5CD69A), c(0xFFFFC266), c(0xFFFF8585), 24, 99, 99, 0, c(0xFF1B1E24), false, c(0xFFFF8A55), c(0xFFFF7033), c(0xFF7D4B36), c(0xFF6B4231), false, true, glass)
        else Look(id, name, false, c(0xFFEFF2F7), c(0xFFE4E8F0), 0, 0, 0, 0, c(0xFFEFF2F7), c(0xFFE4E8F0), c(0x1F4A5878), 0, c(0xFF24272F), c(0xFF687082), c(0xFFC84810), c(0xFF9A3A10), c(0xFFFF6A2B), c(0xFFFF6A2B), -1, c(0xFF1B7A45), c(0xFF8A5200), c(0xFFB3261E), 24, 99, 99, 0, c(0xFFDDE2EC), false, c(0xFFFF8147), c(0xFFFF6A2B), c(0xFFFFC4AA), c(0xFFFFB391), false, true, glass)
    val ALL = listOf(
        soft("softdark", "Soft Dark", true, false), soft("softlight", "Soft Light", false, false), soft("softdarkglass", "Soft Dark + Glass", true, true), soft("softlightglass", "Soft Light + Glass", false, true),
        look("coral", "Coral", false, 0xFFFFF5EF, 0xFFFFFFFF, 0x14421C0C, 0xFF2B1B15, 0xFF85695E, 0xFFD9441C, 0xFFE24A20, 0xFFF0683A, 0xFFFFFFFF, 0xFFFF9B5E, 0xFFE8491D, 0xFFFFCDB2, 0xFFFFAE88, 0x12421C0C),
        look("sky", "Sky", false, 0xFFEFF5FC, 0xFFFFFFFF, 0x140B2A55, 0xFF10213A, 0xFF5D7290, 0xFF1A66D6, 0xFF1A66D6, 0xFF3585F2, 0xFFFFFFFF, 0xFF62B6FF, 0xFF1A66D6, 0xFFC3DFFB, 0xFF97C5F6, 0x120B2A55),
        look("lilac", "Lilac", false, 0xFFF5F2FC, 0xFFFFFFFF, 0x14281556, 0xFF21183A, 0xFF706689, 0xFF6440D6, 0xFF6440D6, 0xFF8562EE, 0xFFFFFFFF, 0xFFAD8CFF, 0xFF6440D6, 0xFFDDD0FB, 0xFFC1ACF6, 0x12281556),
        look("honey", "Honey", false, 0xFFFBF7EA, 0xFFFFFFFF, 0x143A2C00, 0xFF2A2310, 0xFF7B6E4C, 0xFF946200, 0xFFFFC533, 0xFFFFB20F, 0xFF2A2310, 0xFFFFD75E, 0xFFF2A100, 0xFFFCECBB, 0xFFF6D98A, 0x123A2C00),
        look("night", "Night", true, 0xFF0F1014, 0xFF1B1D23, 0x14FFFFFF, 0xFFF3F3F6, 0xFFA0A3AE, 0xFFFF9660, 0xFFE4582A, 0xFFF0743F, 0xFFFFFFFF, 0xFFFFB37D, 0xFFF0642F, 0xFF7C5240, 0xFF5E3D30, 0x14FFFFFF),
        look("ocean", "Ocean", true, 0xFF0A1322, 0xFF14213A, 0x1AFFFFFF, 0xFFEFF5FF, 0xFF98ABC8, 0xFF6CB8FF, 0xFF2371DE, 0xFF3B8DF5, 0xFFFFFFFF, 0xFF85D0FF, 0xFF2D86F2, 0xFF3A5F8E, 0xFF2C4A72, 0x16FFFFFF),
        look("rose", "Rose", true, 0xFF160E15, 0xFF251822, 0x16FFFFFF, 0xFFFDF1F6, 0xFFB79EAC, 0xFFFF8DB4, 0xFFD43E74, 0xFFE85E90, 0xFFFFFFFF, 0xFFFFA9C6, 0xFFE64B82, 0xFF7B4660, 0xFF5D3549, 0x14FFFFFF),
        look("black", "Black", true, 0xFF000000, 0xFF121212, 0x1FFFFFFF, 0xFFF5F5F5, 0xFFA3A3A3, 0xFFFFD84A, 0xFFFFD84A, 0xFFFFC21F, 0xFF1C1600, 0xFFFFE680, 0xFFFFC21F, 0xFF6E6237, 0xFF4F4728, 0x1AFFFFFF))
    fun id(): String = Api.sp.getString("st_theme", null) ?: ALL[0].id
    /** with 1.3 everybody comes to Soft Dark once; every choice after that stays */
    private fun once() { val sp = Api.sp; if (sp.getInt("st_theme_v", 0) < 1) sp.edit().remove("st_theme").putInt("st_theme_v", 1).apply() }
    fun load() { once(); val l = ALL.firstOrNull { it.id == id() } ?: ALL[0]; AppTheme.look = l; AppTheme.roomy = false; Ui.dark = l.dark }
    fun set(c: Context, id: String) { Api.sp.edit().putString("st_theme", id).apply(); load(); Widgets.now(c) }
    /** open the list of themes again after the app has put on the new one */
    var again = false
    val hit get() = AppTheme.look!!.c1 to AppTheme.look!!.c2
    val plain get() = AppTheme.look!!.c3 to AppTheme.look!!.c4
}
fun dialogs() = if (Ui.dark) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert

class ThemePage(private val a: Host) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box)
    init { box.addView(Ui.label(a, "Touch one to put it on. The boxes on the home screen follow it.", 13.5f, Ui.muted).apply { setPadding(Ui.dp(a, 4), 0, 0, Ui.dp(a, 12)) })
        for (r in Themes.ALL.chunked(2)) box.addView(LinearLayout(a).apply { for ((i, t) in r.withIndex()) addView(Tile(a, t, t.id == Themes.id()) { if (t.id != Themes.id()) { Themes.set(a, t.id); Themes.again = true; a.recreate() } }, LinearLayout.LayoutParams(0, Ui.dp(a, 150), 1f).apply { val m = Ui.dp(a, 5); setMargins(if (i == 0) 0 else m, 0, if (i == 0) m else 0, m * 2) }) }) }
    private class Tile(c: Context, val t: Look, val on: Boolean, go: () -> Unit) : View(c) {
        init { setOnClickListener { go() }; contentDescription = t.name + if (on) ", chosen" else ""; Ui.pressable(this) }
        override fun onDraw(cv: Canvas) { val d = resources.displayMetrics.density; val w = width.toFloat(); val h = height.toFloat(); val p = Draw.paint(); val i = 1.5f * d
            p.color = t.bg1; cv.drawRoundRect(i, i, w - i, h - i, 20 * d, 20 * d, p); p.style = Paint.Style.STROKE; p.strokeWidth = if (on) 3 * d else d; p.color = if (on) Ui.accent else Ui.stroke; cv.drawRoundRect(i, i, w - i, h - i, 20 * d, 20 * d, p); p.style = Paint.Style.FILL
            if (t.soft) Soft.up(cv, RectF(14 * d, 13 * d, w - 14 * d, h - 41 * d), 14 * d, 3.5f * d, t) else { p.color = t.card1; cv.drawRoundRect(12 * d, 12 * d, w - 12 * d, h - 40 * d, 14 * d, 14 * d, p) }
            val v = floatArrayOf(.45f, .8f, .35f, 1f, .6f, .9f, .5f); val cw = (w - 44 * d) / 7; val bot = h - 50 * d; val top = 24 * d
            for (k in 0..6) { val x = 22 * d + cw * (k + .5f); val y = bot - (bot - top) * v[k]; Draw.bar(cv, x - cw * .3f, y, x + cw * .3f, bot, 4 * d, if (v[k] >= .75f) t.c1 else t.c3, if (v[k] >= .75f) t.c2 else t.c4) }
            Draw.text(cv, t.name + if (on) "  ✓" else "", w / 2, h - 16 * d, 14 * d, t.text, w - 20 * d, f = Draw.bold) }
    }
}
