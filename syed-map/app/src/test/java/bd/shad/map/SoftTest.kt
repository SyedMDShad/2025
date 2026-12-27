package bd.shad.map

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import bd.shad.map.tools.SpeedActivity
import bd.shad.steps.StepsActivity
import bd.shad.steps.ThemePage
import bd.shad.steps.Themes
import com.shad.syed.core.Api
import com.shad.syed.core.AppTheme
import com.shad.syed.core.Host
import org.json.JSONObject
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
import java.time.LocalDate

/** The soft themes: who gets them, and a picture of the main pages in each (build/pictures). */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class SoftTest {
    private val out = File("build/pictures").apply { mkdirs() }
    private fun rest() { repeat(10) { Thread.sleep(30); shadowOf(Looper.getMainLooper()).idle() } }
    private fun shot(a: Activity, n: String) { rest(); val v = a.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); b.eraseColor(0); v.draw(Canvas(b)); File(out, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }

    @Test fun once() {
        val c = RuntimeEnvironment.getApplication(); Api.init(c); val sp = Api.sp
        sp.edit().clear().putString("st_theme", "coral").putInt("st_week", 6).commit(); Themes.load()
        assertEquals("softdark", AppTheme.look!!.id); assertTrue(AppTheme.look!!.dark); assertFalse(AppTheme.look!!.lens); assertEquals("other settings stay", 6, sp.getInt("st_week", 0))
        for (t in Themes.ALL) { sp.edit().putString("st_theme", t.id).commit(); Themes.load(); assertEquals("a new choice stays", t.id, AppTheme.look!!.id) }
        assertEquals(12, Themes.ALL.size)
        fun start() { Store::class.java.getDeclaredField("prefs").apply { isAccessible = true }.set(Store, null); Store.init(c) }
        // the map's own choice: once back to the default, then never again
        val mp = c.getSharedPreferences("settings", 0); mp.edit().clear().putInt("theme", 1).putString("other", "x").commit(); start()
        assertEquals(Store.SOFT_DARK, Store.themeMode); assertEquals("x", mp.getString("other", "")); Store.setTheme(2); start(); assertEquals(2, Store.themeMode)
    }
    private fun page(n: String, p: @Composable () -> Unit) { val h = Robolectric.buildActivity(ComponentActivity::class.java).setup(); h.get().setContent { Look(wantDark()) { Box(Modifier.fillMaxSize().background(C.page)) { p() } } }
        try { shot(h.get(), n) } catch (e: Throwable) { println("PICTURE $n failed: $e"); e.printStackTrace() } }
    @Test fun map() {
        for ((id, m) in listOf("dark" to Store.SOFT_DARK, "light" to Store.SOFT_LIGHT_GLASS, "old" to 1)) { Store.setTheme(m)
            page("$id-more") { MorePage(200) }; page("$id-tools") { ToolsPage(200) }; page("$id-rides") { RidesPage(200) }; page("$id-parts") { Column(Modifier.background(C.page)) { UpdateParts() } } }
    }
    @Composable private fun UpdateParts() { Spacer(Modifier.height(40.dp)); Card { SwitchLine("A switch", "below it", true) {}; SwitchLine("A switch", "", false) {}; Progress { 0.4f }; MainButton("Main button") {}; Spacer(Modifier.height(16.dp)); SoftButton("Second") {}; Spacer(Modifier.height(16.dp)); SoftButton("Remove", danger = true) {} }
        Spacer(Modifier.height(40.dp)); RoundButton(kindIcon(60), "x") {} }
    @Test fun tools() {
        val c = RuntimeEnvironment.getApplication(); Api.init(c); val t = LocalDate.now(); val d = JSONObject(); for (i in 0L..60L) d.put(t.minusDays(i).toString(), 1500 + (i * 2711) % 9000)
        com.shad.syed.core.Store.write(c, "steps", JSONObject().put("days", d))
        for (id in listOf("softdark", "softlight", "softlightglass", "coral")) { Api.sp.edit().clear().putInt("st_theme_v", 1).putString("st_theme", id).commit(); Themes.load()
            fun open(n: String, k: Class<out Host>, more: Boolean) { val h = Robolectric.buildActivity(k).setup(); val a = h.get(); shot(a, "$id-$n"); if (more) { a.openSettings(); shot(a, "$id-$n-settings"); a.open("Theme", ThemePage(a)); shot(a, "$id-$n-theme") }; h.pause().stop().destroy() }
            open("steps", StepsActivity::class.java, true); open("speed", SpeedActivity::class.java, false) }
    }
}
