package bd.shad.steps

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import bd.shad.map.tools.Move
import com.shad.syed.core.*
import java.time.LocalDate
import java.time.LocalTime

/** The three parts of the steps with a bar at the bottom. History is the first page. */
class Root(private val a: StepsActivity) : Screen {
    private val frame = FrameLayout(a); private val bar = hbox(a); private val box = vbox(a); override val view: View = box
    private val history = HistoryPage(a)
    private val pages = listOf<Screen>(history, WalksPage(a), RecordsPage(a, this)); private var sel = 0; private var shown = -1
    init { box.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f)); val m = Ui.dp(a, 14); bar.background = if (Soft.on) Soft.raised(Ui.dp(a, 28).toFloat(), 5f) else Ui.glass(a, 22, AppTheme.look!!.solid); box.addView(bar, LinearLayout.LayoutParams(-1, Ui.dp(a, 62)).apply { setMargins(m, Ui.dp(a, 4), m, Ui.dp(a, 8)) }) }
    fun go(i: Int) { if (i == sel && shown == i) { (pages[i].view as? android.widget.ScrollView)?.smoothScrollTo(0, 0); return }; sel = i.coerceIn(0, 2); start() }
    /** History with this period and this day chosen */
    fun history(period: Int, day: LocalDate?) { history.show(period, day); go(0) }
    private fun drawBar() { bar.removeAllViews(); listOf("History", "Walks", "Records").forEachIndexed { i, n -> val col = if (i == sel) Ui.accent else Ui.muted
        bar.addView(vbox(a).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(0, -1, 1f); contentDescription = n; if (Soft.on) { if (i == sel) { background = Soft.recessed(Ui.dp(a, 22).toFloat(), 3f); (layoutParams as LinearLayout.LayoutParams).setMargins(Ui.dp(a, 5), Ui.dp(a, 5), Ui.dp(a, 5), Ui.dp(a, 5)) }; if (Soft.lens) Ui.pressable(this) }; addView(when (i) { 0 -> IconView(a, "usage", col, 23); 1 -> Glyph(a, "walk", col, 23); else -> Glyph(a, "cup", col, 23) }); addView(Ui.label(a, n, 11.5f, col, i == sel).apply { gravity = Gravity.CENTER; maxLines = 1; setPadding(0, Ui.dp(a, 4), 0, 0) }); setOnClickListener { go(i) } }) } }
    override fun start() { if (shown != sel) { if (shown >= 0) pages[shown].stop(); frame.removeAllViews(); frame.addView(pages[sel].view); shown = sel; drawBar(); frame.alpha = 0.4f; frame.animate().alpha(1f).setDuration(180).start() }; pages[sel].start() }
    override fun stop() { if (shown >= 0) pages[shown].stop() }
    override fun onBack(): Boolean { if (sel != 0) { go(0); return true }; return pages[0].onBack() }
}

/** what is known about one day beside its steps */
class DayMore(private val a: StepsActivity, private val changed: () -> Unit) : LinearLayout(a) {
    init { orientation = VERTICAL }
    fun set(d: LocalDate, walks: Boolean) {
        removeAllViews(); val x = Count.day(d); val s = Count.of(d); val today = d == LocalDate.now(); val has = x.hours.sum() >= 1
        addView(stats(a, "Energy" to Body.kcal(s), "Active" to if (!has && s > 0) "Not kept" else Fmt.mins(x.active), "Brisk" to if (!has && s > 0) "Not kept" else Fmt.mins(x.brisk)))
        addView(Ui.label(a, "Hour by hour", 15f, Ui.text, true).apply { setPadding(0, Ui.dp(a, 18), 0, Ui.dp(a, 4)) })
        if (!has) addView(Ui.label(a, if (today) "The hours fill in as you walk." else if (s < 1) "No steps on this day." else "Hours are kept from version 2.0 on. This day has its total only.", 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f) })
        else { val best = x.hours.indices.maxByOrNull { x.hours[it] } ?: 0; val nowH = if (today) LocalTime.now().hour else -1; val t = Ui.label(a, "Most from ${Draw.hour(best)} to ${Draw.hour((best + 1) % 24)}: ${Fmt.n(x.hours[best])}", 13f, Ui.muted).apply { setPadding(0, 0, 0, Ui.dp(a, 8)) }; addView(t)
            addView(Bars(a, 130).apply { few = true; set(x.hours.mapIndexed { i, v -> Bars.B(v, if (i % 6 == 0) Draw.hour(i) else "", i == best, i == nowH) }); onPick = { i -> t.text = "${Draw.hour(i)} to ${Draw.hour((i + 1) % 24)}: ${Fmt.n(x.hours[i])} steps, ${Body.km(x.hours[i])}"; t.setTextColor(Ui.text) } })
            val miss = s - x.hours.sum(); if (miss > maxOf(50.0, s * 0.05)) addView(Ui.label(a, "${Fmt.n(miss)} steps of this day have no hour.", 11.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 8), 0, 0) }) }
        if (walks) { val w = Walks.all(a).filter { Engine.day(it.s, java.time.ZoneId.systemDefault()) == d }; if (w.isNotEmpty()) { addView(Ui.label(a, if (w.size == 1) "1 walk" else "${w.size} walks", 15f, Ui.text, true).apply { setPadding(0, Ui.dp(a, 18), 0, Ui.dp(a, 2)) }); for (q in w) addView(WalkRow(a, q, false) { changed() }) } }
    }
}

