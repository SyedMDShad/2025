package com.shad.photosearch

import android.graphics.Rect
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class)
class CaptureTest {
    @Before fun begin() { val c = org.robolectric.RuntimeEnvironment.getApplication(); com.shad.syed.core.Api.init(c); com.shad.syed.core.Api.sp.edit().clear().commit() }
    private val n = Stitch.COLS
    /** a page of text lines with white between them; the bars at the top and at the bottom stand still */
    private fun screen(off: Int, h: Int = 1200, head: Int = 150, foot: Int = 90): ByteArray { val o = ByteArray(h * n); for (y in 0 until h) { val r = if (y < head) java.util.Random(y / 20 + 9_000_000L) else if (y >= h - foot) java.util.Random(y / 20 + 8_000_000L) else null
        val p = y - head + off; val seed = r ?: if (p % 46 < 26) java.util.Random((p / 46) * 1000L + p % 46 / 3) else null; for (c in 0 until n) o[y * n + c] = (if (seed == null) 250 else 60 + seed.nextInt(180)).toByte() }; return o }
    @Test fun findsHowFarThePageWent() { for (s in listOf(37, 300, 487, 640)) { val a = screen(0); val b = screen(s); val part = Stitch.moving(a, b, 40, 1160); assertTrue("$part", part.first in 150..200 && part.last in 1000..1109); assertEquals(s, Stitch.shift(a, b, part)) } }
    @Test fun knowsTheEnd() { assertTrue(Stitch.moving(screen(500), screen(500), 40, 1160).isEmpty()) }
    @Test fun doesNotGuess() { val r = java.util.Random(4); val b = ByteArray(1200 * n) { r.nextInt(255).toByte() }; val a = screen(0); assertEquals(0, Stitch.shift(a, b, Stitch.moving(a, b, 40, 1160))) }
    @Test fun touchArea() { val hole = Rect(520, 20, 560, 80); val r = Spot.area(1080, 2340, hole, 90, 3f); assertEquals(540, r.centerX()); assertEquals(120, r.height()); assertEquals(324, r.width()); Spot.put(Rect(0, 600, 300, 900), 1080, 2340, 3f); assertEquals(Rect(0, 600, 300, 900), Spot.area(1080, 2340, hole, 90, 3f)); val f = Spot.fit(Rect(-50, 2300, 3000, 2600), 1080, 2340, 3f); assertTrue(f.left >= 0 && f.right <= 1080 && f.bottom <= 2340); Spot.reset(); assertEquals(r, Spot.area(1080, 2340, hole, 90, 3f)) }
    /** what the finger did on the place, in dp and ms: down, a slide, how long, up */
    private class Hand(double: Boolean = true, long: Boolean = true, ends: Boolean = false) { val got = ArrayList<String>(); var t = 1000L
        val taps = Taps(1f, { it == "tap" || it == "double" && double || it == "long" && long }, { ends && it == "double" }) { got += it }
        fun pass(ms: Long) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms)); t += ms }
        private fun e(k: Int, x: Float, y: Float) { val m = android.view.MotionEvent.obtain(t, t, k, x, y, 0); taps.on(m); m.recycle() }
        fun touch(dx: Float = 0f, dy: Float = 0f, ms: Long = 80) { e(0, 50f, 10f); pass(ms / 2); e(2, 50f + dx, 10f + dy); pass(ms - ms / 2); e(1, 50f + dx, 10f + dy) } }
    @Test fun noTouchIsLost() { for ((dx, dy, ms) in listOf(Triple(0f, 0f, 20L), Triple(0f, 0f, 80L), Triple(12f, 0f, 90L), Triple(0f, 20f, 120L), Triple(-18f, 15f, 200L), Triple(0f, 0f, 450L), Triple(5f, 5f, 580L))) { val h = Hand(); h.touch(dx, dy, ms); assertEquals("$dx $dy $ms", listOf("felt"), h.got); h.pass(400); assertEquals("$dx $dy $ms", listOf("felt", "tap"), h.got) } }
    @Test fun touchesOfEachKind() { Hand().apply { touch(); pass(120); touch(); pass(900); assertEquals(listOf("felt", "felt", "double"), got) }; Hand().apply { touch(ms = 900); pass(900); assertEquals(listOf("long"), got) }; Hand(long = false).apply { touch(ms = 900); pass(400); assertEquals(listOf("felt", "tap"), got) }
        Hand(double = false).apply { touch(); assertEquals("no wait when two touches do nothing", listOf("felt", "tap"), got) }; Hand().apply { touch(0f, 90f); pass(900); assertEquals(listOf("down"), got) }; Hand().apply { touch(90f, 0f); pass(900); assertEquals(0, got.size) }; Hand().apply { repeat(5) { touch(); pass(400) }; assertEquals(5, got.count { it == "tap" }) }
        Hand(ends = true).apply { touch(); pass(120); touch(); pass(900); assertEquals("a stop is felt after the recording is closed", listOf("double"), got) }; Hand(ends = true).apply { touch(); pass(400); assertEquals(listOf("felt", "tap"), got) } }
    @Test fun usualIcon() { val sp = com.shad.syed.core.Api.sp; sp.edit().putInt("face", 5).commit(); Face.tidy(); assertEquals(3, Face.now); assertTrue(sp.getBoolean("face_due", false)); val c = org.robolectric.RuntimeEnvironment.getApplication(); Face.change(c); val pm = c.packageManager; fun st(n: String) = pm.getComponentEnabledSetting(android.content.ComponentName(c.packageName, "com.shad.photosearch.$n")); assertEquals(1, st("Icon3")); assertEquals(2, st("MainActivity")); Face.set(7); Face.tidy(); assertEquals("a later choice stays", 7, Face.now) }
    @Test fun lyingPhone() { val w = 1080; val h = 2340; val hole = Rect(520, 20, 560, 80); assertEquals(Rect(20, 520, 80, 560), Spot.lying(hole, 1, w, h)); assertEquals(Rect(2260, 520, 2320, 560), Spot.lying(hole, 3, w, h))
        val odd = Rect(100, 300, 180, 420); for (t in listOf(1, 3)) assertEquals(odd, Spot.upright(Spot.lying(odd, t, w, h), t, w, h)) }
    @Test fun soldAs() { for ((a, b) in listOf(4096L * 3072 to 12, 4080L * 3060 to 12, 4000L * 3000 to 12, 8160L * 6120 to 50, 16320L * 12240 to 200, 4624L * 3468 to 16, 3648L * 2736 to 10, 1920L * 1440 to 3)) assertEquals("$a", b, Pix.name(a)) }
    @Test fun recordingLength() { assertEquals(0, Capture.most); assertEquals("No limit", Capture.span(0)); assertEquals("1 h 30 min", Capture.span(90)); assertEquals("2 h", Capture.span(120)); assertEquals("5 min", Capture.span(5)) }

    @Test fun addresses() { assertEquals("https://a.bc/x.mp4?t=1", Links.address("Look: https://a.bc/x.mp4?t=1.")); assertEquals("https://site.com/film", Links.address("site.com/film")); assertNull(Links.address("hello you")); assertEquals("My film.mkv", Links.title("https://a.b/c/My%20film.mkv?x=1")); assertEquals(Links.HLS, Links.mime("https://a.b/live/index.m3u8?k=1"))
        assertTrue(Links.direct("https://drive.google.com/file/d/1AbCdEfGhIjKlMnOp/view?usp=sharing").contains("id=1AbCdEfGhIjKlMnOp&export=download")); assertEquals("https://www.dropbox.com/s/x/a.mp4?dl=1", Links.direct("https://www.dropbox.com/s/x/a.mp4?dl=0")) }
    @Test fun pages() { val h = "<html><head><title>Some &amp; film</title><meta property=\"og:video\" content=\"https://c.d/v/clip.mp4?a=1&amp;b=2\"></head><video poster='p.jpg'><source src='/v/clip.mp4?a=1&amp;b=2'></video></html>"; val l = Links.inPage(h, "https://c.d/page"); assertEquals(1, l.size); assertEquals("https://c.d/v/clip.mp4?a=1&b=2", l[0].url); assertEquals("Some & film", l[0].name)
        assertEquals(listOf("https://e.f/a.mp4", "https://e.f/b.webm"), Links.inPage("<video><source src='a.mp4'><source src='a.ogg'></video><video src='b.webm'></video>", "https://e.f/").map { it.url })
        val s = Links.inPage("<script>var x={\"file\":\"https:\\/\\/e.f\\/live\\/a.m3u8?t=9\"}</script>", "https://e.f/"); assertEquals("https://e.f/live/a.m3u8?t=9", s[0].url); assertEquals(Links.HLS, s[0].mime); assertTrue(Links.inPage("<p>nothing</p>", "https://e.f/").isEmpty()) }
    @Test fun channelLists() { val l = Links.channels("#EXTM3U\n#EXTINF:-1 tvg-id=\"a\",Channel One\nhttp://x.y/1.m3u8\n#EXTINF:-1,Two\nsub/2.ts\n", "http://x.y/list.m3u"); assertEquals(listOf("Channel One", "Two"), l.map { it.name }); assertEquals("http://x.y/sub/2.ts", l[1].url) }
    @Test fun shutSites() { try { Links.look("https://www.youtube.com/watch?v=abc"); fail() } catch (e: IllegalStateException) { assertTrue(e.message!!.startsWith("YouTube")) } }
}
