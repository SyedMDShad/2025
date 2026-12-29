package bd.shad.cctv

import java.io.ByteArrayOutputStream
import java.io.OutputStream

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
