package bd.shad.pods

import android.content.Context
import java.io.File

/** Battery readings over time, one line per change: time,left,right,case (-1 = unknown). */
object History {
    data class Point(val t: Long, val l: Int, val r: Int, val c: Int)

    private var last: Point? = null
    private const val KEEP_MS = 120L * 24 * 3600 * 1000

    private fun file(ctx: Context) = File(ctx.filesDir, "battery_history.csv")

    fun add(ctx: Context, s: PodsState) {
        if (s.demo || !s.hasData || !Store(ctx).history) return
        // Only readings the AirPods sent just now: an old value kept on screen is not a new point in the chart.
        val now = System.currentTimeMillis()
        fun v(b: Batt) = if (b.fresh(now)) b.level ?: -1 else -1
        val p = Point(now, v(s.left), v(s.right), v(s.case))
        if (p.l < 0 && p.r < 0 && p.c < 0) return
        val l = last
        if (l != null && l.l == p.l && l.r == p.r && l.c == p.c && p.t - l.t < 30 * 60_000) return
        last = p
        runCatching { file(ctx).appendText("${p.t},${p.l},${p.r},${p.c}\n") }
    }

    fun read(ctx: Context, sinceMs: Long): List<Point> {
        val f = file(ctx)
        if (!f.exists()) return emptyList()
        val now = System.currentTimeMillis()
        val out = ArrayList<Point>()
        var old = 0
        f.forEachLine { line ->
            val a = line.split(",")
            if (a.size == 4) {
                val p = runCatching { Point(a[0].toLong(), a[1].toInt(), a[2].toInt(), a[3].toInt()) }.getOrNull()
                if (p != null) { if (now - p.t > KEEP_MS) old++ else if (p.t >= now - sinceMs) out.add(p) }
            }
        }
        if (old > 200) trim(ctx)
        return out
    }

    private fun trim(ctx: Context) = runCatching {
        val now = System.currentTimeMillis()
        val keep = file(ctx).readLines().filter { l -> l.substringBefore(",").toLongOrNull()?.let { now - it <= KEEP_MS } == true }
        file(ctx).writeText(keep.joinToString("\n", postfix = if (keep.isEmpty()) "" else "\n"))
    }

    fun demo(): List<Point> {
        val now = System.currentTimeMillis()
        val out = ArrayList<Point>()
        var l = 100.0; var c = 90.0
        for (i in 0 until 48) {
            val t = now - (47 - i) * 30 * 60_000L
            if (i % 16 < 10) { l -= 5.5 } else { l = (l + 18).coerceAtMost(100.0); c -= 6 }
            l = l.coerceIn(5.0, 100.0)
            out.add(Point(t, l.toInt(), (l - 3).toInt().coerceAtLeast(0), c.toInt().coerceAtLeast(0)))
        }
        return out
    }

    fun clear(ctx: Context) { runCatching { file(ctx).delete() }; last = null }
}
