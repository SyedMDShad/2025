package bd.shad.map.tools

import bd.shad.map.route.LL
import bd.shad.map.route.between
import bd.shad.map.route.distance
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** One saved trip as the tools see it. [a], [b]: where it began and ended; trips from before version 1.4 don't know. */
class Journey(
    val id: Long, val start: Long, val end: Long, val mode: String, val dist: Double, val top: Double, val moving: Long,
    val a: LL?, val b: LL?, val nameA: String, val nameB: String, val notes: String, val path: Boolean, val guided: Boolean, val costs: Map<String, Int>
) {
    val minutes get() = (end - start) / 60000.0
    val avg get() = if (moving > 0) dist / moving * 3.6 else 0.0
    val cost get() = costs.values.sum()
    fun local(z: ZoneId): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(start), z)
}

/** Everything that the trip tools work out. No Android in it (tested by TripTest.kt). */
object TripMath {
    val COSTS = listOf("fare" to "Fare", "fuel" to "Fuel", "toll" to "Toll", "food" to "Food", "other" to "Other")

    /** Trips between the same two places, in the same direction. The newest names win. */
    class Way(val trips: List<Journey>) {
        val name get() = trips.last().let { "${it.nameA} to ${it.nameB}" }
        val a get() = trips.last().a!!
        val b get() = trips.last().b!!
        val usual get() = median(trips.map { it.minutes })
        val best get() = trips.minByOrNull { it.minutes }!!
        val worst get() = trips.maxByOrNull { it.minutes }!!
        /** median minutes of the trips that began in each hour of the day; null = none did */
        fun hours(z: ZoneId): List<Double?> { val g = trips.groupBy { it.local(z).hour }; return (0..23).map { h -> g[h]?.let { l -> median(l.map { it.minutes }) } } }
    }

    fun median(l: List<Double>): Double { if (l.isEmpty()) return 0.0; val s = l.sorted(); val m = s.size / 2; return if (s.size % 2 == 1) s[m] else (s[m - 1] + s[m]) / 2 }

    /** Ends within 800 m are the same place. Rides on foot are not mixed with the others. The way made most often comes first. */
    fun ways(all: List<Journey>, near: Double = 800.0): List<Way> {
        val out = ArrayList<ArrayList<Journey>>()
        for (t in all.sortedBy { it.start }) {
            val a = t.a ?: continue; val b = t.b ?: continue
            if (t.dist < 500 || distance(a, b) < near) continue
            val g = out.firstOrNull { w -> val f = w[0]; (f.mode == "Walk") == (t.mode == "Walk") && distance(f.a!!, a) < near && distance(f.b!!, b) < near }
            if (g != null) g += t else out += arrayListOf(t)
        }
        return out.sortedWith(compareByDescending<ArrayList<Journey>> { it.size }.thenByDescending { it.last().start }).map { Way(it) }
    }

    /** The hours that take much longer than the quick ones: from, to (the hour after the last) and how many minutes more. */
    class Rush(val from: Int, val to: Int, val more: Int)

    fun rush(hours: List<Double?>): Rush? {
        val known = hours.filterNotNull()
        if (known.size < 3) return null
        val base = known.sorted().take(maxOf(1, known.size / 3)).average()
        fun bad(h: Int) = hours[h].let { it != null && it >= base * 1.35 && it - base >= 8 }
        var best: Rush? = null
        var h = 0
        while (h < 24) {
            if (!bad(h)) { h++; continue }
            var e = h
            // an hour without a trip between two slow ones belongs to them
            while (e < 24 && (bad(e) || hours[e] == null && e + 1 < 24 && bad(e + 1))) e++
            val m = (h until e).mapNotNull { hours[it] }.average() - base
            val b = best
            if (b == null || m * (e - h) > b.more * (b.to - b.from)) best = Rush(h, e, Math.round(m / 5).toInt() * 5)
            h = e
        }
        return best?.takeIf { it.more >= 5 }
    }

    /** A piece of the way where time is lost: between two places, how many minutes more than on a good day, and in which hours. */
    class Slow(val a: LL, val b: LL, val more: Int, val hours: List<Int>) {
        val from get() = hours.first(); val to get() = hours.last() + 1
        /** the hours in one piece each: from, to */
        fun spans(): List<Pair<Int, Int>> { val o = ArrayList<Pair<Int, Int>>(); for (h in hours) { val l = o.lastOrNull(); if (l != null && h <= l.second + 1) o[o.size - 1] = l.first to h + 1 else o += h to h + 1 }; return o }
    }

