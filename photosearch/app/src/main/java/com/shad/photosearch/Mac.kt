package com.shad.photosearch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

// ───────────── The way to the owner's computer ─────────────

/** Speaks with the app SYED MacBook (before 8.5: SyedPlus) on a MacBook. [dial] opens a new connection, [key] is what the computer gave when the 6 numbers were written. No part of the phone in here, so every build can try it. */
class MacTalk(private val key: String, private val dial: (Long) -> Pipe) {
    class No(val code: Int, t: String) : IOException(t)
    private fun <T> ask(way: String, path: String, size: Long, give: (OutputStream) -> Unit, wait: Long, take: (InputStream, Long) -> T): T { val p = dial(wait); try { val o = p.output; o.write("$way $path HTTP/1.1\r\nHost: mac\r\n${if (size >= 0) "Content-Length: $size\r\n" else ""}Connection: close\r\n\r\n".toByteArray()); var broke: IOException? = null; try { give(o); o.flush() } catch (e: IOException) { broke = e }
        val i = BufferedInputStream(p.input, 65536); val code = (try { Round.line(i) } catch (e: IOException) { null } ?: throw broke ?: IOException("no answer")).split(" ").getOrNull(1)?.toIntOrNull() ?: 0; val h = Round.headers(i); if (code != 200) throw No(code, "The MacBook answered with $code")
        val len = h["content-length"]?.toLongOrNull() ?: -1L; return take(if (h["transfer-encoding"]?.contains("chunked") == true) Chunks(i) else i, len) } finally { p.close() } }
    private class Chunks(private val i: InputStream) : InputStream() { private var left = 0; private var over = false; private var first = true
        private fun next() { if (!first) Round.line(i); first = false; left = Round.line(i)?.substringBefore(';')?.trim()?.toIntOrNull(16) ?: throw IOException("broke off"); if (left == 0) over = true }
        override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 255 }
        override fun read(b: ByteArray, o: Int, n: Int): Int { if (over) return -1; if (left == 0) next(); if (over) return -1; val k = i.read(b, o, minOf(n, left)); if (k < 0) throw IOException("broke off"); left -= k; return k } }
    private fun text(i: InputStream, len: Long): String { val o = java.io.ByteArrayOutputStream(); val b = ByteArray(65536); var left = if (len < 0) Long.MAX_VALUE else len; while (left > 0) { val k = i.read(b, 0, minOf(b.size.toLong(), left).toInt()); if (k < 0) break; o.write(b, 0, k); left -= k; if (o.size() > 40_000_000) throw IOException("too long") }; return o.toString("UTF-8") }
    private fun sign(path: String) = path + (if ('?' in path) "&" else "?") + "t=" + Round.enc(key) + "&files=1"   // without the last part the Mac keeps its folders closed and takes nothing
    private fun json(path: String, body: JSONObject? = null, signed: Boolean = true, wait: Long = 20_000): JSONObject { val b = body?.toString()?.toByteArray(); return ask(if (b == null) "GET" else "POST", if (signed) sign(path) else path, b?.size?.toLong() ?: -1, { o -> b?.let { o.write(it) } }, wait) { i, l -> val t = text(i, l); try { JSONObject(t) } catch (_: Exception) { JSONObject() } } }

    /** the 6 numbers for a key; null = these numbers are wrong or too old */
    fun pair(pin: String, me: String): JSONObject? = try { json("/api/pair?k=" + Round.enc(pin), JSONObject().put("name", me), false, 8000).takeIf { it.optString("token").isNotEmpty() } } catch (e: No) { null }
    fun here(): Boolean = try { json("/api/app/version", wait = 3000); true } catch (_: Exception) { false }
    class Item(val path: String, val name: String, val dir: Boolean, val size: Long, val time: Long)
    private fun items(j: JSONObject, at: String): List<Item> { val a = j.optJSONArray("items") ?: return emptyList(); return (0 until a.length()).map { a.getJSONObject(it) }.map { Item(it.optString("path").ifEmpty { at.trimEnd('/') + "/" + it.getString("name") }, it.getString("name"), it.optBoolean("dir"), it.optLong("size"), (it.optDouble("mtime", 0.0) * 1000).toLong()) } }
    fun folder(path: String): List<Item> { val j = json("/api/fs?path=" + Round.enc(path)); if (j.has("error")) throw IOException(j.optString("error")); return items(j, j.optString("path").ifEmpty { path }) }
    fun recent(): List<Item> = items(json("/api/recent?limit=300", wait = 60_000), "/").filter { !it.dir }
    fun make(dir: String, name: String) { json("/api/mkdir", JSONObject().put("dir", dir).put("name", name)) }
    /** reads [len] bytes of [f] from [at] on and writes them out, with their finger print; big bites, because every small one costs a trip into the system */
    private fun pour(f: File, at: Long, len: Long, o: OutputStream, moved: (Int) -> Unit): String { val md = java.security.MessageDigest.getInstance("SHA-256"); java.io.RandomAccessFile(f, "r").use { i -> i.seek(at); val b = ByteArray(BITE); var left = len; while (left > 0) { val k = i.read(b, 0, minOf(b.size.toLong(), left).toInt()); if (k < 0) throw IOException("short"); o.write(b, 0, k); md.update(b, 0, k); left -= k; moved(k) } }; return Round.hex(md.digest()) }
    private fun answer(i: InputStream, l: Long) = try { JSONObject(text(i, l)) } catch (_: org.json.JSONException) { JSONObject() }
    /** a whole file; gives the finger print of the copy, or "" when the app there is older than 8.5. [mine] gets the one of what was sent */
    fun put(f: File, dir: String, name: String, mine: (String) -> Unit = {}, moved: (Int) -> Unit): String { val size = f.length(); return ask("PUT", sign("/api/upload?dir=${Round.enc(dir)}&name=${Round.enc(name)}"), size, { o -> mine(pour(f, 0, size, o, moved)) }, 120_000) { i, l -> answer(i, l).optString("sha256") } }
    /** can it take a file in pieces? (the app there from 8.5 on) */
    fun pieces(): Boolean = try { json("/api/caps").optBoolean("pieces") } catch (e: No) { false }
    /** one piece of a big file; true when the copy of it is the same */
    fun piece(f: File, dir: String, name: String, job: String, size: Long, at: Long, len: Long, moved: (Int) -> Unit): Boolean { var mine = "?"; return ask("PUT", sign("/api/upload?dir=${Round.enc(dir)}&name=${Round.enc(name)}&job=$job&size=$size&at=$at"), len, { o -> mine = pour(f, at, len, o, moved) }, 60_000) { i, l -> answer(i, l).optString("sha256") } == mine }
    /** all pieces are sent: {"name","size"} or {"missing":[[from,length]…]}. With [drop] the unfinished file goes away there */
    fun end(job: String, drop: Boolean = false): JSONObject = json("/api/upload/end", JSONObject().put("job", job).put("drop", drop), wait = 60_000)
    fun print(path: String): String = json("/api/hash?path=" + Round.enc(path), wait = 180_000).optString("sha256")
    private companion object { const val BITE = 512 shl 10 }
    fun take(path: String, size: Long, to: File, moved: (Int) -> Unit) = ask("GET", sign("/api/file") + "&path=" + Round.enc(path), -1, {}, 60_000) { i, len -> val want = if (len >= 0) len else size; var got = 0L; to.outputStream().use { o -> val b = ByteArray(65536); while (len < 0 || got < len) { val k = i.read(b, 0, if (len < 0) b.size else minOf(b.size.toLong(), len - got).toInt()); if (k < 0) break; o.write(b, 0, k); got += k; moved(k) }; o.fd.sync() }; if (got != want) throw IOException("it broke off") }
}

