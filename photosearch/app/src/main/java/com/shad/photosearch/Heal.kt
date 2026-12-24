package com.shad.photosearch

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** One place that was painted away. Everything is a part of the picture's width, so it fits the small and the full picture alike. */
class Heal(val pts: List<PointF>, val r: Float, /** where the new skin or wall comes from */ var dx: Float = 0f, var dy: Float = 0f, var known: Boolean = false)

/** Takes spots, wires and small things out: a fitting piece from close by goes over them, and its light is matched all around the edge. */
object Healer {
    fun apply(b: Bitmap, l: List<Heal>) { for (h in l) try { one(b, h) } catch (_: IllegalArgumentException) { } }

    private fun one(b: Bitmap, h: Heal) { val w = b.width; val r = max(2f, h.r * w); val box = RectF(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE); for (p in h.pts) { box.left = min(box.left, p.x * w); box.right = max(box.right, p.x * w); box.top = min(box.top, p.y * w); box.bottom = max(box.bottom, p.y * w) }
        val pad = r * 1.7f + 2; box.inset(-pad, -pad); val L = max(0, box.left.toInt()); val T = max(0, box.top.toInt()); val R = min(b.width, box.right.toInt() + 1); val B = min(b.height, box.bottom.toInt() + 1); val bw = R - L; val bh = B - T; if (bw < 4 || bh < 4) return
        val inner = draw(h, bw, bh, L, T, w, r * 2); val outer = draw(h, bw, bh, L, T, w, r * 3.2f)
        if (!h.known) { // the search works on a small copy, so a full picture takes no longer than a small one
            val k = min(1f, 14f / r); val reach = (r * 9).toInt(); val sl = max(0, L - reach); val st = max(0, T - reach); val sr = min(b.width, R + reach); val sb = min(b.height, B + reach); val zw = max(1, ((sr - sl) * k).toInt()); val zh = max(1, ((sb - st) * k).toInt())
            val z = Bitmap.createBitmap(zw, zh, Bitmap.Config.ARGB_8888); Canvas(z).drawBitmap(b, Matrix().apply { setTranslate(-sl.toFloat(), -st.toFloat()); postScale(k, k) }, Paint(Paint.FILTER_BITMAP_FLAG)); val px = IntArray(zw * zh); z.getPixels(px, 0, zw, 0, 0, zw, zh); z.recycle()
            fun small(m: ByteArray): BooleanArray { val o = BooleanArray(zw * zh); for (y in 0 until zh) for (x in 0 until zw) { val xx = (x / k + sl - L).toInt(); val yy = (y / k + st - T).toInt(); if (xx in 0 until bw && yy in 0 until bh && m[yy * bw + xx].toInt() and 255 > 90) o[y * zw + x] = true }; return o }
            val o = search(px, zw, zh, small(inner), small(outer), r * k); h.dx = o.first / k / w; h.dy = o.second / k / w; h.known = true }
        val dx = Math.round(h.dx * w); val dy = Math.round(h.dy * w); if (dx == 0 && dy == 0) return
        val dst = IntArray(bw * bh); b.getPixels(dst, 0, bw, L, T, bw, bh)
        // the piece may hang over the edge of the picture; there it takes the last pixel
        val src = IntArray(bw * bh); val xl = (L + dx).coerceIn(0, b.width - 1); val xr = (R + dx).coerceIn(1, b.width); val yt = (T + dy).coerceIn(0, b.height - 1); val yb = (B + dy).coerceIn(1, b.height); if (xr <= xl || yb <= yt) return; val pw = xr - xl; val ph = yb - yt; val part = IntArray(pw * ph); b.getPixels(part, 0, pw, xl, yt, pw, ph)
        for (y in 0 until bh) { val sy = (y + T + dy - yt).coerceIn(0, ph - 1) * pw; for (x in 0 until bw) src[y * bw + x] = part[sy + (x + L + dx - xl).coerceIn(0, pw - 1)] }
        blend(dst, src, inner, bw, bh); b.setPixels(dst, 0, bw, L, T, bw, bh) }

