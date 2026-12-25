package com.shad.photosearch

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File

/** Hands files to Google Drive's own upload page: there the owner picks the account and the folder, or makes a new one, and Drive uploads in the background. This app needs no password for it and never sees the Drive. */
object Drive {
    const val APP = "com.google.android.apps.docs"; const val MOST = 100
    class One(val name: String, val size: Long, val uri: Uri, val mime: String) { val key get() = Watch.key(name, size) }
    fun of(c: Context, m: Media) = One(m.name, m.size, Act.shareUri(c, m), m.mime.ifEmpty { if (m.video) "video/*" else "image/*" })
    fun of(s: Song) = One(File(s.path).name.ifEmpty { s.name }, s.size, s.uri, Docs.mime(File(s.path)).takeIf { it.startsWith("audio") } ?: "audio/*")
    fun of(c: Context, f: File) = One(f.name, f.length(), Docs.uri(c, f), Docs.mime(f))
    fun there(c: Context) = try { c.packageManager.getPackageInfo(APP, 0); true } catch (_: Exception) { false }
    fun send(a: Activity, l: List<One>): Boolean { if (l.isEmpty()) return false; val some = l.take(MOST); val u = ArrayList(some.map { it.uri }); val kind = some.map { it.mime.substringBefore('/') }.distinct(); val t = if (some.size == 1) some[0].mime else if (kind.size == 1) kind[0] + "/*" else "*/*"
        val i = (if (some.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, u[0]).putExtra(Intent.EXTRA_SUBJECT, some[0].name).putExtra(Intent.EXTRA_TITLE, some[0].name) else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, u)).setType(t).setPackage(APP).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.clipData = ClipData.newRawUri(null, u[0]).apply { for (x in u.drop(1)) addItem(ClipData.Item(x)) }
        return try { a.startActivity(i); note(a, some); true } catch (e: Exception) { android.util.Log.w("SyedGallery", "drive", e); android.widget.Toast.makeText(a, if (there(a)) "Google Drive does not take this file" else "Google Drive is not on this phone", android.widget.Toast.LENGTH_LONG).show(); false } }
    fun media(a: Activity, l: List<Media>) = send(a, l.map { of(a, it) }).also { if (it && l.size > MOST) android.widget.Toast.makeText(a, "The first $MOST go now, then do the others", android.widget.Toast.LENGTH_LONG).show() }

    // what was handed over already, so that nothing goes twice by mistake
    private var gone: HashSet<String>? = null
    @Synchronized private fun all(c: Context): HashSet<String> = gone ?: HashSet<String>().also { s -> try { File(c.filesDir, "drive.txt").forEachLine { x -> if (x.isNotEmpty()) s += x } } catch (_: Exception) { }; gone = s }
    @Synchronized fun sent(c: Context, x: One) = x.key in all(c)
    @Synchronized private fun note(c: Context, l: List<One>) { last = l; val s = all(c); val n = l.map { it.key }.filter { s.add(it) }; if (n.isNotEmpty()) try { File(c.filesDir, "drive.txt").appendText(n.joinToString("\n", postfix = "\n")) } catch (_: Exception) { } }
    @Volatile var last: List<One> = emptyList(); private set
    @Synchronized fun again(c: Context, l: List<One>) { last = emptyList(); val s = all(c); l.forEach { s -= it.key }; try { File(c.filesDir, "drive.txt").writeText(s.joinToString("\n", postfix = "\n")) } catch (_: Exception) { } }
}

