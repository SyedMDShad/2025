package com.shad.photosearch

import android.content.Context
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.text.TextOutput
import com.shad.syed.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import kotlin.math.*

/** How everything sounds: one setting for the music and for the films. The work is done on the numbers of the sound itself, so it is the same on every phone and with every headset. */
object Ear {
    val HZ = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
    const val MOST = 12f
    @Volatile var on = false; @Volatile var pre = 0f; @Volatile var bands = FloatArray(10); /** 0 to 1 */ @Volatile var bass = 0f; @Volatile var treble = 0f; /** -1 left, 1 right */ @Volatile var side = 0f; /** 1 as recorded, 0 narrow, 2 wide */ @Volatile var wide = 1f; @Volatile var mono = false
    /** quiet and loud recordings come out alike */
    @Volatile var even = false
    /** the name of the chosen preset, or nothing */
    @Volatile var name = "Flat"
    /** counts up with each change, so that the running sound takes it over */
    @Volatile var turn = 0; private set
    class Preset(val name: String, val pre: Float, val bands: FloatArray, val bass: Float = 0f, val treble: Float = 0f, val own: Boolean = false)
    private fun p(n: String, pre: Float, vararg b: Int, bass: Float = 0f, treble: Float = 0f) = Preset(n, pre, FloatArray(10) { b[it].toFloat() }, bass, treble)
    val PRESETS = listOf(p("Flat", 0f, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0), p("Speech", -2f, -10, -7, -3, 0, 1, 3, 5, 4, 1, -2), p("Recitation", -2f, -6, -3, 0, 1, 0, 1, 3, 3, 2, 1), p("Nasheed", -2f, 0, 1, 2, 1, 0, 1, 2, 3, 2, 1), p("Film", -3f, 4, 4, 2, 0, -1, 1, 3, 3, 2, 2),
        p("Bass", -5f, 7, 6, 5, 2, 0, 0, 0, 0, 0, 0, bass = .25f), p("Bass and treble", -5f, 6, 5, 3, 0, -2, -1, 1, 3, 5, 5), p("Clear", -3f, -1, -1, 0, 0, 0, 1, 3, 4, 4, 3), p("Soft", -1f, 2, 2, 1, 0, 0, -1, -2, -3, -4, -4), p("Pop", -3f, -1, 0, 2, 4, 4, 2, 0, -1, -1, -1),
        p("Rock", -4f, 5, 4, 2, 0, -1, 0, 2, 3, 4, 4), p("Classical", -3f, 4, 3, 2, 1, -1, -1, 0, 2, 3, 3), p("Small speaker", -4f, -8, -4, 3, 4, 2, 1, 2, 3, 2, 0), p("Headphones", -3f, 3, 4, 2, 0, -1, 0, 1, 2, 3, 3))
    fun own(): List<Preset> = try { val a = JSONArray(Api.sp.getString("ear_own", "[]")); (0 until a.length()).map { val o = a.getJSONObject(it); Preset(o.getString("n"), o.optDouble("p").toFloat(), floats(o.getJSONArray("b")), o.optDouble("l").toFloat(), o.optDouble("h").toFloat(), true) } } catch (_: Exception) { emptyList() }
    private fun floats(a: JSONArray) = FloatArray(10) { a.optDouble(it, 0.0).toFloat().coerceIn(-MOST, MOST) }
    private fun keepOwn(l: List<Preset>) = Api.sp.edit().putString("ear_own", JSONArray().also { a -> for (x in l) a.put(JSONObject().put("n", x.name).put("p", x.pre.toDouble()).put("b", JSONArray().also { b -> for (v in x.bands) b.put(v.toDouble()) }).put("l", x.bass.toDouble()).put("h", x.treble.toDouble())) }.toString()).apply()
    fun saveAs(n: String) { keepOwn(own().filter { it.name != n } + Preset(n, pre, bands.copyOf(), bass, treble, true)); name = n; changed() }
    fun forget(n: String) { keepOwn(own().filter { it.name != n }); if (name == n) name = ""; changed() }
    fun take(x: Preset) { pre = x.pre; bands = x.bands.copyOf(); bass = x.bass; treble = x.treble; name = x.name; on = true; changed() }
    /** new numbers for the sound that plays now; [keep] also for the next time */
    fun changed(keep: Boolean = true) { turn++; if (keep) Api.sp.edit().putString("ear", JSONObject().put("on", on).put("p", pre.toDouble()).put("b", JSONArray().also { b -> for (v in bands) b.put(v.toDouble()) }).put("l", bass.toDouble()).put("h", treble.toDouble()).put("s", side.toDouble()).put("w", wide.toDouble()).put("m", mono).put("e", even).put("n", name).toString()).apply() }
    private var read = false
    fun load() { if (read) return; read = true; try { val o = JSONObject(Api.sp.getString("ear", null) ?: return); on = o.optBoolean("on"); pre = o.optDouble("p", 0.0).toFloat(); bands = floats(o.getJSONArray("b")); bass = o.optDouble("l", 0.0).toFloat(); treble = o.optDouble("h", 0.0).toFloat(); side = o.optDouble("s", 0.0).toFloat(); wide = o.optDouble("w", 1.0).toFloat(); mono = o.optBoolean("m"); even = o.optBoolean("e"); name = o.optString("n") } catch (_: Exception) { } }
    /** louder than the phone alone can: 1 to 2, only for the film that is open */
    @Volatile var boost = 1f
}

