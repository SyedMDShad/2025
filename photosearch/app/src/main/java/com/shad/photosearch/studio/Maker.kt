package com.shad.photosearch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.SpeedChangingAudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.*
import androidx.media3.transformer.*
import com.shad.syed.core.bg
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/** Louder or softer, with a soft end. Counts on over a song that starts again. */
@UnstableApi class Gain(private val vol: Float, private val end: Long, private val soft: Long) : BaseAudioProcessor() { private var frames = 0L
    override fun onConfigure(f: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat { if (f.encoding != C.ENCODING_PCM_16BIT) throw AudioProcessor.UnhandledAudioFormatException(f); return if (vol == 1f && end <= 0) AudioProcessor.AudioFormat.NOT_SET else f }
    override fun queueInput(i: ByteBuffer) { val n = i.remaining(); if (n == 0) return; val o = replaceOutputBuffer(n); val ch = inputAudioFormat.channelCount; val rate = inputAudioFormat.sampleRate; i.order(ByteOrder.nativeOrder()); while (i.remaining() >= 2 * ch) { val ms = frames * 1000 / rate; val k = if (end <= 0) vol else vol * ((end - ms).toFloat() / soft).coerceIn(0f, 1f); for (c in 0 until ch) o.putShort((i.short * k).toInt().coerceIn(-32768, 32767).toShort()); frames++ }; i.position(i.limit()); o.flip() } }

@UnstableApi private class Same(val s: Float) : SpeedProvider { override fun getSpeed(t: Long) = s; override fun getNextSpeedChangeTimeUs(t: Long) = C.TIME_UNSET }

/** Writes the film as a new video. The same sums as in the preview, only on the video chip. */
@UnstableApi class Maker(private val c: Context, private val f: Film, private val done: (File?, String) -> Unit) {
    private var tr: Transformer? = null; private val out = File(c.cacheDir, "Video_${Tools.stamp()}.mp4"); private val held = ProgressHolder(); @Volatile private var off = false; private val temp = ArrayList<File>()
    /** photos are made ready first (off the main thread), then the film starts on the main thread */
    fun start() { bg { val shots = HashMap<String, Uri>(); try { for (k in f.cuts) if (k.photo && k.uri !in shots) { val b = Cut.still(c, k.uri, 2560).let { b -> if (k.blank) Bitmap.createScaledBitmap(b, 1280, 1280, false) else b }; val t = File(c.cacheDir, "still_${temp.size}_${Tools.stamp()}.jpg"); temp += t; t.outputStream().use { o -> b.compress(Bitmap.CompressFormat.JPEG, 95, o) }; shots[k.uri] = Uri.fromFile(t) } } catch (x: Throwable) { com.shad.syed.core.ui { end(null, "A photo could not be opened") }; return@bg }
        com.shad.syed.core.ui { if (!off) try { run(shots) } catch (x: Exception) { end(null, x.message ?: "") } } } }
    private fun run(shots: Map<String, Uri>) { val (w, h) = f.size(); val items = f.cuts.indices.map { item(it, w, h, shots) }; val seq = arrayListOf(EditedMediaItemSequence(items))
        f.tune?.let { m -> val mi = MediaItem.Builder().setUri(m.uri).setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(m.start).build()).build(); seq += EditedMediaItemSequence(listOf(EditedMediaItem.Builder(mi).setRemoveVideo(true).setEffects(Effects(listOf<AudioProcessor>(Gain(m.vol, f.len, 1500)), emptyList<Effect>())).build()), true) }
        val comp = Composition.Builder(seq).experimentalSetForceAudioTrack(true).setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL).build()
        val rate = min(60_000_000L, (w.toLong() * h * 30 * 0.13).toLong()).toInt()
        val t = Transformer.Builder(c).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC).setVideoFrameProcessorFactory(DefaultVideoFrameProcessor.Factory.Builder().setSdrWorkingColorSpace(DefaultVideoFrameProcessor.WORKING_COLOR_SPACE_ORIGINAL).build())
            .setEncoderFactory(DefaultEncoderFactory.Builder(c).setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(rate).build()).setEnableFallback(true).build())
            .addListener(object : Transformer.Listener { override fun onCompleted(x: Composition, r: ExportResult) { tr = null; end(out, "") }; override fun onError(x: Composition, r: ExportResult, e: ExportException) { tr = null; android.util.Log.e("Gallery", "film", e); end(null, e.errorCodeName) } }).build(); tr = t; t.start(comp, out.absolutePath) }
    private fun end(o: File?, why: String) { for (t in temp) t.delete(); if (o == null) out.delete(); if (!off) done(o, why) }
    fun progress(): Int = tr?.let { if (it.getProgress(held) == Transformer.PROGRESS_STATE_AVAILABLE) held.progress else -1 } ?: -1
    fun stop() { off = true; tr?.cancel(); tr = null; for (t in temp) t.delete(); out.delete() }

    private fun item(i: Int, w: Int, h: Int, shots: Map<String, Uri>): EditedMediaItem { val k = f.cuts[i]; val from = f.from(i); val sound = ArrayList<AudioProcessor>(); val see = ArrayList<Effect>()
        if (k.speed != 1f && !k.photo) { val s = Same(k.speed); sound += SpeedChangingAudioProcessor(s); see += SpeedChangeEffect(s) }
        if (k.vol != 1f && k.vol > 0f) sound += Gain(k.vol, 0, 1)
        if (k.turn != 0 || k.flip) see += ScaleAndRotateTransformation.Builder().setScale(if (k.flip) -1f else 1f, 1f).setRotationDegrees(((4 - k.turn) % 4) * 90f).build()
        see += Presentation.createForWidthAndHeight(w, h, if (f.fill || k.blank) Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP else Presentation.LAYOUT_SCALE_TO_FIT)
        if (!Grade.plain(k.look)) see += SingleColorLut.createFromCube(Grade.cube(k.look))
        val moves = k.zoom != 1f || k.dx != 0f || k.dy != 0f || k.move != 0 || k.enter > 2 || (f.cuts.getOrNull(i + 1)?.enter ?: 0) > 2; val fades = k.enter != 0 || (f.cuts.getOrNull(i + 1)?.enter ?: 0) != 0
        if (moves) see += Stand(f, i, from, w / h.toFloat()); if (fades) see += Dim(f, i, from)
        val l = f.words.filter { it.text.isNotBlank() && it.to > from && it.from < from + k.len }; if (l.isNotEmpty()) see += OverlayEffect(com.google.common.collect.ImmutableList.copyOf(l.map { Letters(it, w) as TextureOverlay }))
        val b = if (k.photo) EditedMediaItem.Builder(MediaItem.Builder().setUri(shots[k.uri]!!).setMimeType(MimeTypes.IMAGE_JPEG).build()).setDurationUs(k.len * 1000).setFrameRate(30) else EditedMediaItem.Builder(MediaItem.Builder().setUri(k.uri).setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(k.start).setEndPositionMs(k.end).build()).build()).setRemoveAudio(k.vol <= 0f || !k.sound)
        return b.setEffects(Effects(sound, see)).build() }

    private class Stand(val f: Film, val i: Int, val from: Long, val a: Float) : MatrixTransformation { private val p = Pose()
        override fun getMatrix(us: Long): Matrix { f.pose(i, us / 1000 - from, p); return Matrix().apply { postScale(p.scale, p.scale); if (p.turn != 0f) { postScale(a, 1f); postRotate(-p.turn); postScale(1 / a, 1f) }; postTranslate(p.tx * 2, -p.ty * 2) } } }
    private class Dim(val f: Film, val i: Int, val from: Long) : RgbMatrix { private val p = Pose()
        override fun getMatrix(us: Long, hdr: Boolean): FloatArray { f.pose(i, us / 1000 - from, p); val k = (1 - p.black.coerceIn(0f, 1f)) * (1 - p.white.coerceIn(0f, 1f)); val w = p.white.coerceIn(0f, 1f); return floatArrayOf(k, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, k, 0f, w, w, w, 1f) } }
    private class Letters(val t: Words, w: Int) : BitmapOverlay() { private val b = t.picture(w); private fun at(a: Float) = OverlaySettings.Builder().setAlphaScale(a).setBackgroundFrameAnchor((t.x * 2 - 1).coerceIn(-1f, 1f), (1 - t.y * 2).coerceIn(-1f, 1f)).build()
        override fun getBitmap(us: Long) = b
        override fun getOverlaySettings(us: Long): OverlaySettings = at(soft(t, us / 1000)) }
    companion object { /** words come and go within a fifth of a second */ fun soft(t: Words, ms: Long): Float = if (ms < t.from || ms >= t.to) 0f else min(1f, min((ms - t.from + 30) / 200f, (t.to - ms) / 200f)) }
}