/** What is worth a place in the Drive, by kind, with a tick for each file. */
class DrivePage(private val a: MainActivity) : Screen {
    override val title = "Google Drive"; override val tag = "drive"; private val box = vbox(a); override val view: View = box; private val chips = vbox(a); private val say = Ui.label(a, "", 12.5f, Ui.muted); private val list = RecyclerView(a); private val foot = vbox(a)
    private class Row(val one: Drive.One, val media: Media?, val sub: String, val time: Long); private class Pile(val name: String, val l: List<Row>)
    private var kind = Api.sp.getInt("drive_kind", 0).coerceIn(0, 4); private var rows: List<Row> = emptyList(); private var piles: List<Pile> = emptyList(); private val on = LinkedHashSet<Row>(); private var old = false; private var turn = 0
    init { list.layoutManager = LinearLayoutManager(a); list.itemAnimator = null; list.overScrollMode = View.OVER_SCROLL_NEVER; box.addView(chips); box.addView(say.apply { setPadding(Ui.dp(a, 18), Ui.dp(a, 8), Ui.dp(a, 18), Ui.dp(a, 8)); setLineSpacing(0f, 1.15f) }); box.addView(list, LinearLayout.LayoutParams(-1, 0, 1f)); box.addView(foot); list.setPadding(Ui.dp(a, 14), 0, Ui.dp(a, 14), Ui.dp(a, 14)); list.clipToPadding = false; list.adapter = Ad() }
    override fun start() { foot.setPadding(Ui.dp(a, 14), Ui.dp(a, 6), Ui.dp(a, 14), a.bottomInset + Ui.dp(a, 10)); fill() }
    private fun fill() { val k = ++turn; chips.removeAllViews(); chips.addView(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; addView(hbox(a).apply { val q = Ui.dp(a, 14); setPadding(q, 0, q, 0); for ((i, s) in listOf("Big videos", "All videos", "Albums", "Music and sound", "Recordings").withIndex()) addView(Ui.chip(a, s, i == kind) { kind = i; Api.sp.edit().putInt("drive_kind", i).apply(); on.clear(); fill() }) }) })
        val show = old; bg { val c = a.applicationContext; val day = java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.ENGLISH)
            fun row(m: Media) = Row(Drive.of(c, m), m, "${Tools.size(m.size)}  ·  ${if (m.video) Media.clock(m.duration) + "  ·  " else ""}${day.format(java.util.Date(m.taken))}", m.taken)
            fun fresh(l: List<Row>) = if (show) l else l.filter { !Drive.sent(c, it.one) }
            val r: List<Row> = when (kind) { 0 -> Lib.all.filter { it.video && it.size >= 100_000_000L }.sortedByDescending { it.size }.map { row(it) }; 1 -> Lib.all.filter { it.video }.map { row(it) }; 3 -> Song.all(c).map { s -> Row(Drive.of(s), null, "${Tools.size(s.size)}  ·  ${Media.clock(s.dur)}", 0) }; 4 -> Capture.saved().map { f -> Row(Drive.of(c, f), null, "${Tools.size(f.length())}  ·  ${day.format(java.util.Date(f.lastModified()))}", 0) }; else -> emptyList() }
            val p = if (kind != 2) emptyList() else Lib.albums.filter { it.dir != null && !it.locked }.map { Pile(it.name, fresh(it.items.map { m -> row(m) })) }.filter { it.l.isNotEmpty() }
            val left = fresh(r); ui { if (k != turn) return@ui; rows = left; piles = p; on.retainAll(left.toSet()); say.text = if (!Drive.there(a)) "The app Google Drive is not on this phone. Install it once, then this works." else if (kind == 2) "One touch takes the new pictures and videos of an album. Drive then asks for the account and the folder, and can make a new folder." else if (left.isEmpty()) (if (r.isEmpty()) "Nothing here." else "Everything here went to Drive already.") else "Tick what should go. Drive then asks for the account and the folder, and can make a new folder."; list.adapter?.notifyDataSetChanged(); bottom() } } }
    private fun bottom() { foot.removeAllViews(); if (kind != 2 && rows.isNotEmpty()) foot.addView(tiles(a, Ui.button(a, if (on.isEmpty()) "Tick all" else "Tick none", false) { if (on.isEmpty()) on.addAll(rows.take(Drive.MOST)) else on.clear(); list.adapter?.notifyDataSetChanged(); bottom() }, Ui.button(a, if (on.isEmpty()) "Upload" else "Upload ${on.size}, ${Tools.size(on.sumOf { it.one.size })}") { if (on.isEmpty()) a.toast("Tick a file first") else if (Drive.send(a, on.map { it.one })) { on.clear(); fill() } }.apply { alpha = if (on.isEmpty()) .5f else 1f }))
        val b = Drive.last; if (b.isNotEmpty()) foot.addView(linkRow(a, "restore", "Did they not go up?", "Shows the last ${n(b.size, "file")} here again") { Drive.again(a, b); fill() })
        foot.addView(optRow(a, "Show what went to Drive already", "", SwitchView(a, old) { old = it; on.clear(); fill() })) }
    private inner class H(val row: LinearLayout) : RecyclerView.ViewHolder(row)
    private inner class Ad : RecyclerView.Adapter<H>() {
        override fun getItemCount() = if (kind == 2) piles.size else rows.size
        override fun onCreateViewHolder(v: ViewGroup, t: Int) = H(hbox(a).apply { layoutParams = RecyclerView.LayoutParams(-1, -2); minimumHeight = Ui.dp(a, 68); isFocusable = true; Ui.pressable(this) })
        private fun one(t: String, z: Float, col: Int, b: Boolean = false) = Ui.label(a, t, z, col, b).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE }
        override fun onBindViewHolder(h: H, i: Int) { h.row.removeAllViews()
            if (kind == 2) { val p = piles.getOrNull(i) ?: return; h.row.addView(cover(a, p.l.first().media, 52)); h.row.addView(vbox(a).apply { addView(one(p.name, 15.5f, Ui.text, true)); addView(one("${n(p.l.size, if (old) "file" else "new file")}  ·  ${Tools.size(p.l.sumOf { it.one.size })}", 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 5), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)); h.row.addView(IconView(a, "upload", Ui.accent, 22)); h.row.contentDescription = p.name
                h.row.setOnClickListener { Sheet(a, p.name, "${n(p.l.size, "file")}, ${Tools.size(p.l.sumOf { it.one.size })}. ${if (p.l.size > Drive.MOST) "Drive takes ${Drive.MOST} at a time, the oldest first." else ""}").apply { row("upload", if (p.l.size > Drive.MOST) "Upload the first ${Drive.MOST}" else "Upload all") { Drive.send(a, p.l.sortedBy { it.time }.map { it.one }) }; if (p.l.any { it.media?.video == true }) row("video", "Only the videos") { Drive.send(a, p.l.filter { it.media?.video == true }.sortedBy { it.time }.map { it.one }) }; row("folder", "Open the album") { Lib.albums.firstOrNull { it.name == p.name }?.let { a.open(it.name, AlbumPage(a, it.key, it.name)) } } }.show() }; return }
            val r = rows.getOrNull(i) ?: return; val yes = r in on; h.row.addView(if (r.media != null) cover(a, r.media, 52) else iconTile(a, if (r.one.mime.startsWith("video")) "video" else "audio", Ui.accent, 48)); h.row.addView(vbox(a).apply { addView(one(r.one.name, 14.5f, if (yes) Ui.accent else Ui.text, true)); addView(one(r.sub + if (old && Drive.sent(a, r.one)) "  ·  went to Drive" else "", 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 5), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f))
            h.row.addView(FrameLayout(a).apply { background = if (yes) Ui.fillBg(a, 99) else Ui.roundBg(a, 0, 99, Ui.muted); if (yes) addView(IconView(a, "check", Ui.onFill, 16), FrameLayout.LayoutParams(Ui.dp(a, 16), Ui.dp(a, 16), Gravity.CENTER)) }, LinearLayout.LayoutParams(Ui.dp(a, 26), Ui.dp(a, 26)).apply { marginStart = Ui.dp(a, 10) }); h.row.contentDescription = r.one.name + if (yes) ", ticked" else ""
            h.row.setOnClickListener { if (!on.remove(r)) { if (on.size >= Drive.MOST) { a.toast("Drive takes ${Drive.MOST} at a time"); return@setOnClickListener }; on += r }; notifyItemChanged(h.bindingAdapterPosition); bottom() } }
    }
}
