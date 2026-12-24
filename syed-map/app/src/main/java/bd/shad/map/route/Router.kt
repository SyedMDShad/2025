package bd.shad.map.route

import kotlin.math.abs
import kotlin.math.max

enum class Travel(val bit: Int) { CAR(1), BIKE(2), CYCLE(4), WALK(8) }

class Route(
    val points: List<LL>, val meters: Double, val seconds: Double, val steps: List<Step>, val travel: Travel,
    val ferry: Boolean, val via: RoadName?,
    /** Metres on foot before and after the road, when no road for this kind of travel reaches the place itself. */
    val walkStart: Double, val walkEnd: Double,
    internal val edges: Set<Int>
)

/** Finds the way on a [RoadGraph]. One search at a time. */
class Router(private val graph: RoadGraph) {
    private val halves = graph.edges * 2
    private val cost = FloatArray(halves)
    private val parent = IntArray(halves)
    private val stamp = IntArray(halves)
    private var round = 0
    private val heap = Heap()

    private class Speeds(val ms: FloatArray, val town: Float, val bad: Float, val top: Float, val ferryWait: Float)

    // Kilometres an hour per road class: motorway, trunk, primary, secondary, tertiary, unclassified, residential,
    // living street, service, track, path, footway, pedestrian, cycleway, steps, road, ferry.
    // Usual travel speeds in Bangladesh with ordinary traffic, not speed limits.
    private fun speeds(travel: Travel) = when (travel) {
        Travel.CAR -> kmh(0.5f, 0.6f, 1200f, 75, 48, 42, 36, 30, 24, 17, 13, 12, 12, 6, 5, 5, 5, 5, 20, 9)
        Travel.BIKE -> kmh(0.65f, 0.65f, 600f, 60, 46, 42, 37, 32, 27, 20, 15, 14, 15, 11, 5, 5, 8, 5, 22, 9)
        Travel.CYCLE -> kmh(0.9f, 0.7f, 600f, 14, 14, 14, 14, 14, 13, 13, 12, 12, 10, 9, 6, 7, 13, 3, 12, 9)
        Travel.WALK -> kmh(1f, 0.95f, 600f, 4, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 2, 5, 9)
    }

    private fun kmh(town: Float, bad: Float, wait: Float, vararg v: Int) =
        Speeds(FloatArray(v.size) { v[it] / 3.6f }, town, bad, v.max() / 3.6f, wait)

    fun nameOf(hit: RoadHit): RoadName? = graph.name(hit.edge)

    fun nearestRoad(p: LL, most: Double = 60.0): RoadHit? = graph.nearest(p, most) { true }

    /** The way through all [stops]. The first one found is the quickest; others differ enough to be worth a look. */
    fun routes(
        stops: List<LL>, travel: Travel, heading: Double? = null, alternatives: Int = 2, cancelled: () -> Boolean = { false }
    ): List<Route> {
        val best = through(stops, travel, heading, emptySet(), cancelled) ?: return emptyList()
        val out = arrayListOf(best)
        if (stops.size > 2 || best.meters < 700) return out
        val used = HashSet(best.edges)
        repeat(alternatives + 1) {
            if (out.size > alternatives || cancelled()) return out
            val r = through(stops, travel, heading, used, cancelled) ?: return out
            used += r.edges
            val slow = r.seconds > best.seconds * 1.4 + 120
            val same = out.any { o -> shared(r, o) > 0.7 * r.meters }
            if (!slow && !same) out.add(r)
        }
        return out
    }

    private fun shared(a: Route, b: Route): Double {
        var d = 0.0
        for (e in a.edges) if (e in b.edges) d += graph.metres(e)
        return d
    }

    private fun through(stops: List<LL>, travel: Travel, heading: Double?, avoid: Set<Int>, cancelled: () -> Boolean): Route? {
        val legs = ArrayList<Leg>()
        for (i in 1 until stops.size) {
            legs.add(leg(stops[i - 1], stops[i], travel, if (i == 1) heading else null, avoid, cancelled) ?: return null)
        }
        return assemble(graph, legs, stops, travel)
    }

    internal class Leg(val start: RoadHit, val end: RoadHit, val path: List<Int>, val seconds: Double)

