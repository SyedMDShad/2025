package bd.shad.map.tools

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import bd.shad.map.R
import bd.shad.speedmeter.SpeedMeterScreen
import bd.shad.steps.Backup
import bd.shad.steps.BackupPage
import bd.shad.steps.Count
import bd.shad.steps.CountNote
import bd.shad.steps.CountService
import bd.shad.steps.StepsActivity
import bd.shad.steps.ThemePage
import bd.shad.steps.Themes
import bd.shad.steps.arrow
import bd.shad.steps.line
import bd.shad.weather.Weather
import bd.shad.weather.WeatherScreen
import com.shad.syed.core.*
import org.json.JSONArray
import org.json.JSONObject

/**
 * Steps, speed meter and weather. They run in their own process (":tools"), so the counting that goes on all day
 * does not keep the map in memory. Their settings (file "mp") and data files are only opened there.
 */
object Tools {
    /** called by MapApp in the :tools process */
    fun init(c: Context) {
        AppTheme.noteIcon = R.drawable.ic_steps_note
        startClass = StepsActivity::class.java
        Count.init(c)
        Themes.load(c)
        TickJob.run = {
            if (Count.allowed()) { val on = CountService.start(it); if (!on) Count.listen(true) else Count.tick(); Thread.sleep(2000)   // without the service: one look at the sensor
                if (!on) { Count.tick(); Count.quiet() } else Count.save(); ui { CountNote.ensure(it) } }
            // weather alerts only for someone who has opened the weather; one look covers the next 3 hours
            if (Api.sp.getBoolean("wx_used", false) && Api.sp.getBoolean("w_alert", true) && System.currentTimeMillis() - Api.sp.getLong("wx_tick", 0) > 170 * 60_000L) {
                try { if (Weather.checkAlerts(it)) Api.sp.edit().putLong("wx_tick", System.currentTimeMillis()).apply() } catch (_: Exception) { }
            }
        }
    }
}

/** What the three pages share: the chosen theme, the settings, the way back to the map. */
abstract class ToolHost : Host() {
    override fun onCreate(b: Bundle?) {
        Count.init(this); Themes.load(this); drawn = AppTheme.look
        val style = if (Ui.dark) R.style.ToolsDark else R.style.Tools
        setTheme(style)
        if (Build.VERSION.SDK_INT >= 33) splashScreen.setSplashScreenTheme(style)
        super.onCreate(b)
        TickJob.schedule(this)
        if (Themes.again) { Themes.again = false; openSettings(); open("Theme", ThemePage(this)) }
        Move.bring(this) { page?.start() }
    }
    /** the theme this page was drawn in; another page may have changed it since */
    private var drawn: Look? = null
    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); Themes.load(this); if (drawn !== AppTheme.look) recreate() }
    override fun onResume() { Themes.load(this); if (drawn !== AppTheme.look) recreate(); super.onResume() }
    override fun settingsExtra(box: LinearLayout) {
        box.addView(Ui.card(this).apply { addView(line(this@ToolHost, "Theme", Style.look().name, arrow(this@ToolHost)) { open("Theme", ThemePage(this@ToolHost)) }) })
    }
    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) { super.onRequestPermissionsResult(c, p, r); page?.start() }
    /** opened from a notification there is nothing below: go on to the page of tools */
    override fun leave() { if (isTaskRoot) MainBar.go(this, MainBar.TOOLS); finish() }
}

class SpeedActivity : ToolHost() {
    override val appTitle = "Speed meter"
    override fun home(): Screen = SpeedMeterScreen(this)
}

class WeatherActivity : ToolHost() {
    override val appTitle = "Weather"
    override fun home(): Screen = WeatherScreen(this)
    override fun onCreate(b: Bundle?) { super.onCreate(b); Api.sp.edit().putBoolean("wx_used", true).apply() }
}

/**
 * Brings the data of the old apps SYED Steps and SYED Speedometer over, once. They have another signing key, so their last
 * versions hand it out themselves, and only to an app signed with this app's key (their Move.kt).
 */
object Move {
    const val STEPS = "bd.shad.steps"
    const val SPEED = "bd.shad.speedmeter"
    private val name = mapOf(STEPS to "SYED Steps", SPEED to "SYED Speedometer")
    private fun there(c: Context, p: String) = try { c.packageManager.getPackageInfo(p, 0); true } catch (_: Exception) { false }
    /** how many days or trips came over, -1 = not yet */
    private fun got(p: String) = Api.sp.getInt("moved_$p", -1)

    /** [done] runs only when something came over */
    fun bring(c: Context, done: () -> Unit = {}) {
        val a = c.applicationContext
        if (listOf(STEPS, SPEED).none { got(it) < 0 && there(a, it) }) return
        bg { if (take(a)) ui(done) }
    }

    @Synchronized private fun take(c: Context): Boolean {
        var any = false
        for (p in listOf(STEPS, SPEED)) if (got(p) < 0 && there(c, p)) try {
            val s = c.contentResolver.call(Uri.parse("content://$p.move"), "get", null, null)?.getString("data") ?: continue
            val n = if (p == STEPS) Backup.take(c, s) else trips(c, JSONObject(s))
            Api.sp.edit().putInt("moved_$p", n.coerceAtLeast(0)).commit()
            any = true
        } catch (_: Exception) { }
        return any
    }

    private fun trips(c: Context, o: JSONObject): Int {
        val new = o.optJSONArray("items") ?: return 0
        var n = 0
        Store.update(c, "trips") { d ->
            val old = d.optJSONArray("items") ?: JSONArray()
            val all = (0 until old.length()).map { old.getJSONObject(it) }.toMutableList()
            val ids = all.map { it.optLong("id") }.toHashSet()
            for (i in 0 until new.length()) { val x = new.getJSONObject(i); if (ids.add(x.optLong("id"))) { all += x; n++ } }
            d.put("items", JSONArray(all.sortedBy { it.optLong("start") })); n > 0
        }
        return n
    }

    /** the card on the page while the old app is still on the phone */
    fun card(a: Host, p: String, again: () -> Unit): View? {
        if (!there(a, p) || Api.sp.getBoolean("moved_ok_$p", false)) return null
        val n = got(p); val what = if (p == STEPS) "steps" else "trips"
        return Ui.card(a).apply {
            addView(Ui.title(a, if (n >= 0) "Your $what are here" else "Your $what in ${name[p]}"))
            addView(Ui.label(a, if (n >= 0) "Everything from ${name[p]} came over. You can uninstall that app now" + (if (p == STEPS) ", so only one app counts." else ".")
                else "Update ${name[p]} once in the Store, then open this page again: all your $what come over by themselves. Keep that app until then.", 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 12)) })
            addView(flow(a).apply {
                if (n >= 0) addView(Ui.button(a, "OK") { Api.sp.edit().putBoolean("moved_ok_$p", true).apply(); again() })
                else if (a is StepsActivity) addView(Ui.button(a, "Use a backup file", false) { a.open("Backup and table", BackupPage(a)) })
            })
        }
    }
}
