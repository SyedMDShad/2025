package com.shad.photosearch

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Sending to a phone or a computer nearby. There is one transfer at a time, and it goes on without the page. */
object Near {
    /** the next files go straight to the MacBook */
    var toMac = false
    @Volatile var round: Round? = null; @Volatile var gates: List<Lan.Gate> = emptyList(); @Volatile var speed = 0L; @Volatile var trouble = ""
    val busy get() = round?.over == false
    private const val IDLE = 10 * 60_000L

    fun may(f: File) = f.isFile && f.canRead() && !f.path.startsWith(Safe.privateDir.path)
    fun begin(c: Context, l: List<File>): Round { val app = c.applicationContext; round?.close("Stopped, because something else is sent now"); gates.forEach { it.close() }; gates = emptyList(); speed = 0; trouble = ""; File(app.filesDir, "sent.json").delete()
        val r = Round(l.filter { may(it) }.distinctBy { it.path }, Build.MODEL, { app.assets.open("near.html").use { it.readBytes() } }); round = r; trouble = "Opening the way…"; app.startForegroundService(Intent(app, NearService::class.java)); return r }
    /** a door on every local network the phone is on now; doors of networks that are gone close */
    @Synchronized fun open(r: Round) { if (r !== round || r.over) return; val n = Lan.nets(); val keep = gates.filter { g -> g.alive && n.any { it.ip == g.net.ip } }; gates.filter { it !in keep }.forEach { it.close() }
        if (n.isEmpty()) trouble = ""
        gates = keep + n.filter { x -> keep.none { it.net.ip == x.ip } }.mapNotNull { try { Lan.Gate(it, r).also { trouble = "" } } catch (e: Exception) { trouble = "The phone did not let Gallery open the way (${e.message ?: e.javaClass.simpleName})"; null } } }
    fun send(c: Context, p: Lan.Peer) { val r = round ?: return; if (r.pushing || r.over) return; val id = me(c)
        Thread { try { r.push({ val n = Lan.nets().firstOrNull { it.name == p.net.name } ?: throw Round.Refused("The Wi-Fi or hotspot is off"); try { Lan.dial(n, p.host, Lan.DROP, 5000) } catch (e: Exception) { throw Round.Refused("No answer from ${p.name}" + if (Lan.vpn()) ". If it has a VPN too, turn that off there for a moment" else "") } }, p.host, Build.MODEL, id) } catch (e: Throwable) { r.close(if (e is Exception) "It broke off (${e.message ?: e.javaClass.simpleName})" else "The phone ran out of memory") } }.start() }
    fun me(c: Context): String { val s = c.getSharedPreferences("mp", 0); return s.getString("near_id", null) ?: java.util.UUID.randomUUID().toString().take(12).also { s.edit().putString("near_id", it).apply() } }

    /** looks after the transfer once a second; true when it is over */
    fun tick(r: Round, last: Long): Long { val m = r.moved.get(); speed = (speed + (m - last)) / 2
        if (!r.over && !r.pushing) { val now = System.currentTimeMillis(); val all = r.gives.all { it.state != Give.WAIT }
            if (all && now - r.lastAt > 12_000) r.close(if (r.done == r.gives.size) "done" else "") else if (now - r.lastAt > IDLE) r.close(if (r.done == 0) "Closed, because nobody took the files for 10 minutes" else "Closed after 10 quiet minutes") }
        return m }
    fun words(r: Round): String { val a = r.gives.size; val d = r.done; val h = r.gives.count { it.state == Give.HANDED }; val bad = r.gives.filter { it.state == Give.FAILED && it.why.isNotEmpty() && it.why != r.end }
        val s = when { r.mac.isNotEmpty() && d == a -> (if (a == 1) "The file is" else "All $a files are") + " on ${r.mac} now, in Downloads, ${Mac.PLACE}." + if (r.checked) " Checked byte for byte." else ""; r.checked -> (if (a == 1) "The file" else "All $a files") + " arrived in full, checked byte for byte."; d == a -> "$a of $a were sent. ${n(h, "big file")} went as a browser download, which cannot be checked from here."; else -> "$d of $a arrived." + (r.end ?: "").let { if (it.isEmpty() || it == "done") "" else " $it." } }
        return s + if (bad.isEmpty()) "" else " Not sent: " + bad.take(3).joinToString(", ") { "${it.name} (${it.why})" } + if (bad.size > 3) " and ${bad.size - 3} more" else "" }

