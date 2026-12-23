package com.shad.photosearch

import android.content.Context
import android.provider.MediaStore
import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/** Finds what fills the phone. It only looks; nothing goes away without the owner. */
object Clean {
    class Found(/** each set holds the same picture; the first one stays */ val same: List<List<Media>>, val videos: List<Media>, val shots: List<Media>, val apks: List<File>, val files: List<File>) { val copies get() = same.sumOf { it.size - 1 }; val copySize get() = same.sumOf { s -> s.drop(1).sumOf { it.size } } }
    @Volatile var last: Found? = null; private set
    @Volatile private var at = -1

    /** the start, the end and six places in between; small files completely */
    private fun mark(m: Media): String? = try { RandomAccessFile(File(m.path), "r").use { f -> val size = f.length(); val md = MessageDigest.getInstance("SHA-1"); val b = ByteArray(1 shl 16)
        if (size <= 8L * b.size) while (true) { val n = f.read(b); if (n < 0) break; md.update(b, 0, n) } else for (i in 0..7) { f.seek((size - b.size) * i / 7); f.readFully(b); md.update(b) }
        md.digest().joinToString("") { "%02x".format(it) } } } catch (_: Exception) { null }

    fun find(c: Context, step: (Int, Int) -> Unit): Found { val v = Lib.version; last?.let { if (at == v) return it }; val all = Lib.open()
        val by = all.filter { it.size > 20_000 && it.path.isNotEmpty() }.groupBy { it.size to it.video }.values.filter { it.size > 1 }; val n = by.sumOf { it.size }; var k = 0; val same = ArrayList<List<Media>>()
        for (g in by) { val h = HashMap<String, ArrayList<Media>>(); for (m in g) { mark(m)?.let { h.getOrPut(it) { ArrayList() } += m }; if (++k % 25 == 0) step(k, n) }; for (x in h.values) if (x.size > 1) same += x.sortedWith(compareByDescending<Media> { it.favorite }.thenBy { it.modified }) }
        val month = System.currentTimeMillis() - 30L * 86_400_000
        val apks = ArrayList<File>(); val big = ArrayList<File>()
        try { c.contentResolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), arrayOf("_data", "media_type", "_size"), "(media_type NOT IN (1,2,3) AND _size > 52428800) OR _data LIKE '%.apk'", null, null)?.use { q -> while (q.moveToNext()) { val f = File(q.getString(0) ?: continue); if (!f.isFile || f.path.contains("/.")) continue; if (f.name.endsWith(".apk", true)) apks += f else if (q.getInt(1) !in 1..3) big += f } } } catch (_: Exception) { }
        return Found(same.sortedByDescending { it[0].size * (it.size - 1) }, all.filter { it.video && it.size > 100L shl 20 }.sortedByDescending { it.size }, all.filter { Lib.shot(it) && it.taken < month }, apks.sortedByDescending { it.length() }, big.sortedByDescending { it.length() }).also { last = it; at = v } }
    fun forget() { at = -1 }
}

