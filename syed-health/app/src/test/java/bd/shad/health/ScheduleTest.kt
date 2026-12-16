package bd.shad.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ScheduleTest {
    private val zone = ZoneId.of("Asia/Dhaka")
    private val day = LocalDate.of(2026, 12, 16) // a Wednesday
    private fun t(d: LocalDate, h: Int, m: Int = 0) = Schedule.at(d, h * 60 + m, zone)

    @Test fun twiceDaily() {
        val m = Med(id = "a", times = listOf(8 * 60, 20 * 60), created = 0)
        val doses = Schedule.dosesOn(listOf(m), day, zone)
        assertEquals(listOf(t(day, 8), t(day, 20)), doses.map { it.at })
        assertEquals(t(day, 20), Schedule.next(listOf(m), t(day, 8), zone))
        assertEquals(t(day.plusDays(1), 8), Schedule.next(listOf(m), t(day, 20), zone))
    }

    @Test fun weekdaysOnly() {
        // Fridays only (bit 5).
        val m = Med(id = "b", times = listOf(9 * 60), days = 1 shl 5, created = 0)
        val fri = LocalDate.of(2026, 12, 18)
        assertEquals(t(fri, 9), Schedule.next(listOf(m), t(day, 0), zone))
        assertTrue(Schedule.dosesOn(listOf(m), day, zone).isEmpty())
    }

    @Test fun courseEnds() {
        val m = Med(id = "c", times = listOf(10 * 60), startDay = day.toEpochDay(), endDay = day.plusDays(2).toEpochDay(), created = 0)
        assertEquals(t(day.plusDays(2), 10), Schedule.next(listOf(m), t(day.plusDays(1), 11), zone))
        assertNull(Schedule.next(listOf(m), t(day.plusDays(2), 11), zone))
    }

    @Test fun asNeededAndPausedNeverRing() {
        val a = Med(id = "d", times = emptyList(), created = 0)
        val b = Med(id = "e", times = listOf(8 * 60), active = false, created = 0)
        assertNull(Schedule.next(listOf(a, b), t(day, 0), zone))
    }

    @Test fun betweenCatchesSameMinute() {
        val a = Med(id = "f", times = listOf(8 * 60), created = 0)
        val b = Med(id = "g", times = listOf(8 * 60, 14 * 60), created = 0)
        val due = Schedule.between(listOf(a, b), t(day, 7, 59), t(day, 8, 1), zone)
        assertEquals(setOf("f", "g"), due.map { it.med.id }.toSet())
    }

    @Test fun states() {
        val m = Med(id = "h", times = listOf(8 * 60), created = 0)
        val d = Dose(m, t(day, 8))
        assertEquals(DoseState.UPCOMING, Schedule.state(d, emptyMap(), t(day, 7)))
        assertEquals(DoseState.DUE, Schedule.state(d, emptyMap(), t(day, 9)))
        assertEquals(DoseState.MISSED, Schedule.state(d, emptyMap(), t(day, 11)))
        val logs = mapOf(d.key to DoseLog("h", d.at, "taken", t(day, 8, 5)))
        assertEquals(DoseState.TAKEN, Schedule.state(d, logs, t(day, 11)))
        assertEquals(1 to 1, Schedule.adherence(listOf(m), logs, t(day, 12), 1, zone))
    }
}