/**
 * The first page. It opens with today chosen in this month; every day, week, month and year ever saved is here too.
 * A touch chooses one, and everything about it shows below on the same page.
 */
class HistoryPage(private val a: StepsActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); private var period = 0; private var offset = 0; private var calendar = Api.sp.getBoolean("st_cal", false); private var chosen: LocalDate? = null
    private class It(val label: String, val full: String, val v: Double, val from: LocalDate, val to: LocalDate, val now: Boolean)
    private var items: List<It> = emptyList(); private var days: Map<String, Double> = emptyMap(); private val name = vbox(a); private val detail = vbox(a); private val list = vbox(a)
    private val top = vbox(a); private var big: TextView? = null; private var far: TextView? = null; private var today = LocalDate.now(); private var built = 0L
    /** new steps while the page is open: the numbers of today at once, the rest once a minute */
    private val live: () -> Unit = { if (LocalDate.now() != today) start() else if (System.currentTimeMillis() - built > 60_000) draw() else if (period == 0 && chosen == today) { val n = Count.today(); big?.text = Fmt.n(n) + " steps"; far?.text = Body.km(n) } }
    fun show(p: Int, d: LocalDate?) { period = p; chosen = d; offset = 0; val t = LocalDate.now(); if (d != null) offset = when (p) { 0 -> months(d); 1 -> -((java.time.temporal.ChronoUnit.WEEKS.between(Week.start(d), Week.start(t))) / 12).toInt(); 2 -> d.year - t.year; else -> 0 }.coerceAtMost(0); (view as android.widget.ScrollView).scrollTo(0, 0) }
    /** how many months back the day is, as a number below zero */
    private fun months(d: LocalDate) = java.time.temporal.ChronoUnit.MONTHS.between(LocalDate.now().withDayOfMonth(1), d.withDayOfMonth(1)).toInt()
    private fun v(d: LocalDate) = days[d.toString()] ?: 0.0
    private fun sum(f: LocalDate, t: LocalDate): Double { val x = f.toString(); val y = t.toString(); return days.entries.sumOf { if (it.key in x..y) it.value else 0.0 } }
    private fun month(f: LocalDate, year: Boolean): It { val t = LocalDate.now(); val s = sum(f, f.plusDays(f.lengthOfMonth() - 1L)); return It(if (year) Fmt.mon(f) + " " + (f.year % 100) else Fmt.mon(f), Fmt.month(f), s, f, f.plusDays(f.lengthOfMonth() - 1L), f.month == t.month && f.year == t.year) }
    private fun draw() {
        built = System.currentTimeMillis(); box.removeAllViews(); days = Count.days().filterKeys { it.length == 10 }; val first = days.filterValues { it > 0 }.keys.minOrNull()?.let { try { LocalDate.parse(it) } catch (_: Exception) { null } } ?: today
        box.addView(top)
        box.addView(Pick4(a, listOf("Days", "Weeks", "Months", "Years", "All"), period) { period = it; offset = 0; chosen = null; draw() }.apply { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(a, 48)).apply { bottomMargin = Ui.dp(a, 14) } })
        val l = ArrayList<It>(); var title = ""; var before = -1.0; var beforeName = ""
        when (period) {
            0 -> { val f = today.withDayOfMonth(1).plusMonths(offset.toLong()); title = Fmt.month(f); for (i in 0 until f.lengthOfMonth()) { val d = f.plusDays(i.toLong()); if (d.isAfter(today)) break; l += It("${i + 1}", Fmt.day(d), v(d), d, d, d == today) }
                val p = f.minusMonths(1); before = sum(p, p.plusDays(minOf(l.size, p.lengthOfMonth()) - 1L)); beforeName = if (offset == 0) "the same days of ${Fmt.mon(p)}" else Fmt.mon(p) }
            1 -> { val end = Week.start(today).plusWeeks(offset * 12L); var w = end.minusWeeks(11); title = "${Fmt.short(w)} to ${Fmt.full(end.plusDays(6))}"; while (!w.isAfter(end)) { val t = sum(w, w.plusDays(6)); l += It(Fmt.short(w), "${Fmt.short(w)} to ${Fmt.full(w.plusDays(6))}", t, w, w.plusDays(6), w == Week.start(today)); w = w.plusWeeks(1) } }
            2 -> { val y = today.year + offset; title = "$y"; for (m in 1..12) { val f = LocalDate.of(y, m, 1); if (f.isAfter(today)) break; l += month(f, false) } }
            3 -> { title = "Every year"; for (y in first.year..today.year) { val f = LocalDate.of(y, 1, 1); val t = sum(f, LocalDate.of(y, 12, 31)); l += It("$y", "$y", t, f, LocalDate.of(y, 12, 31), y == today.year) } }
            else -> { title = "Since ${Fmt.full(first)}"; var f = maxOf(first.withDayOfMonth(1), today.withDayOfMonth(1).minusMonths(119)); while (!f.isAfter(today)) { l += month(f, true); f = f.plusMonths(1) } }
        }
        items = l; val most = items.maxOfOrNull { it.v } ?: 0.0
        val c = Ui.card(a); box.addView(c); val nav = period < 3
        c.addView(hbox(a).apply { if (nav) addView(step(a, true, "Before") { offset--; chosen = null; draw() }); addView(grow(one(Ui.label(a, title, 17f, Ui.text, true), 17f).apply { gravity = Gravity.CENTER; typeface = Ui.head; if (!nav) minHeight = Ui.dp(a, 30) })); if (nav) addView(step(a, offset < 0, "Next") { offset++; chosen = null; draw() }) })
        if (period == 0) c.addView(Pick4(a, listOf("Bars", "Calendar"), if (calendar) 1 else 0) { calendar = it == 1; Api.sp.edit().putBoolean("st_cal", calendar).apply(); draw() }.apply { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(a, 42)).apply { topMargin = Ui.dp(a, 12) } })
        // how much, above; the bars or the calendar, below
        c.addView(name.apply { (parent as? android.view.ViewGroup)?.removeView(this); setPadding(0, Ui.dp(a, 16), 0, Ui.dp(a, 10)) })
        val sel = if (period == 4 && chosen == null) -1 else items.indexOfFirst { chosen != null && !chosen!!.isBefore(it.from) && !chosen!!.isAfter(it.to) }.let { if (it >= 0) it else if (offset == 0) items.size - 1 else items.indexOfLast { q -> q.v > 0 }.let { q -> if (q >= 0) q else items.size - 1 } }
        if (period == 0 && calendar) c.addView(MonthView(a).apply { set(items[0].from, days, items.getOrNull(sel)?.from); onDay = { d -> pick(items.indexOfFirst { it.from == d }) } }, LinearLayout.LayoutParams(-1, -2))
        else c.addView(Bars(a, 190).apply { numbers = items.size <= 13; set(items.map { Bars.B(it.v, it.label, it.v >= most, it.now) }, sel); onPick = { i -> pick(i) } })
        box.addView(detail.apply { (parent as? android.view.ViewGroup)?.removeView(this) }); pick(sel)
        // the whole period
        if (period != 4) { val total = items.sumOf { it.v }; val f = items.first().from; val e = minOf(items.last().to, today); val act = days.count { it.key in f.toString()..e.toString() && it.value > 0 }
            box.addView(Ui.card(a).apply { addView(Ui.title(a, "Together: $title")); addView(stats(a, "Steps" to Fmt.n(total), "Distance" to Body.km(total))); addView(stats(a, "Average a day" to Fmt.n(if (act > 0) total / act else 0.0), "Days walked" to "$act"))
                if (before >= 100 && total >= 1) { val d = (total / before - 1) * 100; addView(Ui.label(a, if (kotlin.math.abs(d) < 1.5) "About the same as $beforeName" else "%.0f%% %s than %s".format(kotlin.math.abs(d), if (d > 0) "more" else "less", beforeName), 13f, if (d >= 1.5) Ui.good else Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 10), 0, 0); layoutParams = LinearLayout.LayoutParams(-1, -2) }) } }) }
        totals()
        list.removeAllViews(); (list.parent as? android.view.ViewGroup)?.removeView(list); box.addView(list); val rows = items.withIndex().filter { it.value.v > 0 }.reversed()
        if (rows.isNotEmpty()) list.addView(Ui.card(a).apply { addView(Ui.title(a, "By date")); val mx = rows.maxOf { it.value.v }
            for ((i, r) in rows) addView(hbox(a).apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8)); minimumHeight = Ui.dp(a, 48)
                addView(grow(vbox(a).apply { addView(Ui.label(a, if (period == 0) Fmt.full(r.from) else r.full, 14f)); addView(Part(a, (r.v / mx).toFloat(), r.v >= mx)) })); addView(vbox(a).apply { gravity = Gravity.END; setPadding(Ui.dp(a, 14), 0, 0, 0); addView(Ui.label(a, Fmt.n(r.v), 15f, if (r.v >= mx) Ui.accent else Ui.text, true).apply { gravity = Gravity.END }); addView(Ui.label(a, Body.km(r.v), 11.5f, Ui.muted).apply { gravity = Gravity.END; setPadding(0, Ui.dp(a, 2), 0, 0) }) })
                setOnClickListener { chosen = items[i].from; draw(); (view as android.widget.ScrollView).smoothScrollTo(0, 0) } }) })
        box.addView(Ui.label(a, "Distance and energy are estimates from the step length and weight in Settings.", 12f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(Ui.dp(a, 10), Ui.dp(a, 14), Ui.dp(a, 10), 0); layoutParams = LinearLayout.LayoutParams(-1, -2) })
    }
    /** today, this week, month, year and all time in one place; a touch opens that part above */
    private fun totals() {
        fun since(d: LocalDate): Double = days.filterKeys { it >= d.toString() }.values.sum()
        val c = Ui.card(a); c.addView(Ui.title(a, "All your steps"))
        fun row(n: String, v: Double, p: Int) = c.addView(hbox(a).apply { minimumHeight = Ui.dp(a, 46); addView(grow(Ui.label(a, n, 14.5f, Ui.muted))); addView(vbox(a).apply { gravity = Gravity.END; addView(Ui.label(a, Fmt.n(v), 16.5f, Ui.text, true).apply { gravity = Gravity.END }); addView(Ui.label(a, Body.km(v), 12f, Ui.muted).apply { gravity = Gravity.END; setPadding(0, Ui.dp(a, 2), 0, 0) }) }); addView(arrow(a).apply { setPadding(Ui.dp(a, 12), 0, 0, 0) }); setOnClickListener { show(p, null); draw() }; Ui.pressable(this) })
        row("Today", v(today), 0); row("This week", since(Week.start(today)), 1); row("This month", since(today.withDayOfMonth(1)), 2); row("This year", since(today.withDayOfYear(1)), 3); row("All time", days.values.sum(), 4); box.addView(c)
    }
    /** the week of the chosen day as bars; a touch chooses that day */
    private fun week(day: LocalDate) {
        val c = Ui.card(a); val ws = Week.start(day); c.addView(Ui.title(a, if (ws == Week.start(today)) "This week" else "Week of ${Fmt.short(ws)}"))
        val l = (0L..6L).map { ws.plusDays(it) }; val n = l.sumOf { v(it) }; val most = l.maxOf { v(it) }
        c.addView(Bars(a, 150).apply { numbers = true; set(l.map { Bars.B(v(it), Fmt.wd(it), v(it) >= most, it == today) }, l.indexOf(day)); onPick = { i -> if (!l[i].isAfter(today) && l[i] != day) post { offset = months(l[i]); chosen = l[i]; draw() } } })
        c.addView(Ui.label(a, "${Fmt.n(n)} steps, ${Body.km(n)}", 13f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 10), 0, 0); layoutParams = LinearLayout.LayoutParams(-1, -2) }); detail.addView(c)
    }
    /** today compared with the usual number at this time of the day */
    private fun usual(s: Double): String {
        if (!Count.has()) return ""
        val now = LocalTime.now(); val days = (1L..14L).map { Count.day(today.minusDays(it)).hours }.filter { it.sum() > 0 }; if (days.size < 3) return ""
        val u = days.sumOf { h -> (0 until now.hour).sumOf { h[it] } + h[now.hour] * now.minute / 60.0 } / days.size; if (u < 100 && s < 100) return ""
        val d = s - u; return if (kotlin.math.abs(d) < maxOf(150.0, u * 0.08)) "About your usual number by this time" else "${Fmt.n(kotlin.math.abs(d))} ${if (d > 0) "more" else "fewer"} than usual by this time"
    }
    /** what has to be allowed first, and the data of the old app */
    private fun cards() {
        top.removeAllViews()
        Move.card(a, Move.STEPS) { cards() }?.let { top.addView(it) }
        if (!Count.has()) { top.addView(Ui.card(a).apply { addView(Ui.label(a, "This phone has no step sensor, so it cannot count. Steps from a backup still show here.", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f) }) }); return }
        if (!Count.allowed()) { top.addView(Ui.card(a).apply { addView(Ui.title(a, "Allow counting")); addView(Ui.label(a, "Android asks for Physical activity before an app may read the step sensor. Nothing leaves this phone.", 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 12)) }); addView(hbox(a).apply { addView(Ui.button(a, "Allow") { a.askPermissions() }) }) }); return }
        if (CountService.wanted() && !Battery.free(a) && !Api.sp.getBoolean("st_bat_no", false)) top.addView(Ui.card(a).apply { addView(Ui.title(a, "Keep counting all day")); addView(Ui.label(a, "Battery saving can stop the counting in the background. Let this app run without it. The step sensor itself uses very little battery.", 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 12)) }); addView(hbox(a).apply { addView(Ui.button(a, "Allow") { Battery.ask(a) }); addView(Ui.button(a, "Not now", false) { Api.sp.edit().putBoolean("st_bat_no", true).apply(); cards() }) }) })
    }
    /** shows everything about one bar or day, on this page */
    private fun pick(i: Int) {
        val it = items.getOrNull(i); name.removeAllViews(); detail.removeAllViews(); if (it != null) chosen = it.from
        val v = it?.v ?: days.values.sum(); val f = it?.from ?: (days.keys.minOrNull()?.let { k -> LocalDate.parse(k) } ?: today); val e = minOf(it?.to ?: today, today)
        name.addView(Ui.label(a, it?.full ?: "All time", 13.5f, Ui.muted)); name.addView(hbox(a).apply { gravity = Gravity.BOTTOM; setPadding(0, Ui.dp(a, 5), 0, 0); addView(grow(Ui.bigNum(a, Fmt.n(v) + " steps", 27f).also { n -> big = n })); addView(Ui.bigNum(a, Body.km(v), 19f, Ui.accent).also { n -> far = n }) })
        if (it != null && period == 4) name.addView(Ui.label(a, "Show all time", 13.5f, Ui.accent, true).apply { setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 6)); setOnClickListener { chosen = null; draw() } })
        val c = Ui.card(a); detail.addView(c); c.addView(Ui.title(a, it?.full ?: "All time"))
        if (it != null && period == 0) { val u = if (it.from == today) usual(v) else ""; if (u.isNotEmpty()) c.addView(Ui.label(a, u, 13f, Ui.muted).apply { setPadding(0, 0, 0, Ui.dp(a, 12)) })
            c.addView(DayMore(a) { pick(i) }.apply { set(it.from, true) }); c.addView(gap(a, 14)); c.addView(hbox(a).apply { addView(grow(Ui.button(a, "Share this day", false) { Share.day(a, it.from) })) }); week(it.from); return }
        val inside = days.filter { q -> q.key in f.toString()..e.toString() && q.value > 0 }; val best = inside.maxByOrNull { q -> q.value }
        c.addView(stats(a, "Energy" to Body.kcal(v), "Average a day" to Fmt.n(if (inside.isEmpty()) 0.0 else v / inside.size), "Days walked" to "${inside.size}"))
        if (best != null) c.addView(Ui.row(a, "Best day", "${Fmt.full(LocalDate.parse(best.key))}, ${Fmt.n(best.value)}").apply { setPadding(0, Ui.dp(a, 14), 0, 0) })
        // what the period is made of
        val span = java.time.temporal.ChronoUnit.DAYS.between(f, it?.to ?: today) + 1; val t = Ui.label(a, "", 13f, Ui.muted).apply { setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 8)) }
        val parts: List<It> = if (it == null) (f.year..today.year).map { y -> val x = LocalDate.of(y, 1, 1); It("$y", "$y", sum(x, LocalDate.of(y, 12, 31)), x, LocalDate.of(y, 12, 31), y == today.year) }
            else if (span <= 31) (0 until span).map { n -> val d = f.plusDays(n); It(if (span <= 7) Fmt.wd(d) else "${d.dayOfMonth}", Fmt.full(d), v(d), d, d, d == today) } else (1..12).map { m -> month(LocalDate.of(f.year, m, 1), false) }
        t.text = if (it == null) "Year by year" else if (span <= 31) "Day by day" else "Month by month"; c.addView(t); c.addView(Bars(a, 140).apply { val most = parts.maxOf { q -> q.v }; numbers = parts.size <= 12; set(parts.map { q -> Bars.B(q.v, q.label, q.v >= most, q.now) }); onPick = { n -> val q = parts[n]; t.text = "${q.full}: ${Fmt.n(q.v)} steps, ${Body.km(q.v)}"; t.setTextColor(Ui.text) } })
    }
    override fun start() { val t = LocalDate.now(); if (t != today) { if (chosen == today) { chosen = null; offset = 0 }; today = t }; cards(); draw(); Count.watchers += live }
    override fun stop() { Count.watchers -= live }
    /** back to today first, then out */
    override fun onBack(): Boolean { if (period != 0 || offset != 0 || chosen != null && chosen != today) { show(0, null); draw(); return true }; return false }
}
class Part(c: Context, private val p: Float, private val hit: Boolean) : View(c) {
    init { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(c, 5)).apply { topMargin = Ui.dp(c, 6) } }
    override fun onDraw(cv: android.graphics.Canvas) { val q = Draw.paint(); val h = height.toFloat(); Draw.groove(cv, 0f, 0f, width.toFloat(), h, h / 2); q.color = if (hit) Themes.hit.second else Themes.plain.second; cv.drawRoundRect(0f, 0f, maxOf(h, width * p.coerceIn(0f, 1f)), h, h / 2, h / 2, q) }
}

