package bd.shad.map.tools

import android.view.View
import android.widget.LinearLayout
import bd.shad.steps.*
import com.shad.syed.core.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

/** The ways he makes often, one of them chosen. */
abstract class WayPage(a: ToolHost, private val least: Int) : TripPage(a) {
    protected var ways: List<TripMath.Way> = emptyList(); protected var way: TripMath.Way? = null; private var chosen: String? = null
    override fun prepare() { ways = TripMath.ways(trips).filter { it.trips.size >= least }; way = ways.firstOrNull { it.name == chosen } ?: ways.firstOrNull(); way?.let { work(it) } }
    open fun work(w: TripMath.Way) {}
    protected fun choose() { box.addView(chooser(a, AppTheme.look!!.gold, way!!.name) { a.open("Choose a way", Ways()) }) }
    private inner class Ways : Screen { private val b = vbox(a); override val view: View = scroll(a, b)
        init { b.addView(Ui.card(a).apply { ways.forEachIndexed { i, w -> if (i > 0) addView(rule(a)); addView(pair(a, w.name, Say.many(w.trips.size, "trip"), Say.time(w.usual)) { chosen = w.name; a.pop(); start() }) } }) } }
}

/** How long a way takes usually, and when leaving now. */
class UsualPage(a: ToolHost) : WayPage(a, 1) {
    override fun draw() { clear(); val w = way; val l = AppTheme.look!!
        if (w == null) { box.addView(empty(a, "clock", "No way known yet", "Make a trip with the Speed meter or with directions. After a few trips on the same way you see here how long it takes, and at which hour it is quickest.")); return }
        choose(); val h = w.hours(zone); val now = LocalDateTime.now(zone).hour; val t = w.trips
        box.addView(Ui.card(a).apply { addView(Ui.label(a, "Usually", 13.5f, Ui.muted, true)); addView(big(a, Say.time(w.usual), 28f))
            val here = h[now] ?: listOfNotNull(h[(now + 23) % 24], h[(now + 1) % 24]).takeIf { it.isNotEmpty() }?.average(); addView(Ui.label(a, if (here != null) "Leaving now: about ${Say.time(here)}" else "No trip of yours at this hour yet", 13f, if (here != null) Ui.accent else Ui.muted, true)); addView(rule(a, 13)); addView(facts(a, Say.time(w.best.minutes) to "Quickest", Say.time(w.worst.minutes) to "Longest", "${t.size}" to "Trips")) })
        val known = h.withIndex().filter { it.value != null }; if (known.size > 1) { val best = known.minByOrNull { it.value!! }!!; val bad = known.maxByOrNull { it.value!! }!!
            box.addView(Ui.card(a).apply { addView(head(a, "clock", l.gold, "By the hour you leave")); addView(pair(a, "Quickest: ${Say.hour(best.index)} to ${Say.hour(best.index + 1)}", "", Say.time(best.value!!), l.ok)); addView(rule(a)); addView(pair(a, "Slowest: ${Say.hour(bad.index)} to ${Say.hour(bad.index + 1)}", "", Say.time(bad.value!!), l.hot)) }) }
        val days = t.groupBy { it.local(zone).dayOfWeek }; if (days.size > 1) { val o = (0..6).map { Week.first().plus(it.toLong()) }; val m = o.map { d -> days[d]?.let { TripMath.median(it.map { j -> j.minutes }) } }; val lo = m.filterNotNull().min(); val hi = m.filterNotNull().max()
            box.addView(Ui.card(a).apply { addView(head(a, "cal", l.gold, "Minutes by the day of the week")); addView(NumBars(a, m, o.map { it.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH) }, 150) { v -> if (v >= hi && hi > lo * 1.2) l.hot else if (v <= lo) l.ok else l.gold }) }) }
        box.addView(Ui.card(a).apply { addView(head(a, "route", l.gold, "Last trips")); t.reversed().take(8).forEachIndexed { i, j -> if (i > 0) addView(rule(a)); addView(pair(a, "${Say.date(j.local(zone).toLocalDate())}, ${Fmt.time(j.start)}", "${j.mode}, ${Say.km(j.dist)}", Say.time(j.minutes))) } }); box.addView(foot(a, learn))
    }
}