    private fun allowed(h: Int, bit: Int): Boolean = graph.info(h shr 1) shr (if (h and 1 == 0) 5 else 9) and bit != 0

    private fun leg(a: LL, b: LL, travel: Travel, heading: Double?, avoid: Set<Int>, cancelled: () -> Boolean): Leg? {
        val bit = travel.bit
        // First the closest roads; when these two aren't joined (an island, a loose lane), the closest ones of the main network
        for (cut in listOf(24, 28)) {
            val ok = { e: Int ->
                val i = graph.info(e)
                (i shr 5 or (i shr 9)) and bit != 0 && i ushr cut and bit == 0 && i and 31 != FERRY
            }
            val s = graph.nearest(a, 8000.0, ok) ?: return null
            val t = graph.nearest(b, 8000.0, ok) ?: return null
            search(s, t, travel, heading, avoid, true, cancelled)?.let { return it }
            search(s, t, travel, heading, avoid, false, cancelled)?.let { return it }
        }
        return null
    }

    /**
     * A* over half-edges, so that turns can have a price. Far from both ends only the larger roads are looked at ([prune]);
     * when that finds nothing, everything is.
     */
    private fun search(
        s: RoadHit, t: RoadHit, travel: Travel, heading: Double?, avoid: Set<Int>, prune: Boolean, cancelled: () -> Boolean
    ): Leg? {
        val bit = travel.bit
        val v = speeds(travel)
        val goal = t.at
        val kx = Math.cos(Math.toRadians((s.at.lat + goal.lat) / 2)) * 111195.0
        val near = if (travel == Travel.WALK || travel == Travel.CYCLE) 40_000.0 else 18_000.0
        round++
        heap.clear()

        fun flat(n: Int, p: LL): Double {
            val y = (graph.nodeLat(n) - p.lat) * 111195.0
            val x = (graph.nodeLon(n) - p.lon) * kx
            return Math.sqrt(x * x + y * y)
        }
        fun ms(e: Int): Float {
            val i = graph.info(e)
            var k = v.ms[i and 31]
            val c = i and 31
            if (i shr 13 and 64 != 0 && c in 1..5) k *= v.town
            if (i shr 13 and 4 != 0) k *= v.bad
            if (i shr 13 and 2 != 0) k *= 0.75f
            return if (e in avoid) k / 1.6f else k
        }
        // For how long the time estimate may be trusted to never be too high, the straight line goes at top speed
        fun left(n: Int) = (flat(n, goal) * 0.985 / v.top).toFloat()

        fun push(h: Int, c: Float, from: Int) {
            if (stamp[h] == round && cost[h] <= c) return
            stamp[h] = round
            cost[h] = c
            parent[h] = from
            heap.push(h, c + left(graph.to(h)))
        }

        val se = s.edge
        val sLen = max(0.1, graph.metres(se).toDouble())
        val sAlong = s.along.coerceIn(0.0, sLen)
        var best = Float.MAX_VALUE
        var bestAt = -1
        var direct = false
        val startSpeed = ms(se)
        val shape = graph.shape(se)
        for (d in 0..1) {
            val h = se * 2 + d
            if (!allowed(h, bit)) continue
            var c = ((if (d == 0) sLen - sAlong else sAlong) / startSpeed).toFloat()
            if (heading != null) {
                val dir = directionAt(shape, sAlong) + if (d == 0) 0.0 else 180.0
                if (abs(turnAngle(heading, dir)) > 100) c += 60f
            }
            if (se == t.edge) {
                val tAlong = t.along
                val ahead = if (d == 0) tAlong - sAlong else sAlong - tAlong
                if (ahead >= 0 && ahead / startSpeed < best) {
                    best = (ahead / startSpeed).toFloat()
                    bestAt = h
                    direct = true
                }
            }
            push(h, c, -1)
        }
        val tLen = graph.metres(t.edge).toDouble()
        val tSpeed = ms(t.edge)
        val endIn = FloatArray(2) { d ->
            if (allowed(t.edge * 2 + d, bit)) ((if (d == 0) t.along else tLen - t.along).coerceAtLeast(0.0) / tSpeed).toFloat() else Float.MAX_VALUE
        }
        var count = 0
        while (heap.size > 0) {
            val h = heap.pop()
            val c = cost[h]
            if (heap.lastKey > c + left(graph.to(h)) + 0.01f) continue // an older, dearer entry
            if (heap.lastKey >= best) break
            if (++count and 0x3FFF == 0 && cancelled()) return null
            val n = graph.to(h)
            val flag = graph.nodeFlag(n)
            if (flag and 8 != 0 && travel == Travel.CAR) continue
            val e = h shr 1
            val i = graph.info(e)
            val wasFerry = i and 31 == FERRY
            var wait = 0f
            if (travel != Travel.WALK) {
                if (flag and 1 != 0) wait += 12f
                if (flag and 2 != 0) wait += 8f
            }
            val far = prune && flat(n, goal) > near && flat(n, s.at) > near
            val lo = graph.firstHalf(n)
            val hi = graph.firstHalf(n + 1)
            for (k in lo until hi) {
                val o = graph.halfAt(k)
                if (!allowed(o, bit)) continue
                val oe = o shr 1
                val oi = graph.info(oe)
                val cls = oi and 31
                if (far && cls > 4 && cls != FERRY) continue
                if (graph.forbidden(h, o)) continue
                var turn = wait
                if (oe == e) {
                    if (o == h) continue
                    turn += if (hi - lo == 1) 5f else 45f // back the way one came
                } else if (hi - lo > 2 && travel != Travel.WALK) {
                    // Main road to small road and back costs a moment; straight on along a main road does not
                    val a = i and 31
                    if (graph.nameId(e) != graph.nameId(oe) || graph.nameId(e) < 0) turn += if (a == cls) 1f else 5f
                }
                if (cls == FERRY && !wasFerry) turn += v.ferryWait
                if (oe == t.edge) {
                    val d = o and 1
                    if (endIn[d] != Float.MAX_VALUE) {
                        val total = c + turn + endIn[d]
                        if (total < best) {
                            best = total
                            bestAt = h
                            lastHalf = o
                            direct = false
                        }
                    }
                }
                push(o, c + turn + graph.metres(oe) / ms(oe), h)
            }
        }
        if (bestAt < 0) return null
        if (direct) return Leg(s, t, listOf(bestAt), best.toDouble())
        val path = ArrayList<Int>()
        path.add(lastHalf)
        var h = bestAt
        while (h >= 0) {
            path.add(h)
            h = parent[h]
        }
        path.reverse()
        // The price of avoiding roads is not time
        var time = best.toDouble()
        if (avoid.isNotEmpty()) for (p in path) if (p shr 1 in avoid) time -= graph.metres(p shr 1) / ms(p shr 1) * (1 - 1 / 1.6)
        return Leg(s, t, path, time)
    }