/** The MacBook this phone is connected with. The 6 numbers are written once; after that it is found again by itself, also with a new address. */
object Mac {
    private const val PORT = 47800; private val sp get() = Api.sp
    private val key get() = sp.getString("mb_key", "") ?: ""; val name get() = (sp.getString("mb_name", "") ?: "").ifEmpty { "MacBook" }; val home get() = sp.getString("mb_home", "/") ?: "/"
    val on get() = key.isNotEmpty()
    /** null = not looked yet */
    @Volatile var here: Boolean? = null; @Volatile private var way: Pair<Lan.Net, String>? = null
    fun forget() { sp.edit().remove("mb_key").remove("mb_host").remove("mb_name").remove("mb_home").apply(); here = null; way = null }
    private fun talk(n: Lan.Net, h: String, k: String = key, ms: Long = 2500) = MacTalk(k) { wait -> Lan.dial(n, h, PORT, ms, wait) }
    /** every computer near this phone where the app answers */
    private fun near(): List<Pair<Lan.Net, String>> { val jobs = Lan.nets().flatMap { n -> val p = n.ip.substringBeforeLast('.'); (1..254).map { n to "$p.$it" }.filter { it.second != n.ip } }; val next = java.util.concurrent.atomic.AtomicInteger(); val out = java.util.Collections.synchronizedList(ArrayList<Pair<Lan.Net, String>>())
        List(48) { Thread { while (true) { val j = jobs.getOrNull(next.getAndIncrement()) ?: break; try { Lan.dial(j.first, j.second, PORT, 700, 700).close(); out += j } catch (_: Exception) { } } }.apply { start() } }.forEach { it.join() }; return out }
    val vpnWord get() = if (Lan.vpn()) " Your VPN is on: if it goes on like this, let Gallery go past it (in Surfshark: Settings, VPN settings, Bypasser)." else ""
    /** what went wrong, or null */
    fun pair(pin: String): String? { if (Lan.nets().isEmpty()) return "This phone is on no Wi-Fi and its hotspot is off."; val l = near(); if (l.isEmpty()) return "No MacBook found. SYED MacBook must be open there, on the same Wi-Fi or hotspot as this phone.$vpnWord"
        for ((n, h) in l) { val j = try { talk(n, h, "", 4000).pair(pin, "Gallery on ${Build.MODEL}") } catch (_: Exception) { null } ?: continue; sp.edit().putString("mb_key", j.getString("token")).putString("mb_host", h).putString("mb_name", j.optString("mac", "MacBook")).putString("mb_home", j.optString("home", "/")).apply(); way = n to h; here = true; return null }
        return "These numbers did not fit. They last 5 minutes: choose Pair a new phone on the MacBook again and write the new ones." }
    /** the open way to it, looked for again when its address changed */
    @Synchronized fun find(): MacTalk? { if (!on) return null; way?.let { (n, h) -> if (talk(n, h).here()) { here = true; return talk(n, h) } }; val nets = Lan.nets(); val old = sp.getString("mb_host", "") ?: ""
        for (n in nets) if (old.startsWith(n.ip.substringBeforeLast('.') + ".") && talk(n, old).here()) { way = n to old; here = true; return talk(n, old) }
        for ((n, h) in near()) if (talk(n, h).here()) { way = n to h; sp.edit().putString("mb_host", h).apply(); here = true; return talk(n, h) }
        way = null; here = false; return null }
    const val PLACE = "Gallery"
    /** sends the files of this round into Downloads, Gallery on the MacBook */
    fun send(r: Round) { if (r.pushing || r.over) return; Thread { try { r.pushing = true; val t = find(); if (t == null) { r.pushing = false; r.close("$name was not found on this network.$vpnWord"); return@Thread }
            val down = home.trimEnd('/') + "/Downloads"; val dir = try { t.folder("$down/$PLACE"); "$down/$PLACE" } catch (_: Exception) { try { t.make(down, PLACE); t.folder("$down/$PLACE"); "$down/$PLACE" } catch (_: Exception) { down } }
            r.haul(name, { find() }, dir) } catch (e: Throwable) { android.util.Log.w("SyedGallery", "mac", e); r.pushing = false; r.close(reason(e)) } }.start() }
    /** what stopped it, in words a person can use */
    fun reason(e: Throwable) = when { e is MacTalk.No && e.code == 401 || e is MacTalk.No && e.code == 403 -> "$name refused it. If Tools, Send and receive cannot show its files either, disconnect there and connect again with 6 new numbers. The app on the Mac must be 8.4 or newer"
        e is MacTalk.No && e.code >= 500 -> "$name could not save it. Look if its disk is full"; e is MacTalk.No -> e.message!!; e is OutOfMemoryError -> "The phone ran out of memory"; e is IOException -> "The connection to $name broke (${e.message ?: "no answer"})"; else -> "Gallery made a mistake (${e.javaClass.simpleName}: ${e.message})" }
    @Volatile private var openTill = 0L
    /** The Mac's own files show only after the phone's lock, because other people hold this phone too. Sending needs no lock. */
    fun unlocked(a: MainActivity, go: () -> Unit) { val now = android.os.SystemClock.elapsedRealtime(); if (now < openTill) { openTill = now + 600_000; go(); return }
        if (!Lock.canPhone(a)) { a.toast("Set a screen lock on this phone first. The Mac's files open only with it."); return }
        try { val m = android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL or android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
            android.hardware.biometrics.BiometricPrompt.Builder(a).setTitle("Open the files of $name").setAllowedAuthenticators(m).build().authenticate(android.os.CancellationSignal(), a.mainExecutor, object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() { override fun onAuthenticationSucceeded(r: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) { openTill = android.os.SystemClock.elapsedRealtime() + 600_000; go() } }) } catch (e: Exception) { a.toast("The phone's lock did not open: ${e.message}") } }
}

