package com.shad.photosearch

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Paint
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Codec
import androidx.media3.transformer.DefaultEncoderFactory
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.*

/** Cutting one sound in the audio editor: the hill of the sound with two handles, both times typed or moved in tenths, and how large the result will be. */
@UnstableApi object CutCard {
    @JvmField val RATES = intArrayOf(64, 96, 128, 192, 256, 320)
    private const val LEAST = 200L
    /** the step that keeps the sound as good as the file has it */
    @JvmStatic fun fits(bytes: Long, ms: Long, video: Boolean): Int { val k = if (video || bytes <= 0 || ms <= 0) 192 else (bytes * 8 / ms).toInt(); return RATES.indexOfFirst { it >= k - 6 }.let { if (it < 0) RATES.size - 1 else it } }
    @JvmStatic fun time(ms: Long): String { val t = (ms + 50) / 100; val s = t / 10; return if (s >= 3600) String.format(Locale.US, "%d:%02d:%02d.%d", s / 3600, s / 60 % 60, s % 60, t % 10) else String.format(Locale.US, "%d:%02d.%d", s / 60, s % 60, t % 10) }
    /** "83.5", "1:23.5" and "1:02:03" are all times; -1 when it is none */
    @JvmStatic fun parse(s: String): Long { val t = s.trim().map { if (it.isDigit()) Character.forDigit(Character.digit(it, 10), 10) else if (it == ',') '.' else it }.joinToString(""); val p = t.split(":"); if (t.isEmpty() || p.size > 3) return -1; var n = 0.0; for ((i, x) in p.withIndex()) { if (x.isEmpty() || x.any { !it.isDigit() && it != '.' } || (i < p.size - 1 && '.' in x)) return -1; n = n * 60 + (x.toDoubleOrNull() ?: return -1) }; return if (n > 1e7) -1 else (n * 1000).roundToLong() }
    @JvmStatic fun long_(c: MediaTools.Clip): Long = if (c.out) c.dur - (c.end - c.start) else c.end - c.start
    @JvmStatic fun about(ms: Long, rate: Int): Long = ms * RATES[rate] / 8 + 1500

    @JvmStatic fun view(a: ToolActivity, m: MediaTools, c: MediaTools.Clip, changed: Runnable): View { val box = vbox(a); lateinit var w: CutWave; lateinit var s: TextView; lateinit var e: TextView; val size = Ui.label(a, "", 14f, Ui.text, true).apply { setPadding(Ui.dp(a, 2), Ui.dp(a, 8), 0, Ui.dp(a, 2)) }
        fun told() { s.text = time(c.start); e.text = time(c.end); w.invalidate(); val l = long_(c); size.text = if (l < LEAST) "Nothing is left" else "Cut version  ${time(l)}  ·  about ${Tools.size(about(l, m.rate()))}"; changed.run() }
        fun put(start: Boolean, t: Long) { if (start) c.start = t.coerceIn(0, max(0, c.end - LEAST)) else c.end = t.coerceIn(min(c.dur, c.start + LEAST), c.dur); told() }
        w = CutWave(a, c, { m.at(c) }, { m.live(c) }, { start, t -> put(start, t) }, { t -> m.from(c, t) }); box.addView(w, LinearLayout.LayoutParams(-1, Ui.dp(a, 92)).apply { topMargin = Ui.dp(a, 10) }); Peaks.get(a, "cut" + (c.uri.toString() + c.bytes).hashCode(), c.uri) { x -> w.shape = x; w.invalidate() }
        fun ask(start: Boolean) { val sh = Sheet(a, if (start) "Start" else "End", "Minutes : seconds, like 1:23.5. This file is ${time(c.dur)} long."); val f = edit(a, "0:00.0", time(if (start) c.start else c.end)).apply { inputType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME; keyListener = android.text.method.DigitsKeyListener.getInstance("0123456789:.,"); gravity = Gravity.CENTER; textSize = 22f }; val err = Ui.label(a, "", 12.5f, Ui.bad); sh.box.addView(f); sh.box.addView(err)
            sh.buttons("Set") { val t = parse(f.text.toString()); val no = when { t < 0 -> "Write it like 1:23.5"; t > c.dur + 99 -> "The file ends at ${time(c.dur)}"; start && t > c.end - LEAST -> "The start must be before ${time(c.end)}"; !start && t < c.start + LEAST -> "The end must be after ${time(c.start)}"; else -> null }; if (no != null) err.text = no else put(start, t); no == null }; sh.show(); f.requestFocus(); f.selectAll(); f.postDelayed({ a.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(f, 0) }, 200) }
        fun side(start: Boolean): TextView { val r = hbox(a).apply { setPadding(0, Ui.dp(a, 6), 0, 0) }; r.addView(Ui.label(a, if (start) "Start" else "End", 13f, Ui.muted, true), LinearLayout.LayoutParams(Ui.dp(a, 42), -2)); fun step(t: String, by: Long, say: String) = r.addView(Ui.chip(a, t, false) { put(start, (if (start) c.start else c.end) + by) }.apply { contentDescription = say })
            step("−", -100, "A tenth of a second earlier"); val v = Ui.label(a, "", 17f, Ui.text, true).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 10)); background = Ui.roundBg(a, Look.alpha(Ui.text, 0x10), 14, 0); Ui.pressable(this); setOnClickListener { ask(start) } }; r.addView(v, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(a, 8) }); step("+", 100, "A tenth of a second later"); step("Here", 0, ""); (r.getChildAt(r.childCount - 1) as TextView).apply { contentDescription = if (start) "Start where it plays now" else "End where it plays now"; setOnClickListener { val t = m.at(c); if (t >= 0) put(start, t) else a.toast("Play it first, then press Here at the right moment.") } }; box.addView(r); return v }
        s = side(true); e = side(false)
        box.addView(a.chips(arrayOf("Keep this part", "Take this part out"), if (c.out) 1 else 0) { c.out = it == 1; told() })
        box.addView(Ui.label(a, "Fade in", 13f, Ui.muted, true).apply { setPadding(0, Ui.dp(a, 6), 0, 0) }); val soft = longArrayOf(0, 1000, 2000, 3000, 5000); val names = arrayOf("None", "1 s", "2 s", "3 s", "5 s"); box.addView(a.chips(names, soft.indexOf(c.soft0).coerceAtLeast(0)) { c.soft0 = soft[it] })
        box.addView(Ui.label(a, "Fade out", 13f, Ui.muted, true).apply { setPadding(0, Ui.dp(a, 6), 0, 0) }); box.addView(a.chips(names, soft.indexOf(c.soft1).coerceAtLeast(0)) { c.soft1 = soft[it] }); box.addView(size); c.told = Runnable { told() }; told(); return box }

    /** Writes AAC at the asked rate; without it every file would come out at the same 128 kbit/s. */
    class Rate(c: android.content.Context, private val kbit: Int) : Codec.EncoderFactory { private val f = DefaultEncoderFactory.Builder(c).setEnableFallback(true).build()
        override fun createForAudioEncoding(format: Format): Codec { val most = min(160_000 * max(1, format.channelCount), if (format.sampleRate > 0) format.sampleRate * 6 * max(1, format.channelCount) else 320_000); return f.createForAudioEncoding(format.buildUpon().setAverageBitrate(min(kbit * 1000, most)).build()) }
        override fun createForVideoEncoding(format: Format): Codec = f.createForVideoEncoding(format)
        override fun audioNeedsEncoding() = true
        override fun videoNeedsEncoding() = f.videoNeedsEncoding()
    }
}

