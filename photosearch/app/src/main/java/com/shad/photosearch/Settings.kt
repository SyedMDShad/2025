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

/** The doors, each with a word about what stands behind it now. */
class SettingsPage(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); override val title = "Settings"; override val tag = "settings"
    private fun door(icon: String, col: Int, name: String, sub: String, act: () -> Unit): View = hbox(a).apply { minimumHeight = Ui.dp(a, 68); setPadding(0, Ui.dp(a, 9), 0, Ui.dp(a, 9)); isFocusable = true; Ui.pressable(this); setOnClickListener { act() }
        addView(FrameLayout(a).apply { background = Ui.roundBg(a, col, 13, 0); addView(IconView(a, icon, -1, 22), FrameLayout.LayoutParams(Ui.dp(a, 22), Ui.dp(a, 22), Gravity.CENTER)) }, LinearLayout.LayoutParams(Ui.dp(a, 42), Ui.dp(a, 42)).apply { marginEnd = Ui.dp(a, 14) })
        addView(vbox(a).apply { addView(Ui.label(a, name, 15.5f, Ui.text, true)); if (sub.isNotEmpty()) addView(Ui.label(a, sub, 12.5f, Ui.muted).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, Ui.dp(a, 4), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)); addView(IconView(a, "chevron", Ui.muted, 14), LinearLayout.LayoutParams(Ui.dp(a, 14), Ui.dp(a, 14)).apply { marginStart = Ui.dp(a, 8) }) }
    private fun card(vararg v: View) = box.addView(Ui.card(a).apply { val p = Ui.dp(a, 16); setPadding(p, Ui.dp(a, 5), p, Ui.dp(a, 5)); v.forEachIndexed { i, x -> if (i > 0) addView(View(a).apply { setBackgroundColor(Ui.track) }, LinearLayout.LayoutParams(-1, maxOf(1, Ui.dp(a, 1) / 2)).apply { marginStart = Ui.dp(a, 56) }); addView(x) } })
    override fun start() { val y = (view as android.widget.ScrollView).scrollY; box.removeAllViews(); val v = a.packageManager.getPackageInfo(a.packageName, 0).versionName
        box.addView(Ui.card(a).apply { addView(hbox(a).apply { addView(Face.view(a, Face.now, 62)); addView(vbox(a).apply { addView(Ui.label(a, "Gallery", 20f, Ui.text, true).apply { typeface = Ui.head }); addView(Ui.label(a, "Version $v", 13f, Ui.muted).apply { setPadding(0, Ui.dp(a, 5), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = Ui.dp(a, 16) }); addView(Ui.button(a, "Update") { Fresh.ask(a) }.apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = 0 }) }) })
        card(door("wand", 0xFF7A55D8.toInt(), "Appearance", Looks.of(a, Looks.id(), Ui.dark).name) { a.open("Appearance", LookPage(a)) }, door("app", 0xFFE0633A.toInt(), "App icon", Face.NAMES[(Face.now - 1).coerceIn(0, 7)]) { a.open("App icon", FacePage(a)) }, door("apps", 0xFF1F7AE0.toInt(), "Boxes", "Order and size in Albums and Tools") { a.open("Arrange boxes", ArrangePage(a, "albums")) })
        card(door("folder", 0xFF1A936F.toInt(), "Photos page", Opt.quietNames().size.let { k -> if (k == 0) "All folders show" else n(k, "folder") + " turned off" }) { a.open("Photos page", HomePage(a)) }, door("play", 0xFFC2417F.toInt(), "Viewing and updates", "Slideshow, videos, new versions") { a.open("Viewing", OptPage(a, "Viewing")) }, door("video", 0xFF2A9D8F.toInt(), "Video recording", Wide.lowest(a).let { w -> if (w == null) "1x, this phone has no wider lens" else if (Wide.on) "Starts at ${w}x, wide" else "Starts at 1x" }) { a.open("Video recording", OptPage(a, "Video recording")) })
        card(door("lock", 0xFFC62839.toInt(), "Lock and Private", if (!Lock.has) "No PIN yet" else if (Lock.app) "The app is locked" else "Private is locked") { a.open("Lock and Private", OptPage(a, "Lock and Private")) }, door("search", 0xFFB7791F.toInt(), "Text in pictures", "So that Search finds words") { a.open("Text in pictures", OptPage(a, "Text in pictures")) }, door("cloud", 0xFF3D7BD9.toInt(), "Google Photos backup", if (app(a, Act.PHOTOS) == null) "Google Photos is not on this phone" else "") { app(a, Act.PHOTOS)?.let { a.startActivity(it) } ?: a.toast("Google Photos is not on this phone") })
        card(*listOfNotNull(if (!Safe.allowed()) door("folder", 0xFFC62839.toInt(), "Allow all files access", "Needed to delete, move and hide") { Act.ready(a) {} } else null, door("upload", 0xFF1E8E5A.toInt(), "Google Drive", "Upload videos, photos and sound into your folders") { Act.ready(a) { a.open("Google Drive", DrivePage(a)) } }).toTypedArray())
        box.addView(creditView(a)); view.post { (view as android.widget.ScrollView).scrollTo(0, y) } }
    companion object { fun app(a: Context, p: String) = try { a.packageManager.getLaunchIntentForPackage(p) } catch (_: Exception) { null } }
}

/** the pages behind the doors that only hold a few switches */
class OptPage(private val a: MainActivity, override val title: String) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box)
    private fun card(vararg v: View?) = box.addView(Ui.card(a).apply { val p = Ui.dp(a, 16); setPadding(p, Ui.dp(a, 6), p, Ui.dp(a, 6)); for (x in v) if (x != null) addView(x) })
    private fun sw(name: String, on: Boolean, sub: String = "", f: (Boolean) -> Unit) = optRow(a, name, sub, SwitchView(a, on) { f(it) })
    /** the choices lie open, so one touch is enough */
    private fun pick(name: String, l: List<String>, now: Int, f: (Int) -> Unit): View = vbox(a).apply { setPadding(0, Ui.dp(a, 12), 0, Ui.dp(a, 6)); addView(Ui.label(a, name, 15f, Ui.text)); addView(flow(a).apply { setPadding(0, Ui.dp(a, 8), 0, 0); l.forEachIndexed { i, s -> addView(Ui.chip(a, s, i == now) { f(i); start() }) } }) }
    override fun start() { box.removeAllViews(); when (title) {
        "Viewing" -> { val l = listOf(2, 3, 4, 6, 10); card(sw("Come back to where you were", Opt.bool("stay", true), "Also after the app was closed") { Opt.set("stay", it) }, sw("Play videos again and again", Opt.bool("loop", false)) { Opt.set("loop", it) }, sw("Look for a new version", Opt.bool("fresh", true), "When the app opens, twice a day at most. It asks before it downloads") { Opt.set("fresh", it) }); card(pick("In a slideshow each picture stays", l.map { "$it s" }, l.indexOf(Api.sp.getInt("slide", 4))) { Api.sp.edit().putInt("slide", l[it]).apply() }) }
        "Video recording" -> { val w = Wide.lowest(a); card(if (w == null) optRow(a, "This phone has no wider lens", "Videos are recorded at 1x") else pick("A video starts at", listOf("${w}x, wide", "1x"), if (Wide.on) 0 else 1) { Api.sp.edit().putBoolean("cap_wide", it == 0).apply() }) }
        "Lock and Private" -> { val lk = listOf(0 to "At once", 30 to "30 seconds", 60 to "1 minute", 300 to "5 minutes")
            card(sw("Lock the app", Lock.app) { on -> Lock.guard(a) { Lock.app = on; a.toast(if (on) "The app is locked from now on" else "The app lock is off") } }, if (Lock.has && Lock.canFinger(a)) sw("Fingerprint", Lock.finger) { Lock.finger = it } else null, linkRow(a, "lock", if (Lock.has) "Change the PIN" else "Make a PIN", "") { Lock.change(a) { a.toast("The PIN is set"); start() } })
            if (Lock.has) card(pick("Lock again after leaving", lk.map { it.second }, lk.indexOfFirst { it.first == Lock.grace }.coerceAtLeast(0)) { Lock.grace = lk[it].first })
            card(linkRow(a, "folder", "Private folder", "") { Act.ready(a) { Lock.guard(a) { a.open("Private", PrivatePage(a)) } } }) }
        else -> { val say = Ui.bigNum(a, "", 30f); val sub = Ui.label(a, "", 13f, Ui.muted).apply { setPadding(0, Ui.dp(a, 7), 0, Ui.dp(a, 14)) }; box.addView(Ui.card(a).apply { addView(say); addView(sub); addView(Ui.button(a, "Read everything now") { a.askPerms(android.Manifest.permission.POST_NOTIFICATIONS) { a.startForegroundService(Intent(a, ScanService::class.java)); a.toast("Reading. You can follow it in the notifications.") } }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2) }) })
            box.addView(Ui.label(a, "New pictures are read by themselves. Everything stays on this phone.", 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(Ui.dp(a, 6), 0, Ui.dp(a, 6), 0) }); bg { val d = Db.get(a.applicationContext); val done = d.count("en<>0 AND gone=0"); val all = d.count("gone=0"); ui { say.text = "%,d".format(java.util.Locale.ENGLISH, done); sub.text = "of ${"%,d".format(java.util.Locale.ENGLISH, all)} pictures and files are read" } } } } }
}

