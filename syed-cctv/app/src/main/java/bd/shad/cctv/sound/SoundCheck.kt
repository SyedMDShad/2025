package bd.shad.cctv

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Makes recordings with a beep at every full second, saves them as clips like a download does, and measures where the beeps stand in
 * the clip. Started only by the build check (adb), never by a user.
 */
object SoundCheck {
    private const val FPS = 5

    fun run(ctx: Context) {
        Store.init(ctx)
        val dir = File(ctx.cacheDir, "sound").apply { mkdirs() }
        try {
            val pics = pictures()
            one(dir, pics, SoundKind.PCMU, 60); one(dir, pics, SoundKind.PCMA, 60); one(dir, pics, SoundKind.AAC, 60)
            one(dir, pics, SoundKind.PCMU, 1800)
            one(dir, pics, SoundKind.G7221, 10); one(dir, pics, -1, 10)
        } catch (t: Throwable) { Log.i(TAG, "SOUNDTEST FAIL ${t.javaClass.simpleName} ${t.message} ${t.stackTrace.take(4)}") }
        dir.deleteRecursively()
        Log.i(TAG, "SOUNDTEST DONE")
    }

    private fun one(dir: File, pics: List<List<ByteArray>>, kind: Int, secs: Int) {
        val ps = File(dir, "a.ps"); val mp4 = File(dir, "a.mp4"); mp4.delete()
        ps.outputStream().buffered().use { o ->
            val w = PsWriter(o, false); val t0 = 5_000_000L; var s = 0
            val sound = if (kind < 0) emptyList() else beeps(kind, secs)
            for (i in 0 until secs * FPS) {
                val ts = i * 90000L / FPS
                w.au(pics[i % pics.size], t0 + ts)
                while (s < sound.size && sound[s].ts < ts + 90000 / FPS) { w.sound(sound[s], t0 + sound[s].ts); s++ }
            }
        }
        val at = System.currentTimeMillis()
        val r = Remux.psToMp4(ps, mp4, 0, 0, 5)
        val ms = System.currentTimeMillis() - at
        val name = if (kind < 0) "none" else SoundKind.name(kind)
        val (tracks, off, len) = beepsIn(mp4)
        val good = r.ok && if (kind < 0) r.sound == Remux.NONE && tracks == 1 else if (!SoundKind.known(kind)) r.sound == kind && tracks == 1
            else r.sound == Remux.KEPT && tracks == 2 && off.size >= secs - 1 && off.all { abs(it) < 60 }
        Log.i(TAG, "SOUNDTEST ${if (good) "PASS" else "FAIL"} $name $secs s: tracks $tracks, sound ${r.sound}, ${"%.1f".format(len)} s of sound, ${off.size} beeps, " +
            "off by ${off.take(3)} at the start, ${off.takeLast(3)} at the end, worst ${off.maxOfOrNull { abs(it) }} ms, made in $ms ms")
    }

