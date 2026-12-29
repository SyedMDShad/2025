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