/** Brings files from the MacBook, also while other apps are used. */
class MacService : Service() {
    companion object { private val line = java.util.concurrent.ConcurrentLinkedQueue<MacTalk.Item>(); @Volatile var busy = false; @Volatile var all = 0; @Volatile var done = 0; @Volatile var bad = 0; @Volatile var out = 0L; @Volatile var size = 0L; @Volatile var stop = false; @Volatile var why = ""
        fun get(c: Context, l: List<MacTalk.Item>) { if (!busy) { all = 0; done = 0; bad = 0; out = 0; size = 0; why = "" }; stop = false; line += l; all += l.size; size += l.sumOf { it.size }; c.startForegroundService(Intent(c, MacService::class.java)) }
        val word get() = if (busy) "${done + bad} of $all, ${fmtBytes(out.toDouble())} of ${fmtBytes(size.toDouble())}" else if (all == 0) "" else "${n(done, "file")} arrived" + (if (bad > 0) ", $bad did not. $why" else "") }
    override fun onBind(i: Intent?): IBinder? = null
    private fun note(): Notification { getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("mac", "Files from the MacBook", NotificationManager.IMPORTANCE_LOW)); return Notification.Builder(this, "mac").setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle("From ${Mac.name}").setContentText(word).setOnlyAlertOnce(true).setOngoing(true).setContentIntent(Take.page(this)).setProgress(1000, (out * 1000 / maxOf(1, size)).toInt(), false).build() }
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int { try { startForeground(47, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) } catch (_: Exception) { }; if (busy) return START_NOT_STICKY; busy = true
        val wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gallery:mac").apply { setReferenceCounted(false); acquire(3 * 3_600_000L) }
        Thread { try { work() } finally { busy = false; try { wake.release() } catch (_: Exception) { }; Lib.load(applicationContext, true); ui { stopForeground(STOP_FOREGROUND_REMOVE); if (line.isEmpty() || stop) { line.clear(); stopSelf() } else startService(Intent(this, MacService::class.java)) } } }.start(); return START_NOT_STICKY }
    private fun work() { val nm = getSystemService(NotificationManager::class.java); var t = Mac.find(); val part = File(Take.files, ".part").apply { mkdirs(); try { File(this, ".nomedia").createNewFile() } catch (_: Exception) { } }; var told = 0L
        while (!stop) { val x = line.poll() ?: break; var ok = false; val to = File(part, "mac-${System.nanoTime()}")
            for (k in 1..3) { if (stop) break; val was = out; try { val m = t ?: Mac.find().also { t = it } ?: throw IOException("${Mac.name} was not found"); if (part.usableSpace < x.size + (200L shl 20)) { why = "Not enough space"; break }
                    m.take(x.path, x.size, to) { out += it; if (stop) throw IOException("stopped"); val now = System.currentTimeMillis(); if (now - told > 1000) { told = now; nm.notify(47, note()) } }; Take.save(applicationContext, to, Inbox.clean(x.name), x.time); ok = true; break } catch (e: Exception) { out = was; why = e.message ?: ""; if (e is MacTalk.No) break; t = null; Thread.sleep(800L * k) } }
            to.delete(); if (ok) done++ else { bad++; out += x.size } } }
}

