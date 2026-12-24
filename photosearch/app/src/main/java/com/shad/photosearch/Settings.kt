package com.shad.photosearch

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** The icons the owner can choose from. .MainActivity stands for number 5, the one it starts with. */
object Face {
    val NAMES = listOf("Soft cards", "Sunset", "Mosaic", "Ribbon", "Glass album", "Open book", "Moon hills", "Bold frame")
    val ART = intArrayOf(R.mipmap.ic_art1, R.mipmap.ic_art2, R.mipmap.ic_art3, R.mipmap.ic_art4, R.mipmap.ic_art5, R.mipmap.ic_art6, R.mipmap.ic_art7, R.mipmap.ic_art8)
    private fun part(c: Context, i: Int) = ComponentName(c.packageName, "com.shad.photosearch." + if (i == 5) "MainActivity" else "Icon$i")
    val now get() = Api.sp.getInt("face", 5)
    /** Android closes an app the moment its icon changes. So the choice is only noted here, and the change is made after the owner has left the app. */
    fun set(i: Int) = Api.sp.edit().putInt("face", i).putBoolean("face_due", true).apply()
    /** the new one goes on before the old one goes off, so the app is never without an icon */
    fun change(c: Context) { if (!Api.sp.getBoolean("face_due", false)) return; Api.sp.edit().putBoolean("face_due", false).commit(); val i = now; val pm = c.packageManager; try { pm.setComponentEnabledSetting(part(c, i), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP); for (k in 1..8) if (k != i) pm.setComponentEnabledSetting(part(c, k), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP) } catch (_: Exception) { } }
    fun view(c: Context, i: Int, dp: Int) = ImageView(c).apply { val s = Ui.dp(c, dp); layoutParams = LinearLayout.LayoutParams(s, s); setImageResource(ART[i - 1]); scaleType = ImageView.ScaleType.MATRIX; imageMatrix = android.graphics.Matrix().apply { val k = s / 288f; val w = resources.getDrawable(ART[i - 1], null).intrinsicWidth / 432f; setScale(k / w, k / w); postTranslate(-72 * k, -72 * k) }; rounded(this, dp * 27 / 100) }
}

class SettingsPage(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); override val title = "Settings"; override val tag = "settings"
    private fun group(name: String, vararg v: View?) { box.addView(Ui.label(a, name, 13f, Ui.muted, true).apply { setPadding(Ui.dp(a, 6), Ui.dp(a, 4), 0, Ui.dp(a, 8)) }); box.addView(Ui.card(a).apply { val p = Ui.dp(a, 16); setPadding(p, Ui.dp(a, 6), p, Ui.dp(a, 6)); for (x in v) if (x != null) addView(x) }) }
    private fun sw(name: String, on: Boolean, sub: String = "", f: (Boolean) -> Unit) = optRow(a, name, sub, SwitchView(a, on) { f(it) })
    private fun pick(name: String, now: String, f: () -> Unit) = optRow(a, name, "", Ui.chip(a, now, false) { f() }.apply { (layoutParams as LinearLayout.LayoutParams).setMargins(0, 0, 0, 0) })
    private fun options(title: String, l: List<String>, now: Int, f: (Int) -> Unit) = Sheet(a, title).apply { for ((i, s) in l.withIndex()) row(if (i == now) "check" else "more", s) { f(i); start() } }.show().let { }
    private fun app(p: String) = try { a.packageManager.getLaunchIntentForPackage(p) } catch (_: Exception) { null }
    override fun start() { val y = (view as android.widget.ScrollView).scrollY; box.removeAllViews()
        group("Look", linkRow(a, "wand", "Appearance", "") { a.open("Appearance", LookPage(a)) }, linkRow(a, "app", "App icon", "") { a.open("App icon", FacePage(a)) }, linkRow(a, "apps", "Arrange boxes", "") { a.open("Arrange boxes", ArrangePage(a, "albums")) })
        group("Photos", sw("Newest first", Opt.newest) { Opt.newest = it; Lib.sort() }, pick("Group by", listOf("Day", "Month")[Opt.group]) { Opt.group = 1 - Opt.group; Lib.sort(); start() }, pick("Pictures in a row", "${Opt.columns}") { options("Pictures in a row", (2..8).map { "$it" }, Opt.columns - 2) { Opt.columns = it + 2; Lib.sort() } },
            linkRow(a, "folder", "Folders on the Photos page", "Turn any folder on or off") { a.open("Photos page", HomePage(a)) },
            sw("Come back to where you were", Opt.bool("stay", true), "Also after the app was closed") { Opt.set("stay", it) }, sw("Play videos again and again", Opt.bool("loop", false)) { Opt.set("loop", it) }, pick("Slideshow", "${Api.sp.getInt("slide", 4)} seconds") { val l = listOf(2, 3, 4, 6, 10); options("Each picture stays", l.map { "$it seconds" }, l.indexOf(Api.sp.getInt("slide", 4))) { Api.sp.edit().putInt("slide", l[it]).apply() } })
        val lk = listOf(0 to "At once", 30 to "30 seconds", 60 to "1 minute", 300 to "5 minutes")
        group("Lock", sw("Lock the app", Lock.app) { on -> Lock.guard(a) { Lock.app = on; a.toast(if (on) "The app is locked from now on" else "The app lock is off") } }, if (Lock.has && Lock.canFinger(a)) sw("Fingerprint", Lock.finger) { Lock.finger = it } else null,
            if (Lock.has) pick("Lock after", lk.firstOrNull { it.first == Lock.grace }?.second ?: "At once") { options("Lock after", lk.map { it.second }, lk.indexOfFirst { it.first == Lock.grace }) { Lock.grace = lk[it].first } } else null, linkRow(a, "lock", if (Lock.has) "Change the PIN" else "Make a PIN", "") { Lock.change(a) { a.toast("The PIN is set"); start() } }, linkRow(a, "folder", "Private folder", "") { Act.ready(a) { Lock.guard(a) { a.open("Private", PrivatePage(a)) } } })
        val google = app(Act.PHOTOS)
        group("Backup", if (google != null) linkRow(a, "cloud", "Google Photos backup", "Backs up the same pictures by itself. Opens Google Photos to turn it on.") { a.startActivity(google) } else optRow(a, "Google Photos backup", "Google Photos is not on this phone"))
        val state = Ui.label(a, "", 12f, Ui.muted).apply { setPadding(0, 0, 0, Ui.dp(a, 10)) }
        group("Text in pictures", linkRow(a, "search", "Read everything now", "New pictures are read by themselves") { a.askPerms(android.Manifest.permission.POST_NOTIFICATIONS) { a.startForegroundService(Intent(a, ScanService::class.java)); a.toast("Reading. You can follow it in the notifications.") } }, state)
        bg { val d = Db.get(a.applicationContext); val done = d.count("en<>0 AND gone=0"); val all = d.count("gone=0"); ui { state.text = if (all > 0) "$done of $all read" else "" } }
        group("Phone", linkRow(a, "wall", "Automatic wallpaper", if (Walls.on) "On" else "Off") { a.open("Wallpaper", WallPage(a)) }, if (!Safe.allowed()) linkRow(a, "folder", "Allow all files access", "Needed to delete, move and hide") { Act.ready(a) {} } else null)
        group("App", linkRow(a, "update", "Update", "Version ${a.packageManager.getPackageInfo(a.packageName, 0).versionName}") { Tools.openStore(a) }, linkRow(a, "doc", "Open source parts", "") { Sheet(a, "Open source parts").apply { box.addView(Ui.label(a, "YuNet face finder (MIT)\nSFace face model (Apache 2.0)\nONNX Runtime (MIT)\nZXing (Apache 2.0)\nGlide (BSD, MIT, Apache 2.0)\nAndroidX and Media3 (Apache 2.0)\nTesseract and its Bengali data (Apache 2.0)\nTesseract4Android (Apache 2.0)\nML Kit by Google (ML Kit terms)\nPdfBox-Android (Apache 2.0)", 14f, Ui.text).apply { setLineSpacing(0f, 1.5f) }) }.show() })
        box.addView(creditView(a)); view.post { (view as android.widget.ScrollView).scrollTo(0, y) } }
}

