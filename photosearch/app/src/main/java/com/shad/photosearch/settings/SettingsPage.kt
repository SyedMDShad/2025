package com.shad.photosearch

import android.content.Context
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** The doors, each with a word about what stands behind it now. */
class SettingsPage(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); override val title = "Settings"; override val tag = "settings"
    private fun door(icon: String, col: Int, name: String, sub: String, act: () -> Unit): View = Boxy.box(a, icon, name, act = act).apply { contentDescription = "$name $sub" }
    private fun card(vararg v: View) = v.forEach { Boxy.into(box, it) }
    override fun start() { val y = (view as android.widget.ScrollView).scrollY; box.removeAllViews(); val v = a.packageManager.getPackageInfo(a.packageName, 0).versionName
        box.addView(Ui.card(a).apply { addView(hbox(a).apply { addView(Face.view(a, Face.now, 62)); addView(vbox(a).apply { addView(Ui.label(a, "Gallery", 20f, Ui.text, true).apply { typeface = Ui.head }); addView(Ui.label(a, "Version $v", 13f, Ui.muted).apply { setPadding(0, Ui.dp(a, 5), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = Ui.dp(a, 16) }); addView(Ui.button(a, "Update") { Fresh.ask(a) }.apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = 0 }) }) })
        card(door("wand", 0xFF7A55D8.toInt(), "Appearance", (if (Ui.dark) "Dark" else "Light") + ", " + Tops.ALL.first { it.first == Tops.now }.second) { a.open("Appearance", LookPage(a)) }, door("app", 0xFFE0633A.toInt(), "App icon", Face.NAMES[(Face.now - 1).coerceIn(0, 7)]) { a.open("App icon", FacePage(a)) }, door("apps", 0xFF1F7AE0.toInt(), "Boxes", "Order in Albums and Tools") { a.open("Arrange boxes", ArrangePage(a, "albums")) })
        card(door("folder", 0xFF1A936F.toInt(), "Photos page", Opt.quietNames().size.let { k -> if (k == 0) "All folders show" else n(k, "folder") + " turned off" }) { a.open("Photos page", HomePage(a)) }, door("video", 0xFFC2417F.toInt(), "Viewing", "Slideshow, videos, new versions") { a.open("Viewing", OptPage(a, "Viewing")) })
        card(door("lock", 0xFFC62839.toInt(), "Private", if (!Lock.has) "No PIN yet" else if (Lock.app) "The app is locked" else "Private is locked") { a.open("Private", OptPage(a, "Private")) }, door("search", 0xFFB7791F.toInt(), "Text in pictures", "So that Search finds words") { a.open("Text in pictures", OptPage(a, "Text in pictures")) })
        if (!Safe.allowed()) card(door("folder", 0xFFC62839.toInt(), "Allow all files access", "Needed to delete, move and hide") { Act.ready(a) {} })
        (view as Roll).isFillViewport = true; box.addView(View(a), LinearLayout.LayoutParams(-1, 0, 1f)); box.addView(creditView(a)); view.post { (view as android.widget.ScrollView).scrollTo(0, y) } }
    companion object { fun app(a: Context, p: String) = try { a.packageManager.getLaunchIntentForPackage(p) } catch (_: Exception) { null } }
}
