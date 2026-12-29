package bd.shad.cctv

/**
 * The sound track of an RTSP stream. Its clock starts at a number of its own, so the first piece is put where the pictures are at that
 * moment (the recorder sends both in the order they were recorded), and from there its own clock counts.
 */
class Voice(val kind: Int, val rate: Int, val control: String?, private val pt: Int, private val channels: Int) {
    private var zero = -1L
    private var last = 0L
    private var run = 0L

    fun rtp(p: ByteArray, pictures: Long, give: (Sound) -> Unit) {
        val v0 = p[0].toInt() and 0xFF
        if (p[1].toInt() and 0x7F != pt) return
        val raw = ((p[4].toLong() and 0xFF) shl 24) or ((p[5].toLong() and 0xFF) shl 16) or ((p[6].toLong() and 0xFF) shl 8) or (p[7].toLong() and 0xFF)
        var off = 12 + 4 * (v0 and 0x0F)
        if ((v0 and 0x10) != 0 && p.size >= off + 4) off += 4 + 4 * (((p[off + 2].toInt() and 0xFF) shl 8) or (p[off + 3].toInt() and 0xFF))
        var end = p.size
        if ((v0 and 0x20) != 0) end -= p[p.size - 1].toInt() and 0xFF
        if (off >= end) return
        if (zero < 0) { zero = pictures; last = raw }
        run += (raw - last).toInt(); last = raw
        var ts = zero + run * 90000 / rate
        // A clock that runs away from the pictures (a hole, or a recorder that starts it anew) is set again.
        if (kotlin.math.abs(ts - pictures) > 3 * 90_000) { zero = pictures; run = 0; ts = pictures }
        when (kind) {
            SoundKind.AAC -> aac(p, off, end, ts, give)
            SoundKind.MPEG -> if (end - off > 4) give(Sound(ts, kind, p.copyOfRange(off + 4, end)))
            else -> give(Sound(ts, kind, p.copyOfRange(off, end)))
        }
    }

    /** AAC comes with a small table of lengths in front of the frames. */
    private fun aac(p: ByteArray, off: Int, end: Int, ts: Long, give: (Sound) -> Unit) {
        if (end - off < 4) return
        val n = (((p[off].toInt() and 0xFF) shl 8) or (p[off + 1].toInt() and 0xFF)) / 16
        var at = off + 2 + n * 2
        for (i in 0 until n) {
            val h = off + 2 + i * 2; if (h + 1 >= end) return
            val len = (((p[h].toInt() and 0xFF) shl 8) or (p[h + 1].toInt() and 0xFF)) shr 3
            if (len <= 0 || at + len > end) return
            give(Sound(ts + i * 1024L * 90000 / rate, kind, Frames.adts(p.copyOfRange(at, at + len), Frames.RATES.indexOf(rate).coerceAtLeast(0), channels)))
            at += len
        }
    }

    companion object {
        /** The first sound track of a stream's description, null when it has none. */
        fun of(sdp: String): Voice? {
            var on = false; var pt = -1; var name = ""; var rate = 0; var ch = 1; var control: String? = null; var config = ""
            for (raw in sdp.lines()) {
                val l = raw.trim()
                if (l.startsWith("m=")) { if (on) break; on = l.startsWith("m=audio"); if (on) pt = l.split(" ").getOrNull(3)?.toIntOrNull() ?: -1; continue }
                if (!on) continue
                when {
                    l.startsWith("a=rtpmap:$pt ") -> l.substringAfter(' ').split('/').let { name = it[0]; rate = it.getOrNull(1)?.toIntOrNull() ?: 0; ch = it.getOrNull(2)?.toIntOrNull() ?: 1 }
                    l.startsWith("a=fmtp:$pt ") -> config = Regex("config=([0-9a-fA-F]+)").find(l)?.groupValues?.get(1) ?: ""
                    l.startsWith("a=control:") -> control = l.substring(10).trim()
                }
            }
            if (pt < 0) return null
            val kind = SoundKind.ofRtp(name, pt)
            if (kind == SoundKind.AAC && config.length >= 4) config.take(4).toInt(16).let { c -> Frames.RATES.getOrNull((c shr 7) and 15)?.let { rate = it }; ch = ((c shr 3) and 15).coerceAtLeast(1) }
            if (kind == SoundKind.MPEG) rate = 90000
            return Voice(kind, if (rate > 0) rate else 8000, control, pt, ch)
        }
    }
}
