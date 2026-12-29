package bd.shad.steps

import android.graphics.Canvas
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import bd.shad.map.tools.Move
import com.shad.syed.core.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** a line across a card */
fun rule(a: android.content.Context, over: Int = 0): View = View(a).apply { setBackgroundColor(Ui.stroke); layoutParams = LinearLayout.LayoutParams(-1, maxOf(1, Ui.dp(a, 1))).apply { topMargin = Ui.dp(a, over); bottomMargin = Ui.dp(a, over) } }
/** the title of a card: icon, words, and something small at the right end */
fun head(a: android.content.Context, icon: String, col: Int, title: String, end: String = ""): LinearLayout = hbox(a).apply { setPadding(0, 0, 0, Ui.dp(a, 8)); addView(IcoView(a, icon, col, 20, 8.4f)); addView(grow(Ui.label(a, title, 15f, Ui.text, true).apply { setPadding(Ui.dp(a, 9), 0, Ui.dp(a, 8), 0) })); if (end.isNotEmpty()) addView(Ui.label(a, end, 12f, Ui.muted)) }
/** two lines at the left, a number at the right */
fun pair(a: android.content.Context, top: String, below: String, value: String, col: Int = Ui.text, click: (() -> Unit)? = null): LinearLayout = hbox(a).apply { minimumHeight = Ui.dp(a, 50); setPadding(0, Ui.dp(a, 7), 0, Ui.dp(a, 7))
    addView(grow(vbox(a).apply { addView(Ui.label(a, top, 14f, Ui.text, true)); if (below.isNotEmpty()) addView(Ui.label(a, below, 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 4), Ui.dp(a, 8), 0); setLineSpacing(0f, 1.1f) }) })); addView(Ui.label(a, value, 15.5f, col, true)); if (click != null) { setOnClickListener { click() }; Ui.pressable(this) } }
/** a card that is one line and opens, or goes somewhere */
fun opener(a: android.content.Context, icon: String, col: Int, title: String, end: String, sign: String, click: () -> Unit): LinearLayout = hbox(a).apply { minimumHeight = Ui.dp(a, 24); contentDescription = title
    addView(IcoView(a, icon, col, 20, 8.4f)); addView(grow(Ui.label(a, title, 15f, Ui.text, true).apply { setPadding(Ui.dp(a, 10), 0, Ui.dp(a, 8), 0) })); if (end.isNotEmpty()) addView(Ui.label(a, end, 12.5f, Ui.muted).apply { setPadding(0, 0, Ui.dp(a, 10), 0) }); addView(IcoView(a, sign, Ui.muted, 14, 5.5f)); setOnClickListener { click() } }

