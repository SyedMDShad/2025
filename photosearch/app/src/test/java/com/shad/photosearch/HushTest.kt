package com.shad.photosearch

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin

class HushTest {
    private val rate = 48000
    private fun loud(x: FloatArray, a: Int, b: Int): Double { var s = 0.0; for (i in a until b) s += x[i] * x[i].toDouble(); return 10 * log10(s / (b - a) + 1e-12) }
    /** a voice that comes and goes over a steady noise */
    @Test fun noiseGoesVoiceStays() { val r = java.util.Random(3); val n = rate * 8; fun on(i: Int): Boolean { return (i / (rate / 2)) % 2 == 1 }; val voice = FloatArray(n) { i -> if (on(i)) { var v = 0.0; for (k in 1..6) v += sin(2 * PI * 170 * k * i / rate) / k; (v * 0.12).toFloat() } else 0f }; val x = FloatArray(n) { voice[it] + (r.nextGaussian() * 0.01).toFloat() }
        val h = Hush(); val y = FloatArray(n); var at = 0; while (at < n) { val m = minOf(1000, n - at); h.feed(x.copyOfRange(at, at + m)).copyInto(y, at); at += m }; val d = h.late; val g = rate / 8
        val quiet = 6 * rate; val talk = quiet + rate / 2; val before = loud(x, quiet + g, talk - g); val after = loud(y, quiet + d + g, talk + d - g); assertTrue("noise $before to $after", before - after > 9); val v0 = loud(voice, talk + g, talk + rate / 2 - g); val v1 = loud(y, talk + d + g, talk + d + rate / 2 - g); assertEquals("voice", v0, v1, 1.5) }
    /** nothing is lost or doubled on the way through */
    @Test fun soundPasses() { val x = FloatArray(rate) { (0.3 * sin(2 * PI * 440 * it / rate)).toFloat() }; val h = Hush(0f); val y = h.feed(x); for (i in rate / 2 until rate / 2 + 400) assertEquals(x[i - h.late], y[i], 0.01f) }
}