// ───────────── Pages ─────────────

/** The card on the page Send and receive: 6 numbers once, then what can be done with it. */
class MacCard(private val a: MainActivity, private val pictures: () -> Unit) { val view = Ui.card(a); private var looking = false
    fun draw() { view.removeAllViews(); view.addView(Ui.title(a, "MacBook")); if (!Mac.on) { ask(); return }
        val say = Ui.label(a, "", 13f, Ui.muted).apply { setPadding(0, Ui.dp(a, 4), 0, 0) }; fun word() { say.text = if (Mac.here == true) "Connected" else if (looking || Mac.here == null) "Looking for it…" else "Not found now. SYED MacBook must be open there, on the same Wi-Fi or hotspot.${Mac.vpnWord}"; say.setTextColor(if (Mac.here == true) Ui.accent else Ui.muted) }
        view.addView(hbox(a).apply { addView(iconTile(a, "mac", Ui.accent, 44)); addView(vbox(a).apply { addView(Ui.label(a, Mac.name, 15.5f, Ui.text, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }); addView(say) }, LinearLayout.LayoutParams(0, -2, 1f)); addView(Ui.chip(a, "Disconnect", false) { Sheet(a, "Disconnect ${Mac.name}?", "To connect again you need 6 new numbers from it.").apply { buttons("Disconnect") { Mac.forget(); draw(); true } }.show() }) }); view.addView(View(a), LinearLayout.LayoutParams(1, Ui.dp(a, 12)))
        view.addView(tiles(a, tile(a, "send", "Send to it", true) { pictures() }, tile(a, "download", "Get from it", false) { Mac.unlocked(a) { a.open(Mac.name, MacPage(a, "")) } })); word()
        if (!looking) { looking = true; bg { try { Mac.find() } finally { ui { looking = false; word() } } } } }
    private fun ask() { view.addView(Ui.label(a, "No scanning. On the MacBook open SYED MacBook (its old name is SyedPlus) and choose Pair a new phone. Write the 6 numbers it shows here, once. After that it stays connected.", 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 10)) })
        val pin = field(a, "6 numbers", "", true).apply { textSize = 24f; gravity = Gravity.CENTER; background = Ui.roundBg(a, Ui.track, 14); filters = arrayOf(android.text.InputFilter.LengthFilter(6)); contentDescription = "6 numbers from the MacBook" }; val say = Ui.label(a, "", 13f, Ui.bad).apply { setLineSpacing(0f, 1.15f); visibility = View.GONE; setPadding(0, 0, 0, Ui.dp(a, 8)) }; var busy = false; lateinit var go: android.widget.TextView
        fun run() { val t = pin.text.toString().trim(); if (busy) return; if (t.length != 6) { say.visibility = View.VISIBLE; say.text = "Write all 6 numbers"; return }; busy = true; say.visibility = View.GONE; go.text = "Looking for the MacBook…"; bg { val w = try { Mac.pair(t) } catch (e: Throwable) { "It did not work: ${e.message}" }; ui { busy = false; if (w == null) { a.getSystemService(android.view.inputmethod.InputMethodManager::class.java).hideSoftInputFromWindow(pin.windowToken, 0); a.toast("Connected with ${Mac.name}"); draw() } else { go.text = "Connect"; say.visibility = View.VISIBLE; say.text = w } } } }
        go = Ui.button(a, "Connect") { run() }; view.addView(pin); view.addView(say); view.addView(go, LinearLayout.LayoutParams(-1, -2)); pin.addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun afterTextChanged(s: android.text.Editable?) { if (s?.length == 6) run() } }) }
}

