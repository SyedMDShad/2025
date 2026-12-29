package bd.shad.cctv

import java.util.zip.CRC32

/** One picture of a recording: its time (90 kHz) and its data units, without start codes. */
class Frame(val ts: Long, val nals: List<ByteArray>)

/** Small helpers for H.264 and H.265 data units. */
object Nal {
    fun type(n: ByteArray, hevc: Boolean): Int = if (hevc) (n[0].toInt() shr 1) and 0x3F else n[0].toInt() and 0x1F
    fun isParam(t: Int, hevc: Boolean) = if (hevc) t in 32..34 else t == 7 || t == 8
    private fun isKeyType(t: Int, hevc: Boolean) = if (hevc) t in 16..21 else t == 5
    private fun isPicture(t: Int, hevc: Boolean) = if (hevc) t < 32 else t in 1..5

    /** A full picture, which a video can start with. */
    fun isKey(nals: List<ByteArray>, hevc: Boolean) = nals.any { it.isNotEmpty() && isKeyType(type(it, hevc), hevc) }

    /** A fingerprint of the picture itself, so the same picture is known again in another part. */
    fun mark(nals: List<ByteArray>, hevc: Boolean): Int {
        val c = CRC32()
        for (n in nals) if (n.isNotEmpty() && isPicture(type(n, hevc), hevc)) c.update(n)
        return c.value.toInt()
    }

    /** Cuts data with start codes (00 00 01) into its units. */
    fun split(b: ByteArray): List<ByteArray> {
        val out = ArrayList<ByteArray>()
        var i = 0; var start = -1
        while (i + 3 <= b.size) {
            if (b[i + 2] > 1) { i += 3; continue }
            if (b[i].toInt() == 0 && b[i + 1].toInt() == 0 && b[i + 2].toInt() == 1) {
                if (start >= 0) add(b, start, i, out)
                start = i + 3; i += 3
            } else i++
        }
        if (start in 0 until b.size) add(b, start, b.size, out)
        return out
    }

    private fun add(b: ByteArray, from: Int, to: Int, out: ArrayList<ByteArray>) {
        var end = to
        while (end > from && b[end - 1].toInt() == 0) end--
        if (end > from) out += b.copyOfRange(from, end)
    }

    /** H.265 (true) or H.264 (false), from the first parameter set in [p]; null when there is none. */
    fun guess(p: ByteArray): Boolean? {
        for (i in 0 until p.size - 4) {
            if (p[i].toInt() == 0 && p[i + 1].toInt() == 0 && p[i + 2].toInt() == 1) {
                val n = p[i + 3].toInt() and 0xFF
                if ((n and 0x1F) == 7 && (n and 0x80) == 0) return false
                if (((n shr 1) and 0x3F) == 32) return true
            }
        }
        return null
    }
}
