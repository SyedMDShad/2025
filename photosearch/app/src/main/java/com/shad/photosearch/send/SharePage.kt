package com.shad.photosearch

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File

/** Any app of the phone can show a file; pictures and papers open here. */
fun openAny(a: Activity, f: File) { if (Docs.kind(f) != 0) { FileActivity.open(a, f); return }; val t = mimeOf(f.name); val i = Intent(Intent.ACTION_VIEW).setDataAndType(Docs.uri(a, f), t).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); if (t.startsWith("image/") || t.startsWith("video/")) i.setClass(a, ViewerActivity::class.java); try { a.startActivity(i) } catch (_: Exception) { android.widget.Toast.makeText(a, "No app can open it", android.widget.Toast.LENGTH_SHORT).show() } }

/** Sending and receiving on one page: what to send above, the door for others below, and what came in at the end. */
class SharePage(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); override val title = "Send and receive"; override val tag = "near"
    private val run = vbox(a); private val door = vbox(a); private val came = vbox(a); private var on = false; private var shown = ""; private var net = 0; private var arrived = -1; private var bar: android.widget.ProgressBar? = null; private var line: TextView? = null
    private val beat = object : Runnable { override fun run() { draw(); if (on) PageClock.next(this, 700) } }
    private val mac = MacCard(a) { val s = Sheet(a, "Send to ${Mac.name}"); s.box.addView(tiles(a, tile(a, "image", "Photos and videos", true) { s.close(); pictures(true) }, tile(a, "folder", "Any files", false) { s.close(); a.open("Choose files", AllPage(a, true)) })); s.show() }
    init { box.addView(Ui.card(a).apply { addView(Ui.title(a, "Send")); addView(tiles(a, tile(a, "image", "Photos and videos", true) { pictures() }, tile(a, "folder", "Any files", false) { a.open("Choose files", AllPage(a)) })); addView(Ui.label(a, "Full quality and no internet data, to any phone or computer on the same Wi-Fi or hotspot.", 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, Ui.dp(a, 4), 0, 0) }) }); box.addView(run); box.addView(mac.view); box.addView(door); box.addView(came) }
    private fun pictures(toMac: Boolean = false) { PickActivity.many = null; a.ask(Intent(a, PickActivity::class.java).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true).putExtra("inside", true)) { val l = PickActivity.many; PickActivity.many = null; if (!l.isNullOrEmpty()) Near.open(a, l.map { File(it.path) }, toMac) } }
    override fun start() { on = true; mac.draw(); shown = ""; arrived = -1; PageClock.stop(beat); beat.run() }
    override fun stop() { on = false; PageClock.stop(beat) }
    private fun draw() { val b = Take.box; val q = Take.question; val r = Near.round; val sending = Near.busy; val g = Take.gates; if (net >= g.size) net = 0
        val now = b?.gots?.lastOrNull { it.state == Give.WAIT }?.takeIf { Take.on }; val k = "$sending ${Take.on} ${b?.code} $net ${g.joinToString { it.link }} ${Take.trouble} ${Take.other} ${q != null} ${now != null}"
        if (k != shown) { shown = k; bar = null; line = null; run.removeAllViews(); door.removeAllViews()
            if (sending && r != null) run.addView(Ui.card(a).apply { addView(linkRow(a, "send", "Sending ${n(r.gives.size, "file")}", "Touch to see it") { NearActivity.give = null; a.startActivity(Intent(a, NearActivity::class.java)) }) })
            if (q != null) run.addView(Ui.card(a).apply { addView(Ui.label(a, "${q.from} wants to send you ${n(q.n, "file")}", 17f, Ui.text, true).apply { setLineSpacing(0f, 1.1f) }); addView(Ui.label(a, fmtBytes(q.total.toDouble()), 13.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 14)) }); addView(LinearLayout(a).apply { addView(Ui.button(a, "Decline", false) { q.answer(false) }.apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(a, 10) } }); addView(Ui.button(a, "Accept") { q.answer(true) }.apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }) }) })
            if (now != null) run.addView(Ui.card(a).apply { addView(Ui.label(a, "Receiving", 17f, Ui.text, true)); line = Ui.label(a, "", 13.5f, Ui.muted).apply { maxLines = 2; setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 10)) }; addView(line); bar = android.widget.ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000; progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent) }; addView(bar, LinearLayout.LayoutParams(-1, Ui.dp(a, 10))) })
            drawDoor(b, g) }
        if (now != null) { bar?.progress = (now.out * 1000 / maxOf(1, now.size)).toInt(); line?.text = "${now.name}\n${fmtBytes(now.out.toDouble())} of ${fmtBytes(now.size.toDouble())}" + if (Take.speed > 1000) ", ${fmtBytes(Take.speed.toDouble())}/s" else "" }
        val c = b?.gots?.count { it.state == Give.ARRIVED } ?: 0; if (c != arrived) { arrived = c; list() } }
    private fun drawDoor(b: Inbox?, g: List<Lan.Gate>) = door.addView(Ui.card(a).apply { val live = Take.on && b != null
        addView(hbox(a).apply { addView(vbox(a).apply { addView(Ui.title(a, "Receive").apply { setPadding(0, 0, 0, Ui.dp(a, 4)) }); addView(Ui.label(a, if (live) "Phones with Gallery see this phone as ${Take.name(a)}" else b?.end?.takeIf { it.startsWith("Turned off after") } ?: "From any phone or computer nearby", 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f) }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(a, 12) }); addView(SwitchView(a, live) { v -> if (v) Act.ready(a) { if (Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) a.askPerms(android.Manifest.permission.POST_NOTIFICATIONS) { }; try { Take.begin(a) } catch (e: Exception) { Take.end(); a.toast("It could not start: ${e.message}") } } else Take.end(); shown = ""; mainHandler.postDelayed({ if (on) draw() }, 250) }) })
        if (!live) return@apply
        if (g.isEmpty()) { addView(Ui.label(a, Take.trouble.ifEmpty { "This phone is on no Wi-Fi and its hotspot is off. Turn one of them on, then the code shows here by itself." }, 14.5f, Ui.text).apply { setLineSpacing(0f, 1.15f); setPadding(0, Ui.dp(a, 16), 0, Ui.dp(a, 12)) }); addView(Ui.button(a, "Open network settings", false) { try { a.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) } catch (_: Exception) { } }); return@apply }
        if (g.size > 1) addView(flow(a).apply { setPadding(0, Ui.dp(a, 12), 0, 0); g.forEachIndexed { i, x -> addView(Ui.chip(a, x.net.word, i == net) { net = i; draw() }) } }); val x = g[net]; val s = Ui.dp(a, 220)
        addView(ImageView(a).apply { setImageBitmap(qr(x.link + "?k=" + b!!.code, 600)); contentDescription = "Code to scan with the other phone"; rounded(this, 16) }, LinearLayout.LayoutParams(s, s).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = Ui.dp(a, 16); bottomMargin = Ui.dp(a, 14) })
        addView(Ui.label(a, x.link.removePrefix("http://").removeSuffix("/"), 20f, Ui.text, true).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(-1, -2); setTextIsSelectable(true) }); addView(Ui.label(a, "Code  ${b!!.code}", 20f, Ui.accent, true).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(-1, -2); setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 12)); setTextIsSelectable(true) })
        addView(Ui.label(a, "On a phone: scan this with its camera.\nOn a computer: open this address in its browser and write the code." + (if (Take.other) "\n\nAnother app on this phone already takes the files that other phones send without the code." else ""), 13f, Ui.muted).apply { setLineSpacing(0f, 1.2f) }) })
    private fun list() { bg { val l = Take.last(a, 8); ui { came.removeAllViews(); if (l.isNotEmpty()) came.addView(Ui.card(a).apply { addView(clearHead(a, "Received", "These lines go away. The files stay in your gallery and in Downloads.") { bg { Past.clear(a.applicationContext, "take", Take.all()); ui { arrived = -1; list() } } }); for ((f, t) in l) addView(fileRow(a, f, "${fmtBytes(f.length().toDouble())}  ·  ${day(t)}") { openAny(a, f) }) }) } } }
}
