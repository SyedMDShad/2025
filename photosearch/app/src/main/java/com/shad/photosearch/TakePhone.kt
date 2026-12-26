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
import android.media.MediaScannerConnection
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.provider.MediaStore
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Receiving on this phone. It is on only while the owner wants it, and closes by itself after 15 quiet minutes. */
object Take {
    class Question(val from: String, val n: Int, val total: Long) { internal val latch = CountDownLatch(1); @Volatile var yes = false; fun answer(y: Boolean) { yes = y; latch.countDown() } }
    @Volatile var box: Inbox? = null; @Volatile var question: Question? = null; @Volatile var speed = 0L; @Volatile var trouble = ""; @Volatile var other = false
    @Volatile var gates: List<Lan.Gate> = emptyList(); private var drops: List<Lan.Gate> = emptyList()
    val on get() = box?.over == false
    val media get() = File(Safe.storage, "Pictures/Received"); val files get() = File(Safe.storage, "Download/Received")
    fun name(c: Context): String = (try { Settings.Global.getString(c.contentResolver, "device_name") } catch (_: Exception) { null })?.trim()?.take(40)?.ifEmpty { null } ?: Build.MODEL

    fun begin(c: Context) { if (on) return; val app = c.applicationContext; val part = File(files, ".part").apply { mkdirs(); try { File(this, ".nomedia").createNewFile() } catch (_: Exception) { }; listFiles()?.forEach { if (it.name.startsWith("in-") || it.name.startsWith("up-")) it.delete() } }
        speed = 0; trouble = "Opening the way…"; other = false; question = null
        box = Inbox(part, name(app), Near.me(app), { app.assets.open("take.html").use { it.readBytes() } }, { f, n, t -> ask(app, f, n, t) }, { f, n, t -> save(app, f, n, t) }); app.startForegroundService(Intent(app, TakeService::class.java)) }
    fun end(why: String = "Turned off") { question?.answer(false); box?.close(why); gates.forEach { it.close() }; drops.forEach { it.close() }; gates = emptyList(); drops = emptyList() }
    @Synchronized fun open(b: Inbox) { if (b !== box || b.over) return; val nets = Lan.nets(); fun List<Lan.Gate>.kept() = filter { g -> (g.alive && nets.any { it.ip == g.net.ip }).also { if (!it) g.close() } }
        val g = gates.kept(); val d = drops.kept(); if (nets.isEmpty()) trouble = ""
        gates = g + nets.filter { x -> g.none { it.net.ip == x.ip } }.mapNotNull { try { Lan.Gate(it, b, 8776..8786).also { trouble = "" } } catch (e: Exception) { trouble = "The phone did not let Gallery open the way (${e.message ?: e.javaClass.simpleName})"; null } }
        var taken = false; drops = d + nets.filter { x -> d.none { it.net.ip == x.ip } }.mapNotNull { try { Lan.Gate(it, b, Lan.DROP..Lan.DROP, true) } catch (_: Exception) { taken = true; null } }; other = taken }

