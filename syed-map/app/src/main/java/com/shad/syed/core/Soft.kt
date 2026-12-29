package com.shad.syed.core

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import android.widget.SeekBar
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The surfaces of the Soft styles. Raised = can be pressed: a light shadow at the top left and a dark one at the bottom right.
 * Recessed = holds something: the same two shadows inside. Every shadow is drawn once into a small picture, and only its corners and
 * edges are stretched after that, so scrolling costs no more than drawing a few pictures. All sizes here are in pixels.
 */
object Soft {
    val on get() = AppTheme.look?.soft == true
    /** a control turns to glass while a finger is on it */
    val lens get() = AppTheme.look?.lens == true && android.os.Build.VERSION.SDK_INT >= 33
    val d: Float = Resources.getSystem().displayMetrics.density.let { if (it > 0f) it else 1f }

    // ── the two shadows, as small pictures ──
    private data class Key(val well: Boolean, val dark: Boolean, val w: Int, val h: Int, val r: Int, val deep: Int, /** neon: the colour of the light */ val col: Int = 0)
    /** [cx] and [cy]: how much of the picture is a corner, 0 = the picture is not stretched in this direction. [k]: one point of it is so many on the screen */
    private class Mask(val b: Bitmap, val cx: Int, val cy: Int, val k: Float)
    private val kept = object : LruCache<Key, Mask>(12 shl 20) { override fun sizeOf(k: Key, m: Mask) = m.b.byteCount }
    private fun hi(l: Look, more: Float = 1f) = if (l.dark) Look.alpha(0x525968, (107 * more).toInt()) else Look.alpha(0xFFFFFF, (242 * more).toInt())
    private fun lo(l: Look, more: Float = 1f) = if (l.dark) Look.alpha(0x08090C, min(255, (217 * more).toInt())) else Look.alpha(0xA0ACC2, (158 * more).toInt())
    private fun blur(sigma: Float) = BlurMaskFilter(max(0.1f, (sigma - 0.5f) / 0.57735f), BlurMaskFilter.Blur.NORMAL)

