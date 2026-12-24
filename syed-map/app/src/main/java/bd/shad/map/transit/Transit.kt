package bd.shad.map.transit

import bd.shad.map.find.TextKey
import bd.shad.map.route.LL
import bd.shad.map.route.distance
import org.json.JSONArray
import org.json.JSONObject
import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

enum class Ride { BUS, METRO, TRAIN }

class Stop(val id: Int, val en: String, val bn: String, val ride: Ride, val at: LL?) {
    fun name(english: Boolean) = if (english || bn.isEmpty()) en else bn
}

class BusLine(val no: Int, val en: String, val bn: String, val stops: List<Int>)
class ChartLine(val code: String, val name: String, val stops: List<Int>, val km: DoubleArray, val fare: IntArray)
class NewStop(val name: String, val stop: Int)
class NewBus(val name: String, val company: String, val type: String, val km: Double, val stops: List<NewStop>, val date: String)

/** Minutes are counted from midnight of the day the train starts, so they pass 1440 after midnight. -1 = not known. */
class Train(val name: String, val number: String, val off: String, val stops: IntArray, val times: IntArray)

class Metro(
    val stops: List<Int>, val fares: List<List<Int?>>, val fareRule: String, val fareMissing: String,
    val hours: List<Pair<String, String>>, val hoursSource: String, val rules: List<String>, val timetable: List<MetroDay>
)

/** From one minute of the day to another a train leaves the first station about every [gap] minutes. */
class Every(val from: Int, val to: Int, val gap: Int)

/** Metro times of one kind of day, for the weekdays [on] (0 = Sunday). [down] leaves the first station of the list, [up] the last one. */
class MetroDay(val label: String, val on: List<Int>, val down: List<Every>, val up: List<Every>)

/** Something new that people should know, with who says it. */
class News(val title: String, val text: String, val source: String)

class Service(
    val id: String, val category: String, val title: String, val about: String, val url: String,
    val steps: List<String>, val papers: List<String>, val fees: List<Pair<String, String>>, val helpline: String, val source: String
)

class Fare(val tk: Int, val km: Double, val exact: Boolean)

/** One ride of a trip. [names] are the buses that all do the same part of the way. */
class Leg(
    val ride: Ride, val names: List<String>, val lines: List<Int>, val from: Stop, val to: Stop, val between: Int,
    val path: List<Stop>, val fare: Fare?, val train: Train? = null, val leaves: Int = -1, val arrives: Int = -1
)

class Trip(val legs: List<Leg>, val walkTo: Double, val walkFrom: Double, val cost: Double)

/** A train between two stations: [day] is how many days after the asked day it leaves (0 = that day). */
class Departure(val train: Train, val from: Stop, val to: Stop, val leaves: Int, val arrives: Int, val runs: Boolean)

