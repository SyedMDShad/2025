package com.shad.photosearch

import android.graphics.*
import org.json.JSONArray
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Paints lips, cheeks, eyes and liner on an empty sheet that lies over the face. */
object Makeup {
    /** the sheet, and the part of the picture it covers */
    fun sheet(f: Head, m: Make, side: Int, old: Bitmap?): Pair<Bitmap, RectF>? { if (m.none) return null; val box = RectF(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE); for (i in f.oval.indices step 2) { box.left = min(box.left, f.oval[i]); box.right = max(box.right, f.oval[i]); box.top = min(box.top, f.oval[i + 1]); box.bottom = max(box.bottom, f.oval[i + 1]) }; box.inset(-f.wide * 0.1f, -f.wide * 0.1f); if (box.width() < 8) return null
        // one square size, so the same sheet serves again
        val big = max(box.width(), box.height()); box.set(box.centerX() - big / 2, box.centerY() - big / 2, box.centerX() + big / 2, box.centerY() + big / 2)
        val b = if (old != null && old.width == side) old.also { it.eraseColor(0) } else Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888); val k = side / big; val c = Canvas(b); c.scale(k, k); c.translate(-box.left, -box.top); paint(c, f, m, k); return b to box }
    /** [k]: pixels of the sheet for one of the picture; a blur is measured in those */
    private fun paint(c: Canvas, f: Head, m: Make, k: Float) { val W = f.wide; val p = Paint(Paint.ANTI_ALIAS_FLAG); fun soft(r: Float) { p.maskFilter = if (r * k > 0.4f) BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL) else null }; fun ink(col: Int, a: Float) { p.color = col; p.alpha = (255 * (a * m.force / 0.75f).coerceIn(0f, 1f)).toInt() }
        fun Path.go(u: Float, v: Float, first: Boolean = false) = if (first) moveTo(f.x(u, v), f.y(u, v)) else lineTo(f.x(u, v), f.y(u, v))
        fun flat(a: FloatArray) = (a.indices step 2).map { PointF(f.u(a[it], a[it + 1]), f.v(a[it], a[it + 1])) }.sortedBy { it.x }
        if (m.blush != 0) for (q in f.cheeks) { val r = W * 0.17f; val x = f.x(q.x, q.y); val y = f.y(q.x, q.y); ink(m.blush, 0.42f); p.maskFilter = null; val a = p.alpha; p.shader = RadialGradient(x, y, r, intArrayOf((m.blush and 0xFFFFFF) or (a shl 24), (m.blush and 0xFFFFFF) or (a * 6 / 10 shl 24), m.blush and 0xFFFFFF), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP); p.alpha = 255; c.drawCircle(x, y, r, p); p.shader = null }
        for ((i, line) in f.eyeLines.withIndex()) { val a = line.first(); val z = line.last(); val w = z.x - a.x; if (w <= 0) continue; val out = if (i == 0) -1f else 1f; fun low(u: Float) = a.y + (z.y - a.y) * (u - a.x) / w
            val up = listOf(a) + line.filter { it !== a && it !== z && it.y < low(it.x) } + z; val brow = f.brows.getOrNull(i)?.map { it.y }?.average()?.toFloat() ?: (a.y - w * 0.8f); val room = max(up.minOf { it.y } - brow, w * 0.2f)
            if (m.shadow != 0) { ink(m.shadow, 0.55f); soft(W * 0.016f); val h = Path(); up.forEachIndexed { n, q -> h.go(q.x + (if (n == 0 || n == up.size - 1) out * w * 0.04f else 0f), q.y - W * 0.003f, n == 0) }
                for (q in up.reversed()) { val t = ((q.x - a.x) / w).coerceIn(0f, 1f); val rise = (4 * t * (1 - t)) * 0.75f + 0.12f + (if ((out > 0) == (t > 0.5f)) 0.14f else 0f); h.go(q.x + (if (q === a || q === z) (if ((q === z) == (out > 0)) out * w * 0.16f else 0f) else 0f), q.y - room * 0.62f * rise) }; h.close(); c.drawPath(h, p) }
            if (m.liner > 0) { ink(0xFF1E120F.toInt(), 0.92f); soft(W * 0.0022f); val t = w * floatArrayOf(0f, 0.035f, 0.06f, 0.055f, 0.095f)[m.liner.coerceIn(0, 4)]; val h = Path(); up.forEachIndexed { n, q -> h.go(q.x, q.y + t * 0.2f, n == 0) }
                val tail = if (m.liner >= 3) w * (if (m.liner == 4) 0.26f else 0.2f) else 0f; if (tail > 0 && out > 0) h.go(z.x + tail, z.y - tail * 0.75f)
                for (q in up.reversed()) { val s = ((q.x - a.x) / w).let { if (out > 0) it else 1 - it }.coerceIn(0f, 1f); h.go(q.x, q.y - t * (0.25f + 0.75f * s) - (if (tail > 0 && s > 0.9f) t * 0.3f else 0f)) }; if (tail > 0 && out < 0) h.go(a.x - tail, a.y - tail * 0.75f); h.close(); c.drawPath(h, p) }
            if (m.glit) { soft(0f); val r = java.util.Random(7L + i); for (n in 0 until 26) { val t = r.nextFloat(); val u = a.x + w * (t * 1.1f - 0.05f); val v = low(u) + (if (n % 3 == 0) w * (0.22f + r.nextFloat() * 0.08f) else -room * (0.35f + r.nextFloat() * 0.35f)); ink(Color.WHITE, 0.5f + r.nextFloat() * 0.45f); c.drawCircle(f.x(u, v), f.y(u, v), W * (0.0018f + r.nextFloat() * 0.0024f), p) } } }
        if (m.lip != 0) { ink(m.lip, 0.66f); soft(W * 0.006f); val h = Path().apply { fillType = Path.FillType.EVEN_ODD }; val a = flat(f.upTop); val b = flat(f.lowLow); a.forEachIndexed { n, q -> h.go(q.x, q.y, n == 0) }; for (q in b.reversed()) h.go(q.x, q.y); h.close()
            // an open mouth stays free
            if (f.inner.hh > W * 0.012f) { flat(f.upLow).forEachIndexed { n, q -> h.go(q.x, q.y, n == 0) }; for (q in flat(f.lowTop).reversed()) h.go(q.x, q.y); h.close() }; c.drawPath(h, p) } }
}