class FacePage(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); override val title = "App icon"; override val tag = "face"
    override fun start() { box.removeAllViews(); var row: LinearLayout? = null; for (i in 1..8) { if (i % 2 == 1) { row = LinearLayout(a); box.addView(row, LinearLayout.LayoutParams(-1, -2)) }; val on = Face.now == i
        row!!.addView(vbox(a).apply { gravity = Gravity.CENTER_HORIZONTAL; val p = Ui.dp(a, 18); setPadding(p, p, p, p); background = Ui.cardBg(a).apply { if (on) setStroke(Ui.dp(a, 3), Ui.accent) }; addView(Face.view(a, i, 84)); addView(Ui.label(a, Face.NAMES[i - 1], 14f, if (on) Ui.accent else Ui.text, true).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 12), 0, 0) }); isFocusable = true; contentDescription = "Icon ${Face.NAMES[i - 1]}"; Ui.pressable(this); setOnClickListener { if (!on) { Face.set(i); start(); a.toast("The new icon shows after you leave the app") } } }, LinearLayout.LayoutParams(0, -2, 1f).apply { val g = Ui.dp(a, 6); setMargins(g, g, g, g) }) } }
}

class LookPage(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); override val title = "Appearance"; override val tag = "look"
    private fun redo() { Opt.set("go_look", true); restyle(a); a.recreate() }
    override fun start() { box.removeAllViews(); box.addView(SegControl(a, listOf("weather" to "Light", "moon" to "Dark", "phone" to "Phone"), when (Looks.mode()) { Looks.LIGHT -> 0; Looks.PHONE -> 2; else -> 1 }) { Api.sp.edit().putInt("look_mode", when (it) { 0 -> Looks.LIGHT; 1 -> Looks.DARK; else -> Looks.PHONE }).apply(); redo() })
        box.addView(View(a), LinearLayout.LayoutParams(1, Ui.dp(a, 12))); var row: LinearLayout? = null; Looks.ids.forEachIndexed { i, id -> if (i % 2 == 0) { row = LinearLayout(a); box.addView(row, LinearLayout.LayoutParams(-1, -2)) }; val l = Looks.of(a, id, Looks.wantDark(a)); val pick = { Api.sp.edit().putString("look_id", id).apply(); redo() }; row!!.addView(vbox(a).apply { gravity = Gravity.CENTER_HORIZONTAL; setOnClickListener { pick() }; addView(LookTile(a, l, id == Looks.id()).apply { setOnClickListener { pick() } }, LinearLayout.LayoutParams(-1, Ui.dp(a, 210))); addView(Ui.label(a, l.name, 13.5f, if (id == Looks.id()) Ui.accent else Ui.text, true).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 9), 0, Ui.dp(a, 8)) }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { val g = Ui.dp(a, 6); setMargins(g, g, g, g) }) }
        row?.let { while (it.childCount < 2) it.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f).apply { val g = Ui.dp(a, 6); setMargins(g, g, g, g) }) } }
}
