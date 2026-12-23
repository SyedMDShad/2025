package bd.shad.cctv

import java.io.ByteArrayOutputStream
import java.io.OutputStream

/**
 * Keeps only the chosen part of a recorder file while it streams in. Hikvision files are MPEG-PS: one "pack" per
 * video frame, each starting with 00 00 01 BA, and a key frame pack also carries a stream map (00 00 01 BC).
 * The time of each pack comes from its video PTS (90 kHz clock), counted from [basePts] or from the first PTS seen.
 * Output starts at the last key frame before [startSec] and stops at the first key frame after [endSec].
 */
class PsCutter(private val out: OutputStream, private val startSec: Double, private val endSec: Double, basePts: Long?) {
    private var base: Long? = basePts
    private var buf = ByteArray(2 shl 20)
    private var len = 0
    private var scanFrom = 0
    private val gop = ByteArrayOutputStream()
    private var gopKey = false

    var kept = 0L; private set
    var keeping = false; private set
    var done = false; private set
    var sawPts = false; private set
    /** Seconds (from the base) of the first and the latest pack seen, or null before any time is known. */
    var firstSec: Double? = null; private set
    var lastSec = -1.0; private set

    fun feed(b: ByteArray, off: Int, n: Int) {
        if (done || n <= 0) return
        if (len + n > buf.size) {
            if (len + n > 32 shl 20) { len = 0; scanFrom = 0 } // no pack boundary in 32 MB: not usable, start over
            if (n > buf.size) buf = ByteArray(n + (1 shl 20))
            else if (len + n > buf.size) buf = buf.copyOf(maxOf(buf.size * 2, len + n))
        }
        System.arraycopy(b, off, buf, len, n); len += n
        var p0 = find(buf, 0, len, PACK)
        if (p0 < 0) { // nothing useful yet; keep only a short tail
            if (len > 3) { System.arraycopy(buf, len - 3, buf, 0, 3); len = 3 }
            scanFrom = 0; return
        }
        var from = maxOf(p0 + 4, scanFrom)
        while (!done) {
            val p1 = find(buf, from, len, PACK)
            if (p1 < 0) { scanFrom = maxOf(p0 + 4, len - 3); break }
            pack(buf, p0, p1)
            p0 = p1; from = p0 + 4
        }
        if (p0 > 0) {
            System.arraycopy(buf, p0, buf, 0, len - p0); len -= p0
            scanFrom = maxOf(4, scanFrom - p0)
        }
    }

    /** The stream ended: the last pack is complete now. */
    fun finish() {
        if (!done && len > 4) { val p0 = find(buf, 0, len, PACK); if (p0 >= 0) pack(buf, p0, len) }
        len = 0
    }

    private fun pack(b: ByteArray, s: Int, e: Int) {
        var key = false
        var pts: Long? = null
        var i = s + 4
        while (i < e - 4) {
            if (b[i].toInt() == 0 && b[i + 1].toInt() == 0 && b[i + 2].toInt() == 1) {
                val id = b[i + 3].toInt() and 0xff
                if (id == 0xBC) key = true
                else if (pts == null && id in 0xE0..0xEF && i + 14 <= e && (b[i + 7].toInt() and 0x80) != 0) {
                    pts = ptsAt(b, i + 9)
                }
                i += 4
            } else i++
        }
        if (pts != null) {
            sawPts = true
            val bs = base ?: pts.also { base = it }
            var d = (pts - bs) and MASK33
            if (d > (1L shl 32)) d -= (1L shl 33)
            lastSec = d / 90000.0
            if (firstSec == null) firstSec = lastSec
        }
        val len = e - s
        if (!keeping) {
            if (key) { gop.reset(); gopKey = true }
            if (gopKey) {
                if (gop.size() + len > 24 shl 20) { gop.reset(); gopKey = false } else gop.write(b, s, len)
            }
            if (gopKey && lastSec >= startSec - 0.001 && gop.size() > 0) {
                keeping = true
                gop.writeTo(out); kept += gop.size(); gop.reset()
            }
            return
        }
        if (lastSec > endSec && (key || lastSec > endSec + 4)) { done = true; return }
        out.write(b, s, len); kept += len
    }

