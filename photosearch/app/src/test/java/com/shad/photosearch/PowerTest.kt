package com.shad.photosearch

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class)
class PowerTest {
    private fun page(b: String, at: String, vararg pays: Triple<String, String, String>) = JSONObject().put("balance", b).put("asOf", at).put("recharges", JSONArray().apply { for ((d, a, e) in pays) put(JSONObject().put("date", d).put("amount", a).put("energy", e)) })
    @Test fun twoDays() { val s = Power.State(Power.Meter("A", "1")); val p = arrayOf(Triple("28-NOV-2026 11:20 AM", "500", "300.00"), Triple("05-DEC-2026 09:00 AM", "500", "476.19"))
        assertTrue(Power.take(s, page("560.00", "23 December 2026 12:00:00 AM", *p))); assertTrue(Power.take(s, page("540.50", "24 December 2026 12:00:00 AM", *p)))
        assertEquals("2026-12-23", s.key); val now = Calendar.getInstance().apply { set(2026, 11, 24, 6, 0) }.time; val x = Power.sum(s, now)!!; assertEquals(19.5, x.yesterday!!, 0.01); assertEquals(540.5, x.left, 0.0); assertEquals(28L, x.lasts); assertTrue(x.yUnits > 0 && x.mUnits > x.yUnits) }
    @Test fun prices() { assertEquals(50.0, Power.units(231.5), 0.001); assertEquals(60.0, Power.units(231.5 + 52.6), 0.001); assertEquals(10.0, Power.buys(40.0, 46.3), 0.001); assertEquals("১২৩", Power.bn("123")); assertEquals(0L, Power.payDate("nothing")) }
    /** drawn for real, so that it can be looked at beside the picture he sent */
    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE) fun drawn() { val c = org.robolectric.RuntimeEnvironment.getApplication(); fun day(n: Int) = java.text.SimpleDateFormat("dd MMMM yyyy hh:mm:ss a", java.util.Locale.ENGLISH).format(Calendar.getInstance().apply { add(Calendar.DATE, n); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }.time)
        val pay = arrayOf(Triple("28-NOV-2026 11:20 AM", "500", "300.00"), Triple("05-DEC-2026 09:00 AM", "1000", "952.38")); val l = listOf("Meter one" to "1", "Meter two" to "2").mapIndexed { i, (n, no) -> Power.State(Power.Meter(if (i == 0) "আব্বুর মিটার" else "আমার মিটার", "0000000$no")).also { s -> Power.take(s, page(if (i == 0) "812.40" else "231.10", day(-1), *pay)); Power.take(s, page(if (i == 0) "779.90" else "214.60", day(0), *pay)) } }
        val b = Power.picture(c, l); assertTrue(b.width == 1200 && b.height > 1200); java.io.File("build/pictures").apply { mkdirs() }.let { java.io.File(it, "power.png") }.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    @Test fun nothingYet() { val s = Power.State(Power.Meter("A", "1")); assertNull(Power.sum(s)); assertFalse(Power.take(s, page("", ""))) }
    @Test fun time() { val c = Calendar.getInstance().apply { set(2026, 11, 24, 5, 0, 0); set(Calendar.MILLISECOND, 0) }; val now = c.timeInMillis; assertEquals(now + 3_600_000L, Power.next(now, 360, "", 0)); assertEquals(now + 5000, Power.next(now, 240, "", 0)); assertEquals(now + 45 * 60_000L, Power.next(now, 240, "", 2)); assertEquals(now + 23 * 3_600_000L, Power.next(now, 240, "2026-12-24", 1)); assertEquals(now + 23 * 3_600_000L, Power.next(now, 240, "", 6)) }
    @Test fun newest() { fun r(t: String, u: String): JSONObject { return JSONObject().put("tag_name", t).put("body", "x").put("assets", JSONArray().put(JSONObject().put("name", "a.apk").put("size", 5).put("digest", "sha256:ab").put("browser_download_url", u))) }; val h = "https://github.com/SyedMDShad/2025/releases/download/"
        val n = Fresh.pick(JSONArray().put(r("map-build-99", h + "m.apk")).put(r("photosearch-v1.0.70", h + "a.apk")).put(r("photosearch-v1.0.68", h + "b.apk")).put(r("photosearch-v1.0.99", "https://elsewhere.example/a.apk")).toString())!!; assertEquals(70L, n.build); assertEquals("ab", n.sum) }
}
