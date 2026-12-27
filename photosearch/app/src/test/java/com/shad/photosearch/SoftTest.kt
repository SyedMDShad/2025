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
        sp.edit().clear().putString("look_id", "bangladesh").putInt("look_mode", Looks.DARK).putInt("look_v", 3).putInt("columns", 5).commit(); restyle(c); assertEquals("soft-false", AppTheme.look!!.let { "${it.id}-${it.dark}" }); assertFalse(AppTheme.look!!.lens); assertEquals("other choices stay", 5, sp.getInt("columns", 0))
        for (id in Looks.ids) { sp.edit().putString("look_id", id).putInt("look_mode", Looks.PHONE).commit(); restyle(c); assertEquals("a new choice stays", id, AppTheme.look!!.id); assertEquals(Looks.PHONE, Looks.mode()) }
        assertTrue(Looks.ids.containsAll(listOf("glass", "bangladesh", "midnight", "neon")))
        sp.edit().clear().commit(); restyle(c); assertEquals("soft", AppTheme.look!!.id); assertFalse(AppTheme.look!!.dark); assertTrue(Boxy.on) }
    @Test fun drawn() { org.robolectric.shadows.ShadowEnvironment.addExternalDir("phone"); val app = RuntimeEnvironment.getApplication(); Api.init(app); Notes.init(app); Recent.init(app); shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, MusicService::class.java)); val out = File("build/pictures").apply { mkdirs() }
        bd.shad.skin.Skin.ask = ::skinOf; for ((id, look, mode, boxes) in listOf(Four("white", "soft", Looks.LIGHT, true), Four("dark", "soft", Looks.DARK, true), Four("neon", "neon", Looks.DARK, true), Four("before", "soft", Looks.LIGHT, false))) { Api.sp.edit().clear().putInt("look_v", 4).putString("look_id", look).putInt("look_mode", mode).putBoolean(Boxy.KEY, boxes).commit(); restyle(app)
            val h = Robolectric.buildActivity(HomeActivity::class.java, Intent(Intent.ACTION_MAIN)).setup(); rest(); val a = h.get(); val v = a.window.decorView
            fun shot(n: String) { rest(); val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); b.eraseColor(0); v.draw(Canvas(b)); File(out, "$id-$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            fun page(n: String, s: Screen) { a.open(n, s); shot(n.lowercase().replace(" ", "-")); a.pop() }
            fun sheet(n: String, s: Sheet) { rest(); val w = s.d.window!!.decorView; val b = Bitmap.createBitmap(w.width.coerceAtLeast(1), w.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888); w.draw(Canvas(b)); b.eraseColor(0x55000000); w.draw(Canvas(b)); File(out, "$id-$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; s.close() }
            sheet("sheet-more", Sheet(a, "IMG_20261227.jpg", "3.2 MB").apply { row("print", "Print") { }; row("image", "Set as profile picture") { }; row("wall", "Set as wallpaper") { }; row("folder", "Move to an album") { }; row("clone", "Copy to an album") { }; row("doc", "Rename") { }; row("lock", "Hide") { }; row("play", "Slideshow") { }; row("cloud", "Send to Google Photos") { }; row("upload", "Upload to Drive", "Into a folder you choose") { }; row("share", "Open with another app") { }; row("trash", "Delete", "", com.shad.syed.core.Ui.bad) { } }.show())
            sheet("sheet-order", Sheet(a, "Order").apply { box.addView(tiles(a, choice(a, "clock", "Newest", true) { }, choice(a, "calendar", "Oldest", false) { }, choice(a, "sort", "Biggest", false) { })); row("calendar", "Go to a date") { }; row("folder", "Choose folders", "Turn any folder on or off here") { } }.show())
            page("Files", FilesPage(a)); page("Clean", CleanPage(a)); page("Share", SharePage(a)); page("Paper", PaperPage(a)); page("Clean voice", HushPage(a)); page("Films", OnlinePage(a)); page("Music", MusicPage(a)); page("Power", PowerPage(a))
            shot("photos"); page("Settings", SettingsPage(a)); page("Appearance", LookPage(a)); page("Viewing", OptPage(a, "Viewing")); page("Search", SearchPage(a)); page("Capture", CapturePage(a)); page("Tools", ToolsTab(a)); page("Albums", AlbumsTab(a)); page("Arrange", ArrangePage(a, "tools")); page("Notes", NotesPage(a)); page("App icon", FacePage(a)); page("Sound", object : Screen { override val view = com.shad.syed.core.scroll(a, com.shad.syed.core.Ui.card(a).apply { addView(android.widget.SeekBar(a).apply { max = 100; progress = 45; com.shad.syed.core.Soft.seek(this) }); addView(com.shad.syed.core.Ui.button(a, "Delete") { }.apply { background = com.shad.syed.core.Ui.badBg(a) }) }) })
            EarBars(a) { }.let { e -> e.measure(android.view.View.MeasureSpec.makeMeasureSpec(760, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(472, android.view.View.MeasureSpec.EXACTLY)); e.layout(0, 0, 760, 472); val m = Bitmap.createBitmap(760, 472, Bitmap.Config.ARGB_8888); m.eraseColor(AppTheme.look!!.card1); e.draw(Canvas(m)); File(out, "$id-ear.png").outputStream().use { m.compress(Bitmap.CompressFormat.PNG, 100, it) } }   // it moves all the time, so it is never put into a window here
            val k = Robolectric.buildActivity(LockActivity::class.java, Intent().putExtra("mode", "new")).setup(); rest(); k.get().window.decorView.let { w -> val b = Bitmap.createBitmap(w.width, w.height, Bitmap.Config.ARGB_8888); w.draw(Canvas(b)); b.eraseColor(0); w.draw(Canvas(b)); File(out, "$id-pin.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }; k.pause().stop().destroy(); h.pause().stop().destroy()
            for ((n, x) in listOf("voice" to Intent(), "cloud" to Intent(), "cloud-settings" to Intent().putExtra("tab", 3), "tool" to Intent().putExtra("tool", Tools.COMPRESS))) { if (n.startsWith("cloud")) cloud(app); @Suppress("UNCHECKED_CAST") val t = Robolectric.buildActivity(Class.forName(if (n == "tool") "com.shad.photosearch.ToolActivity" else "bd.shad.${n.substringBefore('-')}.MainActivity") as Class<android.app.Activity>, x).setup(); rest(); rest(); t.get().window.decorView.let { w -> val b = Bitmap.createBitmap(w.width, w.height, Bitmap.Config.ARGB_8888); w.draw(Canvas(b)); b.eraseColor(0); w.draw(Canvas(b)); File(out, "$id-$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }; t.pause().stop().destroy() } } }
    /** Cloud with a few files of its demo storage; this machine has no key store, so the list lives only in memory */
    private fun cloud(app: android.content.Context) { if (bd.shad.cloud.Vault.unlocked) return; app.getSharedPreferences("cloud_cloud", 0).edit().putBoolean("demo", true).putBoolean("grid", true).commit(); File(app.filesDir, "m/cloud").apply { mkdirs() }.resolve("vault.json").writeText(bd.shad.cloud.VaultHeader.create("123456", true).first.toString()); bd.shad.cloud.CloudPart.start(app); bd.shad.cloud.Vault.unlocked = true
        for (n in listOf("Family", "Madrasa papers", "Videos", "Eid 2026")) bd.shad.cloud.DemoTg.newFolder("", n) }
}
