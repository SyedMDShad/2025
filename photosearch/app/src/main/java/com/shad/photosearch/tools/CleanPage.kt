package com.shad.photosearch

import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File

class CleanPage(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); override val title = "Clean up"; override val tag = "clean"; private var turn = 0; private var on = false
    private val ear: () -> Unit = { if (on) look() }
    override fun start() { on = true; Lib.listen(ear); look() }
    override fun stop() { on = false; Lib.unlisten(ear); PageClock.stop(beat) }
    private var line: android.widget.TextView? = null; private val beat: Runnable = object : Runnable { override fun run() { words(); if (on && Alike.busy) PageClock.next(this, 500) } }
    private fun sets() = Alike.last?.let { val here = Lib.open().associateBy { it.id }; it.map { s -> s.mapNotNull { m -> here[m.id] } }.filter { s -> s.size > 1 } }
    private fun words() { val s = sets(); line?.text = if (Alike.busy) Alike.say + ". Touch to stop" else if (s == null) "Touch to look. The first time takes a while" else if (s.isEmpty()) "Nothing found" else "${n(s.sumOf { it.size - 1 }, "file")}  ·  ${Tools.size(s.sumOf { x -> x.drop(1).sumOf { it.size } })}" }
    /** one picture in two qualities */
    private fun alike(): View { val act: () -> Unit = { val s = sets(); if (Alike.busy) Alike.cancel() else if (s.isNullOrEmpty()) { Alike.start(a) { if (on) words() }; beat.run() } else a.open("Lower quality copies", SetPage(a, "Lower quality copies", s, true)) }
        val v = Boxy.box(a, "image", "Same picture, lower quality", " ", act = act); line = Boxy.sub(v); words(); if (Alike.busy) { PageClock.stop(beat); PageClock.next(beat, 500) }; return v }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "restore", "Look again") { Clean.forget(); Lib.load(a, true) }) }
    private fun look() { val t = ++turn; val app = a.applicationContext
        if (!Safe.allowed()) { box.removeAllViews(); box.addView(Ui.card(a).apply { addView(Ui.title(a, "Allow all files access")); addView(Ui.label(a, "Needed to compare files and to delete here.", 13.5f, Ui.muted).apply { setPadding(0, 0, 0, Ui.dp(a, 12)) }); addView(Ui.button(a, "Allow") { Act.ready(a) {} }) }); return }
        val say = Ui.label(a, "Looking through your phone…", 14f, Ui.muted); if (Clean.last == null || box.childCount == 0) { box.removeAllViews(); box.addView(Ui.card(a).apply { addView(say); addView(Skeleton(a, 5)) }) } else Clean.soon()?.let { draw(it) }
        bg { val f = Clean.find(app) { i, n -> ui { say.text = "Comparing $i of $n" } }; ui { if (t == turn) draw(f) } } }
    private fun draw(f: Clean.Found) { box.removeAllViews()
        fun row(icon: String, name: String, count: Int, size: Long, act: () -> Unit): View = Boxy.box(a, icon, name, if (count == 0) "Nothing found" else "${n(count, "file")}\n${Tools.size(size)}", if (count == 0) Ui.muted else Boxy.ink(icon)) { if (count > 0) act() }
        fun put(l: List<View>) = box.addView(Boxy.grid(a, l))
        put(listOf(row("clone", "Duplicate copies", f.copies, f.copySize) { a.open("Duplicates", SetPage(a, "Duplicates", f.same, true)) },
            alike(),
            row("video", "Big videos", f.videos.size, f.videos.sumOf { it.size }) { a.open("Big videos", SetPage(a, "Big videos", listOf(f.videos), false)) },
            row("phone", "Old screenshots", f.shots.size, f.shots.sumOf { it.size }) { a.open("Old screenshots", SetPage(a, "Old screenshots", listOf(f.shots), false)) },
            row("app", "APK files", f.apks.size, f.apks.sumOf { it.length() }) { a.open("APK files", FilePage(a, "APK files", f.apks)) },
            row("doc", "Big files", f.files.size, f.files.sumOf { it.length() }) { a.open("Big files", FilePage(a, "Big files", f.files)) },
            row("trash", "Bin", Lib.bin.size, Lib.bin.sumOf { it.size }) { a.open("Bin", BinPage(a)) }))
        box.addView(Ui.label(a, "Deleted pictures go to the bin first. The space is free after the bin is emptied.", 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(Ui.dp(a, 6), 0, Ui.dp(a, 6), 0) }) }
}