/** One day: date, steps, distance, energy and active minutes, and the bars of its 24 hours. Used for today and for a day touched in the history. */
class DayCard(private val a: StepsActivity, private val changed: () -> Unit) : LinearLayout(a) {
    private var big: TextView? = null; private var far: TextView? = null; private var energy: TextView? = null; private var shown = 0.0
    init { orientation = VERTICAL; background = Ui.cardBg(a); val p = Ui.dp(a, 18); setPadding(p, Ui.dp(a, 16), p, Ui.dp(a, 14)); layoutParams = LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 14) }; clipToPadding = false; clipChildren = false }
    private fun fact(box: LinearLayout, icon: String, col: Int, n: String, v: String): TextView { val t = Ui.label(a, v, 12.5f, Ui.text, true)
        box.addView(hbox(a).apply { setPadding(0, 0, 0, Ui.dp(a, 7)); addView(IcoView(a, icon, col, 14, 6f, 1.5f)); addView(Ui.label(a, n, 12.5f, Ui.muted).apply { setPadding(Ui.dp(a, 7), 0, Ui.dp(a, 14), 0); layoutParams = LayoutParams(0, -2, 1f) }); addView(t) }); return t }
    /** only the numbers that a new step changes */
    fun live(n: Double) { shown = n; big?.text = Fmt.n(n); far?.text = Body.km(n); energy?.text = Body.kcal(n) }
    fun set(d: LocalDate, note: String, walks: Boolean) {
        removeAllViews(); val x = Count.day(d); val s = Count.of(d); shown = s; val l = AppTheme.look!!; val now = d == LocalDate.now(); val sum = x.hours.sum(); val kept = sum >= 1 || s < 1
        addView(hbox(a).apply { gravity = Gravity.TOP; clipChildren = false
            addView(grow(vbox(a).apply {
                addView(Ui.label(a, if (now) "Today, " + d.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.ENGLISH)) else Fmt.day(d), 13.5f, Ui.muted, true))
                addView(hbox(a).apply { gravity = Gravity.BOTTOM; setPadding(0, Ui.dp(a, 9), 0, Ui.dp(a, 5)); addView(Ui.label(a, Fmt.n(s), if (s >= 99_999.5) 28f else 35f, Ui.text, true).apply { letterSpacing = -0.03f; maxLines = 1; big = this }); addView(Ui.label(a, "steps", 14.5f, Ui.muted).apply { setPadding(Ui.dp(a, 7), 0, 0, Ui.dp(a, 4)); maxLines = 1 }) })
                addView(Ui.label(a, Body.km(s), 14.5f, Ui.accent, true).also { far = it }) }))
            addView(vbox(a).apply { layoutParams = LayoutParams(Ui.dp(a, (134 * resources.configuration.fontScale.coerceIn(1f, 1.2f)).toInt()), -2)
                energy = fact(this, "flame", l.red, "Energy", Body.kcal(s)); fact(this, "clock", l.gold, "Active", if (kept) Fmt.mins(x.active) else "Not kept"); fact(this, "bolt", l.green, "Brisk", if (kept) Fmt.mins(x.brisk) else "Not kept") }) })
        if (note.isNotEmpty()) addView(Ui.label(a, note, 12f, Ui.muted).apply { gravity = Gravity.END; layoutParams = LayoutParams(-1, -2).apply { topMargin = Ui.dp(a, 1) } })
        if (sum < 1) { addView(Ui.label(a, if (now) "The hours fill in as you walk." else if (s < 1) "No steps on this day." else "Only the total of this day was kept, not its hours.", 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 14), 0, 0) }) }
        else { val best = x.hours.indices.maxByOrNull { x.hours[it] } ?: 0; val h = LocalTime.now().hour
            val name = Ui.label(a, "Most from ${Draw.hour(best)} to ${Draw.hour((best + 1) % 24)}", 12f, Ui.muted); val num = Ui.label(a, Fmt.n(x.hours[best]), 12.5f, Ui.text, true)
            addView(Bars(a, 96).apply { few = true; thin = true; (layoutParams as LayoutParams).topMargin = Ui.dp(a, 10)
                set(x.hours.mapIndexed { i, v -> Bars.B(v, if (i % 3 == 0) "${(i + 11) % 12 + 1}${if (i < 12) "a" else "p"}" else "", i == best, now && i == h, now && i > h) })
                onPick = { i -> name.text = "${Draw.hour(i)} to ${Draw.hour((i + 1) % 24)}, ${Body.km(x.hours[i])}"; num.text = Fmt.n(x.hours[i]) } })
            addView(hbox(a).apply { setPadding(0, Ui.dp(a, 8), 0, 0); addView(grow(name)); addView(num) })
            val miss = s - sum; if (miss > maxOf(50.0, s * 0.05)) addView(Ui.label(a, "${Fmt.n(miss)} steps of this day have no hour.", 11.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 6), 0, 0) }) }
        if (walks) { val w = Walks.all(a).filter { Engine.day(it.s, ZoneId.systemDefault()) == d }.sortedBy { it.s }; if (w.isNotEmpty()) { addView(rule(a, 11)); addView(head(a, "walk", l.green, if (w.size == 1) "1 walk" else "${w.size} walks", Fmt.mins(w.sumOf { it.min }))); for (q in w) addView(walkRow(a, q, false, changed)) } }
    }
}

/** One walk; a touch shows all of it. */
fun walkRow(a: StepsActivity, w: Walks.W, date: Boolean, changed: () -> Unit): View { val n = w.n.toDouble(); val km = Body.kmOf(n); val pace = if (km > 0.05) (w.min * 60 / km).toInt() else 0; val d = Engine.day(w.s, ZoneId.systemDefault())
    return pair(a, (if (date) (if (d.isAfter(LocalDate.now().minusDays(2))) Fmt.day(d) else d.format(java.time.format.DateTimeFormatter.ofPattern(if (d.year == LocalDate.now().year) "EEE, d MMM" else "d MMM yyyy", java.util.Locale.ENGLISH))) + ", " else "") + Fmt.time(w.s),
        "${Fmt.mins(w.min)}, ${Body.km(n)}" + if (pace in 1..5999) ", %d:%02d a km".format(pace / 60, pace % 60) else "", Fmt.n(n)) {
        android.app.AlertDialog.Builder(a, dialogs()).setTitle("Walk at ${Fmt.time(w.s)}").setMessage("From ${Fmt.time(w.s)} to ${Fmt.time(w.e)}\n${Fmt.n(n)} steps\n${Body.km(n)}\n${Body.kcal(n)}\n\nRemoving a walk from the list does not change the steps of the day.").setPositiveButton("Close", null).setNegativeButton("Remove") { _, _ -> Walks.remove(a, w.s); changed() }.show() } }

