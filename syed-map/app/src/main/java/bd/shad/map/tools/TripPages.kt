package bd.shad.map.tools

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import bd.shad.steps.*
import com.shad.syed.core.*
import java.time.LocalDate

/** The window of the newer tools. Which one it shows comes with the intent ("tool"); each is a page of its own. */
class ToolActivity : ToolHost() {
    companion object {
        /** id, name, icon, group (0 trips, 1 time on the road, 2 country and weather). "speed" and "weather" are windows of their own. */
        val LIST = listOf(listOf("speed", "Speed meter", "gauge", "0"), listOf("replay", "Trip replay", "replay", "0"), listOf("fastest", "Fastest trips", "cup", "0"), listOf("costs", "Trip costs", "taka", "0"),
            listOf("usual", "Usual time", "clock", "1"), listOf("jam", "Jam memory", "jam", "1"), listOf("hours", "Travel hours", "sand", "1"), listOf("year", "Travel year", "year", "1"),
            listOf("districts", "64 districts", "bd", "2"), listOf("distances", "Distances", "table", "2"), listOf("weather", "Weather", "sun", "2"), listOf("rain", "Rain and storm", "storm", "2"))
        fun open(c: Context, tool: String) = when (tool) { "speed" -> android.content.Intent(c, SpeedActivity::class.java); "weather" -> android.content.Intent(c, WeatherActivity::class.java); else -> android.content.Intent(c, ToolActivity::class.java).putExtra("tool", tool) }
    }
    private val tool get() = intent?.getStringExtra("tool") ?: "replay"
    override val appTitle get() = if (tool == "alarm") "Arrival alarm" else LIST.firstOrNull { it[0] == tool }?.get(1) ?: "Tools"
    override val right get() = if (tool in listOf("replay", "districts", "year")) "share" else null
    override fun rightTap() { page?.let { sharePage(this, it.view, "bd-map-$tool") } }
    override fun home(): Screen = when (tool) { "fastest" -> FastestPage(this); "costs" -> CostsPage(this); "usual" -> UsualPage(this); "jam" -> JamPage(this); "hours" -> HoursPage(this); "year" -> YearPage(this)
        "districts" -> DistrictsPage(this); "distances" -> DistancesPage(this); "rain" -> RainPage(this); "alarm" -> AlarmPage(this); else -> ReplayPage(this) }
    override fun leave() { if (isTaskRoot) MainBar.go(this, if (tool == "alarm") MainBar.RIDES else MainBar.TOOLS); finish() }
}

/** A page that reads the trips off the main thread and then draws itself. */
abstract class TripPage(protected val a: ToolHost) : Screen {
    protected val box = vbox(a); override val view: View = scroll(a, box); protected var trips: List<Journey> = emptyList(); private var no = 0; protected val zone get() = Trips.zone
    override fun start() { val n = ++no; if (MiniMap.sync) { trips = Trips.all(a); prepare(); draw() } else bg { val t = Trips.all(a); trips = t; prepare(); ui { if (n == no) draw() } } }
    /** slow work, not on the main thread */
    open fun prepare() {}
    abstract fun draw()
    protected fun clear() { box.removeAllViews(); box.clipChildren = false; box.clipToPadding = false }
    protected val learn = "Learned only from trips you make with the Speed meter or with directions. It knows no live traffic."
}

/** all trips to choose one from */
class TripList(private val a: ToolHost, private val l: List<Journey>, private val pick: (Journey) -> Unit) : Screen { private val box = vbox(a); override val view: View = scroll(a, box)
    init { box.addView(Ui.card(a).apply { l.take(200).forEachIndexed { i, j -> if (i > 0) addView(rule(a)); addView(pair(a, title(j), "${Say.date(j.local(Trips.zone).toLocalDate())}, ${Fmt.time(j.start)}, ${Say.time(j.minutes)}", Say.km(j.dist)) { a.pop(); pick(j) }) } }) } 
    companion object { fun title(j: Journey) = if (j.nameA.isEmpty()) j.mode else if (j.nameA == j.nameB) "Around ${j.nameA}" else "${j.nameA} to ${j.nameB}" } }