    /** Ten small pictures, the first a full one. */
    private fun pictures(): List<List<ByteArray>> {
        val c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val f = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, 320, 240)
        f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        f.setInteger(MediaFormat.KEY_BIT_RATE, 200_000); f.setInteger(MediaFormat.KEY_FRAME_RATE, FPS); f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 10)
        c.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); c.start()
        val out = ArrayList<List<ByteArray>>(); var head = emptyList<ByteArray>(); var fed = 0; val info = MediaCodec.BufferInfo()
        while (out.size < 10) {
            if (fed < 10) { val i = c.dequeueInputBuffer(10_000); if (i >= 0) {
                c.getInputImage(i)!!.planes.forEach { p -> val b = p.buffer; while (b.hasRemaining()) b.put((60 + fed * 10).toByte()) }
                c.queueInputBuffer(i, 0, 320 * 240 * 3 / 2, fed * 1_000_000L / FPS, if (fed == 9) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0); fed++ } }
            val o = c.dequeueOutputBuffer(info, 10_000); if (o < 0) continue
            val a = ByteArray(info.size); c.getOutputBuffer(o)!!.apply { position(info.offset); get(a) }; c.releaseOutputBuffer(o, false)
            val n = split(a)
            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) head = n else if (n.isNotEmpty()) { out += if (out.isEmpty()) head + n else n }
        }
        c.stop(); c.release()
        return out
    }

    private fun split(a: ByteArray): List<ByteArray> {
        val at = ArrayList<Int>(); var i = 0
        while (i + 3 <= a.size) { if (a[i].toInt() == 0 && a[i + 1].toInt() == 0 && a[i + 2].toInt() == 1) { at += i; i += 3 } else i++ }
        return at.indices.map { k -> val e = if (k + 1 < at.size) at[k + 1] else a.size; a.copyOfRange(at[k] + 3, e).let { x -> var n = x.size; if (k + 1 < at.size) while (n > 0 && x[n - 1].toInt() == 0) n--; x.copyOf(n) } }
    }

    private fun beeps(kind: Int, secs: Int): List<Sound> {
        val rnd = java.util.Random(1)
        fun pcm(from: Int, n: Int) = ShortArray(n) { k -> val i = from + k; ((if (i % 8000 < 800) 12000 * sin(2 * PI * 1000 * i / 8000) else 0.0) + rnd.nextGaussian() * 60).toInt().toShort() }
        if (kind == SoundKind.AAC) {
            // Through the phone's own AAC maker, fed with plain samples. Its times are those of the clip check below, so only drift is measured there.
            val l = ArrayList<Sound>()
            val o = SoundOut(SoundKind.PLAIN, 0) { b, i -> val a = ByteArray(i.size); b.get(a); l += Sound(i.presentationTimeUs * 9 / 100, kind, Frames.adts(a, Frames.RATES.indexOf(SoundOut.RATE), 1)) }
            for (i in 0 until secs * 25) o.add(Sound(i * 3600L, SoundKind.PLAIN, java.nio.ByteBuffer.allocate(640).order(ByteOrder.BIG_ENDIAN).also { b -> b.asShortBuffer().put(pcm(i * 320, 320)) }.array()))
            o.end(); o.close(); return l
        }
        val law = G711.decode(ByteArray(256) { it.toByte() }, kind == SoundKind.PCMA)
        val near = ByteArray(65536) { v -> val x = v - 32768; var b = 0; for (k in 1 until 256) if (abs(law[k] - x) < abs(law[b] - x)) b = k; b.toByte() }
        return List(secs * 25) { i -> val p = pcm(i * 320, 320); Sound(i * 3600L, kind, ByteArray(320) { near[p[it] + 32768] }) }
    }

    /** Number of tracks, how many ms each beep is away from its full second, and the length of the sound. */
    private fun beepsIn(f: File): Triple<Int, List<Int>, Double> {
        val x = MediaExtractor(); x.setDataSource(f.absolutePath)
        val n = x.trackCount
        val a = (0 until n).firstOrNull { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio") } ?: run { x.release(); return Triple(n, emptyList<Int>(), 0.0) }
        x.selectTrack(a)
        val fm = x.getTrackFormat(a); val c = MediaCodec.createDecoderByType(fm.getString(MediaFormat.KEY_MIME)!!)
        c.configure(fm, null, null, 0); c.start()
        val off = ArrayList<Int>(); var quiet = 100_000; val info = MediaCodec.BufferInfo(); var end = false; var last = 0.0; var rate = fm.getInteger(MediaFormat.KEY_SAMPLE_RATE); var ch = 1
        while (true) {
            if (!end) { val i = c.dequeueInputBuffer(5000); if (i >= 0) { val s = x.readSampleData(c.getInputBuffer(i)!!, 0)
                if (s < 0) { c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); end = true } else { c.queueInputBuffer(i, 0, s, x.sampleTime, 0); x.advance() } } }
            val o = c.dequeueOutputBuffer(info, 5000)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { rate = c.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = c.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }
            if (o < 0) continue
            val b = c.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder()).asShortBuffer(); val m = info.size / 2 / ch
            for (k in 0 until m) { val v = abs(b.get(k * ch).toInt()); if (v > 3000) { if (quiet > rate / 2) { val t = info.presentationTimeUs / 1e6 + k.toDouble() / rate; off += ((t - Math.round(t)) * 1000).toInt() }; quiet = 0 } else quiet++ }
            last = info.presentationTimeUs / 1e6 + m.toDouble() / rate
            c.releaseOutputBuffer(o, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
        }
        c.stop(); c.release(); x.release()
        return Triple(n, off, last)
    }
}
