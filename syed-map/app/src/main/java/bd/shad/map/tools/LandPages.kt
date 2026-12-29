package bd.shad.map.tools

import android.graphics.*
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import bd.shad.map.route.LL
import bd.shad.steps.*
import com.shad.syed.core.*
import java.time.LocalDate

/** The country with the districts he has been in. */
class DistrictsPage(private val a: ToolHost) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); private val map = Land(a); private var seen: Map<String, Visits.Visit> = emptyMap(); private var sel: District? = null; private var no = 0
    override fun start() { val n = ++no; if (MiniMap.sync) { Trips.all(a); seen = Visits.all(a); draw() } else bg { Trips.all(a); val s = Visits.all(a); District.all(a); ui { if (n == no) { seen = s; draw() } } } }
    private fun day(v: Visits.Visit) = if (v.day.isEmpty()) "Ticked by you" else "First on ${Fmt.full(LocalDate.parse(v.day))}"
    private fun draw() { box.removeAllViews(); box.clipChildren = false; val all = District.all(a); val on = all.filter { it.name in seen }
        if (sel == null) sel = on.filter { seen[it.name]!!.day.isNotEmpty() }.maxByOrNull { seen[it.name]!!.day }
        (map.parent as? android.view.ViewGroup)?.removeView(map); map.set(on.map { it.no }.toSet(), sel?.no ?: -1); map.pick = { d -> sel = d; draw() }
        box.addView(Ui.card(a).apply { val p = Ui.dp(a, 8); setPadding(p, p, p, p); addView(hbox(a).apply { gravity = Gravity.BOTTOM; setPadding(Ui.dp(a, 10), Ui.dp(a, 8), Ui.dp(a, 10), Ui.dp(a, 8)); addView(Ui.label(a, "${on.size} of 64", 28f, Ui.text, true)); addView(grow(Ui.label(a, "districts visited", 12.5f, Ui.muted).apply { gravity = Gravity.END; setPadding(0, 0, 0, Ui.dp(a, 4)) })) })
            addView(FrameLayout(a).apply { addView(map); sel?.let { d -> val v = seen[d.name]; addView(vbox(a).apply { background = Ui.glass(a, 18); val q = Ui.dp(a, 13); setPadding(q, Ui.dp(a, 10), q, Ui.dp(a, 10)); addView(Ui.label(a, d.name, 14.5f, Ui.text, true)); addView(Ui.label(a, if (v == null) "Not visited yet" else day(v), 11.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 4), 0, 0) }) }, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply { val m = Ui.dp(a, 8); setMargins(m, m, m, m) }) } }) })
        val year = "${LocalDate.now().year}"; box.addView(Ui.card(a).apply { addView(facts(a, "${Math.round(on.sumOf { it.area } / all.sumOf { it.area } * 100)}%" to "of the country", "${seen.values.count { it.day.startsWith(year) }}" to "new this year", "${on.map { it.division }.distinct().size} of 8" to "divisions")) })
        box.addView(wide(a, "Tick a district you visited before") { a.open("Tick districts", Ticks()) }); box.addView(foot(a, "A district gets its colour while the map or a trip is on."))
    }
    private inner class Ticks : Screen { private val b = vbox(a); override val view: View = scroll(a, b)
        init { fill() }
        private fun fill() { b.removeAllViews(); District.all(a).groupBy { it.division }.toSortedMap().forEach { (d, l) -> b.addView(Ui.card(a).apply { addView(head(a, "bd", AppTheme.look!!.green, District.DIVISIONS[d], "${l.count { it.name in seen }} of ${l.size}")); l.forEachIndexed { i, x -> val v = seen[x.name]; if (i > 0) addView(rule(a))
            addView(hbox(a).apply { minimumHeight = Ui.dp(a, 50); val hold = v != null && !v.hand; addView(grow(vbox(a).apply { addView(Ui.label(a, x.name, 14.5f, Ui.text, true)); if (hold) addView(Ui.label(a, day(v!!), 11.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 3), 0, 0) }) })); addView(FrameLayout(a).apply { background = if (v != null) Ui.fillBg(a, 10) else Ui.holdBg(a, 10); if (v != null) addView(IcoView(a, "check", Ui.onFill, 28, 6.5f, 2.3f), FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(Ui.dp(a, 28), Ui.dp(a, 28)))
                contentDescription = x.name + if (v != null) ", visited" else ""; setOnClickListener { if (hold) a.toast("The phone was there itself, so it stays") else { val y = (view as android.widget.ScrollView).scrollY; Visits.hand(a, x.name, v == null); seen = Visits.all(a); fill(); view.post { view.scrollTo(0, y) } } } }) } }) } }
    }
    /** the 64 districts, drawn from their borders */
    private class Land(private val a: ToolHost) : View(a) { private var on = emptySet<Int>(); private var sel = -1; var pick: (District) -> Unit = {}; private val d = resources.displayMetrics.density; private val x0 = MiniMap.mx(88.0); private val x1 = MiniMap.mx(92.7); private val y0 = MiniMap.my(26.66); private val y1 = MiniMap.my(20.55); private var paths: List<Path>? = null; private var k = 1f; private var ox = 0f; private var oy = 0f
        init { layoutParams = FrameLayout.LayoutParams(-1, Ui.dp(a, 430)) }
        fun set(o: Set<Int>, s: Int) { on = o; sel = s; invalidate() }
        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { k = minOf((w - 16 * d) / (x1 - x0), (h - 10 * d) / (y1 - y0)).toFloat(); ox = (w - (x1 - x0).toFloat() * k) / 2; oy = (h - (y1 - y0).toFloat() * k) / 2
            paths = District.all(a).map { q -> Path().apply { for (r in q.rings) { for (i in r.indices step 2) { val x = ox + ((MiniMap.mx(r[i].toDouble()) - x0) * k).toFloat(); val y = oy + ((MiniMap.my(r[i + 1].toDouble()) - y0) * k).toFloat(); if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() } } } }
        override fun onDraw(c: Canvas) { val l = AppTheme.look ?: return; val q = paths ?: return; val p = Draw.paint(); val low = Look.over(Look.alpha(l.fill1, 185), l.bg1); q.forEachIndexed { i, r -> p.style = Paint.Style.FILL; p.color = if (i == sel && i in on) l.fill1 else if (i in on) low else Look.over(Look.alpha(l.muted, 70), l.card2); c.drawPath(r, p); p.style = Paint.Style.STROKE; p.strokeJoin = Paint.Join.ROUND; p.strokeWidth = 1.3f * d; p.color = l.card2; c.drawPath(r, p) }
            if (sel in q.indices) { p.style = Paint.Style.STROKE; p.strokeWidth = 2 * d; p.color = l.text; c.drawPath(q[sel], p) } }
        @android.annotation.SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_UP) { val lon = ((e.x - ox) / k + x0) * 360 - 180; val lat = Math.toDegrees(Math.atan(Math.sinh(Math.PI * (1 - 2 * ((e.y - oy) / k + y0))))); val at = LL(lat, lon); District.all(a).firstOrNull { it.has(at) }?.let { pick(it) } }; return true }
    }
}

