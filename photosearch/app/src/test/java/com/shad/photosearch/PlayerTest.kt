package com.shad.photosearch

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.*

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class)
class PlayerTest {
    @Before fun begin() { val c = org.robolectric.RuntimeEnvironment.getApplication(); com.shad.syed.core.Api.init(c); plain() }
    @After fun plain() { Ear.on = false; Ear.even = false; Ear.mono = false; Ear.pre = 0f; Ear.bands = FloatArray(10); Ear.bass = 0f; Ear.treble = 0f; Ear.side = 0f; Ear.wide = 1f; Ear.boost = 1f; Ear.changed(false) }
    private val rate = 48000
    /** how much louder a tone comes out, in decibels */
    private fun through(hz: Double, amp: Float = 0.1f, s: Shaper = Shaper(rate, 2)): Double { val n = rate; val d = FloatArray(n * 2) { (amp * sin(2 * PI * hz * (it / 2) / rate)).toFloat() }; var at = 0; while (at < n) { val k = min(480, n - at); val x = d.copyOfRange(at * 2, (at + k) * 2); s.run(x, k); x.copyInto(d, at * 2); at += k }
        fun power(a: FloatArray) = a.drop(n).sumOf { it.toDouble() * it } / n
        return 10 * log10(power(d) / (amp * amp / 2)) }
    @Test fun flatChangesNothing() { Ear.on = true; Ear.changed(false); assertEquals(0.0, through(1000.0), 0.05) }
    @Test fun oneSlider() { Ear.on = true; Ear.bands = FloatArray(10).also { it[5] = 6f }; Ear.changed(false); assertEquals(6.0, through(1000.0), 0.3); assertEquals(0.0, through(60.0), 0.3); assertEquals(6f, Shaper.curve(doubleArrayOf(1000.0))[0], 0.3f) }
    @Test fun bassAndCut() { Ear.on = true; Ear.bass = 1f; Ear.bands = FloatArray(10).also { it[8] = -12f }; Ear.changed(false); assertTrue(through(40.0, 0.05f) > 9); assertEquals(-12.0, through(8000.0), 0.5) }
    @Test fun neverCracks() { Ear.on = true; Ear.pre = 12f; Ear.boost = 2f; Ear.changed(false); val s = Shaper(rate, 2); val r = java.util.Random(3); var most = 0f; repeat(60) { val d = FloatArray(960) { (r.nextGaussian() * 0.4).toFloat() }; s.run(d, 480); most = max(most, d.maxOf { abs(it) }) }; assertTrue("$most", most <= 1f); assertTrue(through(300.0, 0.9f) < 1.5) }
    @Test fun oneSide() { Ear.on = true; Ear.side = 1f; Ear.changed(false); val d = FloatArray(4800) { 0.2f }; Shaper(rate, 2).run(d, 2400); assertEquals(0f, d[4798], 1e-4f); assertEquals(0.2f, d[4799], 1e-3f) }
    @Test fun sameLoudness() { Ear.even = true; Ear.changed(false); fun after(a: Float): Double { val s = Shaper(rate, 1); var p = 0.0; for (k in 0 until 1200) { val d = FloatArray(480) { (a * sin(2 * PI * 440 * (k * 480 + it) / rate)).toFloat() }; s.run(d, 480); if (k > 1000) p += d.sumOf { it.toDouble() * it } }; return 10 * log10(p) }; val gap = after(0.5f) - after(0.05f); assertTrue("$gap", gap in 0.0..9.0) }
    @Test fun bars() { val n = 2048; val re = FloatArray(n) { sin(2 * PI * 64 * it / n).toFloat() }; val im = FloatArray(n); Tap.fft(re, im); val top = (1 until n / 2).maxByOrNull { re[it] * re[it] + im[it] * im[it] }; assertEquals(64, top) }

