package com.shad.photosearch

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File

class NearActivity : Host() {
    companion object { var give: List<File>? = null }
    private var ended = false
    override fun home(): Screen = NearPage(this)
    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); Lib.load(applicationContext); super.onCreate(b); val l = give; give = null
        if (l != null) { if (!take(l)) return } else if (Near.round == null && Near.sent(this).isEmpty()) { finish(); return }
        if (intent.getBooleanExtra("end", false)) end() }
    /** a new sending begins on this page */
    private fun take(l: List<File>): Boolean { if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) askPerms(android.Manifest.permission.POST_NOTIFICATIONS) { }
        val mac = Near.toMac; Near.toMac = false; ended = false; try { val r = Near.begin(this, l); if (mac) Mac.send(r) } catch (e: Exception) { toast("It could not start: ${e.message}"); finish(); return false }; (page as? NearPage)?.start(); return true }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i); val l = give; give = null; if (l != null) { take(l); return }; if (i.getBooleanExtra("end", false)) { ended = false; end() } }
    /** the question comes once by itself; the page keeps a button for it */
    fun end() { if (ended) return; ended = true; Lib.load(applicationContext, true) { Near.askDelete(this) { (page as? NearPage)?.start() } } }
    override fun leave() { if (Near.busy) toast("It goes on. Cancel is in the notification"); finish() }
}

