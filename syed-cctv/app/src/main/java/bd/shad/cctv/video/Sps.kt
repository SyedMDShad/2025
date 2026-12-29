package bd.shad.cctv

import java.io.ByteArrayOutputStream
import java.io.IOException

/** Reads the picture size from an H.264 sequence header. */
object Sps {
    private class Bits(val b: ByteArray) {
        var pos = 0
        fun bit(): Int { val v = (b[pos shr 3].toInt() shr (7 - (pos and 7))) and 1; pos++; return v }
        fun bits(n: Int): Int { var v = 0; repeat(n) { v = (v shl 1) or bit() }; return v }
        fun ue(): Int { var z = 0; while (bit() == 0) { z++; if (z > 31) throw IOException("bad sps") }; return ((1 shl z) - 1) + bits(z) }
        fun se(): Int { val k = ue(); return if (k and 1 == 1) (k + 1) / 2 else -(k / 2) }
    }

    private fun unescape(n: ByteArray): ByteArray {
        val o = ByteArrayOutputStream(n.size); var z = 0
        for (x in n) {
            val v = x.toInt() and 0xFF
            if (z >= 2 && v == 3) { z = 0; continue }
            o.write(v); z = if (v == 0) z + 1 else 0
        }
        return o.toByteArray()
    }

    /** Picture size from an H.265 sequence header (before cropping). */
    fun hevcSize(nal: ByteArray): Pair<Int, Int> {
        val r = Bits(unescape(nal))
        r.bits(16) // nal header
        r.bits(4)
        val maxSub = r.bits(3)
        r.bit()
        // profile_tier_level
        r.bits(8); r.bits(32); r.bits(32); r.bits(16); r.bits(8) // general profile/flags/level (88 + 8 bits)
        val profPresent = IntArray(maxSub); val levelPresent = IntArray(maxSub)
        for (i in 0 until maxSub) { profPresent[i] = r.bit(); levelPresent[i] = r.bit() }
        if (maxSub > 0) for (i in maxSub until 8) r.bits(2)
        for (i in 0 until maxSub) { if (profPresent[i] == 1) { r.bits(32); r.bits(32); r.bits(24) }; if (levelPresent[i] == 1) r.bits(8) }
        r.ue()
        val chroma = r.ue(); if (chroma == 3) r.bit()
        var w = r.ue(); var h = r.ue()
        if (r.bit() == 1) {
            val l = r.ue(); val rr = r.ue(); val t = r.ue(); val bb = r.ue()
            val sx = if (chroma == 1 || chroma == 2) 2 else 1; val sy = if (chroma == 1) 2 else 1
            w -= (l + rr) * sx; h -= (t + bb) * sy
        }
        return w to h
    }

    fun avcSize(nal: ByteArray): Pair<Int, Int> {
        val r = Bits(unescape(nal))
        r.bits(8) // nal header
        val profile = r.bits(8); r.bits(16); r.ue()
        var chroma = 1
        if (profile in listOf(100, 110, 122, 244, 44, 83, 86, 118, 128, 138, 139, 134, 135)) {
            chroma = r.ue(); if (chroma == 3) r.bit()
            r.ue(); r.ue(); r.bit()
            if (r.bit() == 1) {
                val lists = if (chroma != 3) 8 else 12
                for (i in 0 until lists) if (r.bit() == 1) {
                    val size = if (i < 6) 16 else 64
                    var last = 8; var next = 8
                    for (j in 0 until size) { if (next != 0) next = (last + r.se() + 256) % 256; last = if (next == 0) last else next }
                }
            }
        }
        r.ue()
        val pocType = r.ue()
        if (pocType == 0) r.ue() else if (pocType == 1) { r.bit(); r.se(); r.se(); val n = r.ue(); repeat(n) { r.se() } }
        r.ue(); r.bit()
        val wMbs = r.ue() + 1; val hMap = r.ue() + 1
        val frameOnly = r.bit()
        if (frameOnly == 0) r.bit()
        r.bit()
        var w = wMbs * 16; var h = (2 - frameOnly) * hMap * 16
        if (r.bit() == 1) {
            val l = r.ue(); val rr = r.ue(); val t = r.ue(); val bb = r.ue()
            val cx = if (chroma == 0) 1 else 2; val cy = (if (chroma == 1) 2 else 1) * (2 - frameOnly)
            w -= (l + rr) * cx; h -= (t + bb) * cy
        }
        return w to h
    }
}
