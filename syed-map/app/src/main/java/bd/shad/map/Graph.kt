package bd.shad.map

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

const val CAR = 1
const val BIKE = 2
const val FOOT = 4

fun modeBit(travelMode: Int) = when (travelMode) { 1 -> BIKE; 2 -> FOOT; else -> CAR }

fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371008.8
    val p1 = Math.toRadians(lat1); val p2 = Math.toRadians(lat2)
    val dp = p2 - p1; val dl = Math.toRadians(lon2 - lon1)
    val a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
    return 2 * r * atan2(sqrt(a), sqrt(1 - a))
}

fun bearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val p1 = Math.toRadians(lat1); val p2 = Math.toRadians(lat2); val dl = Math.toRadians(lon2 - lon1)
    val y = sin(dl) * cos(p2)
    val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
    return (Math.toDegrees(atan2(y, x)) + 360) % 360
}

class LL(val lat: Double, val lon: Double)

data class Step(val text: String, val road: String, val meters: Double, val lat: Double, val lon: Double, val turn: Int)

class Route(val points: List<LL>, val meters: Double, val seconds: Double, val steps: List<Step>, val mode: Int)

/** Snapped position on an edge: the point, and how far it is from the edge's start. */
private class Snap(val edge: Int, val along: Double, val lat: Double, val lon: Double, val off: Double)

/** The road network of one map pack, read from its .graph file. */
class Graph(file: File) {
    val n: Int; val e: Int
    val minLat: Double; val minLon: Double; val maxLat: Double; val maxLon: Double
    private val nLat: IntArray; private val nLon: IntArray; private val main: ByteArray
    private val ea: IntArray; private val eb: IntArray; private val dist: FloatArray
    private val cls: ByteArray; private val modes: ByteArray; private val nameIdx: IntArray
    private val gOff: IntArray; private val gLen: IntArray
    private val first: IntArray; private val adj: IntArray
    private val gLat: IntArray; private val gLon: IntArray
    val names: Array<String>

    // spatial index of edges
    private val cell = 0.004
    private val gx: Int; private val gy: Int
    private val cellStart: IntArray; private val cellEdges: IntArray

    init {
        val buf: ByteBuffer = RandomAccessFile(file, "r").use { raf ->
            raf.channel.map(FileChannel.MapMode.READ_ONLY, 0, raf.length())
        }.order(ByteOrder.LITTLE_ENDIAN)
        val magic = ByteArray(4); buf.get(magic)
        require(String(magic) == "SMG1") { "Not a SYED Map road file" }
        buf.int // version
        n = buf.int; e = buf.int; val g = buf.int; val nn = buf.int
        minLat = buf.int / 1e6; minLon = buf.int / 1e6; maxLat = buf.int / 1e6; maxLon = buf.int / 1e6
        fun ints(c: Int): IntArray { val a = IntArray(c); buf.asIntBuffer().get(a); buf.position(buf.position() + c * 4); return a }
        fun bytes(c: Int): ByteArray { val a = ByteArray(c); buf.get(a); return a }
        nLat = ints(n); nLon = ints(n); main = bytes(n)
        ea = ints(e); eb = ints(e)
        dist = FloatArray(e).also { buf.asFloatBuffer().get(it); buf.position(buf.position() + e * 4) }
        cls = bytes(e); modes = bytes(e); nameIdx = ints(e); gOff = ints(e); gLen = ints(e)
        first = ints(n + 1); adj = ints(2 * e)
        gLat = ints(g); gLon = ints(g)
        names = Array(nn) { val l = buf.int; val b = ByteArray(l); buf.get(b); String(b, Charsets.UTF_8) }

        gx = max(1, ((maxLon - minLon) / cell).toInt() + 1)
        gy = max(1, ((maxLat - minLat) / cell).toInt() + 1)
        val count = IntArray(gx * gy + 1)
        val box = IntArray(4)
        for (i in 0 until e) { edgeCells(i, box); for (y in box[1]..box[3]) for (x in box[0]..box[2]) count[y * gx + x + 1]++ }
        for (i in 1 until count.size) count[i] += count[i - 1]
        cellStart = count.copyOf()
        cellEdges = IntArray(count.last())
        val pos = count.copyOf()
        for (i in 0 until e) { edgeCells(i, box); for (y in box[1]..box[3]) for (x in box[0]..box[2]) cellEdges[pos[y * gx + x]++] = i }
    }

