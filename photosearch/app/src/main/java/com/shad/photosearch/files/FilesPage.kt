package com.shad.photosearch

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File

class FilesPage(private val a: MainActivity) : Screen {
    override val title = "Files and PDF"; override val tag = "files"; private val box = vbox(a); override val view: View = box; private val list = RecyclerView(a); private var all: List<File> = emptyList(); private var l: List<File> = emptyList(); private var kind = 0; private var order = 0; private var turn = 0; private var got = false
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "sort", "Order") { sortSheet(a, listOf("Newest", "Biggest", "Name", "Folder"), order) { order = it; show() } }) }
    private fun put(x: List<File>) = when (order) { 1 -> x.sortedByDescending { it.length() }; 2 -> x.sortedBy { it.name.lowercase() }; 3 -> x.sortedWith(compareBy<File> { it.parent?.lowercase() ?: "" }.thenByDescending { it.lastModified() }); else -> x.sortedByDescending { it.lastModified() } }
    private val find = edit(a, "Search by name or by words inside"); private val chips = flow(a); private val none = Ui.label(a, "", 14.5f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(Ui.dp(a, 30), Ui.dp(a, 30), Ui.dp(a, 30), 0) }
    private class H(val v: LinearLayout, val icon: FrameLayout, val name: TextView, val sub: TextView) : RecyclerView.ViewHolder(v)
    private val ad = object : RecyclerView.Adapter<H>() { override fun getItemCount() = l.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int): H { val i = FrameLayout(a); val n = Ui.label(a, "", 14.5f, Ui.text, true).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE }; val s = Ui.label(a, "", 12f, Ui.muted).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, Ui.dp(a, 4), 0, 0) }
            val more = FrameLayout(a).apply { contentDescription = "More"; addView(IconView(a, "dots", Ui.muted, 20), FrameLayout.LayoutParams(Ui.dp(a, 20), Ui.dp(a, 20), Gravity.CENTER)) }
            val v = hbox(a).apply { layoutParams = RecyclerView.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 8) }; background = Ui.cardBg(a); val q = Ui.dp(a, 12); setPadding(q, q, 0, q); addView(i); addView(vbox(a).apply { addView(n); addView(s) }, LinearLayout.LayoutParams(0, -2, 1f)); addView(more, LinearLayout.LayoutParams(Ui.dp(a, 46), Ui.dp(a, 44))); isFocusable = true; Ui.pressable(this) }
            val h = H(v, i, n, s); v.setOnClickListener { l.getOrNull(h.bindingAdapterPosition)?.let { FileActivity.open(a, it) } }; more.setOnClickListener { l.getOrNull(h.bindingAdapterPosition)?.let { menu(it) } }; v.setOnLongClickListener { more.performClick(); true }; return h }
        override fun onBindViewHolder(h: H, i: Int) { val f = l[i]; h.icon.removeAllViews(); h.icon.addView(iconTile(a, if (Docs.kind(f) == Docs.PDF) "print" else "doc", if (Docs.kind(f) == Docs.PDF) Ui.bad else Ui.accent, 40)); h.name.text = f.name; h.sub.text = "${Tools.size(f.length())}  ·  ${java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.ENGLISH).format(java.util.Date(f.lastModified()))}  ·  ${f.parentFile?.name ?: ""}" } }
    init { val m = Ui.dp(a, 14); box.addView(hbox(a).apply { setPadding(m, 0, m, Ui.dp(a, 8)); for ((i, n, f) in listOf(Triple("camera", "Scan to PDF", { a.open("New PDF", BuildPage(a, first = "camera")) }), Triple("image", "Pictures to PDF", { a.open("New PDF", BuildPage(a, first = "pictures")) }), Triple("plus", "Join PDFs", { join(emptyList()) }))) addView(Boxy.box(a, i, n, act = f), LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = Ui.dp(a, 4); marginEnd = Ui.dp(a, 4) }) })
        box.addView(find, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, 0, m, Ui.dp(a, 6)) }); box.addView(chips, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, 0, m, Ui.dp(a, 4)) }); box.addView(FrameLayout(a).apply { addView(none); addView(list, FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(-1, 0, 1f)); list.layoutManager = LinearLayoutManager(a); list.adapter = ad; list.clipToPadding = false; list.setPadding(m, 0, m, Ui.dp(a, 60)); list.overScrollMode = View.OVER_SCROLL_NEVER
        find.addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun afterTextChanged(s: android.text.Editable?) { mainHandler.removeCallbacks(run); mainHandler.postDelayed(run, 250) } }) }
    private val run = Runnable { show() }
    override fun start() { val t = ++turn; if (!Safe.allowed()) { none.text = "Allow all files access to see your files here."; Act.ready(a) {}; return }; if (!got) none.text = "Looking for your files…"; bg { val x = Docs.list(a.applicationContext); ui { if (t == turn) { all = x; got = true; show() } } } }
    private fun show() { chips.removeAllViews(); for ((k, n) in listOf(0 to "All", Docs.PDF to "PDF", Docs.TEXT to "Text", Docs.WORD to "Word")) chips.addView(Ui.chip(a, "$n  ${if (k == 0) all.size else all.count { Docs.kind(it) == k }}", k == kind) { kind = k; show() })
        val q = find.text.toString().trim(); val t = turn; val base = all.filter { kind == 0 || Docs.kind(it) == kind }; fun lay(x: List<File>) { l = x; ad.notifyDataSetChanged(); none.text = if (x.isEmpty()) (if (q.isEmpty()) "No files here" else "Nothing found") else ""; a.headline(title, n(x.size, "file")) }
        if (q.isEmpty()) { bg { val x = put(base); ui { if (t == turn) lay(x) } }; return }
        bg { val inside = Db.get(a.applicationContext).search(q).filter { !Reader.isImage(it.mime) }.map { it.name + "|" + it.mtime }.toSet(); val x = put(base.filter { it.name.contains(q, true) || (it.name + "|" + it.lastModified() / 1000) in inside }); ui { if (t == turn && q == find.text.toString().trim()) lay(x) } } }
    private fun menu(f: File) = Sheet(a, f.name, Tools.size(f.length())).apply { row("send", "Share") { Docs.share(a, f) }; row("upload", "Upload to Drive", "Into a folder you choose") { Drive.send(a, listOf(Drive.of(a, f))) }; if (Docs.kind(f) == Docs.PDF) { row("print", "Print") { Paperwork.file(a, f) }; row("plus", "Join with other PDFs") { join(listOf(f)) } }
        row("doc", "Rename") { Act.askName(a, "Rename", f.nameWithoutExtension, "Name", "Rename") { t -> val to = File(f.parentFile, t + (if (f.extension.isEmpty()) "" else "." + f.extension)); if (to.name == f.name) null else if (to.exists()) "Another file here has this name" else if (f.renameTo(to)) { bg { Safe.rescan(a.applicationContext, f, to); ui { start() } }; null } else "The name could not be changed" } }
        row("lock", "Hide in Private") { hideFiles(a, listOf(f)) { start() } }
        row("trash", "Delete", "", Ui.bad) { Sheet(a, "Delete this file for good?", f.name).apply { buttons("Delete for good", true) { bg { val k = Safe.eraseFiles(a.applicationContext, listOf(f)); ui { a.toast(if (k == 1) "Deleted" else "It could not be deleted"); start() } }; true } }.show() } }.show()
    private fun join(first: List<File>) = a.open("Join PDFs", JoinPage(a, all.filter { Docs.kind(it) == Docs.PDF }, first))
}