/** A trip played again on the map, in the colours of its speed. */
class ReplayPage(a: ToolHost) : TripPage(a) {
    private var j: Journey? = null; private var p: List<Pt> = emptyList(); private val map = MiniMap(a, 334); private var at = 0.0; private var playing = false; private var last = 0L
    private var speed: TextView? = null; private var clock: TextView? = null; private var far: TextView? = null; private var slide: Slide? = null; private var btn: IcoView? = null; private var sums = DoubleArray(0)
    private val tick = object : Runnable { override fun run() { if (!playing) return; val n = SystemClock.uptimeMillis(); val all = p.last().t - p[0].t; at += (n - last) / 1000.0 * all / 32; last = n; if (at >= all) { at = all.toDouble(); play(false) }; live(); if (playing) map.postOnAnimation(this) } }
    override fun prepare() { val l = trips.filter { it.path }; val k = j?.let { o -> l.firstOrNull { it.id == o.id } } ?: l.lastOrNull(); if (k?.id != j?.id || p.isEmpty()) load(k) else j = k }
    private fun load(k: Journey?) { j = k; p = k?.let { Trips.path(a, it.id) } ?: emptyList(); at = if (MiniMap.sync) (p.lastOrNull()?.t ?: 0) * 0.4 else 0.0; var d = 0.0; sums = DoubleArray(p.size) { i -> if (i > 0) d += bd.shad.map.route.distance(p[i - 1].at, p[i].at); d } }
    override fun stop() { play(false) }
    private fun play(on: Boolean) { if (on && p.size > 1) { if (at >= p.last().t - p[0].t) at = 0.0; playing = true; last = SystemClock.uptimeMillis(); map.postOnAnimation(tick) } else playing = false; btn?.set(if (playing) "pause" else "play", Ui.onFill) }
    private fun live() { val t = p[0].t + at; val (q, v) = Paths.at(p, t); map.me = q; map.invalidate(); speed?.text = "%.0f".format(v); clock?.text = Fmt.time(j!!.start + (t * 1000).toLong()); val i = p.indexOfFirst { it.t >= t }.coerceAtLeast(0); far?.text = "${Say.km(sums[i])} of ${Say.km(sums.last())}"; slide?.set((at / maxOf(1, p.last().t - p[0].t)).toFloat()) }
    override fun draw() {
        clear(); val k = j; if (k == null || p.size < 2) { box.addView(empty(a, "replay", "No trip to replay yet", if (trips.isEmpty()) "Start the Speed meter on your next ride, or go with directions on the map. The way is kept on this phone, and you can play it again here." else "Your ${Say.many(trips.size, "trip")} so far kept only the numbers. From this version on the way is kept too, so the next trip can be played again here.")); return }
        val l = AppTheme.look!!; map.lines = MiniMap.coloured(p, l); map.pins = listOf(MiniMap.Pin(p[0].at, 0xFF00754F.toInt()), MiniMap.Pin(p.last().at, 0xFFE02B3C.toInt())); map.words = listOf(MiniMap.Word(p[0].at, k.nameA), MiniMap.Word(p.last().at, k.nameB)); (map.parent as? android.view.ViewGroup)?.removeView(map); map.show(p.map { it.at })
        box.addView(mapCard(a, map).apply { addView(vbox(a).apply { gravity = Gravity.CENTER; background = Ui.glass(a, 18); speed = Ui.label(a, "0", 22f, Ui.text, true).apply { gravity = Gravity.CENTER; fontFeatureSettings = "tnum" }; addView(speed); addView(Ui.label(a, "km/h", 11.5f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 3), 0, 0) }) }, FrameLayout.LayoutParams(Ui.dp(a, 80), Ui.dp(a, 62), Gravity.BOTTOM or Gravity.END).apply { val m = Ui.dp(a, 10); setMargins(m, m, m, m) }) })
        box.addView(Ui.card(a).apply { clipChildren = false; val more = trips.count { it.path } > 1
            addView(hbox(a).apply { addView(grow(Ui.label(a, TripList.title(k), 16f, Ui.text, true))); addView(Ui.label(a, Say.date(k.local(zone).toLocalDate()), 12f, Ui.muted)); if (more) addView(IcoView(a, "down", Ui.muted, 26, 5.5f)); if (more) setOnClickListener { play(false); a.open("Choose a trip", TripList(a, trips.filter { it.path }.reversed()) { n -> load(n); draw() }) } })
            addView(hbox(a).apply { setPadding(0, Ui.dp(a, 14), 0, 0); clipChildren = false
                addView(FrameLayout(a).apply { background = Ui.fillBg(a, 99); btn = IcoView(a, "play", Ui.onFill, 42, 7.5f); addView(btn, FrameLayout.LayoutParams(-1, -1)); contentDescription = "Play"; setOnClickListener { play(!playing) }; Ui.pressable(this) }, LinearLayout.LayoutParams(Ui.dp(a, 42), Ui.dp(a, 42)))
                addView(vbox(a).apply { clipChildren = false; layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = Ui.dp(a, 14) }; slide = Slide(a) { v -> play(false); at = v * (p.last().t - p[0].t).toDouble(); live() }; addView(slide)
                    addView(hbox(a).apply { setPadding(0, Ui.dp(a, 4), 0, 0); clock = Ui.label(a, "", 12.5f, Ui.text, true); addView(clock); far = Ui.label(a, "", 12f, Ui.muted).apply { gravity = Gravity.CENTER }; addView(grow(far!!)); addView(Ui.label(a, Fmt.time(k.end), 12.5f, Ui.text, true)) }) }) }) })
        box.addView(Ui.card(a).apply { addView(facts(a, Say.km(k.dist) to "Distance", Say.time(k.minutes) to "Time", "%.0f km/h".format(k.top) to "Top speed")); addView(rule(a, 13))
            addView(if (k.cost > 0) pair(a, k.costs.entries.joinToString(", ") { (c, v) -> "${TripMath.COSTS.first { it.first == c }.second} Tk $v" }, "Touch to change it", Say.tk(k.cost), Ui.accent) { askCost(a, k) { start() } } else pair(a, "What did it cost?", "Fare, fuel, toll, food", "Add", Ui.accent) { askCost(a, k) { start() } }) })
        box.addView(flow(a).apply { setPadding(Ui.dp(a, 6), 0, 0, 0); addView(dotted(a, l.hot, "Slow, under 25")); addView(dotted(a, l.gold, "25 to 50")); addView(dotted(a, l.ok, "Over 50 km/h")) }); live()
    }
    /** the groove with the knob */
    private class Slide(c: Context, private val go: (Float) -> Unit) : View(c) { private var v = 0f; private val d = resources.displayMetrics.density
        init { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(c, 30)); contentDescription = "Time of the trip" }
        fun set(x: Float) { v = x.coerceIn(0f, 1f); invalidate() }
        override fun onDraw(c: Canvas) { val l = AppTheme.look ?: return; val y = height / 2f; val r = 11 * d; Soft.well(c, RectF(0f, y - 4 * d, width.toFloat(), y + 4 * d), 4 * d, 1.4f * d, l); val x = r + (width - 2 * r) * v; val p = Draw.paint(); p.color = l.fill1; c.drawRoundRect(0f, y - 4 * d, x, y + 4 * d, 4 * d, 4 * d, p); Soft.up(c, RectF(x - r, y - r, x + r, y + r), r, 2.6f * d, l) }
        @android.annotation.SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true); if (e.actionMasked != MotionEvent.ACTION_CANCEL) { val r = 11 * d; set((e.x - r) / (width - 2 * r)); go(v) }; return true } }
}