/** One step of an equalizer (after the well known cookbook of Robert Bristow-Johnson). */
class Bend(private val ch: Int) { private var b0 = 1.0; private var b1 = 0.0; private var b2 = 0.0; private var a1 = 0.0; private var a2 = 0.0; private val z1 = DoubleArray(ch); private val z2 = DoubleArray(ch); var idle = true; private set
    private fun put(x0: Double, x1: Double, x2: Double, y0: Double, y1: Double, y2: Double) { b0 = x0 / y0; b1 = x1 / y0; b2 = x2 / y0; a1 = y1 / y0; a2 = y2 / y0 }
    fun peak(rate: Int, hz: Float, db: Float, q: Double = 1.41) { idle = abs(db) < 0.05f || hz > rate * 0.45f; if (idle) return; val a = 10.0.pow(db / 40.0); val w = 2 * PI * hz / rate; val al = sin(w) / (2 * q); val c = cos(w); put(1 + al * a, -2 * c, 1 - al * a, 1 + al / a, -2 * c, 1 - al / a) }
    fun shelf(rate: Int, hz: Float, db: Float, high: Boolean) { idle = abs(db) < 0.05f; if (idle) return; val a = 10.0.pow(db / 40.0); val w = 2 * PI * min(hz, rate * 0.4f) / rate; val c = cos(w); val s = sin(w) / 2 * sqrt(2.0); val r = 2 * sqrt(a) * s
        if (high) put(a * ((a + 1) + (a - 1) * c + r), -2 * a * ((a - 1) + (a + 1) * c), a * ((a + 1) + (a - 1) * c - r), (a + 1) - (a - 1) * c + r, 2 * ((a - 1) - (a + 1) * c), (a + 1) - (a - 1) * c - r)
        else put(a * ((a + 1) - (a - 1) * c + r), 2 * a * ((a - 1) - (a + 1) * c), a * ((a + 1) - (a - 1) * c - r), (a + 1) + (a - 1) * c + r, -2 * ((a - 1) + (a + 1) * c), (a + 1) + (a - 1) * c - r) }
    fun run(d: FloatArray, n: Int) { if (idle) return; for (c in 0 until ch) { var s1 = z1[c]; var s2 = z2[c]; var i = c; for (k in 0 until n) { val x = d[i].toDouble(); val y = b0 * x + s1; s1 = b1 * x - a1 * y + s2; s2 = b2 * x - a2 * y; d[i] = y.toFloat(); i += ch }; z1[c] = if (abs(s1) < 1e-15) 0.0 else s1; z2[c] = if (abs(s2) < 1e-15) 0.0 else s2 } }
    fun clear() { z1.fill(0.0); z2.fill(0.0) }
    /** how loud a tone comes out, in decibels; for the curve on the page */
    fun at(rate: Int, hz: Double): Double { if (idle) return 0.0; val w = 2 * PI * hz / rate; fun m(x: Double, y: Double, z: Double): Double { val re = x + y * cos(w) + z * cos(2 * w); val im = -(y * sin(w) + z * sin(2 * w)); return re * re + im * im }; return 10 * log10(m(b0, b1, b2) / m(1.0, a1, a2)) } }