    // ── what arrived, so the question about deleting can still be asked when the app was closed meanwhile ──
    private fun file(c: Context) = File(c.filesDir, "sent.json")
    fun keep(c: Context, r: Round) { val l = r.gives.filter { it.state == Give.ARRIVED }; if (l.isEmpty()) return; try { val a = JSONArray(); for (g in l) a.put(JSONObject().put("p", g.file.path).put("s", g.size).put("t", g.time)); file(c).writeText(a.toString()) } catch (_: Exception) { } }
    fun forget(c: Context) { file(c).delete(); c.getSystemService(NotificationManager::class.java).cancel(NearService.END) }
    /** only files that are still exactly what was sent */
    fun sent(c: Context): List<File> = try { val a = JSONArray(file(c).readText()); (0 until a.length()).map { a.getJSONObject(it) }.mapNotNull { o -> File(o.getString("p")).takeIf { it.isFile && it.length() == o.getLong("s") && it.lastModified() == o.getLong("t") } } } catch (_: Exception) { emptyList() }

    /** Asks about the files that arrived. Nothing is ever deleted without the answer, and all of it goes to the bin. */
    fun askDelete(a: Activity, after: () -> Unit = {}) { val app = a.applicationContext; bg { val f = sent(app); val by = Lib.open().associateBy { it.path }; val m = f.mapNotNull { by[it.path] }; val rest = f.size - m.size; val size = m.sumOf { File(it.path).length() }
        ui { if (a.isDestroyed || f.isEmpty()) return@ui
            if (m.isEmpty()) { forget(app); return@ui }
            Sheet(a, "Sent. What about this phone?", (if (f.size == 1) "The file" else "${f.size} files") + " arrived and the copy is the same, byte for byte." + (if (rest > 0) "\n\n${n(rest, "document")} always stay here, because the bin takes only pictures and videos." else "")).apply {
                row("check", "Keep on phone", "Nothing to do, it stays as it is") { forget(app); after() }
                // Act.trash asks two times before anything goes
                row("trash", "Delete from phone", "${n(m.size, "file")}, ${fmtBytes(size.toDouble())}. You are asked twice, and the bin keeps them 30 days", Ui.bad) { val still = sent(app).map { it.path }.toSet(); Act.trash(a, m.filter { it.path in still }) { forget(app); after() } } }.show() } } }

    /** "Nearby phone" first, the phone's own share list second. Files from Private only get the second one. */
    fun choose(a: Activity, l: List<File>, other: () -> Unit) { if (l.isEmpty() || l.any { !may(it) }) { other(); return }
        val s = Sheet(a, "Share ${n(l.size, "file")}"); s.box.addView(tiles(a, tile(a, "hotspot", "Nearby phone or computer", true, "Full quality, no internet") { s.close(); open(a, l) }, tile(a, "send", "Other apps", false, "WhatsApp, Messenger, mail") { s.close(); other() })); s.show() }
    fun open(a: Activity, l: List<File>, mac: Boolean = false) { fun go() { NearActivity.give = l; toMac = mac; a.startActivity(Intent(a, NearActivity::class.java)) }
        if (busy) Sheet(a, "Another transfer is still open", round?.let { "${it.done} of ${it.gives.size} files are sent." } ?: "").apply { row("next", "Show it") { NearActivity.give = null; a.startActivity(Intent(a, NearActivity::class.java)) }; row("close", "Stop it and send these", "", Ui.bad) { go() } }.show() else go() }
}

