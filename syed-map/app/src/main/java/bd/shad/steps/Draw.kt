package bd.shad.steps

import android.graphics.*
import com.shad.syed.core.*

/** Drawing shared by the pages, the widgets and the picture to share. */
object Draw {
    private val b0: Typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); private val m0: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val bold: Typeface get() = Soft.face("SemiBold") ?: b0; val medium: Typeface get() = Soft.face("Medium") ?: m0
    fun paint() = Paint(Paint.ANTI_ALIAS_FLAG)
    fun fit(p: Paint, s: String, size: Float, w: Float) { p.textSize = size; val m = p.measureText(s); if (m > w && m > 0) p.textSize = size * w / m }
    fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, col: Int, w: Float = 1e6f, f: Typeface = medium, al: Paint.Align = Paint.Align.CENTER) { val p = paint(); p.typeface = f; p.color = col; p.textAlign = al; fit(p, s, size, w); c.drawText(s, x, y, p) }
    fun bar(c: Canvas, l: Float, t: Float, r: Float, b: Float, q: Float, top: Int, low: Int, alpha: Int = 255) { if (b <= t || r <= l) return; val p = paint(); p.color = Color.BLACK; p.shader = LinearGradient(0f, t, 0f, b, top, low, Shader.TileMode.CLAMP); p.alpha = alpha; c.drawRoundRect(l, t, r, b, q, q, p) }
    /** a part of a whole, as one line */
    fun meter(c: Canvas, l: Float, t: Float, r: Float, b: Float, part: Float, track: Int = Ui.track, from: Int = Themes.hit.first, to: Int = Themes.hit.second) { val p = paint(); val q = (b - t) / 2; groove(c, l, t, r, b, q, track); if (part <= 0.001f) return
        val e = l + maxOf(b - t, (r - l) * part.coerceAtMost(1f)); val f = paint(); f.color = Color.BLACK; f.shader = LinearGradient(l, 0f, e, 0f, from, to, Shader.TileMode.CLAMP); c.drawRoundRect(l, t, e, b, q, q, f) }
    /** the empty part of a bar: flat, or a groove in the soft themes */
    fun groove(c: Canvas, l: Float, t: Float, r: Float, b: Float, q: Float, track: Int = Ui.track) { val k = AppTheme.look; if (k?.soft == true && track == k.track) { Soft.well(c, RectF(l, t, r, b), q, 2.5f * Soft.d, k); return }; val p = paint(); p.color = track; c.drawRoundRect(l, t, r, b, q, q, p) }
    fun k(v: Double) = if (v >= 999_500) "%.1fM".format(v / 1_000_000) else if (v >= 9_950) "%.0fk".format(v / 1000) else if (v >= 1000) "%.1fk".format(v / 1000) else "%.0f".format(v)
    fun hour(h: Int) = when { h == 0 || h == 24 -> "12 AM"; h < 12 -> "$h AM"; h == 12 -> "12 PM"; else -> "${h - 12} PM" }
}