/** When a way is jammed, and where. */
class JamPage(a: ToolHost) : WayPage(a, 3) {
    private var slow: List<Triple<String, TripMath.Slow, String>> = emptyList()
    override fun work(w: TripMath.Way) { val s = TripMath.slow(w.trips.filter { it.path }.takeLast(40).map { it to Trips.path(a, it.id) }, zone)
        slow = s.map { x -> val p = Spots.name(a, x.a); val q = Spots.name(a, x.b); Triple(if (p == q) p else "$p to $q", x, if (x.spans().size > 2) "At many hours" else x.spans().joinToString(" and ") { "${Say.hour(it.first)} to ${Say.hour(it.second)}" }) } }
    override fun draw() { clear(); val w = way; val l = AppTheme.look!!
        if (w == null) { box.addView(empty(a, "jam", "Not enough trips yet", "Make the same way three times with the Speed meter or with directions, at different hours. Then you see here when to leave, and where the road gets slow.")); return }
        choose(); val h = w.hours(zone); val r = TripMath.rush(h)
        box.addView(Ui.card(a).apply { addView(Ui.label(a, w.name, 13.5f, Ui.muted, true)); addView(big(a, if (r == null) "No jam seen yet" else if (r.from == 0) "Leave after ${Say.hour(r.to)}" else "Leave before ${Say.hour(r.from)}", 23f))
            addView(small(a, if (r == null) (if (h.count { it != null } < 3) "Trips at more hours of the day are needed to see one." else "At every hour you left, this way took about the same time.") else "From ${Say.hour(r.from)} to ${Say.hour(r.to)} this way takes about ${r.more} minutes more.")) })
        val from = h.indexOfFirst { it != null }.coerceAtMost(12); val to = h.indexOfLast { it != null }.coerceAtLeast(from + 13).coerceAtMost(23); val a0 = (to - 13).coerceIn(0, from); val base = h.filterNotNull().min()
        box.addView(Ui.card(a).apply { addView(head(a, "jam", l.gold, "Minutes by the hour you left", Say.many(w.trips.size, "trip"))); addView(NumBars(a, (a0..to).map { h[it] }, (a0..to).map { if ((it - a0) % (if (to - a0 > 15) 3 else if (to - a0 > 13) 2 else 1) == 0) "${(it + 11) % 12 + 1}${if (it < 12) "a" else "p"}" else "" }, 185) { v -> if (v >= base * 1.7) l.hot else if (v >= base * 1.25) l.gold else l.ok }); addView(small(a, "Hours without a number: no trip of yours yet.", 6)) })
        box.addView(Ui.card(a).apply { addView(Ui.label(a, "Where it gets slow", 15f, Ui.text, true).apply { setPadding(0, 0, 0, Ui.dp(a, 6)) }); if (slow.isEmpty()) addView(small(a, if (w.trips.count { it.path } < 3) "Three trips with their way on the phone are needed for this." else "No place where you lose more than two minutes."))
            slow.forEachIndexed { i, (n, x, t) -> if (i > 0) addView(rule(a)); addView(hbox(a).apply { addView(View(a).apply { background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(l.hot) } }, LinearLayout.LayoutParams(Ui.dp(a, 10), Ui.dp(a, 10)).apply { marginEnd = Ui.dp(a, 13) }); addView(grow(pair(a, n, t, "+${x.more} min", l.hot))) }) } }); box.addView(foot(a, learn))
    }
}

/** How many hours he spent on the road. */
class HoursPage(a: ToolHost) : TripPage(a) {
    private var span = 1; private var off = 0
    override fun draw() { clear(); val l = AppTheme.look!!; val today = LocalDate.now()
        if (trips.isEmpty()) { box.addView(empty(a, "sand", "No trips yet", "Your hours on the road, by week, month and year, come here with the first trip.")); return }
        val first = trips.first().local(zone).toLocalDate()
        val from = when (span) { 0 -> Week.start(today).plusWeeks(off.toLong()); 1 -> today.withDayOfMonth(1).plusMonths(off.toLong()); else -> LocalDate.of(today.year + off, 1, 1) }
        val to = when (span) { 0 -> from.plusDays(6); 1 -> from.with(TemporalAdjusters.lastDayOfMonth()); else -> LocalDate.of(from.year, 12, 31) }
        box.addView(Pick4(a, listOf("Week", "Month", "Year"), span) { span = it; off = 0; draw() }.apply { (layoutParams as LinearLayout.LayoutParams).bottomMargin = Ui.dp(a, 14) })
        box.addView(stepper(a, when (span) { 0 -> if (off == 0) "This week" else "${Fmt.short(from)} to ${Fmt.short(to)}"; 1 -> Say.month(from); else -> "${from.year}" }, from > first, off < 0) { off += it; draw() })
        val t = TripMath.between(trips, from, to, zone); val s = TripMath.sum(t)
        val (v, n) = when (span) { 0 -> (0..6).map { i -> t.filter { it.local(zone).toLocalDate() == from.plusDays(i.toLong()) }.sumOf { it.minutes } / 60 } to (0..6).map { Fmt.wd(from.plusDays(it.toLong())) }
            1 -> { val k = (to.dayOfMonth + 6) / 7; (0 until k).map { i -> t.filter { (it.local(zone).dayOfMonth - 1) / 7 == i }.sumOf { it.minutes } / 60 } to (0 until k).map { "${it * 7 + 1} to ${minOf(it * 7 + 7, to.dayOfMonth)}" } }
            else -> (1..12).map { m -> t.filter { it.local(zone).monthValue == m }.sumOf { it.minutes } / 60 } to "JFMAMJJASOND".map { "$it" } }
        box.addView(Ui.card(a).apply { addView(Ui.label(a, "On the road", 13.5f, Ui.muted, true)); addView(big(a, Say.time(s.minutes), 28f)); addView(small(a, if (s.trips == 0) "No trip in this time." else "${Say.many(s.trips, "trip")}, ${Say.km(s.dist)}"))
            if (s.trips > 0) { addView(gap(a, 14)); val m = v.max(); addView(NumBars(a, v.map { if (it > 0) it else null }, n, 160, { if (it < 9.95) "%.1f".format(it) else "%.0f".format(it) }) { x -> if (x >= m) l.fill1 else l.c3 }); addView(small(a, "Hours", 4)) } })
        if (s.trips > 0) { val g = t.groupBy { it.mode.ifEmpty { "Other" } }.mapValues { e -> e.value.sumOf { it.minutes } }.entries.sortedByDescending { it.value }; box.addView(Ui.card(a).apply { addView(head(a, "bus", l.gold, "By kind of ride")); for ((k, x) in g) addView(share(a, k, Say.time(x), x / s.minutes, l.gold)) })
            val jam = t.sumOf { maxOf(0.0, it.minutes - it.moving / 60.0) }; if (jam >= 1) box.addView(Ui.card(a).apply { addView(pair(a, "Standing still", "In jams, at lights and at stops", Say.time(jam), l.hot)) }) }
    }
}