/** Changes the numbers of the sound by what [Ear] says. Nothing of Android in it, so a test can listen to it. */
class Shaper(private val rate: Int, private val ch: Int) {
    private val peaks = Array(10) { Bend(ch) }; private val low = Bend(ch); private val high = Bend(ch); private var turn = -1; private var gain = 1f; private var on = false; private var side = 0f; private var wide = 1f; private var mono = false; private var even = false
    // the brake: looks 3 ms ahead, so loud places are held down before they are heard and nothing cracks
    private val look = max(16, rate * 3 / 1000); private val late = FloatArray(look * ch); private var at = 0; private var hold = 1f; private val fall = 1f - exp(-5f / look); private val rise = 1f - exp(-1f / (rate * 0.12f)); private var need = 1f; private var stay = 0
    private var power = 0.0; private var level = 1f
    private fun fit() { turn = Ear.turn; on = Ear.on; val b = Ear.bands; for (i in 0 until 10) peaks[i].peak(rate, Ear.HZ[i], b[i]); low.shelf(rate, 95f, Ear.bass * 12f, false); high.shelf(rate, 7000f, Ear.treble * 12f, true); gain = 10f.pow(Ear.pre / 20f); side = Ear.side; wide = Ear.wide; mono = Ear.mono; even = Ear.even }
    val busy: Boolean get() { if (turn != Ear.turn) fit(); return on || even || Ear.boost > 1.001f || hold < 0.999f }
    fun run(d: FloatArray, n: Int) { if (turn != Ear.turn) fit()
        if (on) { if (gain != 1f) for (i in 0 until n * ch) d[i] *= gain; for (x in peaks) x.run(d, n); low.run(d, n); high.run(d, n)
            if (ch == 2) { val l = min(1f, 1f - side); val r = min(1f, 1f + side); var i = 0; if (mono || wide != 1f || side != 0f) for (k in 0 until n) { val m = (d[i] + d[i + 1]) / 2; val s = if (mono) 0f else (d[i] - d[i + 1]) / 2 * wide; d[i] = (m + s) * l; d[i + 1] = (m - s) * r; i += 2 } } }
        val b = Ear.boost; if (even) balance(d, n) else level = 1f; val g = b * (if (even) level else 1f); if (g != 1f) for (i in 0 until n * ch) d[i] *= g
        brake(d, n) }
    /** goes slowly towards one loudness; silence does not turn it up */
    private fun balance(d: FloatArray, n: Int) { var s = 0.0; for (i in 0 until n * ch) s += d[i] * d[i]; s /= max(1, n * ch); val t = n.toDouble() / rate; if (s > 1e-5) { val k = 1 - exp(-t / 1.6); power = if (power == 0.0) s else power + (s - power) * k; val want = (0.14 / sqrt(power)).coerceIn(0.35, 4.0).toFloat(); level += (want - level) * (1 - exp(-t / 1.2)).toFloat() } }
    private fun brake(d: FloatArray, n: Int) { var i = 0; for (k in 0 until n) { var p = 0f; for (c in 0 until ch) p = max(p, abs(d[i + c])); val w = if (p > LID) LID / p else 1f
            if (w < need) { need = w; stay = look } else if (stay > 0) stay-- else need = w
            hold += (need - hold) * if (need < hold) fall else rise; if (hold > 0.9999f && need == 1f) hold = 1f
            for (c in 0 until ch) { val o = late[at + c] * hold; late[at + c] = d[i + c]; d[i + c] = if (o > 1f) 1f else if (o < -1f) -1f else o }; at += ch; if (at >= late.size) at = 0; i += ch } }
    fun clear() { for (x in peaks) x.clear(); low.clear(); high.clear(); late.fill(0f); at = 0; hold = 1f; need = 1f; stay = 0; power = 0.0; level = 1f }
    companion object { private const val LID = 0.97f
        /** the whole curve of the equalizer at these tones */
        fun curve(hz: DoubleArray): FloatArray { val r = 48000; val l = List(10) { Bend(1).apply { peak(r, Ear.HZ[it], Ear.bands[it]) } } + Bend(1).apply { shelf(r, 95f, Ear.bass * 12f, false) } + Bend(1).apply { shelf(r, 7000f, Ear.treble * 12f, true) }; return FloatArray(hz.size) { i -> (l.sumOf { it.at(r, hz[i]) } + Ear.pre).toFloat() } } }
}

