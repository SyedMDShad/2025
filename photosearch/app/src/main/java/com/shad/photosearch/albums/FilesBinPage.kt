package com.shad.photosearch

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** Whole folders and other files in the bin. The round mark chooses; the chosen ones come back or go for good. A touch on the row is for that one alone. */
class FilesBinPage(private val a: MainActivity) : Screen {
    override val title = "Folders and files"; private val box = vbox(a); private val chosen = LinkedHashSet<String>(); private var l: List<FolderBin.Kept> = emptyList()
    private val bar = LinearLayout(a).apply { val m = Ui.dp(a, 16); setPadding(m, Ui.dp(a, 8), m, Ui.dp(a, 10)); visibility = View.GONE
        addView(Ui.button(a, "Bring back", false) { val x = picked(); back(a, x) { start() } }.apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(a, 10) } }); addView(Ui.button(a, "Delete for good") { erase(a, picked()) { start() } }.apply { background = Ui.badBg(a); setTextColor(android.graphics.Color.WHITE); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }) }
    override val view: View = vbox(a).apply { addView(scroll(a, box), LinearLayout.LayoutParams(-1, 0, 1f)); addView(bar, LinearLayout.LayoutParams(-1, -2)) }
    private fun picked() = l.filter { it.dir.path in chosen }
    override fun start() { (bar.layoutParams as LinearLayout.LayoutParams).bottomMargin = a.bottomInset; bg { val x = FolderBin.all(a.applicationContext); ui { l = x; chosen.retainAll(x.map { it.dir.path }.toSet()); draw() } } }
    override fun head(box: LinearLayout) { if (l.isEmpty()) return; box.addView(NamedBtn(a, "select", "All", about = "Choose all") { if (chosen.size == l.size) chosen.clear() else chosen += l.map { it.dir.path }; draw() }); box.addView(NamedBtn(a, "trash", "Empty", Ui.bad) { erase(a, l) { start() } }) }
    private fun draw() { bar.visibility = if (chosen.isEmpty()) View.GONE else View.VISIBLE; if (a.page === this) a.headline(title, if (l.isEmpty()) "" else if (chosen.isEmpty()) "${l.size} in the bin, ${fmtBytes(l.sumOf { it.size }.toDouble())}" else "${chosen.size} chosen, ${fmtBytes(picked().sumOf { it.size }.toDouble())}")
        box.removeAllViews(); box.addView(Ui.card(a).apply { if (l.isEmpty()) addView(Ui.label(a, "Nothing here", 14.5f, Ui.muted)); for (k in l) addView(row(k)) }) }
    private fun row(k: FolderBin.Kept): View = hbox(a).apply { val on = k.dir.path in chosen; isSelected = on
        addView(linkRow(a, if (k.folder) "folder" else "doc", k.name, "${n(k.files.size, "file")}  ·  ${fmtBytes(k.size.toDouble())}  ·  ${n(k.days, "day")} left") { touch(k) }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(FrameLayout(a).apply { val d = Ui.dp(a, 26); addView(FrameLayout(a).apply { background = if (on) Ui.fillBg(a, 99) else Ui.roundBg(a, 0, 99, Ui.muted); if (on) addView(IconView(a, "check", Ui.onFill, 15), FrameLayout.LayoutParams(Ui.dp(a, 15), Ui.dp(a, 15), Gravity.CENTER)) }, FrameLayout.LayoutParams(d, d, Gravity.CENTER_VERTICAL or Gravity.END))
            contentDescription = (if (on) "Chosen: " else "Choose ") + k.name; isFocusable = true; setOnClickListener { if (!chosen.remove(k.dir.path)) chosen += k.dir.path; draw() } }, LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 56))) }
    private fun touch(k: FolderBin.Kept) = Sheet(a, k.name, "It was in ${k.from.removePrefix(Safe.storage.path).trim('/').ifEmpty { "Phone" }}.").apply {
        row("restore", "Bring back", "Every file goes to its old place") { back(a, listOf(k)) { start() } }
        row("trash", "Delete for good", "This cannot be undone", Ui.bad) { erase(a, listOf(k)) { start() } } }.show()
    companion object {
        fun back(a: Activity, l: List<FolderBin.Kept>, more: List<Media> = emptyList(), then: () -> Unit) = Act.ready(a) { val app = a.applicationContext; var bad = 0; Act.job(a, "Bringing back", l.sumOf { it.files.size } + more.size, "back in their place", { step -> var i = 0; var done = 0
            for (k in l) { val (x, y) = FolderBin.restore(app, k) { step(++i) }; done += x; bad += y }; val r = if (more.isEmpty()) null else Safe.restore(app, more) { step(++i) }; Safe.Result(done + (r?.done ?: 0), r?.failed ?: emptyList(), if (bad > 0) "${n(bad, "file")} could not go back and stay in the bin." else r?.why ?: "") }) { then() } }
        /** For good, after the question with the count. Only what was counted there goes, [pics] are the pictures of Android's own bin. */
        fun erase(a: Activity, l: List<FolderBin.Kept>, pics: List<Media> = emptyList(), then: () -> Unit) { if (l.isEmpty() && pics.isEmpty()) return; val files = l.sumOf { it.files.size } + pics.size; val size = l.sumOf { it.size } + pics.sumOf { it.size }
            val what = if (l.size == 1 && pics.isEmpty()) l[0].name else n(files, "file")
            Act.ready(a) { askDelete(a, "Delete $what for good?", "${n(files, "file")}, ${fmtBytes(size.toDouble())}. This cannot be undone.", "Delete for good") { val app = a.applicationContext
                Act.job(a, "Deleting", l.size + pics.size, "deleted", { step -> var i = 0; val stay = l.count { k -> !FolderBin.erase(app, k).also { step(++i) } }; val r = if (pics.isEmpty()) null else Safe.erase(app, pics) { step(++i) }; Safe.Result(l.size - stay + (r?.done ?: 0), r?.failed ?: emptyList(), if (stay > 0) "$stay could not be deleted and stay in the bin." else r?.why ?: "") }) { then() } } } } } }
