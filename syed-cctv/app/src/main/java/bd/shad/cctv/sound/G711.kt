package bd.shad.cctv

/** G.711, the telephone sound most recorders use: one byte is one sample. */
object G711 {
    private val a = ShortArray(256) { alaw(it) }
    private val u = ShortArray(256) { ulaw(it) }

    private fun alaw(x: Int): Short {
        val v = x xor 0x55; val seg = (v and 0x70) shr 4; var t = (v and 0x0F) shl 4
        t = when (seg) { 0 -> t + 8; 1 -> t + 0x108; else -> (t + 0x108) shl (seg - 1) }
        return (if (v and 0x80 != 0) t else -t).toShort()
    }

    private fun ulaw(x: Int): Short {
        val v = x.inv() and 0xFF; val t = (((v and 0x0F) shl 3) + 0x84) shl ((v and 0x70) shr 4)
        return (if (v and 0x80 != 0) 0x84 - t else t - 0x84).toShort()
    }

    fun decode(b: ByteArray, alaw: Boolean): ShortArray { val t = if (alaw) a else u; return ShortArray(b.size) { t[b[it].toInt() and 0xFF] } }
}
