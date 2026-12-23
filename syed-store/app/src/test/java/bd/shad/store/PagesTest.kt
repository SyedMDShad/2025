package bd.shad.store

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Opens every page as the phone would and draws it into build/shots. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi", application = Application::class)
class PagesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Before fun data() {
        // The list as an older Store left it on the phone.
        File(ctx.filesDir, "releases.json").writeText(JSONArray().put(javaClass.classLoader!!.getResource("index.json")!!.readText()).toString())
        val pm = shadowOf(ctx.packageManager)
        fun put(pkg: String, code: Long, name: String) = pm.installPackage(android.content.pm.PackageInfo().apply { packageName = pkg; longVersionCode = code; versionName = name
            applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = pkg } })
        put("bd.shad.gold", 5, "1.0.5"); put("bd.shad.pods", 5, "1.0.5"); put("com.shad.macpulse", 29966066, "10.9.1"); put("bd.shad.map", 7, "1.0.7"); put("bd.shad.islam", 7, "1.0.7"); put("bd.shad.kitchen", 14, "1.0.14")
        Installer.jobs.clear()
        Repo.init(ctx)
        // "New this week" looks at the clock, so the test does not count on it.
        assertTrue(Repo.visible().size > 45)
    }

    private fun show(start: String = "") { rule.setContent { Root(mutableStateOf(null), live = false, start = start) {} }; rule.waitForIdle() }
    private fun shot(n: String) { rule.waitForIdle(); rule.onRoot().captureRoboImage(File("build/shots/$n.png").apply { parentFile!!.mkdirs() }) }

    @Test fun homePastel() { show(); shot("home-pastel"); rule.onRoot().performTouchInput { swipeUp() }; shot("home-pastel-2") }
    @Test fun homePastelDark() { Prefs.theme = 2; show(); shot("home-pastel-dark") }
    @Test fun homeBento() { Prefs.style = Style.BENTO; Prefs.look = "chalk"; show(); shot("home-bento") }
    @Test fun homeDash() { Prefs.style = Style.DASH; Prefs.look = "emerald"; show(); shot("home-dash") }
    @Test fun homeGlass() { Prefs.style = Style.BENTO; Prefs.look = "glass"; show(); shot("home-glass") }
    @Test fun homeOther() { Prefs.board = Board.write(Board.read("").map { it.copy(wide = !it.wide && it.box.key != "updates" || it.box.key == "kinds", tall = 1) }); show(); shot("home-other-sizes") }

    @Test fun apps() {
        show(); rule.onNodeWithContentDescription("Apps").performClick(); shot("apps")
        rule.onNodeWithContentDescription("Search apps").performTextInput("১৬"); shot("apps-search")
        rule.onNodeWithText("SYED Gold").performClick(); shot("detail-from-list")
        rule.onNodeWithContentDescription("Back").performClick(); rule.waitForIdle()
        rule.onNodeWithText("SYED Gold").assertExists()
    }
    @Test fun appsNone() { show(); rule.onNodeWithContentDescription("Apps").performClick(); rule.onNodeWithContentDescription("Search apps").performTextInput("zzzzqq"); shot("apps-none") }

    @Test fun updates() {
        Installer.jobs["gold"] = JobState.Downloading(1_300_000, 2_500_000, 640_000); Installer.jobs["kitchen"] = JobState.Queued
        Installer.jobs["islam"] = JobState.Failed("The internet connection was lost. The download will continue from where it stopped.")
        show(); shot("home-working"); rule.onNodeWithContentDescription("Updates").performClick(); shot("updates")
    }
    @Test fun updatesReady() { show(); rule.onNodeWithContentDescription("Updates").performClick(); shot("updates-ready") }
    @Test fun detail() { show("app:syedplus:list"); shot("detail"); }
    @Test fun detailWorking() { Installer.jobs["gold"] = JobState.Downloading(1_300_000, 2_500_000, 640_000); show("app:gold:x"); shot("detail-working") }
    @Test fun settings() { show("settings"); shot("settings"); rule.onNodeWithText("Developed by", substring = true).performScrollTo(); shot("settings-2") }
    @Test fun looks() { show("look"); shot("look"); rule.onNodeWithText("Bento").performClick(); shot("look-bento"); rule.onNodeWithText("Dark").performClick(); shot("look-bento-dark"); assertEquals("chalk", Prefs.look) }
    @Test fun arrange() { show("board"); shot("board"); rule.onNodeWithContentDescription("Show Updates").performClick(); rule.waitForIdle(); assertFalse(Board.read(Prefs.board).first { it.box.key == "updates" }.on)
        rule.onNodeWithContentDescription("Size of On this phone").performClick(); rule.onNode(androidx.compose.ui.test.hasText("Full width") and androidx.compose.ui.test.isSelectable()).performClick(); rule.waitForIdle(); assertTrue(Board.read(Prefs.board).first { it.box.key == "phone" }.wide) }
    @Test fun history() { History.add(ctx, HistoryItem(System.currentTimeMillis(), "SYED Gold", "1.0.6", true, "Installed")); show("history"); shot("history") }
    @Test @Config(qualifiers = "w360dp-h740dp-xhdpi") fun largeText() { org.robolectric.RuntimeEnvironment.setFontScale(1.3f); show(); shot("large-text"); rule.onNodeWithContentDescription("Apps").performClick(); shot("large-text-apps") }
}

/** The real start of the app, with the settings an older Store left behind. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class StartTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private fun workManager() = runCatching { androidx.work.WorkManager.initialize(ctx, androidx.work.Configuration.Builder().build()) }

    @Test fun opensOverAnOlderStore() {
        workManager()
        ctx.getSharedPreferences("store", 0).edit().putInt("theme", 2).putInt("sort", 1).putBoolean("autoUpdate", false).putBoolean("showOlder", true)
            .putStringSet("knownIds", setOf("gold")).putString("etag_p1", "x").putBoolean("askedNotify", true).commit()
        File(ctx.filesDir, "history.json").writeText("""[{"at":1,"name":"SYED Gold","version":"1.0.6","ok":true,"note":"Installed"}]""")
        val c = Robolectric.buildActivity(MainActivity::class.java).setup()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(8))
        assertEquals(0, Prefs.starts); assertEquals(2, Prefs.theme); assertEquals(1, Prefs.sort); assertFalse(Prefs.autoUpdate)
        assertTrue(History.load(ctx).any { it.name == "SYED Gold" })
        c.pause().stop().destroy()
    }

    @Test fun afterTwoCrashesThePlainScreenOpens() {
        workManager(); Prefs.init(ctx); Prefs.starts = 2
        val c = Robolectric.buildActivity(MainActivity::class.java).setup()
        val root = c.get().findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0) as android.widget.LinearLayout
        assertEquals("Get the newest Store", (root.getChildAt(2) as android.widget.Button).text)
        root.getChildAt(3).performClick()
        assertEquals(0, Prefs.starts)
    }
}