    private fun draw(h: Heal, bw: Int, bh: Int, L: Int, T: Int, w: Int, wide: Float): ByteArray { val m = Bitmap.createBitmap(bw, bh, Bitmap.Config.ALPHA_8); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; strokeWidth = wide; color = Color.BLACK }
        val path = Path(); h.pts.forEachIndexed { i, q -> val x = q.x * w - L; val y = q.y * w - T; if (i == 0) { path.moveTo(x, y); path.lineTo(x + 0.1f, y) } else path.lineTo(x, y) }; Canvas(m).drawPath(path, p); val raw = java.nio.ByteBuffer.allocate(m.rowBytes * bh); m.copyPixelsToBuffer(raw); val o = ByteArray(bw * bh); for (y in 0 until bh) System.arraycopy(raw.array(), y * m.rowBytes, o, y * bw, bw); m.recycle(); return o }

    /** the way to the piece whose surroundings look most like the surroundings of the hole */
    fun search(px: IntArray, w: Int, h: Int, hole: BooleanArray, wide: BooleanArray, r: Float): Pair<Float, Float> { val ring = ArrayList<Int>(); val mid = ArrayList<Int>(); for (i in hole.indices) if (hole[i]) mid += i else if (wide[i]) ring += i; if (mid.isEmpty() || ring.isEmpty()) return 0f to 0f
        val rs = ring.size / 500 + 1; val ms = mid.size / 220 + 1; var best = Double.MAX_VALUE; var bx = 0; var by = 0
        for (q in 0 until 7) { val far = r * (2.3f + q * 0.95f); for (a in 0 until 24) { val t = a * Math.PI / 12 + q * 0.13; val ox = (cos(t) * far).toInt(); val oy = (sin(t) * far).toInt(); var ok = true; var i = 0
            while (i < mid.size) { val p = mid[i]; val x = p % w + ox; val y = p / w + oy; if (x < 0 || y < 0 || x >= w || y >= h || hole[y * w + x]) { ok = false; break }; i += ms }; if (!ok) continue
            var sum = 0.0; var n = 0; var mr = 0.0; var mg = 0.0; var mb = 0.0; i = 0
            while (i < ring.size) { val p = ring[i]; val x = p % w + ox; val y = p / w + oy; if (x in 0 until w && y in 0 until h) { val c = px[p]; val d = px[y * w + x]; val dr = ((c shr 16) and 255) - ((d shr 16) and 255); val dg = ((c shr 8) and 255) - ((d shr 8) and 255); val db = (c and 255) - (d and 255); sum += (dr * dr + dg * dg + db * db).toDouble(); mr += dr; mg += dg; mb += db; n++ }; i += rs }
            if (n < 6) continue
            // the same light everywhere can be matched later, a different pattern cannot
            val even = (mr * mr + mg * mg + mb * mb) / n / n; val cost = (sum / n - even * 0.75) * (1 + q * 0.05) + 1; if (cost < best) { best = cost; bx = ox; by = oy } } }
        return bx.toFloat() to by.toFloat() }

    /** [src] goes into [dst] where the mask is; the difference at the edge is spread softly over the inside */
    fun blend(dst: IntArray, src: IntArray, mask: ByteArray, w: Int, h: Int) { val g = max(1, max(w, h) / 90); val gw = (w + g - 1) / g + 1; val gh = (h + g - 1) / g + 1; val f = Array(3) { FloatArray(gw * gh) }; val free = BooleanArray(gw * gh); var sr = 0f; var sg = 0f; var sb = 0f; var n = 0
        for (y in 0 until gh) for (x in 0 until gw) { val cx = min(w - 1, x * g); val cy = min(h - 1, y * g); val i = y * gw + x; if (mask[cy * w + cx].toInt() and 255 > 4) { free[i] = true; continue }
            var r = 0; var gg = 0; var b = 0; var k = 0; val e = max(1, g / 2); for (yy in max(0, cy - e)..min(h - 1, cy + e)) for (xx in max(0, cx - e)..min(w - 1, cx + e)) { val q = yy * w + xx; if (mask[q].toInt() and 255 > 4) continue; val c = dst[q]; val d = src[q]; r += ((c shr 16) and 255) - ((d shr 16) and 255); gg += ((c shr 8) and 255) - ((d shr 8) and 255); b += (c and 255) - (d and 255); k++ }
            f[0][i] = r.toFloat() / k; f[1][i] = gg.toFloat() / k; f[2][i] = b.toFloat() / k; sr += f[0][i]; sg += f[1][i]; sb += f[2][i]; n++ }
        if (n > 0) for (i in free.indices) if (free[i]) { f[0][i] = sr / n; f[1][i] = sg / n; f[2][i] = sb / n }
        for (c in f) for (t in 0 until 260) for (y in 0 until gh) for (x in 0 until gw) { val i = y * gw + x; if (!free[i]) continue; val a = (c[if (x > 0) i - 1 else i] + c[if (x < gw - 1) i + 1 else i] + c[if (y > 0) i - gw else i] + c[if (y < gh - 1) i + gw else i]) / 4; c[i] += (a - c[i]) * 1.6f }
        for (y in 0 until h) for (x in 0 until w) { val i = y * w + x; val a = mask[i].toInt() and 255; if (a == 0) continue; val fx = x.toFloat() / g; val fy = y.toFloat() / g; val x0 = fx.toInt().coerceAtMost(gw - 2); val y0 = fy.toInt().coerceAtMost(gh - 2); val u = fx - x0; val v = fy - y0; val q = y0 * gw + x0
            fun add(c: FloatArray) = (c[q] * (1 - u) + c[q + 1] * u) * (1 - v) + (c[q + gw] * (1 - u) + c[q + gw + 1] * u) * v
            val s = src[i]; val d = dst[i]; fun mix(sh: Int, c: FloatArray): Int { val z = (((s shr sh) and 255) + add(c)).coerceIn(0f, 255f); val o = (d shr sh) and 255; return (o + (z - o) * a / 255f + 0.5f).toInt().coerceIn(0, 255) }
            dst[i] = (0xFF shl 24) or (mix(16, f[0]) shl 16) or (mix(8, f[1]) shl 8) or mix(0, f[2]) } }
}

