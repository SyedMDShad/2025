package com.shad.photosearch

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.os.Looper
import com.shad.syed.core.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The pages of Sensitive with plain colours in place of pictures, for SoftTest to draw. */
class SensShots(private val a: MainActivity) {
    private fun give(n: String, v: Any) = Sens::class.java.getDeclaredField(n).run { isAccessible = true; set(null, v) }
    private fun still(s: Screen) = object : Screen { override val view = s.view }
    private fun media(i: Int) = Media().apply { id = i.toLong(); name = if (i % 3 == 1) "VID_$i.mp4" else "IMG_$i.jpg"; video = i % 3 == 1; duration = 250_000; taken = 1_790_000_000_000L - i * 9_000_000L; uri = Uri.parse("content://media/external/${if (video) "video" else "images"}/media/$i"); path = "/x/$name"; size = 1_000_000L * i; bucket = 7; mime = if (video) "video/mp4" else "image/jpeg" }
    fun draw(page: (String, Screen) -> Unit, sheet: (String, Sheet) -> Unit) { Api.sp.edit().putBoolean("sens_pin", false).putLong("sens_last", System.currentTimeMillis()).putInt("sens_rules", SensRules.NOW).commit()
        val l = (1..14).map { i -> val m = media(i); Sens.Found(m, if (i < 9) 1 else Sens.UNSURE, if (m.video) listOf(42_000L, 84_000L) else emptyList(), i.toLong(), "") }
        try { page("Sensitive", SensPage(a)); give("list", l); give("turn", 7000); page("Sensitive found", still(SensPage(a).apply { SensPage::class.java.getDeclaredMethod("draw").run { isAccessible = true; invoke(this@apply) } }))
            val g = SensGroup(a, 1); g.grid.set(l.filter { it.kind == 1 }.map { it.m }, ""); g.placed(); page("Sensitive group", still(g)); page("Sensitive settings", SensOpt(a)); Api.sp.edit().putBoolean("sens_all", false).putBoolean("sens_auto", true).commit(); page("Sensitive folders", object : Screen { val s = SensOpt(a); override val view = s.view; override fun start() { s.start(); view.post { view.scrollTo(0, 2400) } } })
            page("Sensitive one", object : Screen { val s = SensOne(a, l[0]); override val view = s.view; override fun start() { s.start(); s.put(Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { Canvas(this).apply { drawColor(0xFF7FA5C8.toInt()); drawCircle(180f, 160f, 90f, Paint().apply { color = 0xFF4C6E58.toInt() }) } }) } })
            SensAct.more(a, listOf(l[1].m, l[2].m), 1) { }; shadowOf(Looper.getMainLooper()).idle() } finally { give("list", emptyList<Sens.Found>()); give("turn", 0); Api.sp.edit().remove("sens_pin").remove("sens_all").remove("sens_auto").remove("sens_last").commit() } }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class, qualifiers = "w384dp-h832dp-xhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class SensTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    @Before fun begin() { Api.init(c); Api.sp.edit().clear().commit(); restyle(c) }
    private fun s(a: Float = 0.04f, b: Float = 0.01f, part: Float = 0f, back: Float = 0f, photo: Float = 1f) = floatArrayOf(0f, a, 1 - a, b, 0f, 0f, photo, part, back)
    private fun of(x: FloatArray, how: Int = 1) = SensRules.group(listOf(x), how, Sens.KINDS)
    private fun media(i: Int, n: String = "p$i.jpg", z: Long = 100L + i) = Media().apply { id = i.toLong(); name = n; size = z; uri = Uri.parse("content://media/external/images/media/$i"); path = "/a/$n" }

