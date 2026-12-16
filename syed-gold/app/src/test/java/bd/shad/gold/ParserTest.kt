package bd.shad.gold

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserTest {
    private val now = 1797465600000L // 17 Dec 2026 UTC
    private val spot = Spot("2026-12-16", xauBdt = 4300.0 * 122, xagBdt = 52.0 * 122, xauUsd = 4300.0, xagUsd = 52.0, usdBdt = 122.0)

    @Test fun tableWithGramPrices() {
        val html = """<html><head><title>Bajus - Gold Price</title><script>var x=22;</script></head><body>
            <h2>Gold Price</h2><p>Date: 16 December 2026</p>
            <table><tr><th>Product</th><th>Price</th></tr>
            <tr><td>22 KARAT Gold</td><td>BDT 18,985/GRAM</td></tr>
            <tr><td>21 KARAT Gold</td><td>BDT 18,130/GRAM</td></tr>
            <tr><td>18 KARAT Gold</td><td>BDT 15,569/GRAM</td></tr>
            <tr><td>TRADITIONAL Gold</td><td>BDT 12,720/GRAM</td></tr>
            <tr><td>22 KARAT Silver</td><td>BDT 395/GRAM</td></tr>
            <tr><td>21 KARAT Silver</td><td>BDT 375/GRAM</td></tr>
            <tr><td>18 KARAT Silver</td><td>BDT 325/GRAM</td></tr>
            <tr><td>TRADITIONAL Silver</td><td>BDT 245/GRAM</td></tr></table></body></html>"""
        val r = BajusParser.parse(html, spot, now)
        assertNotNull(r)
        assertEquals(18985 * 11.664, r!!.gold[Grade.K22]!!, 1.0)
        assertEquals(12720 * 11.664, r.gold[Grade.TRAD]!!, 1.0)
        assertEquals(395 * 11.664, r.silver[Grade.K22]!!, 1.0)
        assertEquals("2026-12-16", r.effective)
    }

    @Test fun cardsWithVoriPricesAndNoUnitWord() {
        val html = """<div class="gold"><h3>Gold</h3>
            <div class="item"><span>22 Karat</span><span>২,২১,৪৪১ টাকা</span></div>
            <div class="item"><span>21 Karat</span><span>2,11,468</span></div>
            <div class="item"><span>18 Karat</span><span>1,81,608</span></div>
            <div class="item"><span>Traditional</span><span>1,48,366</span></div></div>
            <div class="silver"><h3>Silver</h3>
            <div class="item"><span>22 Karat</span><span>4,607</span></div>
            <div class="item"><span>21 Karat</span><span>4,374</span></div>
            <div class="item"><span>18 Karat</span><span>3,791</span></div>
            <div class="item"><span>Traditional</span><span>2,858</span></div></div>
            <p>Updated 21-07-2026</p>"""
        val r = BajusParser.parse(html, null, now)
        assertNotNull(r)
        assertEquals(221441.0, r!!.gold[Grade.K22]!!, 0.1)
        assertEquals(148366.0, r.gold[Grade.TRAD]!!, 0.1)
        assertEquals(4607.0, r.silver[Grade.K22]!!, 0.1)
        assertEquals(2858.0, r.silver[Grade.TRAD]!!, 0.1)
        assertEquals("2026-07-21", r.effective)
    }

    @Test fun banglaLabels() {
        val text = "স্বর্ণের দাম\n২২ ক্যারেট প্রতি ভরি ২,২১,৪৪১ টাকা\n২১ ক্যারেট প্রতি ভরি ২,১১,৪৬৮ টাকা\n১৮ ক্যারেট প্রতি ভরি ১,৮১,৬০৮ টাকা\nসনাতন পদ্ধতি প্রতি ভরি ১,৪৮,৩৬৬ টাকা\n" +
            "রুপার দাম\n২২ ক্যারেট প্রতি ভরি ৪,৬০৭ টাকা\n২১ ক্যারেট ৪,৩৭৪ টাকা\n১৮ ক্যারেট ৩,৭৯১ টাকা\nসনাতন ২,৮৫৮ টাকা"
        val r = BajusParser.parse(text, null, now)
        assertNotNull(r)
        assertEquals(221441.0, r!!.gold[Grade.K22]!!, 0.1)
        assertEquals(4374.0, r.silver[Grade.K21]!!, 0.1)
    }

    @Test fun yearIsNotTakenAsPrice() {
        val html = "<p>22 KARAT Gold updated 2026</p><p>Tk 2,21,441</p><p>21 KARAT Gold</p><p>Tk 2,11,468</p>"
        val r = BajusParser.parse(html, null, now)
        assertEquals(221441.0, r!!.gold[Grade.K22]!!, 0.1)
    }

    @Test fun pageWithoutPricesGivesNull() {
        assertNull(BajusParser.parse("<html><body>Checking your browser before accessing bajus.org</body></html>", spot, now))
        assertNull(BajusParser.parse("<p>22 KARAT Gold</p><p>Coming soon</p>", spot, now))
    }

    @Test fun wrongOrderIsRejected() {
        val html = "<p>22 KARAT 1,10,000</p><p>21 KARAT 2,11,468</p>"
        assertNull(BajusParser.parse(html, null, now))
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
