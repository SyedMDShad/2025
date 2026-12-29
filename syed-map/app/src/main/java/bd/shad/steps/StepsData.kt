package bd.shad.steps

import com.shad.syed.core.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** One bar: what it is called, its steps, and the days it stands for. */
class Bit(val label: String, val full: String, val v: Double, val from: LocalDate, val to: LocalDate, val now: Boolean, val later: Boolean = false)

/** The steps of all days, read once for one drawing of the page. Every box and the shared page take their numbers from here. */
class Data(val today: LocalDate = LocalDate.now(), all: Map<String, Double> = Count.days()) {
    private val days = all.filterKeys { it.length == 10 }
    /** the days with steps, the oldest first */
    val some = java.util.TreeMap<LocalDate, Double>().apply { for ((k, v) in days) if (v > 0) try { put(LocalDate.parse(k), v) } catch (_: Exception) { } }
    val first: LocalDate = some.keys.firstOrNull()?.takeIf { !it.isAfter(today) } ?: today
    val total = some.values.sum()
    fun v(d: LocalDate) = some[d] ?: 0.0
    fun sum(f: LocalDate, t: LocalDate) = if (t.isBefore(f)) 0.0 else some.subMap(f, true, t, true).values.sum()
    val weeks by lazy { java.util.TreeMap<LocalDate, Double>().apply { for ((d, x) in some) merge(Week.start(d), x) { p, q -> p + q } } }
    val months by lazy { java.util.TreeMap<LocalDate, Double>().apply { for ((d, x) in some) merge(d.withDayOfMonth(1), x) { p, q -> p + q } } }
    val years by lazy { java.util.TreeMap<Int, Double>().apply { for ((d, x) in some) merge(d.year, x) { p, q -> p + q } } }

    fun dayBit(d: LocalDate, label: String) = Bit(label, Fmt.wd(d) + ", " + Fmt.short(d), v(d), d, d, d == today, d.isAfter(today))
    fun monthBit(f: LocalDate, year: Boolean = false): Bit { val e = f.plusMonths(1).minusDays(1); return Bit(if (year) Fmt.mon(f) + " " + (f.year % 100) else Fmt.mon(f), Fmt.month(f), sum(f, e), f, e, !today.isBefore(f) && !today.isAfter(e), f.isAfter(today)) }
    fun yearBit(y: Int): Bit { val f = LocalDate.of(y, 1, 1); val e = LocalDate.of(y, 12, 31); return Bit("$y", "$y", sum(f, e), f, e, y == today.year) }
    fun span(kind: Int, d: LocalDate = today): Span = when (kind) {
        Span.DAY -> Span(this, kind, d, d)
        Span.WEEK -> Week.start(d).let { Span(this, kind, it, it.plusDays(6)) }
        Span.MONTH -> d.withDayOfMonth(1).let { Span(this, kind, it, it.plusMonths(1).minusDays(1)) }
        Span.YEAR -> Span(this, kind, LocalDate.of(d.year, 1, 1), LocalDate.of(d.year, 12, 31))
        else -> Span(this, Span.ALL, first, today) }
}

/** A day, a week, a month, a year or all time, with everything that is known about it. */
class Span(val data: Data, val kind: Int, val from: LocalDate, val to: LocalDate) {
    companion object { const val DAY = 0; const val WEEK = 1; const val MONTH = 2; const val YEAR = 3; const val ALL = 4; val NAMES = listOf("Day", "Week", "Month", "Year", "All time")
        private fun f(d: LocalDate, p: String) = d.format(DateTimeFormatter.ofPattern(p, Locale.ENGLISH))
        fun two(a: LocalDate, b: LocalDate) = (if (a.month == b.month) "${a.dayOfMonth}" else Fmt.short(a)) + " to " + Fmt.full(b) }
    private val today = data.today
    /** it goes on now */
    val now = !today.isBefore(from) && !today.isAfter(to)
    val end: LocalDate = if (to.isAfter(today)) today else to
    val total = data.sum(from, end)
    val days: Map<LocalDate, Double> = if (end.isBefore(from)) emptyMap() else data.some.subMap(from, true, end, true)
    val average = if (days.isEmpty()) 0.0 else total / days.size
    val best = days.maxByOrNull { it.value }