    @Test fun srt() { val l = Subs.read("1\r\n00:00:01,000 --> 00:00:02,500\r\n<font color=\"red\">Hello</font> <i>you</i>\r\nthere\r\n\r\n2\r\n00:00:02,000 --> 00:00:04,000\r\n{\\an8}কেমন আছো\r\n\r\n3\r\n01:00:00,000 --> 01:00:01,000\r\n1984\r\n"); assertEquals(3, l.size); assertEquals("Hello <i>you</i>\nthere", l[0].text); assertEquals("কেমন আছো", l[1].text); assertEquals("1984", l[2].text); assertEquals("Hello <i>you</i>\nthere\nকেমন আছো", Subs.at(l, 2200)); assertEquals("", Subs.at(l, 5000)); assertEquals(3_600_000L, l[2].from) }
    @Test fun others() { val v = Subs.read("WEBVTT\n\n00:01.000 --> 00:02.000 align:start\nOne\n\nNOTE x\n\n00:03.000 --> 00:04.000\nTwo"); assertEquals(listOf("One", "Two"), v.map { it.text }); val a = Subs.read("[Script Info]\n[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\nDialogue: 0,0:00:05.10,0:00:06.00,Default,,0,0,0,,{\\i1}Yes, he said\\Nno{\\i0}"); assertEquals(1, a.size); assertEquals(5100L, a[0].from); assertEquals("Yes, he said\nno", a[0].text) }
    @Test fun writings() { val t = "1\n00:00:01,000 --> 00:00:02,000\nআমি\n"; assertEquals("আমি", Subs.read(Subs.decode(byteArrayOf(-1, -2) + t.toByteArray(Charsets.UTF_16LE)))[0].text); assertEquals("আমি", Subs.read(Subs.decode(t.toByteArray()))[0].text); assertEquals("café", Subs.decode("café".toByteArray(charset("windows-1252")))) 
        val o = java.io.ByteArrayOutputStream(); java.util.zip.ZipOutputStream(o).use { z -> z.putNextEntry(java.util.zip.ZipEntry("read me.txt")); z.write(1); z.closeEntry(); z.putNextEntry(java.util.zip.ZipEntry("a/film.srt")); z.write(t.toByteArray()); z.closeEntry() }; assertEquals("film.srt", Subs.unpack(o.toByteArray())!!.first) }
    @Test fun names() { fun g(s: String) = FilmName.of(s).let { listOf(it.name, it.year, it.season, it.part) }
        assertEquals(listOf("The Matrix", 1999, 0, 0), g("The.Matrix.1999.1080p.BluRay.x264-YIFY.mkv")); assertEquals(listOf("Breaking Bad", 0, 2, 5), g("Breaking.Bad.S02E05.720p.mkv")); assertEquals(listOf("2012", 2009, 0, 0), g("2012 (2009) Hindi Dubbed.mp4")); assertEquals(listOf("Blade Runner 2049", 2017, 0, 0), g("Blade.Runner.2049.2017.UHD.mkv")); assertEquals("Hawa", g("[Site] Hawa 2022 WEB-DL.mp4")[0]) }
    @Test fun nets() { val h = SubNet.hits("{\"metas\":[{\"id\":\"tt1\",\"name\":\"A\",\"releaseInfo\":\"2010\"},{\"id\":\"x\",\"name\":\"B\"}]}", false); assertEquals(1, h.size); val w = SubNet.words("{\"subtitles\":[{\"url\":\"https://a/1\",\"lang\":\"fre\"},{\"url\":\"https://a/2\",\"lang\":\"eng\"},{\"url\":\"https://a/3\",\"lang\":\"ben\"},{\"url\":\"http://a/4\",\"lang\":\"ben\"}]}"); assertEquals(listOf("ben", "eng", "fre"), w.map { it.lang }); assertEquals(1, Lyrics.hits("[{\"trackName\":\"T\",\"artistName\":\"S\",\"duration\":12.5,\"plainLyrics\":\"a\",\"syncedLyrics\":null},{\"plainLyrics\":null}]").size) }
    @Test fun lyrics() { val l = Lyrics.read("[ti:x]\n[00:01.50][00:10.00]Again\n[00:05.00]Mid"); assertEquals(listOf(1500L, 5000L, 10000L), l.map { it.at }); assertEquals(-1L, Lyrics.read("only\nwords")[0].at) }
    @Test fun watched() { com.shad.syed.core.Api.sp.edit().clear().commit(); val k = Watch.key("a.mkv", 5); Watch.put(k, 600_000, 6_000_000); assertEquals(0.1f, Watch.of(k)!!.part, 1e-3f); assertFalse(Watch.of(k)!!.done); Watch.put(k, 5_900_000, 6_000_000); assertTrue(Watch.of(k)!!.done); assertEquals(0L, Watch.of(k)!!.pos) }
    @Test fun fits() { val (w, h) = VideoActivity.fit(0, 16 / 9f, 1080f, 2340f, 1920f); assertEquals(1080f, w, .1f); assertEquals(607.5f, h, .1f); val (a, b) = VideoActivity.fit(1, 16 / 9f, 1080f, 2340f, 1920f); assertEquals(2340f, b, .1f); assertTrue(a > 1080); assertEquals(listOf("e2", "e10"), listOf("e10", "e2").sortedBy { VideoActivity.order(it) }) }
}
