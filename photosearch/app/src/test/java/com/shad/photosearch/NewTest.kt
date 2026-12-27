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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar
import kotlin.math.abs

/** The new pages of 2.3 with made-up pictures in them, for SoftTest to draw. */
class NewShots(private val a: MainActivity) {
    private fun hills(w: Int, h: Int, sky: Int, lean: Float = 0f): Bitmap { val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(sky); val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = 0xFFFFF2D8.toInt(); c.drawCircle(w * 0.6f, h * 0.35f, h * 0.13f, p); c.rotate(lean, w / 2f, h / 2f); p.color = 0xFF24405C.toInt(); c.drawRect(-w.toFloat(), h * 0.66f, w * 2f, h * 2f, p); p.color = 0xFF172A3D.toInt(); c.drawRect(-w.toFloat(), h * 0.82f, w * 2f, h * 2f, p); return b }
    private fun card(): Bitmap { val b = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFF5A4632.toInt()); c.rotate(7f, 600f, 450f); val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = 0xFFE6F0E9.toInt(); c.drawRect(190f, 190f, 1010f, 707f, p); p.color = 0xFF1D7F62.toInt(); c.drawRect(230f, 230f, 970f, 260f, p); p.color = 0xFF8FA39A.toInt(); for (i in 0..3) c.drawRect(480f, 330f + i * 70, 900f - i * 50, 355f + i * 70, p); p.color = 0xFF56645E.toInt(); c.drawRect(240f, 320f, 420f, 560f, p); return b }
    private fun person(): Bitmap { val b = hills(1200, 1600, 0xFF9AB88F.toInt()); val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = 0xFF2B5FC9.toInt(); c.drawOval(250f, 1000f, 950f, 2100f, p); p.color = 0xFFD6A98C.toInt(); c.drawRect(530f, 850f, 670f, 1100f, p); c.drawOval(440f, 480f, 760f, 930f, p); p.color = 0xFF2A2422.toInt(); c.drawArc(425f, 420f, 775f, 860f, 180f, 180f, true, p); return b }
    private fun mask(): Bitmap { val b = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG); c.drawOval(62f, 250f, 238f, 525f, p); c.drawRect(132f, 212f, 168f, 275f, p); c.drawOval(108f, 106f, 192f, 233f, p); return b }
    private fun media(i: Int, n: String, t: Long) = Media().apply { id = i.toLong(); name = n; taken = t; modified = t / 1000; uri = Uri.parse("content://media/external/images/media/$i"); path = "/x/$n"; size = 1000L * i; bucket = 7; album = "Family" }
    /** the page as it was filled here; it does not look at the phone again */
    private fun still(s: Screen) = object : Screen { override val view = s.view }
    private fun give(name: String, v: Any) = Lib::class.java.getDeclaredField(name).run { isAccessible = true; set(null, v) }.also { Lib::class.java.getDeclaredField("memo").run { isAccessible = true; (get(null) as MutableMap<*, *>).clear() } }
    fun draw(page: (String, Screen) -> Unit, sheet: (String, Sheet) -> Unit) { val no = Uri.EMPTY
        page("ID page", CardPage(a, listOf(no, no)).apply { put(0, CardSide(card()).also { assertTrue("the card is found", it.found) }); put(1, CardSide(card())) }); page("Corners", CornerPage(a, CardSide(card())) { })
        page("Passport", PassportPage(a, no).apply { show(person(), RectF(450f, 560f, 750f, 930f), mask()) })
        page("Straight", StraightPage(a, no).apply { show(hills(1400, 900, 0xFF6C9CC6.toInt(), 6f), -6f) })
        val l = listOf(hills(900, 1200, 0xFFF0AD78.toInt()), hills(900, 1200, 0xFFC4B4E0.toInt())); val years = listOf(1_560_000_000_000L, 1_790_000_000_000L); page("Times", TimesPage(a, no, no).apply { show(l, years) }); page("Slider", object : Screen { override val view = SlideView(a, l, 0.75f) })
        page("Erase first", ErasePage(a, no).apply { need() }); page("Erase", ErasePage(a, no).apply { show(hills(1000, 1200, 0xFF6FA58F.toInt())) })
        val m = media(9, "IMG_20160514_101500.jpg", 1000); page("Fix date", still(DatePage(a, null).apply { drawn(m, (1..37).map { Dates.Want(media(it, "IMG_20160514_1015${10 + it}.jpg", 1000), 1_463_199_300_000L) }, 1_463_199_300_000L) }))
        page("Usb", still(UsbPage(a).apply { draw("SanDisk", (1..9).map { Stick("$it", Uri.parse("content://no/$it"), if (it < 3) "Folder $it" else "p$it.jpg", if (it < 3) android.provider.DocumentsContract.Document.MIME_TYPE_DIR else if (it == 9) "application/pdf" else "image/jpeg", 9_600_000, 0) }, 25_000_000_000L to 64_000_000_000L) }))
        val was = Triple(Lib.albums, Lib.all, Lib.ready); val gb = listOf(62.0, 38.0, 27.0, 14.0, 7.0, 4.0); val some = listOf("Camera", "WhatsApp", "Videos", "Screenshots", "Family", "Download").mapIndexed { i, n -> Album("${i + 1}", n, null, listOf(media(i + 1, "$n.jpg", 1000).apply { size = (gb[i] * 1e9).toLong() })) }
        val then = (1..9).map { i -> media(i, "d$i.jpg", java.util.Calendar.getInstance().apply { add(java.util.Calendar.YEAR, if (i < 7) -1 else -4) }.timeInMillis - i * 1000) }
        give("albums", some); give("all", then); give("ready", true); try { page("Space", SpacePage(a)); page("Day", DayPage(a)) } finally { give("albums", was.first); give("all", was.second); give("ready", was.third) }
        Lock.set("1234"); sheet("sheet-lock", AlbumLock.ask(a, Album("7", "Family", File("/x"), listOf(m)))!!); sheet("sheet-guest", Guest.ask(a, List(12) { m })); Api.sp.edit().remove("pin_sum").commit() }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class, qualifiers = "w384dp-h832dp-xhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class NewTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    @Before fun begin() { Api.init(c); Api.sp.edit().clear().commit(); restyle(c) }
    private fun at(y: Int, m: Int, d: Int, h: Int = 12, i: Int = 0, s: Int = 0) = Calendar.getInstance().run { clear(); set(y, m - 1, d, h, i, s); timeInMillis }

    @Test fun datesInNames() { assertEquals(at(2016, 5, 14, 10, 15, 0), DateName.of("IMG_20160514_101500.jpg")); assertEquals(at(2019, 3, 2), DateName.of("IMG-20190302-WA0007.jpg")); assertEquals(at(2024, 12, 31, 23, 59, 58), DateName.of("Screenshot_2024-12-31-23-59-58.png")); assertNull(DateName.of("DSC_0042.jpg")); assertNull(DateName.of("20269941.jpg"))
        val t = at(2026, 1, 1); assertNull("a picture that says its own day is believed", DateName.better("IMG-20160514-WA0001.jpg", t, true)); assertEquals(at(2016, 5, 14), DateName.better("IMG-20160514-WA0001.jpg", t, false)); assertEquals("1970 is never right", at(2016, 5, 14), DateName.better("IMG-20160514-WA0001.jpg", 0, true)); assertNull("the same day is fine", DateName.better("IMG-20160514-WA0001.jpg", at(2016, 5, 14, 20), false)) }
    /** Android's list knows nothing of this file here, so the date cannot be proven right: then everything must be as it was */
    @Test fun aDoubtfulDateGoesBack() { val f = File(c.filesDir, "IMG-20160514-WA0001.jpg"); f.outputStream().use { Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }; val old = at(2026, 1, 1); f.setLastModified(old); val was = f.readBytes(); val m = Media().apply { path = f.path; name = f.name; taken = old; modified = old / 1000; uri = Uri.parse("content://media/external/images/media/5") }
        var r: Safe.Result? = null; val th = Thread { r = Dates.apply(c, listOf(Dates.Want(m, at(2016, 5, 14)))) { } }.apply { start() }; var n = 0; while (th.isAlive && n++ < 600) { Thread.sleep(20); shadowOf(Looper.getMainLooper()).idle() }
        assertEquals(0, r!!.done); assertEquals(old, f.lastModified()); assertArrayEquals(was, f.readBytes()); assertEquals("the old date is written down", 1, Dates.rounds(c)) }

    @Test fun aLeaningLineIsSeen() { fun lean(deg: Float): FloatArray { val b = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888); val v = Canvas(b); v.drawColor(Color.LTGRAY); v.rotate(deg, 200f, 150f); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.DKGRAY }; v.drawRect(-300f, 170f, 700f, 600f, p); p.color = Color.WHITE; v.drawRect(60f, 60f, 130f, 170f, p); val px = IntArray(120_000); b.getPixels(px, 0, 400, 0, 0, 400, 300); return FloatArray(px.size) { (px[it] shr 8 and 255).toFloat() } }
        for (d in listOf(-9f, -3f, 0f, 4f, 6f)) { val r = Tilt.of(lean(d), 400, 300); assertEquals("leans $d", -d, r.turn, 0.6f); assertTrue(r.sure > StraightPage.SURE) }; assertEquals("a plain wall says nothing", 0f, Tilt.of(FloatArray(120_000) { 120f }, 400, 300).turn, 0f)
        val o = StraightPage.cut(Bitmap.createBitmap(1000, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }, 6f); for ((x, y) in listOf(1 to 1, o.width - 2 to 1, 1 to o.height - 2, o.width - 2 to o.height - 2)) assertEquals("no empty corner", Color.RED, o.getPixel(x, y)); assertTrue(o.width in 700..999) }

    @Test fun passportSizes() { for (s in PassportMath.SIZES) { for (i in 0 until PassportMath.COPIES) { val (x, y) = PassportMath.place(s, i); assertTrue(x >= 5 && y >= 5 && x + s.w <= A4.W - 5 && y + s.h <= A4.H - 5); for (k in 0 until i) { val (u, v) = PassportMath.place(s, k); assertTrue("${s.name}: $i over $k", x >= u + s.w || u >= x + s.w || y >= v + s.h || v >= y + s.h) } }
        val f = PassportMath.frame(s, 400f, 500f, 300f, 370f); val chin = (870 - f[1]) / f[2]; val crown = (870 - 370 * 1.36f - f[1]) / f[2]; assertEquals(s.head, (chin - crown) / s.h, 0.01f); assertTrue(crown > 1 && chin < s.h - 3) } }
    @Test fun paperIsTrue() { val b = A4.bitmap(254) { it.drawRect(10f, 10f, 60f, 20f, Paint()) }; assertEquals(2100, b.width); assertEquals(2970, b.height); assertEquals("50 mm are 50 mm", 500, (0 until 2100).count { b.getPixel(it, 150) == Color.BLACK }) }

    @Test fun placeOfErasing() { val r = Filler.around(Rect(10, 10, 60, 60), 4000, 3000); assertEquals(Rect(0, 0, 512, 512), r); val q = Filler.around(Rect(1000, 1000, 1900, 1400), 4000, 3000); assertEquals(1800, q.width()); assertEquals(1800, q.height()); assertTrue(q.contains(1000, 1000, 1900, 1400)); assertEquals(Rect(0, 0, 300, 200), Filler.around(Rect(5, 5, 250, 190), 300, 200)) }

    @Test fun oneFaceInManyMoments() { val rnd = kotlin.random.Random(4); fun any(): FloatArray { return FaceMath.unit(FloatArray(128) { rnd.nextFloat() - 0.5f }) }; val a = any(); val b = any(); fun got(v: FloatArray, w: Float, t: Long): FaceReader.Got { return FaceReader.Got(FaceAt(0.1f, 0.1f, w, w, 0.9f, FloatArray(10)), v, t) }
        val l = ArrayList<FaceReader.Got>(); for (g in listOf(got(a, 0.1f, 1), got(b, 0.2f, 1), got(a, 0.3f, 2), got(a, 0.2f, 3))) People.once(l, g); assertEquals(2, l.size); assertEquals("the clearest moment stays", 2L, l[0].at); for (ms in listOf(900L, 20_000L, 100_000L, 7_200_000L)) { val m = People.moments(ms); assertTrue(m.size in 2..10 && m == m.sorted() && m.first() > 0 && m.last() < ms) } }
    /** names and people from before the update stay, and the new column is there */
    @Test fun oldFacesStay() { c.deleteDatabase("old.db"); val d = c.openOrCreateDatabase("old.db", 0, null); d.execSQL("CREATE TABLE pics(uri TEXT PRIMARY KEY, name TEXT, size INTEGER, gone INTEGER DEFAULT 0)"); d.execSQL("CREATE TABLE faces(id INTEGER PRIMARY KEY, uri TEXT, x REAL, y REAL, w REAL, h REAL, score REAL, v BLOB, person INTEGER)"); d.execSQL("CREATE TABLE people(id INTEGER PRIMARY KEY, name TEXT DEFAULT '', hidden INTEGER DEFAULT 0, sum BLOB, n INTEGER DEFAULT 0)"); d.execSQL("CREATE TABLE nots(face INTEGER, person INTEGER, PRIMARY KEY(face, person))"); d.execSQL("CREATE TABLE apart(a INTEGER, b INTEGER, PRIMARY KEY(a, b))"); d.execSQL("CREATE TABLE byhand(uri TEXT, person INTEGER, PRIMARY KEY(uri, person))")
        val v = FaceMath.unit(FloatArray(128) { (it % 7) - 3f }); d.execSQL("INSERT INTO people VALUES(1,'Father',0,?,1)", arrayOf<Any>(FaceMath.pack(v))); d.execSQL("INSERT INTO pics VALUES('content://media/external/images/media/4','a.jpg',9,0)"); d.execSQL("INSERT INTO faces VALUES(1,'content://media/external/images/media/4',0,0,0.2,0.2,0.9,?,1)", arrayOf<Any>(FaceMath.pack(v))); d.version = 2; d.close()
        val f = FaceDb(c, "old.db"); f.put("content://media/external/video/media/8", "v.mp4", 50, listOf(FaceReader.Got(FaceAt(0.1f, 0.1f, 0.3f, 0.3f, 0.9f, FloatArray(10)), v, 4200))); assertEquals("Father", f.who[1]!!.name); val l = ArrayList<Pair<Long, FaceDb.Shot>>(); f.all { p, s, _ -> l += p to s }; assertEquals(listOf(1L, 1L), l.map { it.first }); val s = l.first { it.second.video }.second; assertEquals(4200L, s.time); assertEquals(8L, s.media); f.close() }

    @Test fun thisDay() { val now = at(2026, 12, 27, 21); fun m(i: Int, t: Long, f: String = "DCIM/Camera/"): Media { return Media().apply { id = i.toLong(); taken = t; folder = f; name = "p$i.jpg"; bucket = 3 } }; val l = listOf(m(1, at(2026, 12, 27, 8)), m(2, at(2025, 12, 27, 23, 50)), m(3, at(2025, 12, 28, 0, 5)), m(4, at(2019, 12, 27, 1)), m(5, at(2019, 12, 27, 2), "Pictures/Screenshots/"), m(6, 0)); assertEquals(listOf(2L, 4L), OnThisDay.list(l, now).map { it.id }) }
    @Test fun sizesInWords() { assertEquals("152 GB", SpacePage.words(152_000_000_000)); assertEquals("2.5 GB", SpacePage.words(2_500_000_000)); assertEquals("48 MB", SpacePage.words(48_000_000)) }

    @Test fun guestSeesNothingElse() { org.robolectric.shadows.ShadowEnvironment.addExternalDir("phone"); shadowOf(RuntimeEnvironment.getApplication()).declareComponentUnbindable(android.content.ComponentName(c, MusicService::class.java)); Notes.init(c); Recent.init(c); Api.sp.edit().putBoolean("guest_on", true).putString("guest_ids", "1,2").commit(); Lock.watch(RuntimeEnvironment.getApplication()); val h = Robolectric.buildActivity(HomeActivity::class.java, android.content.Intent(android.content.Intent.ACTION_MAIN)).setup(); val i = shadowOf(h.get()).nextStartedActivity; assertEquals(GuestActivity::class.java.name, i?.component?.className); h.pause().stop().destroy()
        val g = Robolectric.buildActivity(GuestActivity::class.java).setup(); repeat(5) { Thread.sleep(20); shadowOf(Looper.getMainLooper()).idle() }; g.get().onBackPressedDispatcher.onBackPressed(); assertFalse("Back does not leave", g.get().isFinishing); assertTrue(Guest.on); g.pause().stop().destroy(); Api.sp.edit().clear().commit() }

    @Test fun voiceParts() { fun wav(n: String, k: Int, v: Int): File { val f = File(c.filesDir, n); val b = java.nio.ByteBuffer.allocate(44 + k * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN); b.put("RIFF".toByteArray()).putInt(36 + k * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(24000).putInt(48000).putShort(2).putShort(16).put("data".toByteArray()).putInt(k * 2); repeat(k) { b.putShort(v.toShort()) }; f.writeBytes(b.array()); return f }
        val o = File(c.filesDir, "o.wav"); bd.shad.voice.PhoneVoice.join(listOf(wav("a.wav", 100, 5), wav("b.wav", 33, 9)), o); assertEquals(44L + 266, o.length()); assertEquals(true, bd.shad.voice.PhoneVoice.woman("bn-in-x-bnf-local")); assertEquals(false, bd.shad.voice.PhoneVoice.woman("bn-bd-x-ban-local")); assertEquals(true, bd.shad.voice.PhoneVoice.woman("en-US-SMTf00")); assertNull(bd.shad.voice.PhoneVoice.woman("en-US-language"))
        val e = bd.shad.voice.Eleven; assertEquals(e.MODEL_V4, e.modelFor("আমি", e.MODEL_V4)); assertEquals(e.MODEL_V3, e.modelFor("আমি", e.MODEL_FLASH)); assertEquals(e.MODEL_V2, e.modelFor("Hello", e.MODEL_V2)) }
}