    val title: String get() = when (kind) {
        DAY -> if (from == today) "Today, " + f(from, "EEE d MMM") else if (from == today.minusDays(1)) "Yesterday, " + f(from, "EEE d MMM") else f(from, if (from.year == today.year) "EEE d MMMM" else "EEE d MMM yyyy")
        WEEK -> if (now) "This week, from " + Fmt.short(from) else two(from, to)
        MONTH -> Fmt.month(from); YEAR -> "${from.year}"; else -> "All time" }
    /** for a box of half the width */
    val short: String get() = when (kind) { DAY -> if (from == today) "Today" else if (from == today.minusDays(1)) "Yesterday" else f(from, "EEE d MMM"); WEEK -> if (now) "This week" else "From " + Fmt.short(from); MONTH -> f(from, "MMM yyyy"); else -> title }

    /** the one before (-1) or after (1) it, null where there is nothing */
    fun step(n: Long): Span? { if (kind == ALL) return null; val d = when (kind) { DAY -> from.plusDays(n); WEEK -> from.plusWeeks(n); MONTH -> from.plusMonths(n); else -> from.plusYears(n) }; val s = data.span(kind, d); return s.takeIf { !it.from.isAfter(today) && !it.to.isBefore(data.first) } }

    /** hours of the day, summed up; only days whose hours were kept are in it */
    private class Hours(val h: DoubleArray, val active: Int, val kept: Int, val most: Double)
    private val sums by lazy { val h = DoubleArray(24); var a = 0; var k = 0; var m = 0.0; for (d in days.keys) { val x = Count.day(d); if (x.hours.sum() < 1) continue; k++; a += x.active; for (i in 0..23) { h[i] += x.hours[i]; m = maxOf(m, x.hours[i]) } }; Hours(h, a, k, m) }
    val hours get() = sums.h; val active get() = sums.active; val kept get() = sums.kept; val mostInHour get() = sums.most
    /** the minutes stand for the whole span only when nearly all of its days have them */
    val activeKnown get() = days.isEmpty() || kept >= days.size * 0.8

    /** its bars: hours, days, months or years */
    val bits: List<Bit> by lazy { when (kind) {
        DAY -> (0..23).map { i -> val t = java.time.LocalTime.now().hour; Bit(if (i % 3 == 0) "${(i + 11) % 12 + 1}${if (i < 12) "a" else "p"}" else "", "${Draw.hour(i)} to ${Draw.hour((i + 1) % 24)}", hours[i], from, from, now && i == t, now && i > t) }
        WEEK -> (0L..6L).map { from.plusDays(it) }.map { data.dayBit(it, Fmt.wd(it)) }
        MONTH -> (0 until from.lengthOfMonth()).map { data.dayBit(from.plusDays(it.toLong()), if (it % 4 == 0) "${it + 1}" else "") }
        YEAR -> (0L..11L).map { data.monthBit(from.plusMonths(it)) }
        else -> if (data.first.year == today.year) (1..today.monthValue).map { data.monthBit(LocalDate.of(today.year, it, 1)) } else (data.first.year..today.year).map { data.yearBit(it) } } }
    /** the weeks inside it, for "best week" */
    val bestWeek by lazy { data.weeks.filterKeys { !it.isAfter(end) && !it.plusDays(6).isBefore(from) }.maxByOrNull { it.value } }
    val bestMonth by lazy { data.months.filterKeys { !it.isAfter(end) && !it.isBefore(from.withDayOfMonth(1)) }.maxByOrNull { it.value } }

    /** "3% less than the same days of November", empty when there is nothing to compare with */
    fun compared(): String { if (kind == ALL || kind == DAY && now) return ""; val b = step(-1) ?: return ""; val n = ChronoUnit.DAYS.between(from, end); val e = b.from.plusDays(n).let { if (it.isAfter(b.to)) b.to else it }; val was = data.sum(b.from, e); if (was < 100 || total < 1) return ""
        val part = now && end != to; val name = when (kind) { DAY -> "the day before"; WEEK -> if (part) "the same days last week" else "the week before"; MONTH -> (if (part) "the same days of " else "") + f(b.from, "MMMM"); else -> (if (part) "the same days of " else "") + "${b.from.year}" }
        val d = (total / was - 1) * 100; return if (kotlin.math.abs(d) < 1.5) "The same as $name" else "%,.0f%% %s than %s".format(kotlin.math.abs(d), if (d > 0) "more" else "less", name) }
}