/** Keeps the transfer going while other apps are used or the screen is off. */
class NearService : Service() {
    private var run = false; private var wake: PowerManager.WakeLock? = null; private var wifi: WifiManager.WifiLock? = null; private lateinit var nm: NotificationManager
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int { nm = getSystemService(NotificationManager::class.java); nm.createNotificationChannel(NotificationChannel("near", "Sending nearby", NotificationManager.IMPORTANCE_LOW)); nm.createNotificationChannel(NotificationChannel("nearend", "Sending finished", NotificationManager.IMPORTANCE_DEFAULT))
        if (i?.action == "cancel") Near.round?.close("Cancelled")
        val r = Near.round; try { startForeground(RUN, note(r), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) } catch (e: Exception) { Near.trouble = "Android did not let it run in the background, so keep this page open"; if (r == null) stopSelf() }
        if (r == null) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY }
        if (!run) { run = true; Thread { try { loop() } finally { hold(false); ui { run = false; if (Near.busy) startService(Intent(this, NearService::class.java)) else { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() } } } }.start() }; return START_NOT_STICKY }
    private fun loop() { var r = Near.round ?: return; var last = 0L; var k = 0; var shown = ""; var moved = 0L
        while (true) { val x = Near.round ?: return; if (x !== r) { finish(r); r = x; last = 0; moved = 0 }; if (r.over) break
            val m = Near.tick(r, last); if (m != last || r.pushing) moved = System.currentTimeMillis(); last = m; hold(System.currentTimeMillis() - moved < 20_000); if (k++ % 3 == 0) Near.open(r)
            val t = text(r); if (t != shown) { shown = t; nm.notify(RUN, note(r)) }; Thread.sleep(1000) }
        Near.gates.forEach { it.close() }; Near.speed = 0; finish(r) }
    private fun finish(r: Round) { if (r.done == 0 && r.end?.startsWith("Cancelled") == true) return; Near.keep(this, r)
        nm.notify(END, Notification.Builder(this, "nearend").setSmallIcon(android.R.drawable.stat_sys_upload_done).setContentTitle(if (r.done == r.gives.size) "Sending finished" else if (r.done == 0) "Nothing was sent" else "Sending stopped").setContentText(Near.words(r)).setStyle(Notification.BigTextStyle().bigText(Near.words(r) + if (r.gives.any { it.state == Give.ARRIVED }) "\nThey stay on this phone. Tap if you want to delete them here." else "")).setAutoCancel(true).setContentIntent(open(2)).apply { if (r.gives.any { it.state == Give.ARRIVED }) addAction(Notification.Action.Builder(null, "Delete from phone…", open(2)).build()) }.build()) }
    private fun open(k: Int) = PendingIntent.getActivity(this, k, Intent(this, NearActivity::class.java).putExtra("end", k == 2).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun text(r: Round) = if (r.waiting) "The connection is gone. It goes on by itself when it is back" else if (r.moved.get() == 0L && r.mac.isEmpty()) "Waiting for the other phone or computer" else "${r.done} of ${r.gives.size}, ${fmtBytes(r.sent.toDouble())} of ${fmtBytes(r.bytes.toDouble())}" + if (Near.speed > 1000) ", ${fmtBytes(Near.speed.toDouble())}/s" else ""
    private fun note(r: Round?): Notification { val b = Notification.Builder(this, "near").setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle(r?.let { "Sending ${n(it.gives.size, "file")}" } ?: "Sending").setOnlyAlertOnce(true).setOngoing(true).setContentIntent(open(1)).setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        if (r != null) { b.setContentText(text(r)); if (r.moved.get() > 0) b.setProgress(1000, (r.sent * 1000 / maxOf(1, r.bytes)).toInt(), false) }
        val no = PendingIntent.getService(this, 3, Intent(this, NearService::class.java).setAction("cancel"), PendingIntent.FLAG_IMMUTABLE); return b.addAction(Notification.Action.Builder(null, "Cancel", no).build()).build() }
    @Suppress("DEPRECATION") private fun hold(on: Boolean) { try { if (on) { if (wake == null) { wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gallery:near").apply { setReferenceCounted(false); acquire(6 * 3_600_000L) }; wifi = applicationContext.getSystemService(WifiManager::class.java).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "gallery:near").apply { setReferenceCounted(false); acquire() } } }
        else { wake?.let { if (it.isHeld) it.release() }; wifi?.let { if (it.isHeld) it.release() }; wake = null; wifi = null } } catch (_: Exception) { } }
    companion object { const val RUN = 41; const val END = 42 }
}

class NearActivity : Host() {
    companion object { var give: List<File>? = null }
    private var ended = false
    override fun home(): Screen = NearPage(this)
    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); Lib.load(applicationContext); super.onCreate(b); val l = give; give = null
        if (l != null) { if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) askPerms(android.Manifest.permission.POST_NOTIFICATIONS) { }
            val mac = Near.toMac; Near.toMac = false; try { val r = Near.begin(this, l); if (mac) Mac.send(r) } catch (e: Exception) { toast("It could not start: ${e.message}"); finish(); return }; (page as? NearPage)?.start() }
        else if (Near.round == null && Near.sent(this).isEmpty()) { finish(); return }
        if (intent.getBooleanExtra("end", false)) end() }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i); if (i.getBooleanExtra("end", false)) { ended = false; end() } }
    /** the question comes once by itself; the page keeps a button for it */
    fun end() { if (ended) return; ended = true; Lib.load(applicationContext, true) { Near.askDelete(this) { (page as? NearPage)?.start() } } }
    override fun leave() { if (Near.busy) toast("It goes on. Cancel is in the notification"); finish() }
}

