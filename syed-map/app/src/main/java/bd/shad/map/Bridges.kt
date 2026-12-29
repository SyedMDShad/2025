package bd.shad.map

import bd.shad.map.route.LL
import bd.shad.map.route.Travel
import bd.shad.map.route.closest
import org.json.JSONArray

/** A long bridge, a car ferry or a ghat, with its length and toll where it is known (assets/bridges.json, made by data/bridges.py). */
class Bridge(val kind: Int, val en: String, val bn: String, val at: LL, val meters: Int, val car: Int, val bike: Int) {
    val icon get() = if (kind == 0) "bridge" else "wave"
    /** the great ones show on the whole country, the others from close by */
    val great get() = kind == 2 && meters > 0 || kind == 0 && meters >= 900
    fun toll(t: Travel) = when (t) { Travel.CAR -> car; Travel.BIKE -> bike; else -> 0 }
}

object Bridges {
    private var kept: List<Bridge>? = null
    fun parse(s: String): List<Bridge> { val a = JSONArray(s); return (0 until a.length()).map { a.getJSONArray(it) }.map { Bridge(it.getInt(0), it.getString(1), it.getString(2), LL(it.getDouble(3), it.getDouble(4)), it.getInt(5), it.getInt(6), it.getInt(7)) } }
    @Synchronized fun all(): List<Bridge> = kept ?: parse(MapApp.app.assets.open("bridges.json").use { it.readBytes().decodeToString() }).also { kept = it }

    /** the bridges with a toll that a way goes over */
    fun tolls(points: List<LL>, t: Travel, all: List<Bridge> = all()): List<Bridge> = all.filter { it.toll(t) > 0 }.filter { b ->
        (1 until points.size).any { i -> val p = points[i - 1]; val q = points[i]
            b.at.lat > minOf(p.lat, q.lat) - 0.004 && b.at.lat < maxOf(p.lat, q.lat) + 0.004 && b.at.lon > minOf(p.lon, q.lon) - 0.004 && b.at.lon < maxOf(p.lon, q.lon) + 0.004 && closest(b.at, p, q).second < 150 } }
}

/** What a trip with several stops needs to know. No Android in it. */
object StopMath {
    /** metres of each piece: start to the first stop, and so on to the goal */
    fun legs(points: List<LL>, stops: List<LL>): List<Double> {
        val at = DoubleArray(points.size); for (i in 1 until points.size) at[i] = at[i - 1] + bd.shad.map.route.distance(points[i - 1], points[i])
        val cuts = ArrayList<Double>(); var from = 1
        for (s in stops) { var best = Double.MAX_VALUE; var where = cuts.lastOrNull() ?: 0.0; var no = from
            for (i in from until points.size) { val (t, off) = closest(s, points[i - 1], points[i]); if (off < best - 1) { best = off; where = at[i - 1] + (at[i] - at[i - 1]) * t; no = i } }
            cuts += where; from = no }
        val all = listOf(0.0) + cuts + (at.lastOrNull() ?: 0.0); return (1 until all.size).map { maxOf(0.0, all[it] - all[it - 1]) }
    }

    /** the shortest order of the stops; the start and the goal stay. By straight lines, which is close enough to put them in order */
    fun order(a: LL, stops: List<LL>, b: LL): List<Int> {
        var best = stops.indices.toList(); var least = Double.MAX_VALUE
        fun go(done: List<Int>, d: Double) { if (d >= least) return; val here = if (done.isEmpty()) a else stops[done.last()]
            if (done.size == stops.size) { val e = d + bd.shad.map.route.distance(here, b); if (e < least) { least = e; best = done }; return }
            for (i in stops.indices) if (i !in done) go(done + i, d + bd.shad.map.route.distance(here, stops[i])) }
        go(emptyList(), 0.0); return best
    }
}