/** The best time on each way, and the records of every kind of ride. */
class FastestPage(a: ToolHost) : TripPage(a) {
    override fun draw() { clear(); val l = AppTheme.look!!
        if (trips.isEmpty()) { box.addView(empty(a, "cup", "No trips yet", "Your best time on each way comes here, and your records by bus, train, bike or on foot.")); return }
        val w = TripMath.ways(trips).filter { it.trips.size > 1 }
        if (w.isEmpty()) box.addView(Ui.card(a).apply { addView(head(a, "cup", l.red, "Best time on a way")); addView(small(a, "Make the same way twice with the Speed meter or with directions, and the quicker trip shows here.")) })
        for (y in w.take(12)) { val b = y.best; box.addView(Ui.card(a).apply { addView(Ui.label(a, y.name, 13.5f, Ui.muted, true)); addView(big(a, Say.time(b.minutes))); addView(Ui.label(a, "${Say.date(b.local(zone).toLocalDate())}, left at ${Fmt.time(b.start)}, by ${b.mode.lowercase()}", 13f, Ui.accent, true)); addView(rule(a, 13)); addView(facts(a, "${y.trips.size}" to "Trips", Say.time(y.usual) to "Usually", Say.time(y.worst.minutes) to "Slowest")) }) }
        for ((m, t) in trips.groupBy { it.mode.ifEmpty { "Other" } }.entries.sortedByDescending { it.value.size }) box.addView(Ui.card(a).apply { addView(head(a, if (m == "Train") "train" else if (m == "Walk") "walk" else if (m == "Bus") "bus" else "gauge", l.red, m, Say.many(t.size, "trip")))
            t.maxByOrNull { it.top }?.let { addView(pair(a, "Top speed", Say.date(it.local(zone).toLocalDate()), "%.0f km/h".format(it.top))) }
            t.filter { it.dist >= 2000 }.maxByOrNull { it.avg }?.let { addView(rule(a)); addView(pair(a, "Best average", "${Say.date(it.local(zone).toLocalDate())}, over ${Say.km(it.dist)}", "%.0f km/h".format(it.avg))) }
            t.maxByOrNull { it.dist }?.let { addView(rule(a)); addView(pair(a, "Longest", "${Say.date(it.local(zone).toLocalDate())}, ${Say.time(it.minutes)}", Say.km(it.dist))) } })
    }
}