/** Buses, metro and trains, with their stops. Reads one file of the app and needs no internet. */
class Transit(text: String) {
    private val o = JSONObject(text)
    val checked: String = o.getString("checked")
    /** Goes up with every change of the lists. */
    val version: Int = o.getInt("version")
    val stops: List<Stop> = o.getJSONArray("stops").arrays().mapIndexed { i, a ->
        Stop(i, a.getString(0), a.getString(1), Ride.entries[a.getInt(2)], if (a.length() > 4) LL(a.getDouble(3), a.getDouble(4)) else null)
    }
    val buses: List<BusLine> = o.getJSONArray("bus").arrays().mapIndexed { i, a -> BusLine(i, a.getString(0), a.getString(1), a.getJSONArray(2).ints()) }
    val chart: List<ChartLine> = o.getJSONArray("chart").arrays().map { a ->
        val s = a.getJSONArray(2).arrays()
        ChartLine(a.getString(0), a.getString(1), s.map { it.getInt(0) }, DoubleArray(s.size) { s[it].getDouble(1) }, IntArray(s.size) { if (s[it].isNull(2)) -1 else s[it].getInt(2) })
    }
    val newBuses: List<NewBus> = o.getJSONArray("newbus").objects().map { n ->
        NewBus(n.getString("name"), n.getString("company"), n.getString("type"), n.getDouble("km"), n.getJSONArray("stops").arrays().map { NewStop(it.getString(0), it.getInt(1)) }, n.getString("date"))
    }
    val trains: List<Train> = o.getJSONArray("trains").arrays().map { a ->
        val c = a.getJSONArray(3).arrays()
        Train(a.getString(0), a.getString(1), a.getString(2), IntArray(c.size) { c[it].getInt(0) }, IntArray(c.size) { c[it].getInt(1) })
    }
    val trainText: String = o.getString("trainText")
    val trainNews: List<News> = news("trainNews")
    val busNews: List<News> = news("busNews")
    val busText: Map<String, String> = o.getJSONObject("busText").let { b -> b.keys().asSequence().associateWith { b.getString(it) } }
    val metro: Metro = o.getJSONObject("metro").let { m ->
        val f = m.getJSONArray("fares").arrays().map { r -> (0 until r.length()).map { if (r.isNull(it)) null else r.getInt(it) } }
        Metro(m.getJSONArray("stops").ints(), f, m.getString("fareRule"), m.getString("fareMissing"),
            m.getJSONArray("hours").arrays().map { it.getString(0) to it.getString(1) }, m.getString("hoursSource"), m.getJSONArray("rules").strings(),
            m.getJSONArray("timetable").arrays().map { d ->
                fun every(i: Int) = d.getJSONArray(i).arrays().map { Every(it.getInt(0), it.getInt(1), it.getInt(2)) }
                MetroDay(d.getString(0), d.getJSONArray(1).ints(), every(2), every(3))
            })
    }
    val services: List<Service> = o.getJSONArray("services").objects().map { s ->
        Service(s.getString("id"), s.getString("category"), s.getString("title"), s.getString("description"), s.optString("url"),
            s.getJSONArray("steps").strings(), s.getJSONArray("documents").strings(),
            s.getJSONArray("fees").objects().map { it.getString("item") to it.getString("tk") }, s.optString("helpline"), s.optString("source"))
    }
    val helplines: List<Pair<String, String>> = o.getJSONArray("helplines").objects().map { it.getString("number") to it.getString("purpose") }

    private fun news(k: String) = o.getJSONArray(k).arrays().map { News(it.getString(0), it.getString(1), it.getString(2)) }

    private val busAt: Array<MutableList<Int>> = Array(stops.size) { ArrayList() }
    private val trainAt: Array<MutableList<Int>> = Array(stops.size) { ArrayList() }

    /** Stops of another kind of ride, or another name, that are a short walk away. */
    private val beside: Array<List<Pair<Int, Double>>>

    init {
        for (b in buses) for (s in b.stops.distinct()) busAt[s].add(b.no)
        trains.forEachIndexed { i, t -> for (s in t.stops) trainAt[s].add(i) }
        val city = stops.filter { it.ride != Ride.TRAIN && it.at != null }
        beside = Array(stops.size) { i ->
            val a = stops[i]
            if (a.ride == Ride.TRAIN || a.at == null) emptyList()
            else city.filter { it.id != i && distance(a.at, it.at!!) < 400 }.map { it.id to distance(a.at, it.at!!) }
        }
    }

    // ---------------------------------------------------------------- search
    private val keys = stops.map { s -> (TextKey.norm(s.en + " " + (ALSO[s.en] ?: "")).split(' ') + TextKey.norm(s.bn).split(' ')).filter { it.isNotEmpty() }.map { it to TextKey.key(it) } }

    /** Stops whose name begins like the words typed, in Bangla or English. Empty text gives them all by name. */
    fun find(text: String, ride: Ride): List<Stop> {
        val all = stops.filter { it.ride == ride && usable(it) }
        val q = TextKey.norm(text).split(' ').filter { it.isNotEmpty() }
        if (q.isEmpty()) return all.sortedBy { it.en }
        return all.mapNotNull { s ->
            var worst = 0
            for (w in q) {
                val k = TextKey.key(w)
                val best = keys[s.id].minOfOrNull { (n, nk) ->
                    when {
                        n == w -> 0
                        n.startsWith(w) -> 1
                        k.length > 1 && nk == k -> 2
                        k.length > 1 && nk.startsWith(k) -> 3
                        else -> 9
                    }
                } ?: 9
                worst = max(worst, best)
            }
            if (worst == 9) null else s to worst
        }.sortedWith(compareBy({ it.second }, { it.first.en.length }, { it.first.en })).map { it.first }
    }