/** The files of the MacBook: folders open, files are ticked and come to this phone. An empty [path] shows the newest. */
class MacPage(private val a: MainActivity, private val path: String) : Screen {
    override val title = if (path.isEmpty()) Mac.name else path.trimEnd('/').substringAfterLast('/').ifEmpty { "MacBook" }; private val box = vbox(a); override val view: View = box; private val list = RecyclerView(a); private val none = Ui.label(a, "Asking the MacBook…", 14.5f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(Ui.dp(a, 30), Ui.dp(a, 30), Ui.dp(a, 30), 0) }; private val state = Ui.label(a, "", 13f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 6), 0, 0) }
    private var l: List<MacTalk.Item> = emptyList(); private val chosen = LinkedHashSet<MacTalk.Item>(); private var got = false; private var on = false; private var order = 0
    private val go = Ui.button(a, "Get") { if (MacService.busy && chosen.isEmpty()) MacService.stop = true else if (chosen.isNotEmpty()) Act.ready(a) { MacService.get(a, chosen.toList()); chosen.clear(); ad.notifyDataSetChanged(); foot() } }
    private class H(val row: LinearLayout) : RecyclerView.ViewHolder(row)
    private val ad: RecyclerView.Adapter<H> = object : RecyclerView.Adapter<H>() { override fun getItemCount() = l.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int) = H(hbox(a).apply { layoutParams = RecyclerView.LayoutParams(-1, -2); minimumHeight = Ui.dp(a, 62); isFocusable = true; Ui.pressable(this) }).apply { row.setOnClickListener { l.getOrNull(bindingAdapterPosition)?.let { if (it.dir) a.open(it.name, MacPage(a, it.path)) else { if (!chosen.remove(it)) chosen += it; notifyItemChanged(bindingAdapterPosition); foot() } } } }
        override fun onBindViewHolder(h: H, i: Int) { val f = l[i]; val yes = f in chosen; h.row.removeAllViews(); h.row.isSelected = yes; h.row.contentDescription = f.name; h.row.addView(iconTile(a, if (f.dir) "folder" else AllPage.icon(AllPage.kind(f.name)), Ui.accent, 42)); h.row.addView(vbox(a).apply { addView(Ui.label(a, f.name, 14.5f, Ui.text, yes).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE }); addView(Ui.label(a, if (f.dir) "Folder" else fmtBytes(f.size.toDouble()) + if (f.time > 0) "  ·  ${day(f.time)}" else "", 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 4), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f))
            h.row.addView(if (f.dir) IconView(a, "chevron", Ui.muted, 14) else FrameLayout(a).apply { background = if (yes) Ui.fillBg(a, 99) else Ui.roundBg(a, 0, 99, Ui.muted); if (yes) addView(IconView(a, "check", Ui.onFill, 15), FrameLayout.LayoutParams(Ui.dp(a, 15), Ui.dp(a, 15), Gravity.CENTER)) }, LinearLayout.LayoutParams(Ui.dp(a, if (f.dir) 14 else 26), Ui.dp(a, if (f.dir) 14 else 26)).apply { marginStart = Ui.dp(a, 12) }) } }
    init { val m = Ui.dp(a, 16); if (path.isEmpty()) box.addView(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; clipToPadding = false; setPadding(m, 0, m, 0); addView(flow(a).apply { for (n in listOf("Downloads", "Desktop", "Documents", "Pictures", "Movies", "Music")) addView(Ui.chip(a, n, false) { a.open(n, MacPage(a, Mac.home.trimEnd('/') + "/" + n)) }); addView(Ui.chip(a, "All folders", false) { a.open("All folders", MacPage(a, Mac.home)) }) }) })
        box.addView(FrameLayout(a).apply { addView(none); addView(list, FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(-1, 0, 1f)); box.addView(state); box.addView(go, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, Ui.dp(a, 8), m, Ui.dp(a, 10)) }); list.layoutManager = LinearLayoutManager(a); list.adapter = ad; list.itemAnimator = null; list.clipToPadding = false; list.setPadding(m, 0, m, Ui.dp(a, 10)); list.overScrollMode = View.OVER_SCROLL_NEVER }
    private val beat = object : Runnable { override fun run() { foot(); if (on) PageClock.next(this, 700) } }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "sort", "Order") { sortSheet(a, listOf("Newest", "Name", "Biggest"), order) { order = it; l = sorted(l); ad.notifyDataSetChanged(); list.scrollToPosition(0) } }) }
    private fun sorted(x: List<MacTalk.Item>) = x.filter { !it.name.startsWith(".") }.sortedWith(compareByDescending<MacTalk.Item> { it.dir }.then(when (order) { 1 -> compareBy { it.name.lowercase() }; 2 -> compareByDescending { it.size }; else -> compareByDescending { it.time } }))
    override fun start() { on = true; box.setPadding(0, 0, 0, a.bottomInset); PageClock.stop(beat); beat.run(); if (!got) bg { val r = try { val t = Mac.find() ?: throw IOException("${Mac.name} was not found. SYED MacBook must be open there, on the same Wi-Fi or hotspot.${Mac.vpnWord}"); if (path.isEmpty()) t.recent() else t.folder(path) } catch (e: Exception) { ui { none.text = if (e is MacTalk.No && e.code in 401..403) "The MacBook does not know this phone any more. Disconnect and connect again." else e.message ?: "It did not answer" }; return@bg }
        ui { got = true; l = sorted(r); none.text = if (l.isEmpty()) "Nothing here" else ""; ad.notifyDataSetChanged(); if (on) a.headline(title, if (path.isEmpty()) "The newest files" else n(l.size)) } } }
    override fun stop() { on = false; PageClock.stop(beat) }
    private fun foot() { val busy = MacService.busy; state.text = MacService.word; state.visibility = if (state.text.isEmpty()) View.GONE else View.VISIBLE; go.text = if (chosen.isNotEmpty()) "Get ${n(chosen.size, "file")}, ${fmtBytes(chosen.sumOf { it.size }.toDouble())}" else if (busy) "Stop" else "Touch the files to get"; go.alpha = if (chosen.isEmpty() && !busy) 0.5f else 1f }
}