/** Soft beginning and soft end of one piece, [all] ms long. */
@UnstableApi class Fades(private val vol: Float, private val into: Long, private val out: Long, private val all: Long) : BaseAudioProcessor() { private var frames = 0L
    override fun onConfigure(f: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat { if (f.encoding != C.ENCODING_PCM_16BIT) throw AudioProcessor.UnhandledAudioFormatException(f); return f }
    override fun queueInput(i: ByteBuffer) { val n = i.remaining(); if (n == 0) return; val o = replaceOutputBuffer(n); val ch = inputAudioFormat.channelCount; val rate = inputAudioFormat.sampleRate; i.order(ByteOrder.nativeOrder()); while (i.remaining() >= 2 * ch) { val ms = frames * 1000f / rate; var k = vol; if (into > 0) k *= (ms / into).coerceIn(0f, 1f); if (out > 0) k *= ((all - ms) / out).coerceIn(0f, 1f); for (x in 0 until ch) o.putShort((i.short * k).toInt().coerceIn(-32768, 32767).toShort()); frames++ }; i.position(i.limit()); o.flip() }
}

/** The hill of the whole file. The two handles move the part, a touch between them plays from there. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class CutWave(a: ToolActivity, private val c: MediaTools.Clip, private val at: () -> Long, private val live: () -> Boolean, private val move: (Boolean, Long) -> Unit, private val play: (Long) -> Unit) : View(a) { private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val d = resources.displayMetrics.density; var shape = FloatArray(Peaks.N) { 0.2f }; private var held = 0; private val pad = 12 * d
    init { contentDescription = "The sound, with a handle at the start and at the end" }
    private fun x(t: Long) = pad + (width - 2 * pad) * (t.toFloat() / max(1, c.dur))
    private fun t(x: Float) = (((x - pad) / max(1f, width - 2 * pad)).coerceIn(0f, 1f) * c.dur).toLong()
    override fun onTouchEvent(e: MotionEvent): Boolean { when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { parent.requestDisallowInterceptTouchEvent(true); val l = abs(e.x - x(c.start)); val r = abs(e.x - x(c.end)); held = if (min(l, r) > 26 * d) 3 else if (l < r || (l == r && e.x < x(c.start))) 1 else 2 }; MotionEvent.ACTION_MOVE -> if (held in 1..2) move(held == 1, t(e.x)); MotionEvent.ACTION_UP -> { if (held == 3) play(t(e.x)); held = 0 }; MotionEvent.ACTION_CANCEL -> held = 0 }; invalidate(); return true }
    override fun onDraw(k: Canvas) { val m = height / 2f; val w = (width - 2 * pad) / Peaks.N; val l = x(c.start); val r = x(c.end); for (i in 0 until Peaks.N) { val cx = pad + (i + 0.5f) * w; val inside = cx in l..r; val on = inside != c.out; val h = max(1.6f * d, shape[i] * m * 0.82f); p.color = if (on) Ui.accent else Look.alpha(Ui.text, 0x30); k.drawRoundRect(cx - w * 0.31f, m - h, cx + w * 0.31f, m + h, w * 0.31f, w * 0.31f, p) }
        p.color = Ui.text; for (q in floatArrayOf(l, r)) { k.drawRoundRect(q - 1.2f * d, 4 * d, q + 1.2f * d, height - 4 * d, d, d, p); k.drawCircle(q, if (q == l) 9 * d else height - 9 * d, 8 * d, p) }
        val now = at(); if (now >= 0) { p.color = Ui.bad; val q = x(now); k.drawRect(q - d, 0f, q + d, height.toFloat(), p) }; if (live()) postInvalidateDelayed(60) }
}
