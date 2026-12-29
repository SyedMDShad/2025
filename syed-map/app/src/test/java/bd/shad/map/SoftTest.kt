package bd.shad.map

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import bd.shad.map.route.LL
import bd.shad.map.route.Travel
import bd.shad.map.tools.*
import bd.shad.map.transit.Ride
import bd.shad.steps.*
import com.shad.syed.core.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/** Who gets which look, a picture of every page (build/pictures), and the map by division with the real files (only in Actions). */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class SoftTest {
    private val out = File("build/pictures").apply { mkdirs() }
    private val c get() = RuntimeEnvironment.getApplication()
    private fun rest(n: Int = 10) { repeat(n) { Thread.sleep(30); shadowOf(Looper.getMainLooper()).idle() } }
    private fun until(what: String, seconds: Int = 60, ok: () -> Boolean) { val e = System.currentTimeMillis() + seconds * 1000; while (!ok()) { if (System.currentTimeMillis() > e) fail("waited for $what"); rest(2) } }
    private fun shot(a: Activity, n: String) { rest(); val v = a.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); b.eraseColor(0); v.draw(Canvas(b)); File(out, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun look(l: com.shad.syed.core.Look) { Store::class.java.getDeclaredField("prefs").apply { isAccessible = true }.set(Store, null); Store.init(c); val i = Style.ALL.indexOf(l); Style.set(c, i / 2, i % 2); Themes.load(c); Store.lookAgain() }
    private val looks get() = listOf(Style.ALL[0], Style.ALL[3], Style.ALL[4])
    private val bad = ArrayList<String>()
    private fun page(n: String, back: Color? = null, p: @Composable () -> Unit) { try { val h = Robolectric.buildActivity(ComponentActivity::class.java).setup(); h.get().setContent { Look(wantLook()) { Box(Modifier.fillMaxSize().background(back ?: C.page)) { p() } } }; shot(h.get(), n); h.pause().stop().destroy() } catch (e: Throwable) { bad += "$n: $e"; e.printStackTrace() } }

    @Test fun whoGetsWhat() {
        fun int(k: String, v: Int) = "<int name=\"$k\" value=\"$v\" />"
        assertEquals("new", 0 to 0, Style.old("", "")); assertEquals("from before 1.3", 0 to 0, Style.old(int("theme", 1), "<string name=\"st_theme\">coral</string>"))
        for ((t, w) in listOf(0 to (0 to 2), 1 to (0 to 1), 2 to (0 to 0), 3 to (0 to 0), 4 to (0 to 1), 5 to (1 to 0), 6 to (1 to 1))) assertEquals("map $t", w, Style.old(int("theme_v", 1) + int("theme", t), ""))
        assertEquals(1 to 1, Style.old("", int("st_theme_v", 1) + "<string name=\"st_theme\">softlightglass</string>")); assertEquals(0 to 0, Style.old("", int("st_theme_v", 1) + "<string name=\"st_theme\">night</string>"))
        assertEquals(6, Style.ALL.size); Style.load(c); assertEquals("softdark", Style.look().id); Style.set(c, 2, 1); Style.load(c); assertEquals("neonlight", Style.look().id)
    }

    private fun steps() { val t = LocalDate.now(); val d = JSONObject(); for (i in 0L..200L) d.put(t.minusDays(i).toString(), if (i % 7 == 3L) 24868 - i * 11 else 1500 + (i * 2711) % 9000); com.shad.syed.core.Store.write(c, "steps", JSONObject().put("days", d))
        val h = JSONObject(); for (i in 0L..30L) { val a = JSONArray(); for (k in 0..23) a.put(if (k in 6..22) (i.toInt() * 37 + k * 131) % 900 else 0); if (t.minusDays(i).month == t.month) h.put("${t.minusDays(i).dayOfMonth}", JSONObject().put("h", a).put("a", 48).put("b", 21)) }; com.shad.syed.core.Store.write(c, "hours-" + t.toString().take(7), h)
        val w = JSONArray(); val now = System.currentTimeMillis(); for (i in 0..4) w.put(JSONObject().put("s", now - i * 86400000L * 2 - 5400000).put("e", now - i * 86400000L * 2 - 3600000).put("n", 3100 + i * 400)); com.shad.syed.core.Store.write(c, "walks", JSONObject().put("items", w)) }
    private fun trips() {
        val way = listOf(LL(23.8513, 90.4086), LL(23.8288, 90.4200), LL(23.8205, 90.4208), LL(23.7937, 90.4043), LL(23.7778, 90.4003), LL(23.7600, 90.3925), LL(23.7572, 90.3899), LL(23.7381, 90.3958), LL(23.7237, 90.4116)); val items = JSONArray()
        val now = LocalDateTime.now()
        for (i in 0 until 14) { val t = now.minusDays(i * 3L + 1).withHour(listOf(8, 9, 13, 18, 9, 21, 18)[i % 7]).withMinute(12); val back = i % 4 == 3; val pts = if (back) way.reversed() else way; val slow = t.hour in listOf(9, 18)
            val s = t.atZone(Trips.zone).toInstant().toEpochMilli(); val f = Trips.pathFile(c, s); f.parentFile!!.mkdirs(); f.delete(); val g = PathLog(f, s, "Car"); var at = s; var far = 0.0
            for (k in 1 until pts.size) { val n = 40; val v = if (slow && k in 4..6) 11.0 else 42.0 + k * 3; val m = bd.shad.map.route.distance(pts[k - 1], pts[k]); far += m; for (q in 0 until n) { val p = bd.shad.map.route.between(pts[k - 1], pts[k], q / 40.0); g.add(at, p.lat, p.lon, v); at += (m / n / v * 3600).toLong() } }; g.flush()
            items.put(JSONObject().put("id", s).put("mode", if (i % 5 == 0) "Bike" else "Car").put("start", s).put("end", at).put("dist", far).put("top", 71.0).put("moving", (at - s) / 1000 * 8 / 10).put("notes", "").put("cost", JSONObject().put("fare", 60 + i * 5).put("toll", if (i % 3 == 0) 80 else 0).put("fuel", if (i % 5 == 0) 200 else 0))) }
        com.shad.syed.core.Store.write(c, "trips", JSONObject().put("items", items)) }

    /** Steps: the page as it comes, with other boxes, on other days, and the pages behind it */
    private fun stepPages(tall: String, open: (String, Class<out Host>, Intent?, (Host) -> Unit) -> Unit) { val k = StepsActivity::class.java; SharePage.sync = true; fun set(vararg v: Pair<String, Int>) { Api.sp.edit().apply { for (n in listOf("st_in", "st_weight", "st_born", "st_len_mm", "st_board")) remove(n); for ((n, x) in v) putInt(n, x) }.commit(); Board.again() }
        set("st_in" to 64, "st_weight" to 63, "st_born" to 1997); open("steps", k, null) {}; File(c.filesDir, "news.json").writeText("""{"build":999999,"url":"x","size":7000000,"sha256":"","notes":"What is new stands here in a few words.","name":"9.9"}"""); open("steps-update", k, null) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(1200)) }; open("steps-settings-update", k, null) { it.openSettings() }; File(c.filesDir, "news.json").delete()
        if (tall.isNotEmpty()) { for (p in Board.all()) { p.wide = !p.wide }; Board.save(); open("steps-turned", k, null) {}; for (p in Board.all()) { p.wide = p.key in listOf("today", "chart"); p.small = true }; Board.save(); open("steps-small", k, null) {}; Board.reset(); open("steps-arrange", k, null) { it.open("Arrange boxes", ArrangePage(it as StepsActivity)) } }
        else { val t = LocalDate.now(); for ((n, x, d) in listOf(Triple("yesterday", Span.DAY, t.minusDays(1)), Triple("week", Span.WEEK, t), Triple("month", Span.MONTH, t.minusMonths(1)), Triple("year", Span.YEAR, t), Triple("all", Span.ALL, t))) open("steps-$n", k, null) { (it.page as StepsPage).look(x, d) }
            open("steps-body", k, null) { it.open("Body and step length", BodyPage(it as StepsActivity)) }
            open("steps-share", k, null) { it.open("Share or save", SharePage(it as StepsActivity)) }
            for (x in 0..4) { val r = Report(Data().span(x)); r.picture(0.75f).let { b -> File(out, "report-$x-${Style.look().id}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }; assertTrue(r.height in 1000..2600) }
            val h = Robolectric.buildActivity(k).setup(); for ((n, w) in listOf<Pair<String, () -> android.app.Dialog>>("height" to { BodyPage(h.get()).height() }, "length" to { BodyPage(h.get()).length() })) { val g = w(); rest(); val v = g.window!!.decorView; val b = Bitmap.createBitmap(maxOf(v.width, 1), maxOf(v.height, 1), Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File(out, "${Style.look().id}-steps-wheel-$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }; g.dismiss() }; h.pause().stop().destroy() }
        set("st_in" to 64, "st_weight" to 63, "st_born" to 1997) }

    private fun tools(tall: String) { Api.init(c); MiniMap.sync = true; steps(); trips(); for (n in listOf("Dhaka", "Gazipur", "Tangail", "Barishal", "Nilphamari", "Rangpur", "Bogura", "Chattogram")) Visits.hand(c, n, true)
        for (l in looks) { look(l); val id = l.id + tall
            fun open(n: String, k: Class<out Host>, i: Intent? = null, then: (Host) -> Unit = {}) = try { val h = if (i != null) Robolectric.buildActivity(k, i).setup() else Robolectric.buildActivity(k).setup(); then(h.get()); shot(h.get(), "$id-$n"); h.pause().stop().destroy() } catch (e: Throwable) { bad += "$id-$n: $e"; e.printStackTrace(); Unit }
            stepPages(tall, ::open); if (tall.isEmpty()) { open("steps-settings", StepsActivity::class.java) { it.openSettings() }; open("steps-theme", StepsActivity::class.java) { it.open("Theme", ThemePage(it)) } }
            open("speed", SpeedActivity::class.java)
            for (t in listOf("replay", "fastest", "costs", "usual", "jam", "hours", "year", "districts", "distances", "alarm")) { if (t == "alarm") { Arrival.reset(Spot("Farmgate", LL(23.7572, 90.3899)), 5.0); Arrival.feed(LL(23.8513, 90.4086), 1); Arrival.state = 1 }; open(t, ToolActivity::class.java, ToolActivity.open(c, t)) }
            Arrival.state = 0
            open("rain", ToolActivity::class.java, ToolActivity.open(c, "rain")) { a -> val p = a.page as RainPage; val t = LocalDateTime.now(); val w = listOf("Dhaka" to LL(23.81, 90.41), "Bhanga" to LL(23.38, 89.99), "Barishal" to LL(22.70, 90.37)); val s = w.mapIndexed { i, (n, q) -> Rain.Stop(n, q, t.plusMinutes(100L * i)).apply { chance = 20 + 35 * i; mm = i * 1.4; code = listOf(1, 61, 95)[i] } }
                p.show(Spot("Dhaka", w[0].second), Spot("Barishal", w[2].second), Rain.Way(w.map { it.second }, 169000.0, 13000.0, true), s, listOf(Rain.Storm("Test storm", LL(16.5, 87.5), 95, listOf(LL(14.0, 89.0), LL(15.2, 88.2), LL(16.5, 87.5))))) } }
        assertTrue(bad.joinToString("\n"), bad.isEmpty()) }
    @Test fun toolsPages() = tools("")
    @Test @Config(qualifiers = "w412dp-h2100dp-xhdpi") fun toolsTall() = tools("-tall")

    private fun <T> put(o: Any, name: String, v: T) { @Suppress("UNCHECKED_CAST") (o.javaClass.getDeclaredField("$name\$delegate").apply { isAccessible = true }.get(o) as MutableState<T>).value = v }
    private val ground = Color(0xFF1A2226)
    @Test fun mapPages() { Api.init(c)
        val root = File(c.filesDir, "bd").apply { mkdirs() }; var n = 0
        val names = District.DIVISIONS; fun div(id: String, name: String, mb: Int) = JSONObject().put("id", id).put("name", name).put("parts", JSONArray().put(JSONObject().put("file", "bd.map").put("chunks", JSONArray().put(JSONObject().put("at", 0).put("name", "d${n++}").put("size", mb * 1000000L).put("raw", 1).put("sha256", "")))))
        File(root, "divisions.json").writeText(JSONObject().put("version", 3).put("date", "2026-12-20").put("files", JSONArray()).put("squares", JSONObject()).put("divisions", JSONArray().put(div("base", "Base", 33)).apply { names.forEachIndexed { i, x -> put(div(x.lowercase(), x, listOf(32, 51, 15, 30, 13, 20, 34, 18)[i])) } }).toString())
        File(root, "parts3").mkdirs(); for (f in MapFiles.NAMES) File(root, "parts3/$f").writeText("x"); File(root, "parts.json").writeText("""{"version":3,"date":"2026-12-20","have":["base","dhaka","barishal"]}"""); Pack.init(c)
        assertEquals(setOf("base", "dhaka", "barishal"), Pack.parts); val t = Atlas.transit()
        for (l in looks) { look(l); val id = l.id
            page("$id-more") { MorePage(200) }; page("$id-tools") { ToolsPage(200) }; page("$id-rides") { RidesPage(200) }; page("$id-offline") { OfflinePage() }
            val a = t.stops.indexOfFirst { it.name(true).startsWith("Farmgate") }; val b = t.stops.indexOfFirst { it.name(true).startsWith("Mirpur 10") || it.name(true).startsWith("Mirpur-10") }
            Rides.choose(Ride.BUS, true, a); Rides.choose(Ride.BUS, false, b); FareState.long = false; FareState.asked = 30; page("$id-fare") { FarePage(t) }
            FareState.long = true; FareState.from = 12; FareState.to = 40; FareState.asked = 0; page("$id-fare-long") { FarePage(t) }
            page("$id-map", ground) { MapPage(90) {} }; Ui.sheet = "look"; page("$id-map-look", ground) { MapPage(90) {} }
            Ui.spot(Spotted("Farmgate", "ফার্মগেট", 1, LL(23.7572, 90.3899), "Tejgaon, Dhaka")); page("$id-map-spot", ground) { MapPage(90) {} }; Ui.sheet = ""
            Ui.open(Spotted.of(Bridges.all().first { it.en == "Padma Bridge" })); page("$id-map-bridge", ground) { MapPage(90) {} }; Ui.show(null) }
        assertTrue(bad.joinToString("\n"), bad.isEmpty()) }

    /** The real files: one division, then a second, places and ways in them, and at the end the whole country out of its parts. */
    @Test fun byDivision() { assumeTrue(System.getenv("GITHUB_ACTIONS") != null); Api.init(c); Pack.init(c); look(Style.ALL[0]); assertEquals(0, Pack.have); assertTrue(Pack.refreshSplit()); Pack.chooseWifi(false)
        val s = Pack.split!!; fun id(n: String) = s.divisions.first { it.name == n }.id
        Pack.get(c, id("Dhaka")); Pack.work {}; assertEquals(Pack.error, Phase.IDLE, Pack.phase); assertEquals(setOf("base", id("Dhaka")), Pack.parts); println("USED " + sizeText(Pack.used()))
        val (q, m) = Pack.squares()!!; fun tile(p: LL, z: Int): Pair<Int, Int> { val k = 1 shl z; return (MiniMap.mx(p.lon) * k).toInt() to (MiniMap.my(p.lat) * k).toInt() }
        val dhaka = LL(23.7806, 90.4074); val sylhet = LL(24.8949, 91.8687); tile(dhaka, 15).let { (x, y) -> assertTrue(q.has(15, x, y, m)) }; tile(sylhet, 15).let { (x, y) -> assertFalse(q.has(15, x, y, m)) }
        val db = Atlas.places()!!; assertTrue("places of the whole country", db.search("Sylhet", null).isNotEmpty()); assertTrue(db.search("Farmgate", dhaka).isNotEmpty())
        val r = Atlas.router()!!; val w = r.routes(listOf(LL(23.8513, 90.4086), LL(23.7381, 90.3958)), Travel.CAR, null, 0).first(); assertTrue("${w.meters}", w.meters in 12000.0..22000.0)
        val far = r.routes(listOf(dhaka, LL(22.3569, 91.7832)), Travel.CAR, null, 0).firstOrNull(); println("MAIN ROADS ONLY to Chattogram: ${far?.meters}")
        // the map page with real places
        put(Locator, "last", android.location.Location("gps").apply { latitude = 23.7806; longitude = 90.4074; accuracy = 6f; time = System.currentTimeMillis() })
        Ui.showHelp(true); until("help") { !Ui.helpBusy }; assertTrue(Ui.help.isNotEmpty()); until("minutes") { Ui.help.any { it.minutes > 0 } }; page("real-help", ground) { MapPage(90) {} }; Ui.showHelp(false)
        fun at(n: String, a: Double, b: Double) = Spotted(n, "", 1, LL(a, b), "Dhaka")
        Ui.go(at("Shahbag", 23.7381, 90.3958)); until("a way") { Ui.routes.isNotEmpty() }; page("real-trip", ground) { MapPage(90) {} }
        put(Ui, "stops", listOf(at("Gulistan", 23.7237, 90.4116), at("Farmgate", 23.7572, 90.3899))); Ui.plan(); until("a way with stops") { Ui.routes.isNotEmpty() && !Ui.looking }; page("real-stops", ground) { MapPage(90) {} }; for (l in looks.drop(1)) { look(l); page("real-stops-${l.id}", Color(0xFFE8E8E8)) { MapPage(90) {} } }; look(Style.ALL[0])
        Rides.choose(Ride.BUS, true, Atlas.transit().stops.indexOfFirst { it.name(true).startsWith("Farmgate") }); Rides.choose(Ride.BUS, false, Atlas.transit().stops.indexOfFirst { it.name(true).startsWith("Mirpur 10") }); FareState.long = false; FareState.asked = 45; page("real-fare") { FarePage(Atlas.transit()); }
        Ui.bestOrder(); assertEquals("Farmgate", Ui.stops[0].name); until("the better way") { Ui.routes.isNotEmpty() && !Ui.looking }; Ui.endTrip()
        // the rest: checked against the sum of the whole map
        Pack.start(c); Pack.work {}; assertEquals(Pack.error, Phase.IDLE, Pack.phase); assertNull(Pack.parts); assertEquals(s.version, Pack.have); assertNotNull(MapFiles.whole(c)); assertFalse(File(MapFiles.root(c), "parts.json").exists())
        assertTrue(bad.joinToString("\n"), bad.isEmpty()); File(c.filesDir, "bd").deleteRecursively() }
}