class NearPage(private val a: NearActivity) : Screen {
    override val title = "Send"; private val box = vbox(a); override val view: View = scroll(a, box)
    private val state = Ui.card(a); private val mac = Ui.card(a); private var macShown = ""; private val phones = Ui.card(a); private val code = Ui.card(a); private val peers = LinkedHashMap<String, Lan.Peer>(); private var on = false; private var looking = false; private var looked = false; private var shown = ""; private var net = 0; private var live = false
    private val big = Ui.label(a, "", 19f, Ui.text, true); private val small = Ui.label(a, "", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 10)) }; private val bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000; progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent) }; private val acts = flow(a)
    init { state.addView(big); state.addView(small); state.addView(bar, LinearLayout.LayoutParams(-1, Ui.dp(a, 10))); state.addView(acts, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(a, 12) }); box.addView(state); box.addView(mac); box.addView(phones); box.addView(code) }
    private val beat = object : Runnable { override fun run() { draw(); if (on) PageClock.next(this, 700) } }
    override fun start() { on = true; shown = "?"; PageClock.stop(beat); Mac.look(); beat.run(); look() }
    override fun stop() { on = false; PageClock.stop(beat) }
    private fun look() { if (looking || !on || !Near.busy || Near.round?.pushing == true) return; looking = true; Thread { val now = java.util.Collections.synchronizedMap(LinkedHashMap<String, Lan.Peer>()); try { Lan.peers { p -> now[p.host] = p; ui { if (peers.put(p.host, p) == null) list() } } } catch (_: Throwable) { }
        ui { looking = false; looked = true; peers.keys.retainAll(now.keys); list(); mainHandler.postDelayed({ look() }, 9000) } }.start() }
    private fun list() { val r = Near.round; phones.visibility = if (r == null || r.over || r.pushing || r.visitors > 0) View.GONE else View.VISIBLE; phones.removeAllViews(); phones.addView(Ui.title(a, "Ready to receive"))
        for (p in peers.values) phones.addView(linkRow(a, "phone", p.name, "Tap to send. It asks there first") { Near.send(a, p); draw() })
        if (peers.isEmpty()) phones.addView(Ui.label(a, if (looked) "None found on this network. With Gallery on the other phone too: Tools, Send and receive, Receive. The code below works for every phone and computer, no app needed there." else "Looking for phones…", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f) }) }
    /** The MacBook stands here at all times: before, during and after a sending, found or not. */
    private fun drawMac(r: Round?) { val t = Mac.word(r); val k = "${Mac.on} ${Mac.name} $t"; if (k == macShown) return; macShown = k; mac.removeAllViews(); mac.addView(linkRow(a, "mac", Mac.name, t) { tapMac() }) }
    private fun tapMac() { val r = Near.round
        if (!Mac.on) { a.startActivity(Intent(a, HomeActivity::class.java).putExtra("near", true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)); return }
        if (r != null && r.pushing) { a.toast("Something is being sent now"); return }
        if (r != null && !r.over) { Mac.send(r); draw(); return }
        // over: the rest goes, or all of it when another device got the files before
        val l = r?.let { x -> (if (x.done == x.gives.size && x.mac.isEmpty()) x.gives else x.gives.filter { it.state != Give.ARRIVED && it.state != Give.HANDED }).map { it.file }.filter { it.isFile } } ?: emptyList()
        if (l.isEmpty()) { Mac.look(); a.toast("These files are sent. Choose others in Send and receive"); draw() } else again(l, true) }
    private fun again(l: List<File>, toMac: Boolean) { live = false; val r = Near.begin(a, l); if (toMac) Mac.send(r); start() }
    private fun draw() { val r = Near.round; drawMac(r)
        if (r == null) { state.visibility = if (Near.sent(a).isEmpty()) View.GONE else View.VISIBLE; phones.visibility = View.GONE; code.visibility = View.GONE; bar.visibility = View.GONE; big.text = "Sending finished"; small.text = "The files arrived and were checked."; if (shown != "old") { shown = "old"; acts.removeAllViews(); ask() }; return }
        state.visibility = View.VISIBLE; val going = r.moved.get() > 0 || r.pushing; if (!r.over) live = true
        big.text = if (r.over) (if (r.done == r.gives.size) "Sent" else if (r.done == 0) "Nothing was sent" else "Stopped") else if (going) "Sending ${n(r.gives.size, "file")}" else "${n(r.gives.size, "file")}, ${fmtBytes(r.bytes.toDouble())}"
        small.text = if (r.over) Near.words(r) else if (r.waiting) "The connection to ${r.mac} is gone. It goes on by itself where it stopped when it is back." else if (going) "${r.done} of ${r.gives.size} done, ${fmtBytes(r.sent.toDouble())} of ${fmtBytes(r.bytes.toDouble())}" + (if (Near.speed > 1000) ", ${fmtBytes(Near.speed.toDouble())}/s" else if (r.pushing && r.moved.get() < 1_000_000) (if (r.mac.isNotEmpty()) "" else if (Mac.seeking) ". Looking for the MacBook" else ". Accept it on the other phone") else "") + "\nYou can use other apps meanwhile." else "Both must be on the same Wi-Fi, or one on the other's hotspot. A VPN can stay on."
        bar.visibility = if (going && !r.over) View.VISIBLE else View.GONE; bar.progress = (r.sent * 1000 / maxOf(1, r.bytes)).toInt()
        val key = "${r.code} ${r.over} ${r.pushing} ${going} ${r.visitors > 0} $net ${Near.trouble} " + Near.gates.joinToString { it.link }; if (key == shown) return; shown = key
        acts.removeAllViews(); if (!r.over) acts.addView(Ui.button(a, "Cancel", false) { r.close("Cancelled") }) else { ask(); if (!r.checked && r.gives.any { it.state == Give.FAILED || it.state == Give.WAIT }) acts.addView(Ui.button(a, "Send the rest again") { val l = r.gives.filter { it.state != Give.ARRIVED && it.state != Give.HANDED }.map { it.file }.filter { it.isFile }; if (l.isEmpty()) a.toast("These files are gone from this phone") else again(l, false) }); acts.addView(Ui.button(a, "Close", false) { a.finish() }) }
        list(); drawCode(r); if (r.over && live && r.gives.any { it.state == Give.ARRIVED }) { live = false; mainHandler.postDelayed({ if (on) { Near.keep(a, r); a.end() } }, 900) }   // kept here too: the service writes it down up to a second later, and then the question would find nothing }
    private fun ask() { if (Near.sent(a).isNotEmpty()) acts.addView(Ui.button(a, "Keep or delete on phone") { Near.askDelete(a) { shown = "?"; draw() } }) }
    private fun drawCode(r: Round) { code.removeAllViews(); if (r.over || r.pushing) { code.visibility = View.GONE; return }; code.visibility = View.VISIBLE; code.addView(Ui.title(a, "Any phone or computer")); val g = Near.gates
        if (g.isEmpty()) { code.addView(Ui.label(a, Near.trouble.ifEmpty { "This phone is on no Wi-Fi and its hotspot is off. Turn one of them on, then the code shows here by itself." }, 14.5f, Ui.text).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 12)) }); code.addView(Ui.button(a, "Open network settings", false) { try { a.startActivity(Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS)) } catch (_: Exception) { } }); return }
        if (net >= g.size) net = 0; if (g.size > 1) code.addView(flow(a).apply { g.forEachIndexed { i, x -> addView(Ui.chip(a, x.net.word, i == net) { net = i; draw() }) } }); val x = g[net]; val link = x.link + "?k=" + r.code; val s = Ui.dp(a, 230)
        code.addView(ImageView(a).apply { setImageBitmap(qr(link, 600)); contentDescription = "Code to scan with the other phone"; rounded(this, 16) }, LinearLayout.LayoutParams(s, s).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = Ui.dp(a, 8); bottomMargin = Ui.dp(a, 14) })
        code.addView(Ui.label(a, "On a phone: scan this with its camera.\nOn a computer: open this address in its browser and write the code.", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.2f) })
        code.addView(Ui.label(a, x.link.removePrefix("http://").removeSuffix("/"), 21f, Ui.text, true).apply { setPadding(0, Ui.dp(a, 12), 0, 0); setTextIsSelectable(true) }); code.addView(Ui.label(a, "Code  ${r.code}", 21f, Ui.accent, true).apply { setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 12)); setTextIsSelectable(true) })
        code.addView(Ui.label(a, (if (Lan.vpn()) "If the page does not open there: your VPN app must not block connections outside the VPN. " else "") + "Only these files can be seen, and only with this code. It closes when they are sent.", 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.2f) }) }
}