    companion object {
        private val PACK = byteArrayOf(0, 0, 1, 0xBA.toByte())
        private const val MASK33 = (1L shl 33) - 1

        fun ptsAt(b: ByteArray, o: Int): Long {
            val b0 = b[o].toLong() and 0xff; val b1 = b[o + 1].toLong() and 0xff; val b2 = b[o + 2].toLong() and 0xff
            val b3 = b[o + 3].toLong() and 0xff; val b4 = b[o + 4].toLong() and 0xff
            return ((b0 shr 1) and 7 shl 30) or (b1 shl 22) or ((b2 shr 1) shl 15) or (b3 shl 7) or (b4 shr 1)
        }

        fun find(b: ByteArray, from: Int, to: Int, pat: ByteArray): Int {
            var i = maxOf(0, from)
            while (i <= to - 4) {
                if (b[i + 2].toInt() > 1) { i += 3; continue }
                if (b[i] == pat[0] && b[i + 1] == pat[1] && b[i + 2] == pat[2] && b[i + 3] == pat[3]) return i
                i++
            }
            return -1
        }

        /** The first video PTS in a piece of PS data, or null. */
        fun firstPts(b: ByteArray, n: Int): Long? {
            var i = 0
            while (i < n - 14) {
                if (b[i].toInt() == 0 && b[i + 1].toInt() == 0 && b[i + 2].toInt() == 1) {
                    val id = b[i + 3].toInt() and 0xff
                    if (id in 0xE0..0xEF && (b[i + 7].toInt() and 0x80) != 0) return ptsAt(b, i + 9)
                    i += 4
                } else i++
            }
            return null
        }
    }
}

/**
 * Wraps H.264 / H.265 pictures from an RTSP stream into MPEG-PS, the same form a recorder download has, so the
 * rest of the saving steps work unchanged. Parameter sets are repeated before each key picture.
 */
class PsWriter(private val out: OutputStream, private val hevc: Boolean) {
    private val params = LinkedHashMap<Int, ByteArray>()
    var written = 0L; private set

    private fun type(n: ByteArray) = if (hevc) (n[0].toInt() shr 1) and 0x3F else n[0].toInt() and 0x1F
    private fun isParam(t: Int) = if (hevc) t in 32..34 else t == 7 || t == 8
    private fun isKey(t: Int) = if (hevc) t in 16..21 else t == 5

    fun param(n: ByteArray) { if (n.isNotEmpty()) { val t = type(n); if (isParam(t)) params[t] = n } }

    fun au(nals: List<ByteArray>, pts: Long) {
        var key = false
        val es = ByteArrayOutputStream()
        for (n in nals) {
            if (n.isEmpty()) continue
            val t = type(n)
            if (isParam(t)) { params[t] = n; continue }
            if (isKey(t)) key = true
        }
        if (key) for (p in params.values) { es.write(SC); es.write(p) }
        for (n in nals) {
            if (n.isEmpty() || isParam(type(n))) continue
            es.write(SC); es.write(n)
        }
        if (es.size() == 0) return
        val data = es.toByteArray()
        val b = ByteArrayOutputStream(data.size + 64)
        // pack header (SCR not used by our reader)
        b.write(byteArrayOf(0, 0, 1, 0xBA.toByte(), 0x44, 0, 4, 0, 4, 1, 1, 0x89.toByte(), 0xC3.toByte(), 0xF8.toByte()))
        if (key) {
            // program stream map: one video stream
            val st = if (hevc) 0x24 else 0x1B
            b.write(byteArrayOf(0, 0, 1, 0xBC.toByte(), 0, 14, 0xE0.toByte(), 0xFF.toByte(), 0, 0, 0, 4, st.toByte(), 0xE0.toByte(), 0, 0, 0, 0, 0, 0))
        }
        val p = pts and ((1L shl 33) - 1)
        var off = 0
        var first = true
        while (off < data.size) {
            val hdr = if (first) 8 else 3
            val n = minOf(data.size - off, 65535 - hdr)
            b.write(byteArrayOf(0, 0, 1, 0xE0.toByte()))
            val len = n + hdr
            b.write(len ushr 8); b.write(len and 0xFF)
            b.write(0x80)
            if (first) {
                b.write(0x80); b.write(5)
                b.write((0x21 or ((p ushr 29) and 0x0E).toInt()))
                b.write(((p ushr 22) and 0xFF).toInt())
                b.write((((p ushr 14) and 0xFE) or 1).toInt())
                b.write(((p ushr 7) and 0xFF).toInt())
                b.write((((p shl 1) and 0xFE) or 1).toInt())
            } else { b.write(0); b.write(0) }
            b.write(data, off, n)
            off += n; first = false
        }
        b.writeTo(out); written += b.size()
    }

    fun flush() = out.flush()

    companion object { private val SC = byteArrayOf(0, 0, 0, 1) }
}
