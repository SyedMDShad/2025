package com.shad.photosearch

import android.content.Intent
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** the pages behind the doors that only hold a few switches */
class OptPage(private val a: MainActivity, override val title: String) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box)
    private fun card(vararg v: View?) = box.addView(Ui.card(a).apply { val p = Ui.dp(a, 16); setPadding(p, Ui.dp(a, 6), p, Ui.dp(a, 6)); for (x in v) if (x != null) addView(x) })
    private fun sw(name: String, on: Boolean, sub: String = "", f: (Boolean) -> Unit) = optRow(a, name, sub, SwitchView(a, on) { f(it) })
    /** the choices lie open, so one touch is enough */
    private fun pick(name: String, l: List<String>, now: Int, f: (Int) -> Unit): View = vbox(a).apply { setPadding(0, Ui.dp(a, 12), 0, Ui.dp(a, 6)); addView(Ui.label(a, name, 15f, Ui.text)); addView(flow(a).apply { setPadding(0, Ui.dp(a, 8), 0, 0); l.forEachIndexed { i, s -> addView(Ui.chip(a, s, i == now) { f(i); start() }) } }) }
    override fun start() { box.removeAllViews(); when (title) {
        "Viewing" -> { val l = listOf(2, 3, 4, 6, 10); card(sw("Open where you left off", Opt.bool("stay_closed", false), "Also after the app was closed. Off: it opens at the top") { Opt.set("stay_closed", it) }, sw("Play videos again and again", Opt.bool("loop", false)) { Opt.set("loop", it) }, sw("Look for a new version", Opt.bool("fresh", true), "When the app opens, twice a day at most. It asks before it downloads") { Opt.set("fresh", it) }); card(pick("In a slideshow each picture stays", l.map { "$it s" }, l.indexOf(Api.sp.getInt("slide", 4))) { Api.sp.edit().putInt("slide", l[it]).apply() }) }
        "Private" -> { val lk = listOf(0 to "At once", 30 to "30 s", 60 to "1 minute", 300 to "5 minutes")
            box.addView(hbox(a).apply { background = Ui.fillBg(a, 26); val q = Ui.dp(a, 24); setPadding(q, q, Ui.dp(a, 18), q); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, Ui.dp(a, 4), 0, Ui.dp(a, 20)) }; isFocusable = true; Ui.pressable(this); addView(IconView(a, "lock", Ui.onFill, 30))
                addView(vbox(a).apply { setPadding(Ui.dp(a, 18), 0, 0, 0); addView(Ui.label(a, "Hidden files", 18f, Ui.onFill, true).apply { typeface = Ui.head }); addView(Ui.label(a, if (Lock.has) "Opens with your PIN" + (if (Lock.finger && Lock.canFinger(a)) " or finger" else "") else "Make a PIN first", 13f, Ui.onFill).apply { setPadding(0, Ui.dp(a, 6), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)); addView(IconView(a, "chevron", Ui.onFill, 22)); setOnClickListener { Act.ready(a) { Lock.guard(a) { a.open("Private", PrivatePage(a)) } } } })
            card(sw("Lock the app", Lock.app, "Ask for the PIN when Gallery opens") { on -> Lock.guard(a) { Lock.app = on; a.toast(if (on) "The app is locked from now on" else "The app lock is off") } }, if (Lock.has && Lock.canFinger(a)) sw("Fingerprint", Lock.finger, "Use your finger in place of the PIN") { Lock.finger = it } else null, linkRow(a, "lock", if (Lock.has) "Change the PIN" else "Make a PIN", "") { Lock.change(a) { a.toast("The PIN is set"); start() } })
            if (Lock.has) card(pick("Lock again after leaving", lk.map { it.second }, lk.indexOfFirst { it.first == Lock.grace }.coerceAtLeast(0)) { Lock.grace = lk[it].first }) }
        else -> { val say = Ui.bigNum(a, "", 30f); val sub = Ui.label(a, "", 13f, Ui.muted).apply { setPadding(0, Ui.dp(a, 7), 0, Ui.dp(a, 14)) }; box.addView(Ui.card(a).apply { addView(say); addView(sub); addView(Ui.button(a, "Read everything now") { a.askPerms(android.Manifest.permission.POST_NOTIFICATIONS) { a.startForegroundService(Intent(a, ScanService::class.java)); a.toast("Reading while Gallery is open. After that it goes on when the phone charges") } }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2) }) })
            box.addView(Ui.label(a, "New pictures are read by themselves. Many at once wait until the phone charges, to save the battery. Everything stays on this phone.", 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(Ui.dp(a, 6), 0, Ui.dp(a, 6), 0) }); bg { val d = Db.get(a.applicationContext); val done = d.count("en<>0 AND gone=0"); val all = d.count("gone=0"); ui { say.text = "%,d".format(java.util.Locale.ENGLISH, done); sub.text = "of ${"%,d".format(java.util.Locale.ENGLISH, all)} pictures and files are read" } } } } }
}