    private fun ask(c: Context, from: String, n: Int, total: Long): Boolean { val q = Question(from, n, total); question = q; val nm = c.getSystemService(NotificationManager::class.java)
        fun act(k: Int, a: String) = Notification.Action.Builder(null, if (a == "yes") "Accept" else "Decline", PendingIntent.getService(c, k, Intent(c, TakeService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE)).build()
        try { nm.notify(ASK, Notification.Builder(c, "takeask").setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle("$from wants to send you ${n(n, "file")}").setContentText(fmtBytes(total.toDouble())).setContentIntent(page(c)).setAutoCancel(false).setTimeoutAfter(75_000).addAction(act(11, "no")).addAction(act(12, "yes")).build()) } catch (_: Exception) { }
        try { q.latch.await(75, TimeUnit.SECONDS) } catch (_: InterruptedException) { }; if (question === q) question = null; nm.cancel(ASK); return q.yes }
    fun page(c: Context): PendingIntent = PendingIntent.getActivity(c, 14, launchIntent(c).putExtra("near", true), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    @Synchronized fun save(c: Context, f: File, name: String, time: Long): File { val t = Round.type(name); val dir = (if (t.startsWith("image/") || t.startsWith("video/")) media else files).apply { mkdirs() }; var to = File(dir, name); var k = 1
        while (to.exists()) to = File(dir, name.substringBeforeLast('.') + " (${k++})" + (if ('.' in name) "." + name.substringAfterLast('.') else ""))
        if (!f.renameTo(to)) { f.copyTo(to); if (to.length() != f.length()) { to.delete(); throw java.io.IOException("not saved") }; f.delete() }; if (time > 0) to.setLastModified(time); Past.came(c, to); MediaScannerConnection.scanFile(c, arrayOf(to.path), null, null); return to }
    /** the newest of what came in, also from days ago */
    fun all(): List<File> = listOf(media, files).flatMap { it.listFiles()?.toList() ?: emptyList() }.filter { it.isFile && !it.name.startsWith(".") }
    fun last(c: Context, k: Int): List<Pair<File, Long>> { val t = Past.times(c); return Past.left(c, "take", all()).map { it to (t[it.path] ?: it.lastModified()) }.sortedByDescending { it.second }.take(k) }
    const val ASK = 44; const val RUN = 43; const val END = 45
}

class TakeService : Service() {
    private var run = false; private var wake: PowerManager.WakeLock? = null; private var wifi: WifiManager.WifiLock? = null
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int { val nm = getSystemService(NotificationManager::class.java); nm.createNotificationChannel(NotificationChannel("take", "Receiving", NotificationManager.IMPORTANCE_LOW)); nm.createNotificationChannel(NotificationChannel("takeask", "Someone wants to send files", NotificationManager.IMPORTANCE_HIGH)); nm.createNotificationChannel(NotificationChannel("takeend", "Files arrived", NotificationManager.IMPORTANCE_DEFAULT))
        when (i?.action) { "stop" -> Take.end(); "yes" -> Take.question?.answer(true); "no" -> Take.question?.answer(false) }
        try { startForeground(Take.RUN, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) } catch (_: Exception) { Take.trouble = "Android did not let it run in the background, so keep this page open" }
        if (!Take.on) { over(); return START_NOT_STICKY }
        if (!run) { run = true; Thread { try { loop() } finally { hold(false); ui { run = false; if (Take.on) startService(Intent(this, TakeService::class.java)) else over() } } }.start() }; return START_NOT_STICKY }
    private fun over() { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
    private fun loop() { val b = Take.box ?: return; val nm = getSystemService(NotificationManager::class.java); var last = 0L; var k = 0; var shown = ""; var moved = 0L; var told = 0
        while (!b.over && b === Take.box) { val now = System.currentTimeMillis(); val m = b.moved.get(); Take.speed = (Take.speed + (m - last)) / 2; if (m != last) moved = now; last = m; hold(now - moved < 20_000); if (k++ % 3 == 0) Take.open(b)
            val t = text(b); if (t != shown) { shown = t; nm.notify(Take.RUN, note()) }
            val a = b.gots.filter { it.state == Give.ARRIVED }; if (a.size > told && now - moved > 3000) { val x = a.drop(told); told = a.size; nm.notify(Take.END, Notification.Builder(this, "takeend").setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle("${n(x.size, "file")} arrived").setContentText(x.take(3).joinToString(", ") { it.name }).setAutoCancel(true).setContentIntent(Take.page(this)).build()); Lib.load(applicationContext, true) }
            if (now - maxOf(b.lastAt, moved) > 15 * 60_000L) Take.end("Turned off after 15 quiet minutes"); Thread.sleep(1000) }
        Take.speed = 0 }
    private fun text(b: Inbox): String { val l = b.gots; val g = l.lastOrNull { it.state == Give.WAIT }; return if (g != null) "${g.name}, ${fmtBytes(g.out.toDouble())} of ${fmtBytes(g.size.toDouble())}" else l.count { it.state == Give.ARRIVED }.let { if (it == 0) "Other phones and computers can send now" else "${n(it, "file")} arrived" } }
    private fun note(): Notification { val b = Take.box; val g = b?.gots?.lastOrNull { it.state == Give.WAIT }; val x = Notification.Builder(this, "take").setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle(if (g != null) "Receiving" else "Ready to receive").setContentText(b?.let { text(it) } ?: "").setOnlyAlertOnce(true).setOngoing(true).setContentIntent(Take.page(this)).setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        if (g != null) x.setProgress(1000, (g.out * 1000 / maxOf(1, g.size)).toInt(), false); return x.addAction(Notification.Action.Builder(null, "Turn off", PendingIntent.getService(this, 13, Intent(this, TakeService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)).build()).build() }
    @Suppress("DEPRECATION") private fun hold(on: Boolean) { try { if (on) { if (wake == null) { wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gallery:take").apply { setReferenceCounted(false); acquire(6 * 3_600_000L) }; wifi = applicationContext.getSystemService(WifiManager::class.java).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "gallery:take").apply { setReferenceCounted(false); acquire() } } }
        else { wake?.let { if (it.isHeld) it.release() }; wifi?.let { if (it.isHeld) it.release() }; wake = null; wifi = null } } catch (_: Exception) { } }
}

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
        addView(Ui.label(a, "On a phone: scan this with its camera.\nOn a computer: open this address in its browser and write the code." + (if (Take.other) "\n\nSYED Drop or SyedPlus on this phone already takes the files that other phones send without the code." else ""), 13f, Ui.muted).apply { setLineSpacing(0f, 1.2f) }) })
    private fun list() { bg { val l = Take.last(a, 8); ui { came.removeAllViews(); if (l.isNotEmpty()) came.addView(Ui.card(a).apply { addView(clearHead(a, "Received", "These lines go away. The files stay in your gallery and in Downloads.") { bg { Past.clear(a.applicationContext, "take", Take.all()); ui { arrived = -1; list() } } }); for ((f, t) in l) addView(fileRow(a, f, "${fmtBytes(f.length().toDouble())}  ·  ${day(t)}") { openAny(a, f) }) }) } } }
}
/** the name of a list and, beside it, the way to empty it */
fun clearHead(a: Activity, name: String, sub: String, act: () -> Unit): View = hbox(a).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, Ui.dp(a, 8)); addView(Ui.title(a, name).apply { setPadding(0, 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f)); addView(Ui.chip(a, "Clear history", false) { Sheet(a, "Clear this history?", sub).apply { buttons("Clear history") { act(); true } }.show() }) }
fun mimeOf(name: String) = Docs.mime(File(name))
fun day(t: Long): String = java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.ENGLISH).format(java.util.Date(t))
/** a file with its small picture, or a sign for what it is */
private fun fileIcon(a: Activity, name: String, path: String): View { val t = mimeOf(name); return if (t.startsWith("image/") || t.startsWith("video/")) ImageView(a).apply { val s = Ui.dp(a, 44); layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = Ui.dp(a, 12) }; scaleType = ImageView.ScaleType.CENTER_CROP; rounded(this, 12); setBackgroundColor(Ui.track); Glide.with(a).load(File(path)).override(160).centerCrop().into(this) } else iconTile(a, AllPage.icon(AllPage.kind(name)), Ui.accent, 44) }
fun fileRow(a: Activity, f: File, sub: String, act: () -> Unit): View = hbox(a).apply { minimumHeight = Ui.dp(a, 60); setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6)); addView(fileIcon(a, f.name, f.path)); addView(vbox(a).apply { addView(Ui.label(a, f.name, 14.5f, Ui.text).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE }); addView(Ui.label(a, sub, 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 4), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)); isFocusable = true; Ui.pressable(this); setOnClickListener { act() } }

