package bd.shad.cctv

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer

/**
 * Turns the recorder's download (MPEG program stream with H.264 or H.265 video) into a normal MP4
 * that any phone gallery can play. Only the video is kept (these cameras record no sound).
 * The picture itself is copied as it is, so nothing is re-encoded and quality stays the same.
 */
object Remux {
    private class In(f: File) {
        val s: InputStream = BufferedInputStream(FileInputStream(f), 256 * 1024)
        fun u8(): Int { val b = s.read(); if (b < 0) throw EofErr(); return b }
        fun u16(): Int = (u8() shl 8) or u8()
        fun skip(n: Int) { var left = n.toLong(); while (left > 0) { val k = s.skip(left); if (k <= 0) { u8(); left-- } else left -= k } }
        fun read(n: Int): ByteArray { val b = ByteArray(n); var o = 0; while (o < n) { val k = s.read(b, o, n - o); if (k < 0) throw EofErr(); o += k }; return b }
    }

    private class EofErr : IOException("end")

    fun psToMp4(src: File, dst: File, wHint: Int, hHint: Int, progress: (Float) -> Unit = {}): Boolean {
        val total = src.length().coerceAtLeast(1)
        val inp = In(src)
        var hevc: Boolean? = null
        val au = ByteArrayOutputStream()
        var auPts = -1L
        var firstPts = -1L
        var lastUs = -1L
        val params = LinkedHashMap<Int, ByteArray>() // nal type -> data (first seen)
        var muxer: MediaMuxer? = null
        var track = -1
        var wrote = 0
        var readBytes = 0L
        val pending = ArrayList<Pair<ByteArray, Long>>() // AUs waiting for codec info

        fun nals(b: ByteArray): List<ByteArray> {
            val out = ArrayList<ByteArray>()
            var i = 0; var start = -1
            while (i + 3 <= b.size) {
                val sc3 = b[i].toInt() == 0 && b[i + 1].toInt() == 0 && b[i + 2].toInt() == 1
                if (sc3) {
                    if (start >= 0) { var end = i; if (end > start && b[end - 1].toInt() == 0) end--; if (end > start) out += b.copyOfRange(start, end) }
                    start = i + 3; i += 3
                } else i++
            }
            if (start in 0 until b.size) out += b.copyOfRange(start, b.size)
            return out
        }

        fun nalType(n: ByteArray): Int = if (hevc == true) (n[0].toInt() shr 1) and 0x3F else n[0].toInt() and 0x1F

        fun startMuxer(): Boolean {
            val isH = hevc == true
            val ok = if (isH) params.containsKey(32) && params.containsKey(33) && params.containsKey(34) else params.containsKey(7) && params.containsKey(8)
            if (!ok) return false
            val sc = byteArrayOf(0, 0, 0, 1)
            var w = wHint; var h = hHint
            if (!isH) runCatching { Sps.avcSize(params[7]!!) }.getOrNull()?.let { w = it.first; h = it.second }
            if (w <= 0 || h <= 0) { w = 1920; h = 1080 }
            val f = MediaFormat.createVideoFormat(if (isH) MediaFormat.MIMETYPE_VIDEO_HEVC else MediaFormat.MIMETYPE_VIDEO_AVC, w, h)
            if (isH) f.setByteBuffer("csd-0", ByteBuffer.wrap(sc + params[32]!! + sc + params[33]!! + sc + params[34]!!))
            else { f.setByteBuffer("csd-0", ByteBuffer.wrap(sc + params[7]!!)); f.setByteBuffer("csd-1", ByteBuffer.wrap(sc + params[8]!!)) }
            val m = MediaMuxer(dst.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            track = m.addTrack(f); m.start(); muxer = m
            return true
        }

        val info = MediaCodec.BufferInfo()
        fun writeAu(data: ByteArray, pts: Long) {
            if (hevc == null) return
            val list = nals(data)
            val body = ByteArrayOutputStream(data.size + 16)
            var key = false
            for (n in list) {
                if (n.isEmpty()) continue
                val t = nalType(n)
                val isParam = if (hevc == true) t in 32..34 else t == 7 || t == 8
                if (isParam) { if (!params.containsKey(t)) params[t] = n; continue }
                if (hevc == true) { if (t == 35) continue; if (t in 16..21) key = true } else { if (t == 9) continue; if (t == 5) key = true }
                // MediaMuxer expects start codes and makes the MP4's length fields itself. Length-prefixed input
                // could be misread as start codes inside the muxer and stop the whole app.
                body.write(0); body.write(0); body.write(0); body.write(1)
                body.write(n)
            }
            if (body.size() == 0) return
            if (muxer == null) {
                if (!key) return // start at the first full picture
                if (!startMuxer()) return
            }
            if (firstPts < 0) firstPts = pts
            var d = pts - firstPts
            if (d < 0) d += 1L shl 33
            var us = d * 100 / 9
            if (us <= lastUs) us = lastUs + 1
            lastUs = us
            val bb = body.toByteArray()
            info.set(0, bb.size, us, if (key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
            muxer!!.writeSampleData(track, ByteBuffer.wrap(bb), info)
            wrote++
        }

        try {
            // Hikvision files may start with a 40-byte "IMKH" header.
            var a = 0; var b = 0; var c = 0
            while (true) {
                val x = inp.u8(); readBytes++
                if (a == 0 && b == 0 && c == 1) {
                    when (x) {
                        0xBA -> { // pack header
                            val p = inp.read(10); readBytes += 10
                            val stuff = p[9].toInt() and 0x07
                            inp.skip(stuff); readBytes += stuff
                        }
                        0xBC -> { // program stream map: tells H.264 or H.265
                            val len = inp.u16(); val m = inp.read(len); readBytes += 2 + len
                            if (len > 6) {
                                val infoLen = ((m[2].toInt() and 0xFF) shl 8) or (m[3].toInt() and 0xFF)
                                var i = 4 + infoLen + 2
                                while (i + 4 <= m.size - 4) {
                                    val st = m[i].toInt() and 0xFF; val sid = m[i + 1].toInt() and 0xFF
                                    val el = ((m[i + 2].toInt() and 0xFF) shl 8) or (m[i + 3].toInt() and 0xFF)
                                    if (sid in 0xE0..0xEF && hevc == null) { if (st == 0x24) hevc = true else if (st == 0x1B) hevc = false }
                                    i += 4 + el
                                }
                            }
                        }
                        in 0xE0..0xEF -> {
                            val len = inp.u16(); readBytes += 2
                            if (len < 3) { inp.skip(len); readBytes += len }
                            else {
                                inp.u8(); val f2 = inp.u8(); val hl = inp.u8()
                                val hdr = inp.read(hl)
                                var pts = -1L
                                if ((f2 and 0x80) != 0 && hl >= 5) {
                                    pts = ((hdr[0].toLong() and 0x0E) shl 29) or ((hdr[1].toLong() and 0xFF) shl 22) or
                                        ((hdr[2].toLong() and 0xFE) shl 14) or ((hdr[3].toLong() and 0xFF) shl 7) or ((hdr[4].toLong() and 0xFE) shr 1)
                                }
                                val pl = len - 3 - hl
                                val payload = if (pl > 0) inp.read(pl) else ByteArray(0)
                                readBytes += len
                                if (hevc == null) hevc = guessHevc(payload)
                                if (pts >= 0 && pts != auPts) {
                                    if (au.size() > 0 && auPts >= 0) writeAu(au.toByteArray(), auPts)
                                    au.reset(); auPts = pts
                                }
                                au.write(payload)
                                if (readBytes % (4 shl 20) < 70000) progress(readBytes.toFloat() / total)
                            }
                        }
                        0xB9 -> {}
                        in 0xBB..0xFF -> { val len = inp.u16(); inp.skip(len); readBytes += 2 + len }
                        else -> {}
                    }
                    a = 1; b = 1; c = 1 // reset search
                    continue
                }
                a = b; b = c; c = x
            }
        } catch (_: EofErr) {
        } catch (t: Throwable) {
            runCatching { muxer?.stop(); muxer?.release() }
            return false
        } finally { runCatching { inp.s.close() } }
        runCatching { if (au.size() > 0 && auPts >= 0) writeAu(au.toByteArray(), auPts) }
        pending.clear()
        val m = muxer ?: return false
        return runCatching { m.stop(); m.release(); wrote > 0 }.getOrDefault(false)
    }

    private fun guessHevc(p: ByteArray): Boolean? {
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