/** A tone curve through the owner's points. It never swings past them. */
object Curve {
    fun line(): FloatArray = floatArrayOf(0f, 0f, 1f, 1f)
    fun plain(p: FloatArray) = p.size == 4 && p[0] == 0f && p[1] == 0f && p[2] == 1f && p[3] == 1f
    /** [p]: x, y, x, y …, from left to right */
    fun table(p: FloatArray): FloatArray { val n = p.size / 2; val x = FloatArray(n) { p[it * 2] }; val y = FloatArray(n) { p[it * 2 + 1] }; val d = FloatArray(max(1, n - 1)) { if (n < 2) 0f else (y[it + 1] - y[it]) / max(0.0001f, x[it + 1] - x[it]) }; val m = FloatArray(n) { if (n < 2) 0f else if (it == 0) d[0] else if (it == n - 1) d[n - 2] else if (d[it - 1] * d[it] <= 0) 0f else (d[it - 1] + d[it]) / 2 }
        for (i in 0 until n - 1) if (d[i] == 0f) { m[i] = 0f; m[i + 1] = 0f } else { val a = m[i] / d[i]; val b = m[i + 1] / d[i]; val s = a * a + b * b; if (s > 9) { val t = 3 / kotlin.math.sqrt(s); m[i] = t * a * d[i]; m[i + 1] = t * b * d[i] } }
        return FloatArray(256) { k -> val q = k / 255f; if (n == 0) q else if (q <= x[0]) y[0] else if (q >= x[n - 1]) y[n - 1] else { var i = 0; while (q > x[i + 1]) i++; val h = max(0.0001f, x[i + 1] - x[i]); val t = (q - x[i]) / h; val t2 = t * t; val t3 = t2 * t; ((2 * t3 - 3 * t2 + 1) * y[i] + (t3 - 2 * t2 + t) * h * m[i] + (-2 * t3 + 3 * t2) * y[i + 1] + (t3 - t2) * h * m[i + 1]).coerceIn(0f, 1f) } } }
    /** all four curves in one row of 256 pixels */
    fun strip(all: Array<FloatArray>): Bitmap { val m = table(all[0]); val r = table(all[1]); val g = table(all[2]); val b = table(all[3]); fun at(t: FloatArray, k: Int) = (t[(m[k] * 255 + 0.5f).toInt().coerceIn(0, 255)] * 255 + 0.5f).toInt().coerceIn(0, 255)
        return Bitmap.createBitmap(IntArray(256) { Color.rgb(at(r, it), at(g, it), at(b, it)) }, 256, 1, Bitmap.Config.ARGB_8888) }
}
