package com.shad.photosearch

import android.content.Context
import android.graphics.*
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** the lines of the drawn face in face.webp, as the finder would give them, in parts of the picture; the order is mixed on purpose */
fun drawnHead(): Head { fun l(vararg v: Float) = FloatArray(v.size) { v[it] / (if (it % 2 == 0) 300f else 400f) }
    val oval = FloatArray(72); for (i in 0 until 36) { val t = Math.toRadians(i * 10.0 - 90); val y = 173 + 89 * Math.sin(t); val k = if (y > 173) 1 - 0.28 * Math.pow((y - 173) / 89, 2.0) else 1.0; oval[i * 2] = ((150 + 62 * k * Math.cos(t)) / 300).toFloat(); oval[i * 2 + 1] = (y / 400).toFloat() }
    fun eye(x: Float, s: Float) = l(x - 15 * s, 164f, x, 154.5f, x + 15.5f * s, 163f, x, 168.5f, x - 8 * s, 156.5f, x + 8 * s, 156f, x + 8 * s, 167.5f, x - 8 * s, 167.5f)
    fun brow(x: Float) = l(x - 18, 144f, x, 141f, x + 18, 144f)
    return Head(oval, eye(179f, -1f), eye(121f, 1f), brow(179f), brow(121f), l(126f, 228.5f, 138f, 224.5f, 150f, 225.5f, 162f, 224.5f, 174f, 228.5f), l(128f, 229f, 150f, 232f, 172f, 229f), l(172f, 229.2f, 150f, 232.4f, 128f, 229.2f), l(172f, 230f, 164f, 241f, 150f, 245f, 136f, 241f, 128f, 230f), l(137f, 206f, 150f, 211f, 163f, 206f), l(188f, 190f), l(112f, 190f)) }

/** The pages of the camera, and the makeup on a drawn face, for SoftTest to draw. */
class CameraShots(private val a: MainActivity) { private fun face() = CameraShots::class.java.getResourceAsStream("/face.webp")!!.use { BitmapFactory.decodeStream(it) }.copy(Bitmap.Config.ARGB_8888, true)
    fun draw(page: (String, Screen) -> Unit) { page("Camera pack", PackPage(a))
        fun booth(name: String, s: Style = Style(), f: (Booth) -> Unit) = page(name, object : Screen { override val view = FrameLayout(a).apply { setBackgroundColor(0xFF6F665E.toInt()); val b = Booth(a, s, { null }, { }, { }) { }; val low = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(b.buttons, LinearLayout.LayoutParams(-1, -2)); addView(b.bar, LinearLayout.LayoutParams(-1, -2)); addView(b.sheet, LinearLayout.LayoutParams(-1, -2)) }; addView(low, FrameLayout.LayoutParams(-1, -2, android.view.Gravity.BOTTOM)); addView(b.big, FrameLayout.LayoutParams(-1, Ui.dp(a, 540), android.view.Gravity.BOTTOM)); f(b) } })
        booth("Cam closed") { }; booth("Cam filters", Style("Peach Light")) { it.show(0) }; booth("Cam beauty") { it.show(1) }; booth("Cam makeup") { it.show(2) }; booth("Cam stickers", Style(sticker = "Flower band")) { it.show(3) }; booth("Cam all filters") { it.show(0); it.full(true) }; booth("Cam all beauty") { it.show(1); it.full(true) }
        // makeup and stickers where they really land
        val l = Pack.makes(a) + listOf(Make(lip = Make.LIPS[2].second, blush = Make.CHEEKS[0].second, shadow = Make.EYES[0].second, liner = 3, glit = true, force = 1f), Make(shadow = Make.EYES[6].second, liner = 4)); val pics = l.map { m -> face().also { b -> val h = drawnHead().map { x, y -> PointF(x * b.width, y * b.height) }; val (s, r) = Makeup.sheet(h, m, 700, null)!!; Canvas(b).drawBitmap(s, null, r, Paint(Paint.FILTER_BITMAP_FLAG)) } } + Pack.stickers(a).take(2).map { s -> face().also { b -> s.draw(Canvas(b), Pack.art(a, s, 600)!!, FaceMap(emptyList(), drawnHead()).on(b.width.toFloat(), b.height.toFloat()), b.width.toFloat(), b.height.toFloat()) } }
        page("Cam faces", object : Screen { override val view = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; for (r in pics.chunked(3)) addView(LinearLayout(a).apply { for (b in r) addView(ImageView(a).apply { setImageBitmap(b); scaleType = ImageView.ScaleType.CENTER_CROP }, LinearLayout.LayoutParams(0, Ui.dp(a, 190), 1f)) }) } }) }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
class CameraTest { private val c: Context get() = RuntimeEnvironment.getApplication()
    @Before fun begin() { Api.init(c); Api.sp.edit().clear().commit() }