class WalkRow(a: StepsActivity, w: Walks.W, date: Boolean, changed: () -> Unit) : LinearLayout(a) {
    init { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8)); minimumHeight = Ui.dp(a, 48)
        addView(Glyph(a, "walk", if (w.hand) Ui.accent else Ui.muted, 24)); addView(grow(vbox(a).apply { setPadding(Ui.dp(a, 12), 0, 0, 0); val d = Engine.day(w.s, java.time.ZoneId.systemDefault()); addView(Ui.label(a, (if (date) Fmt.day(d) + ", " else "") + Fmt.time(w.s), 14.5f)); addView(Ui.label(a, "${Fmt.mins(w.min)}, ${Body.km(w.n.toDouble())}, ${w.n / w.min} steps a minute", 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 3), 0, 0) }) }))
        addView(Ui.label(a, Fmt.n(w.n.toDouble()), 15f, Ui.text, true).apply { setPadding(Ui.dp(a, 8), 0, 0, 0) })
        setOnClickListener { android.app.AlertDialog.Builder(a, dialogs()).setTitle("Walk at ${Fmt.time(w.s)}").setMessage("From ${Fmt.time(w.s)} to ${Fmt.time(w.e)}\n${Fmt.n(w.n.toDouble())} steps\n${Body.km(w.n.toDouble())}\n${Body.kcal(w.n.toDouble())}\n\nRemoving a walk from the list does not change the steps of the day.").setPositiveButton("Close", null).setNegativeButton("Remove") { _, _ -> Walks.remove(a, w.s); changed() }.show() } }
}

