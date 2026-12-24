package com.shad.photosearch

import android.Manifest
import android.content.Context
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Takes a steady noise (hiss, a fan, traffic) out of a voice, one channel at a time. For each of 513 tones it keeps the quietest level of the last
 * seconds as the noise, and turns a tone down as long as it is not clearly louder than that.
 */
class Hush(private val strength: Float = 1f) {
    private val n = 1024; private val hop = 256; private val win = FloatArray(n) { sqrt(0.5 - 0.5 * cos(2 * PI * it / n)).toFloat() }
    private val inn = FloatArray(n); private val out = FloatArray(n + hop); private var fill = 0
    private val half = n / 2 + 1; private val calm = FloatArray(half); private val low = FloatArray(half) { Float.MAX_VALUE }; private val parts = Array(8) { FloatArray(half) { Float.MAX_VALUE } }; private var part = 0; private var count = 0; private val gain = FloatArray(half) { 1f }; private var seen = 0
    private val re = FloatArray(n); private val im = FloatArray(n); private val co = FloatArray(n / 2) { cos(2 * PI * it / n).toFloat() }; private val si = FloatArray(n / 2) { sin(2 * PI * it / n).toFloat() }
    /** what comes out is as long as what goes in, and [late] samples behind it */
    val late get() = n
    fun feed(x: FloatArray): FloatArray { val y = FloatArray(x.size); for (i in x.indices) { inn[n - hop + fill] = x[i]; y[i] = out[fill]; fill++; if (fill == hop) { frame(); fill = 0 } }; return y }
    private fun frame() { for (i in 0 until n) { re[i] = inn[i] * win[i]; im[i] = 0f }; fft(false); seen++; val keep = 0.07f + 0.25f * (1 - strength.coerceIn(0f, 1f))
        for (k in 0 until half) { val p = re[k] * re[k] + im[k] * im[k]; calm[k] = if (seen == 1) p else calm[k] * 0.8f + p * 0.2f; if (calm[k] < parts[part][k]) parts[part][k] = calm[k]; low[k] = min(low[k], calm[k])
            // after the start the quietest level is a little under the real noise, so it counts more
            val noise = low[k] * 5.5f * strength; val g = if (calm[k] <= 1e-9f) keep else sqrt(max(0f, 1 - noise / calm[k])).let { max(keep, it) }; gain[k] = if (g > gain[k]) gain[k] * 0.3f + g * 0.7f else gain[k] * 0.75f + g * 0.25f }
        if (++count >= 45) { count = 0; part = (part + 1) % parts.size; parts[part].fill(Float.MAX_VALUE); for (k in 0 until half) { var m = calm[k]; for (q in parts) m = min(m, q[k]); low[k] = m } }
        for (k in 0 until half) { val g = (gain[max(0, k - 1)] + gain[k] * 2 + gain[min(half - 1, k + 1)]) / 4; re[k] *= g; im[k] *= g; if (k in 1 until n / 2) { re[n - k] *= g; im[n - k] *= g } }
        fft(true); System.arraycopy(out, hop, out, 0, n); java.util.Arrays.fill(out, n, n + hop, 0f); for (i in 0 until n) out[i] += re[i] * win[i] / 2f; System.arraycopy(inn, hop, inn, 0, n - hop) }
    private fun fft(back: Boolean) { var j = 0; for (i in 1 until n) { var b = n shr 1; while (j and b != 0) { j = j xor b; b = b shr 1 }; j = j or b; if (i < j) { val a = re[i]; re[i] = re[j]; re[j] = a; val c = im[i]; im[i] = im[j]; im[j] = c } }
        var len = 2; while (len <= n) { val h = len / 2; val step = n / len; for (i in 0 until n step len) for (k in 0 until h) { val wr = co[k * step]; val wi = if (back) si[k * step] else -si[k * step]; val a = i + k; val b = a + h; val xr = re[b] * wr - im[b] * wi; val xi = re[b] * wi + im[b] * wr; re[b] = re[a] - xr; im[b] = im[a] - xi; re[a] += xr; im[a] += xi }; len = len shl 1 }; if (back) for (i in 0 until n) { re[i] = re[i] / n.toFloat(); im[i] = im[i] / n.toFloat() } }
}