    private fun usable(s: Stop) = s.ride != Ride.BUS || busAt[s.id].isNotEmpty() || onChart[s.id]

    private val onChart = BooleanArray(stops.size).also { b -> for (c in chart) for (s in c.stops) b[s] = true }

    fun nearest(p: LL, ride: Ride): Stop? = stops.filter { it.ride == ride && it.at != null }.minByOrNull { distance(p, it.at!!) }

    // ---------------------------------------------------------------- fares
    private val roads: Array<ArrayList<Pair<Int, Double>>> = Array(stops.size) { ArrayList<Pair<Int, Double>>() }.also { g ->
        for (r in chart) for (i in 1 until r.stops.size) {
            val a = r.stops[i - 1]
            val b = r.stops[i]
            val d = abs(r.km[i] - r.km[i - 1])
            if (a != b) {
                g[a].add(b to d)
                g[b].add(a to d)
            }
        }
    }

    private val kmOf = HashMap<Int, DoubleArray>()

    @Synchronized private fun roadKm(from: Int): DoubleArray = kmOf.getOrPut(from) {
        val dist = DoubleArray(stops.size) { Double.MAX_VALUE }
        val q = PriorityQueue<Pair<Int, Double>>(compareBy { it.second })
        dist[from] = 0.0
        q.add(from to 0.0)
        while (q.isNotEmpty()) {
            val (n, d) = q.poll()!!
            if (d > dist[n]) continue
            for ((m, w) in roads[n]) if (d + w < dist[m]) {
                dist[m] = d + w
                q.add(m to d + w)
            }
        }
        dist
    }

    private fun kmFare(km: Double) = max(10, floor(km * 2.70 + 0.5 + 1e-9).toInt())

    /** The BRTA fare. Exact when one chart route has both stops, else worked out from the road distance at the same rate. */
    fun busFare(a: Int, b: Int): Fare? {
        if (a == b) return null
        var best: Fare? = null
        for (r in chart) {
            val i = r.stops.indexOf(a)
            val j = r.stops.indexOf(b)
            if (i < 0 || j < 0) continue
            val km = abs(r.km[j] - r.km[i])
            val first = min(i, j)
            val tk = if (first == 0 && r.fare[max(i, j)] > 0) r.fare[max(i, j)] else kmFare(km)
            if (best == null || tk < best.tk) best = Fare(tk, km, true)
        }
        if (best != null) return best
        val d = roadKm(a)[b]
        return if (d == Double.MAX_VALUE) null else Fare(kmFare(d), d, false)
    }

    fun metroFare(a: Int, b: Int): Int? {
        val i = metro.stops.indexOf(a)
        val j = metro.stops.indexOf(b)
        return if (i < 0 || j < 0 || i == j) null else metro.fares[i][j] ?: metro.fares[j][i]
    }

    // ---------------------------------------------------------------- one kind of ride
    /** Buses of the companies' own lists that stop at both places, those with fewer stops between them first. */
    fun busesBetween(a: Int, b: Int): List<Pair<BusLine, Int>> = busAt[a].filter { it in busAt[b] }.map { buses[it] }
        .map { it to closestPair(it.stops, a, b).let { (i, j) -> abs(i - j) } }.sortedWith(compareBy({ it.second }, { it.first.no }))

    fun newBusesBetween(a: Int, b: Int): List<NewBus> = newBuses.filter { n -> n.stops.any { it.stop == a } && n.stops.any { it.stop == b } }
    fun chartBetween(a: Int, b: Int): List<ChartLine> = chart.filter { a in it.stops && b in it.stops }

    private fun closestPair(l: List<Int>, a: Int, b: Int): Pair<Int, Int> {
        var best = 0 to l.size
        for (i in l.indices) if (l[i] == a) for (j in l.indices) if (l[j] == b && abs(i - j) < abs(best.first - best.second)) best = i to j
        return best
    }