    private fun around(l: Look, w: Float, h: Float, r: Float, deep: Float, light: Int = 0): Mask {
        val pad = 4.75f * deep; val k = max(1f, deep / 3f); val c = ceil((r + 2 * pad) / k).toInt(); val tw = w + 2 * pad; val th = h + 2 * pad; val sx = tw > (2 * c + 3) * k; val sy = th > (2 * c + 3) * k
        val key = Key(false, l.dark, if (sx) 0 else w.roundToInt(), if (sy) 0 else h.roundToInt(), r.roundToInt(), (deep * 4).roundToInt(), light); kept.get(key)?.let { return it }
        val lw = if (sx) 2 * c + 1 else ceil(tw / k).toInt(); val lh = if (sy) 2 * c + 1 else ceil(th / k).toInt(); val kx = if (sx) 1 / k else lw / tw; val ky = if (sy) 1 / k else lh / th
        val b = Bitmap.createBitmap(lw, lh, Bitmap.Config.ARGB_8888); val cv = Canvas(b); cv.scale(kx, ky); val p = Paint(Paint.ANTI_ALIAS_FLAG); val vw = lw / kx - 2 * pad; val vh = lh / ky - 2 * pad
        if (light != 0) { p.color = Look.alpha(light, if (l.dark) 120 else 80); p.maskFilter = blur(1.35f * deep); cv.drawRoundRect(RectF(pad, pad, pad + vw, pad + vh), r, r, p); return Mask(b, if (sx) c else 0, if (sy) c else 0, k).also { kept.put(key, it) } }
        p.color = hi(l); p.maskFilter = blur(deep); cv.drawRoundRect(RectF(pad - deep, pad - deep, pad - deep + vw, pad - deep + vh), r, r, p)
        p.color = lo(l); p.maskFilter = blur(1.25f * deep); cv.drawRoundRect(RectF(pad + deep, pad + deep, pad + deep + vw, pad + deep + vh), r, r, p)
        return Mask(b, if (sx) c else 0, if (sy) c else 0, k).also { kept.put(key, it) }
    }
    private fun inside(l: Look, w: Float, h: Float, r: Float, deep: Float): Mask {
        val c = ceil(r + 3.6f * deep).toInt(); val sx = w > 2 * c + 3; val sy = h > 2 * c + 3; val bw = if (sx) 2 * c + 1 else max(1, w.roundToInt()); val bh = if (sy) 2 * c + 1 else max(1, h.roundToInt())
        val key = Key(true, l.dark, if (sx) 0 else bw, if (sy) 0 else bh, r.roundToInt(), (deep * 4).roundToInt()); kept.get(key)?.let { return it }
        val raw = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888); val cv = Canvas(raw); val p = Paint(Paint.ANTI_ALIAS_FLAG); val o = 0.8f * deep; val far = 5 * deep; p.maskFilter = blur(0.9f * deep)
        for (dark in listOf(true, false)) { val s = if (dark) o else -o; p.color = if (dark) lo(l, 1.05f) else hi(l, 0.95f)
            cv.drawPath(Path().apply { fillType = Path.FillType.EVEN_ODD; addRect(-far, -far, bw + far, bh + far, Path.Direction.CW); addRoundRect(RectF(s, s, bw + s, bh + s), r, r, Path.Direction.CW) }, p) }
        val b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888); val q = Paint(Paint.ANTI_ALIAS_FLAG); q.shader = BitmapShader(raw, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); Canvas(b).drawRoundRect(RectF(0f, 0f, bw.toFloat(), bh.toFloat()), r, r, q); raw.recycle()
        return Mask(b, if (sx) c else 0, if (sy) c else 0, 1f).also { kept.put(key, it) }
    }
    private val from = Rect(); private val to = RectF(); private val mp = Paint(Paint.FILTER_BITMAP_FLAG)
    private fun stretch(c: Canvas, m: Mask, x: Float, y: Float, w: Float, h: Float, alpha: Int) { mp.alpha = alpha; val sx = m.cx > 0; val sy = m.cy > 0; val ex = m.cx * m.k; val ey = m.cy * m.k
        for (i in 0..(if (sx) 2 else 0)) for (j in 0..(if (sy) 2 else 0)) { if (sx && sy && i == 1 && j == 1) continue   // the middle: under the surface, or without a shadow
            from.set(if (!sx || i == 0) 0 else if (i == 1) m.cx else m.cx + 1, if (!sy || j == 0) 0 else if (j == 1) m.cy else m.cy + 1, if (!sx || i == 2) m.b.width else if (i == 0) m.cx else m.cx + 1, if (!sy || j == 2) m.b.height else if (j == 0) m.cy else m.cy + 1)
            to.set(x + if (!sx || i == 0) 0f else if (i == 1) ex else w - ex, y + if (!sy || j == 0) 0f else if (j == 1) ey else h - ey, x + if (!sx || i == 2) w else if (i == 0) ex else w - ex, y + if (!sy || j == 2) h else if (j == 0) ey else h - ey)
            c.drawBitmap(m.b, from, to, mp) } }

    // ── drawing ── (only the main thread draws, so the paints are shared)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val e = RectF()
    private fun round(b: RectF, r: Float) = min(r, min(b.width(), b.height()) / 2)
    /** a small control has small shadows */
    private fun calm(b: RectF, deep: Float, part: Float) = min(deep, min(b.width(), b.height()) * part).coerceAtLeast(0.8f * d)
    fun shadow(c: Canvas, b: RectF, r: Float, deep: Float, l: Look, alpha: Int = 255, light: Int = l.edge) { if (b.width() < 2 || b.height() < 2) return; val q = calm(b, deep, 0.11f); val m = around(l, b.width(), b.height(), round(b, r), q, if (l.neon) light else 0); val pad = 4.75f * q; stretch(c, m, b.left - pad, b.top - pad, b.width() + 2 * pad, b.height() + 2 * pad, alpha) }
    fun hollow(c: Canvas, b: RectF, r: Float, deep: Float, l: Look) { if (l.neon || b.width() < 2 || b.height() < 2) return; stretch(c, inside(l, b.width(), b.height(), round(b, r), calm(b, deep, 0.085f)), b.left, b.top, b.width(), b.height(), 255) }
    /** the fine light line at the top left edge; it is gone by the middle */
    fun shine(c: Canvas, b: RectF, r: Float, l: Look, alpha: Int = 255) { val w = b.width(); val h = b.height(); val n = w * w + h * h; if (n < 4) return
        if (l.neon) { val o = d * 0.7f; p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = d * 1.4f; p.color = Look.alpha(l.edge, (if (l.dark) 205 else 235) * alpha / 255); e.set(b.left + o, b.top + o, b.right - o, b.bottom - o); val q = round(e, r); c.drawRoundRect(e, q, q, p); p.style = Paint.Style.FILL; return }
        val o = d * 0.4f; p.style = Paint.Style.STROKE; p.strokeWidth = d * 0.8f; p.color = 0xFF000000.toInt()
        p.shader = LinearGradient(b.left, b.top, b.left + w * h * h / n, b.top + h * w * w / n, Look.alpha(0xFFFFFF, (if (l.dark) 60 else 150) * alpha / 255), 0x00FFFFFF, Shader.TileMode.CLAMP); e.set(b.left + o, b.top + o, b.right - o, b.bottom - o); val q = round(e, r); c.drawRoundRect(e, q, q, p); p.shader = null; p.style = Paint.Style.FILL }
    /** a raised surface; [fill] 0 = the colour of the cards */
    fun up(c: Canvas, b: RectF, r: Float, deep: Float, l: Look, fill: Int = 0, alpha: Int = 255) { if (alpha <= 0) return; shadow(c, b, r, deep, l, alpha, if (fill != 0) fill else l.edge); val q = round(b, r); p.style = Paint.Style.FILL
        if (fill != 0) p.color = fill else { p.color = 0xFF000000.toInt(); p.shader = LinearGradient(b.left, b.top, b.right, b.bottom, l.card1, l.card2, Shader.TileMode.CLAMP) }; p.alpha = alpha; c.drawRoundRect(b, q, q, p); p.shader = null; if (fill == 0) shine(c, b, r, l, alpha) }
    fun well(c: Canvas, b: RectF, r: Float, deep: Float, l: Look) { val q = round(b, r); p.style = Paint.Style.FILL; p.color = l.track; c.drawRoundRect(b, q, q, p); hollow(c, b, r, deep, l) }

    // ── backgrounds of views ──
    private val look get() = AppTheme.look!!
    fun raised(r: Float, deep: Float = 4f): GradientDrawable = SoftBg(look, SoftBg.UP, r, deep * d, look.card1, look.card2)
    fun filled(r: Float, col: Int = look.fill1, deep: Float = 4f): GradientDrawable = SoftBg(look, SoftBg.FILL, r, deep * d, col, col)
    fun recessed(r: Float, deep: Float = 5f): GradientDrawable = SoftBg(look, SoftBg.WELL, r, deep * d, look.track, look.track)

    /**
     * Shadows reach over the edge of a view, so the views around it may not cut there. A list that scrolls must still be cut,
     * so this ends at the first one, and never touches a view that holds one beside this. True when the shadow has room.
     */
    internal fun air(v: View): Boolean { var kid = v; var q = v.parent; var n = 0
        while (n < 4 && q is ViewGroup) { val g: ViewGroup = q; if (g.id == android.R.id.content || g.clipToOutline) return n > 0; val rolls = rolls(g)
            if (!rolls) for (i in 0 until g.childCount) { val o = g.getChildAt(i); if (o !== kid && rolls(o)) return n > 0 }
            if (g.clipChildren) g.clipChildren = false; if (!rolls && g.clipToPadding) g.clipToPadding = false; n++; if (rolls) return true; kid = g; q = g.parent }
        return n > 0 }
    private fun rolls(v: View) = v is ScrollView || v is HorizontalScrollView

    // ── the slider ──
    /** 16 high, recessed, with a raised knob of 28 */
    fun seek(s: SeekBar) { if (!on) return; val l = look; s.splitTrack = false; s.progressTintList = null; s.thumbTintList = null
        s.progressDrawable = LayerDrawable(arrayOf(Line { c, b -> well(c, b, b.height(), 2.5f * d, l) }, ClipDrawable(Line { c, b -> b.inset(4 * d, 4 * d); p.style = Paint.Style.FILL; p.color = l.fill1; c.drawRoundRect(b, b.height() / 2, b.height() / 2, p) }, Gravity.START, ClipDrawable.HORIZONTAL))).apply { setId(0, android.R.id.background); setId(1, android.R.id.progress) }
        val z = (28 * d).toInt(); s.thumb = object : Bare() { override fun getIntrinsicWidth() = z; override fun getIntrinsicHeight() = z; override fun draw(c: Canvas) { val b = RectF(bounds); b.inset(d, d); up(c, b, z.toFloat(), 3 * d, l) } }; s.minimumHeight = (44 * d).toInt(); s.background = null
        @Suppress("ClickableViewAccessibility") s.setOnTouchListener { v, ev -> if (lens) Lens.touch(v, ev, true) { s.thumb?.bounds?.let { b -> RectF(b).apply { offset((s.paddingLeft - s.thumbOffset).toFloat(), s.paddingTop.toFloat()) } } }; false } }
    private abstract class Bare : Drawable() { override fun setAlpha(a: Int) {}; override fun setColorFilter(f: ColorFilter?) {}; @Deprecated("x") override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT }
    private class Line(private val f: (Canvas, RectF) -> Unit) : Bare() { override fun getIntrinsicHeight() = (16 * d).toInt(); override fun draw(c: Canvas) { val y = bounds.exactCenterY(); f(c, RectF(bounds.left.toFloat(), y - 8 * d, bounds.right.toFloat(), y + 8 * d)) } }

    // ── the font, Inter; other letters (Bengali) come from the phone ──
    private var assets: android.content.res.AssetManager? = null; private val faces = java.util.concurrent.ConcurrentHashMap<String, Typeface>()
    fun begin(c: android.content.Context) { if (assets == null) assets = c.applicationContext?.assets ?: c.assets }
    /** null = the style keeps the font of the phone */
    fun face(name: String): Typeface? { if (!on) return null; faces[name]?.let { return it }; return try { Typeface.createFromAsset(assets!!, "inter/$name.ttf").also { faces[name] = it } } catch (_: Exception) { null } }
}