class JoinPage(private val a: Host, private val all: List<File>, first: List<File>) : Screen {
    override val title = "Join PDFs"; private val box = vbox(a); private val sc = scroll(a, box); override val view: View = sc; private val l = ArrayList(first)
    override fun start() { val y = sc.scrollY; box.removeAllViews(); fun small(i: String, s: String, f: () -> Unit) = FrameLayout(a).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(a, 38), Ui.dp(a, 44)); contentDescription = s; addView(IconView(a, i, Ui.accent, 18), FrameLayout.LayoutParams(Ui.dp(a, 18), Ui.dp(a, 18), Gravity.CENTER)); setOnClickListener { f(); start() } }
        if (l.isNotEmpty()) box.addView(Ui.card(a).apply { addView(Ui.title(a, "In this order")); l.toList().forEachIndexed { i, f -> addView(hbox(a).apply { addView(Ui.label(a, "${i + 1}.  ${f.nameWithoutExtension}", 14.5f, Ui.text).apply { maxLines = 2 }, LinearLayout.LayoutParams(0, -2, 1f)); if (i > 0) addView(small("up", "Earlier") { java.util.Collections.swap(l, i, i - 1) }); addView(small("close", "Take out") { l.removeAt(i) }) }) }
            addView(Ui.button(a, if (l.size < 2) "Choose at least 2" else "Join ${l.size} PDFs") { if (l.size > 1) Act.askName(a, "Name of the new PDF", "Joined ${Docs.stamp()}", "Name", "Join") { t -> val x = l.toList(); val app = a.applicationContext; busy(a, "Joining", { _ -> Docs.make(app, t) { o -> Pdf.merge(x.map { it to null }, o) } }) { FileActivity.open(a, it); a.pop() }; null } }.apply { alpha = if (l.size < 2) 0.5f else 1f; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(a, 12) } }) })
        box.addView(Ui.label(a, "Touch to add", 13f, Ui.muted, true).apply { setPadding(Ui.dp(a, 6), 0, 0, Ui.dp(a, 8)) }); box.addView(Ui.card(a).apply { for (f in all.filter { it !in l }.take(200)) addView(linkRow(a, "print", f.nameWithoutExtension, Tools.size(f.length())) { l += f; start() }) }); sc.post { sc.scrollTo(0, y) } }
}