/** From one town to all the others: road kilometres and the time without jams. */
class DistancesPage(private val a: ToolHost) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); private var from = -1; private var byName = false
    override fun start() { val t = Distances.get(a); if (from < 0) from = Api.sp.getString("dist_from", null)?.let { n -> t.towns.indexOfFirst { it.first == n } }?.takeIf { it >= 0 } ?: t.nearest(Quake.where(a).let { LL(it.first, it.second) }); draw() }
    private fun draw() { val t = Distances.get(a); val l = AppTheme.look!!; box.removeAllViews(); box.clipChildren = false
        box.addView(chooser(a, l.ok, "From ${t.towns[from].first}") { android.app.AlertDialog.Builder(a, dialogs()).setTitle("From which town?").setItems(t.towns.map { it.first }.toTypedArray()) { _, i -> from = i; Api.sp.edit().putString("dist_from", t.towns[i].first).apply(); draw() }.setNegativeButton("Cancel", null).show() })
        box.addView(Pick4(a, listOf("Nearest first", "By name"), if (byName) 1 else 0) { byName = it == 1; draw() }.apply { (layoutParams as LinearLayout.LayoutParams).bottomMargin = Ui.dp(a, 14) })
        val o = t.towns.indices.filter { it != from }.let { x -> if (byName) x.sortedBy { t.towns[it].first } else x.sortedBy { t.km(from, it) } }; val m = o.maxOf { t.km(from, it) }
        box.addView(Ui.card(a).apply { for (i in o) addView(row(t, i, m, l)) }); box.addView(foot(a, "By road, worked out with the map of this app. Time by car without jams or waiting for a ferry.")) }
    private fun row(t: Distances, i: Int, m: Double, l: Look) = vbox(a).apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8)); val min = t.minutes(from, i).let { if (it >= 60) (it + 5) / 10 * 10 else it }
        addView(hbox(a).apply { addView(grow(Ui.label(a, t.towns[i].first, 14f, Ui.text, true))); if (t.ferry(from, i)) addView(IcoView(a, "wave", l.blue, 22, 6f, 1.6f).apply { contentDescription = "with a ferry" }); addView(Ui.label(a, if (min >= 60) "%d h %02d".format(min / 60, min % 60) else "$min min", 12.5f, Ui.muted).apply { gravity = Gravity.END; setPadding(0, 0, Ui.dp(a, 12), 0) }); addView(Ui.label(a, "%.0f km".format(t.km(from, i)), 14f, Ui.text, true).apply { gravity = Gravity.END; minWidth = Ui.dp(a, 58) }) })
        addView(object : View(a) { override fun onDraw(c: Canvas) { Draw.meter(c, 0f, 0f, width.toFloat(), height.toFloat(), (t.km(from, i) / m).toFloat(), Ui.track, l.c3, l.c4) } }, LinearLayout.LayoutParams(-1, Ui.dp(a, 5)).apply { topMargin = Ui.dp(a, 8) }) }
}
