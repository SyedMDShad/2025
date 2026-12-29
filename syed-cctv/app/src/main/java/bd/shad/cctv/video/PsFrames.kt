package bd.shad.cctv

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** Reads pictures one by one out of a recorder's download (MPEG program stream) while it is still coming. */
class PsFrames(input: InputStream, private val onSound: ((Sound) -> Unit)? = null) {
    private class End : IOException("end")
    private val s = BufferedInputStream(input, 256 * 1024)
    /** H.265 (true) or H.264 (false), known once the first pictures came. */
    var hevc: Boolean? = null; private set
    /** Bytes read so far. */
    var read = 0L; private set

    private val au = ByteArrayOutputStream()
    private var auPts = -1L
    private var prev = -1L
    private var wrap = 0L
    private var ended = false

    private fun u8(): Int { val b = s.read(); if (b < 0) throw End(); read++; return b }
    private fun u16(): Int = (u8() shl 8) or u8()
    private fun bytes(n: Int): ByteArray {
        val b = ByteArray(n); var o = 0
        while (o < n) { val k = s.read(b, o, n - o); if (k < 0) throw End(); o += k; read += k }
        return b
    }

    /** The sound of the last two seconds, for whoever begins to listen in the middle. */
    val recent = ArrayDeque<Sound>()
    private val held = ArrayList<Sound>()
    /** Sound that came while a picture was being read is given on only after that picture was handed out. */
    private fun giveSound() {
        if (held.isEmpty()) return
        for (x in held) { onSound?.invoke(x); recent += x }
        held.clear()
        while (recent.size > 1 && recent.last().ts - recent.first().ts > 180_000) recent.removeFirst()
    }

    /** The next picture with its running time, or null at the end of the stream. */
    fun next(): Frame? {
        giveSound()
        val f = read()
        if (f == null) giveSound()
        return f
    }

    private fun read(): Frame? {
        if (ended) return null
        try {
            var a = 1; var b = 1; var c = 1
            while (true) {
                val x = u8()
                if (a == 0 && b == 0 && c == 1) {
                    a = 1; b = 1; c = 1
                    val f = when (x) {
                        0xBA -> { val p = bytes(10); bytes(p[9].toInt() and 0x07); null }
                        0xBC -> { map(bytes(u16())); null }
                        in 0xE0..0xEF -> video(u16())
                        in 0xC0..0xDF -> { sound(x, bytes(u16())); null }
                        in 0xBB..0xFF -> { bytes(u16()); null }
                        else -> null
                    }
                    if (f != null) return f
                    continue
                }
                a = b; b = c; c = x
            }
        } catch (_: End) {
            ended = true
            return if (au.size() > 0 && auPts >= 0) take() else null
        }
    }

    private fun take(): Frame? {
        val d = au.toByteArray(); au.reset()
        if (hevc == null) hevc = Nal.guess(d)
        if (hevc == null) return null
        return Frame(auPts, Nal.split(d))
    }

    /** The stream map says which kind of video it is. */
    private fun map(m: ByteArray) {
        if (m.size <= 6) return
        val infoLen = ((m[2].toInt() and 0xFF) shl 8) or (m[3].toInt() and 0xFF)
        var i = 4 + infoLen + 2
        while (i + 4 <= m.size - 4) {
            val st = m[i].toInt() and 0xFF; val sid = m[i + 1].toInt() and 0xFF
            val el = ((m[i + 2].toInt() and 0xFF) shl 8) or (m[i + 3].toInt() and 0xFF)
            if (sid in 0xC0..0xDF) kinds[sid] = SoundKind.norm(st)
            if (sid in 0xE0..0xEF && hevc == null) { if (st == 0x24) hevc = true else if (st == 0x1B) hevc = false }
            i += 4 + el
        }
    }

    private val kinds = HashMap<Int, Int>()
    private var soundTs = -1L

    /** One piece of sound. Without a time of its own it follows the one before. */
    private fun sound(sid: Int, p: ByteArray) {
        if (onSound == null) return
        if (p.size < 3) return
        val at = 3 + (p[2].toInt() and 0xFF); if (at >= p.size) return
        if ((p[1].toInt() and 0x80) != 0 && p.size >= 8) {
            var t = pts(p, 3) + wrap
            // The clock of sound and pictures starts anew together, but not in the very same moment.
            if (prev >= 0) { if (t < prev - (1L shl 32)) t += 1L shl 33 else if (t > prev + (1L shl 32)) t -= 1L shl 33 }
            soundTs = t
        }
        if (soundTs < 0) return
        val d = p.copyOfRange(at, p.size)
        val kind = kinds[sid] ?: (if (d.size > 1 && d[0].toInt() and 0xFF == 0xFF && d[1].toInt() and 0xF6 == 0xF0) SoundKind.AAC else SoundKind.PCMU)
        held += Sound(soundTs, kind, d)
    }

    private fun video(len: Int): Frame? {
        val p = bytes(len)
        if (len < 3) return null
        val hl = p[2].toInt() and 0xFF
        var done: Frame? = null
        if ((p[1].toInt() and 0x80) != 0 && hl >= 5 && len >= 8) {
            var t = pts(p, 3) + wrap
            if (prev >= 0 && t < prev - (1L shl 32)) { wrap += 1L shl 33; t += 1L shl 33 }
            prev = t
            if (t != auPts) {
                if (au.size() > 0 && auPts >= 0) done = take()
                au.reset(); auPts = t
            }
        }
        val at = 3 + hl
        if (at < len) au.write(p, at, len - at)
        return done
    }

    companion object {
        private fun pts(b: ByteArray, o: Int): Long = ((b[o].toLong() and 0x0E) shl 29) or ((b[o + 1].toLong() and 0xFF) shl 22) or
            ((b[o + 2].toLong() and 0xFE) shl 14) or ((b[o + 3].toLong() and 0xFF) shl 7) or ((b[o + 4].toLong() and 0xFE) shr 1)

        /** The time of the first picture in [d], the start of a recorder's file. */
        fun firstPts(d: ByteArray): Long? = runCatching {
            val f = PsFrames(d.inputStream())
            while (f.auPts < 0) f.next() ?: break
            f.auPts.takeIf { it >= 0 }
        }.getOrNull()
    }
}