    /** Trains from [a] to [b], in the order they leave after [now] (minutes of today, [weekday] 0 = Sunday). */
    fun trainsBetween(a: Int, b: Int, now: Int, weekday: Int): List<Departure> = trainAt[a].mapNotNull { departure(trains[it], a, b, weekday) }
        .sortedBy { (it.leaves % 1440 - now + 1440) % 1440 }

    /** Every train that leaves from [a], in the order they leave after [now]. */
    fun trainsFrom(a: Int, now: Int, weekday: Int): List<Departure> = trainAt[a].mapNotNull { n ->
        val t = trains[n]
        if (t.stops.last() == a) null else departure(t, a, t.stops.last(), weekday)
    }.sortedBy { (it.leaves % 1440 - now + 1440) % 1440 }

    /** Buses that stop at [a], by their names. */
    fun busesAt(a: Int): List<BusLine> = busAt[a].map { buses[it] }

    private fun departure(t: Train, a: Int, b: Int, weekday: Int): Departure? {
        val i = t.stops.indexOf(a)
        val j = t.stops.indexOf(b)
        if (i < 0 || j <= i || t.times[i] < 0) return null
        // The weekly holiday counts for the day the train starts, which can be the day before it stops here
        val startDay = Math.floorMod(weekday - t.times[i] / 1440, 7)
        return Departure(t, stops[a], stops[b], t.times[i], t.times[j], DAYS[startDay] != t.off)
    }

    // ---------------------------------------------------------------- a whole trip
    /** Buses and metro for a trip inside and around Dhaka, with at most one change. */
    fun city(a: LL, b: LL): List<Trip> {
        if (distance(a, b) < 700) return emptyList()
        fun near(p: LL, m: Double) = stops.filter { it.ride != Ride.TRAIN && it.at != null && usable(it) && distance(p, it.at) < m }.map { it.id to distance(p, it.at!!) }
        var from = near(a, 1300.0)
        var to = near(b, 1300.0)
        if (from.isEmpty()) from = near(a, 3000.0)
        if (to.isEmpty()) to = near(b, 3000.0)
        if (from.isEmpty() || to.isEmpty()) return emptyList()
        val all = HashMap<String, Found>()
        fun keep(f: Found) {
            val k = f.key()
            val old = all[k]
            if (old == null || f.cost < old.cost) all[k] = f
        }
        val ends = to.toMap()
        // Lines that reach the goal: for each stop on them, the best way on
        for ((s, walk) in from) for (l in linesAt(s)) {
            val at = l.at(s)
            for (i in at) for (j in l.stops.indices) {
                if (j == i) continue
                val t = l.stops[j]
                val first = Part(l, i, j)
                val c1 = walkCost(walk) + first.cost()
                ends[t]?.let { keep(Found(listOf(first), walk, it, c1 + walkCost(it))) }
            }
        }
        val direct = all.values.minOfOrNull { it.cost } ?: Double.MAX_VALUE
        // One change. Only looked for where it can beat the direct rides by a good deal
        val limit = min(direct - 6, 200.0)
        val goal = HashMap<Int, ArrayList<Triple<Part, Double, Double>>>()
        for ((e, walk) in to) for (l in linesAt(e)) for (j in l.at(e)) for (i in l.stops.indices) if (i != j) {
            val p = Part(l, i, j)
            goal.getOrPut(l.stops[i]) { ArrayList() }.add(Triple(p, walk, p.cost() + walkCost(walk)))
        }
        for (g in goal.values) {
            g.sortBy { it.third }
            while (g.size > 12) g.removeAt(g.size - 1)
        }
        for ((s, walk) in from) for (l in linesAt(s)) for (i in l.at(s)) for (j in l.stops.indices) {
            if (j == i) continue
            val first = Part(l, i, j)
            val c1 = walkCost(walk) + first.cost()
            if (c1 > limit) continue
            for ((x, w) in listOf(l.stops[j] to 0.0) + beside[l.stops[j]]) for ((p, walk2, c2) in goal[x] ?: continue) {
                if (p.line === l || p.line.metro && l.metro) continue
                val c = c1 + c2 + walkCost(w) + 6
                if (c < limit) keep(Found(listOf(first, p), walk, walk2, c))
            }
        }
        // The buses that do the same ride become one line on the screen
        val groups = all.values.groupBy { f -> f.parts.joinToString("|") { "${it.line.metro}:${it.line.stops[it.i]}:${it.line.stops[it.j]}" } }
        val trips = groups.values.map { g ->
            val best = g.minByOrNull { it.cost }!!
            Trip(best.parts.mapIndexed { n, p -> leg(p, g.map { it.parts[n].line }.distinct()) }, best.walk, best.walk2, best.cost)
        }.sortedBy { it.cost }
        // Not five times the same bus from the next stop: a new trip has to bring something new
        val out = ArrayList<Trip>()
        val seen = HashSet<String>()
        val firsts = HashMap<String, Int>()
        val direct1 = trips.firstOrNull { it.legs.size == 1 }
        for (t in trips) {
            if (t !== direct1 && (out.size == 6 || out.isNotEmpty() && t.cost > out[0].cost * 1.8 + 10)) continue
            val start = t.legs[0].names.first()
            if (t !== direct1 && (firsts[start] ?: 0) >= 2) continue
            val names = t.legs.joinToString(">") { l -> if (l.ride == Ride.METRO) "metro" else l.names.first() }
            val news = t.legs.flatMap { l -> if (l.ride == Ride.METRO) listOf("metro") else l.names }.toSet()
            if (names in seen || out.any { o -> o.legs.size <= t.legs.size && o.legs.flatMap { l -> if (l.ride == Ride.METRO) listOf("metro") else l.names }.containsAll(news) }) continue
            seen.add(names)
            firsts[start] = (firsts[start] ?: 0) + 1
            out.add(t)
        }
        return out
    }

