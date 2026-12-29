package bd.shad.cctv

import java.io.ByteArrayOutputStream

/** Puts AAC (ADTS) and MPEG sound back into whole frames, each with its time, however the recorder cut them up. */
class Frames(private val kind: Int) {
    class One(val ts: Long, val data: ByteArray, val rate: Int, val channels: Int, val samples: Int)
    private var buf = ByteArray(0)
    private var next = -1L

    fun add(ts: Long, d: ByteArray): List<One> {
        // The time belongs to the first frame that starts in this piece; what is left from before keeps its own.
        val carried = buf.size
        buf += d
        val out = ArrayList<One>(); var i = 0
        if (next < 0 || carried == 0) next = ts
        while (true) {
            val h = head(buf, i)
            if (h == null) { if (i + 7 > buf.size) break; i++; continue }
            if (i + h[0] > buf.size) break
            if (i >= carried && carried > 0 && out.lastOrNull()?.let { true } != null && kotlin.math.abs(next - ts) > 9000) next = ts
            out += One(next, buf.copyOfRange(i, i + h[0]), h[1], h[2], h[3])
            next += h[3] * 90000L / h[1]; i += h[0]
        }
        buf = buf.copyOfRange(i.coerceAtMost(buf.size), buf.size)
        if (buf.size > 1 shl 16) buf = ByteArray(0)
        return out
    }

    /** Length, rate, channels and samples of the frame at [i], null when none starts there. */
    private fun head(b: ByteArray, i: Int): IntArray? {
        if (i + 7 > b.size) return null
        fun u(k: Int) = b[i + k].toInt() and 0xFF
        if (u(0) != 0xFF) return null
        if (kind == SoundKind.AAC) {
            if (u(1) and 0xF6 != 0xF0) return null
            val r = RATES.getOrNull((u(2) shr 2) and 15) ?: return null
            val len = ((u(3) and 3) shl 11) or (u(4) shl 3) or (u(5) shr 5)
            return if (len < 8) null else intArrayOf(len, r, (((u(2) and 1) shl 2) or (u(3) shr 6)).coerceAtLeast(1), 1024)
        }
        if (u(1) and 0xE0 != 0xE0) return null
        val ver = (u(1) shr 3) and 3; val layer = 4 - ((u(1) shr 1) and 3); val br = u(2) shr 4; val sr = (u(2) shr 2) and 3
        if (ver == 1 || layer == 4 || layer == 1 || br == 0 || br == 15 || sr == 3) return null
        val rate = intArrayOf(44100, 48000, 32000)[sr] shr (when (ver) { 3 -> 0; 2 -> 1; else -> 2 })
        val kb = if (ver == 3) (if (layer == 2) M1L2 else M1L3)[br] else M2[br]
        val samples = if (layer == 3 && ver != 3) 576 else 1152
        return intArrayOf(samples / 8 * kb * 1000 / rate + ((u(2) shr 1) and 1), rate, if (u(3) shr 6 == 3) 1 else 2, samples)
    }

    companion object {
        val RATES = listOf(96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000, 7350)
        private val M1L2 = intArrayOf(0, 32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384)
        private val M1L3 = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320)
        private val M2 = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)

        /** Puts the head on a bare AAC frame that makes it readable on its own. */
        fun adts(frame: ByteArray, rateIndex: Int, channels: Int): ByteArray {
            val n = frame.size + 7; val o = ByteArrayOutputStream(n)
            o.write(0xFF); o.write(0xF1); o.write((1 shl 6) or (rateIndex shl 2) or (channels shr 2))
            o.write(((channels and 3) shl 6) or (n shr 11)); o.write((n shr 3) and 0xFF); o.write(((n and 7) shl 5) or 0x1F); o.write(0xFC)
            o.write(frame); return o.toByteArray()
        }
    }
}
