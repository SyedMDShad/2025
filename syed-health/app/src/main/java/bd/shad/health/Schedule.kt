package bd.shad.health

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One planned dose: this medicine, due at this moment. */
data class Dose(val med: Med, val at: Long) {
    val key get() = "${med.id}@$at"
}

enum class DoseState { UPCOMING, DUE, TAKEN, SKIPPED, MISSED }

/** Works out when each medicine is due. Plain logic with no Android in it, so it can be tested on its own. */
object Schedule {
    /** A dose counts as missed when nothing was marked this long after it was due. */
    const val MISSED_AFTER = 2 * 3600_000L

    fun dayBit(d: LocalDate): Int = d.dayOfWeek.value % 7 // Sunday = 0 ... Saturday = 6

    fun takesOn(m: Med, d: LocalDate): Boolean {
        if (!m.active || m.asNeeded) return false
        val e = d.toEpochDay()
        if (m.startDay != 0L && e < m.startDay) return false
        if (m.endDay != 0L && e > m.endDay) return false
        return m.days == 0 || (m.days shr dayBit(d)) and 1 == 1
    }

    fun at(d: LocalDate, minute: Int, zone: ZoneId): Long =
        d.atStartOfDay(zone).plusMinutes(minute.toLong()).toInstant().toEpochMilli()

    fun dosesOn(meds: List<Med>, d: LocalDate, zone: ZoneId): List<Dose> =
        meds.filter { takesOn(it, d) }.flatMap { m -> m.times.distinct().map { Dose(m, at(d, it, zone)) } }.sortedBy { it.at }

    /** Every dose due after from (not counting from) and up to to. */
    fun between(meds: List<Med>, from: Long, to: Long, zone: ZoneId): List<Dose> {
        if (to <= from) return emptyList()
        var d = Instant.ofEpochMilli(from).atZone(zone).toLocalDate().minusDays(1)
        val last = Instant.ofEpochMilli(to).atZone(zone).toLocalDate()
        val out = mutableListOf<Dose>()
        while (!d.isAfter(last)) {
            out += dosesOn(meds, d, zone).filter { it.at > from && it.at <= to }
            d = d.plusDays(1)
        }
        return out.sortedBy { it.at }
    }

    /** The first moment after `after` when any medicine is due, looking up to 8 days ahead. */
    fun next(meds: List<Med>, after: Long, zone: ZoneId): Long? {
        var d = Instant.ofEpochMilli(after).atZone(zone).toLocalDate()
        repeat(9) {
            val t = dosesOn(meds, d, zone).map { it.at }.filter { it > after }.minOrNull()
            if (t != null) return t
            d = d.plusDays(1)
        }
        return null
    }

    fun state(dose: Dose, logs: Map<String, DoseLog>, now: Long): DoseState {
        val l = logs[dose.key]
        return when {
            l?.status == "taken" -> DoseState.TAKEN
            l?.status == "skipped" -> DoseState.SKIPPED
            now < dose.at -> DoseState.UPCOMING
            now < dose.at + MISSED_AFTER -> DoseState.DUE
            else -> DoseState.MISSED
        }
    }

    /** Share of planned doses taken over the last `days` days (today counts only up to now). Null when nothing was planned. */
    fun adherence(meds: List<Med>, logs: Map<String, DoseLog>, now: Long, days: Int, zone: ZoneId): Pair<Int, Int>? {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        var taken = 0; var planned = 0
        for (i in 0 until days) {
            dosesOn(meds, today.minusDays(i.toLong()), zone).forEach { d ->
                val s = state(d, logs, now)
                if (s == DoseState.UPCOMING || s == DoseState.DUE) return@forEach
                // Doses planned before the medicine was added don't count.
                if (d.at < d.med.created - 60_000) return@forEach
                planned++
                if (s == DoseState.TAKEN) taken++
            }
        }
        return if (planned == 0) null else taken to planned
    }
}