/** The last two seconds of what was played, for the dancing bars. No microphone, no permission. */
object Tap { private const val SIZE = 1 shl 17; private val ring = FloatArray(SIZE); @Volatile private var at = 0L; @Volatile var rate = 48000; private set; /** somebody is looking */ @Volatile var open = 0
    fun put(d: FloatArray, n: Int, ch: Int, r: Int) { if (open <= 0) return; rate = r; var p = at; var i = 0; for (k in 0 until n) { ring[(p and (SIZE - 1L)).toInt()] = if (ch > 1) (d[i] + d[i + 1]) / 2 else d[i]; p++; i += ch }; at = p }
    private const val N = 2048; private val re = FloatArray(N); private val im = FloatArray(N); private val win = FloatArray(N) { (0.5 - 0.5 * cos(2 * PI * it / (N - 1))).toFloat() }
    /** how strong each of [out].size parts between 40 and 16000 Hz is, 0 to 1; the sound comes out of the phone about a third of a second after it was made */
    fun bars(out: FloatArray, late: Float = 0.33f) { val end = at - (rate * late).toLong(); if (end < N) { out.fill(0f); return }; for (i in 0 until N) { re[i] = ring[((end - N + i) and (SIZE - 1L)).toInt()] * win[i]; im[i] = 0f }; fft(re, im)
        val lo = ln(40.0); val hi = ln(16000.0); for (b in out.indices) { val f0 = exp(lo + (hi - lo) * b / out.size); val f1 = exp(lo + (hi - lo) * (b + 1) / out.size); val i0 = max(1, (f0 * N / rate).toInt()); val i1 = max(i0 + 1, (f1 * N / rate).toInt()).coerceAtMost(N / 2); var m = 0f; for (i in i0 until i1) m = max(m, re[i] * re[i] + im[i] * im[i]); val db = 10 * log10(m / (N * N / 16f) + 1e-9f) + b * 14f / out.size; out[b] = ((db + 58) / 52).coerceIn(0f, 1f) } }
    fun fft(re: FloatArray, im: FloatArray) { val n = re.size; var j = 0; for (i in 1 until n) { var b = n shr 1; while (j and b != 0) { j = j xor b; b = b shr 1 }; j = j or b; if (i < j) { var t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t } }
        var len = 2; while (len <= n) { val a = -2 * PI / len; val wr = cos(a).toFloat(); val wi = sin(a).toFloat(); var i = 0; while (i < n) { var cr = 1f; var ci = 0f; for (k in 0 until len / 2) { val p = i + k; val q = p + len / 2; val xr = re[q] * cr - im[q] * ci; val xi = re[q] * ci + im[q] * cr; re[q] = re[p] - xr; im[q] = im[p] - xi; re[p] += xr; im[p] += xi; val nr = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = nr }; i += len }; len = len shl 1 } }
}

/** [Shaper] inside the player. */
@OptIn(UnstableApi::class)
class EarProcessor : BaseAudioProcessor() { private var s: Shaper? = null; private var f = FloatArray(0); private var was = 0 to 0
    override fun onConfigure(x: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat { if (x.encoding != C.ENCODING_PCM_16BIT) throw AudioProcessor.UnhandledAudioFormatException(x); return x }
    override fun onFlush() { val x = inputAudioFormat; val k = x.sampleRate to x.channelCount; if (k.first > 0 && k.second > 0 && (s == null || k != was)) { s = Shaper(k.first, k.second); was = k } else s?.clear() }
    override fun onReset() { s = null; was = 0 to 0 }
    override fun queueInput(b: ByteBuffer) { val ch = max(1, inputAudioFormat.channelCount); val c = b.remaining() / 2; if (c == 0) return; val o = replaceOutputBuffer(c * 2); val x = s; val busy = x?.busy == true
        if (!busy && Tap.open <= 0) { o.put(b); o.flip(); return }
        if (f.size < c) f = FloatArray(c); val d = f; for (i in 0 until c) d[i] = b.short / 32768f; if (busy) x!!.run(d, c / ch); Tap.put(d, c / ch, ch, inputAudioFormat.sampleRate); for (i in 0 until c) o.putShort((d[i] * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()); o.flip() }
}

/** Every player of the app is made here. */
@OptIn(UnstableApi::class)
object Players {
    /** the words of a film come this much later (or earlier), in thousandths of a second; only for words that are inside the film */
    @Volatile var late = 0L
    private class Factory(c: Context) : DefaultRenderersFactory(c) {
        override fun buildAudioSink(c: Context, float: Boolean, params: Boolean): AudioSink = DefaultAudioSink.Builder(c).setEnableFloatOutput(false).setEnableAudioTrackPlaybackParams(params).setAudioProcessors(arrayOf<AudioProcessor>(EarProcessor())).build()
        override fun buildTextRenderers(c: Context, o: TextOutput, l: Looper, mode: Int, out: ArrayList<Renderer>) { val x = ArrayList<Renderer>(); super.buildTextRenderers(c, o, l, mode, x); for (r in x) out += moved(r) }
        /** the same reader of words, told another time */
        private fun moved(r: Renderer): Renderer = java.lang.reflect.Proxy.newProxyInstance(Renderer::class.java.classLoader, arrayOf<Class<*>>(Renderer::class.java)) { p, m, a -> try { when {
            m.name == "render" && a != null && a.size == 2 -> { a[0] = max(0L, (a[0] as Long) - late * 1000); m.invoke(r, *a) }
            m.name == "equals" && a?.size == 1 -> a[0] === p
            a == null -> m.invoke(r); else -> m.invoke(r, *a) } } catch (e: java.lang.reflect.InvocationTargetException) { throw e.targetException } } as Renderer
    }
    fun make(c: Context, film: Boolean): ExoPlayer { Ear.load(); return ExoPlayer.Builder(c, Factory(c).setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON).setEnableDecoderFallback(true)).apply { if (film) setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(androidx.media3.datasource.DefaultDataSource.Factory(c, WebSource.Maker))) }.setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_LOCAL)
        .setAudioAttributes(androidx.media3.common.AudioAttributes.Builder().setContentType(if (film) C.AUDIO_CONTENT_TYPE_MOVIE else C.AUDIO_CONTENT_TYPE_MUSIC).setUsage(C.USAGE_MEDIA).build(), true).setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000).build() }
    fun speed(p: Player, v: Float) { p.playbackParameters = androidx.media3.common.PlaybackParameters(v) }
}