    private class CityLine(val no: Int, val metro: Boolean, val stops: List<Int>) {
        fun at(s: Int) = stops.indices.filter { stops[it] == s }
    }

    private val cityLines = buses.map { CityLine(it.no, false, it.stops) }
    private val metroLine = CityLine(-1, true, metro.stops)
    private fun linesAt(s: Int): List<CityLine> = if (stops[s].ride == Ride.METRO) listOf(metroLine) else busAt[s].map { cityLines[it] }

    private inner class Part(val line: CityLine, val i: Int, val j: Int) {
        /** About how many minutes, only to put the trips in order. It is never shown. */
        fun cost(): Double {
            val n = abs(j - i)
            if (line.metro) return 7 + n * 2.2
            val c = along[line.no]
            return 9 + abs(c[j] - c[i]) / 1000 / 11.0 * 60
        }
    }

    /** Metres from the first stop, in straight pieces. A stop with no position counts as a common hop. */
    private val along = buses.map { b ->
        DoubleArray(b.stops.size).also { d ->
            for (i in 1 until b.stops.size) {
                val p = stops[b.stops[i - 1]].at
                val q = stops[b.stops[i]].at
                d[i] = d[i - 1] + if (p != null && q != null) distance(p, q) * 1.25 else 1100.0
            }
        }
    }

    private fun walkCost(m: Double) = m * 1.3 / 75.0

    private inner class Found(val parts: List<Part>, val walk: Double, val walk2: Double, val cost: Double) {
        fun key() = parts.joinToString("|") { it.line.no.toString() }
    }

    private fun leg(p: Part, lines: List<CityLine>): Leg {
        val s = p.line.stops
        val path = (if (p.i < p.j) s.subList(p.i, p.j + 1) else s.subList(p.j, p.i + 1).reversed()).map { stops[it] }
        val a = s[p.i]
        val b = s[p.j]
        return if (p.line.metro) Leg(Ride.METRO, listOf("Metro"), emptyList(), stops[a], stops[b], path.size - 1, path, metroFare(a, b)?.let { Fare(it, 0.0, true) })
        else Leg(Ride.BUS, lines.map { buses[it.no].en }, lines.map { it.no }, stops[a], stops[b], path.size - 1, path, busFare(a, b))
    }