/** Starts a walk, and shows the one that goes on. */
class WalkCard(private val a: StepsActivity, private val ended: () -> Unit) {
    val view = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; background = Ui.cardBg(a); val p = Ui.dp(a, 14); setPadding(p, p, p, p); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 14) }; clipToPadding = false; clipChildren = false }
    private var going: Boolean? = null; private var on = false; private var time: TextView? = null; private val nums = hbox(a)
    private val tick = object : Runnable { override fun run() { if (!on) return; live(); if (Count.walkNow() != null) mainHandler.postDelayed(this, 1000) } }
    fun start() { on = true; going = null; mainHandler.removeCallbacks(tick); tick.run() }
    fun stop() { on = false; mainHandler.removeCallbacks(tick) }
    private fun idle() { val l = Walks.all(a).firstOrNull(); view.addView(hbox(a).apply { clipChildren = false
        addView(android.widget.FrameLayout(a).apply { background = Ui.holdBg(a, 99); addView(IcoView(a, "walk", Ui.accent, 40, 10.5f, 2.1f), android.widget.FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40)))
        addView(grow(vbox(a).apply { setPadding(Ui.dp(a, 13), 0, Ui.dp(a, 8), 0); addView(Ui.label(a, "Walk", 15.5f, Ui.text, true)); addView(Ui.label(a, l?.let { "Last: ${Fmt.time(it.s)}, ${Fmt.mins(it.min)}, ${Body.km(it.n.toDouble())}" } ?: "Time, distance and pace of one walk", 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 4), 0, 0) }) }))
        addView(Ui.button(a, "Start") { if (!Count.allowed()) a.askPermissions() else { Count.startWalk(); start() } }.apply { textSize = 14.5f; layoutParams = LinearLayout.LayoutParams(-2, -2); minWidth = Ui.dp(a, 83) }) }) }
    private fun busy(from: Long) { view.addView(Ui.label(a, "Walk since ${Fmt.time(from)}", 13f, Ui.muted).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(-1, -2) }); time = Ui.label(a, "", 38f, Ui.text, true).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 10)); layoutParams = LinearLayout.LayoutParams(-1, -2); fontFeatureSettings = "tnum" }; view.addView(time); view.addView(nums.apply { (parent as? ViewGroup)?.removeView(this) }); view.addView(gap(a, 12))
        view.addView(hbox(a).apply { clipChildren = false; addView(grow(Ui.button(a, "Finish") { Count.flush(); mainHandler.postDelayed({ Count.endWalk(true); start(); ended() }, 350) })); addView(View(a), LinearLayout.LayoutParams(Ui.dp(a, 12), 1))
            addView(Ui.button(a, "Drop", false) { android.app.AlertDialog.Builder(a, dialogs()).setTitle("Drop this walk?").setMessage("It is not saved to the list. The steps still count for the day.").setPositiveButton("Drop") { _, _ -> Count.endWalk(false); start() }.setNegativeButton("Go on", null).show() }.apply { layoutParams = LinearLayout.LayoutParams(-2, -2) }) }) }
    private fun live() { val w = Count.walkNow(); if ((w != null) != going) { going = w != null; view.removeAllViews(); if (w == null) idle() else busy(w.optLong("s")) }
        if (w != null) { val s = ((System.currentTimeMillis() - w.optLong("s")) / 1000).coerceAtLeast(0); val n = w.optInt("n").toDouble(); time?.text = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
            val km = Body.kmOf(n); val pace = if (km > 0.05) (s / km).toInt() else 0; nums.removeAllViews(); nums.addView(stat(a, "Steps", Fmt.n(n))); nums.addView(stat(a, "Distance", Body.km(n))); nums.addView(stat(a, "Pace", if (pace in 1..5999) "%d:%02d /km".format(pace / 60, pace % 60) else "…")) } }
}

