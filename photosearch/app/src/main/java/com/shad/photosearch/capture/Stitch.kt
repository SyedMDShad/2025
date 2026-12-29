package com.shad.photosearch

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Joins screenshots of a page that was moved up a little each time into one long picture. What stands still (the bars at the top and at the bottom) comes only once. */
class Stitch(first: Bitmap, private val top: Int, private val low: Int) {
    companion object {
        const val COLS = 40
        /** how light each row is, in [COLS] pieces: enough to find a row again, and small */
        fun rows(b: Bitmap): ByteArray { val w = b.width; val h = b.height; val out = ByteArray(h * COLS); val px = IntArray(w * 64); var y = 0
            while (y < h) { val n = min(64, h - y); b.getPixels(px, 0, w, 0, y, w, n)
                for (r in 0 until n) for (c in 0 until COLS) { val from = c * w / COLS; val to = max(from + 1, (c + 1) * w / COLS); var s = 0; var k = 0; var x = from; while (x < to) { val p = px[r * w + x]; s += ((p shr 16 and 255) * 3 + (p shr 8 and 255) * 6 + (p and 255)) / 10; k++; x += 2 }; out[(y + r) * COLS + c] = (s / k).toByte() }
                y += n }
            return out }
        private fun apart(a: ByteArray, ya: Int, b: ByteArray, yb: Int): Int { var s = 0; val i = ya * COLS; val j = yb * COLS; for (c in 0 until COLS) s += abs((a[i + c].toInt() and 255) - (b[j + c].toInt() and 255)); return s }
        private fun same(a: ByteArray, ya: Int, b: ByteArray, yb: Int) = apart(a, ya, b, yb) < COLS * 3
        /** is there anything in this row, or right above it, by which it can be known again? */
        private fun marked(a: ByteArray, y: Int): Boolean { var lo = 255; var hi = 0; val i = y * COLS; for (c in 0 until COLS) { val v = a[i + c].toInt() and 255; lo = min(lo, v); hi = max(hi, v) }; return hi - lo > 10 }
        /** the part between [from] and [to] that is not the same in both: what moved. Nothing moved: an empty part. */
        fun moving(a: ByteArray, b: ByteArray, from: Int, to: Int): IntRange { var t = from; while (t < to && apart(a, t, b, t) < COLS * 2) t++; if (t >= to) return IntRange.EMPTY; var l = to - 1; while (l > t && apart(a, l, b, l) < COLS * 2) l--; return t..l }
        /** by how many rows the page went up from [a] to [b]; 0 = it cannot be told */
        fun shift(a: ByteArray, b: ByteArray, part: IntRange): Int { val t = part.first; val l = part.last + 1; val most = l - t - max(24, (l - t) / 12); var best = 0; var good = 0f; var count = 0
            for (s in 1..most) { var n = 0; var k = 0; var y = t; while (y < l - s) { if (marked(b, y)) { n++; if (same(a, y + s, b, y)) k++ }; y += 5 }; if (n < 5) continue; val g = k.toFloat() / n; if (g > good + 0.02f || g > good - 0.02f && n > count * 1.5f) { good = g; best = s; count = n } }
            if (best == 0 || good < 0.62f) return 0
            // to the row: the neighbours are looked at closely
            var least = Long.MAX_VALUE; var exact = best; for (s in max(1, best - 4)..min(most, best + 4)) { var d = 0L; var n = 0; for (y in t until l - s) if (marked(b, y)) { d += apart(a, y + s, b, y); n++ }; if (n > 0 && d * 1000 / n < least) { least = d * 1000 / n; exact = s } }
            return exact }
    }
    private val w = first.width; private val h = first.height; private val pieces = ArrayList<Bitmap>(); private var end = -1; private var last = first; private var known = rows(first); private val start = first
    var count = 1; private set
    val tall get() = if (end < 0) h else end + pieces.sumOf { it.height } + (h - end)
    enum class Add { JOINED, END, LOST }
    /** the next screenshot, after the page went up */
    fun add(b: Bitmap): Add { if (b.width != w || b.height != h) return Add.LOST; val k = rows(b); val part = moving(known, k, top, h - low); if (part.isEmpty() || part.last - part.first < 40) return Add.END
        val s = shift(known, k, part); if (s == 0) return Add.LOST; if (end < 0) end = part.last + 1; val from = max(top, end - s); pieces += Bitmap.createBitmap(b, 0, from, w, end - from); if (last !== start) last.recycle(); last = b; known = k; count++; return Add.JOINED }
    fun join(): Bitmap { if (end < 0) return start; val out = Bitmap.createBitmap(w, tall, Bitmap.Config.ARGB_8888); val c = Canvas(out); var y = 0; fun put(b: Bitmap, from: Int, to: Int) { if (to > from) c.drawBitmap(b, Rect(0, from, w, to), Rect(0, y, w, y + to - from), null); y += to - from }
        put(start, 0, end); for (p in pieces) put(p, 0, p.height); put(last, end, h); return out }
    fun drop() { pieces.forEach { it.recycle() }; pieces.clear() }
}