    /**
     * Cuts the way into pieces of about a kilometre and compares how long each trip needed for them.
     * Needs three trips with their way on the phone.
     */
    fun slow(paths: List<Pair<Journey, List<Pt>>>, z: ZoneId, most: Int = 3): List<Slow> {
        val ok = paths.filter { it.second.size > 5 }
        if (ok.size < 3) return emptyList()
        val lead = ok.sortedBy { it.first.dist }[ok.size / 2].second
        val total = Paths.length(lead)
        val n = (total / 1000).toInt().coerceIn(2, 80)
        val marks = marks(lead, n)
        val times = ok.mapNotNull { (j, p) -> cross(p, marks)?.let { j.local(z).hour to it } }
        if (times.size < 3) return emptyList()
        class Piece(val more: Double, val hours: Set<Int>)
        val pieces = (0 until n).map { i ->
            val t = times.map { (h, c) -> h to (c[i + 1] - c[i]) / 60.0 }
            val good = t.map { it.second }.sorted().take(maxOf(1, t.size / 3)).average()
            val late = t.filter { it.second > good * 1.5 && it.second - good > 1 }
            Piece(if (late.size * 4 >= t.size) median(late.map { it.second }) - good else 0.0, late.map { it.first }.toSet())
        }
        val out = ArrayList<Slow>()
        var i = 0
        while (i < n) {
            if (pieces[i].more < 1) { i++; continue }
            var e = i
            while (e < n && pieces[e].more >= 1) e++
            val h = (i until e).flatMap { pieces[it].hours }.toSortedSet()
            out += Slow(marks[i], marks[e], Math.round((i until e).sumOf { pieces[it].more }).toInt(), h.toList())
            i = e
        }
        return out.filter { it.more >= 2 }.sortedByDescending { it.more }.take(most)
    }

    /** n + 1 places at equal distances along a way */
    fun marks(p: List<Pt>, n: Int): List<LL> {
        val total = Paths.length(p)
        val out = arrayListOf(p[0].at)
        var d = 0.0
        var i = 1
        for (k in 1 until n) {
            val want = total * k / n
            while (i < p.size) { val s = distance(p[i - 1].at, p[i].at); if (d + s >= want) { out += between(p[i - 1].at, p[i].at, if (s > 0) (want - d) / s else 0.0); break }; d += s; i++ }
        }
        while (out.size < n) out += p.last().at
        out += p.last().at
        return out
    }

    /** second at which a trip passed each mark; null when it took another road */
    fun cross(p: List<Pt>, marks: List<LL>): DoubleArray? {
        val out = DoubleArray(marks.size)
        var from = 0
        var missed = 0
        for ((k, m) in marks.withIndex()) {
            var best = Double.MAX_VALUE; var at = -1; var sec = 0.0
            var i = maxOf(from, 1)
            while (i < p.size) {
                val (q, off) = bd.shad.map.route.closest(m, p[i - 1].at, p[i].at)
                if (off < best) { best = off; at = i; sec = p[i - 1].t + (p[i].t - p[i - 1].t) * q }
                else if (best < 120 && off > best + 1200) break
                i++
            }
            if (best > 300) { if (++missed > marks.size / 8 + 1) return null; out[k] = -1.0 } else { out[k] = sec; from = at }
        }
        if (out[0] < 0) out[0] = p[0].t.toDouble()
        if (out.last() < 0) out[out.size - 1] = p.last().t.toDouble()
        // a mark that was missed: between its neighbours
        for (k in 1 until out.size) if (out[k] < 0) { val e = (k until out.size).first { out[it] >= 0 }; out[k] = out[k - 1] + (out[e] - out[k - 1]) / (e - k + 1) }
        for (k in 1 until out.size) if (out[k] < out[k - 1]) out[k] = out[k - 1]
        return out
    }

    /** Sums of a time: trips, metres, minutes, taka. */
    class Sum(val trips: Int, val dist: Double, val minutes: Double, val cost: Int)
    fun sum(l: List<Journey>) = Sum(l.size, l.sumOf { it.dist }, l.sumOf { it.minutes }, l.sumOf { it.cost })
    fun between(all: List<Journey>, from: LocalDate, to: LocalDate, z: ZoneId) = all.filter { it.local(z).toLocalDate().let { d -> !d.isBefore(from) && !d.isAfter(to) } }
}