/** Everything about steps, on one page: today, a walk, the history with its bars or calendar, totals, bests, walks and marks. */
class StepsPage(private val a: StepsActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box)
    private val top = vbox(a); private val today = DayCard(a) { draw() }; private val walk = WalkCard(a) { draw() }; private val hist = vbox(a); private val detail = vbox(a); private val rest = vbox(a)
    private var day = LocalDate.now(); private var built = 0L; private var period = 0; private var offset = 0; private var calendar = Api.sp.getBoolean("st_cal", false); private var chosen: LocalDate? = null
    private var byDate = false; private var byMonth = false; private var many = 3
    private class It(val label: String, val full: String, val v: Double, val from: LocalDate, val to: LocalDate, val now: Boolean, val later: Boolean = false)
    private var items: List<It> = emptyList(); private var days: Map<String, Double> = emptyMap(); private var first = LocalDate.now()
    init { for (v in listOf(top, today, walk.view, hist, detail, rest)) box.addView(v); for (v in listOf(box, top, hist, detail, rest)) { v.clipChildren = false; v.clipToPadding = false } }

    /** new steps while the page is open: the numbers of today at once, the rest once a minute */
    private val live: () -> Unit = { if (LocalDate.now() != day) start() else if (System.currentTimeMillis() - built > 60_000) draw() else today.live(Count.today()) }
    override fun start() { val t = LocalDate.now(); if (t != day) { day = t; if (offset == 0) chosen = null }; cards(); walk.start(); draw(); Count.watchers += live }
    override fun stop() { Count.watchers -= live; walk.stop() }
    /** back to the first view of the history, then out */
    override fun onBack(): Boolean { if (period != 0 || offset != 0 || chosen != null) { period = 0; offset = 0; chosen = null; draw(); return true }; return false }

    private fun v(d: LocalDate) = days[d.toString()] ?: 0.0
    private fun sum(f: LocalDate, t: LocalDate): Double { val x = f.toString(); val y = t.toString(); return days.entries.sumOf { if (it.key in x..y) it.value else 0.0 } }
    private fun month(f: LocalDate, year: Boolean): It { val e = f.plusDays(f.lengthOfMonth() - 1L); return It(if (year) Fmt.mon(f) + " " + (f.year % 100) else Fmt.mon(f), Fmt.month(f), sum(f, e), f, e, f.month == day.month && f.year == day.year) }
    /** the history shows this day, week or month */
    private fun show(p: Int, d: LocalDate) { period = p; chosen = d; offset = when (p) { 0 -> ChronoUnit.MONTHS.between(day.withDayOfMonth(1), d.withDayOfMonth(1)).toInt(); 1 -> -(ChronoUnit.WEEKS.between(Week.start(d), Week.start(day)) / 12).toInt(); 2 -> d.year - day.year; else -> 0 }.coerceAtMost(0); draw(); view.post { (view as ScrollView).smoothScrollTo(0, hist.top - Ui.dp(a, 6)) } }

    private fun draw() {
        built = System.currentTimeMillis(); days = Count.days().filterKeys { it.length == 10 }; first = days.filterValues { it > 0 }.keys.minOrNull()?.let { try { LocalDate.parse(it) } catch (_: Exception) { null } } ?: day
        today.set(day, usual(Count.today()), false); history(); rest()
    }

    // ───────── the history ─────────
    private fun history() {
        val l = ArrayList<It>(); var title = ""; var before = -1.0; var beforeName = ""
        when (period) {
            0 -> { val f = day.withDayOfMonth(1).plusMonths(offset.toLong()); title = Fmt.month(f); for (i in 0 until f.lengthOfMonth()) { val d = f.plusDays(i.toLong()); l += It(if (i % 4 == 0) "${i + 1}" else "", Fmt.day(d), v(d), d, d, d == day, d.isAfter(day)) }
                val n = l.count { !it.later }; val p = f.minusMonths(1); before = sum(p, p.plusDays(minOf(n, p.lengthOfMonth()) - 1L)); beforeName = if (offset == 0) "the same days of ${Fmt.mon(p)}" else Fmt.mon(p) }
            1 -> { val end = Week.start(day).plusWeeks(offset * 12L); var w = end.minusWeeks(11); title = "${Fmt.short(w)} to ${Fmt.full(end.plusDays(6))}"; while (!w.isAfter(end)) { l += It(Fmt.short(w), "${Fmt.short(w)} to ${Fmt.full(w.plusDays(6))}", sum(w, w.plusDays(6)), w, w.plusDays(6), w == Week.start(day)); w = w.plusWeeks(1) } }
            2 -> { val y = day.year + offset; title = "$y"; for (m in 1..12) { val f = LocalDate.of(y, m, 1); val x = month(f, false); l += It(x.label, x.full, x.v, x.from, x.to, x.now, f.isAfter(day)) } }
            3 -> { title = "Every year"; for (y in first.year..day.year) { val f = LocalDate.of(y, 1, 1); val e = LocalDate.of(y, 12, 31); l += It("$y", "$y", sum(f, e), f, e, y == day.year) } }
            else -> { title = "All time"; var f = maxOf(first.withDayOfMonth(1), day.withDayOfMonth(1).minusMonths(119)); while (!f.isAfter(day)) { l += month(f, true); f = f.plusMonths(1) } }
        }
        items = l; val most = l.maxOfOrNull { it.v } ?: 0.0; val total = l.sumOf { it.v }; hist.removeAllViews()
        val c = Ui.card(a); c.clipToPadding = false; c.clipChildren = false; val q = Ui.dp(a, 14); c.setPadding(q, q, q, q); hist.addView(c); val nav = period < 3
        c.addView(Pick4(a, listOf("Days", "Weeks", "Months", "Years", "All"), period) { period = it; offset = 0; chosen = null; draw() }.apply { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(a, 44)) })
        c.addView(hbox(a).apply { clipChildren = false; setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 10)); if (nav) addView(step(a, true, "Before") { offset--; chosen = null; draw() })
            addView(grow(vbox(a).apply { gravity = Gravity.CENTER_HORIZONTAL; addView(one(Ui.label(a, title, 17f, Ui.text, true), 17f).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(a, (24 * resources.configuration.fontScale.coerceIn(1f, 1.4f)).toInt())) }); addView(Ui.label(a, "${Fmt.n(total)} steps, ${Body.km(total)}", 12.5f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 3), 0, 0) }) }))
            if (nav) addView(step(a, offset < 0, "Next") { offset++; chosen = null; draw() }) })
        if (period == 0) c.addView(IconSeg(a, listOf("bars" to "Bars", "cal" to "Calendar"), if (calendar) 1 else 0) { calendar = it == 1; Api.sp.edit().putBoolean("st_cal", calendar).apply(); draw() })
        val sel = if (chosen == null) -1 else l.indexOfFirst { !chosen!!.isBefore(it.from) && !chosen!!.isAfter(it.to) }
        if (period == 0 && calendar) c.addView(MonthView(a).apply { set(l[0].from, days, l.getOrNull(sel)?.from); onDay = { d -> pick(l.indexOfFirst { it.from == d }); view.post { reach() } } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(a, 14); leftMargin = -Ui.dp(a, 6); rightMargin = -Ui.dp(a, 6) })
        else c.addView(Bars(a, 210).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = Ui.dp(a, 14); numbers = l.size <= 13; few = period == 0; set(l.map { Bars.B(it.v, it.label, it.v >= most, it.now, it.later) }, sel); onPick = { i -> pick(i) } })
        if (period < 3) { val e = minOf(l.last().to, day).toString(); val n = days.count { it.key in l[0].from.toString()..e && it.value > 0 }; if (n > 0) { var s = "Average ${Fmt.n(total / n)} a day"; if (before >= 100 && total >= 1) { val d = (total / before - 1) * 100; s += if (kotlin.math.abs(d) < 1.5) ", the same as $beforeName" else ", %.0f%% %s than %s".format(kotlin.math.abs(d), if (d > 0) "more" else "less", beforeName) }; c.addView(Ui.label(a, s, 12f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 10), 0, 0); layoutParams = LinearLayout.LayoutParams(-1, -2) }) } }
        detail.removeAllViews(); if (sel >= 0) pick(sel)
    }
    /** a day was touched: pull the page up only as far as its card needs to be seen */
    private fun reach() { val s = view as ScrollView; val end = detail.top + minOf(detail.height, Ui.dp(a, 250)); val low = s.scrollY + s.height - s.paddingBottom; if (end > low) s.smoothScrollBy(0, end - low) }
    /** shows everything about one bar or day, below the history */
    private fun pick(i: Int) {
        val it = items.getOrNull(i) ?: return; if (it.later) return; chosen = it.from; detail.removeAllViews()
        if (period == 0) { detail.addView(DayCard(a) { pick(i) }.apply { set(it.from, "", true) }); shareWord(); return }
        val e = minOf(it.to, day); val inside = days.filter { q -> q.key in it.from.toString()..e.toString() && q.value > 0 }; val best = inside.maxByOrNull { q -> q.value }
        val c = Ui.card(a); detail.addView(c); c.addView(Ui.label(a, it.full, 13.5f, Ui.muted, true))
        c.addView(hbox(a).apply { gravity = Gravity.BOTTOM; setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 12)); addView(grow(Ui.label(a, Fmt.n(it.v), 30f, Ui.text, true).apply { letterSpacing = -0.03f; maxLines = 1 })); addView(Ui.label(a, Body.km(it.v), 17f, Ui.accent, true)) })
        c.addView(stats(a, "Energy" to Body.kcal(it.v), "Average a day" to Fmt.n(if (inside.isEmpty()) 0.0 else it.v / inside.size), "Days walked" to "${inside.size}"))
        if (best != null) c.addView(Ui.row(a, "Best day", "${Fmt.full(LocalDate.parse(best.key))}, ${Fmt.n(best.value)}").apply { setPadding(0, Ui.dp(a, 14), 0, 0) })
        val span = ChronoUnit.DAYS.between(it.from, it.to) + 1; val t = Ui.label(a, if (span <= 31) "Day by day" else "Month by month", 13f, Ui.muted).apply { setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 8)) }
        val parts: List<It> = if (span <= 31) (0 until span).map { n -> val d = it.from.plusDays(n); It(if (span <= 7) Fmt.wd(d) else if (n % 4 == 0L) "${d.dayOfMonth}" else "", Fmt.full(d), v(d), d, d, d == day, d.isAfter(day)) } else (1..12).map { m -> month(LocalDate.of(it.from.year, m, 1), false) }
        c.addView(t); c.addView(Bars(a, 140).apply { val most = parts.maxOf { q -> q.v }; numbers = parts.size <= 12; few = parts.size in 13..31; set(parts.map { q -> Bars.B(q.v, q.label, q.v >= most, q.now, q.later) }); onPick = { n -> val q = parts[n]; t.text = "${q.full}: ${Fmt.n(q.v)} steps, ${Body.km(q.v)}"; t.setTextColor(Ui.text) } })
    }

    // ───────── below the history ─────────
    private fun half(title: String, n: Double, bars: List<Bars.B>, left: Boolean, go: () -> Unit) = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; background = Ui.cardBg(a); val p = Ui.dp(a, 15); setPadding(p, p, p, Ui.dp(a, 12)); clipToPadding = false
        layoutParams = LinearLayout.LayoutParams(0, -1, 1f).apply { if (left) rightMargin = Ui.dp(a, 6) else leftMargin = Ui.dp(a, 6) }
        addView(Ui.label(a, title, 13.5f, Ui.muted, true)); addView(one(Ui.label(a, Fmt.n(n), 22f, Ui.text, true), 22f).apply { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(a, 32)); gravity = Gravity.CENTER_VERTICAL }); addView(Ui.label(a, Body.km(n), 12f, Ui.muted))
        addView(Bars(a, 56).apply { few = true; thin = true; (layoutParams as LinearLayout.LayoutParams).topMargin = Ui.dp(a, 10); set(bars) }); setOnClickListener { go() }; Ui.pressable(this) }
    private var share: TextView? = null
    private fun shareDay() = if (period == 0) chosen ?: day else day
    private fun shareWord() { share?.text = Fmt.day(shareDay()).substringBefore(" ${day.year}") }
    private fun rest() {
        rest.removeAllViews(); val l = AppTheme.look!!; val some = days.filterValues { it > 0 }; val total = some.values.sum(); val ws = Week.start(day)
        val wk = (0L..6L).map { ws.plusDays(it) }; val wm = wk.maxOf { v(it) }; val yr = (1..12).map { month(LocalDate.of(day.year, it, 1), false) }; val ym = yr.maxOf { it.v }
        rest.addView(LinearLayout(a).apply { clipChildren = false; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 14) }
            addView(half("This week", wk.sumOf { v(it) }, wk.map { Bars.B(v(it), Fmt.wd(it).take(1), v(it) >= wm, it == day, it.isAfter(day)) }, true) { show(1, ws) })
            addView(half("This year", yr.sumOf { it.v }, yr.map { Bars.B(it.v, it.label.take(1), it.v >= ym, it.now, it.from.isAfter(day)) }, false) { period = 2; offset = 0; chosen = null; draw(); view.post { (view as ScrollView).smoothScrollTo(0, hist.top - Ui.dp(a, 6)) } }) })
        rest.addView(Ui.card(a).apply { addView(hbox(a).apply {
            addView(grow(vbox(a).apply { addView(Ui.label(a, "All time", 13.5f, Ui.muted, true)); addView(one(Ui.label(a, Fmt.n(total), 25f, Ui.text, true), 25f).apply { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(a, 40)); gravity = Gravity.CENTER_VERTICAL }); addView(Ui.label(a, if (some.isEmpty()) "Your first steps come here" else "Since ${Fmt.full(first)}", 12f, Ui.muted)) }))
            addView(vbox(a).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f); for ((k, x) in listOf("Distance" to Body.km(total), "Days walked" to Fmt.n(some.size.toDouble()), "Average a day" to Fmt.n(if (some.isEmpty()) 0.0 else total / some.size))) addView(hbox(a).apply { setPadding(0, Ui.dp(a, 5), 0, Ui.dp(a, 5)); addView(grow(Ui.label(a, k, 12.5f, Ui.muted))); addView(Ui.label(a, x, 12.5f, Ui.text, true)) }) }) }) })
        // bests
        val weeks = HashMap<LocalDate, Double>(); val months = java.util.TreeMap<String, Double>(); for ((k, x) in some) { val d = try { LocalDate.parse(k) } catch (_: Exception) { continue }; weeks.merge(Week.start(d), x) { p, q -> p + q }; months.merge(k.substring(0, 7), x) { p, q -> p + q } }
        val bd = some.maxByOrNull { it.value }; val bw = weeks.maxByOrNull { it.value }; val bm = months.maxByOrNull { it.value }
        if (bd != null && bw != null && bm != null) rest.addView(Ui.card(a).apply { setPadding(paddingLeft, paddingTop, paddingRight, Ui.dp(a, 10)); addView(head(a, "cup", l.gold, "Your best")); val d = LocalDate.parse(bd.key); val m = LocalDate.parse(bm.key + "-01")
            addView(pair(a, "Day", d.format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM yyyy", java.util.Locale.ENGLISH)), Fmt.n(bd.value), Ui.accent) { show(0, d) }); addView(rule(a)); addView(pair(a, "Week", "${Fmt.short(bw.key)} to ${Fmt.full(bw.key.plusDays(6))}", Fmt.n(bw.value), Ui.accent) { show(1, bw.key) }); addView(rule(a)); addView(pair(a, "Month", Fmt.month(m), Fmt.n(bm.value), Ui.accent) { show(2, m) }) })
        // walks
        val all = Walks.all(a); val wk7 = all.filter { !Engine.day(it.s, ZoneId.systemDefault()).isBefore(day.minusDays(6)) }
        rest.addView(Ui.card(a).apply { setPadding(paddingLeft, paddingTop, paddingRight, Ui.dp(a, 10)); addView(head(a, "walk", l.green, "Walks", if (wk7.isEmpty()) "" else "${wk7.size} in 7 days, ${Fmt.mins(wk7.sumOf { it.min })}"))
            if (all.isEmpty()) addView(Ui.label(a, "Press Start above for one walk. Walks of 10 minutes or more are also found by themselves.", 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 8)) })
            for ((i, w) in all.take(many).withIndex()) { if (i > 0) addView(rule(a)); addView(walkRow(a, w, true) { draw() }) }
            if (all.size > 3) addView(Ui.label(a, if (all.size > many) (if (many == 3) "All ${all.size} walks" else "Show more") else "Show fewer", 13.5f, Ui.accent, true).apply { gravity = Gravity.CENTER; minHeight = Ui.dp(a, 44); layoutParams = LinearLayout.LayoutParams(-1, -2); setOnClickListener { many = if (all.size > many) many + 60 else 3; rest() } }) })
        rest.addView(Ui.card(a).apply { addView(head(a, "flag", l.blue, "Marks")); marks(this, "Steps in one day", bd?.value ?: 0.0, listOf(5_000, 10_000, 15_000, 20_000, 30_000)) { n, s -> "$n more steps in a day to reach $s" }; addView(gap(a, 14)); marks(this, "All your steps", total, if (total < 1_000_000) listOf(100_000, 250_000, 500_000, 750_000, 1_000_000) else if (total < 5_000_000) listOf(100_000, 500_000, 1_000_000, 2_500_000, 5_000_000) else listOf(1_000_000, 5_000_000, 10_000_000, 25_000_000, 50_000_000)) { n, s -> "$n more to reach $s" } })
        // the long lists stay closed until they are wanted
        val rows = items.filter { it.v > 0 }.reversed(); val unit = listOf("day", "week", "month", "year", "month")[period]
        rest.addView(Ui.card(a).apply { addView(opener(a, "cal", l.gold, "By date", "${rows.size} $unit" + if (rows.size == 1) "" else "s", if (byDate) "up" else "down") { byDate = !byDate; rest() })
            if (byDate && rows.isNotEmpty()) { val mx = rows.maxOf { it.v }; addView(gap(a, 8)); for (r in rows) addView(hbox(a).apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8)); minimumHeight = Ui.dp(a, 48)
                addView(grow(vbox(a).apply { addView(Ui.label(a, if (period == 0) Fmt.day(r.from) else r.full, 14f)); addView(Part(a, (r.v / mx).toFloat(), r.v >= mx)) })); addView(vbox(a).apply { gravity = Gravity.END; setPadding(Ui.dp(a, 14), 0, 0, 0); addView(Ui.label(a, Fmt.n(r.v), 15f, if (r.v >= mx) Ui.accent else Ui.text, true)); addView(Ui.label(a, Body.km(r.v), 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 2), 0, 0) }) })
                setOnClickListener { show(if (period == 4) 2 else period, r.from) } }) } })
        val ml = months.descendingMap().entries.toList()
        rest.addView(Ui.card(a).apply { addView(opener(a, "bars", l.green, "Distance by month", "${ml.size} month" + if (ml.size == 1) "" else "s", if (byMonth) "up" else "down") { byMonth = !byMonth; rest() })
            if (byMonth) { addView(gap(a, 8)); for ((k, x) in ml) addView(hbox(a).apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8)); addView(grow(Ui.label(a, Fmt.month(LocalDate.parse("$k-01")), 14f))); addView(Ui.label(a, Fmt.n(x) + " steps", 12f, Ui.muted).apply { setPadding(0, 0, Ui.dp(a, 12), 0) }); addView(Ui.label(a, Body.km(x), 14f, Ui.text, true)) }) } })
        rest.addView(Ui.card(a).apply { val o = opener(a, "share", l.blue, "Share a day as a picture", " ", "right") { Share.day(a, shareDay()) }; share = o.getChildAt(2) as? TextView; shareWord(); addView(o) })
        rest.addView(Ui.label(a, "Distance and energy are estimates from your step length.", 12f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(Ui.dp(a, 10), Ui.dp(a, 4), Ui.dp(a, 10), 0); layoutParams = LinearLayout.LayoutParams(-1, -2) })
    }
    private fun marks(c: LinearLayout, name: String, have: Double, l: List<Int>, more: (String, String) -> String) {
        fun s(n: Int) = if (n >= 1_000_000) "${"%.1f".format(n / 1e6).removeSuffix(".0")}M" else "${n / 1000}k"
        val next = l.firstOrNull { have < it }
        c.addView(hbox(a).apply { setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 9)); addView(Ui.label(a, name, 12.5f, Ui.muted)); addView(grow(Ui.label(a, next?.let { more(Fmt.n(Math.ceil(it - have)), s(it)) } ?: "All reached", 11.5f, Ui.muted).apply { gravity = Gravity.END; setPadding(Ui.dp(a, 10), 0, 0, 0) })) })
        c.addView(hbox(a).apply { clipChildren = false; for ((i, n) in l.withIndex()) addView(Ui.label(a, s(n), 13f, if (have >= n) Ui.onFill else Ui.muted, true).apply { gravity = Gravity.CENTER; maxLines = 1; background = if (have >= n) Ui.fillBg(a, 99) else Ui.holdBg(a, 99); layoutParams = LinearLayout.LayoutParams(0, Ui.dp(a, 32), 1f).apply { if (i > 0) leftMargin = Ui.dp(a, 7) }; contentDescription = "${Fmt.n(n.toDouble())}, ${if (have >= n) "reached" else "not yet"}" }) })
        if (next != null) c.addView(Part(a, (have / next).toFloat(), false).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = Ui.dp(a, 10) })
    }

    /** today compared with the usual number at this time of the day */
    private fun usual(s: Double): String {
        if (!Count.has()) return ""
        val now = LocalTime.now(); val l = (1L..14L).map { Count.day(day.minusDays(it)).hours }.filter { it.sum() > 0 }; if (l.size < 3) return ""
        val u = l.sumOf { h -> (0 until now.hour).sumOf { h[it] } + h[now.hour] * now.minute / 60.0 } / l.size; if (u < 100 && s < 100) return ""
        val d = s - u; return if (kotlin.math.abs(d) < maxOf(150.0, u * 0.08)) "About your usual number by now" else "${Fmt.n(kotlin.math.abs(d))} ${if (d > 0) "more" else "fewer"} than usual by now"
    }
    /** what has to be allowed first, and the data of the old app */
    private fun cards() {
        top.removeAllViews()
        Move.card(a, Move.STEPS) { cards() }?.let { top.addView(it) }
        fun note(t: String, s: String, vararg b: Pair<String, () -> Unit>) = top.addView(Ui.card(a).apply { addView(Ui.title(a, t)); addView(Ui.label(a, s, 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f) }); if (b.isNotEmpty()) { addView(gap(a, 12)); addView(hbox(a).apply { clipChildren = false; b.forEachIndexed { i, (n, go) -> addView(Ui.button(a, n, i == 0) { go() }) } }) } })
        if (!Count.has()) { note("No step sensor", "This phone has no step sensor, so it cannot count. Steps from a backup still show here."); return }
        if (!Count.allowed()) { note("Allow counting", "Android asks for Physical activity before an app may read the step sensor. Nothing leaves this phone.", "Allow" to { a.askPermissions() }); return }
        if (CountService.wanted() && !Battery.free(a) && !Api.sp.getBoolean(Battery.ASKED, false)) note("Keep today's steps in the notifications", if (Battery.samsung) "The phone's battery saving can stop the counting and take the line away. Press Allow, and the phone leaves this app alone. The step sensor uses very little battery." else "Battery saving can stop the counting and take the line away. Press Allow, and the phone leaves this app alone. The step sensor uses very little battery.",
            "Allow" to { Battery.ask(a) }, "Not now" to { Api.sp.edit().putBoolean(Battery.ASKED, true).apply(); cards() })
        else if (CountService.wanted() && !CountNote.visible(a) && !Api.sp.getBoolean("st_line_no", false)) note("The line with today's steps is hidden", "Notifications of this app are turned off on the phone. Counting works, but the line cannot be shown.", "Turn on" to { CountNote.settings(a) }, "Not now" to { Api.sp.edit().putBoolean("st_line_no", true).apply(); cards() })
    }
}

/** a part of a whole, as a thin line */
class Part(c: android.content.Context, private val p: Float, private val hit: Boolean) : View(c) {
    init { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(c, 6)).apply { topMargin = Ui.dp(c, 6) } }
    override fun onDraw(cv: Canvas) { val q = Draw.paint(); val h = height.toFloat(); Draw.groove(cv, 0f, 0f, width.toFloat(), h, h / 2); if (p <= 0f) return; q.color = if (hit) Themes.hit.second else Themes.plain.second; cv.drawRoundRect(0f, 0f, maxOf(h, width * p.coerceIn(0f, 1f)), h, h / 2, h / 2, q) }
}
