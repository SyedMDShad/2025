package com.shad.photosearch

import java.util.Calendar
import java.util.GregorianCalendar
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// The sums behind some picture tools. Nothing of Android in here, so they can be tested by themselves.

/** How far a picture leans. It looks at the edges that are nearly level or nearly upright: horizon, walls, tables, lines of a paper. */
object Tilt {
    const val MOST = 15f
    /** [turn]: degrees to turn the picture clockwise so that it stands straight; [sure]: how clear the lines are, 1 = no line at all */
    class Said(val turn: Float, val sure: Float)
    /** [g]: brightness 0 to 255, row after row */
    fun of(g: FloatArray, w: Int, h: Int): Said { val xs = ArrayList<FloatArray>(); val ys = ArrayList<FloatArray>(); val mags = FloatArray(w * h); var most = 0f
        fun gx(i: Int) = g[i - w + 1] + 2 * g[i + 1] + g[i + w + 1] - g[i - w - 1] - 2 * g[i - 1] - g[i + w - 1]
        fun gy(i: Int) = g[i + w - 1] + 2 * g[i + w] + g[i + w + 1] - g[i - w - 1] - 2 * g[i - w] - g[i - w + 1]
        for (y in 1 until h - 1) for (x in 1 until w - 1) { val i = y * w + x; val m = hypot(gx(i), gy(i)); mags[i] = m; if (m > most) most = m }
        if (most < 40) return Said(0f, 1f)
        // the strongest tenth of all points, but never the noise of a plain wall
        val sorted = mags.copyOf().also { it.sort() }; val least = max(50f, sorted[(sorted.size * 0.90f).toInt()]); val cx = w / 2f; val cy = h / 2f; val slope = kotlin.math.tan(Math.toRadians(22.0)).toFloat()
        for (y in 1 until h - 1) for (x in 1 until w - 1) { val i = y * w + x; if (mags[i] < least) continue; val a = gx(i); val b = gy(i); val p = floatArrayOf(x - cx, y - cy, min(mags[i], least * 2) / least); if (abs(a) < abs(b) * slope) ys += p else if (abs(b) < abs(a) * slope) xs += p }
        if (xs.size + ys.size < (w + h) / 3) return Said(0f, 1f)
        val half = (hypot(w.toFloat(), h.toFloat()) / 2).toInt() + 2; val bins = FloatArray(half * 2 + 2)
        // the points of straight lines fall together when one looks along them; [deg] = how the lines lean, clockwise on the screen
        fun score(deg: Float): Double { val t = Math.toRadians(deg.toDouble()); val c = cos(t).toFloat(); val s = sin(t).toFloat(); var sum = 0.0
            fun run(l: List<FloatArray>, up: Boolean) { if (l.isEmpty()) return; bins.fill(0f); for (p in l) { val d = (if (up) p[0] * c + p[1] * s else p[1] * c - p[0] * s) + half; val k = d.toInt(); val f = d - k; bins[k] += p[2] * (1 - f); bins[k + 1] += p[2] * f }; for (b in bins) sum += b.toDouble() * b }
            run(ys, false); run(xs, true); return sum }
        var best = 0f; var top = -1.0; val all = ArrayList<Double>(); var d = -MOST - 3; while (d <= MOST + 3) { val q = score(d); all += q; if (q > top) { top = q; best = d }; d += 0.5f }
        var e = best - 0.5f; val end = best + 0.5f; while (e <= end) { val q = score(e); if (q > top) { top = q; best = e }; e += 0.1f }
        all.sort(); val sure = (top / max(1.0, all[all.size / 2])).toFloat(); if (abs(best) > MOST) return Said(0f, 1f)
        return Said(-best, sure) }
    /** so much bigger a turned picture must be for its frame to be full */
    fun grow(w: Float, h: Float, deg: Float): Float { val t = Math.toRadians(abs(deg).toDouble()); val r = max(w / h, h / w); return (cos(t) + sin(t) * r).toFloat() }
}