    @Test fun whatComesWithTheApp() { val l = Pack.looks(c); assertEquals(22, l.size); assertEquals(4, Pack.makes(c).size); assertEquals(4, Pack.stickers(c).size); assertEquals(50, Pack.others(c, "looks").size); val all = l.map { it.name to it.group } + Pack.others(c, "looks"); assertEquals(72, all.map { it.first }.distinct().size); assertTrue(all.count { it.second == "USA" } >= 10); assertTrue(all.count { it.second == "Korean" } >= 10)
        for (s in all.map { it.first } + Pack.makes(c).map { it.name } + Pack.others(c, "makeup").map { it.first } + Make.LIPS.map { it.first } + Make.CHEEKS.map { it.first } + Style.TOOLS.map { it.name }) assertFalse(s, Regex("fair|white\\b|dark|skin|tan\\b|black|brown|nude", RegexOption.IGNORE_CASE).containsMatchIn(s) && s != "Whiten teeth" && s != "Warm brown" && s != "Soft nude")
        for ((n, _) in all) assertNotNull(n, Pack.face(c, "f", n)); for (n in Pack.makes(c).map { it.name } + Pack.others(c, "makeup").map { it.first }) assertNotNull(n, Pack.face(c, "m", n)); for (n in Pack.stickers(c).map { it.name } + Pack.others(c, "stickers").map { it.first }) assertNotNull(n, Pack.face(c, "s", n)); for (s in Pack.stickers(c)) assertTrue(Pack.art(c, s, 600)!!.width in 600..1470) }
    @Test fun thePackIsUnpackedWholeOrNotAtAll() { fun zip(vararg n: String) = ByteArrayInputStream(ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { z -> for (x in n) { z.putNextEntry(ZipEntry(x)); z.write(x.toByteArray()) } } }.toByteArray())
        val to = File(c.filesDir, "try/1"); Pack.unpack(zip("looks.json", "s/fox.webp"), to); assertEquals("s/fox.webp", File(to, "s/fox.webp").readText())
        for (bad in listOf("../evil.json", "s/../../evil.json", "/etc/evil.json", "s/evil.sh")) { try { Pack.unpack(zip("looks.json", bad), to); fail(bad) } catch (_: IllegalStateException) { } catch (_: java.util.zip.ZipException) { }; assertTrue("what was there stays", File(to, "s/fox.webp").isFile) } }
    @Test fun aStyleComesBack() { val s = Style("Cali Sun", 0.6f, make = Make(5, 6, 7, 3, true, 0.4f, "Bride"), sticker = "Bunny"); s.beauty[Style.CHIN] = -0.5f; val t = Style.of(s.json().toString()); assertEquals("Cali Sun", t.look); assertEquals(0.6f, t.strength, 0.001f); assertEquals(-0.5f, t.beauty[Style.CHIN], 0.001f); assertEquals(s.make, t.make); assertEquals("a sticker does not wait for the next time", "", t.sticker); assertTrue(Style.of("nonsense").plain); assertTrue(Style().plain) }
    @Test fun theLinesOfAFace() { val h = drawnHead().map { x, y -> PointF(x * 300, y * 400) }; assertEquals(1f, h.ux, 0.01f); assertEquals(121f, h.eyes[0].x, 1.5f); assertEquals(179f, h.eyes[1].x, 1.5f); assertEquals(150f, h.mouth.x, 1f); assertEquals(124f, h.wide, 1.5f)
        val s = Style().apply { beauty.fill(1f) }; val p = h.pushes(s); assertTrue(p.size in 12..16); for (x in p) assertTrue(x.r > 0 && kotlin.math.hypot(x.dx, x.dy) < x.r * 0.4f)
        // a head that lies on its side has the same face
        val q = drawnHead().map { x, y -> PointF(400 - y * 400, x * 300) }; assertEquals(0f, q.ux, 0.01f); assertEquals(1f, q.uy, 0.01f); assertEquals(h.wide, q.wide, 0.5f); assertEquals(h.mouth.hw, q.mouth.hw, 0.5f); assertEquals(p.size, q.pushes(s).size)
        val b = Makeup.sheet(h, Make(lip = 0xFFBA1828.toInt(), force = 1f), 400, null)!!; val at = b.first.getPixel(((150 - b.second.left) / b.second.width() * 400).toInt(), ((239 - b.second.top) / b.second.height() * 400).toInt()); assertTrue("the lips are red", Color.alpha(at) > 120 && Color.red(at) > 2 * Color.green(at)); assertNull(Makeup.sheet(h, Make(), 400, null)) }

    /** a small picture that was turned or mirrored wrong is found, and a right one is left alone */
    @Test fun theRightWayUp() { val n = Upright.N; val b = Bitmap.createBitmap(192, 144, Bitmap.Config.ARGB_8888); val cv = Canvas(b); val p = Paint(); cv.drawColor(0xFF88AADD.toInt()); p.color = 0xFF335522.toInt(); cv.drawRect(0f, 96f, 192f, 144f, p); p.color = 0xFFFFEE99.toInt(); cv.drawCircle(150f, 32f, 20f, p); p.color = 0xFF552211.toInt(); cv.drawRect(20f, 50f, 60f, 110f, p); val real = Upright.grey(b); assertEquals(n * n, real.size)
        for (k in 0 until 8) { val wrong = Upright.turned(b, k); val turn = Upright.best(real, Upright.grey(wrong)); val right = Upright.turned(wrong, turn); assertEquals("turn $k", b.width, right.width); val d = Upright.grey(right); assertTrue("turn $k gives $turn", real.indices.map { kotlin.math.abs(real[it] - d[it]) }.average() < 6) }; assertEquals(0, Upright.best(real, real)); assertEquals("nothing to tell them apart", 0, Upright.best(IntArray(n * n) { 90 }, IntArray(n * n) { 91 })) }
}