    /** Trains for a longer trip: direct ones, or with one change where no train goes all the way. */
    fun railway(a: LL, b: LL, now: Int, weekday: Int): List<Trip> {
        val far = distance(a, b)
        if (far < 20_000) return emptyList()
        val reach = min(35_000.0, far * 0.35)
        fun near(p: LL) = stops.filter { it.ride == Ride.TRAIN && it.at != null }.map { it.id to distance(p, it.at!!) }.filter { it.second < reach }
        val from = near(a).toMap()
        val to = near(b).toMap()
        if (from.isEmpty() || to.isEmpty()) return emptyList()
        // The road to and from the station counts more than the ride itself
        fun road(m: Double) = m / 1000 * 3.0
        fun wait(leaves: Int) = Math.floorMod(leaves - now, 1440)
        val out = ArrayList<Trip>()
        for (t in trains) {
            var best: Triple<Int, Int, Double>? = null
            for (i in t.stops.indices) {
                val x = from[t.stops[i]] ?: continue
                if (t.times[i] < 0) continue
                for (j in i + 1 until t.stops.size) {
                    val y = to[t.stops[j]] ?: continue
                    if (t.times[j] < 0) continue
                    val c = road(x) + road(y) + (t.times[j] - t.times[i]) * 0.1
                    if (best == null || c < best.third) best = Triple(i, j, c)
                }
            }
            val (i, j, c) = best ?: continue
            out += Trip(listOf(rail(t, i, j)), from[t.stops[i]]!!, to[t.stops[j]]!!, c + wait(t.times[i]) * 0.02)
        }
        if (out.isNotEmpty()) {
            val least = out.minOf { road(it.walkTo) + road(it.walkFrom) }
            return out.filter { road(it.walkTo) + road(it.walkFrom) < least + 45 }.sortedBy { wait(it.legs[0].leaves) }.take(12)
        }
        val best = HashMap<String, Trip>()
        for (t in trains) for (i in t.stops.indices) {
            val x = from[t.stops[i]] ?: continue
            if (t.times[i] < 0) continue
            for (k in i + 1 until t.stops.size) {
                if (t.times[k] < 0) continue
                for (n in trainAt[t.stops[k]]) {
                    val u = trains[n]
                    if (u === t) continue
                    val m = u.stops.indexOf(t.stops[k])
                    if (u.times[m] < 0) continue
                    val pause = Math.floorMod(u.times[m] - t.times[k], 1440)
                    if (pause < 30 || pause > 420) continue
                    for (j in m + 1 until u.stops.size) {
                        val y = to[u.stops[j]] ?: continue
                        if (u.times[j] < 0) continue
                        val c = road(x) + road(y) + ((t.times[k] - t.times[i]) + pause * 1.5 + (u.times[j] - u.times[m])) * 0.5
                        val key = t.number + ">" + u.number
                        if (c < (best[key]?.cost ?: Double.MAX_VALUE)) best[key] = Trip(listOf(rail(t, i, k), rail(u, m, j)), x, y, c)
                    }
                }
            }
        }
        return best.values.sortedBy { it.cost }.take(6)
    }

    private fun rail(t: Train, i: Int, j: Int) = Leg(
        Ride.TRAIN, listOf(t.name), emptyList(), stops[t.stops[i]], stops[t.stops[j]], j - i,
        (i..j).map { stops[t.stops[it]] }, null, t, t.times[i], t.times[j]
    )

    companion object {
        /** Other names people type for a station. */
        private val ALSO = mapOf("Chattogram" to "Chittagong", "Dhaka Airport" to "Biman Bandar Bimanbandar", "Ibrahimabad (Tangail)" to "Jamuna Bangabandhu East", "Bogura" to "Bogra", "Jashore" to "Jessore", "Cumilla" to "Comilla")
        val DAYS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        private fun JSONArray.arrays() = (0 until length()).map { getJSONArray(it) }
        private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
        private fun JSONArray.ints() = (0 until length()).map { getInt(it) }
        private fun JSONArray.strings() = (0 until length()).map { getString(it) }
    }
}