class WalksPage(private val a: StepsActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); private val now = Ui.card(a); private val list = vbox(a); private var many = 30
    private val time = Ui.bigNum(a, "", 40f).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(-1, -2) }; private val nums = hbox(a); private var going: Boolean? = null
    private val tick = object : Runnable { override fun run() { live(); mainHandler.postDelayed(this, 1000) } }
    init { box.addView(now); box.addView(list) }
    private fun live() {
        val w = Count.walkNow(); if ((w != null) != going) { going = w != null; now.removeAllViews()
            if (w == null) { now.addView(Ui.title(a, "Start a walk")); now.addView(Ui.label(a, "Time, steps, distance and pace of one walk. Walks of 10 minutes or more are also found by themselves.", 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 14)) }); now.addView(hbox(a).apply { addView(grow(Ui.button(a, "Start") { if (!Count.allowed()) a.askPermissions() else { Count.startWalk(); live() } }.apply { textSize = 16f })) }) }
            else { now.addView(Ui.label(a, "Walk since ${Fmt.time(w.optLong("s"))}", 13f, Ui.muted).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(-1, -2) }); now.addView(time.apply { setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 12)) }); now.addView(nums); now.addView(gap(a, 12))
                now.addView(hbox(a).apply { addView(grow(Ui.button(a, "Finish") { Count.flush(); mainHandler.postDelayed({ Count.endWalk(true); live(); draw() }, 350) }.apply { textSize = 16f })); addView(View(a), LinearLayout.LayoutParams(Ui.dp(a, 10), 1)); addView(Ui.button(a, "Drop", false) { android.app.AlertDialog.Builder(a, dialogs()).setTitle("Drop this walk?").setMessage("It is not saved to the list. The steps still count for the day.").setPositiveButton("Drop") { _, _ -> Count.endWalk(false); live() }.setNegativeButton("Go on", null).show() }) }) } }
        if (w != null) { val s = ((System.currentTimeMillis() - w.optLong("s")) / 1000).coerceAtLeast(0); val n = w.optInt("n").toDouble(); time.text = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
            val km = Body.kmOf(n); val pace = if (km > 0.05) (s / km).toInt() else 0; nums.removeAllViews(); nums.addView(stat(a, "Steps", Fmt.n(n))); nums.addView(stat(a, "Distance", Body.km(n))); nums.addView(stat(a, "Pace", if (pace in 1..5999) "%d:%02d /km".format(pace / 60, pace % 60) else "…")) }
    }
    private fun draw() {
        list.removeAllViews(); val all = Walks.all(a)
        if (all.isEmpty()) { list.addView(Ui.card(a).apply { addView(Ui.title(a, "No walks yet")); addView(Ui.label(a, "Your walks come here with their time, distance and speed.", 13f, Ui.muted)) }); return }
        val week = all.filter { !Engine.day(it.s, java.time.ZoneId.systemDefault()).isBefore(LocalDate.now().minusDays(6)) }
        list.addView(Ui.card(a).apply { addView(Ui.title(a, "Last 7 days")); addView(stats(a, "Walks" to "${week.size}", "Time" to Fmt.mins(week.sumOf { it.min }), "Longest" to Fmt.mins(week.maxOfOrNull { it.min } ?: 0))) })
        val c = Ui.card(a); c.addView(Ui.title(a, "All walks")); for (w in all.take(many)) c.addView(WalkRow(a, w, true) { draw() }); if (all.size > many) c.addView(hbox(a).apply { setPadding(0, Ui.dp(a, 8), 0, 0); addView(grow(Ui.button(a, "Show more", false) { many += 60; draw() })) }); list.addView(c)
    }
    override fun start() { going = null; draw(); mainHandler.removeCallbacks(tick); tick.run() }
    override fun stop() { mainHandler.removeCallbacks(tick) }
}

