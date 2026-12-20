package bd.shad.bazar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Periods for the spending page. A week starts on Saturday, as in Bangladesh. */
enum class Period { DAY, WEEK, MONTH, YEAR, ALL }

data class Span(val from: LocalDate, val to: LocalDate)

object Spend {
    fun span(p: Period, anchor: LocalDate): Span = when (p) {
        Period.DAY -> Span(anchor, anchor)
        Period.WEEK -> anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY)).let { Span(it, it.plusDays(6)) }
        Period.MONTH -> Span(anchor.withDayOfMonth(1), anchor.withDayOfMonth(anchor.lengthOfMonth()))
        Period.YEAR -> Span(anchor.withDayOfYear(1), anchor.withDayOfYear(anchor.lengthOfYear()))
        Period.ALL -> Span(LocalDate.of(2000, 1, 1), LocalDate.of(2100, 1, 1))
    }

    fun move(p: Period, anchor: LocalDate, by: Long): LocalDate = when (p) {
        Period.DAY -> anchor.plusDays(by)
        Period.WEEK -> anchor.plusWeeks(by)
        Period.MONTH -> anchor.plusMonths(by)
        Period.YEAR -> anchor.plusYears(by)
        Period.ALL -> anchor
    }

    fun label(p: Period, anchor: LocalDate): String {
        val s = span(p, anchor)
        return when (p) {
            Period.DAY -> Fmt.friendly(anchor)
            Period.WEEK -> if (s.from.month == s.to.month) digits("${s.from.dayOfMonth}–${s.to.dayOfMonth} ") + Fmt.monthName(s.to.monthValue)
                           else Fmt.dateShort(s.from) + " – " + Fmt.dateShort(s.to)
            Period.MONTH -> Fmt.monthName(anchor.monthValue) + digits(" ${anchor.year}")
            Period.YEAR -> digits("${anchor.year}")
            Period.ALL -> t("আজীবন", "All time")
        }
    }

    /** Lines that cost money, with the list they belong to. Only saved lists count, never the cart. */
    fun lines(lists: List<ShopList>, span: Span, profileId: String?): List<Pair<ShopList, ListItem>> =
        lists.filter { it.status != "draft" && (profileId == null || it.profileId == profileId) && !it.date.isBefore(span.from) && !it.date.isAfter(span.to) }
            .flatMap { l -> l.items.filter { (it.paid ?: 0.0) > 0 }.map { l to it } }

    fun total(lines: List<Pair<ShopList, ListItem>>): Double = lines.sumOf { it.second.paid ?: 0.0 }
}