/** Our own drawing that sits on a face. In it the eyes are at 121 and 179 across and 162 down; it begins at -60, -80 and is 420 by 520. */
class Sticker(val name: String, val group: String, val file: String, /** over the whole picture instead */ val whole: Boolean, val own: Boolean) {
    fun draw(c: Canvas, b: Bitmap, m: FaceMap?, w: Float, h: Float, k: Matrix = Matrix()) { val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); val s = 420f / b.width; k.reset()
        if (whole) { val z = max(w / b.width, h / b.height); k.setScale(z, z); k.postTranslate((w - b.width * z) / 2, (h - b.height * z) / 2) }
        else { val f = m?.main ?: return; val a = f.eyes[0]; val e = f.eyes[1]; val z = hypot(e.x - a.x, e.y - a.y) / 58f; k.setScale(s, s); k.postTranslate(-60f - 150f, -80f - 162f); k.postScale(z, z); k.postRotate(Math.toDegrees(atan2(f.uy.toDouble(), f.ux.toDouble())).toFloat()); k.postTranslate((a.x + e.x) / 2, (a.y + e.y) / 2) }
        c.drawBitmap(b, k, p) }
    companion object { fun read(t: String, own: Boolean): List<Sticker> { val a = JSONArray(t); return (0 until a.length()).map { val o = a.getJSONObject(it); Sticker(o.getString("n"), o.getString("g"), o.getString("f"), o.optBoolean("w"), own) } } }
}