class FacePage(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); override val title = "App icon"; override val tag = "face"
    override fun start() { box.removeAllViews(); var row: LinearLayout? = null; for (i in 1..8) { if (i % 2 == 1) { row = LinearLayout(a); box.addView(row, LinearLayout.LayoutParams(-1, -2)) }; val on = Face.now == i
        row!!.addView(vbox(a).apply { gravity = Gravity.CENTER_HORIZONTAL; val p = Ui.dp(a, 18); setPadding(p, p, p, p); background = Ui.cardBg(a).apply { if (on) setStroke(Ui.dp(a, 3), Ui.accent) }; addView(Face.view(a, i, 84)); addView(Ui.label(a, Face.NAMES[i - 1], 14f, if (on) Ui.accent else Ui.text, true).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 12), 0, 0) }); isFocusable = true; contentDescription = "Icon ${Face.NAMES[i - 1]}"; Ui.pressable(this); setOnClickListener { if (!on) { Face.set(i); start(); a.toast("The new icon shows after you leave the app") } } }, LinearLayout.LayoutParams(0, -2, 1f).apply { val g = Ui.dp(a, 6); setMargins(g, g, g, g) }) } }
}

class LookPage(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); override val title = "Appearance"; override val tag = "look"
    private fun redo() { Opt.set("go_look", true); restyle(a); a.recreate() }
    private fun name(s: String) = box.addView(Ui.label(a, s, 13f, Ui.muted, true).apply { setPadding(Ui.dp(a, 6), Ui.dp(a, 14), 0, Ui.dp(a, 10)) })
    override fun start() { box.removeAllViews(); name("Style"); box.addView(SegControl(a, Style.LIST.map { (when (it) { Style.PASTEL -> "heart"; Style.BENTO -> "apps"; else -> "gauge" }) to Style.name(it) }, Style.LIST.indexOf(Style.now)) { Looks.dress(Style.LIST[it]); redo() })
        name("Light or dark"); box.addView(SegControl(a, listOf("weather" to "Light", "moon" to "Dark", "phone" to "Phone"), when (Looks.mode()) { Looks.LIGHT -> 0; Looks.PHONE -> 2; else -> 1 }) { Api.sp.edit().putInt("look_mode", when (it) { 0 -> Looks.LIGHT; 1 -> Looks.DARK; else -> Looks.PHONE }).apply(); redo() })
        name("Colours"); var row: LinearLayout? = null; Looks.ids.forEachIndexed { i, id -> if (i % 3 == 0) { row = LinearLayout(a); box.addView(row, LinearLayout.LayoutParams(-1, -2)) }; val l = Looks.of(a, id, Looks.wantDark(a)); row!!.addView(vbox(a).apply { gravity = Gravity.CENTER_HORIZONTAL; addView(LookTile(a, l, id == Looks.id()).apply { setOnClickListener { Api.sp.edit().putString("look_id", id).apply(); redo() } }, LinearLayout.LayoutParams(-1, Ui.dp(a, 196))); addView(Ui.label(a, l.name, 12.5f, Ui.text).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 7), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { val g = Ui.dp(a, 5); setMargins(g, g, g, g) }) }
        row?.let { while (it.childCount < 3) it.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f).apply { val g = Ui.dp(a, 5); setMargins(g, g, g, g) }) } }
}