/** Every file of the phone, to choose what is sent. Kind, folder, search and order work together. */
class AllPage(private val a: MainActivity, private val toMac: Boolean = false) : Screen {
    class F(val path: String, val size: Long, val time: Long) { val name = path.substringAfterLast('/'); val dir = path.substringBeforeLast('/'); val kind = kind(name) }
    companion object { val KINDS = listOf("All", "Photos", "Videos", "Audio", "Documents", "Apps", "Zip", "Other")
        private val DOC = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "md", "rtf", "odt", "ods", "epub", "html", "json", "xml", "srt"); private val ZIP = setOf("zip", "rar", "7z", "tar", "gz", "iso")
        fun kind(n: String): Int { val e = n.substringAfterLast('.', "").lowercase(); val t = mimeOf(n); return when { e == "apk" || e == "apks" || e == "xapk" -> 5; e in ZIP -> 6; e in DOC -> 4; t.startsWith("image/") -> 1; t.startsWith("video/") -> 2; t.startsWith("audio/") -> 3; else -> 7 } }
        fun icon(k: Int) = listOf("folder", "image", "video", "audio", "doc", "app", "archive", "doc")[k]
        fun all(c: Context): List<F> { val o = ArrayList<F>(); val root = Safe.storage.path; val no = Safe.privateDir.path
            try { c.contentResolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), arrayOf("_data", "_size", "date_modified"), "_size > 0", null, null)?.use { q -> while (q.moveToNext()) { val p = q.getString(0) ?: continue; if (p.startsWith(no) || "/." in p || p.startsWith("$root/Android/")) continue; o += F(p, q.getLong(1), q.getLong(2) * 1000) } } } catch (_: Exception) { }; return o } }
    override val title = "Choose files"; private val box = vbox(a); override val view: View = box; private val list = RecyclerView(a); private var all: List<F> = emptyList(); private var l: List<F> = emptyList(); private val chosen = LinkedHashSet<F>(); private var kind = 0; private var dir = ""; private var order = 0; private var turn = 0; private var got = false
    private val find = edit(a, "Search by name"); private val chips = flow(a); private val none = Ui.label(a, "Looking for your files…", 14.5f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(Ui.dp(a, 30), Ui.dp(a, 30), Ui.dp(a, 30), 0) }; private val go = Ui.button(a, "Send") { if (chosen.isNotEmpty()) Near.open(a, chosen.map { File(it.path) }, toMac) }
    private class H(val row: LinearLayout) : RecyclerView.ViewHolder(row)
    private val ad = object : RecyclerView.Adapter<H>() { override fun getItemCount() = l.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int) = H(hbox(a).apply { layoutParams = RecyclerView.LayoutParams(-1, -2); minimumHeight = Ui.dp(a, 62); isFocusable = true; Ui.pressable(this) }).apply { row.setOnClickListener { l.getOrNull(bindingAdapterPosition)?.let { if (!chosen.remove(it)) chosen += it; notifyItemChanged(bindingAdapterPosition); foot() } }; row.setOnLongClickListener { l.getOrNull(bindingAdapterPosition)?.let { openAny(a, File(it.path)) }; true } }
        override fun onBindViewHolder(h: H, i: Int) { val f = l[i]; val on = f in chosen; h.row.removeAllViews(); h.row.addView(fileIcon(a, f.name, f.path)); h.row.addView(vbox(a).apply { addView(Ui.label(a, f.name, 14.5f, Ui.text, on).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE }); addView(Ui.label(a, "${fmtBytes(f.size.toDouble())}  ·  ${day(f.time)}  ·  ${f.dir.substringAfterLast('/')}", 12f, Ui.muted).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, Ui.dp(a, 4), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)); h.row.isSelected = on
            h.row.addView(FrameLayout(a).apply { val s = Ui.dp(a, 26); layoutParams = LinearLayout.LayoutParams(s, s).apply { marginStart = Ui.dp(a, 12) }; background = if (on) Ui.fillBg(a, 99) else Ui.roundBg(a, 0, 99, Ui.muted); if (on) addView(IconView(a, "check", Ui.onFill, 15), FrameLayout.LayoutParams(Ui.dp(a, 15), Ui.dp(a, 15), Gravity.CENTER)) }) } }
    init { val m = Ui.dp(a, 16); box.addView(find, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, 0, m, Ui.dp(a, 4)) }); box.addView(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; clipToPadding = false; setPadding(m, 0, m, 0); addView(chips) }); box.addView(FrameLayout(a).apply { addView(none); addView(list, FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(-1, 0, 1f)); box.addView(go, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, Ui.dp(a, 8), m, Ui.dp(a, 10)) }); list.layoutManager = LinearLayoutManager(a); list.adapter = ad; list.itemAnimator = null; list.clipToPadding = false; list.setPadding(m, 0, m, Ui.dp(a, 10)); list.overScrollMode = View.OVER_SCROLL_NEVER
        find.addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun afterTextChanged(s: android.text.Editable?) { mainHandler.removeCallbacks(run); mainHandler.postDelayed(run, 200) } }); foot() }
    private val run = Runnable { show() }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "select", "All", about = "Choose all that show") { if (l.isNotEmpty() && chosen.containsAll(l)) chosen.removeAll(l.toSet()) else chosen.addAll(l); ad.notifyDataSetChanged(); foot() }); box.addView(NamedBtn(a, "sort", "Order") { sortSheet(a, listOf("Newest", "Biggest", "Name", "Folder"), order) { order = it; show() } }) }
    override fun start() { box.setPadding(0, 0, 0, a.bottomInset); if (!Safe.allowed()) { none.text = "Allow all files access to see your files here."; Act.ready(a) {}; return }; if (!got) bg { val x = all(a.applicationContext); ui { got = true; all = x; show() } } }
    private fun foot() { go.text = if (chosen.isEmpty()) "Touch the files to send" else "Send ${n(chosen.size, "file")}, ${fmtBytes(chosen.sumOf { it.size }.toDouble())}"; go.alpha = if (chosen.isEmpty()) 0.5f else 1f }
    private fun folders() { val base = all.filter { kind == 0 || it.kind == kind }.groupBy { it.dir }.map { Triple(it.key, it.value.size, it.value.sumOf { f -> f.size }) }.sortedByDescending { it.third }; Sheet(a, "Folders", "The biggest first").apply { row("folder", "All folders") { dir = ""; show() }; for ((d, k, s) in base.take(150)) row("folder", d.substringAfterLast('/'), "${n(k, "file")}  ·  ${fmtBytes(s.toDouble())}") { dir = d; show() } }.show() }
    private fun show() { chips.removeAllViews(); chips.addView(Ui.chip(a, (if (dir.isEmpty()) "Folders" else dir.substringAfterLast('/')) + "  ⌄", dir.isNotEmpty()) { folders() }); KINDS.forEachIndexed { k, n -> if (k == 0 || all.any { it.kind == k }) chips.addView(Ui.chip(a, n, k == kind) { kind = k; show() }) }
        val t = ++turn; val q = find.text.toString().trim(); val k = kind; val d = dir; val o = order; val x = all
        bg { val r = x.filter { (k == 0 || it.kind == k) && (d.isEmpty() || it.dir == d) && (q.isEmpty() || it.name.contains(q, true)) }.let { f -> when (o) { 1 -> f.sortedByDescending { it.size }; 2 -> f.sortedBy { it.name.lowercase() }; 3 -> f.sortedWith(compareBy<F> { it.dir.lowercase() }.thenByDescending { it.time }); else -> f.sortedByDescending { it.time } } }; val s = r.sumOf { it.size }
            ui { if (t == turn) { l = r; ad.notifyDataSetChanged(); list.scrollToPosition(0); none.text = if (r.isEmpty()) "Nothing found" else ""; a.headline(title, "${n(r.size, "file")}, ${fmtBytes(s.toDouble())}") } } } }
}