    private fun cx(lon: Double) = ((lon - minLon) / cell).toInt().coerceIn(0, gx - 1)
    private fun cy(lat: Double) = ((lat - minLat) / cell).toInt().coerceIn(0, gy - 1)

    private fun edgeCells(i: Int, out: IntArray) {
        var a = nLat[ea[i]]; var b = a; var c = nLon[ea[i]]; var d = c
        fun add(la: Int, lo: Int) { a = min(a, la); b = max(b, la); c = min(c, lo); d = max(d, lo) }
        add(nLat[eb[i]], nLon[eb[i]])
        for (k in gOff[i] until gOff[i] + gLen[i]) add(gLat[k], gLon[k])
        out[0] = cx(c / 1e6); out[1] = cy(a / 1e6); out[2] = cx(d / 1e6); out[3] = cy(b / 1e6)
    }

    fun contains(lat: Double, lon: Double) = lat in minLat..maxLat && lon in minLon..maxLon

    /** Points along an edge from its start (a) to its end (b). */
    private fun edgePts(i: Int): List<LL> {
        val l = ArrayList<LL>(gLen[i] + 2)
        l.add(LL(nLat[ea[i]] / 1e6, nLon[ea[i]] / 1e6))
        for (k in gOff[i] until gOff[i] + gLen[i]) l.add(LL(gLat[k] / 1e6, gLon[k] / 1e6))
        l.add(LL(nLat[eb[i]] / 1e6, nLon[eb[i]] / 1e6))
        return l
    }

    private fun allowed(i: Int, dir: Int, m: Int): Boolean {
        val em = modes[i].toInt()
        return if (dir == 0) (em and m) != 0 else ((em shr 3) and m) != 0
    }

    private fun usable(i: Int, m: Int) = main[ea[i]].toInt() != 0 && (allowed(i, 0, m) || allowed(i, 1, m))

    private fun snap(lat: Double, lon: Double, m: Int): Snap? {
        val kx = cos(Math.toRadians(lat))
        var best: Snap? = null
        val x0 = cx(lon); val y0 = cy(lat)
        for (r in 0..6) {
            for (y in y0 - r..y0 + r) for (x in x0 - r..x0 + r) {
                if (x < 0 || y < 0 || x >= gx || y >= gy) continue
                if (max(abs(x - x0), abs(y - y0)) != r) continue
                val c = y * gx + x
                for (k in cellStart[c] until cellStart[c + 1]) {
                    val i = cellEdges[k]
                    if (!usable(i, m)) continue
                    val pts = edgePts(i)
                    var along = 0.0
                    for (s in 1 until pts.size) {
                        val p = pts[s - 1]; val q = pts[s]
                        val ax = (q.lon - p.lon) * kx; val ay = q.lat - p.lat
                        val bx = (lon - p.lon) * kx; val by = lat - p.lat
                        val len2 = ax * ax + ay * ay
                        val t = if (len2 == 0.0) 0.0 else ((ax * bx + ay * by) / len2).coerceIn(0.0, 1.0)
                        val sl = p.lat + (q.lat - p.lat) * t; val so = p.lon + (q.lon - p.lon) * t
                        val off = haversine(lat, lon, sl, so)
                        val segLen = haversine(p.lat, p.lon, q.lat, q.lon)
                        if (best == null || off < best.off) best = Snap(i, along + segLen * t, sl, so, off)
                        along += segLen
                    }
                }
            }
            // a found point is final once the next ring can't be closer
            if (best != null && best.off < r * cell * 111_000 * kx) break
        }
        return best?.takeIf { it.off < 3000 }
    }

    /** Edge length as measured along its points (matches the snap's "along"). */
    private fun geomLen(i: Int): Double {
        val p = edgePts(i); var d = 0.0
        for (s in 1 until p.size) d += haversine(p[s - 1].lat, p[s - 1].lon, p[s].lat, p[s].lon)
        return d
    }

