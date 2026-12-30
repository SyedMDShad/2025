package com.shad.photosearch

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Sending to a phone or a computer nearby. There is one transfer at a time, and it goes on without the page. */
object Near {
    /** the next files go straight to the MacBook */
    var toMac = false
    /** for files that go with their folder: the path of the file and the folder it arrives in */
    var places: Map<String, String> = emptyMap()
    @Volatile var round: Round? = null; @Volatile var gates: List<Lan.Gate> = emptyList(); @Volatile var speed = 0L; @Volatile var trouble = ""
    val busy get() = round?.over == false
    private const val IDLE = 10 * 60_000L

    fun may(f: File) = f.isFile && f.canRead() && !f.path.startsWith(Safe.privateDir.path)
    fun begin(c: Context, l: List<File>): Round { val app = c.applicationContext; round?.close("Stopped, because something else is sent now"); gates.forEach { it.close() }; gates = emptyList(); speed = 0; trouble = ""; File(app.filesDir, "sent.json").delete()
        val r = Round(l.filter { may(it) }.distinctBy { it.path }, Build.MODEL, { app.assets.open("near.html").use { it.readBytes() } }, place = places.let { p -> { f -> p[f.path] ?: "" } }); round = r; trouble = "Opening the way…"; app.startForegroundService(Intent(app, NearService::class.java)); return r }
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
    fun askDelete(a: Activity, after: () -> Unit = {}) { val app = a.applicationContext; bg { val f = sent(app); val by = Lib.open(true).associateBy { it.path }; val m = f.mapNotNull { by[it.path] }; val rest = f.size - m.size; val size = m.sumOf { File(it.path).length() }
        ui { if (a.isDestroyed || f.isEmpty()) return@ui
            if (m.isEmpty()) { forget(app); return@ui }
            Sheet(a, "Sent. What about this phone?", (if (f.size == 1) "The file" else "${f.size} files") + " arrived and the copy is the same, byte for byte." + (if (rest > 0) "\n\n${n(rest, "document")} always stay here, because the bin takes only pictures and videos." else "")).apply {
                row("check", "Keep on phone", "Nothing to do, it stays as it is") { forget(app); after() }
                // Act.trash asks two times before anything goes
                row("trash", "Delete from phone", "${n(m.size, "file")}, ${fmtBytes(size.toDouble())}. You are asked twice, and the bin keeps them 30 days", Ui.bad) { val still = sent(app).map { it.path }.toSet(); Act.trash(a, m.filter { it.path in still }) { forget(app); after() } } }.show() } } }

    /** "Nearby phone" first, the phone's own share list second. Files from Private only get the second one. */
    fun choose(a: Activity, l: List<File>, other: () -> Unit) { if (l.isEmpty() || l.any { !may(it) }) { other(); return }
        val s = Sheet(a, "Share ${n(l.size, "file")}"); s.box.addView(tiles(a, tile(a, "hotspot", "Nearby phone or computer", true, "Full quality, no internet") { s.close(); open(a, l) }, tile(a, "send", "Other apps", false, "WhatsApp, Messenger, mail") { s.close(); other() })); s.show() }
    fun open(a: Activity, l: List<File>, mac: Boolean = false, at: Map<String, String> = emptyMap()) { fun go() { NearActivity.give = l; places = at; toMac = mac; a.startActivity(Intent(a, NearActivity::class.java)) }
        if (busy) Sheet(a, "Another transfer is still open", round?.let { "${it.done} of ${it.gives.size} files are sent." } ?: "").apply { row("next", "Show it") { NearActivity.give = null; a.startActivity(Intent(a, NearActivity::class.java)) }; row("close", "Stop it and send these", "", Ui.bad) { go() } }.show() else go() }
}