/** One of the soft surfaces behind a view. It stays a GradientDrawable, so a page can still give it another corner or an edge. */
class SoftBg(private val l: Look, private val kind: Int, r: Float, private val deep: Float, c1: Int, c2: Int) : GradientDrawable(Orientation.TL_BR, intArrayOf(c1, c2)) {
    companion object { const val UP = 0; const val WELL = 1; const val FILL = 2 }
    /** the colour when it is filled, else 0 */
    val fill = if (kind == FILL) c1 else 0
    private var rad = r; private var al = 255; private val b = RectF()
    init { cornerRadius = r }
    val corner get() = min(rad, min(bounds.width(), bounds.height()) / 2f)
    override fun setCornerRadius(v: Float) { super.setCornerRadius(v); rad = v }
    override fun setAlpha(a: Int) { super.setAlpha(a); al = a }
    override fun draw(c: Canvas) { b.set(bounds); if (kind != WELL) { val v = callback as? View; if (v == null || Soft.air(v)) Soft.shadow(c, b, rad, deep, l, al, if (kind == FILL) fill else l.edge) }
        super.draw(c); if (kind == WELL) Soft.hollow(c, b, rad, deep, l) else if (kind == UP) Soft.shine(c, b, rad, l, al) }
    /** the phone's own shadow stays away */
    override fun getOutline(o: Outline) { super.getOutline(o); o.alpha = 0f }
}
