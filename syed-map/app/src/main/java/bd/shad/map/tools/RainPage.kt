package bd.shad.map.tools

import android.graphics.*
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import bd.shad.map.MapFiles
import bd.shad.map.route.LL
import bd.shad.map.route.RoadGraph
import bd.shad.map.route.Router
import bd.shad.map.route.Travel
import bd.shad.map.route.bearing
import bd.shad.map.route.distance
import bd.shad.steps.*
import bd.shad.weather.Weather
import com.shad.syed.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Rain along a way, hour by hour, and storms in the Bay of Bengal. No Android views in it. */
object Rain {
    /** a place of the way and the minute he passes it; the weather there at that hour */
    class Stop(val name: String, val at: LL, val time: LocalDateTime) { var chance = -1; var mm = 0.0; var code = -1
        val wet get() = code >= 0 && (chance >= 40 && mm >= 0.1 || mm >= 0.5 || code in 95..99)
        val word get() = when { code < 0 -> "No forecast"; code in 95..99 -> "Thunderstorm"; !wet -> "Dry"; mm >= 7.5 -> "Heavy rain"; mm >= 2 -> "Rain"; else -> "Light rain" } }
    class Way(val points: List<LL>, val meters: Double, val seconds: Double, val road: Boolean)

    fun text(u: String): String { val c = URL(u).openConnection() as HttpURLConnection; c.connectTimeout = 10000; c.readTimeout = 20000; return try { if (c.responseCode != 200) error("answer ${c.responseCode}"); c.inputStream.use { it.readBytes().decodeToString() } } finally { c.disconnect() } }

    /** by road when the offline map is on the phone, else a straight line at the pace of a road */
    fun way(c: android.content.Context, a: LL, b: LL): Way { val f = MapFiles.file(c, "bd.graph"); val r = f?.let { runCatching { Router(RoadGraph.open(it)).routes(listOf(a, b), Travel.CAR, null, 0).firstOrNull() }.getOrNull() }
        if (r != null) return Way(r.points, r.meters, r.seconds, true); val d = distance(a, b) * 1.3; return Way(listOf(a, b), d, d / 11, false) }

    /** the two ends and places between them, about 40 minutes apart, at most seven */
    fun cut(w: Way, from: LocalDateTime): List<Pair<LL, LocalDateTime>> { val n = Math.ceil(w.seconds / 2400).toInt().coerceIn(1, 6); val all = bd.shad.map.route.length(w.points); val out = ArrayList<Pair<LL, LocalDateTime>>(); var d = 0.0; var i = 1; out += w.points[0] to from
        for (k in 1 until n) { val want = all * k / n; while (i < w.points.size - 1 && d + distance(w.points[i - 1], w.points[i]) < want) { d += distance(w.points[i - 1], w.points[i]); i++ }; val s = distance(w.points[i - 1], w.points[i]); out += bd.shad.map.route.between(w.points[i - 1], w.points[i], if (s > 0) ((want - d) / s).coerceIn(0.0, 1.0) else 0.0) to from.plusSeconds((w.seconds * k / n).toLong()) }
        out += w.points.last() to from.plusSeconds(w.seconds.toLong()); return out }