    private fun speed(i: Int, m: Int): Double = when (m) {
        FOOT -> 1.3
        BIKE -> if (cls[i].toInt() == 20) 1.0 else if (cls[i].toInt() in listOf(15, 17, 18, 21)) 3.0 else 4.2
        else -> when (cls[i].toInt()) {
            0 -> 22.0; 1 -> 12.0; 2 -> 16.0; 3 -> 10.0; 4 -> 13.0; 5 -> 9.0; 6 -> 11.0; 7 -> 8.0
            8 -> 9.0; 9 -> 7.0; 10 -> 7.0; 11 -> 5.5; 12 -> 3.0; 13 -> 3.5; 14 -> 5.5; 15 -> 3.5; else -> 2.0
        }
    }

    private fun maxSpeed(m: Int) = when (m) { FOOT -> 1.3; BIKE -> 4.2; else -> 22.0 }

    /** Points of edge i from distance [from] to [to] along it (both measured from its start). */
    private fun part(i: Int, from: Double, to: Double): List<LL> {
        val p = edgePts(i)
        val rev = from > to
        val lo = min(from, to); val hi = max(from, to)
        val out = ArrayList<LL>()
        var along = 0.0
        for (s in 1 until p.size) {
            val a = p[s - 1]; val b = p[s]
            val len = haversine(a.lat, a.lon, b.lat, b.lon)
            val s0 = along; val s1 = along + len
            fun at(d: Double): LL { val t = if (len == 0.0) 0.0 else ((d - s0) / len).coerceIn(0.0, 1.0); return LL(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t) }
            if (s1 >= lo && s0 <= hi) {
                if (out.isEmpty()) out.add(at(max(lo, s0)))
                out.add(at(min(hi, s1)))
            }
            along = s1
        }
        if (rev) out.reverse()
        return out
    }

