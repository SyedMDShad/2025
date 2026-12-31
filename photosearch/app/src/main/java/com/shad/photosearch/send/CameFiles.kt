package com.shad.photosearch

import android.app.Activity
import android.content.Context
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File

/** the name of a list and, beside it, the way to empty it */
fun clearHead(a: Activity, name: String, sub: String, act: () -> Unit): View = hbox(a).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, Ui.dp(a, 8)); addView(Ui.title(a, name).apply { setPadding(0, 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f)); addView(Ui.chip(a, "Clear history", false) { Sheet(a, "Clear this history?", sub).apply { buttons("Clear history") { act(); true } }.show() }) }

fun mimeOf(name: String) = Docs.mime(File(name))

fun day(t: Long): String = java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.ENGLISH).format(java.util.Date(t))

/** a file with its small picture, or a sign for what it is */
private fun fileIcon(a: Activity, name: String, path: String): View { val t = mimeOf(name); return if (t.startsWith("image/") || t.startsWith("video/")) ImageView(a).apply { val s = Ui.dp(a, 44); layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = Ui.dp(a, 12) }; scaleType = ImageView.ScaleType.CENTER_CROP; rounded(this, 12); setBackgroundColor(Ui.track); Glide.with(a).load(File(path)).override(160).centerCrop().into(this) } else iconTile(a, AllPage.icon(AllPage.kind(name)), Ui.accent, 44) }

fun fileRow(a: Activity, f: File, sub: String, act: () -> Unit): View = hbox(a).apply { minimumHeight = Ui.dp(a, 60); setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6)); addView(fileIcon(a, f.name, f.path)); addView(vbox(a).apply { addView(Ui.label(a, f.name, 14.5f, Ui.text).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE }); addView(Ui.label(a, sub, 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 4), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)); isFocusable = true; Ui.pressable(this); setOnClickListener { act() } }

/** Choosing what is sent. All files of the phone by kind, or [at] = a folder that is open, as in a file manager: a touch on a folder goes into it, the round mark chooses it.
 *  Files and folders can be chosen together, and the marks stay while the owner walks around. */
