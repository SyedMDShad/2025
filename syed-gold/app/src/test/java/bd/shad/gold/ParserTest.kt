package bd.shad.gold

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserTest {
    private val now = 1797465600000L // 17 Dec 2026 UTC
    private val spot = Spot("2026-12-16", xauBdt = 4300.0 * 122, xagBdt = 52.0 * 122, xauUsd = 4300.0, xagUsd = 52.0, usdBdt = 122.0)

    private fun widget(time: String = "2026-12-17 03:15:40", g22: String = "200504.16", gram22: String = "17190") =
        """(function(){const xGold_goldData = [{"n":"২২ ক্যারেট সোনার দাম","bv":"২,০০,৫০৪৳ [x]","bv_raw":$g22,"bg_raw":$gram22},{"n":"২১ ক্যারেট সোনার দাম","bv_raw":191522.88,"bg_raw":16420},{"n":"১৮ ক্যারেট সোনার দাম","bv_raw":164520.72,"bg_raw":14105},{"n":"সনাতন পদ্ধতির সোনার দাম","bv_raw":134077.68,"bg_raw":11495}];
        const xGold_silverData = [{"n":"২২ ক্যারেট রুপার দাম","bv_raw":3207.5999999999999,"bg_raw":275},{"n":"২১ ক্যারেট রুপার দাম","bv_raw":3090.96,"bg_raw":265},{"n":"১৮ ক্যারেট রুপার দাম","bv_raw":2624.4,"bg_raw":225},{"n":"সনাতন রুপার দাম","bv_raw":1982.88,"bg_raw":170}];
        const datetime="$time";})()"""

    @Test fun widgetRates() {
        val r = GoldR.parse(widget(), spot, now)!!
        assertEquals("2,00,504", Fmt.group(Math.round(r.gold.getValue(Grade.K22))))
        assertEquals("1,91,523", Fmt.group(Math.round(r.gold.getValue(Grade.K21))))
        assertEquals(134077.68, r.gold.getValue(Grade.TRAD), 0.01)
        assertEquals(3207.6, r.silver.getValue(Grade.K22), 0.01)
        assertTrue(r.fresh(now)); assertEquals("2026-12-17", Day.of(r.fetchedAt))
    }

    @Test fun oldListIsNotFresh() {
        val r = GoldR.parse(widget("2026-12-14 09:00:00"), spot, now)!!
        assertFalse(r.fresh(now)); assertEquals("2026-12-14", Day.of(r.fetchedAt))
        // A clock that runs ahead never makes a rate newer than now.
        assertEquals(now, GoldR.parse(widget("2027-01-01 00:00:00"), spot, now)!!.fetchedAt)
    }

    @Test fun wrongListsGiveNothing() {
        assertNull(GoldR.parse("<html>Checking your browser</html>", spot, now))
        assertNull(GoldR.parse(widget(gram22 = "15000"), spot, now))                          // gram and vori disagree
        assertNull(GoldR.parse(widget(g22 = "150000", gram22 = "12860.08"), spot, now))       // 22K below 21K
        assertNull(GoldR.parse(widget(g22 = "900000", gram22 = "77160.49"), spot, now))       // far from the world price
        assertNull(GoldR.parse(widget().replace("সনাতন পদ্ধতির", "x"), spot, now))             // a grade is missing
    }

    @Test fun pastDays() {
        val l = GoldR.parseDays("""[{"date":"2026-12-22","traditional":11495,"k18":14105,"k21":16420,"k22":17190},{"date":"2026-12-21","traditional":11675,"k18":14325,"k21":16675,"k22":17460},{"date":"bad","k22":1}]""")
        assertEquals(listOf("2026-12-21", "2026-12-22"), l.map { it.day })
        assertEquals(203653.44, l[0].gold.getValue(Grade.K22), 0.01)
        assertTrue(GoldR.parseDays("oops").isEmpty())
    }

    /** The build downloads the real files first; this reads them with the app's own code. */
    @Test fun realFiles() {
        val out = StringBuilder()
        val f = java.io.File("/tmp/live/price.js"); val d = java.io.File("/tmp/live/days.json")
        if (f.exists()) out.append("rate: ${GoldR.parse(f.readText())?.toJson()} made ${GoldR.parse(f.readText())?.let { Day.time(it.fetchedAt) }}\n")
        if (d.exists()) GoldR.parseDays(d.readText()).let { out.append("days: ${it.size}, last ${it.lastOrNull()}\n") }
        java.io.File("/tmp/live").mkdirs(); java.io.File("/tmp/live/result.txt").writeText(out.toString())
    }

    /** One weight written as gram, as vori, and as vori, ana, rati and point always costs the same. */
    @Test fun allUnitsAgree() {
        val rate = 200504.16
        for (vori in listOf(1.0, 0.5, 1.0 / 16, 1.0 / 96, 2.71875, 11.0, 0.0010416666666666667)) {
            val s = Units.split(vori)
            val again = Units.toVori(s[0], s[1], s[2], s[3])
            assertEquals(vori, again, 0.0001)
            assertEquals(vori * rate, Units.gramToVori(Units.voriToGram(vori)) * rate, 0.01)
            assertEquals(vori * rate, Units.voriToGram(vori) * (rate / Units.GRAM_PER_VORI), 0.01)
        }
        assertEquals(1.0, Units.toVori(0.0, 16.0, 0.0, 0.0), 1e-9)
        assertEquals(1.0, Units.toVori(0.0, 0.0, 96.0, 0.0), 1e-9)
        assertEquals(1.0, Units.toVori(0.0, 0.0, 0.0, 960.0), 1e-9)
        assertEquals(17190.0, rate / Units.GRAM_PER_VORI, 0.01)
    }

    @Test fun billAddsUp() {
        val b = Bill(1.5, 200000.0, 6.0, 5.0)
        assertEquals(300000.0, b.metal, 0.001); assertEquals(18000.0, b.making, 0.001); assertEquals(15900.0, b.vat, 0.001)
        assertEquals(333900.0, b.total, 0.001)
        assertEquals(b.total, b.perGram * 1.5 * 11.664, 0.001)
        val gram = Bill(Units.gramToVori(17.496), 200000.0, 6.0, 5.0)
        assertEquals(b.total, gram.total, 0.01)
        assertEquals(0.0, Bill(0.0, 200000.0, 6.0, 5.0).total, 0.0)
    }

    @Test fun lakhGrouping() {
        assertEquals("2,21,441", Fmt.group(221441))
        assertEquals("12,34,56,789", Fmt.group(123456789))
        assertEquals("999", Fmt.group(999))
        assertEquals("Tk 4,607", Fmt.tk(4607.2))
    }

    @Test fun voriSplit() {
        val v = Units.toVori(1.0, 4.0, 3.0, 5.0)
        val s = Units.split(v)
        assertEquals(1.0, s[0], 0.0); assertEquals(4.0, s[1], 0.0); assertEquals(3.0, s[2], 0.0); assertEquals(5.0, s[3], 0.01)
        assertEquals(11.664, Units.voriToGram(1.0), 1e-9)
        assertTrue(Units.describe(v).startsWith("1 vori 4 ana"))
    }

    @Test fun spotEstimate() {
        val est = spot.perVori(Metal.GOLD, Grade.K22)
        assertEquals(4300.0 * 122 / 31.1034768 * 11.664 * 0.916, est, 0.5)
    }

    @Test fun estimateUsesBangladeshDifferenceAndLearns() {
        Premium.restore(null)
        val raw = spot.perVori(Metal.GOLD, Grade.K22)
        assertEquals(raw * 1.3188, spot.localVori(Metal.GOLD, Grade.K22), 1.0)
        val bajus = RateSet(RateSet.SOURCE_BAJUS, "2026-12-16", 0, mapOf(Grade.K22 to raw * 1.25), mapOf(Grade.K22 to spot.perVori(Metal.SILVER, Grade.K22) * 1.6))
        Premium.learn(bajus, spot)
        assertEquals(raw * 1.25, spot.localVori(Metal.GOLD, Grade.K22), 1.0)
        assertEquals(1.6, Premium.of(Metal.SILVER, Grade.K22), 1e-6)
        val back = Premium.toJson(); Premium.restore(null); Premium.restore(back)
        assertEquals(1.25, Premium.of(Metal.GOLD, Grade.K22), 1e-6)
        Premium.restore(null)
    }
}
