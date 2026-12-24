package bd.shad.map.route

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.IntBuffer
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.min

/** Name of a road as it is on the map: local (mostly Bangla), English and number. */
class RoadName(val local: String, val en: String, val ref: String) {
    val english get() = en.ifEmpty { ref.ifEmpty { local } }
    val bangla get() = local.ifEmpty { ref.ifEmpty { en } }
}

class RoadHit(val edge: Int, val at: LL, val along: Double, val off: Double)

/** The road network of the whole country. It stays on the disk and is read in place, so it takes almost no memory. */
class RoadGraph private constructor(buf: ByteBuffer) {
    val nodes: Int
    val edges: Int
    private val lat: IntBuffer
    private val lon: IntBuffer
    private val first: IntBuffer
    private val half: IntBuffer
    private val edgeA: IntBuffer
    private val edgeB: IntBuffer
    private val edgeLen: IntBuffer
    private val edgeInfo: IntBuffer
    private val edgeName: IntBuffer
    private val edgeGeo: IntBuffer
    private val flags: ByteBuffer
    private val cellFirst: IntBuffer
    private val cellEdge: IntBuffer
    private val nameOff: IntBuffer
    private val names: ByteBuffer
    private val geo: ByteBuffer
    private val cx: Int
    private val cy: Int
    private val lat0: Int
    private val lon0: Int
    private val size: Int
    private val noTurn: Map<Int, IntArray>

    init {
        val h = IntArray(64) { buf.getInt(it * 4) }
        require(h[0] == MAGIC && h[1] == 1) { "Not a BD Map road file" }
        nodes = h[2]
        edges = h[3]
        cx = h[7]
        cy = h[8]
        lat0 = h[9]
        lon0 = h[10]
        size = h[11]
        fun bytes(i: Int, n: Int): ByteBuffer {
            val d = buf.duplicate()
            d.position(h[16 + i])
            d.limit(h[16 + i] + n)
            return d.slice().order(ByteOrder.LITTLE_ENDIAN)
        }
        fun ints(i: Int, n: Int) = bytes(i, n * 4).asIntBuffer()
        lat = ints(0, nodes)
        lon = ints(1, nodes)
        first = ints(2, nodes + 1)
        half = ints(3, edges * 2)
        edgeA = ints(4, edges)
        edgeB = ints(5, edges)
        edgeLen = ints(6, edges)
        edgeInfo = ints(7, edges)
        edgeName = ints(8, edges)
        edgeGeo = ints(9, edges)
        flags = bytes(10, nodes)
        cellFirst = ints(11, cx * cy + 1)
        cellEdge = ints(12, cellFirst[cx * cy])
        val r = ints(13, h[6] * 2)
        noTurn = (0 until h[6]).groupBy({ r[it * 2] }, { r[it * 2 + 1] }).mapValues { it.value.toIntArray() }
        nameOff = ints(14, h[5] + 1)
        names = bytes(15, nameOff[h[5]])
        geo = bytes(16, h[4])
    }

    fun nodeLat(n: Int) = lat[n] / 1e6
    fun nodeLon(n: Int) = lon[n] / 1e6
    fun nodeFlag(n: Int) = flags[n].toInt()
    fun firstHalf(n: Int) = first[n]
    fun halfAt(i: Int) = half[i]

    /** The node a half-edge starts from, and the one it leads to. */
    fun from(h: Int) = if (h and 1 == 0) edgeA[h shr 1] else edgeB[h shr 1]
    fun to(h: Int) = if (h and 1 == 0) edgeB[h shr 1] else edgeA[h shr 1]
    fun metres(e: Int) = edgeLen[e] / 10f
    fun info(e: Int) = edgeInfo[e]
    fun forbidden(from: Int, to: Int): Boolean = noTurn.isNotEmpty() && noTurn[from]?.contains(to) == true

    fun name(e: Int): RoadName? {
        val i = edgeName[e]
        if (i < 0) return null
        val b = ByteArray(nameOff[i + 1] - nameOff[i])
        val d = names.duplicate()
        d.position(nameOff[i])
        d.get(b)
        val p = String(b, Charsets.UTF_8).split('\t')
        return RoadName(p[0], p.getOrElse(1) { "" }, p.getOrElse(2) { "" })
    }

    fun nameId(e: Int) = edgeName[e]

    /** The shape of an edge, from its start to its end. */
    fun shape(e: Int): List<LL> {
        val a = edgeA[e]
        val b = edgeB[e]
        val out = ArrayList<LL>()
        out.add(LL(lat[a] / 1e6, lon[a] / 1e6))
        var p = edgeGeo[e]
        if (p >= 0) {
            fun read(): Int {
                var v = 0
                var s = 0
                while (true) {
                    val c = geo[p++].toInt()
                    v = v or ((c and 127) shl s)
                    s += 7
                    if (c >= 0) return (v ushr 1) xor -(v and 1)
                }
            }
            var y = lat[a]
            var x = lon[a]
            repeat(read()) {
                y += read()
                x += read()
                out.add(LL(y / 1e6, x / 1e6))
            }
        }
        out.add(LL(lat[b] / 1e6, lon[b] / 1e6))
        return out
    }

    /** The closest road that passes [ok], up to [most] metres away. */
    fun nearest(p: LL, most: Double, ok: (Int) -> Boolean): RoadHit? {
        val y0 = Math.floorDiv((p.lat * 1e6).toInt() - lat0, size)
        val x0 = Math.floorDiv((p.lon * 1e6).toInt() - lon0, size)
        var best: RoadHit? = null
        val step = size * 0.1 // metres of a square, a little less at this latitude
        val rings = (most / step).toInt() + 1
        for (r in 0..rings) {
            val b = best
            if (b != null && b.off < (r - 1) * step) break
            for (y in max(0, y0 - r)..min(cy - 1, y0 + r)) {
                val edge = y == y0 - r || y == y0 + r
                var x = x0 - r
                while (x <= x0 + r) {
                    if (x in 0 until cx) {
                        val c = y * cx + x
                        for (i in cellFirst[c] until cellFirst[c + 1]) {
                            val e = cellEdge[i]
                            if (!ok(e)) continue
                            val hit = hit(e, p)
                            if (hit.off <= most && (best == null || hit.off < best!!.off)) best = hit
                        }
                    }
                    x += if (edge || r == 0) 1 else 2 * r
                }
            }
        }
        return best
    }

    private fun hit(e: Int, p: LL): RoadHit {
        val s = shape(e)
        var best = RoadHit(e, s[0], 0.0, Double.MAX_VALUE)
        var along = 0.0
        for (i in 1 until s.size) {
            val (t, off) = closest(p, s[i - 1], s[i])
            val len = distance(s[i - 1], s[i])
            if (off < best.off) best = RoadHit(e, between(s[i - 1], s[i], t), along + len * t, off)
            along += len
        }
        return best
    }

    companion object {
        private const val MAGIC = 0x31474442

        fun open(file: File): RoadGraph = RandomAccessFile(file, "r").use { f ->
            RoadGraph(f.channel.map(FileChannel.MapMode.READ_ONLY, 0, f.length()).order(ByteOrder.LITTLE_ENDIAN))
        }
    }
}