class AllPage(private val a: MainActivity, private val toMac: Boolean = false) : Screen {
    /** [count] = how many files are in it, for a folder; -1 = not counted yet. Two are the same when the path is. */
    class F(val path: String, val size: Long, val time: Long, val count: Int = 0, val folder: Boolean = count > 0) { override fun equals(other: Any?) = other is F && other.path == path; override fun hashCode() = path.hashCode(); val name = path.substringAfterLast('/'); val dir = path.substringBeforeLast('/'); val kind = kind(name) }
    companion object { val ORDERS = listOf("Newest", "Oldest", "Biggest", "Smallest", "A to Z", "Z to A"); private val NAMES = Comparator<String> { x, y -> names(x, y) }
        /** by name as people count: "part 2" before "part 10" */
        fun names(x: String, y: String): Int { var i = 0; var j = 0; while (i < x.length && j < y.length) { if (x[i] in '0'..'9' && y[j] in '0'..'9') { val m = i; val n = j; while (i < x.length && x[i] in '0'..'9') i++; while (j < y.length && y[j] in '0'..'9') j++; val p = x.substring(m, i).trimStart('0'); val q = y.substring(n, j).trimStart('0'); val c = if (p.length != q.length) p.length - q.length else p.compareTo(q); if (c != 0) return c } else { val c = x[i].lowercaseChar().compareTo(y[j].lowercaseChar()); if (c != 0) return c; i++; j++ } }; return if (x.length - i != y.length - j) (x.length - i) - (y.length - j) else x.compareTo(y) }
        val KINDS = listOf("All", "Photos", "Videos", "Audio", "Documents", "Apps", "Zip", "Other")
        private val DOC = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "md", "rtf", "odt", "ods", "epub", "html", "json", "xml", "srt"); private val ZIP = setOf("zip", "rar", "7z", "tar", "gz", "iso")
        fun kind(n: String): Int { val e = n.substringAfterLast('.', "").lowercase(); val t = mimeOf(n); return when { e == "apk" || e == "apks" || e == "xapk" -> 5; e in ZIP -> 6; e in DOC -> 4; t.startsWith("image/") -> 1; t.startsWith("video/") -> 2; t.startsWith("audio/") -> 3; else -> 7 } }
        fun icon(k: Int) = listOf("folder", "image", "video", "audio", "doc", "app", "archive", "doc")[k]
        /** every folder with all that is in it and below it */
        fun folders(l: List<F>): List<F> { class S { var n = 0; var size = 0L; var time = 0L }; val m = HashMap<String, S>(); val root = Safe.storage.path
            for (f in l) { var d = f.dir; while (d.length > 1 && d != root && d.substringBeforeLast('/') != "/storage") { val s = m.getOrPut(d) { S() }; s.n++; s.size += f.size; if (f.time > s.time) s.time = f.time; d = d.substringBeforeLast('/', "") } }; return m.map { (p, s) -> F(p, s.size, s.time, s.n) } }
        /** all files of these folders, as they are on the phone now, and for each the folder it arrives in; hidden and empty folders do not go */
        fun inside(l: List<File>): Pair<List<File>, Map<String, String>> { val o = ArrayList<File>(); val at = HashMap<String, String>(); val used = HashSet<String>()
            for (d in l) { var nm = d.name; var k = 2; while (!used.add(nm.lowercase())) nm = "${d.name} (${k++})"; for (f in d.walkTopDown().onEnter { it == d || !it.name.startsWith(".") && it != Safe.privateDir }) if (f.isFile && !f.name.startsWith(".")) { o += f; val r = f.parentFile!!.path.removePrefix(d.path).trim('/'); at[f.path] = if (r.isEmpty()) nm else "$nm/$r" } }; return o to at }
        fun all(c: Context): List<F> { val o = ArrayList<F>(); val root = Safe.storage.path; val no = Safe.privateDir.path
            try { c.contentResolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), arrayOf("_data", "_size", "date_modified"), "_size > 0", null, null)?.use { q -> while (q.moveToNext()) { val p = q.getString(0) ?: continue; if (p.startsWith(no) || "/." in p || p.startsWith("$root/Android/")) continue; o += F(p, q.getLong(1), q.getLong(2) * 1000) } } } catch (_: Exception) { }; return o } }
    override val title = "Choose files"; private val box = vbox(a); override val view: View = box; private val list = RecyclerView(a); private val lay = LinearLayoutManager(a); private val root = Safe.storage.path
    private var all: List<F> = emptyList(); private var known: Map<String, F> = emptyMap(); /** what is known about folders: how many files and how big */ private val sums = java.util.concurrent.ConcurrentHashMap<String, F>()
    private var l: List<F> = emptyList(); private val chosen = LinkedHashSet<F>(); private val roots = HashSet<String>(); private var kind = 0; private var at: String? = null; private val places = HashMap<String, Int>(); private var order = 0; private var inner = Api.sp.getInt("send_order", 4).coerceIn(0, 5); private var turn = 0; private var got = false; private var busy = false
    private val find = edit(a, "Search by name"); private val chips = flow(a); private val trail = hbox(a); private val trailBox = android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; visibility = View.GONE; addView(trail) }
    private val none = Ui.label(a, "Looking for your files…", 14.5f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(Ui.dp(a, 30), Ui.dp(a, 30), Ui.dp(a, 30), 0) }; private val go = Ui.button(a, "Send") { send() }
    private class H(val row: LinearLayout) : RecyclerView.ViewHolder(row)
    private val ad = object : RecyclerView.Adapter<H>() { override fun getItemCount() = l.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int) = H(hbox(a).apply { layoutParams = RecyclerView.LayoutParams(-1, -2); minimumHeight = Ui.dp(a, 62); isFocusable = true; Ui.pressable(this) }).apply { row.setOnClickListener { l.getOrNull(bindingAdapterPosition)?.let { if (it.folder) enter(it.path) else mark(it) } }; row.setOnLongClickListener { l.getOrNull(bindingAdapterPosition)?.let { if (it.folder) mark(it) else openAny(a, File(it.path)) }; true } }
        override fun onBindViewHolder(h: H, i: Int) { val f = l[i]; val on = f in chosen || above(f) != null; val s = if (f.folder) sums[f.path] ?: f else f; h.row.removeAllViews(); h.row.addView(if (f.folder) iconTile(a, "folder", Ui.accent, 44) else fileIcon(a, f.name, f.path))
            val sub = listOf(if (!f.folder) fmtBytes(f.size.toDouble()) else if (s.count < 0) "Counting…" else if (s.count == 0) "Empty" else "${n(s.count, "file")}  ·  ${fmtBytes(s.size.toDouble())}", if (f.folder) "" else day(f.time), if (at == f.dir) "" else where(f.dir)).filter { it.isNotEmpty() }.joinToString("  ·  ")
            h.row.addView(vbox(a).apply { addView(Ui.label(a, f.name, 14.5f, Ui.text, on).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE }); addView(Ui.label(a, sub, 12f, Ui.muted).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, Ui.dp(a, 4), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)); h.row.isSelected = on
            h.row.addView(FrameLayout(a).apply { val d = Ui.dp(a, 26); addView(FrameLayout(a).apply { background = if (on) Ui.fillBg(a, 99) else Ui.roundBg(a, 0, 99, Ui.muted); if (on) addView(IconView(a, "check", Ui.onFill, 15), FrameLayout.LayoutParams(Ui.dp(a, 15), Ui.dp(a, 15), Gravity.CENTER)) }, FrameLayout.LayoutParams(d, d, Gravity.CENTER_VERTICAL or Gravity.END))
                contentDescription = (if (on) "Chosen: " else "Choose ") + f.name; isFocusable = true; setOnClickListener { mark(f) } }, LinearLayout.LayoutParams(Ui.dp(a, 56), Ui.dp(a, 56))) } }
    init { val m = Ui.dp(a, 16); box.addView(find, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, 0, m, Ui.dp(a, 4)) }); box.addView(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; clipToPadding = false; setPadding(m, 0, m, 0); addView(chips) }); box.addView(trailBox, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, 0, m, 0) }); box.addView(FrameLayout(a).apply { addView(none); addView(list, FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(-1, 0, 1f)); box.addView(go, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, Ui.dp(a, 8), m, Ui.dp(a, 10)) }); list.layoutManager = lay; list.adapter = ad; list.itemAnimator = null; list.clipToPadding = false; list.setPadding(m, 0, m, Ui.dp(a, 10)); list.overScrollMode = View.OVER_SCROLL_NEVER
        find.addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun afterTextChanged(s: android.text.Editable?) { mainHandler.removeCallbacks(run); mainHandler.postDelayed(run, 200) } }); foot() }
    private val run = Runnable { show() }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "select", "All", about = "Choose all that show") { val free = l.filter { above(it) == null }; if (free.isNotEmpty() && chosen.containsAll(free)) chosen.removeAll(free.toSet()) else for (f in free.sortedBy { if (it.folder) it.path.length else 0 }) if (f !in chosen && above(f) == null) add(f); foot(); ad.notifyDataSetChanged() })
        box.addView(NamedBtn(a, "sort", "Order") { if (at == null) sortSheet(a, ORDERS + "Folder", order) { order = it; show() } else sortSheet(a, ORDERS, inner) { inner = it; Api.sp.edit().putInt("send_order", it).apply(); show() } }) }
    override fun start() { box.setPadding(0, 0, 0, a.bottomInset); if (!Safe.allowed()) { none.text = "Allow all files access to see your files here."; Act.ready(a) {}; return }; if (!got) bg { val x = all(a.applicationContext); val y = folders(x); val z = x.associateBy { it.path }; ui { got = true; all = x; known = z; for (f in y) sums[f.path] = f; show() } } }
    /** one folder up; from the top back to all files */
    override fun onBack(): Boolean { val d = at ?: return false; if (d == root) { at = null; find.setText(""); show() } else enter(up(d)); return true }
    private fun up(d: String) = d.substringBeforeLast('/').let { if (it == "/storage" || it.isEmpty()) root else it }
    private fun where(d: String) = if (d == root) "Phone" else d.substringAfterLast('/')
    internal fun enter(d: String) { at?.let { places[it] = lay.findFirstVisibleItemPosition().coerceAtLeast(0) }; at = d; if (find.text.isNotEmpty()) { find.setText(""); mainHandler.removeCallbacks(run) }; show(places[d] ?: 0) }

    /** the chosen folder this lies in, or null */
    private fun above(f: F): String? { if (roots.isEmpty()) return null; var d = f.dir; while (d.length > 1) { if (d in roots) return d; d = d.substringBeforeLast('/', "") }; return null }
    internal fun mark(f: F) { val up = above(f); if (up != null) { a.toast("It goes with the folder ${up.substringAfterLast('/')}"); return }; if (!chosen.remove(f)) add(f); foot(); ad.notifyDataSetChanged() }
    /** what was chosen inside a folder before goes with the folder now, so nothing counts twice */
    private fun add(f: F) { if (f.folder) { val p = f.path + "/"; chosen.removeAll { it.path.startsWith(p) }; roots += f.path }; chosen += f }
    private fun send() { if (chosen.isEmpty() || busy) return; val files = chosen.filter { !it.folder }.map { File(it.path) }; val d = chosen.filter { it.folder }.map { File(it.path) }; if (d.isEmpty()) { Near.open(a, files, toMac); return }
        busy = true; go.text = "Looking into the folders…"; bg { val (x, to) = try { inside(d) } catch (_: Exception) { Pair(emptyList<File>(), emptyMap<String, String>()) }; ui { busy = false; foot(); if (x.isEmpty() && files.isEmpty()) a.toast("There is nothing in these folders that can be sent") else if (!a.isDestroyed) Near.open(a, x + files, toMac, to) } } }
    private fun foot() { roots.clear(); var k = 0; var inIt = 0; var size = 0L; for (f in chosen) if (f.folder) { roots += f.path; k++; val s = sums[f.path] ?: f; inIt += maxOf(0, s.count); size += s.size } else size += f.size
        val single = chosen.size - k; val what = if (k == 0) n(single, "file") else n(k, "folder") + (if (single > 0) " and ${n(single, "file")}" else "") + (if (inIt > 0) " (${n(inIt + single, "file")})" else "")
        go.text = if (chosen.isEmpty()) "Mark what you want to send" else "Send $what, ${fmtBytes(size.toDouble())}"; go.alpha = if (chosen.isEmpty()) 0.5f else 1f }

    /** the way to the open folder; every part of it can be touched */
    private fun path(d: String) { trail.removeAllViews(); val base = if (d == root || d.startsWith("$root/")) root else "/storage/" + d.removePrefix("/storage/").substringBefore('/'); val steps = ArrayList<Pair<String, String>>(); steps += "Phone" to root; if (base != root) steps += base.substringAfterLast('/') to base
        var p = base; for (x in d.removePrefix(base).split('/').filter { it.isNotEmpty() }) { p = "$p/$x"; steps += x to p }
        steps.forEachIndexed { i, (nm, to) -> if (i > 0) trail.addView(Ui.label(a, "›", 15f, Ui.muted)); val last = i == steps.size - 1; trail.addView(Ui.label(a, nm, 14f, if (last) Ui.text else Ui.accent, last).apply { val h = Ui.dp(a, 8); setPadding(h, Ui.dp(a, 12), h, Ui.dp(a, 12)); isFocusable = true; if (!last) setOnClickListener { enter(to) } }) }; trailBox.post { trailBox.fullScroll(View.FOCUS_RIGHT) } }
    /** what lies in a folder, as it is on the phone now. The media list of the phone knows most sizes already, only the others are asked for. */
    private fun content(d: String, k: Map<String, F>): List<F>? { val o = ArrayList<F>(); val no = Safe.privateDir.path; for (nm in File(d).list() ?: return null) { if (nm.startsWith(".")) continue; val p = "$d/$nm"; if (p == no) continue; val x = k[p]; if (x != null) { o += x; continue }; val f = File(p); o += if (f.isDirectory) sums[p] ?: F(p, 0, f.lastModified(), -1, true) else F(p, f.length(), f.lastModified()) }
        if (d == root) a.getExternalFilesDirs(null).filterNotNull().map { it.path.substringBefore("/Android/") }.filter { it != root }.forEach { p -> o += sums[p] ?: F(p, 0, 0, -1, true) }; return o }
    private fun sorted(f: List<F>, o: Int): List<F> { fun s(x: F): F { return if (x.folder) sums[x.path] ?: x else x }; return when (o) { 0 -> f.sortedByDescending { s(it).time }; 1 -> f.sortedBy { s(it).time }; 2 -> f.sortedByDescending { s(it).size }; 3 -> f.sortedBy { s(it).size }; 4 -> f.sortedWith(compareBy(NAMES) { it.name }); 5 -> f.sortedWith(compareByDescending(NAMES) { it.name }); else -> f.sortedWith(compareBy<F> { it.dir.lowercase() }.thenByDescending { it.time }) } }
    private fun show(to: Int = 0) { val d = at; chips.removeAllViews(); chips.addView(Ui.chip(a, "Folders", d != null) { if (at == null) enter(root) }); if (d != null) chips.addView(Ui.chip(a, "All files", false) { at = null; show() }) else KINDS.forEachIndexed { k, n -> if (k == 0 || all.any { it.kind == k }) chips.addView(Ui.chip(a, n, k == kind) { kind = k; show() }) }
        trailBox.visibility = if (d == null) View.GONE else View.VISIBLE; if (d != null) path(d)
        val t = ++turn; val q = find.text.toString().trim(); val k = kind; val o = if (d == null) order else inner; val x = all; val y = known
        bg { val r: List<F>? = if (d == null) sorted(x.filter { (k == 0 || it.kind == k) && (q.isEmpty() || it.name.contains(q, true)) }, o)
                else (if (q.isEmpty()) content(d, y) else (sums.values + x).filter { it.path.startsWith("$d/") && it.name.contains(q, true) })?.let { z -> val (f, g) = z.partition { it.folder }; sorted(f, o) + sorted(g, o) }
            val s = r?.sumOf { if (it.folder) 0L else it.size } ?: 0L; val dirs = r?.count { it.folder } ?: 0
            ui { if (t == turn) { l = r ?: emptyList(); ad.notifyDataSetChanged(); lay.scrollToPositionWithOffset(to, 0); none.text = if (r == null) "Android keeps this folder closed for other apps" else if (r.isEmpty()) (if (q.isEmpty() && d != null) "This folder is empty" else "Nothing found") else ""
                a.headline(title, if (d == null) "${n(l.size, "file")}, ${fmtBytes(s.toDouble())}" else listOf(if (dirs > 0) n(dirs, "folder") else "", if (l.size > dirs) "${n(l.size - dirs, "file")}, ${fmtBytes(s.toDouble())}" else "").filter { it.isNotEmpty() }.joinToString("  ·  ")); if (got && d != null) count(l.filter { it.folder && sums[it.path] == null }, t) } } } }
    /** counts the folders that the phone's media list does not know, after the page shows */
    private fun count(f: List<F>, t: Int) { if (f.isEmpty()) return; bg { for (x in f) { var k = 0; var size = 0L; try { for (y in File(x.path).walkTopDown().onEnter { t == turn && (it.path == x.path || !it.name.startsWith(".")) }) if (y.isFile && !y.name.startsWith(".")) { k++; size += y.length() } } catch (_: Exception) { }; if (t != turn) return@bg; sums[x.path] = F(x.path, size, x.time, k, true) }
        ui { if (t == turn) { foot(); if (inner == 2 || inner == 3) show(lay.findFirstVisibleItemPosition().coerceAtLeast(0)) else ad.notifyDataSetChanged() } } } }
}
