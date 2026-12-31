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
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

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
    /** [count] = how many files are in it and below it, for a folder; -1 = not counted yet. [items] = what lies directly in it, as My Files counts; -1 = Android keeps it closed, -2 = not looked yet. Two are the same when the path is. */
    class F(val path: String, val size: Long, val time: Long, val count: Int = 0, val folder: Boolean = count > 0, @Volatile var items: Int = -2) { override fun equals(other: Any?) = other is F && other.path == path; override fun hashCode() = path.hashCode(); val name = path.substringAfterLast('/'); val dir = path.substringBeforeLast('/'); val kind = kind(name) }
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
        /** All files the phone's media list knows. The list has rows for folders too, with a size like a small file: the disk says which they are, and they stay out. */
        fun all(c: Context): List<F> { val o = ArrayList<F>(); val root = Safe.storage.path; val no = Safe.privateDir.path; val dirs = HashSet<String>()
            try { c.contentResolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), arrayOf("_data", "_size", "date_modified", "mime_type"), "_size > 0", null, null)?.use { q -> while (q.moveToNext()) { val p = q.getString(0) ?: continue; if (p.startsWith(no) || "/." in p || p.startsWith("$root/Android/")) continue; val m = q.getString(3); val f = F(p, q.getLong(1), q.getLong(2) * 1000)
                if ((m.isNullOrEmpty() || m == "application/octet-stream" || f.kind == 7) && File(p).isDirectory) continue; dirs += f.dir; o += f } } } catch (_: Exception) { }; o.removeAll { it.path in dirs }; return o }
        private fun shown(name: String) = !name.startsWith(".")
        /** one thing on the disk, read from the disk: folder or file, its size and its date */
        private fun one(p: String): F? = try { val t = Files.readAttributes(File(p).toPath(), BasicFileAttributes::class.java); if (t.isDirectory) F(p, 0, t.lastModifiedTime().toMillis(), -1, true, items(p)) else F(p, t.size(), t.lastModifiedTime().toMillis()) }
            catch (_: Exception) { val f = File(p); if (f.isDirectory) F(p, 0, f.lastModified(), -1, true, items(p)) else if (f.exists()) F(p, f.length(), f.lastModified()) else null }
        private fun items(p: String) = File(p).list()?.count { shown(it) } ?: -1
        /** What lies in a folder: every folder, empty ones too, and every file, as My Files shows them. Only the disk is asked, never the media list. null = Android keeps it closed. */
        fun content(d: String, more: List<String> = emptyList()): List<F>? { val l = File(d).list() ?: return null; val o = arrayOfNulls<F>(l.size); java.util.stream.IntStream.range(0, l.size).parallel().forEach { i -> if (shown(l[i])) o[i] = one("$d/${l[i]}") }; return o.filterNotNull() + more.mapNotNull { one(it) } }
        /** everything below a folder, for the search; null when [go] said stop */
        fun below(d: String, go: () -> Boolean): List<F>? { val o = ArrayList<F>(); val m = HashMap<String, F>(); var ok = true; fun put(f: F) { o += f; m[f.dir]?.let { it.items++ } }
            Files.walkFileTree(File(d).toPath(), object : SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(p: Path, t: BasicFileAttributes): FileVisitResult { if (!go()) { ok = false; return FileVisitResult.TERMINATE }; val x = p.toString(); if (x == d) return FileVisitResult.CONTINUE; val f = F(x, 0, t.lastModifiedTime().toMillis(), -1, true, 0); if (!shown(f.name)) return FileVisitResult.SKIP_SUBTREE; put(f); m[x] = f; return FileVisitResult.CONTINUE }
                override fun visitFile(p: Path, t: BasicFileAttributes): FileVisitResult { val f = F(p.toString(), t.size(), t.lastModifiedTime().toMillis()); if (shown(f.name)) put(f); return FileVisitResult.CONTINUE }
                override fun visitFileFailed(p: Path, e: java.io.IOException): FileVisitResult { one(p.toString())?.let { if (shown(it.name)) put(it) }; return FileVisitResult.CONTINUE }
                override fun postVisitDirectory(p: Path, e: java.io.IOException?) = FileVisitResult.CONTINUE }); return if (ok) o else null }
        /** how many files a folder holds with all below it, and how big they are: just what [inside] sends; null when [go] said stop */
        fun measure(d: String, go: () -> Boolean): F? { var k = 0; var size = 0L; var ok = true
            Files.walkFileTree(File(d).toPath(), object : SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(p: Path, t: BasicFileAttributes): FileVisitResult { if (!go()) { ok = false; return FileVisitResult.TERMINATE }; val x = p.toString(); return if (x == d || shown(x.substringAfterLast('/'))) FileVisitResult.CONTINUE else FileVisitResult.SKIP_SUBTREE }
                override fun visitFile(p: Path, t: BasicFileAttributes): FileVisitResult { if (t.isRegularFile && shown(p.toString().substringAfterLast('/'))) { k++; size += t.size() }; return FileVisitResult.CONTINUE }
                override fun visitFileFailed(p: Path, e: java.io.IOException) = FileVisitResult.CONTINUE
                override fun postVisitDirectory(p: Path, e: java.io.IOException?) = FileVisitResult.CONTINUE }); return if (ok) F(d, size, 0, k, true) else null } }
    override val title = "Choose files"; private val box = vbox(a); override val view: View = box; private val list = RecyclerView(a); private val lay = LinearLayoutManager(a); private val root = Safe.storage.path
    private var all: List<F> = emptyList(); /** what is known about folders: how many files and how big */ private val sums = java.util.concurrent.ConcurrentHashMap<String, F>(); /** the folders whose sum came from the disk itself */ private val exact = java.util.concurrent.ConcurrentHashMap.newKeySet<String>(); /** all below the folder that was searched last */ @Volatile private var tree: Pair<String, List<F>>? = null; private val treeLock = Any()
    private var l: List<F> = emptyList(); private val chosen = LinkedHashSet<F>(); private val roots = HashSet<String>(); private var kind = 0; private var at: String? = null; private val places = HashMap<String, Int>(); private var order = 0; private var inner = Api.sp.getInt("send_order", 4).coerceIn(0, 5); private var turn = 0; private var got = false; private var busy = false
    private val find = edit(a, "Search by name"); private val chips = flow(a); private val trail = hbox(a); private val trailBox = android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; visibility = View.GONE; addView(trail) }
    private val none = Ui.label(a, "Looking for your files…", 14.5f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(Ui.dp(a, 30), Ui.dp(a, 30), Ui.dp(a, 30), 0) }; private val go = Ui.button(a, "Send") { send() }
    private class H(val row: LinearLayout) : RecyclerView.ViewHolder(row)
    private val ad = object : RecyclerView.Adapter<H>() { override fun getItemCount() = l.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int) = H(hbox(a).apply { layoutParams = RecyclerView.LayoutParams(-1, -2); minimumHeight = Ui.dp(a, 62); isFocusable = true; Ui.pressable(this) }).apply { row.setOnClickListener { l.getOrNull(bindingAdapterPosition)?.let { if (it.folder) enter(it.path) else mark(it) } }; row.setOnLongClickListener { l.getOrNull(bindingAdapterPosition)?.let { if (it.folder) mark(it) else openAny(a, File(it.path)) }; true } }
        override fun onBindViewHolder(h: H, i: Int) { val f = l[i]; val on = f in chosen || above(f) != null; val s = if (f.folder) sums[f.path] ?: f else f; h.row.removeAllViews(); h.row.addView(if (f.folder) iconTile(a, "folder", Ui.accent, 44) else fileIcon(a, f.name, f.path))
            val sub = (if (f.folder) listOf(if (f.items >= 0) n(f.items, "item") else if (f.items == -1) "Closed by Android" else "", if (f.time > 0) day(f.time) else "", if (s.count > 0) fmtBytes(s.size.toDouble()) else "") else listOf(fmtBytes(f.size.toDouble()), day(f.time))).plus(if (at == f.dir) "" else where(f.dir)).filter { it.isNotEmpty() }.joinToString("  ·  ")
            h.row.addView(vbox(a).apply { addView(Ui.label(a, f.name, 14.5f, Ui.text, on).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE }); addView(Ui.label(a, sub, 12f, Ui.muted).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, Ui.dp(a, 4), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)); h.row.isSelected = on
            h.row.addView(FrameLayout(a).apply { val d = Ui.dp(a, 26); addView(FrameLayout(a).apply { background = if (on) Ui.fillBg(a, 99) else Ui.roundBg(a, 0, 99, Ui.muted); if (on) addView(IconView(a, "check", Ui.onFill, 15), FrameLayout.LayoutParams(Ui.dp(a, 15), Ui.dp(a, 15), Gravity.CENTER)) }, FrameLayout.LayoutParams(d, d, Gravity.CENTER_VERTICAL or Gravity.END))
                contentDescription = (if (on) "Chosen: " else "Choose ") + f.name; isFocusable = true; setOnClickListener { mark(f) } }, LinearLayout.LayoutParams(Ui.dp(a, 56), Ui.dp(a, 56))) } }
    init { val m = Ui.dp(a, 16); box.addView(find, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, 0, m, Ui.dp(a, 4)) }); box.addView(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; clipToPadding = false; setPadding(m, 0, m, 0); addView(chips) }); box.addView(trailBox, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, 0, m, 0) }); box.addView(FrameLayout(a).apply { addView(none); addView(list, FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(-1, 0, 1f)); box.addView(go, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, Ui.dp(a, 8), m, Ui.dp(a, 10)) }); list.layoutManager = lay; list.adapter = ad; list.itemAnimator = null; list.clipToPadding = false; list.setPadding(m, 0, m, Ui.dp(a, 10)); list.overScrollMode = View.OVER_SCROLL_NEVER
        find.addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun afterTextChanged(s: android.text.Editable?) { mainHandler.removeCallbacks(run); mainHandler.postDelayed(run, 200) } }); foot() }
    private val run = Runnable { show() }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "select", "All", about = "Choose all that show") { val free = l.filter { above(it) == null }; if (free.isNotEmpty() && chosen.containsAll(free)) chosen.removeAll(free.toSet()) else for (f in free.sortedBy { if (it.folder) it.path.length else 0 }) if (f !in chosen && above(f) == null) add(f); foot(); ad.notifyDataSetChanged() })
        box.addView(NamedBtn(a, "sort", "Order") { if (at == null) sortSheet(a, ORDERS + "Folder", order) { order = it; show() } else sortSheet(a, ORDERS, inner) { inner = it; Api.sp.edit().putInt("send_order", it).apply(); show() } }) }
    override fun start() { box.setPadding(0, 0, 0, a.bottomInset); if (!Safe.allowed()) { none.text = "Allow all files access to see your files here."; Act.ready(a) {}; return }; val again = got; val was = seen; seen = FolderBin.turn; val clean = was != seen
        // what was marked is on its way: the next choice begins empty
        if (sentWith != null && Near.round.let { it != null && it !== sentWith && (it.pushing || it.moved.get() > 0 || it.done > 0) }) { sentWith = null; chosen.clear(); foot(); ad.notifyDataSetChanged() }
        if (again && at != null) { tree = null; show(here()) }
        val marked = chosen.toList(); bg { val x = all(a.applicationContext); val y = folders(x); val gone = marked.filter { !File(it.path).exists() }.toSet()
            ui { got = true; all = x; exact.clear(); if (clean) sums.clear(); for (f in y) sums[f.path] = f; chosen.removeAll(gone); for (f in chosen) if (f.folder) todo += f.path; foot(); settle(); show(if (at == null && !again) 0 else here()) } } }
    /** the sending that was there before this page gave its files away, or [NONE]; null = nothing given */
    private var sentWith: Any? = null; private var seen = FolderBin.turn; private val NONE = Any()
    private fun give(l: List<File>, to: Map<String, String> = emptyMap()) { sentWith = Near.round ?: NONE; Near.open(a, l, toMac, to) }
    /** one folder up; from the top back to all files */
    override fun onBack(): Boolean { val d = at ?: return false; if (d == root) { at = null; find.setText(""); show() } else enter(up(d)); return true }
    private fun up(d: String) = d.substringBeforeLast('/').let { if (it == "/storage" || it.isEmpty()) root else it }
    private fun where(d: String) = if (d == root) "Phone" else d.substringAfterLast('/')
    private fun here() = lay.findFirstVisibleItemPosition().coerceAtLeast(0)
    internal fun enter(d: String) { at?.let { places[it] = here() }; at = d; tree = null; if (find.text.isNotEmpty()) { find.setText(""); mainHandler.removeCallbacks(run) }; show(places[d] ?: 0) }

    /** the chosen folder this lies in, or null */
    private fun above(f: F): String? { if (roots.isEmpty()) return null; var d = f.dir; while (d.length > 1) { if (d in roots) return d; d = d.substringBeforeLast('/', "") }; return null }
    internal fun mark(f: F) { val up = above(f); if (up != null) { a.toast("It goes with the folder ${up.substringAfterLast('/')}"); return }; if (!chosen.remove(f)) { add(f); if (f.folder && f.items == 0) a.toast("This folder is empty, so there is nothing in it to send") }; foot(); ad.notifyDataSetChanged() }
    /** what was chosen inside a folder before goes with the folder now, so nothing counts twice */
    private fun add(f: F) { if (f.folder) { val p = f.path + "/"; chosen.removeAll { it.path.startsWith(p) }; roots += f.path; if (f.path !in exact) { todo += f.path; settle() } }; chosen += f }
    /** A marked folder is counted on the disk, so the button says what really goes. */
    private val todo = java.util.concurrent.ConcurrentLinkedQueue<String>(); private var settling = false
    private fun settle() { if (settling) return; settling = true; bg { try { while (!a.isDestroyed) { val p = todo.poll() ?: break; if (p in exact) continue; val m = measure(p) { !a.isDestroyed } ?: break; sums[p] = m; exact += p; ui { foot() } } } finally { ui { settling = false; ad.notifyDataSetChanged(); if (todo.isNotEmpty() && !a.isDestroyed) settle() } } } }
    private fun send() { if (chosen.isEmpty() || busy) return; val files = chosen.filter { !it.folder }.map { File(it.path) }; val d = chosen.filter { it.folder }.map { File(it.path) }; if (d.isEmpty()) { give(files); return }
        busy = true; go.text = "Looking into the folders…"; bg { val (x, to) = try { inside(d) } catch (_: Exception) { Pair(emptyList<File>(), emptyMap<String, String>()) }; ui { busy = false; foot(); if (x.isEmpty() && files.isEmpty()) a.toast("There is nothing in these folders that can be sent") else if (!a.isDestroyed) give(x + files, to) } } }
    private fun foot() { roots.clear(); var k = 0; var inIt = 0; var size = 0L; for (f in chosen) if (f.folder) { roots += f.path; k++; val s = sums[f.path] ?: f; inIt += maxOf(0, s.count); size += s.size } else size += f.size
        val single = chosen.size - k; val what = if (k == 0) n(single, "file") else n(k, "folder") + (if (single > 0) " and ${n(single, "file")}" else "") + (if (inIt > 0) " (${n(inIt + single, "file")})" else "")
        go.text = if (chosen.isEmpty()) "Mark what you want to send" else "Send $what, ${fmtBytes(size.toDouble())}"; go.alpha = if (chosen.isEmpty()) 0.5f else 1f }

    /** the way to the open folder; every part of it can be touched */
    private fun path(d: String) { trail.removeAllViews(); val base = if (d == root || d.startsWith("$root/")) root else "/storage/" + d.removePrefix("/storage/").substringBefore('/'); val steps = ArrayList<Pair<String, String>>(); steps += "Phone" to root; if (base != root) steps += base.substringAfterLast('/') to base
        var p = base; for (x in d.removePrefix(base).split('/').filter { it.isNotEmpty() }) { p = "$p/$x"; steps += x to p }
        steps.forEachIndexed { i, (nm, to) -> if (i > 0) trail.addView(Ui.label(a, "›", 15f, Ui.muted)); val last = i == steps.size - 1; trail.addView(Ui.label(a, nm, 14f, if (last) Ui.text else Ui.accent, last).apply { val h = Ui.dp(a, 8); setPadding(h, Ui.dp(a, 12), h, Ui.dp(a, 12)); isFocusable = true; if (!last) setOnClickListener { enter(to) } }) }; trailBox.post { trailBox.fullScroll(View.FOCUS_RIGHT) } }
    /** the memory cards beside the phone's own storage */
    private fun cards() = a.getExternalFilesDirs(null).filterNotNull().map { it.path.substringBefore("/Android/") }.filter { it != root }
    /** Search below [d]: every folder and file on the disk, empty folders too. The first look into a folder is kept for the next letters. */
    private fun search(d: String, q: String): List<F>? { val l = synchronized(treeLock) { tree?.takeIf { it.first == d }?.second ?: below(d) { at == d && !a.isDestroyed }?.also { o -> for (f in folders(o.filter { !it.folder })) if (f.path.startsWith("$d/") && f.path !in exact) sums[f.path] = f; tree = d to o } } ?: return null; return l.filter { it.name.contains(q, true) } }
    private fun sorted(f: List<F>, o: Int): List<F> { fun s(x: F): F { return if (x.folder) sums[x.path] ?: x else x }; return when (o) { 0 -> f.sortedByDescending { it.time }; 1 -> f.sortedBy { it.time }; 2 -> f.sortedByDescending { s(it).size }; 3 -> f.sortedBy { s(it).size }; 4 -> f.sortedWith(compareBy(NAMES) { it.name }); 5 -> f.sortedWith(compareByDescending(NAMES) { it.name }); else -> f.sortedWith(compareBy<F> { it.dir.lowercase() }.thenByDescending { it.time }) } }
    private fun show(to: Int = 0) { val d = at; chips.removeAllViews(); chips.addView(Ui.chip(a, "Folders", d != null) { if (at == null) enter(root) }); if (d != null) chips.addView(Ui.chip(a, "All files", false) { at = null; show() }) else KINDS.forEachIndexed { k, n -> if (k == 0 || all.any { it.kind == k }) chips.addView(Ui.chip(a, n, k == kind) { kind = k; show() }) }
        trailBox.visibility = if (d == null) View.GONE else View.VISIBLE; if (d != null) path(d)
        val t = ++turn; val q = find.text.toString().trim(); val k = kind; val o = if (d == null) order else inner; val x = all
        fun line(z: List<F>): List<F> { val (f, g) = z.partition { it.folder }; return sorted(f, o) + sorted(g, o) }
        fun put(r: List<F>?, more: Boolean) { val s = r?.sumOf { if (it.folder) 0L else it.size } ?: 0L; val dirs = r?.count { it.folder } ?: 0
            ui { if (t == turn) { l = r ?: emptyList(); ad.notifyDataSetChanged(); lay.scrollToPositionWithOffset(to, 0); none.text = if (r == null) "Android keeps this folder closed for other apps" else if (r.isEmpty()) (if (more) "Searching…" else if (q.isEmpty() && d != null) "This folder is empty" else "Nothing found") else ""
                a.headline(title, if (d == null) "${n(l.size, "file")}, ${fmtBytes(s.toDouble())}" else listOf(if (dirs > 0) n(dirs, "folder") else "", if (l.size > dirs) "${n(l.size - dirs, "file")}, ${fmtBytes(s.toDouble())}" else "").filter { it.isNotEmpty() }.joinToString("  ·  ")); if (got && d != null && q.isEmpty()) count(l.filter { it.folder && it.items != 0 && sums[it.path] == null }, t) } } }
        bg { if (d == null) put(sorted(x.filter { (k == 0 || it.kind == k) && (q.isEmpty() || it.name.contains(q, true)) }, o), false) else if (q.isEmpty()) put(content(d, if (d == root) cards() else emptyList())?.let { line(it) }, false)
            else { if (tree?.first != d) put(line(x.filter { it.path.startsWith("$d/") && it.name.contains(q, true) }), true); search(d, q)?.let { put(line(it), false) } } } }
    /** counts the folders that the phone's media list does not know, after the page shows */
    private fun count(f: List<F>, t: Int) { if (f.isEmpty()) return; bg { for (x in f) { sums[x.path] = measure(x.path) { t == turn && !a.isDestroyed } ?: return@bg; exact += x.path }
        ui { if (t == turn) { foot(); if (inner == 2 || inner == 3) show(here()) else ad.notifyDataSetChanged() } } } }
}
