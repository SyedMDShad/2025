package bd.shad.cctv

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer

/**
 * Turns the recorder's download (MPEG program stream with H.264 or H.265 video) into a normal MP4 that any phone gallery can play.
 * The picture is copied as it is, so its quality stays the same. The sound is made quiet in the background and written as AAC.
 */
object Remux {
    /** [sound]: [NONE] the recording has none, [KEPT] it is in the clip, else the kind (see [SoundKind]) that could not be read. */
    class Done(val ok: Boolean, val sound: Int)
    const val NONE = -1; const val KEPT = -2

    /** [level]: how much of the background noise goes, 0 to 10. */
    fun psToMp4(src: File, dst: File, wHint: Int, hHint: Int, level: Int, progress: (Float) -> Unit = {}): Done {
        val kind = soundOf(src) ?: return Done(run(src, dst, wHint, hHint, -1, 0, progress) >= 0, NONE)
        if (SoundKind.known(kind)) {
            // More than nothing: the clip has its sound. Otherwise the pictures are saved without it.
            if (run(src, dst, wHint, hHint, kind, level, progress) > 0) return Done(true, KEPT)
            dst.delete()
        }
        return Done(run(src, dst, wHint, hHint, -1, 0, progress) >= 0, kind)
    }

    /** The kind of sound in the recording, null when there is none. */
    private fun soundOf(src: File): Int? = runCatching {
        FileInputStream(src).use { i ->
            var k: Int? = null
            val f = PsFrames(i) { s -> if (k == null) k = s.kind }
            while (k == null) f.next() ?: break
            k
        }
    }.getOrNull()

    /** Seconds of sound written, below 0 when the clip could not be saved at all. */
    private fun run(src: File, dst: File, wHint: Int, hHint: Int, kind: Int, level: Int, progress: (Float) -> Unit): Int {
        val total = src.length().coerceAtLeast(1)
        val params = LinkedHashMap<Int, ByteArray>() // unit type -> data (first seen)
        var muxer: MediaMuxer? = null
        var track = -1; var voice = -1
        var wrote = 0; var lastUs = -1L; var firstPts = -1L
        var out: SoundOut? = null
        fun mute(t: Throwable) { Log.w(TAG, "sound: ${t.javaClass.simpleName} ${t.message}"); out?.close(); out = null }
        if (kind >= 0) try { out = SoundOut(kind, level) { b, i -> muxer!!.writeSampleData(voice, b, i) } } catch (t: Throwable) { return 0 }
        var secs = 0.0
        val info = MediaCodec.BufferInfo()
        val input = FileInputStream(src)
        try {
            val f = PsFrames(input) { s ->
                val o = out
                if (o != null && firstPts >= 0 && s.kind == kind) try { o.add(Sound(s.ts - firstPts, s.kind, s.data)); secs = o.secs } catch (t: Throwable) { mute(t) }
            }
            var n = 0
            while (true) {
                val fr = f.next() ?: break
                val hevc = f.hevc == true
                val body = ByteArrayOutputStream(fr.nals.sumOf { it.size + 4 })
                var key = false
                for (u in fr.nals) {
                    if (u.isEmpty()) continue
                    val t = Nal.type(u, hevc)
                    if (Nal.isParam(t, hevc)) { if (!params.containsKey(t)) params[t] = u; continue }
                    if (t == (if (hevc) 35 else 9)) continue
                    if (if (hevc) t in 16..21 else t == 5) key = true
                    // MediaMuxer expects start codes and makes the MP4's length fields itself. Length-prefixed input
                    // could be misread as start codes inside the muxer and stop the whole app.
                    body.write(0); body.write(0); body.write(0); body.write(1)
                    body.write(u)
                }
                if (body.size() == 0) continue
                if (muxer == null) {
                    val v = if (key) picture(hevc, params, wHint, hHint) else null // start at the first full picture
                    if (v == null) continue
                    val m = MediaMuxer(dst.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                    track = m.addTrack(v)
                    if (out != null) voice = m.addTrack(SoundOut.format())
                    m.start(); muxer = m
                }
                if (firstPts < 0) firstPts = fr.ts
                val us = maxOf((fr.ts - firstPts) * 100 / 9, lastUs + 1)
                lastUs = us
                val b = body.toByteArray()
                info.set(0, b.size, us, if (key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                muxer!!.writeSampleData(track, ByteBuffer.wrap(b), info)
                wrote++
                if (++n % 100 == 0) progress(f.read.toFloat() / total)
            }
            out?.let { try { it.end(); secs = it.secs } catch (t: Throwable) { mute(t) } }
        } catch (t: Throwable) {
            Log.w(TAG, "mp4: ${t.javaClass.simpleName} ${t.message}")
            runCatching { muxer?.stop() }; runCatching { muxer?.release() }
            return -1
        } finally { runCatching { input.close() }; out?.close() }
        val m = muxer ?: return -1
        val ok = runCatching { m.stop(); true }.getOrDefault(false); runCatching { m.release() }
        return if (!ok || wrote == 0) -1 else if (secs > 0) secs.toInt().coerceAtLeast(1) else 0
    }

    private fun picture(hevc: Boolean, p: Map<Int, ByteArray>, wHint: Int, hHint: Int): MediaFormat? {
        if (!(if (hevc) listOf(32, 33, 34) else listOf(7, 8)).all { it in p }) return null
        val sc = byteArrayOf(0, 0, 0, 1)
        var w = wHint; var h = hHint
        if (!hevc) runCatching { Sps.avcSize(p[7]!!) }.getOrNull()?.let { w = it.first; h = it.second }
        if (w <= 0 || h <= 0) { w = 1920; h = 1080 }
        val f = MediaFormat.createVideoFormat(if (hevc) MediaFormat.MIMETYPE_VIDEO_HEVC else MediaFormat.MIMETYPE_VIDEO_AVC, w, h)
        if (hevc) f.setByteBuffer("csd-0", ByteBuffer.wrap(sc + p[32]!! + sc + p[33]!! + sc + p[34]!!))
        else { f.setByteBuffer("csd-0", ByteBuffer.wrap(sc + p[7]!!)); f.setByteBuffer("csd-1", ByteBuffer.wrap(sc + p[8]!!)) }
        return f
    }
}