/** A year of travelling on one page. */
class YearPage(a: ToolHost) : TripPage(a) {
    private var year = LocalDate.now().year; private var seen: Map<String, Visits.Visit> = emptyMap()
    override fun prepare() { seen = Visits.all(a) }
    override fun draw() { clear(); val l = AppTheme.look!!; val now = LocalDate.now().year
        if (trips.isEmpty()) { box.addView(empty(a, "year", "No trips yet", "Kilometres, hours, places and records of a whole year come together here.")); return }
        box.addView(stepper(a, "$year", year > trips.first().local(zone).year, year < now) { year += it; draw() }); val t = trips.filter { it.local(zone).year == year }; val s = TripMath.sum(t)
        val news = seen.values.count { it.day.startsWith("$year") }
        box.addView(Ui.card(a).apply { addView(Ui.label(a, "You travelled", 13.5f, Ui.muted, true)); addView(big(a, Say.km(s.dist), 30f)); val part = s.dist / 804_000; addView(Ui.label(a, if (s.dist < 50_000) "In ${Say.many(s.trips, "trip")}" else if (part >= 1) "${"%.1f".format(part)} times the road from Panchagarh to Cox's Bazar" else "${(part * 100).toInt()}% of the road from Panchagarh to Cox's Bazar", 13f, Ui.accent, true)); addView(rule(a, 13)); addView(facts(a, Say.time(s.minutes) to "On the road", "${s.trips}" to "Trips", "$news" to "New districts")) })
        if (t.isNotEmpty()) { val m = (1..12).map { k -> t.filter { it.local(zone).monthValue == k }.sumOf { it.dist } / 1000 }
            box.addView(Ui.card(a).apply { addView(head(a, "bars", l.gold, "Kilometres by month")); addView(NumBars(a, m.map { if (it > 0) it else null }, "JFMAMJJASOND".map { "$it" }, 150, { Draw.k(it) }) { v -> if (v >= m.max()) l.fill1 else l.c3 }) })
            box.addView(Ui.card(a).apply { val far = t.maxByOrNull { it.dist }!!; addView(pair(a, "Longest trip", "${TripList.title(far)}, ${Say.date(far.local(zone).toLocalDate())}", Say.km(far.dist))); val q = t.maxByOrNull { it.top }!!; addView(rule(a)); addView(pair(a, "Top speed", "${q.mode}, ${Say.date(q.local(zone).toLocalDate())}", "%.0f km/h".format(q.top)))
                val w = TripMath.ways(t).firstOrNull(); if (w != null && w.trips.size > 1) { addView(rule(a)); addView(pair(a, "Made most often", w.name, "${w.trips.size} times")) }
                val d = t.groupBy { it.local(zone).dayOfWeek }.maxByOrNull { it.value.size }!!; addView(rule(a)); addView(pair(a, "Most on the road", d.key.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH) + "s", Say.many(d.value.size, "trip"))); if (s.cost > 0) { addView(rule(a)); addView(pair(a, "Spent on the road", "", Say.tk(s.cost))) } }) }
    }
}