    private var lastHalf = -1

    private class Heap {
        private var node = IntArray(4096)
        private var keys = FloatArray(4096)
        var size = 0
            private set
        var lastKey = 0f
            private set

        fun clear() { size = 0 }

        fun push(v: Int, k: Float) {
            if (size == node.size) {
                node = node.copyOf(size * 2)
                keys = keys.copyOf(size * 2)
            }
            var i = size++
            while (i > 0) {
                val p = (i - 1) shr 2
                if (keys[p] <= k) break
                node[i] = node[p]
                keys[i] = keys[p]
                i = p
            }
            node[i] = v
            keys[i] = k
        }

        fun pop(): Int {
            val top = node[0]
            lastKey = keys[0]
            val v = node[--size]
            val k = keys[size]
            var i = 0
            while (true) {
                val c = i * 4 + 1
                if (c >= size) break
                var m = c
                for (j in c + 1 until minOf(c + 4, size)) if (keys[j] < keys[m]) m = j
                if (keys[m] >= k) break
                node[i] = node[m]
                keys[i] = keys[m]
                i = m
            }
            node[i] = v
            keys[i] = k
            return top
        }
    }

    companion object {
        const val FERRY = 16
    }
}

/** Direction of travel of a line at [along] metres from its start. */
internal fun directionAt(shape: List<LL>, along: Double): Double {
    var d = 0.0
    for (i in 1 until shape.size) {
        val len = distance(shape[i - 1], shape[i])
        if (d + len >= along && len > 0) return bearing(shape[i - 1], shape[i])
        d += len
    }
    return bearing(shape.first(), shape.last())
}