    /** places go out rounded to about a kilometre */
    fun url(l: List<Stop>) = "https://api.open-meteo.com/v1/forecast?latitude=" + l.joinToString(",") { "%.2f".format(Locale.US, it.at.lat) } + "&longitude=" + l.joinToString(",") { "%.2f".format(Locale.US, it.at.lon) } + "&hourly=precipitation_probability,precipitation,weather_code&timezone=Asia%2FDhaka&forecast_days=3"
    fun fill(l: List<Stop>, s: String) { val a = if (s.trimStart().startsWith("[")) JSONArray(s) else JSONArray().put(JSONObject(s))
        l.forEachIndexed { i, p -> val h = a.getJSONObject(i).getJSONObject("hourly"); val t = h.getJSONArray("time"); val want = p.time.plusMinutes(30).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:00")); for (k in 0 until t.length()) if (t.getString(k) == want) { p.chance = h.getJSONArray("precipitation_probability").optInt(k, 0); p.mm = h.getJSONArray("precipitation").optDouble(k, 0.0).let { if (it.isNaN()) 0.0 else it }; p.code = h.getJSONArray("weather_code").optInt(k, 0) } } }

    class Storm(val name: String, val at: LL, val wind: Int, val path: List<LL>)
    /** tropical storms that are active now between 78 and 100 degrees east: the Bay of Bengal and its coasts. From gdacs.org (EU and UN). null = could not ask */
    fun storms(): List<Storm>? = try { val d = java.time.LocalDate.now(); parse(text("https://www.gdacs.org/gdacsapi/api/events/geteventlist/SEARCH?eventlist=TC&fromdate=${d.minusDays(10)}&todate=$d&alertlevel=green;orange;red")) { u -> if (u.startsWith("https://www.gdacs.org/")) runCatching { text(u) }.getOrNull() else null } } catch (_: Exception) { null }
    fun parse(s: String, more: (String) -> String?): List<Storm> { val f = JSONObject(s).optJSONArray("features") ?: return emptyList(); val out = ArrayList<Storm>()
        for (i in 0 until f.length()) { val o = f.getJSONObject(i); val p = o.optJSONObject("properties") ?: continue; if (p.optString("eventtype") != "TC" || p.optString("iscurrent") != "true") continue
            val g = o.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue; val at = LL(g.optDouble(1), g.optDouble(0)); if (at.lon !in 78.0..100.0 || at.lat !in 2.0..28.0) continue
            val path = p.optJSONObject("url")?.optString("geometry")?.let { more(it) }?.let { t -> runCatching { track(t) }.getOrNull() } ?: emptyList()
            out += Storm(p.optString("eventname").ifBlank { p.optString("name") }.ifBlank { "Storm" }, at, Math.round(p.optJSONObject("severitydata")?.optDouble("severity", 0.0) ?: 0.0).toInt(), path) }
        return out }
    private fun track(s: String): List<LL> { val f = JSONObject(s).getJSONArray("features"); var best: List<LL> = emptyList(); for (i in 0 until f.length()) { val g = f.getJSONObject(i).optJSONObject("geometry") ?: continue; if (g.optString("type") == "LineString") { val c = g.getJSONArray("coordinates"); val l = (0 until c.length()).map { LL(c.getJSONArray(it).getDouble(1), c.getJSONArray(it).getDouble(0)) }; if (l.size > best.size) best = l } }; return best }
    fun side(from: LL, to: LL) = listOf("north", "north east", "east", "south east", "south", "south west", "west", "north west")[(bearing(from, to) / 45 + 0.5).toInt() % 8]
}

class RainPage(private val a: ToolHost) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); private val map = MiniMap(a, 270)
    private var from = Spot.of(Api.sp.getString("rain_from", null)); private var to = Spot.of(Api.sp.getString("rain_to", null)); private var wait = 0
    private var way: Rain.Way? = null; private var stops: List<Rain.Stop> = emptyList(); private var fail = false; private var busy = false; private var storms: List<Rain.Storm>? = null; private var asked = false; private var no = 0
    private val zone = ZoneId.of("Asia/Dhaka"); private val times = listOf("Now" to 0, "In 1 h" to 1, "In 2 h" to 2, "In 3 h" to 3, "In 6 h" to 6, "In 12 h" to 12, "In 24 h" to 24)
    override fun start() { draw(); if (from != null && to != null && stops.isEmpty()) go(); if (!asked) { asked = true; if (!MiniMap.sync) bg { val s = Rain.storms(); ui { storms = s; draw() } } } }
    /** for the pictures of the tests */
    fun show(f: Spot, t: Spot, w: Rain.Way, l: List<Rain.Stop>, s: List<Rain.Storm>?) { from = f; to = t; way = w; stops = l; storms = s; asked = true; draw() }
    private fun set(start: Boolean, s: Spot) { if (start) from = s else to = s; Api.sp.edit().putString(if (start) "rain_from" else "rain_to", if (s.name == "My position") null else s.json().toString()).apply(); way = null; stops = emptyList(); draw(); if (from != null && to != null) go() }
    private fun go() { val f = from ?: return; val t = to ?: return; val n = ++no; busy = true; fail = false; draw()
        bg { val w = way ?: Rain.way(a, f.at, t.at); val at = LocalDateTime.now(zone).plusHours(wait.toLong()); val cut = Rain.cut(w, at); val l = cut.mapIndexed { i, (p, x) -> Rain.Stop(if (i == 0) f.name else if (i == cut.size - 1) t.name else Spots.name(a, p), p, x) }
            val ok = try { Rain.fill(l, Rain.text(Rain.url(l))); true } catch (_: Exception) { false }; ui { if (n == no) { way = w; stops = l; fail = !ok; busy = false; draw() } } } }
    private fun draw() { box.removeAllViews(); box.clipChildren = false; val l = AppTheme.look!!
        box.addView(Ui.card(a).apply { val p = Ui.dp(a, 13); setPadding(p, p, p, p); addView(end(from?.name ?: "From where?", from == null, l.ok) { a.open("From", PlacePick(a, true) { set(true, it) }) }); addView(gap(a, 8)); addView(end(to?.name ?: "To where?", to == null, l.hot) { a.open("To", PlacePick(a, true) { set(false, it) }) }) })
        if (from != null && to != null) box.addView(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; clipToPadding = false; clipChildren = false; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 10) }; addView(hbox(a).apply { clipChildren = false; for ((n, h) in times) addView(Ui.chip(a, n, h == wait) { wait = h; go() }) }) })
        way?.let { w -> map.lines = listOf(MiniMap.Line(w.points, l.fill1)); map.pins = stops.map { MiniMap.Pin(it.at, if (it.wet) l.blue else l.gold, icon(it), true) }; map.words = listOfNotNull(stops.firstOrNull(), stops.lastOrNull()).map { MiniMap.Word(it.at, it.name) }; (map.parent as? android.view.ViewGroup)?.removeView(map); map.show(w.points); box.addView(mapCard(a, map)) }
        if (busy) box.addView(Ui.card(a).apply { addView(small(a, "Asking for the forecast along the way…")) })
        else if (fail) box.addView(Ui.card(a).apply { addView(Ui.label(a, "No forecast came", 15f, Ui.text, true)); addView(small(a, "This needs the internet.", 6)); addView(gap(a, 12)); addView(Ui.button(a, "Try again") { go() }) })
        else if (stops.isNotEmpty()) box.addView(Ui.card(a).apply { val wet = stops.firstOrNull { it.wet }; addView(Ui.label(a, if (wet == null) "Dry all the way" else if (stops.all { it.wet }) "Rain all the way" else "Rain near ${wet.name}", 20f, Ui.text, true)); addView(small(a, "Leaving ${clock(stops[0].time)}, there at ${clock(stops.last().time)}, ${Say.km(way!!.meters)}" + if (way!!.road) "" else ", as a straight line because the offline map is not here", 6)); addView(gap(a, 6))
            for (s in stops) addView(hbox(a).apply { minimumHeight = Ui.dp(a, 42); addView(one(Ui.label(a, clock(s.time), 12.5f, Ui.muted), 12.5f).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(a, 60), Ui.dp(a, 18)) }); addView(IcoView(a, icon(s), if (s.wet) l.blue else l.gold, 24, 8.5f, 1.8f)); addView(grow(Ui.label(a, s.name, 13.5f, Ui.text, true).apply { setPadding(Ui.dp(a, 10), 0, Ui.dp(a, 6), 0); maxLines = 2 })); addView(Ui.label(a, s.word, 12.5f, Ui.muted)); addView(Ui.label(a, if (s.chance < 0) "" else "${s.chance}%", 13.5f, Ui.text, true).apply { gravity = Gravity.END; minWidth = Ui.dp(a, 46) }) }) })
        val s = storms; if (s.isNullOrEmpty()) box.addView(Ui.card(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; addView(IcoView(a, "storm", if (s == null) Ui.muted else l.ok, 32, 12f, 2f)); addView(grow(vbox(a).apply { setPadding(Ui.dp(a, 13), 0, 0, 0); addView(Ui.label(a, if (s == null) "Storms: not known without internet" else "No storm in the Bay of Bengal", 14.5f, Ui.text, true)); addView(small(a, "If one comes: its path, wind and your distance", 5)) })) })
        else for (x in s) box.addView(Ui.card(a).apply { val me = Quake.where(a).let { LL(it.first, it.second) }; addView(head(a, "storm", l.hot, "Storm ${x.name}")); addView(Bay(a, x, me)); addView(gap(a, 12)); addView(facts(a, "%,.0f km".format(distance(me, x.at) / 1000) to "${Rain.side(me, x.at)} of you", (if (x.wind > 0) "${x.wind} km/h" else "Not known") to "Wind")); addView(small(a, "Follow the signals of the Bangladesh Meteorological Department (1090).", 12)) })
        box.addView(foot(a, "Needs internet. Forecast: Open-Meteo.com, CC BY 4.0. Storms: GDACS.")) }
    private fun icon(s: Rain.Stop) = if (s.code in 95..99) "bolt" else if (s.wet) "rain" else if (s.time.hour in 6..17) "sun" else "cloud"
    private fun clock(t: LocalDateTime): String = t.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
    private fun end(s: String, none: Boolean, col: Int, click: () -> Unit) = hbox(a).apply { background = Ui.holdBg(a, 15); minimumHeight = Ui.dp(a, 46); setPadding(Ui.dp(a, 14), 0, Ui.dp(a, 14), 0); addView(View(a).apply { background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(col) } }, LinearLayout.LayoutParams(Ui.dp(a, 10), Ui.dp(a, 10))); addView(grow(Ui.label(a, s, 15f, if (none) Ui.muted else Ui.text).apply { setPadding(Ui.dp(a, 13), 0, 0, 0); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })); setOnClickListener { click() } }

    /** the Bay with Bangladesh at its top, the storm and its path */
    private class Bay(private val a: ToolHost, private val s: Rain.Storm, private val me: LL) : View(a) { init { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(a, 230)) }
        override fun onDraw(c: Canvas) { val d = resources.displayMetrics.density; val l = AppTheme.look ?: return; val pal = MiniMap.Colors.of(l); val clip = Path().apply { addRoundRect(0f, 0f, width.toFloat(), height.toFloat(), 18 * d, 18 * d, Path.Direction.CW) }; c.save(); c.clipPath(clip); c.drawColor(pal.water)
            val pts = s.path + s.at + me + LL(26.6, 90.4); val la0 = pts.minOf { it.lat } - 1; val la1 = pts.maxOf { it.lat } + 0.4; val lo0 = pts.minOf { it.lon } - 1; val lo1 = pts.maxOf { it.lon } + 1; val k = minOf(width / (MiniMap.mx(lo1) - MiniMap.mx(lo0)), height / (MiniMap.my(la0) - MiniMap.my(la1))); val mx = (MiniMap.mx(lo0) + MiniMap.mx(lo1)) / 2; val my = (MiniMap.my(la0) + MiniMap.my(la1)) / 2
            fun x(o: Double) = ((MiniMap.mx(o) - mx) * k + width / 2).toFloat()
            fun y(t: Double) = ((MiniMap.my(t) - my) * k + height / 2).toFloat()
            val p = Draw.paint(); p.color = pal.primary
            for (q in District.all(a)) for (r in q.rings) { val h = Path(); for (i in r.indices step 2) if (i == 0) h.moveTo(x(r[0].toDouble()), y(r[1].toDouble())) else h.lineTo(x(r[i].toDouble()), y(r[i + 1].toDouble())); h.close(); c.drawPath(h, p) }
            if (s.path.size > 1) { p.style = Paint.Style.STROKE; p.strokeWidth = 3 * d; p.color = l.hot; p.pathEffect = DashPathEffect(floatArrayOf(7 * d, 6 * d), 0f); val h = Path(); s.path.forEachIndexed { i, q -> if (i == 0) h.moveTo(x(q.lon), y(q.lat)) else h.lineTo(x(q.lon), y(q.lat)) }; c.drawPath(h, p); p.pathEffect = null; p.style = Paint.Style.FILL }
            Soft.up(c, RectF(x(s.at.lon) - 17 * d, y(s.at.lat) - 17 * d, x(s.at.lon) + 17 * d, y(s.at.lat) + 17 * d), 17 * d, 2.6f * d, l); Ico.draw(c, "storm", x(s.at.lon), y(s.at.lat), 10 * d, l.hot, 2 * d); p.color = Color.WHITE; c.drawCircle(x(me.lon), y(me.lat), 7 * d, p); p.color = l.fill1; c.drawCircle(x(me.lon), y(me.lat), 5 * d, p); c.restore() }
    }
}