/** The four corners of a card that lies on something of another colour. */
object Edges {
    const val CARD = 85.6f / 53.98f
    /** corners as x, y: top left, top right, bottom right, bottom left; null when no card is clear enough. [px]: colours of a small copy */
    fun card(px: IntArray, w: Int, h: Int): FloatArray? { val n = w * h; val rim = ArrayList<Int>(); val e = max(1, min(w, h) / 40); for (y in 0 until h) for (x in 0 until w) if (x < e || y < e || x >= w - e || y >= h - e) rim += px[y * w + x]
        fun mid(s: Int): Int { return rim.map { (it shr s) and 255 }.sorted()[rim.size / 2] }; val r = mid(16); val g = mid(8); val b = mid(0)
        val far = IntArray(n) { val c = px[it]; val x = ((c shr 16) and 255) - r; val y = ((c shr 8) and 255) - g; val z = (c and 255) - b; min(255, sqrt((x * x + y * y + z * z).toFloat() / 2f).toInt()) }
        val cut = max(16, split(far)); val on = BooleanArray(n) { far[it] > cut }; val seen = BooleanArray(n); var most: IntArray? = null; val line = IntArray(n)
        for (s in 0 until n) { if (!on[s] || seen[s]) continue; var a = 0; var z = 0; line[z++] = s; seen[s] = true; while (a < z) { val i = line[a++]; val x = i % w; fun go(j: Int) { if (on[j] && !seen[j]) { seen[j] = true; line[z++] = j } }; if (x > 0) go(i - 1); if (x < w - 1) go(i + 1); if (i >= w) go(i - w); if (i < n - w) go(i + w) }; if (z > (most?.size ?: 0)) most = line.copyOf(z) }
        val l = most ?: return null; if (l.size < n / 12) return null
        fun far(f: (Int, Int) -> Int): Pair<Float, Float> { var q = Int.MIN_VALUE; var at = 0; for (i in l) { val v = f(i % w, i / w); if (v > q) { q = v; at = i } }; return (at % w).toFloat() to (at / w).toFloat() }
        val c = listOf(far { x, y -> -x - y }, far { x, y -> x - y }, far { x, y -> x + y }, far { x, y -> y - x }); val out = FloatArray(8) { if (it % 2 == 0) c[it / 2].first else c[it / 2].second }
        // the card must not go on beyond the picture, and must really have the form of a card
        if (l.count { val x = it % w; val y = it / w; x == 0 || y == 0 || x == w - 1 || y == h - 1 } > (w + h) / 6) return null
        var area = 0f; for (i in 0..3) { val j = (i + 1) % 4; area += out[i * 2] * out[j * 2 + 1] - out[j * 2] * out[i * 2 + 1] }; area = abs(area) / 2; if (area < n * 0.1f || l.size < area * 0.6f || l.size > area * 1.35f) return null
        val k = shape(out); return if (k in 1.3f..1.95f || 1 / k in 1.3f..1.95f) out else null }
    /** width through height of a four-cornered thing */
    fun shape(q: FloatArray): Float { fun len(i: Int, j: Int): Float { return hypot(q[i * 2] - q[j * 2], q[i * 2 + 1] - q[j * 2 + 1]) }; return (len(0, 1) + len(3, 2)) / max(1f, len(0, 3) + len(1, 2)) }
    /** the value that parts dark from light best (Otsu) */
    private fun split(v: IntArray): Int { val c = IntArray(256); for (x in v) c[x]++; var sum = 0.0; for (i in 0..255) sum += i.toDouble() * c[i]; var a = 0; var s = 0.0; var best = 0.0; var at = 0
        for (i in 0..255) { a += c[i]; if (a == 0) continue; val b = v.size - a; if (b == 0) break; s += i.toDouble() * c[i]; val q = s / a - (sum - s) / b; val z = a.toDouble() * b * q * q; if (z > best) { best = z; at = i } }; return at }
}

/** The day that many apps write into the name of a file. */
object DateName {
    private val DAY = Regex("(?<!\\d)((?:19|20)\\d\\d)([-_.]?)(0[1-9]|1[0-2])\\2(0[1-9]|[12]\\d|3[01])(?:(?:[-_. T]| at )*([01]\\d|2[0-3])[-_.:h]?([0-5]\\d)[-_.:m]?([0-5]\\d)\\d{0,3}(?!\\d)|(?!\\d))")
    private val MILLIS = Regex("(?<!\\d)(1\\d{12})(?!\\d)")
    val first: Long = GregorianCalendar(1995, 0, 1).timeInMillis
    fun sane(t: Long, now: Long = System.currentTimeMillis()) = t in first..now + 86_400_000L
    /** null when the name tells no day; without a clock time it is noon */
    fun of(name: String, now: Long = System.currentTimeMillis()): Long? { for (m in DAY.findAll(name)) { val g = m.groupValues; val c = GregorianCalendar(); c.clear(); c.isLenient = false; try { c.set(g[1].toInt(), g[3].toInt() - 1, g[4].toInt(), g[5].toIntOrNull() ?: 12, g[6].toIntOrNull() ?: 0, g[7].toIntOrNull() ?: 0); val t = c.timeInMillis; if (sane(t, now)) return t } catch (_: Exception) { } }
        val t = MILLIS.find(name)?.groupValues?.get(1)?.toLongOrNull() ?: return null; return t.takeIf { it > 1_100_000_000_000L && sane(it, now) } }
    fun year(t: Long) = Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.YEAR)
    /**
     * A better day for a file, or null when its own is fine. [own]: the picture itself says when it was taken; that is believed unless it is
     * plainly nonsense. A file without such a word shows the day on which it was last copied, and there the name knows better.
     */
    fun better(name: String, taken: Long, own: Boolean, now: Long = System.currentTimeMillis()): Long? { val odd = !sane(taken, now) || taken < first; if (own && !odd) return null; val t = of(name, now) ?: return null; return t.takeIf { odd || abs(it - taken) > 36 * 3_600_000L } }
    fun odd(taken: Long, now: Long = System.currentTimeMillis()) = !sane(taken, now)
}
