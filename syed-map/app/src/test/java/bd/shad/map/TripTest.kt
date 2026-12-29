package bd.shad.map

import bd.shad.map.route.LL
import bd.shad.map.route.Travel
import bd.shad.map.route.distance
import bd.shad.map.tools.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** What the tools and the map work out, without any picture. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class TripTest {
    private val z = ZoneId.of("Asia/Dhaka")
    private val airport = LL(23.8513, 90.4086); private val farmgate = LL(23.7572, 90.3899)
    private fun asset(n: String) = File("src/main/assets/$n").readText()
    private fun trip(id: Long, h: Int, min: Int, a: LL = airport, b: LL = farmgate, mode: String = "Car", cost: Map<String, Int> = emptyMap()): Journey {
        val s = LocalDateTime.of(2026, 12, (id % 27 + 1).toInt(), h, 10).atZone(z).toInstant().toEpochMilli()
        return Journey(id, s, s + min * 60000L, mode, 12000.0, 60.0, min * 50L, a, b, "Airport", "Farmgate", "", true, false, cost)
    }

    @Test fun waysAndRush() {
        val l = listOf(trip(1, 7, 30), trip(2, 9, 70), trip(3, 9, 74), trip(4, 13, 32), trip(5, 21, 28), trip(6, 9, 5, farmgate, airport), trip(7, 9, 50, mode = "Walk"), trip(8, 8, 20, a = LL(23.8515, 90.4090)))
        val w = TripMath.ways(l)
        assertEquals("the way back and a walk are ways of their own", listOf(6, 1, 1), w.map { it.trips.size })
        assertEquals("Airport to Farmgate", w[0].name); assertEquals(20.0, w[0].best.minutes, .01); assertEquals(74.0, w[0].worst.minutes, .01)
        val r = TripMath.rush(w[0].hours(z))!!; assertEquals(9, r.from); assertEquals(10, r.to); assertTrue(r.more in 40..55)
        assertNull("too few hours known", TripMath.rush(List(24) { if (it < 2) 10.0 else null }))
        assertEquals(2.5, TripMath.median(listOf(4.0, 1.0, 2.0, 3.0)), .0)
        val c = TripMath.sum(listOf(trip(1, 7, 30, cost = mapOf("fare" to 60, "toll" to 80)))); assertEquals(140, c.cost)
        assertEquals(1, TripMath.between(l, LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 3), z).size)
    }

    /** ten kilometres straight, 36 km/h; in the middle 2 km are slow in some trips */
    private fun path(slow: Boolean): List<Pt> { val out = ArrayList<Pt>(); var t = 0; for (i in 0..200) { out += Pt(t, LL(23.70 + i * 0.00045, 90.40), 36f); t += if (slow && i in 90..130) 25 else 5 }; return out }
    @Test fun slowPieces() {
        val p = listOf(trip(1, 9, 30) to path(true), trip(2, 9, 30) to path(true), trip(3, 14, 17) to path(false), trip(4, 22, 17) to path(false))
        val s = TripMath.slow(p, z); assertEquals(1, s.size); assertEquals(listOf(9 to 10), s[0].spans()); assertEquals(listOf(8 to 11, 18 to 19), TripMath.Slow(airport, farmgate, 5, listOf(8, 10, 18)).spans()); assertTrue("${s[0].more}", s[0].more in 10..16)
        assertTrue(distance(s[0].a, LL(23.7405, 90.40)) < 1100); assertTrue(TripMath.slow(p.take(2), z).isEmpty())
        val m = TripMath.marks(p[0].second, 5); assertEquals(6, m.size); assertEquals(distance(m[0], m[1]), distance(m[3], m[4]), 5.0)
        assertNull("another road", TripMath.cross(p[0].second, m.map { LL(it.lat, it.lon + 0.05) }))
    }
    @Test fun pathFile() {
        val f = File.createTempFile("way", ".txt"); f.delete(); val g = PathLog(f, 1_000_000L, "Car")
        for (i in 0..40) g.add(1_000_000L + i * 4000, 23.75 + i * 0.0004, 90.4, 40.0); g.add(1_161_000, 23.7662, 90.4, 40.0); g.flush(); f.appendText("300 237")
        val r = Paths.read(f)!!; assertEquals("Car", r.kind); assertEquals(1_000_000L, r.start); assertEquals(41, r.points.size); assertEquals(1779.0, Paths.length(r.points), 15.0)
        val (q, v) = Paths.at(r.points, 2.0); assertEquals(23.7502, q.lat, .00001); assertEquals(40f, v, .01f); assertEquals(160L, Paths.moving(r.points)); f.delete()
    }
    @Test fun land() {
        val l = District.parse(asset("districts.json")); assertEquals(64, l.size)
        fun at(a: Double, b: Double) = l.filter { it.has(LL(a, b)) }.map { it.name }
        assertEquals(listOf("Dhaka"), at(23.7806, 90.4074)); assertEquals(listOf("Nilphamari"), at(26.10, 88.87)); assertEquals(listOf("Sylhet"), at(24.8949, 91.8687)); assertEquals(emptyList<String>(), at(22.57, 88.36))
        val d = Distances(asset("distances.json")); assertEquals(64, d.towns.size); fun no(n: String) = d.towns.indexOfFirst { it.first.startsWith(n) }
        assertTrue(d.km(no("Dhaka"), no("Chattogram")) in 230.0..275.0); assertEquals(d.km(no("Dhaka"), no("Sylhet")), d.km(no("Sylhet"), no("Dhaka")), .0); assertEquals(0.0, d.km(3, 3), .0)
        assertTrue(d.towns.indices.all { i -> d.towns.indices.all { j -> i == j || d.km(i, j) in 5.0..900.0 && d.minutes(i, j) > 5 } })
        assertTrue(Fares.long(d.km(no("Dhaka"), no("Chattogram"))) in 550..660)
    }
    @Test fun visits() {
        val c = RuntimeEnvironment.getApplication(); com.shad.syed.core.Api.init(c)
        Visits.hand(c, "Sylhet", true); File(c.filesDir, "seen-map.txt").writeText("Dhaka\t2026-12-01\nSylhet\t2026-12-20\n")
        val m = Visits.all(c); assertEquals("2026-12-01", m["Dhaka"]!!.day); assertFalse("seen by the phone itself now", m["Sylhet"]!!.hand)
        Visits.trip(c, listOf(Pt(0, LL(26.10, 88.87), 30f), Pt(9, LL(23.7806, 90.4074), 30f)), LocalDate.of(2026, 11, 3)); val n = Visits.all(c); assertEquals("2026-11-03", n["Dhaka"]!!.day); assertTrue("Nilphamari" in n)
    }
    @Test fun fares() {
        assertEquals("Tk 8 too much" to 1, Fares.word(30, 22, true)); assertEquals("That is right" to 0, Fares.word(22, 22, true)); assertEquals(0, Fares.word(620, 600, false).second); assertEquals(1, Fares.word(700, 600, false).second)
    }
    @Test fun bridges() {
        val all = Bridges.parse(asset("bridges.json")); val padma = all.first { it.en == "Padma Bridge" }
        val over = listOf(LL(padma.at.lat + 0.05, padma.at.lon), padma.at, LL(padma.at.lat - 0.05, padma.at.lon))
        assertEquals(listOf("Padma Bridge"), Bridges.tolls(over, Travel.CAR, all).map { it.en }); assertEquals(100, padma.toll(Travel.BIKE)); assertTrue(Bridges.tolls(over, Travel.WALK, all).isEmpty())
        assertTrue(all.count { it.great } in 5..80)
    }
    @Test fun stops() {
        val a = LL(23.70, 90.40); val s = listOf(LL(23.76, 90.40), LL(23.72, 90.40), LL(23.74, 90.40)); val b = LL(23.80, 90.40)
        assertEquals(listOf(1, 2, 0), StopMath.order(a, s, b))
        val l = StopMath.legs(List(101) { LL(23.70 + it * 0.001, 90.40) }, listOf(LL(23.72, 90.401), LL(23.76, 90.40))); assertEquals(3, l.size); assertEquals(2224.0, l[0], 30.0); assertEquals(4448.0, l[1], 30.0); assertEquals(4448.0, l[2], 30.0)
        // there and back again over the same road
        val back = List(51) { LL(23.70 + it * 0.001, 90.40) } + List(50) { LL(23.749 - it * 0.001, 90.40) }; assertEquals(2, StopMath.legs(back, listOf(LL(23.75, 90.40))).size)
    }
    @Test fun alarm() {
        Arrival.reset(Spot("Farmgate", farmgate), 3.0); assertEquals(5000L, Arrival.pause()); assertFalse(Arrival.feed(airport, 0)); assertTrue(Arrival.pause() > 20_000)
        assertFalse(Arrival.feed(LL(23.82, 90.402), 600_000)); assertTrue(Arrival.pace in 15.0..30.0); assertNotNull(Arrival.minutes()); assertTrue(Arrival.pause() < 120_000); assertTrue("3 km before it", Arrival.feed(LL(23.78, 90.395), 1_500_000)); Arrival.goal = null
    }
    @Test fun rain() {
        val t = LocalDateTime.of(2026, 7, 1, 14, 20); val s = listOf(Rain.Stop("A", airport, t), Rain.Stop("B", farmgate, t.plusHours(1)))
        fun one(code: Int, mm: Double) = """{"hourly":{"time":["2026-07-01T14:00","2026-07-01T15:00"],"precipitation_probability":[80,80],"precipitation":[$mm,$mm],"weather_code":[$code,$code]}}"""
        Rain.fill(s, "[${one(63, 3.0)},${one(95, 0.0)}]"); assertEquals("Rain", s[0].word); assertEquals("Thunderstorm", s[1].word)
        val way = Rain.Way(List(50) { LL(23.7 + it * 0.02, 90.4) }, 109000.0, 3 * 3600.0, true); val cut = Rain.cut(way, t); assertTrue(cut.size in 4..7); assertEquals(t, cut[0].second); assertEquals(t.plusHours(3), cut.last().second)
        assertEquals("south", Rain.side(LL(23.7, 90.4), LL(20.0, 90.4))); assertTrue(Rain.parse("""{"features":[]}""") { null }.isEmpty())
    }
    @Test fun riverNames() { for (f in File("src/main/assets/theme").list()!!) { val x = asset("theme/$f"); val y = MapTheme.rivers(x); assertNotEquals("the names in $f are not found", x, y); assertTrue(y.contains("zoom-min=\"9\" zoom-max=\"11\"")); javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(y.byteInputStream()) } }
    @Test fun squares() {
        val raw = byteArrayOf(1, 0, 3, 2); val o = java.io.ByteArrayOutputStream(); java.util.zip.GZIPOutputStream(o).use { it.write(raw) }
        val q = Squares.parse(org.json.JSONObject().put("x", 100).put("y", 200).put("w", 2).put("h", 2).put("bits", android.util.Base64.encodeToString(o.toByteArray(), android.util.Base64.NO_WRAP)))
        assertTrue(q.has(13, 100, 200, 1)); assertFalse(q.has(13, 101, 200, 255)); assertFalse(q.has(13, 101, 201, 1)); assertTrue(q.has(15, 407, 807, 2)); assertTrue(q.has(5, 0, 0, 0)); assertTrue(q.has(12, 50, 100, 2)); assertFalse(q.has(14, 0, 0, 255))
    }
}