    fun route(fLat: Double, fLon: Double, tLat: Double, tLon: Double, travelMode: Int): Route? {
        val m = modeBit(travelMode)
        val s = snap(fLat, fLon, m) ?: return null
        val t = snap(tLat, tLon, m) ?: return null
        val sLen = geomLen(s.edge); val tLen = geomLen(t.edge)
        val sScale = dist[s.edge] / max(sLen, 0.1); val tScale = dist[t.edge] / max(tLen, 0.1)

        // same edge, straight along it
        var directCost = Double.MAX_VALUE
        var directDir = -1
        if (s.edge == t.edge) {
            val d = abs(t.along - s.along) * sScale
            val dir = if (t.along >= s.along) 0 else 1
            if (allowed(s.edge, dir, m)) { directCost = d / speed(s.edge, m); directDir = dir }
        }

        val g = DoubleArray(n) { Double.MAX_VALUE }
        val came = IntArray(n) { -1 } // adj entry used to reach node
        val done = BooleanArray(n)
        val heap = Heap()
        val hk = 1.0 / maxSpeed(m)
        fun h(v: Int) = haversine(nLat[v] / 1e6, nLon[v] / 1e6, t.lat, t.lon) * hk
        // leaving the start: toward a (dir 1) or toward b (dir 0)
        if (allowed(s.edge, 1, m)) { val v = ea[s.edge]; val c = s.along * sScale / speed(s.edge, m); if (c < g[v]) { g[v] = c; came[v] = -2; heap.push(v, c + h(v)) } }
        if (allowed(s.edge, 0, m)) { val v = eb[s.edge]; val c = (sLen - s.along) * sScale / speed(s.edge, m); if (c < g[v]) { g[v] = c; came[v] = -3; heap.push(v, c + h(v)) } }
        // arriving at the end from a (dir 0) or from b (dir 1)
        val endFromA = if (allowed(t.edge, 0, m)) t.along * tScale / speed(t.edge, m) else Double.MAX_VALUE
        val endFromB = if (allowed(t.edge, 1, m)) (tLen - t.along) * tScale / speed(t.edge, m) else Double.MAX_VALUE
        var best = directCost
        var bestNode = -1
        var popped = 0
        while (heap.size > 0) {
            val u = heap.pop()
            if (done[u]) continue
            done[u] = true
            if (++popped > 3_000_000) break
            val gu = g[u]
            if (gu + h(u) >= best) break
            if (u == ea[t.edge] && endFromA != Double.MAX_VALUE && gu + endFromA < best) { best = gu + endFromA; bestNode = u }
            if (u == eb[t.edge] && endFromB != Double.MAX_VALUE && gu + endFromB < best) { best = gu + endFromB; bestNode = u }
            for (k in first[u] until first[u + 1]) {
                val ent = adj[k]; val i = ent shr 1; val dir = ent and 1
                if (!allowed(i, dir, m)) continue
                val v = if (dir == 0) eb[i] else ea[i]
                if (done[v]) continue
                val c = gu + dist[i] / speed(i, m)
                if (c < g[v]) { g[v] = c; came[v] = k; heap.push(v, c + h(v)) }
            }
        }
        if (best == Double.MAX_VALUE) return null

        // ---- build the path as a list of (edge, from, to) pieces
        class Piece(val edge: Int, val from: Double, val to: Double)
        val pieces = ArrayList<Piece>()
        if (bestNode < 0) {
            pieces.add(Piece(s.edge, s.along, t.along))
        } else {
            val end = if (bestNode == ea[t.edge]) Piece(t.edge, 0.0, t.along) else Piece(t.edge, tLen, t.along)
            val back = ArrayList<Piece>()
            back.add(end)
            var v = bestNode
            var guard = 0
            while (guard++ < n + 2) {
                val k = came[v]
                if (k == -2) { back.add(Piece(s.edge, s.along, 0.0)); break }
                if (k == -3) { back.add(Piece(s.edge, s.along, sLen)); break }
                if (k < 0) break
                val ent = adj[k]; val i = ent shr 1; val dir = ent and 1
                val L = geomLen(i)
                back.add(if (dir == 0) Piece(i, 0.0, L) else Piece(i, L, 0.0))
                v = if (dir == 0) ea[i] else eb[i]
            }
            back.reverse(); pieces.addAll(back)
        }

        val pts = ArrayList<LL>()
        pts.add(LL(fLat, fLon))
        var meters = haversine(fLat, fLon, s.lat, s.lon)
        // steps grouped by road name
        val steps = ArrayList<Step>()
        var curName = -2; var curMeters = 0.0
        var lastBearing = Double.NaN
        for (pc in pieces) {
            val seg = part(pc.edge, pc.from, pc.to)
            if (seg.size < 2) continue
            var segM = 0.0
            for (q in 1 until seg.size) segM += haversine(seg[q - 1].lat, seg[q - 1].lon, seg[q].lat, seg[q].lon)
            val nm = nameIdx[pc.edge]
            val inB = bearing(seg[0].lat, seg[0].lon, seg[1].lat, seg[1].lon)
            if (nm != curName || steps.isEmpty()) {
                val turn = if (lastBearing.isNaN()) 0 else turnOf(lastBearing, inB)
                if (steps.isEmpty() || nm != curName && (curMeters > 25 || turn != 0)) {
                    if (steps.isNotEmpty()) steps[steps.size - 1] = steps.last().copy(meters = curMeters)
                    val road = if (nm >= 0) names[nm] else ""
                    steps.add(Step(stepText(turn, road, inB, steps.isEmpty()), road, 0.0, seg[0].lat, seg[0].lon, turn))
                    curMeters = 0.0
                }
                curName = nm
            }
            curMeters += segM; meters += segM
            val last = seg[seg.size - 1]; val prev = seg[seg.size - 2]
            lastBearing = bearing(prev.lat, prev.lon, last.lat, last.lon)
            for (q in (if (pts.size > 1) 1 else 0) until seg.size) pts.add(seg[q])
        }
        if (steps.isNotEmpty()) steps[steps.size - 1] = steps.last().copy(meters = curMeters)
        meters += haversine(t.lat, t.lon, tLat, tLon)
        pts.add(LL(tLat, tLon))
        steps.add(Step("Arrive at the destination", "", 0.0, tLat, tLon, 9))
        val walkEnds = (s.off + t.off) / 1.3
        return Route(pts, meters, best + (if (m == FOOT) 0.0 else walkEnds), steps, travelMode)
    }

