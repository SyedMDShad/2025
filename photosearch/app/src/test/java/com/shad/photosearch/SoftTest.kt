package com.shad.photosearch

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import com.shad.syed.core.Api
import com.shad.syed.core.AppTheme
import com.shad.syed.core.Screen
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The soft styles: who gets them, and a picture of the main pages in each. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class, qualifiers = "w412dp-h915dp-xhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class SoftTest {
    private data class Four(val name: String, val look: String, val mode: Int, val boxes: Boolean)
    private fun rest() { repeat(8) { Thread.sleep(30); shadowOf(Looper.getMainLooper()).idle() } }
    @Test fun once() { val c = RuntimeEnvironment.getApplication(); Api.init(c); val sp = Api.sp
        sp.edit().clear().putString("look_id", "bangladesh").putInt("look_mode", Looks.DARK).putInt("look_v", 3).putInt("columns", 5).commit(); restyle(c); assertEquals("soft-false", AppTheme.look!!.let { "${it.id}-${it.dark}" }); assertFalse(AppTheme.look!!.lens); assertEquals("3 in a row for everybody, once", 3, Opt.columns); sp.edit().putInt("columns", 5).commit(); restyle(c); assertEquals("a later choice stays", 5, Opt.columns)
        for (id in listOf("glass", "midnight", "neon")) { sp.edit().putString("look_id", id).putInt("look_mode", Looks.DARK).putInt("look_v", 4).putInt("columns", 5).commit(); restyle(c); assertEquals("soft-false", AppTheme.look!!.let { "${it.id}-${it.dark}" }); assertEquals(5, sp.getInt("columns", 0)) }
        sp.edit().putString("look_id", "softglass").putInt("look_mode", Looks.DARK).putInt("look_v", 4).commit(); restyle(c); assertTrue(AppTheme.look!!.lens && AppTheme.look!!.dark); assertTrue(Looks.glass); Looks.glass = false; restyle(c); assertFalse(AppTheme.look!!.lens)
        for (id in Looks.ids) { sp.edit().putString("look_id", id).putInt("look_mode", Looks.PHONE).commit(); restyle(c); assertEquals("a new choice stays", id, AppTheme.look!!.id); assertEquals(Looks.PHONE, Looks.mode()) }
        assertEquals(listOf("soft", "softglass"), Looks.ids)
        sp.edit().clear().commit(); restyle(c); assertEquals("soft", AppTheme.look!!.id); assertFalse(AppTheme.look!!.dark) }
    @Test fun drawn() { org.robolectric.shadows.ShadowEnvironment.addExternalDir("phone"); val app = RuntimeEnvironment.getApplication(); Api.init(app); Notes.init(app); Recent.init(app); shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, MusicService::class.java)); val out = File("build/pictures").apply { mkdirs() }
        bd.shad.skin.Skin.ask = ::skinOf; for ((id, look, mode, boxes) in listOf(Four("white", "soft", Looks.LIGHT, true), Four("dark", "soft", Looks.DARK, true), Four("bigfont", "soft", Looks.LIGHT, true))) { RuntimeEnvironment.setFontScale(if (id == "bigfont") 1.3f else 1f); Api.sp.edit().clear().putInt("look_v", 4).putString("look_id", look).putInt("look_mode", mode).commit(); restyle(app)
            val h = Robolectric.buildActivity(HomeActivity::class.java, Intent(Intent.ACTION_MAIN)).setup(); rest(); val a = h.get(); val v = a.window.decorView
            fun shot(n: String) { rest(); val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); b.eraseColor(0); v.draw(Canvas(b)); File(out, "$id-$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            fun page(n: String, s: Screen) { a.open(n, s); shot(n.lowercase().replace(" ", "-")); a.pop() }
            fun sheet(n: String, s: Sheet) { rest(); val w = s.d.window!!.decorView; val b = Bitmap.createBitmap(w.width.coerceAtLeast(1), w.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888); w.draw(Canvas(b)); b.eraseColor(0x55000000); w.draw(Canvas(b)); File(out, "$id-$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; s.close() }
            fun some(): Sheet { val no = { }; return Sheet(a, "IMG_20261227.jpg", "3.2 MB").apply { part("Picture", Boxes.ink("Photo"), Triple("edit", "Edit", no), Triple("erase", "Erase", no), Triple("level", "Straighten", no), Triple("twotimes", "Before, after", no), Triple("idcard", "ID page", no), Triple("image", "Set as", no), Triple("print", "Print", no)); part("File", Boxes.ink("Audio"), Triple("moveto", "Move or copy", no), Triple("rename", "Rename", no), Triple("lock", "Hide", no), Triple("calendar", "Fix date", no)); part("Send", com.shad.syed.core.Ui.accent, listOf(Sheet.Do("playring", "Slideshow", act = no), Sheet.Do("cloud", "Google Photos", act = no), Sheet.Do("upload", "Drive", act = no), Sheet.Do("share", "Other apps", act = no), Sheet.Do("secure", SendOut.SECURE, SendOut.SAMSUNG, no))) }.show() }
            sheet("sheet-more", some())
            fun came(n: String, z: Long, m: String): Arrive.One { return Arrive.One(android.net.Uri.parse("content://no/$n"), n, z, m) }
            val pic = came("IMG_20261227.jpg", 3_200_000, "image/jpeg"); val film = came("Trip to the lake.mp4", 48_000_000, "video/mp4"); for ((n, l) in listOf("picture" to listOf(pic), "video" to listOf(film), "sound" to listOf(came("Song.mp3", 4_000_000, "audio/mpeg")), "paper" to listOf(came("Bill.pdf", 200_000, "application/pdf")), "many" to listOf(pic, film, pic))) sheet("came-$n", Arrive.sheet(a, l, true).show())
            GridPage.normal(a) { }.last().act(listOf(1, 2, 3).map { Media().also { m -> m.id = it.toLong(); m.mime = "image/jpeg"; m.size = 3_200_000; m.uri = android.net.Uri.EMPTY } }); rest(); org.robolectric.shadows.ShadowDialog.getLatestDialog().let { d -> val w = d.window!!.decorView; val b = Bitmap.createBitmap(w.width.coerceAtLeast(1), w.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888); w.draw(Canvas(b)); b.eraseColor(0x55000000); w.draw(Canvas(b)); File(out, "$id-sheet-chosen.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; d.dismiss() }
            sheet("sheet-order", Sheet(a, "Order").apply { box.addView(tiles(a, choice(a, "clock", "Newest", true) { }, choice(a, "calendar", "Oldest", false) { }, choice(a, "sort", "Biggest", false) { })); row("calendar", "Go to a date") { }; row("folder", "Choose folders", "Turn any folder on or off here") { } }.show())
            page("Files", FilesPage(a)); page("Clean", CleanPage(a)); page("Share", SharePage(a)); page("Paper", PaperPage(a)); page("Clean voice", HushPage(a)); page("Films", OnlinePage(a)); page("Music", MusicPage(a)); page("Power", PowerPage(a))
            for ((k, _) in Tops.ALL) { a.open("Appearance", LookPage(a)); Tops.now = k; a.pop(); rest(); shot("top-$k") }; a.open("Appearance", LookPage(a)); Tops.now = Tops.TILES; a.pop(); shot("photos"); page("Settings", SettingsPage(a)); page("Appearance", LookPage(a)); page("Viewing", OptPage(a, "Viewing")); page("Search", SearchPage(a)); page("Capture", CapturePage(a)); page("Tools", ToolsTab(a)); page("Albums", AlbumsTab(a)); page("Arrange", ArrangePage(a, "tools")); page("Notes", NotesPage(a)); page("App icon", FacePage(a)); page("Private", OptPage(a, "Private")); NewShots(a).draw({ n, p -> page(n, p) }, { n, x -> sheet(n, x) }); SensShots(a).draw({ n, p -> page(n, p) }, { n, x -> sheet(n, x) }); org.robolectric.shadows.ShadowDialog.getLatestDialog().let { d -> val w = d.window!!.decorView; val b = Bitmap.createBitmap(w.width.coerceAtLeast(1), w.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888); w.draw(Canvas(b)); b.eraseColor(0x55000000); w.draw(Canvas(b)); File(out, "$id-sheet-sensitive.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; d.dismiss() }; page("Sound", object : Screen { override val view = com.shad.syed.core.scroll(a, com.shad.syed.core.Ui.card(a).apply { addView(android.widget.SeekBar(a).apply { max = 100; progress = 45; com.shad.syed.core.Soft.seek(this) }); addView(com.shad.syed.core.Ui.button(a, "Delete") { }.apply { background = com.shad.syed.core.Ui.badBg(a) }) }) })
            EarBars(a) { }.let { e -> e.measure(android.view.View.MeasureSpec.makeMeasureSpec(760, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(472, android.view.View.MeasureSpec.EXACTLY)); e.layout(0, 0, 760, 472); val m = Bitmap.createBitmap(760, 472, Bitmap.Config.ARGB_8888); m.eraseColor(AppTheme.look!!.card1); e.draw(Canvas(m)); File(out, "$id-ear.png").outputStream().use { m.compress(Bitmap.CompressFormat.PNG, 100, it) } }   // it moves all the time, so it is never put into a window here
            val k = Robolectric.buildActivity(LockActivity::class.java, Intent().putExtra("mode", "new")).setup(); rest(); k.get().window.decorView.let { w -> val b = Bitmap.createBitmap(w.width, w.height, Bitmap.Config.ARGB_8888); w.draw(Canvas(b)); b.eraseColor(0); w.draw(Canvas(b)); File(out, "$id-pin.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }; k.pause().stop().destroy(); h.pause().stop().destroy()
            for ((n, x) in listOf("voice" to Intent(), "tool" to Intent().putExtra("tool", Tools.COMPRESS))) { @Suppress("UNCHECKED_CAST") val t = Robolectric.buildActivity(Class.forName(if (n == "tool") "com.shad.photosearch.ToolActivity" else "bd.shad.${n.substringBefore('-')}.MainActivity") as Class<android.app.Activity>, x).setup(); rest(); rest(); t.get().window.decorView.let { w -> val b = Bitmap.createBitmap(w.width, w.height, Bitmap.Config.ARGB_8888); w.draw(Canvas(b)); b.eraseColor(0); w.draw(Canvas(b)); File(out, "$id-$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }; t.pause().stop().destroy() } } }
}
