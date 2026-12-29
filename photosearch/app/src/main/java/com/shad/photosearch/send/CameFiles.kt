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
