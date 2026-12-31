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
    fun keep(c: Context, r: Round) { val l = r.gives.filter { it.state == Give.ARRIVED }; if (l.isEmpty()) return; try { val a = JSONArray(); for (g in l) a.put(JSONObject().put("p", g.file.path).put("s", g.size).put("t", g.time).put("d", top(g))); file(c).writeText(a.toString()) } catch (_: Exception) { } }
    fun forget(c: Context) { file(c).delete(); c.getSystemService(NotificationManager::class.java).cancel(NearService.END) }
    /** the folder that was sent whole and brought this file along, "" = the file was chosen by itself */
    private fun top(g: Give): String { if (g.at.isEmpty()) return ""; var d: File? = g.file.parentFile; repeat(g.at.count { it == '/' }) { d = d?.parentFile }; return d?.path ?: "" }
    class Sent(val file: File, val size: Long, val time: Long, val top: String) { fun same() = file.isFile && file.length() == size && file.lastModified() == time }
    fun list(c: Context): List<Sent> = try { val a = JSONArray(file(c).readText()); (0 until a.length()).map { a.getJSONObject(it) }.map { Sent(File(it.getString("p")), it.getLong("s"), it.getLong("t"), it.optString("d")) }.filter { it.same() } } catch (_: Exception) { emptyList() }
    /** only files that are still exactly what was sent */
    fun sent(c: Context): List<File> = list(c).map { it.file }

    /** what became of the files on this phone, looked up on the disk after the work */
    class Report(val folders: List<FolderBin.Gone>, val files: List<FolderBin.Gone>, val pictures: List<Media>, pictureSize: Long, val failed: Int) { val moved = folders.sumOf { it.moved } + files.sumOf { it.moved } + pictures.size; val size = folders.sumOf { it.size } + files.sumOf { it.size } + pictureSize
        val whole = folders.filter { it.whole }; val stay = folders.filter { !it.whole }; val clean = stay.isEmpty() && failed == 0
        val title get() = if (moved == 0) "Nothing was deleted" else if (whole.size == 1 && clean) "${whole[0].name} is gone from this phone" else if (clean) "Gone from this phone" else "Not everything went"
        fun words(): String { val o = ArrayList<String>(); if (moved > 0) o += "${n(moved, "file")}, ${fmtBytes(size.toDouble())}, ${if (moved == 1) "is" else "are"} in the bin for 30 days: Tools, Bin."; if (whole.size > 1) o += "Folders that are gone: " + few(whole.map { it.name }) + "."
            for (f in stay) o += if (f.left.isEmpty()) "${f.name} is empty now, but the phone did not let the folder itself go." else "${f.name} is still here, because ${n(f.left.size, "file")} stayed in it: ${few(f.left.map { it.name })}. Only files whose copy was checked go; these are hidden, did not arrive, or were added or changed after sending."
            if (failed > 0) o += "${n(failed, "file")} stayed, because ${if (failed == 1) "it" else "they"} changed or could not be moved."; (folders + files).firstOrNull { it.why.isNotEmpty() }?.let { o += it.why }; return o.joinToString("\n\n") }
        private fun few(l: List<String>) = l.take(3).joinToString(", ") + if (l.size > 3) " and ${l.size - 3} more" else "" }
    /** Takes what arrived off this phone, folders with all that was sent of them, all of it into the bin. [media] = the single pictures, which Android's own bin takes. */
    fun remove(c: Context, l: List<Sent>, media: List<Media>, step: (Int) -> Unit): Report { var i = 0; val s = l.associateBy { it.file.path }; val same = { f: File -> s[f.path]?.same() == true }; val tick = { step(++i) }; val pics = media.map { it.path }.toSet()
        // a folder inside another one that was sent too comes first, so the outer one finds nothing left of it
        val folders = l.filter { it.top.isNotEmpty() }.groupBy { it.top }.toList().sortedByDescending { it.first.length }.map { (d, fs) -> FolderBin.putFolder(c, File(d), fs.map { it.file }, same, tick) }
        val single = l.filter { it.top.isEmpty() && it.file.path !in pics }.map { it.file }; val files = if (single.isEmpty()) emptyList() else FolderBin.putFiles(c, single, same, tick)
        val go = media.filter { s[it.path]?.same() == true }; val z = go.associate { it.path to File(it.path).length() }; val r = if (go.isEmpty()) null else Safe.trash(c, go) { tick() }; val gone = if (r == null) emptyList() else go.filter { it !in r.failed }
        FolderBin.turn++; return Report(folders, files, gone, gone.sumOf { z[it.path] ?: 0L }, files.sumOf { it.left.size } + media.size - gone.size) }

    /** Asks about the files that arrived. Nothing is ever deleted without the answer, and all of it goes to the bin. */
    fun askDelete(a: Activity, after: () -> Unit = {}) { val app = a.applicationContext; bg { val l = list(app); val by = Lib.open().associateBy { it.path }; val m = l.filter { it.top.isEmpty() }.mapNotNull { by[it.file.path] }; val size = l.sumOf { it.size }; val tops = l.map { it.top }.filter { it.isNotEmpty() }.distinct().map { File(it).name }; val single = l.count { it.top.isEmpty() }
        val what = listOf(if (tops.size == 1) tops[0] else if (tops.isEmpty()) "" else n(tops.size, "folder"), if (single > 0) n(single, "file") else "").filter { it.isNotEmpty() }.joinToString(" and ")
        ui { if (a.isDestroyed || l.isEmpty()) return@ui
            Sheet(a, "Sent. What about this phone?", (if (l.size == 1) "The file" else "${l.size} files") + " arrived and the copy is the same, byte for byte.").apply {
                row("check", "Keep on phone", "Nothing to do, it stays as it is") { forget(app); after() }
                // asked two times before anything goes
                row("trash", "Delete from phone", "$what, ${fmtBytes(size.toDouble())}. You are asked twice, and the bin keeps it 30 days", Ui.bad) { Act.ready(a) { Sheet(a, "Move $what to the bin?", (if (tops.isEmpty()) "" else "The folder goes with everything of it that arrived. ") + "You can bring it back for 30 days.").apply { buttons("Move to bin", true) { run(a, m, after); true } }.show() } } }.show() } } }
    private fun run(a: Activity, m: List<Media>, after: () -> Unit) { val app = a.applicationContext; val l = list(app); var rep: Report? = null
        Act.job(a, "Moving to the bin", l.size, "in the bin", false, { step -> rep = remove(app, l, m, step); Safe.Result(0, emptyList()) }) { forget(app); after(); val r = rep; if (a.isDestroyed) return@job
            if (r == null) { Sheet(a, "That did not work", "The files that did not go are still in their place.").apply { buttons("OK", no = "Close") { true } }.show(); return@job }
            Sheet(a, r.title, r.words()).apply { val k = (r.folders + r.files).mapNotNull { it.kept }; if (r.moved > 0) row("restore", "Bring it back", "All of it, to its old place") { bg { val x = k.mapNotNull { FolderBin.read(it) }; ui { FilesBinPage.back(a, x, r.pictures) { after() } } } }; row("check", "OK") { } }.show() } }

    /** "Nearby phone" first, the phone's own share list second. Files from Private only get the second one. */
    fun choose(a: Activity, l: List<File>, other: () -> Unit) { if (l.isEmpty() || l.any { !may(it) }) { other(); return }
        val s = Sheet(a, "Share ${n(l.size, "file")}"); val t = arrayListOf(tile(a, "hotspot", if (Mac.on) "Nearby" else "Nearby phone or computer", true, if (Mac.on) "Phone or computer" else "Full quality, no internet") { s.close(); open(a, l) }, tile(a, "send", "Other apps", false, "WhatsApp, Messenger, mail") { s.close(); other() }); if (Mac.on) t.add(0, tile(a, "mac", "MacBook", true, "Straight to it") { s.close(); open(a, l, true) }); s.box.addView(tiles(a, *t.toTypedArray())); s.show() }
    fun open(a: Activity, l: List<File>, mac: Boolean = false, at: Map<String, String> = emptyMap()) { fun go() { NearActivity.give = l; places = at; toMac = mac; a.startActivity(Intent(a, NearActivity::class.java)) }
        if (busy) Sheet(a, "Another transfer is still open", round?.let { "${it.done} of ${it.gives.size} files are sent." } ?: "").apply { row("next", "Show it") { NearActivity.give = null; a.startActivity(Intent(a, NearActivity::class.java)) }; row("close", "Stop it and send these", "", Ui.bad) { go() } }.show() else go() }
}