/** What the trips of a month cost. */
class CostsPage(a: ToolHost) : TripPage(a) {
    private var month = LocalDate.now().withDayOfMonth(1); private var all = false
    override fun draw() { clear(); val l = AppTheme.look!!; val now = LocalDate.now().withDayOfMonth(1)
        if (trips.isEmpty()) { box.addView(empty(a, "taka", "No trips yet", "Write down fare, fuel, toll and food when a trip ends. Here you see what a month on the road costs.")); return }
        val first = trips.first().local(zone).toLocalDate().withDayOfMonth(1); val t = TripMath.between(trips, month, month.plusMonths(1).minusDays(1), zone); val s = TripMath.sum(t); val was = TripMath.sum(TripMath.between(trips, month.minusMonths(1), month.minusDays(1), zone))
        box.addView(stepper(a, Say.month(month), month > first, month < now) { month = month.plusMonths(it.toLong()); all = false; draw() })
        box.addView(Ui.card(a).apply { addView(Ui.label(a, "Spent on the road", 13.5f, Ui.muted, true)); addView(big(a, Say.tk(s.cost), 28f)); addView(small(a, "${Say.many(s.trips, "trip")}, ${Say.km(s.dist)}" + if (was.cost > 0) ". ${Say.month(month.minusMonths(1))}: ${Say.tk(was.cost)}" else ""))
            if (s.cost > 0) { addView(gap(a, 10)); val cols = listOf(l.red, l.gold, l.blue, l.green, l.muted); TripMath.COSTS.forEachIndexed { i, (k, n) -> val v = t.sumOf { it.costs[k] ?: 0 }; if (v > 0) addView(share(a, n, Say.tk(v), v.toDouble() / s.cost, cols[i])) } } })
        box.addView(Ui.card(a).apply { addView(head(a, "taka", l.red, "Trips of the month", if (t.isEmpty()) "" else "Touch to write a cost")); if (t.isEmpty()) addView(small(a, "No trip in this month.")) else { val o = t.reversed(); val n = if (all) o.size else minOf(o.size, 8)
            o.take(n).forEachIndexed { i, j -> if (i > 0) addView(rule(a)); addView(pair(a, TripList.title(j), "${Say.date(j.local(zone).toLocalDate())}, ${Say.km(j.dist)}", if (j.cost > 0) Say.tk(j.cost) else "Add", if (j.cost > 0) Ui.text else Ui.accent) { askCost(a, j) { start() } }) }
            if (o.size > n) { addView(rule(a)); addView(pair(a, "Show all ${o.size}", "", "", Ui.accent) { all = true; draw() }) } } })
        val year = TripMath.between(trips, LocalDate.of(month.year, 1, 1), LocalDate.of(month.year, 12, 31), zone); val y = TripMath.sum(year); if (y.cost > 0) { val m = (1..12).map { k -> year.filter { it.local(zone).monthValue == k }.sumOf { it.cost }.toDouble() }
            box.addView(Ui.card(a).apply { addView(head(a, "bars", l.gold, "${month.year}", Say.tk(y.cost))); addView(NumBars(a, m.map { if (it > 0) it else null }, "JFMAMJJASOND".map { "$it" }, 130, { Draw.k(it) }) { v -> if (v >= m.max()) l.fill1 else l.c3 }) }) }
    }
}
