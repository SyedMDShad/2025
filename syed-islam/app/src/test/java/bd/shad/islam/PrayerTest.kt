package bd.shad.islam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.abs

class PrayerTest {
    private fun hm(s: String): Int { val (h, m) = s.split(":").map { it.toInt() }; return h * 60 + m }

    @Test fun dhakaTimesMatchReference() {
        // Reference: Karachi method, Hanafi Asr, Dhaka, 16 Dec 2026.
        val ref = listOf("05:13", "06:34", "11:54", "15:38", "17:14", "18:35").map(::hm)
        val t = PrayerCalc.times(LocalDate.of(2026, 12, 16), 23.8103, 90.4125, 6.0)
        ref.forEachIndexed { i, r ->
            val d = abs(t.minutes[i] - r)
            assertTrue("${PrayerNames[i]} is ${fmtTime(t.minutes[i], true)}, expected ${fmtTime(r, true)}", d <= 2)
        }
    }

    @Test fun timesAreInOrder() {
        for (p in Places) for (m in 1..12) {
            val t = PrayerCalc.times(LocalDate.of(2026, m, 15), p.lat, p.lon, 6.0)
            for (i in 1 until 6) assertTrue("${p.name} month $m", t.minutes[i] > t.minutes[i - 1])
        }
    }

    @Test fun hijriForBangladesh() {
        val h = HijriCal.of(LocalDate.of(2026, 12, 16), -1)
        assertEquals(1448, h.year)
        assertEquals(7, h.month)
        assertEquals(6, h.day)
    }
}
