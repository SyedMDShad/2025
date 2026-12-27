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
    private fun rest() { repeat(8) { Thread.sleep(30); shadowOf(Looper.getMainLooper()).idle() } }
    @Test fun once() { val c = RuntimeEnvironment.getApplication(); Api.init(c); val sp = Api.sp
        sp.edit().clear().putString("look_id", "bangladesh").putInt("look_mode", Looks.LIGHT).putInt("look_v", 2).putInt("columns", 5).commit(); restyle(c); assertEquals("soft-true", AppTheme.look!!.let { "${it.id}-${it.dark}" }); assertFalse(AppTheme.look!!.lens); assertEquals("other choices stay", 5, sp.getInt("columns", 0))
        for (id in Looks.ids) { sp.edit().putString("look_id", id).putInt("look_mode", Looks.PHONE).commit(); restyle(c); assertEquals("a new choice stays", id, AppTheme.look!!.id); assertEquals(Looks.PHONE, Looks.mode()) }
        assertTrue(Looks.ids.containsAll(listOf("glass", "bangladesh", "midnight", "neon")))
        sp.edit().clear().commit(); restyle(c); assertEquals("soft", AppTheme.look!!.id); assertTrue(AppTheme.look!!.dark) }
    @Test fun drawn() { org.robolectric.shadows.ShadowEnvironment.addExternalDir("phone"); val app = RuntimeEnvironment.getApplication(); Api.init(app); Notes.init(app); Recent.init(app); shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, MusicService::class.java)); val out = File("build/pictures").apply { mkdirs() }
        for ((id, mode) in listOf("soft" to Looks.DARK, "softglass" to Looks.LIGHT)) { Api.sp.edit().clear().putInt("look_v", 3).putString("look_id", id).putInt("look_mode", mode).commit(); restyle(app)
            val h = Robolectric.buildActivity(HomeActivity::class.java, Intent(Intent.ACTION_MAIN)).setup(); rest(); val a = h.get(); val v = a.window.decorView
            fun shot(n: String) { rest(); val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); b.eraseColor(0); v.draw(Canvas(b)); File(out, "$id-$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            fun page(n: String, s: Screen) { a.open(n, s); shot(n.lowercase().replace(" ", "-")); a.pop() }
            shot("photos"); page("Settings", SettingsPage(a)); page("Appearance", LookPage(a)); page("Viewing", OptPage(a, "Viewing")); page("Search", SearchPage(a)); page("Capture", CapturePage(a)); page("Tools", ToolsTab(a)); page("Albums", AlbumsTab(a)); page("Arrange", ArrangePage(a, "tools")); page("Notes", NotesPage(a)); page("App icon", FacePage(a)); page("Sound", object : Screen { override val view = com.shad.syed.core.scroll(a, com.shad.syed.core.Ui.card(a).apply { addView(android.widget.SeekBar(a).apply { max = 100; progress = 45; com.shad.syed.core.Soft.seek(this) }); addView(com.shad.syed.core.Ui.button(a, "Delete") { }.apply { background = com.shad.syed.core.Ui.badBg(a) }) }) })
            EarBars(a) { }.let { e -> e.measure(android.view.View.MeasureSpec.makeMeasureSpec(760, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(472, android.view.View.MeasureSpec.EXACTLY)); e.layout(0, 0, 760, 472); val m = Bitmap.createBitmap(760, 472, Bitmap.Config.ARGB_8888); m.eraseColor(AppTheme.look!!.card1); e.draw(Canvas(m)); File(out, "$id-ear.png").outputStream().use { m.compress(Bitmap.CompressFormat.PNG, 100, it) } }   // it moves all the time, so it is never put into a window here
            val k = Robolectric.buildActivity(LockActivity::class.java, Intent().putExtra("mode", "new")).setup(); rest(); k.get().window.decorView.let { w -> val b = Bitmap.createBitmap(w.width, w.height, Bitmap.Config.ARGB_8888); w.draw(Canvas(b)); b.eraseColor(0); w.draw(Canvas(b)); File(out, "$id-pin.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }; k.pause().stop().destroy(); h.pause().stop().destroy() } }
}
