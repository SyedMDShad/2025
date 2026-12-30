package com.shad.photosearch

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.view.MotionEvent
import android.view.View
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.*

/** How loud each part of a song is, read from a few short places of the file, so it takes a second and not a minute. */
object Peaks { const val N = 96; private val line = Executors.newSingleThreadExecutor()
    fun get(c: Context, s: Song, then: (FloatArray) -> Unit) = get(c, s.key, s.uri, then)
    fun get(c: Context, key: String, uri: android.net.Uri, then: (FloatArray) -> Unit) { val app = c.applicationContext; line.execute { val f = File(File(app.filesDir, "waves").apply { mkdirs() }, key); val b = try { if (f.length() == N.toLong()) f.readBytes() else null } catch (_: Exception) { null }; val x = if (b != null) FloatArray(N) { (b[it].toInt() and 255) / 255f } else try { read(app, uri).also { v -> f.writeBytes(ByteArray(N) { (v[it] * 255).toInt().toByte() }); f.parentFile?.listFiles()?.let { l -> if (l.size > 2000) l.sortedBy { it.lastModified() }.take(500).forEach { it.delete() } } } } catch (e: Throwable) { android.util.Log.w("SyedGallery", "wave", e); null }; if (x != null) ui { then(x) } } }
    private fun read(c: Context, uri: android.net.Uri): FloatArray { val x = MediaExtractor(); val out = FloatArray(N); var m: MediaCodec? = null; try { x.setDataSource(c, uri, null); val t = (0 until x.trackCount).first { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/") }; x.selectTrack(t); val f = x.getTrackFormat(t); val d = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!); m = d; d.configure(f, null, null, 0); d.start(); val dur = f.getLong(MediaFormat.KEY_DURATION); val info = MediaCodec.BufferInfo(); val until = System.currentTimeMillis() + 9000; var made = 0
            for (i in 0 until N) { if (System.currentTimeMillis() > until) break; x.seekTo(dur * i / N + dur / N / 3, MediaExtractor.SEEK_TO_CLOSEST_SYNC); if (i > 0) d.flush(); var fed = 0; var got = 0; var idle = 0; var top = 0.0
                while (got < 3 && idle < 12) { if (fed < 6) { val k = d.dequeueInputBuffer(4000); if (k >= 0) { val n = x.readSampleData(d.getInputBuffer(k)!!, 0); if (n < 0) { fed = 99; d.queueInputBuffer(k, 0, 0, 0, 0) } else { d.queueInputBuffer(k, 0, n, x.sampleTime, 0); x.advance(); fed++ } } }
                    val k = d.dequeueOutputBuffer(info, 4000); if (k >= 0) { if (info.size > 0) { val b = d.getOutputBuffer(k)!!; b.position(info.offset); b.limit(info.offset + info.size); val q = b.order(java.nio.ByteOrder.nativeOrder()).asShortBuffer(); var sum = 0.0; val n = q.remaining(); for (j in 0 until n) { val v = q.get() / 32768.0; sum += v * v }; if (n > 0) top = max(top, sqrt(sum / n)); got++ }; d.releaseOutputBuffer(k, false) } else idle++ }; out[i] = top.toFloat(); made++ }
            val hi = out.max().coerceAtLeast(0.001f); val mid = if (made > 0) out.take(made).average().toFloat() else 0f; for (i in 0 until N) out[i] = ((if (i < made) out[i] else mid) / hi).pow(0.75f).coerceIn(0f, 1f); return out } finally { try { m?.release() } catch (_: Exception) { }; x.release() } }
}

/** The song as a hill of bars; the finger goes through it. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class Wave(c: Context, private val move: (Float) -> Unit, private val end: (Float) -> Unit) : View(c) { private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val d = resources.displayMetrics.density; private var to = FloatArray(Peaks.N) { 0.14f }; private val now = FloatArray(Peaks.N) { 0.14f }; private var at = 0f; var held = false; private set
    init { contentDescription = "Where the song stands"; isFocusable = true }
    fun shape(x: FloatArray?) { to = x ?: FloatArray(Peaks.N) { 0.14f }; invalidate() }
    fun put(t: Float) { if (!held && abs(t - at) > 0.0004f) { at = t.coerceIn(0f, 1f); invalidate() } }
    override fun onTouchEvent(e: MotionEvent): Boolean { val t = (e.x / width).coerceIn(0f, 1f); when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { held = true; parent.requestDisallowInterceptTouchEvent(true); at = t; move(t) }; MotionEvent.ACTION_MOVE -> { at = t; move(t) }; MotionEvent.ACTION_UP -> { held = false; at = t; end(t) }; MotionEvent.ACTION_CANCEL -> held = false }; invalidate(); return true }
    override fun onDraw(c: Canvas) { val w = width.toFloat() / Peaks.N; val m = height / 2f; var more = false; for (i in now.indices) { val g = to[i]; if (abs(g - now[i]) > 0.004f) { now[i] += (g - now[i]) * 0.16f; more = true } else now[i] = g; val h = max(1.6f * d, now[i] * m * 0.96f); val x = i * w; val k = (at * Peaks.N - i).coerceIn(0f, 1f); val b = w * 0.62f; p.color = Look.alpha(Ui.text, 0x38); c.drawRoundRect(x + (w - b) / 2, m - h, x + (w + b) / 2, m + h, b / 2, b / 2, p); if (k > 0) { p.color = Look.alpha(Ui.accent, (255 * k).toInt()); c.drawRoundRect(x + (w - b) / 2, m - h, x + (w + b) / 2, m + h, b / 2, b / 2, p) } }; p.color = Ui.accent; val x = at * width; c.drawRoundRect(x - 1.3f * d, 2 * d, x + 1.3f * d, height - 2 * d, 2 * d, 2 * d, p); if (held) c.drawCircle(x, m, 7 * d, p); if (more) postInvalidateOnAnimation() }
}

/** Bars that move with the music. */
class Dancer(c: Context, private val ink: Int, private val count: Int = 30) : View(c) { private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val now = FloatArray(count); private val calm = FloatArray(count); var going = false; set(v) { field = v; invalidate() }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Tap.open++ }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); Tap.open-- }
    override fun onDraw(c: Canvas) { if (going) Tap.bars(now) else now.fill(0f); var more = going; val w = width.toFloat() / count; for (i in 0 until count) { calm[i] = if (now[i] > calm[i]) calm[i] + (now[i] - calm[i]) * 0.55f else max(now[i], calm[i] - 0.022f); if (calm[i] > 0.01f) more = true; val h = max(w * 0.28f, calm[i] * height); p.color = Look.alpha(ink, (0x66 + 0x99 * calm[i]).toInt().coerceAtMost(255)); c.drawRoundRect(i * w + w * 0.2f, height - h, (i + 1) * w - w * 0.2f, height.toFloat(), w * 0.3f, w * 0.3f, p) }; if (more) postInvalidateOnAnimation() }
}