/** Bests, lifetime numbers and round marks. */
class RecordsPage(private val a: StepsActivity, private val root: Root) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); private var allMonths = false
    private fun draw() {
        box.removeAllViews(); val m = Count.days().filterValues { it > 0 }; val total = m.values.sum(); val best = m.maxByOrNull { it.value }
        val weeks = HashMap<LocalDate, Double>(); val months = java.util.TreeMap<String, Double>(); for ((k, v) in m) { val d = try { LocalDate.parse(k) } catch (_: Exception) { continue }; weeks.merge(Week.start(d), v) { p, q -> p + q }; months.merge(k.substring(0, 7), v) { p, q -> p + q } }
        val bw = weeks.maxByOrNull { it.value }; val bm = months.maxByOrNull { it.value }
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Your best"))
            fun row(n: String, s: String, v: Double?, go: (() -> Unit)? = null) = addView(line(a, n, s, Ui.label(a, if (v == null) "None yet" else Fmt.n(v), 17f, if (v == null) Ui.muted else Ui.accent, true), go))
            row("Day", best?.let { Fmt.full(LocalDate.parse(it.key)) } ?: "", best?.value, best?.let { b -> { root.history(0, LocalDate.parse(b.key)) } }); row("Week", bw?.let { "${Fmt.short(it.key)} to ${Fmt.full(it.key.plusDays(6))}" } ?: "", bw?.value, bw?.let { b -> { root.history(1, b.key) } }); row("Month", bm?.let { Fmt.month(LocalDate.parse(it.key + "-01")) } ?: "", bm?.value, bm?.let { b -> { root.history(2, LocalDate.parse(b.key + "-01")) } }) })
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Lifetime")); addView(stats(a, "Steps" to Fmt.n(total), "Distance" to Body.km(total))); addView(stats(a, "Days" to "${m.size}", "Average a day" to Fmt.n(if (m.isEmpty()) 0.0 else total / m.size)))
            m.keys.minOrNull()?.let { addView(Ui.label(a, "Since ${Fmt.full(LocalDate.parse(it))}", 12.5f, Ui.muted).apply { setPadding(Ui.dp(a, 4), Ui.dp(a, 8), 0, 0) }) } })
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Marks")); marks(this, "Steps in one day", best?.value ?: 0.0, listOf(5_000, 10_000, 15_000, 20_000, 30_000)); marks(this, "Lifetime steps", total, listOf(100_000, 500_000, 1_000_000, 2_500_000, 5_000_000, 10_000_000)); marks(this, "Lifetime kilometres", Body.kmOf(total), listOf(50, 100, 500, 1_000, 2_500, 5_000)) })
        if (months.isNotEmpty()) box.addView(Ui.card(a).apply { addView(Ui.title(a, "Distance by month")); val l = months.descendingMap().entries.toList(); for ((k, v) in if (allMonths) l else l.take(6)) addView(hbox(a).apply { setPadding(0, Ui.dp(a, 7), 0, Ui.dp(a, 7)); addView(grow(Ui.label(a, Fmt.month(LocalDate.parse("$k-01")), 14f))); addView(Ui.label(a, Fmt.n(v) + " steps", 12f, Ui.muted).apply { setPadding(0, 0, Ui.dp(a, 12), 0) }); addView(Ui.label(a, Body.km(v), 14f, Ui.text, true)) }); if (l.size > 6 && !allMonths) addView(hbox(a).apply { setPadding(0, Ui.dp(a, 8), 0, 0); addView(grow(Ui.button(a, "All ${l.size} months", false) { allMonths = true; draw() })) }) })
    }
    private fun marks(c: LinearLayout, name: String, have: Double, l: List<Int>) {
        fun s(n: Int) = if (n >= 1_000_000) "${"%.1f".format(n / 1e6).removeSuffix(".0")}M" else if (n >= 10_000 || n >= 1000 && n % 1000 == 0) "${n / 1000}k" else if (n in 1001..9999) "%.1fk".format(n / 1000.0) else "$n"
        c.addView(Ui.label(a, name, 13f, Ui.accent, true).apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8)) }); val next = l.firstOrNull { have < it }
        c.addView(hbox(a).apply { for (n in l) addView(Ui.label(a, s(n), 13f, if (have >= n) Ui.onFill else Ui.muted, true).apply { gravity = Gravity.CENTER; maxLines = 1; background = if (have >= n) Ui.fillBg(a, if (Soft.on) 99 else 14) else Ui.holdBg(a, 99); layoutParams = LinearLayout.LayoutParams(0, Ui.dp(a, 36), 1f).apply { marginEnd = Ui.dp(a, 5) }; contentDescription = "${Fmt.n(n.toDouble())}, ${if (have >= n) "reached" else "not yet"}" }) })
        if (next != null) c.addView(Part(a, (have / next).toFloat(), false).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = Ui.dp(a, 10) }); c.addView(gap(a, 6))
    }
    override fun start() { draw() }
}
