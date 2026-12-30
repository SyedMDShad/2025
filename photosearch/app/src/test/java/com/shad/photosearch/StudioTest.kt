package com.shad.photosearch

import android.app.Activity
import android.content.Context
import android.content.Intent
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
import kotlin.math.abs

/** The new parts of 2.7: times by hand, stickers, drawing, blank clips, soundtracks and the third maker of voices. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class, qualifiers = "w384dp-h832dp-xhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    @Before fun begin() { Api.init(c); Api.sp.edit().clear().commit(); restyle(c) }
    private fun rest() { repeat(6) { Thread.sleep(20); shadowOf(Looper.getMainLooper()).idle() } }
    private fun keep(n: String, b: Bitmap) = File(File("build/pictures").apply { mkdirs() }, "white-$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    private fun shot(n: String, a: Activity) { rest(); val w = a.window.decorView; val b = Bitmap.createBitmap(w.width, w.height, Bitmap.Config.ARGB_8888); w.draw(Canvas(b)); b.eraseColor(0); w.draw(Canvas(b)); keep(n, b) }

    @Test fun times() { assertEquals(83_500, CutCard.parse("1:23.5")); assertEquals(83_500, CutCard.parse("83,5")); assertEquals(3_723_000, CutCard.parse("1:02:03")); for (x in listOf("", "a", "1:", "1.5:2", "1:2:3:4", ".")) assertEquals(x, -1, CutCard.parse(x)); for (t in listOf(0L, 900L, 83_500L, 3_723_400L)) assertEquals(t, CutCard.parse(CutCard.time(t)))
        val k = MediaTools.Clip().apply { dur = 60_000; start = 10_000; end = 25_000 }; assertEquals(15_000, CutCard.long_(k)); assertEquals(1, MediaTools.parts(k).size); k.out = true; assertEquals(45_000, CutCard.long_(k)); assertEquals(listOf(0L to 10_000L, 25_000L to 60_000L), MediaTools.parts(k).map { it[0] to it[1] }); k.start = 0; k.end = 60_000; assertEquals(0, MediaTools.parts(k).size)
        assertEquals(192, CutCard.RATES[CutCard.fits(4_800_000, 200_000, false)]); assertEquals(320, CutCard.RATES[CutCard.fits(90_000_000, 200_000, false)]) }
    @Test fun stickers() { val all = Stamp.GROUPS.flatMap { it.second }; assertEquals("no name twice", all.size, all.distinct().size); val sheet = Bitmap.createBitmap(1200, 1200, Bitmap.Config.ARGB_8888); val k = Canvas(sheet); k.drawColor(0xFF26282C.toInt()); var i = 0
        for (s in all.filter { !it.startsWith("d:") }) { val b = Stamp.picture(s, Color.YELLOW, 100f); assertEquals(100, b.width); if (!s.startsWith("e:")) { val px = IntArray(10_000); b.getPixels(px, 0, 100, 0, 0, 100, 100); assertTrue("$s is drawn", px.count { it ushr 24 > 40 } > 200) }; k.drawBitmap(b, 10f + i % 10 * 118, 10f + i / 10 * 118, null); i++ }; keep("stamps", sheet); for (s in all.filter { it.startsWith("d:") }) assertTrue(Stamp.day(s, c).isNotBlank()) }
    @Test fun filmKeepsThem() { val f = Film().apply { cuts += Cut.blank(0xFF14213D.toInt(), 0.5625f); cuts += Cut.blank(Color.WHITE, 0.5625f); words += Words("Heart", 0, 3000).also { it.art = "heart"; it.size = 0.3f }; words += Words("Drawing", 0, 3000).also { it.art = Pad.ART; it.ink = "[0.5,[-256,0.05,0.1,0.1,0.9,0.4]]"; it.size = 0.5f }; words += Words("Salam", 1000, 3000) }
        val g = Film.of(org.json.JSONObject(f.json().toString())); assertEquals(f.json().toString(), g.json().toString()); assertEquals(0xFF14213D.toInt(), Cut.colour(g.cuts[0].uri)); assertTrue(g.cuts[0].blank); assertEquals(0.5625f, g.aspect(), 0.01f); assertEquals("heart", g.words[0].art); val p = g.words[1].picture(1000); assertTrue(abs(p.width - 500) < 4 && abs(p.height - 250) < 4); assertEquals(0xFF14213D.toInt(), Cut.still(c, g.cuts[0].uri, 100).getPixel(3, 3))
        val old = org.json.JSONObject("""{"c":[],"w":[{"t":"Old","a":0,"b":900,"x":0.5,"y":0.5,"s":0.07,"c":-1}]}"""); assertEquals("", Film.of(old).words[0].art) }
    @Test fun soundtracks() { assertEquals(Tunes.ALL.size, Tunes.ALL.map { it.id }.distinct().size); val dir = File("../pack/tunes"); for (o in Tunes.ALL) { val f = File(dir, "${o.id}.m4a"); assertEquals(o.id, o.size, f.length()); assertEquals(o.id, o.sum, java.security.MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }) } }
    @Test fun turnsOfTwo() { val g = bd.shad.voice.Gemini; val s = bd.shad.voice.Say(g.MODELS[0].second, "Kore", 3, 1, 0, "", true, "Rahim", "Karim", "Puck"); val l = g.turns("Rahim: Salam\nhow are you\nkarim : Fine: thanks\nNote: later", "Rahim", "Karim"); assertEquals(listOf(0, 1), l.map { it.who }); assertEquals("Salam\nhow are you", l[0].text); assertEquals("Fine: thanks\nNote: later", l[1].text)
        val a = g.asks("Rahim: Salam\nKarim: Fine", s); assertEquals(1, a.size); val t = a[0].toString(); assertTrue(t, "multiSpeakerVoiceConfig" in t && "calm and soothing" in t && "speaking slowly" in t && "Rahim" !in t); val long = "এটি একটি বাক্য। ".repeat(1500); val one = g.asks(long, s.copy(two = false)); assertTrue(one.size in 5..9); assertTrue(one.all { "\"voice\":\"Kore\"" in it.toString() }) }
    @Test fun pages() { org.robolectric.shadows.ShadowEnvironment.addExternalDir("phone"); shadowOf(RuntimeEnvironment.getApplication()).declareComponentUnbindable(android.content.ComponentName(c, MusicService::class.java)); bd.shad.skin.Skin.ask = ::skinOf
        val f = Film().apply { cuts += Cut.blank(0xFF2F7BFF.toInt(), 0.5625f); words += Words("Heart", 0, 3000).also { it.art = "heart"; it.size = 0.4f; it.col = Color.WHITE; it.y = 0.4f }; words += Words("Salam", 0, 3000) }; assertTrue(Film.keep(c, f)); val s = Robolectric.buildActivity(StudioActivity::class.java, Intent().putExtra("draft", f.id)).setup(); rest(); val a = s.get(); shot("studio", a); a.panel("stamp"); shot("studio-stickers", a); a.panel("pad"); shot("studio-drawing", a); a.choose(-1, 0); shot("studio-sticker", a); a.choose(0, -1); a.panel("paint"); shot("studio-blank", a); s.pause().stop().destroy()
        val h = Robolectric.buildActivity(HomeActivity::class.java, Intent(Intent.ACTION_MAIN)).setup(); rest(); Tunes.pick(h.get()) { }; rest(); org.robolectric.shadows.ShadowDialog.getLatestDialog().let { d -> val w = d.window!!.decorView; val b = Bitmap.createBitmap(w.width.coerceAtLeast(1), w.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888); w.draw(Canvas(b)); keep("soundtracks", b); d.dismiss() }; h.pause().stop().destroy()
        val t = Robolectric.buildActivity(ToolActivity::class.java, Intent().putExtra("tool", Tools.AUDIO)).setup(); rest(); val x = t.get(); val m = MediaTools(x); val k = MediaTools.Clip().apply { uri = Uri.parse("content://no/1"); name = "Song.mp3"; dur = 213_400; start = 12_300; end = 95_000; bytes = 5_120_000; sound = true }; @Suppress("UNCHECKED_CAST") (MediaTools::class.java.getDeclaredField("clips").run { isAccessible = true; get(m) } as MutableList<MediaTools.Clip>).add(k); MediaTools::class.java.getDeclaredMethod("screen").run { isAccessible = true; invoke(m) }; shot("audio-editor", x); t.pause().stop().destroy()
        c.getSharedPreferences("voice_voice", 0).edit().putInt("way", 2).commit(); val v = Robolectric.buildActivity(bd.shad.voice.MainActivity::class.java).setup(); rest(); rest(); shot("voice-gemini", v.get()); v.pause().stop().destroy() }
}
