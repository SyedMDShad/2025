package bd.shad.map.tools

import bd.shad.map.route.LL
import bd.shad.map.route.distance
import java.io.File
import kotlin.math.abs

/** One point of a trip: seconds since its start, the place, km/h. */
class Pt(val t: Int, val at: LL, val v: Float)

/**
 * The way of a trip, written while it goes on: a point when he moved 15 m or his speed changed, at most every 3 seconds.
 * One line "seconds latitude longitude km/h", the first line "start-in-milliseconds kind". An hour takes about 25 KB.
 * Lines are kept in memory and written once a minute, so the disk sleeps.
 */
class PathLog(private val file: File, val start: Long, kind: String) {
    private val sb = StringBuilder("$start $kind\n")
    private var last: Pt? = null
    private var wrote = 0L
    var points = 0; private set

    fun add(time: Long, lat: Double, lon: Double, kmh: Double) {
        val t = ((time - start) / 1000).toInt()
        val p = last
        if (t < 0 || p != null && (t - p.t < 3 || distance(p.at, LL(lat, lon)) < 15 && (abs(p.v - kmh) < 8 || t - p.t < 10))) return
        last = Pt(t, LL(lat, lon), kmh.toFloat())
        points++
        sb.append(t).append(' ').append(Math.round(lat * 1e6)).append(' ').append(Math.round(lon * 1e6)).append(' ').append(Math.round(kmh)).append('\n')
        if (time - wrote > 60_000) { wrote = time; flush() }
    }

    fun flush() {
        if (sb.isEmpty()) return
        runCatching { file.parentFile?.mkdirs(); file.appendText(sb.toString()); sb.clear() }
    }
}

object Paths {
    class Read(val start: Long, val kind: String, val points: List<Pt>)

    fun read(f: File): Read? = runCatching { f.useLines { parse(it) } }.getOrNull()

    fun parse(lines: Sequence<String>): Read? {
        var start = 0L
        var kind = ""
        val out = ArrayList<Pt>()
        for (l in lines) {
            val p = l.split(' ')
            if (start == 0L) {
                start = p[0].toLongOrNull() ?: return null
                kind = p.drop(1).joinToString(" ")
                continue
            }
            // the last line can be half written when the phone went off
            if (p.size < 4) continue
            val t = p[0].toIntOrNull() ?: continue
            val a = p[1].toLongOrNull() ?: continue
            val b = p[2].toLongOrNull() ?: continue
            val at = LL(a / 1e6, b / 1e6)
            if (at.lat !in 20.0..27.0 || at.lon !in 87.0..93.5 || out.isNotEmpty() && t <= out.last().t) continue
            out += Pt(t, at, p[3].toFloatOrNull() ?: 0f)
        }
        return if (start > 0) Read(start, kind, out) else null
    }

    fun length(p: List<Pt>): Double { var d = 0.0; for (i in 1 until p.size) d += distance(p[i - 1].at, p[i].at); return d }

    /** seconds in which he moved: pieces slower than a slow walk don't count */
    fun moving(p: List<Pt>): Long { var s = 0L; for (i in 1 until p.size) { val t = p[i].t - p[i - 1].t; if (distance(p[i - 1].at, p[i].at) / t > 0.5) s += t }; return s }

    /** the place at second [t], between two points */
    fun at(p: List<Pt>, t: Double): Pair<LL, Float> {
        if (p.isEmpty()) return LL(23.75, 90.4) to 0f
        var lo = 0; var hi = p.size - 1
        if (t <= p[0].t) return p[0].at to p[0].v
        if (t >= p[hi].t) return p[hi].at to p[hi].v
        while (hi - lo > 1) { val m = (lo + hi) / 2; if (p[m].t <= t) lo = m else hi = m }
        val q = (t - p[lo].t) / (p[hi].t - p[lo].t)
        return bd.shad.map.route.between(p[lo].at, p[hi].at, q) to (p[lo].v + (p[hi].v - p[lo].v) * q).toFloat()
    }
}