    @Test fun groups() { assertEquals("harmless", 0, of(s())); assertEquals("a part, and naked", 1, of(s(a = 0.8f, b = 0.9f, part = 0.7f))); assertEquals("only a part", Sens.UNSURE, of(s(part = 0.7f))); assertEquals("naked without a part", 0, of(s(a = 0.8f, b = 0.5f))); assertEquals("both others very sure", Sens.UNSURE, of(s(a = 0.8f, b = 0.96f))); assertEquals("from behind", 1, of(s(b = 0.6f, back = 0.6f)))
        assertEquals("a game figure", 0, of(s(a = 0.9f, b = 0.8f, part = 0.7f, photo = 0f))); assertEquals("a figure without a part", 0, of(s(a = 0.9f, b = 0.99f, photo = 0f))); assertEquals("a drawing that is naked", 1, of(s(b = 0.95f, part = 0.6f, photo = 0f)))
        assertEquals("numbers of the old rules", 0, of(floatArrayOf(0f, 0.8f, 0f, 0.9f, 0f, 0f, 1f))); assertTrue(SensRules.before(floatArrayOf(0f, 0.8f, 0f, 0.9f, 0f, 0f, 1f))); assertEquals("one moment is enough", 1, SensRules.group(listOf(s(), s(a = 0.8f, b = 0.9f, part = 0.7f)), 1, Sens.KINDS)); assertEquals(1, Sens.KINDS.size)
        val r = kotlin.random.Random(3); repeat(20_000) { val x = FloatArray(SensRules.LEN) { r.nextFloat() }; val g = (0..2).map { SensRules.group(listOf(x), it, Sens.KINDS) }; assertTrue("stricter never finds less", (g[0] == 0 || g[1] > 0) && (g[1] == 0 || g[2] > 0)); if (g[2] > 0) assertTrue("nothing that counts is thrown away", SensRules.keep(x)) } }
    @Test fun partsOfTheBody() { val n = 5; val o = FloatArray(22 * n); fun put(kind: Int, at: Int, v: Float) { o[(4 + kind) * n + at] = v }; put(3, 0, 0.7f); put(16, 1, 0.8f); put(3, 1, 0.75f); put(2, 2, 0.4f); put(5, 3, 0.9f); val r = SensFinder.parts(o); assertEquals("a covered one does not count", 0.7f, r[0], 0f); assertEquals(0.4f, r[1], 0f) }
    @Test fun momentsAndPieces() { for (ms in listOf(0L, 900L, 5_000L, 250_000L, 7_200_000L)) { val l = SensRules.moments(ms); assertTrue("$ms ${l.size}", l.size in 1..91 && l == l.sorted() && l.last() <= ms) }; assertEquals(listOf(500L, 60_500L), SensRules.places(listOf(500L, 4_500L, 8_500L, 60_500L), 250_000)); assertEquals(1, SensRules.pieces(2400, 1080).size)
        for ((l, w) in listOf(9000 to 1080, 40_000 to 1080, 2800 to 1080)) { val p = SensRules.pieces(l, w); assertTrue(p.size in 2..8); assertEquals(0, p.first().first); assertEquals(l - 1, p.last().last); assertTrue(p.all { it.first >= 0 && it.last < l }) }; val p = SensRules.pieces(9000, 1080); for (i in 1 until p.size) assertTrue("no gap", p[i].first <= p[i - 1].last + 1) }
    @Test fun numbersForTheModels() { val b = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(255, 0, 51)) }; val f = SensFinder.first(b); assertEquals(3 * 224 * 224, f.capacity()); assertEquals(255f, f.get(0), 0f); assertEquals(0f, f.get(224 * 224), 0f); assertEquals(51f, f.get(2 * 224 * 224), 0f)
        val g = SensFinder.second(b); val n = 256 * 256; assertEquals("grey above", 0.004f, g.get(128), 0.01f); val mid = 128 * 256 + 128; assertEquals(1f, g.get(mid), 0.001f); assertEquals(-1f, g.get(n + mid), 0.001f); assertEquals(-0.6f, g.get(2 * n + mid), 0.001f) }

    /** the models themselves on a picture of plain shapes; the numbers were taken from the makers' way of using them (Python, the same engine) */
    @Test fun theModelsRun() { val b = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888); val v = Canvas(b); fun box(x: Int, y: Int, w: Int, h: Int, r: Int, g: Int, u: Int) { v.drawRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat(), Paint().apply { color = Color.rgb(r, g, u) }) }; box(0, 0, 512, 512, 120, 170, 210); box(0, 300, 512, 212, 60, 110, 50); box(330, 80, 100, 100, 250, 240, 200); box(100, 220, 140, 200, 150, 90, 40)
        val s = SensFinder(c).use { assertNull("quick", it.look(b, true)); it.look(b)!! }; assertTrue("no part in it", s[7] < 0.2f && s[8] < 0.2f); assertEquals(SensRules.LEN, s.size); val want = floatArrayOf(0.0355f, 0.0389f, 0.9256f, 0.0163f, 0.0002f, 0.0132f, 0.0063f); for (i in want.indices) assertEquals("number $i of ${s.toList()}", want[i], s[i], 0.02f); assertEquals(0, of(s, SensRules.HIGH)) }

    /** the owner's word and what was seen go with a file that was moved or came back from Private; nothing is looked at twice */
    @Test fun remembers() { val d = SensDb(c, "t1.db"); val l = (1..4).map { media(it) }; assertEquals(4, d.left(l).size); for (m in l) d.begin(m); d.put(l[0], listOf(SensFinder.Look(0, s(a = 0.8f, b = 0.9f, part = 0.7f)))); d.put(l[1], listOf(SensFinder.Look(4200, s(b = 0.2f)))); assertEquals(0, d.left(l).size); assertEquals(2, d.rows().size)
        d.say(listOf(l[0]), Sens.NOT); d.home(listOf(l[0])); val moved = media(77, "p1.jpg", 101); val now = listOf(moved, l[1], l[2], l[3]); assertEquals("moved is not new", 0, d.left(now).size); val r = d.rows().first { it.uri.endsWith("/77") }; assertEquals(Sens.NOT, r.said); assertEquals("/a", r.home); assertEquals(1, r.looks.size); assertEquals(0.8f, r.looks[0].s[1], 0f)
        d.left(now.drop(1)); assertEquals("away for a while", 1, d.rows().size); assertEquals(0, d.left(now).size); assertEquals("and back", 2, d.rows().size); assertEquals("a changed file is new", listOf(3L), d.left(listOf(moved, l[1], media(3, z = 999), l[3])).map { it.id }); d.left(emptyList()); assertEquals("no answer of the phone changes nothing", 2, d.rows().size)
        d.undo(l[3]); assertEquals(1, d.left(listOf(moved, l[1], l[2], l[3])).size); d.saved { it.execSQL("UPDATE pics SET v=0") }; assertEquals("new rules: again, but not what the owner spoke about", listOf(2L, 3L, 4L), d.left(listOf(moved, l[1], l[2], l[3])).map { it.id }); d.close() }
    /** 50,000 files: the comparison stays quick */
    @Test fun many() { val d = SensDb(c, "t2.db"); val l = (1..50_000).map { media(it) }; d.saved { w -> for (m in l) w.execSQL("INSERT INTO pics(uri,name,size,v) VALUES(?,?,?,${SensRules.NOW})", arrayOf<Any>(m.uri.toString(), m.name, m.size)) }; val t = System.currentTimeMillis(); assertEquals(0, d.left(l).size); assertTrue("${System.currentTimeMillis() - t}", System.currentTimeMillis() - t < 8_000); d.close() }
    @Test fun fogHides() { val b = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888); val v = Canvas(b); v.drawColor(Color.WHITE); for (i in 0 until 20) v.drawRect(i * 20f, 0f, i * 20f + 10, 400f, Paint().apply { color = Color.BLACK }); val f = Fog.of(b, 160, 160); assertEquals(160, f.width); val x = (20 until 140).map { f.getPixel(it, 80) and 255 }; assertTrue("${x.min()} ${x.max()}", x.max() - x.min() < 90); assertTrue(x.zipWithNext().all { (p, q) -> kotlin.math.abs(p - q) < 40 }) }
}
