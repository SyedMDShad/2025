package bd.shad.cctv

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import bd.shad.look.Clock
import bd.shad.look.SoftTheme
import bd.shad.look.Style
import bd.shad.look.Tone
import bd.shad.look.glassHere
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.time.Duration

/** Draws every page with invented data into build/pictures, so that whoever changes a page can look at it. It fails when a page cannot be drawn. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi", application = android.app.Application::class)
class PagesTest {
    private val out = File("build/pictures").apply { mkdirs() }
    private val c get() = RuntimeEnvironment.getApplication()
    private val bad = ArrayList<String>()
    private val home = "AB1234567"; private val office = "CD7654321"

    private fun rest() { repeat(30) { if (it % 5 == 0) Thread.sleep(20); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)) } }
    private fun save(v: View, w: Window, n: String) {
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        if (glassHere()) { // blurred glass is drawn only by the graphics chip's way
            System.setProperty("robolectric.pixelCopyRenderMode", "hardware"); var r = -1
            PixelCopy.request(w, b, { r = it }, Handler(Looper.getMainLooper())); rest(); assertEquals("copied", 0, r)
        } else v.draw(Canvas(b))
        File(out, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }
    private fun page(n: String, box: Boolean = false, p: @Composable (Activity) -> Unit) {
        try {
            ShadowChoreographer.setPaused(true); ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
            val h = Robolectric.buildActivity(ComponentActivity::class.java).setup()
            h.get().setContent { SoftTheme { p(h.get()) } }; rest()
            val w = if (box) ShadowDialog.getLatestDialog().window!! else h.get().window; save(w.decorView, w, n)
            h.pause().stop().destroy()
        } catch (e: Throwable) { bad += "$n: $e"; e.printStackTrace() }
    }
    private fun app(n: String, vararg stack: Page) { Nav.home(); stack.forEach { Nav.go(it) }; page(n) { App(UpdateState()) } }

    private fun note(serial: String, ch: Int, day: Int, a: String, b: String, pick: Boolean = true, done: Boolean = false, word: String = "") =
        TimeNote("$serial$ch$day$a", serial, ch, "2026-12-%02dT$a".format(day), "2026-12-%02dT$b".format(day), word, emptyList(), done, pick)
    private fun job(id: String, site: String, cam: String, day: Int, a: String, b: String, state: String) =
        Job(id, home, 2, site, cam, "2026-12-%02dT$a".format(day), "2026-12-%02dT$b".format(day), state)

    private fun fill() {
        Net.init(c); Store.init(c); Downloads.init(c); Notes.init(c)
        Store.sites.clear(); Notes.list.clear(); Downloads.jobs.clear(); Store.links.clear()
        Store.sites += Site(home, home, "DS-7108", "Home", "192.0.2.10", cams = (1..4).map { Cam(it, "Camera 0$it") })
        Store.sites += Site(office, office, "DS-7116", "Office", "192.0.2.20", cams = (1..8).map { Cam(it, "Camera 0$it") }, names = mapOf(3 to "Front gate", 5 to "Stairs"))
        Store.links += Link("l", "Phone at Office", "", listOf(office))
        val net = javax.net.SocketFactory.getDefault()
        Nav.reach[home] = Reach(Endpoint("127.0.0.1", 9, 9, net, false), false); Nav.reach[office] = Reach(Endpoint("127.0.0.1", 9, 9, net, true), false)
        Notes.list += listOf(note(home, 2, 3, "09:10", "10:05"), note(home, 2, 5, "14:30", "15:40"), note(home, 2, 8, "18:10", "19:05", word = "Delivery van"), note(home, 2, 8, "20:15", "20:40"),
            note(office, 5, 9, "07:45", "08:20", false), note(office, 5, 10, "11:05", "11:50", false, true), note(office, 5, 12, "16:20", "17:00", false))
        Downloads.jobs += listOf(
            job("d1", "Office", "Stairs", 10, "11:05", "11:50", "done").copy(bytes = 224_000_000, uri = "content://x/1", file = "a.mp4"),
            job("d2", "Home", "Camera 1", 2, "08:00", "08:30", "done").copy(bytes = 137_000_000, uri = "content://x/2", file = "b.mp4", dest = "drive", up = "done"),
            job("d3", "Home", "Camera 1", 2, "08:30", "09:00", "done").copy(bytes = 97_000_000, uri = "content://x/3", file = "c.mp4", dest = "drive", up = "run", upPct = 0.4f),
            job("r", "Home", "Camera 2", 3, "09:10", "10:05", "run").copy(parts = listOf(1f, 1f, 1f, 1f, 1f, .7f, .8f, .5f, .35f, 0f, 0f), progress = .67f, active = 4, link = "wifi", info = "3 min left", bytes = 50_000_000),
            job("p", "Office", "Front gate", 5, "09:10", "10:05", "pause"),
            job("f", "Office", "Camera 7", 6, "09:10", "10:05", "fail").copy(err = "The recorder has no recording in this time"),
            job("w1", "Home", "Camera 2", 5, "14:30", "15:40", "wait"), job("w2", "Home", "Camera 2", 8, "18:10", "19:05", "wait"))
    }
    private fun look(s: Int, m: Int) { Style.set(c, s, m) }

    @Test fun pages() {
        fill(); look(0, 0); Clock.set(c, true)
        val main = listOf("cameras" to Page.Home, "times" to Page.Notes, "downloads" to Page.Downloads, "settings" to Page.Settings)
        for ((n, p) in main) app("soft-$n", p)
        app("soft-new-time", Page.TimeEdit(null)); app("soft-change-time", Page.TimeEdit(Notes.list[2]))
        Clock.set(c, false); app("soft-times-12h", Page.Notes); app("soft-new-time-12h", Page.TimeEdit(null)); Clock.set(c, true)
        app("soft-playback", Page.Playback(home, 2)); app("soft-pair", Page.AddRemote); app("soft-add", Page.Add); app("soft-recorder", Page.Edit(office))
        page("soft-box-download", true) { DownloadDialog(Store.sites[0], 2, java.time.LocalDate.of(2026, 12, 8), java.time.LocalDateTime.of(2026, 12, 8, 18, 10)) {} }
        page("soft-box-calendar", true) { RecCalendar(Store.sites[0], 2, java.time.LocalDate.of(2026, 12, 8), {}) {} }
        val r = Nav.reach[home]!!; Nav.reach[home] = Reach(null, false); app("soft-live", Page.Live(home, 2)); Nav.reach[home] = r
        for ((k, s, m) in listOf(Triple("softdark", 0, 1), Triple("glass", 1, 0), Triple("glassdark", 1, 1), Triple("neon", 2, 1), Triple("neonlight", 2, 0))) {
            look(s, m); for ((n, p) in main) app("$k-$n", p); app("$k-new-time", Page.TimeEdit(null))
        }
        // a slip in the times, and what the pairing page says about a code
        app("soft-new-time-slip", Page.TimeEdit(null, TimeNote("", home, 2, "2026-12-08T18:20", "2026-12-09T18:11"))); page("soft-pair") { AddRemoteScreen("ABCD-EFGH-JKLM-NPQR-STUV-WXYZ2", "Home phone") }
        Nav.reach[office] = Reach(Nav.reach[office]!!.ep, false, server = true); app("soft-cameras-server", Page.Home)
        // right after pairing: one place reached with its cameras still unknown, the other not reached
        val two = Store.sites.toList(); val was = Nav.reach.toMap()
        Store.sites[0] = two[0].copy(cams = emptyList(), passEnc = "x"); Store.sites[1] = two[1].copy(cams = emptyList()); Store.links[0] = Link("l", "Phone at Home", "", listOf(home))
        Nav.reach[home] = Reach(Nav.reach[home]!!.ep, false); Nav.reach[office] = Reach(null, false)
        Remote.lastError[office] = "The sharing phone answers, but it is not at this place now. A phone on this recorder's own Wi-Fi must share it."
        app("soft-cameras-paired", Page.Home); Remote.lastError.remove(office)
        Store.sites.removeAt(1); app("soft-cameras-one", Page.Home)
        Store.sites.clear(); Store.sites += two; Nav.reach.putAll(was); Store.links[0] = Link("l", "Phone at Office", "", listOf(office))
        // the link drops in the middle of a download
        look(0, 0); val i = Downloads.jobs.indexOfFirst { it.id == "r" }; Downloads.jobs[i] = Downloads.jobs[i].copy(link = "down", active = 0)
        Nav.reach[office] = Reach(null, true); app("soft-drop-downloads", Page.Downloads); app("soft-drop-cameras", Page.Home)
        Store.sites.clear(); Notes.list.clear(); Downloads.jobs.clear()
        for ((n, p) in main.take(3)) app("soft-empty-$n", p)
        assertEquals(emptyList<String>(), bad)
    }

    /** The long pages from top to end. */
    @Config(qualifiers = "w384dp-h2700dp-xhdpi") @Test fun longPages() {
        fill(); look(0, 0); app("long-settings", Page.Settings); app("long-cameras", Page.Home); app("long-playback", Page.Playback(home, 2))
        RuntimeEnvironment.setFontScale(1.3f); app("long-big-settings", Page.Settings); RuntimeEnvironment.setFontScale(1f)
        assertEquals(emptyList<String>(), bad)
    }

    /** Big letters on a narrow phone: nothing may be cut. */
    @Config(qualifiers = "w360dp-h800dp-xhdpi") @Test fun bigLetters() {
        fill(); look(0, 0); RuntimeEnvironment.setFontScale(1.3f); Clock.set(c, false)
        app("big-times", Page.Notes); app("big-new-time", Page.TimeEdit(null)); app("big-downloads", Page.Downloads); app("big-settings", Page.Settings); app("big-cameras", Page.Home); page("big-pair") { AddRemoteScreen("ABCD-EFGH-JKLM-NPQR-STUV-WXYZ2", "Home phone") }
        RuntimeEnvironment.setFontScale(1f); Clock.set(c, true)
        assertEquals(emptyList<String>(), bad)
    }
}