class CleanPage(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); override val title = "Clean up"; override val tag = "clean"; private var turn = 0; private var on = false
    private val ear: () -> Unit = { if (on) look() }
    override fun start() { on = true; Lib.listen(ear); look() }
    override fun stop() { on = false; Lib.unlisten(ear) }
    override fun head(box: LinearLayout) { box.addView(IconBtn(a, "restore", "Look again") { Clean.forget(); Lib.load(a, true) }) }
    private fun look() { val t = ++turn; val app = a.applicationContext
        if (!Safe.allowed()) { box.removeAllViews(); box.addView(Ui.card(a).apply { addView(Ui.title(a, "Allow all files access")); addView(Ui.label(a, "Needed to compare files and to delete here.", 13.5f, Ui.muted).apply { setPadding(0, 0, 0, Ui.dp(a, 12)) }); addView(Ui.button(a, "Allow") { Act.ready(a) {} }) }); return }
        val say = Ui.label(a, "Looking through your phone…", 14f, Ui.muted); if (Clean.last == null || box.childCount == 0) { box.removeAllViews(); box.addView(Ui.card(a).apply { addView(say); addView(Skeleton(a, 5)) }) }
        bg { val f = Clean.find(app) { i, n -> ui { say.text = "Comparing $i of $n" } }; ui { if (t == turn) draw(f) } } }
    private fun draw(f: Clean.Found) { box.removeAllViews()
        fun row(icon: String, name: String, count: Int, size: Long, act: () -> Unit) = linkRow(a, icon, name, if (count == 0) "Nothing found" else "${n(count, "file")}  ·  ${Tools.size(size)}") { if (count > 0) act() }.apply { if (count == 0) alpha = 0.5f }
        box.addView(Ui.card(a).apply { val p = Ui.dp(a, 16); setPadding(p, Ui.dp(a, 6), p, Ui.dp(a, 6))
            addView(row("clone", "Duplicate copies", f.copies, f.copySize) { a.open("Duplicates", SetPage(a, "Duplicates", f.same, true)) })
            addView(row("video", "Big videos", f.videos.size, f.videos.sumOf { it.size }) { a.open("Big videos", SetPage(a, "Big videos", listOf(f.videos), false)) })
            addView(row("phone", "Old screenshots", f.shots.size, f.shots.sumOf { it.size }) { a.open("Old screenshots", SetPage(a, "Old screenshots", listOf(f.shots), false)) })
            addView(row("app", "APK files", f.apks.size, f.apks.sumOf { it.length() }) { a.open("APK files", FilePage(a, "APK files", f.apks)) })
            addView(row("doc", "Big files", f.files.size, f.files.sumOf { it.length() }) { a.open("Big files", FilePage(a, "Big files", f.files)) })
            addView(row("trash", "Bin", Lib.bin.size, Lib.bin.sumOf { it.size }) { a.open("Bin", BinPage(a)) }) })
        box.addView(Ui.label(a, "Deleted pictures go to the bin first. The space is free after the bin is emptied.", 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(Ui.dp(a, 6), 0, Ui.dp(a, 6), 0) }) }
}

/** Pictures the clean-up found. In sets of the same picture the first one is marked as the one that stays. */
class SetPage(a: MainActivity, name: String, private val sets: List<List<Media>>, private val same: Boolean) : GridPage(a, name, false) {
    override val ordered = false; private var seen = -1; private var l: List<Media> = emptyList(); private var stays: Set<Long> = emptySet(); private var copies: List<Media> = emptyList(); private var first = true
    init { grid.label = { m -> if (m.id in stays) "Keep" else Lib.size(listOf(m)) } }
    override fun list(): List<Media> { if (seen != Lib.version) { seen = Lib.version; val by = Lib.open().associateBy { it.id }; val now = sets.map { s -> s.mapNotNull { by[it.id] } }.filter { it.size > if (same) 1 else 0 }; if (same) { stays = now.map { it[0].id }.toSet(); copies = now.flatMap { it.drop(1) } }; l = now.flatten() }; return l }
    override fun start() { super.start(); if (first && same && l.isNotEmpty()) { first = false; grid.preset(copies) } }
    override fun todos() = listOf(Todo("send", "Share") { Act.share(a, it) }, Todo("trash", "Delete") { x -> val c = x.map { it.id }.toSet()
        // one of each always stays, also when every copy was chosen
        val keep = if (!same) emptySet() else sets.filter { s -> s.filter { m -> l.any { it.id == m.id } }.let { r -> r.isNotEmpty() && r.all { it.id in c } } }.mapNotNull { s -> s.firstOrNull { m -> m.id in stays }?.id }.toSet()
        val go = x.filter { it.id !in keep }; if (keep.isNotEmpty()) a.toast("One copy of each picture is kept"); if (go.isNotEmpty()) Act.trash(a, go) { grid.choose(false) } })
    override fun more(box: LinearLayout) { if (same) box.addView(IconBtn(a, "clone", "Choose all copies") { grid.preset(copies) }); box.addView(IconBtn(a, "check", "Choose") { grid.choose(true) }) }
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