/** "Send nearby" in the share list of every other app. */
class ShareInActivity : Activity() {
    override fun onCreate(b: Bundle?) { super.onCreate(b); Api.init(this); setContentView(FrameLayout(this).apply { addView(android.widget.ProgressBar(context), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)) }); val i = intent; @Suppress("DEPRECATION") val l: List<Uri> = when (i.action) { Intent.ACTION_SEND -> listOfNotNull(i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)); Intent.ACTION_SEND_MULTIPLE -> i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM) ?: emptyList(); else -> emptyList() }
        val app = applicationContext; if (l.isEmpty()) { bye("This cannot be sent as a file"); return }
        bg { val into = File(cacheDir, "shared"); if (!Near.busy) into.deleteRecursively(); val f = l.mapIndexedNotNull { k, u -> file(app, u, File(into, "${System.nanoTime()}-$k")) }; ui { if (isDestroyed) return@ui; if (f.isEmpty()) bye("These files cannot be read") else { if (f.size < l.size) toastOf("${l.size - f.size} of ${l.size} cannot be read"); if (Near.busy) { bye("Another transfer is still running"); return@ui }; NearActivity.give = f; startActivity(Intent(this, NearActivity::class.java)); finish() } } } }
    private fun toastOf(t: String) = android.widget.Toast.makeText(applicationContext, t, android.widget.Toast.LENGTH_LONG).show()
    private fun bye(t: String) { toastOf(t); finish() }
    /** the real file where this app may read it, else a copy that is gone again after the next share */
    private fun file(c: Context, u: Uri, dir: File): File? = try { if (u.scheme != "content") null else { var name = "File"; var path: String? = null
        c.contentResolver.query(u, null, null, null, null)?.use { q -> if (q.moveToFirst()) { q.getColumnIndex("_display_name").let { if (it >= 0) name = q.getString(it) ?: name }; if (u.authority == "media") q.getColumnIndex("_data").let { if (it >= 0) path = q.getString(it) } } }
        val real = path?.let { File(it) }?.takeIf { Near.may(it) }; real ?: File(dir.apply { mkdirs() }, Inbox.clean(name)).also { o -> c.contentResolver.openInputStream(u)!!.use { i -> o.outputStream().use { i.copyTo(it) } } } } } catch (_: Exception) { null }
}