class NearPage(private val a: NearActivity) : Screen {
    override val title = "Nearby phone"; private val box = vbox(a); override val view: View = scroll(a, box)
    private val state = Ui.card(a); private val phones = Ui.card(a); private val code = Ui.card(a); private val peers = LinkedHashMap<String, Lan.Peer>(); private var on = false; private var looking = false; private var looked = false; private var shown = ""; private var net = 0; private var live = false
    private val big = Ui.label(a, "", 19f, Ui.text, true); private val small = Ui.label(a, "", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 10)) }; private val bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000; progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent) }; private val acts = flow(a)
    init { state.addView(big); state.addView(small); state.addView(bar, LinearLayout.LayoutParams(-1, Ui.dp(a, 10))); state.addView(acts, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(a, 12) }); box.addView(state); box.addView(phones); box.addView(code) }
    private val beat = object : Runnable { override fun run() { draw(); if (on) PageClock.next(this, 700) } }
    override fun start() { on = true; shown = "?"; PageClock.stop(beat); beat.run(); look() }
    override fun stop() { on = false; PageClock.stop(beat) }
    private fun look() { if (looking || !on || !Near.busy || Near.round?.pushing == true) return; looking = true; Thread { val now = java.util.Collections.synchronizedMap(LinkedHashMap<String, Lan.Peer>()); try { Lan.peers { p -> now[p.host] = p; ui { if (peers.put(p.host, p) == null) list() } } } catch (_: Throwable) { }
        ui { looking = false; looked = true; peers.keys.retainAll(now.keys); list(); mainHandler.postDelayed({ look() }, 9000) } }.start() }
    private fun list() { val r = Near.round; phones.visibility = if (r == null || r.over || r.pushing || r.visitors > 0) View.GONE else View.VISIBLE; phones.removeAllViews(); phones.addView(Ui.title(a, "Ready to receive")); if (r != null && Mac.on) phones.addView(linkRow(a, "mac", Mac.name, "Tap to send. It goes into Downloads, ${Mac.PLACE}") { Mac.send(r); draw() })
        for (p in peers.values) phones.addView(linkRow(a, "phone", p.name, "Tap to send. It asks there first") { Near.send(a, p); draw() })
        if (peers.isEmpty()) phones.addView(Ui.label(a, if (looked) "None found on this network. With Gallery on the other phone too: Tools, Send and receive, Receive. The code below works for every phone and computer, no app needed there." else "Looking for phones…", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f) }) }
    private fun draw() { val r = Near.round
        if (r == null) { state.visibility = if (Near.sent(a).isEmpty()) View.GONE else View.VISIBLE; phones.visibility = View.GONE; code.visibility = View.GONE; bar.visibility = View.GONE; big.text = "Sending finished"; small.text = "The files arrived and were checked."; if (shown != "old") { shown = "old"; acts.removeAllViews(); ask() }; return }
        state.visibility = View.VISIBLE; val going = r.moved.get() > 0 || r.pushing; if (!r.over) live = true
        big.text = if (r.over) (if (r.done == r.gives.size) "Sent" else if (r.done == 0) "Nothing was sent" else "Stopped") else if (going) "Sending ${n(r.gives.size, "file")}" else "${n(r.gives.size, "file")}, ${fmtBytes(r.bytes.toDouble())}"
        small.text = if (r.over) Near.words(r) else if (r.waiting) "The connection to ${r.mac} is gone. It goes on by itself where it stopped when it is back." else if (going) "${r.done} of ${r.gives.size} done, ${fmtBytes(r.sent.toDouble())} of ${fmtBytes(r.bytes.toDouble())}" + (if (Near.speed > 1000) ", ${fmtBytes(Near.speed.toDouble())}/s" else if (r.pushing && r.moved.get() < 1_000_000) (if (r.mac.isEmpty()) ". Accept it on the other phone" else "") else "") + "\nYou can use other apps meanwhile." else "Both must be on the same Wi-Fi, or one on the other's hotspot. A VPN can stay on."
        bar.visibility = if (going && !r.over) View.VISIBLE else View.GONE; bar.progress = (r.sent * 1000 / maxOf(1, r.bytes)).toInt()
        val key = "${r.code} ${r.over} ${r.pushing} ${going} ${r.visitors > 0} $net ${Near.trouble} " + Near.gates.joinToString { it.link }; if (key == shown) return; shown = key
        acts.removeAllViews(); if (!r.over) acts.addView(Ui.button(a, "Cancel", false) { r.close("Cancelled") }) else { ask(); if (!r.checked && r.gives.any { it.state == Give.FAILED || it.state == Give.WAIT }) acts.addView(Ui.button(a, "Send the rest again") { val l = r.gives.filter { it.state != Give.ARRIVED && it.state != Give.HANDED }.map { it.file }.filter { it.isFile }; if (l.isEmpty()) a.toast("These files are gone from this phone") else { live = false; Near.begin(a, l); start() } }); acts.addView(Ui.button(a, "Close", false) { a.finish() }) }
        list(); drawCode(r); if (r.over && live && r.gives.any { it.state == Give.ARRIVED }) { live = false; mainHandler.postDelayed({ if (on) a.end() }, 900) } }
    private fun ask() { if (Near.sent(a).isNotEmpty()) acts.addView(Ui.button(a, "Keep or delete on phone") { Near.askDelete(a) { shown = "?"; draw() } }) }
    private fun drawCode(r: Round) { code.removeAllViews(); if (r.over || r.pushing) { code.visibility = View.GONE; return }; code.visibility = View.VISIBLE; code.addView(Ui.title(a, "Any phone or computer")); val g = Near.gates
        if (g.isEmpty()) { code.addView(Ui.label(a, Near.trouble.ifEmpty { "This phone is on no Wi-Fi and its hotspot is off. Turn one of them on, then the code shows here by itself." }, 14.5f, Ui.text).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 12)) }); code.addView(Ui.button(a, "Open network settings", false) { try { a.startActivity(Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS)) } catch (_: Exception) { } }); return }
        if (net >= g.size) net = 0; if (g.size > 1) code.addView(flow(a).apply { g.forEachIndexed { i, x -> addView(Ui.chip(a, x.net.word, i == net) { net = i; draw() }) } }); val x = g[net]; val link = x.link + "?k=" + r.code; val s = Ui.dp(a, 230)
        code.addView(ImageView(a).apply { setImageBitmap(qr(link, 600)); contentDescription = "Code to scan with the other phone"; rounded(this, 16) }, LinearLayout.LayoutParams(s, s).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = Ui.dp(a, 8); bottomMargin = Ui.dp(a, 14) })
        code.addView(Ui.label(a, "On a phone: scan this with its camera.\nOn a computer: open this address in its browser and write the code.", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.2f) })
        code.addView(Ui.label(a, x.link.removePrefix("http://").removeSuffix("/"), 21f, Ui.text, true).apply { setPadding(0, Ui.dp(a, 12), 0, 0); setTextIsSelectable(true) }); code.addView(Ui.label(a, "Code  ${r.code}", 21f, Ui.accent, true).apply { setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 12)); setTextIsSelectable(true) })
        code.addView(Ui.label(a, (if (Lan.vpn()) "If the page does not open there: your VPN app must not block connections outside the VPN. " else "") + "Only these files can be seen, and only with this code. It closes when they are sent.", 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.2f) }) }
}