/** Cleans a whole recording: sound files become .m4a, videos keep their picture as it is. The first file is never changed. */
object HushFile {
    private fun track(x: MediaExtractor, kind: String) = (0 until x.trackCount).firstOrNull { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith(kind) == true }
    /** [off]: true when it shall stop. [step]: 0 to 1. */
    fun run(c: Context, u: Uri, to: File, strength: Float, off: () -> Boolean, step: (Float) -> Unit) { val x = MediaExtractor(); x.setDataSource(c, u, null); val at = track(x, "audio/") ?: error("There is no sound in this file"); val f = x.getTrackFormat(at); val vt = track(x, "video/"); val all = if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) else 0L
        x.selectTrack(at); val dec = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!); dec.configure(f, null, null, 0); dec.start(); var rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); var ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT); var float = false
        val mux = MediaMuxer(to.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4); var enc: MediaCodec? = null; var aOut = -1; var vOut = -1; var begun = false; var hush = emptyArray<Hush>(); val info = MediaCodec.BufferInfo(); val ei = MediaCodec.BufferInfo(); var first = -1L; var sent = 0L; var skip = 0
        val vx = if (vt != null) MediaExtractor().apply { setDataSource(c, u, null); selectTrack(vt) } else null
        if (vx != null) { val vf = vx.getTrackFormat(vt!!); vOut = mux.addTrack(vf); if (vf.containsKey(MediaFormat.KEY_ROTATION)) mux.setOrientationHint(vf.getInteger(MediaFormat.KEY_ROTATION)) }
        fun begin() { val e = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, ch.coerceAtMost(2)).apply { setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC); setInteger(MediaFormat.KEY_BIT_RATE, if (ch > 1) 192_000 else 128_000); setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 65536) }; enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply { configure(e, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); start() }; hush = Array(ch.coerceAtMost(2)) { Hush(strength) }; skip = hush[0].late }
        fun drain(end: Boolean) { val e = enc ?: return; var turns = 0; while (true) { val k = e.dequeueOutputBuffer(ei, if (end) 20_000 else 0); if (k == MediaCodec.INFO_TRY_AGAIN_LATER) { if (!end || ++turns > 200) return; continue }; if (k == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { aOut = mux.addTrack(e.outputFormat); mux.start(); begun = true; continue }; if (k < 0) continue; if (ei.size > 0 && begun && ei.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) mux.writeSampleData(aOut, e.getOutputBuffer(k)!!, ei); val last = ei.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0; e.releaseOutputBuffer(k, false); if (last) return } }
        fun push(s: ShortArray, len: Int, end: Boolean) { val e = enc ?: return; var i = 0; val cc = hush.size; while (i < len || end) { drain(false); val k = e.dequeueInputBuffer(20_000); if (k < 0) continue; val b = e.getInputBuffer(k)!!; b.clear(); val m = min(len - i, b.remaining() / 2 / cc * cc); b.asShortBuffer().put(s, i, m); i += m; e.queueInputBuffer(k, 0, m * 2, max(0L, first) + sent * 1_000_000L / rate, if (end && i >= len) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0); sent += m / cc; if (end && i >= len) return } }
        fun clean(x0: Array<FloatArray>): ShortArray { val y = Array(hush.size) { hush[it].feed(x0[it]) }; val from = min(skip, y[0].size); skip -= from; val m = y[0].size - from; val s = ShortArray(m * y.size); for (q in y.indices) for (i in 0 until m) s[i * y.size + q] = (y[q][from + i] * 32767f).coerceIn(-32768f, 32767f).toInt().toShort(); return s }
        try { var fed = false; var done = false; while (!done) { if (off()) error("Stopped")
                if (!fed) { val k = dec.dequeueInputBuffer(5000); if (k >= 0) { val z = x.readSampleData(dec.getInputBuffer(k)!!, 0); if (z < 0) { dec.queueInputBuffer(k, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true } else { dec.queueInputBuffer(k, 0, z, x.sampleTime, 0); x.advance() } } }
                val k = dec.dequeueOutputBuffer(info, 5000); if (k == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { val o = dec.outputFormat; rate = o.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = o.getInteger(MediaFormat.KEY_CHANNEL_COUNT); float = o.containsKey(MediaFormat.KEY_PCM_ENCODING) && o.getInteger(MediaFormat.KEY_PCM_ENCODING) == android.media.AudioFormat.ENCODING_PCM_FLOAT; continue }; if (k < 0) continue
                if (info.size > 0) { if (enc == null) begin(); if (first < 0) first = info.presentationTimeUs; val b = dec.getOutputBuffer(k)!!.order(java.nio.ByteOrder.nativeOrder()); b.position(info.offset); b.limit(info.offset + info.size); val cnt: Int; val get: (Int) -> Float; if (float) { val q = b.asFloatBuffer(); cnt = q.remaining(); get = { q.get(it) } } else { val q = b.asShortBuffer(); cnt = q.remaining(); get = { q.get(it) / 32768f } }
                    val m = cnt / ch; val s = clean(Array(hush.size) { q -> FloatArray(m) { get(it * ch + q) } }); push(s, s.size, false); if (all > 0) step(min(0.97f, info.presentationTimeUs.toFloat() / all)) }
                done = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0; dec.releaseOutputBuffer(k, false) }
            if (enc == null) error("There is no sound in this file"); val s = clean(Array(hush.size) { FloatArray(hush[0].late) }); push(s, s.size, true); drain(true); if (!begun) error("The sound could not be written")
            if (vx != null) { val fv = vx.getTrackFormat(vt!!); val b = ByteBuffer.allocateDirect(max(4 shl 20, if (fv.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) fv.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0)); val vi = MediaCodec.BufferInfo(); while (!off()) { val z = vx.readSampleData(b, 0); if (z < 0) break; vi.set(0, z, vx.sampleTime, if (vx.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0); mux.writeSampleData(vOut, b, vi); vx.advance() }; if (off()) error("Stopped") }
            mux.stop(); step(1f)
        } catch (e: Throwable) { to.delete(); throw e } finally { try { dec.stop() } catch (_: Exception) { }; dec.release(); try { enc?.stop() } catch (_: Exception) { }; enc?.release(); x.release(); vx?.release(); try { mux.release() } catch (_: Exception) { } } }
}

/** Clean voice: records with the noise taken out, or takes it out of something that is already there. */
class HushPage(private val a: MainActivity) : Screen {
    override val title = "Clean voice"; override val tag = "hush"; private val box = vbox(a); override val view: View = scroll(a, box); private var force = Api.sp.getInt("hush", 1).coerceIn(0, 2)
    override fun start() { box.removeAllViews()
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Record a clean voice")); addView(Ui.label(a, "The microphone listens the way it does in a call: the voice stays, the room gets quiet.", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 12)) }); val on = Capture.running && Capture.kind == "voice"
            addView(Ui.button(a, if (on) "Stop" else "Start recording") { if (on) Capture.stop(a) else Capture.begin(a, "voice"); box.postDelayed({ if (a.page === this@HushPage) start() }, 700) }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2) }) })
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Clean what you already have")); addView(Ui.label(a, "Takes hiss, fans and traffic out of a sound or a video. A new file is made, the first one stays.", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 6)) })
            addView(flow(a).apply { for ((i, s) in listOf("Gentle", "Normal", "Strong").withIndex()) addView(Ui.chip(a, s, i == force) { force = i; Api.sp.edit().putInt("hush", i).apply(); start() }) })
            addView(tiles(a, tile(a, "audio", "A sound", true) { SongSheet.pick(a) { s -> clean(s.uri, s.name, false) } }, tile(a, "video", "A video", false) { Pick.one(a, "video/*") { u -> clean(u, "Video", true) } })) }) }
    private fun clean(u: Uri, name: String, film: Boolean) { val app = a.applicationContext; var off = false; val s = Sheet(a, "Cleaning", name); val bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000; progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent) }; s.box.addView(bar, LinearLayout.LayoutParams(-1, Ui.dp(a, 10)).apply { bottomMargin = Ui.dp(a, 12) }); s.box.addView(Ui.button(a, "Stop", false) { off = true }); s.d.setCancelable(false); s.show(); var told = 0L
        val to = Safe.free(publicDir(if (film) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_MUSIC, "Clean voice"), Safe.cleanName(name).take(80).ifEmpty { "Sound" } + " clean " + Tools.stamp() + if (film) ".mp4" else ".m4a"); val tmp = File(app.cacheDir, "hush.mp4")
        bg { val why = try { HushFile.run(app, u, tmp, listOf(0.6f, 1f, 1.7f)[force], { off }) { v -> val t = System.currentTimeMillis(); if (t - told > 120) { told = t; ui { bar.progress = (v * 1000).toInt() } } }; tmp.copyTo(to, true); Safe.rescan(app, to); null } catch (e: Throwable) { android.util.Log.w("SyedGallery", "hush", e); if (off) "" else "This file could not be cleaned" } finally { tmp.delete() }
            ui { s.close(); if (a.isDestroyed) return@ui; if (why == null) { Lib.load(app, true); Sheet(a, "It is clean", "${to.name} is in the folder ${to.parentFile?.name}.").apply { row("play", "Play it") { Capture.play(a, to) }; row("send", "Share") { Docs.share(a, to) } }.show() } else if (why.isNotEmpty()) a.toast(why) } } }
}
