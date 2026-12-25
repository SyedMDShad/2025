package bd.shad.sleep

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// Plain Kotlin with no Android parts, so the snore finder can be tested on a computer as well as on the phone.

const val SAMPLE_RATE = 16000
const val FRAME = 1024 // 64 ms of sound

/** One loud sound that started and ended. */
class SoundEvent(val start: Long, val end: Long, val peakDb: Double, val lowShare: Double, val zcr: Double, val snore: Boolean) {
    val seconds get() = (end - start).toDouble() / SAMPLE_RATE
}

private class Biquad(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) {
    private val c0 = b0 / a0; private val c1 = b1 / a0; private val c2 = b2 / a0
    private val d1 = a1 / a0; private val d2 = a2 / a0
    private var x1 = 0.0; private var x2 = 0.0; private var y1 = 0.0; private var y2 = 0.0
    fun run(x: Double): Double {
        val y = c0 * x + c1 * x1 + c2 * x2 - d1 * y1 - d2 * y2
        x2 = x1; x1 = x; y2 = y1; y1 = y
        return y
    }
    companion object {
        fun lowPass(f: Double, q: Double = 0.7071): Biquad {
            val w = 2 * PI * f / SAMPLE_RATE; val a = sin(w) / (2 * q); val c = cos(w)
            return Biquad((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + a, -2 * c, 1 - a)
        }
        fun highPass(f: Double, q: Double = 0.7071): Biquad {
            val w = 2 * PI * f / SAMPLE_RATE; val a = sin(w) / (2 * q); val c = cos(w)
            return Biquad((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + a, -2 * c, 1 - a)
        }
    }
}

/**
 * Listens frame by frame. A snore is a sound that rises well above the room's quiet level,
 * lasts about a quarter second to three and a half seconds, and keeps most of its energy low
 * (below 500 Hz) with a slow wave. Talking, doors, fans and traffic fail one of these tests.
 * sensitivity: 0 = low, 1 = medium, 2 = high.
 */
class SnoreDetector(sensitivity: Int = 1) {
    private val riseDb = when (sensitivity) { 0 -> 14.0; 2 -> 8.0; else -> 11.0 }
    private val minDb = when (sensitivity) { 0 -> -52.0; 2 -> -62.0; else -> -57.0 }
    private val minLow = when (sensitivity) { 0 -> 0.6; 2 -> 0.42; else -> 0.5 }
    private val maxZcr = when (sensitivity) { 0 -> 0.07; 2 -> 0.11; else -> 0.09 }

    private val hp = Biquad.highPass(70.0)
    private val lp = Biquad.lowPass(500.0)
    private var lastSign = 0

    var floorDb = Double.NaN; private set
    var lastDb = -90.0; private set
    var samples = 0L; private set

    private var inEvent = false
    private var evStart = 0L
    private var evLastLoud = 0L
    private var gap = 0
    private var evEnergy = 0.0
    private var evLow = 0.0
    private var evZc = 0.0
    private var evN = 0
    private var evPeak = -90.0

    /** Takes one frame of 16-bit sound. Returns the sound that just ended, if one did. */
    fun process(buf: ShortArray, n: Int = buf.size): SoundEvent? {
        var e = 0.0; var el = 0.0; var zc = 0
        for (i in 0 until n) {
            val x = hp.run(buf[i].toDouble())
            val l = lp.run(x)
            e += x * x; el += l * l
            val s = if (x > 40) 1 else if (x < -40) -1 else 0
            if (s != 0) { if (lastSign != 0 && s != lastSign) zc++; lastSign = s }
        }
        val frameStart = samples
        samples += n
        val db = 10 * log10(e / n / (32768.0 * 32768.0) + 1e-12)
        lastDb = db
        if (floorDb.isNaN()) floorDb = db

        val loud = db > floorDb + riseDb && db > minDb
        var ended: SoundEvent? = null
        if (loud) {
            if (!inEvent) {
                inEvent = true; evStart = frameStart
                evEnergy = 0.0; evLow = 0.0; evZc = 0.0; evN = 0; evPeak = db
            }
            evLastLoud = samples; gap = 0
            evEnergy += e; evLow += el; evZc += zc; evN += n
            evPeak = max(evPeak, db)
        } else {
            if (inEvent) {
                gap++
                if (gap > 3) ended = closeEvent()
            }
            // The quiet level falls quickly and climbs slowly, so a snore can't raise it much.
            floorDb = if (db < floorDb) floorDb * 0.8 + db * 0.2 else floorDb + min(0.06, (db - floorDb) * 0.02)
        }
        return ended
    }

    fun flush(): SoundEvent? = if (inEvent) closeEvent() else null

    private fun closeEvent(): SoundEvent {
        inEvent = false; gap = 0
        val low = if (evEnergy > 0) evLow / evEnergy else 0.0
        val z = if (evN > 0) evZc / evN else 1.0
        val secs = (evLastLoud - evStart).toDouble() / SAMPLE_RATE
        val snore = secs in 0.25..3.5 && low >= minLow && z <= maxZcr
        return SoundEvent(evStart, evLastLoud, evPeak, low, z, snore)
    }
}

/** Where a snore clip's sound goes (a file on the phone, or memory in a test). */
interface ClipSink {
    fun open(index: Int, startSample: Long)
    fun write(buf: ShortArray, off: Int, len: Int)
    /** keep = false throws the clip away. */
    fun close(keep: Boolean)
}

class ClipInfo(val index: Int, val startSample: Long, val endSample: Long, val snores: List<Long>, val peakDb: Double)

/**
 * Turns snores into short clips. A clip starts a second before the first snore, carries on while
 * snores keep coming, and ends 8 seconds after the last one (or at 60 seconds). A clip with one lone
 * sound and no snoring around it is thrown away, so a single bump in the night isn't counted.
 */
class SnoreEngine(sensitivity: Int, private val sink: ClipSink, private val onClip: (ClipInfo) -> Unit) {
    val detector = SnoreDetector(sensitivity)
    private val ring = ShortArray(SAMPLE_RATE * 6)
    private var total = 0L
    private var clipOpen = false
    private var clipStart = 0L
    private var clipSnores = ArrayList<Long>()
    private var clipPeak = -90.0
    private var lastSnoreEnd = -1L
    private var lastKeptSnore = -1_000_000_000L
    private var clipIndex = 0

    var snoreCount = 0; private set
    val level get() = detector.lastDb

    fun feed(buf: ShortArray, n: Int = buf.size) {
        val ev = detector.process(buf, n)
        // Keep the last few seconds so a clip can start before the snore that opened it.
        for (i in 0 until n) ring[((total + i) % ring.size).toInt()] = buf[i]
        total += n
        if (clipOpen) sink.write(buf, 0, n)
        if (ev != null && ev.snore) onSnore(ev)
        if (clipOpen) {
            val quiet = total - lastSnoreEnd > SAMPLE_RATE * 8L
            val long = total - clipStart > SAMPLE_RATE * 60L
            if (quiet || long) closeClip()
        }
    }

    fun finish() {
        val ev = detector.flush()
        if (ev != null && ev.snore) onSnore(ev)
        if (clipOpen) closeClip()
    }

    private fun onSnore(ev: SoundEvent) {
        if (!clipOpen) {
            val from = max(ev.start - SAMPLE_RATE, max(0L, total - ring.size))
            clipStart = from; clipOpen = true
            clipSnores = ArrayList(); clipPeak = -90.0
            sink.open(clipIndex, from)
            var s = from
            val tmp = ShortArray(4096)
            while (s < total) {
                val len = min(tmp.size.toLong(), total - s).toInt()
                for (i in 0 until len) tmp[i] = ring[((s + i) % ring.size).toInt()]
                sink.write(tmp, 0, len); s += len
            }
        }
        clipSnores.add(ev.start)
        clipPeak = max(clipPeak, ev.peakDb)
        lastSnoreEnd = ev.end
    }

    private fun closeClip() {
        clipOpen = false
        val recentEpisode = clipStart - lastKeptSnore < SAMPLE_RATE * 30L
        val keep = clipSnores.size >= 2 || (clipSnores.size == 1 && recentEpisode)
        sink.close(keep)
        if (keep) {
            snoreCount += clipSnores.size
            lastKeptSnore = clipSnores.last()
            onClip(ClipInfo(clipIndex, clipStart, total, clipSnores.toList(), clipPeak))
            clipIndex++
        }
    }
}

/** Test sound: quiet room, snores, talking, a door, a fan. Used by the tests and the phone test. */
object TestSound {
    private var seed = 12345L
    private fun rnd(): Double { seed = (seed * 6364136223846793005L + 1442695040888963407L); return ((seed ushr 11).toDouble() / (1L shl 53)) * 2 - 1 }

    /** One snore: a slow buzz with overtones and breath noise, rising and falling. */
    fun snore(out: DoubleArray, at: Int, secs: Double, f0: Double, amp: Double) {
        val n = (secs * SAMPLE_RATE).toInt()
        val lp = Biquad.lowPass(700.0)
        for (i in 0 until n) {
            if (at + i >= out.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val env = sin(PI * i / n).let { it * it }
            var v = 0.0
            var k = 1
            while (k * f0 < 1500) { v += sin(2 * PI * f0 * k * t + k) / Math.pow(k.toDouble(), 1.4); k++ }
            v += lp.run(rnd()) * 0.6
            out[at + i] += v * env * amp
        }
    }

    /** Talking-like sound: bright noise in short syllables. */
    fun talk(out: DoubleArray, at: Int, secs: Double, amp: Double) {
        val n = (secs * SAMPLE_RATE).toInt()
        val hp = Biquad.highPass(900.0); val lp = Biquad.lowPass(3500.0)
        for (i in 0 until n) {
            if (at + i >= out.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val syl = (sin(2 * PI * 4.0 * t)).coerceAtLeast(0.0)
            out[at + i] += lp.run(hp.run(rnd())) * syl * amp * 3
        }
    }

    /** A door: one short hard knock. */
    fun knock(out: DoubleArray, at: Int, amp: Double) {
        val n = SAMPLE_RATE / 12
        for (i in 0 until n) { if (at + i < out.size) out[at + i] += rnd() * amp * Math.exp(-i / 300.0) }
    }

    /** Builds 3 minutes: 30 s quiet, 20 snores (one every 4 s), talking, a door, quiet. */
    fun night(): ShortArray {
        seed = 12345L
        val secs = 180
        val out = DoubleArray(SAMPLE_RATE * secs)
        val room = Biquad.lowPass(2000.0)
        for (i in out.indices) out[i] = room.run(rnd()) * 60 // quiet room hiss
        for (k in 0 until 20) snore(out, SAMPLE_RATE * (30 + 4 * k), 1.1 + 0.2 * ((k % 3) - 1), 105.0 + (k % 4) * 6, 2600.0)
        talk(out, SAMPLE_RATE * 125, 2.5, 1800.0)
        knock(out, SAMPLE_RATE * 140, 20000.0)
        talk(out, SAMPLE_RATE * 150, 1.5, 1500.0)
        return ShortArray(out.size) { out[it].coerceIn(-32767.0, 32767.0).toInt().toShort() }
    }

    const val EXPECTED_SNORES = 20
}

/** Makes a 16 kHz mono WAV file from sound. */
fun wavBytes(pcm: ShortArray): ByteArray {
    val dataLen = pcm.size * 2
    val b = java.nio.ByteBuffer.allocate(44 + dataLen).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    b.put("RIFF".toByteArray()); b.putInt(36 + dataLen); b.put("WAVE".toByteArray())
    b.put("fmt ".toByteArray()); b.putInt(16); b.putShort(1); b.putShort(1)
    b.putInt(SAMPLE_RATE); b.putInt(SAMPLE_RATE * 2); b.putShort(2); b.putShort(16)
    b.put("data".toByteArray()); b.putInt(dataLen)
    for (s in pcm) b.putShort(s)
    return b.array()
}