    private fun turnOf(b1: Double, b2: Double): Int {
        var d = b2 - b1
        while (d > 180) d -= 360
        while (d < -180) d += 360
        return when {
            d > 150 || d < -150 -> 5
            d > 50 -> 2
            d > 20 -> 1
            d < -50 -> -2
            d < -20 -> -1
            else -> 0
        }
    }

    private fun stepText(turn: Int, road: String, b: Double, start: Boolean): String {
        val on = if (road.isNotEmpty()) " on $road" else ""
        val onto = if (road.isNotEmpty()) " onto $road" else ""
        if (start) {
            val dirs = arrayOf("north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest")
            return "Head ${dirs[((b + 22.5) / 45).toInt() % 8]}$on"
        }
        return when (turn) {
            2 -> "Turn right$onto"
            1 -> "Keep right$onto"
            -2 -> "Turn left$onto"
            -1 -> "Keep left$onto"
            5 -> "Make a U-turn$onto"
            else -> "Continue$onto"
        }
    }

    /** Small binary heap of (node, priority). */
    private class Heap {
        private var nodes = IntArray(1024); private var pr = DoubleArray(1024)
        var size = 0
        fun push(v: Int, p: Double) {
            if (size == nodes.size) { nodes = nodes.copyOf(size * 2); pr = pr.copyOf(size * 2) }
            var i = size++
            while (i > 0) {
                val parent = (i - 1) / 2
                if (pr[parent] <= p) break
                nodes[i] = nodes[parent]; pr[i] = pr[parent]; i = parent
            }
            nodes[i] = v; pr[i] = p
        }
        fun pop(): Int {
            val top = nodes[0]
            size--
            if (size > 0) {
                val v = nodes[size]; val p = pr[size]
                var i = 0
                while (true) {
                    var c = 2 * i + 1
                    if (c >= size) break
                    if (c + 1 < size && pr[c + 1] < pr[c]) c++
                    if (pr[c] >= p) break
                    nodes[i] = nodes[c]; pr[i] = pr[c]; i = c
                }
                nodes[i] = v; pr[i] = p
            }
            return top
        }
    }
}

/** Picks and keeps the road network that covers a trip. */
object Router {
    private var cachedId: String? = null
    private var cached: Graph? = null

    @Synchronized
    fun graphFor(fLat: Double, fLon: Double, tLat: Double, tLon: Double): Graph? {
        val ids = Packs.installedInOrder().filter { Packs.graphFile(it).exists() }
        val regions = ids.mapNotNull { id -> Packs.region(id)?.let { id to it } }
        val pick = regions.firstOrNull { (_, r) -> r.contains(fLat, fLon) && r.contains(tLat, tLon) }?.first
            ?: ids.firstOrNull { it !in regions.map { r -> r.first } } // unknown list: try any
            ?: return null
        if (pick == cachedId && cached != null) return cached
        cached = null; cachedId = null
        System.gc()
        val g = Graph(Packs.graphFile(pick))
        if (!(g.contains(fLat, fLon) && g.contains(tLat, tLon))) return null
        cached = g; cachedId = pick
        return g
    }

    @Synchronized fun clear() { cached = null; cachedId = null }

    fun route(fLat: Double, fLon: Double, tLat: Double, tLon: Double, mode: Int): Route? =
        graphFor(fLat, fLon, tLat, tLon)?.route(fLat, fLon, tLat, tLon, mode)
}

fun fmtDist(m: Double): String = when {
    m >= 10_000 -> "${(m / 1000).roundToInt()} km"
    m >= 1000 -> "%.1f km".format(m / 1000)
    else -> "${(m / 10).roundToInt() * 10} m"
}

fun fmtTime(s: Double): String {
    val min = (s / 60).roundToInt().coerceAtLeast(1)
    return if (min < 60) "$min min" else "${min / 60} h ${min % 60} min"
}