/** Where the owner stopped in a film or a long recording. The names are kept only as numbers nobody can read. */
object Watch {
    class At(var pos: Long, var dur: Long, var time: Long, var done: Boolean, /** the file of words that was chosen */ var subs: String = "", var late: Long = 0, var audio: String = "") { val part get() = if (dur <= 0) 0f else (pos.toFloat() / dur).coerceIn(0f, 1f) }
    private var map: LinkedHashMap<String, At>? = null; private const val MOST = 600; /** counts up with each change, so that a page knows that it has to draw again */ @Volatile var turn = 0; private set
    fun key(name: String, size: Long): String { var h = -3750763034362895579L; for (b in "$name|$size".toByteArray()) { h = h xor (b.toLong() and 255); h *= 1099511628211L }; return java.lang.Long.toHexString(h) }
    private val names = java.util.concurrent.ConcurrentHashMap<Long, Pair<Long, String>>()
    fun key(m: Media): String { if (m.id <= 0) return key(m.name, m.size); val x = names[m.id]; if (x != null && x.first == m.size + m.modified) return x.second; val k = key(m.name, m.size); names[m.id] = m.size + m.modified to k; return k }
    private fun all(): LinkedHashMap<String, At> { map?.let { return it }; val l = LinkedHashMap<String, At>(); try { val o = JSONObject(Api.sp.getString("watch", "{}")!!); for (k in o.keys()) { val a = o.getJSONArray(k); l[k] = At(a.getLong(0), a.getLong(1), a.getLong(2), a.getInt(3) == 1, a.optString(4), a.optLong(5), a.optString(6)) } } catch (_: Exception) { }; map = l; return l }
    @Synchronized fun of(k: String): At? = all()[k]
    fun of(m: Media): At? = of(key(m))
    /** [pos] of [dur]; the last twentieth counts as seen */
    @Synchronized fun put(k: String, pos: Long, dur: Long, change: (At) -> Unit = {}) { val l = all(); val x = l.remove(k) ?: At(0, 0, 0, false); if (dur > 0) { x.dur = dur; val end = pos >= dur * 95 / 100 || dur > 1_200_000 && dur - pos < 40_000; if (end) x.done = true; x.pos = if (end) 0 else pos }; x.time = System.currentTimeMillis(); change(x); l[k] = x; while (l.size > MOST) l.remove(l.keys.first()); save() }
    @Synchronized fun edit(k: String, f: (At) -> Unit) { val l = all(); val x = l.getOrPut(k) { At(0, 0, System.currentTimeMillis(), false) }; f(x); save() }
    @Synchronized fun forget(k: String) { all().remove(k); save() }
    private fun save() { turn++; val l = all(); Api.sp.edit().putString("watch", JSONObject().also { o -> for ((k, x) in l) o.put(k, JSONArray().put(x.pos).put(x.dur).put(x.time).put(if (x.done) 1 else 0).put(x.subs).put(x.late).put(x.audio)) }.toString()).apply() }
    /** films that were begun and not finished, the last one first */
    fun begun(l: List<Media>): List<Media> = l.filter { it.video && it.duration > 300_000 }.mapNotNull { m -> of(m)?.takeIf { it.pos > 20_000 }?.let { m to it.time } }.sortedByDescending { it.second }.map { it.first }
}