/** Pictures the clean-up found. In sets of the same picture the best one stays free and all the others are already chosen. */
class SetPage(a: MainActivity, name: String, private val sets: List<List<Media>>, private val same: Boolean) : GridPage(a, name, false) {
    override val sizes get() = !same; override val ordered = false; private var seen = -1; private var l: List<Media> = emptyList(); private var stays: Set<Long> = emptySet(); private var copies: List<Media> = emptyList(); private var first = true; private var no: Map<Long, Int> = emptyMap(); private var free: List<Long> = emptyList()
    init { grid.label = { m -> (if (m.id in stays) "Best  " else "") + Lib.size(listOf(m)) }; if (same) grid.part = { m -> val i = no[m.id] ?: 0; i.toLong() to "Frees ${Tools.size(free.getOrElse(i) { 0 })}" } }
    override fun list(): List<Media> { if (seen != Lib.version) { seen = Lib.version; val by = Lib.open().associateBy { it.id }; val now = sets.map { s -> s.mapNotNull { by[it.id] } }.filter { it.size > if (same) 1 else 0 }; if (same) { stays = now.map { it[0].id }.toSet(); copies = now.flatMap { it.drop(1) }.filter { !it.favorite }; no = now.withIndex().flatMap { (i, s) -> s.map { it.id to i } }.toMap(); free = now.map { s -> s.drop(1).sumOf { it.size } } }; l = now.flatten() }; return l }
    override fun start() { super.start(); if (first && same && l.isNotEmpty()) { first = false; grid.preset(copies) } }
    override fun todos() = listOf(Todo("send", "Share") { Act.share(a, it) }, Todo("trash", "Delete") { x -> val c = x.map { it.id }.toSet()
        // one of each always stays, also when every copy was chosen
        val keep = if (!same) emptySet() else sets.filter { s -> s.filter { m -> l.any { it.id == m.id } }.let { r -> r.isNotEmpty() && r.all { it.id in c } } }.mapNotNull { s -> s.firstOrNull { m -> m.id in stays }?.id }.toSet()
        val go = x.filter { it.id !in keep }; if (keep.isNotEmpty()) a.toast("One copy of each picture is kept"); if (go.isNotEmpty()) Act.trash(a, go) { grid.choose(false) } })
    override fun more(box: LinearLayout) { if (same) box.addView(NamedBtn(a, "clone", "Copies", about = "Choose all copies but the best") { grid.preset(copies) }); box.addView(NamedBtn(a, "select", "Select") { grid.choose(true) }) }
}

/** Other files, by name. They have no bin, so they go for good, after one question. */
class FilePage(private val a: MainActivity, override val title: String, private var l: List<File>) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); private val chosen = LinkedHashSet<File>()
    override fun start() { l = l.filter { it.isFile }; chosen.retainAll(l.toSet()); box.removeAllViews()
        for (f in l.take(300)) box.addView(hbox(a).apply { background = Ui.cardBg(a); val p = Ui.dp(a, 12); setPadding(p, p, p, p); addView(iconTile(a, if (f.name.endsWith(".apk", true)) "app" else "doc", Ui.accent, 38)); addView(vbox(a).apply { addView(Ui.label(a, f.name, 14f, Ui.text, true).apply { maxLines = 2 }); addView(Ui.label(a, "${Tools.size(f.length())}  ·  ${f.parentFile?.name ?: ""}", 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 4), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f))
            val c = CheckBox(a).apply { isChecked = f in chosen; buttonTintList = android.content.res.ColorStateList.valueOf(Ui.accent); setOnCheckedChangeListener { _, on -> if (on) chosen += f else chosen -= f; say() } }; addView(c); setOnClickListener { c.toggle() } }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 8) }); say() }
    private fun say() = a.headline(title, if (chosen.isEmpty()) n(l.size, "file") else "${chosen.size} chosen, ${Tools.size(chosen.sumOf { it.length() })}")
    override fun head(box: LinearLayout) { box.addView(IconBtn(a, "check", "Choose all") { if (chosen.size == l.size) chosen.clear() else chosen += l; start() }); if (chosen.isNotEmpty()) box.addView(IconBtn(a, "trash", "Delete", Ui.bad) { val x = chosen.toList(); Sheet(a, "Delete ${n(x.size, "file")} for good?", "This cannot be undone.").apply { buttons("Delete for good", true) { val app = a.applicationContext; Safe.worker.execute { val k = Safe.eraseFiles(app, x); Clean.forget(); Lib.load(app, true) { a.toast(if (k == x.size) "${n(k, "file")} deleted" else "$k deleted, ${x.size - k} not"); if (a.page === this@FilePage) start() } }; true } }.show() }) }
}
