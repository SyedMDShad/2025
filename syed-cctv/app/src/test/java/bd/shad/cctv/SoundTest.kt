package bd.shad.cctv

import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The parts of the sound that need no phone: kinds, timing, and the background noise. */
class SoundTest {
    private fun db(x: List<Double>) = 20 * log10(sqrt(x.sumOf { it * it } / x.size) + 1e-9)

    @Test fun noiseGoesSpeechStays() {
        val rate = 8000; val rnd = java.util.Random(3); val n = rate * 16
        val talk = DoubleArray(n) { i -> val t = i.toDouble() / rate; if (t % 4 < 2.5) 2500 * (sin(2 * PI * 220 * t) + sin(2 * PI * 440 * t) + 0.6 * sin(2 * PI * 880 * t)) * maxOf(0.0, sin(2 * PI * 3 * t)) else 0.0 }
        val x = ShortArray(n) { (talk[it] + rnd.nextGaussian() * 300).toInt().toShort() }
        val q = Quiet(rate, 5); val y = ArrayList<Short>(); for (i in x.indices step 320) q.add(x.copyOfRange(i, minOf(n, i + 320))).forEach { y += it }; q.end().forEach { y += it }
        assertTrue(y.size >= n)
        val pause = (rate * 8 until n).filter { (it.toDouble() / rate) % 4 in 2.8..3.9 }; val loud = (rate * 8 until n).filter { (it.toDouble() / rate) % 4 < 2.5 }
        val down = db(pause.map { x[it].toDouble() }) - db(pause.map { y[it].toDouble() }); val kept = db(loud.map { x[it].toDouble() }) - db(loud.map { y[it].toDouble() })
        println("level 5: noise -$down dB, speech -$kept dB")
        assertTrue("noise $down", down > 11); assertTrue("speech $kept", kept < 1.5)
    }

    @Test fun lineFillsHolesAndDropsDoubles() {
        val l = SoundLine(8000); var silent = 0
        fun put(ms: Int, len: Int = 320) = l.add(ms * 90L, ShortArray(len) { 1 }) { silent += it.size }.size
        assertEquals(320, put(100)); assertEquals(800, silent) // begins 100 ms after the picture
        assertEquals(320, put(143)); assertEquals(800, silent) // a small shake
        assertEquals(320, put(1180)); assertEquals(800 + 8000, silent) // a hole of a second
        assertEquals(0, put(1000)) // comes twice
        assertEquals(1220L * 8, l.pos)
    }

    @Test fun kinds() {
        val v = Voice.of("v=0\r\nm=video 0 RTP/AVP 96\r\na=control:trackID=1\r\nm=audio 0 RTP/AVP 104\r\na=rtpmap:104 mpeg4-generic/16000/1\r\na=fmtp:104 profile-level-id=15; config=1408; mode=AAC-hbr\r\na=control:trackID=2\r\n")!!
        assertEquals(SoundKind.AAC, v.kind); assertEquals(16000, v.rate); assertEquals("trackID=2", v.control)
        assertEquals(SoundKind.PCMA, Voice.of("m=audio 0 RTP/AVP 8\r\n")!!.kind); assertEquals(null, Voice.of("m=video 0 RTP/AVP 96\r\n"))
        Voice.of("m=audio 0 RTP/AVP 98\r\na=rtpmap:98 G7221/16000\r\n")!!.let { assertEquals("G.722.1", SoundKind.name(it.kind)); assertTrue(!SoundKind.known(it.kind)) }
        assertEquals("X-NEW", SoundKind.name(Voice.of("m=audio 0 RTP/AVP 98\r\na=rtpmap:98 X-NEW/8000\r\n")!!.kind))
    }

    @Test fun framesFindTheirTimes() {
        val one = Frames.adts(ByteArray(120) { (it * 3).toByte() }, 8, 1); val all = ByteArray(one.size * 50) { one[it % one.size] }
        val f = Frames(SoundKind.AAC); val got = ArrayList<Frames.One>(); val per = 1024 * 90000L / 16000
        for (i in all.indices step 300) got += f.add(i.toLong() * per / one.size, all.copyOfRange(i, minOf(all.size, i + 300)))
        assertEquals(50, got.size); assertEquals(16000, got[0].rate)
        for ((i, g) in got.withIndex()) assertTrue("time $i", kotlin.math.abs(g.ts - i * per) <= 9000)
    }
}
