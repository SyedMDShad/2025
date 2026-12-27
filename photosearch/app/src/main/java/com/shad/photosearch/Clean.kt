package com.shad.photosearch

import android.content.Context
import android.graphics.Bitmap
import android.provider.MediaStore
import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * The same picture kept twice in different quality: the photo itself and the smaller copy from WhatsApp or Messenger, for example.
 * Only the small pictures that Android keeps are compared, and what was seen is kept, so the next time is quick.
 */
object Alike {
    @Volatile var say = ""; private set
    @Volatile var last: List<List<Media>>? = null; private set
    val busy get() = say.isNotEmpty(); @Volatile private var stop = false
    private class Print(val stamp: Long, val b: LongArray)
    fun cancel() { stop = true }
    private fun stampOf(m: Media) = m.modified * 31 + m.size
    private fun grey(b: Bitmap, w: Int, h: Int): IntArray { val s = Bitmap.createScaledBitmap(b, w, h, true).copy(Bitmap.Config.ARGB_8888, false); val p = IntArray(w * h); s.getPixels(p, 0, w, 0, 0, w, h); for (i in p.indices) p[i] = ((p[i] shr 16 and 255) * 3 + (p[i] shr 8 and 255) * 6 + (p[i] and 255)) / 10; return p }
    /** 256 signs: is a dot lighter than the one at its right? */
    fun bits(g: IntArray): LongArray { val o = LongArray(4); for (y in 0 until 16) for (x in 0 until 16) if (g[y * 17 + x] > g[y * 17 + x + 1] + 1) { val i = y * 16 + x; o[i shr 6] = o[i shr 6] or (1L shl (i and 63)) }; return o }
    fun far(a: LongArray, b: LongArray): Int { var n = 0; for (i in a.indices) n += java.lang.Long.bitCount(a[i] xor b[i]); return n }
    /** really the same picture, not only a shot taken a moment later: no part of it may differ. Both are 48 by 48. */
    fun same(p: IntArray, q: IntArray): Boolean { var all = 0L; for (by in 0 until 8) for (bx in 0 until 8) { var s = 0; for (y in by * 6 until by * 6 + 6) for (x in bx * 6 until bx * 6 + 6) s += kotlin.math.abs(p[y * 48 + x] - q[y * 48 + x]); if (s > 36 * 15) return false; all += s }; return all <= 2304L * 5 }
    /** the best one first: most dots, then most data, then the older one */
    val BEST = compareByDescending<Media> { it.width.toLong() * it.height }.thenByDescending { it.size }.thenBy { it.modified }
    fun maybe(a: Media, b: Media): Boolean { if (a.video != b.video) return false; if (a.bucket == b.bucket && a.width.toLong() * a.height == b.width.toLong() * b.height) return false; if (a.video && kotlin.math.abs(a.duration - b.duration) > 700) return false
        val x = maxOf(a.width, a.height).toFloat() / maxOf(1, minOf(a.width, a.height)); val y = maxOf(b.width, b.height).toFloat() / maxOf(1, minOf(b.width, b.height)); return kotlin.math.abs(x - y) < 0.05f }
    private fun file(c: Context) = File(c.filesDir, "alike.bin")
    private fun load(c: Context): HashMap<Long, Print> { val o = HashMap<Long, Print>(); try { val f = file(c); if (f.isFile) java.io.DataInputStream(f.inputStream().buffered()).use { i -> repeat(i.readInt()) { val k = i.readLong(); val s = i.readLong(); o[k] = Print(s, LongArray(4) { i.readLong() }) } } } catch (_: Exception) { }; return o }
    private fun save(c: Context, m: Map<Long, Print>) { try { val t = File(c.filesDir, "alike.tmp"); java.io.DataOutputStream(t.outputStream().buffered()).use { o -> o.writeInt(m.size); for ((k, v) in m) { o.writeLong(k); o.writeLong(v.stamp); v.b.forEach { o.writeLong(it) } } }; t.renameTo(file(c)) } catch (_: Exception) { } }
    private fun small(c: Context, m: Media, s: Int) = c.contentResolver.loadThumbnail(m.uri, android.util.Size(s, s), null)
    fun start(c: Context, done: () -> Unit) { if (busy) return; stop = false; say = "Starting"; val app = c.applicationContext; Thread { try { last = find(app) } catch (_: Throwable) { }; say = ""; ui { done() } }.apply { priority = Thread.MIN_PRIORITY }.start() }
    private fun find(c: Context): List<List<Media>>? { val all = Lib.open().filter { it.size > 15_000 && it.width > 200 && it.height > 200 && !Lib.shot(it) }; val known = java.util.concurrent.ConcurrentHashMap(load(c)); val left = all.filter { known[it.id]?.stamp != stampOf(it) }; val n = java.util.concurrent.atomic.AtomicInteger()
        val crew = Executors.newFixedThreadPool(3); try { for (m in left) crew.execute { if (stop) return@execute; try { val g = grey(small(c, m, 256), 17, 16); known[m.id] = Print(stampOf(m), if (g.max() - g.min() < 24) LongArray(4) else bits(g)) } catch (_: Throwable) { }; val k = n.incrementAndGet(); if (k % 20 == 0) say = "Looking at ${"%,d".format(java.util.Locale.ENGLISH, k)} of ${"%,d".format(java.util.Locale.ENGLISH, left.size)}" }; crew.shutdown(); crew.awaitTermination(3, java.util.concurrent.TimeUnit.HOURS) } finally { crew.shutdownNow() }
        val ids = all.mapTo(HashSet()) { it.id }; save(c, known.filterKeys { it in ids }); if (stop) return last; say = "Comparing"
        // two prints that differ in at most 12 of 256 signs share at least 4 of 16 pieces in full
        val piece = HashMap<Int, ArrayList<Int>>(); val l = all.sortedWith(BEST); val pr = l.map { known[it.id]?.b?.takeIf { b -> b.sumOf { x -> java.lang.Long.bitCount(x) } in 14..242 } }
        fun keys(b: LongArray) = IntArray(16) { i -> (i shl 16) or ((b[i shr 2] ushr ((i and 3) * 16)) and 0xFFFF).toInt() }
        for ((i, b) in pr.withIndex()) if (b != null) for (k in keys(b)) piece.getOrPut(k) { ArrayList() } += i
        val taken = BooleanArray(l.size); val out = ArrayList<List<Media>>(); val seen = android.util.LruCache<Long, IntArray>(400); fun pic(m: Media): IntArray? = seen.get(m.id) ?: try { grey(small(c, m, 256), 48, 48).also { seen.put(m.id, it) } } catch (_: Throwable) { null }
        for ((i, b) in pr.withIndex()) { if (stop) return last; if (b == null || taken[i]) continue; val near = HashSet<Int>(); for (k in keys(b)) piece[k]?.let { if (it.size < 400) for (j in it) if (j > i && !taken[j]) near += j }; if (near.isEmpty()) continue; val set = arrayListOf(l[i])
            for (j in near.sorted()) { if (far(b, pr[j]!!) > 12 || !maybe(l[i], l[j])) continue; val p = pic(l[i]) ?: break; val q = pic(l[j]) ?: continue; if (same(p, q)) { set += l[j]; taken[j] = true } }; if (set.size > 1) out += set }
        return out.sortedByDescending { s -> s.drop(1).sumOf { it.size } } }
}

/** Finds what fills the phone. It only looks; nothing goes away without the owner. */
object Clean {
    class Found(/** each set holds the same picture; the first one stays */ val same: List<List<Media>>, val videos: List<Media>, val shots: List<Media>, val apks: List<File>, val files: List<File>) { val copies get() = same.sumOf { it.size - 1 }; val copySize get() = same.sumOf { s -> s.drop(1).sumOf { it.size } } }
    @Volatile var last: Found? = null; private set
    @Volatile private var at = -1

    /** the start, the end and six places in between; small files completely */
    private val marks = java.util.concurrent.ConcurrentHashMap<String, String>()
    private fun mark(m: Media): String? { val k = "${m.path}|${m.size}|${m.modified}"; marks[k]?.let { return it }; return read(m)?.also { marks[k] = it } }
    private fun read(m: Media): String? = try { RandomAccessFile(File(m.path), "r").use { f -> val size = f.length(); val md = MessageDigest.getInstance("SHA-1"); val b = ByteArray(1 shl 16)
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
    /** what was found before, without all that is gone since; there at once, while the phone is looked through again */
    fun soon(): Found? { val f = last ?: return null; if (at == Lib.version) return f; val here = Lib.open().associateBy { it.id }; val l = { x: List<Media> -> x.mapNotNull { here[it.id] } }; return Found(f.same.map { l(it) }.filter { it.size > 1 }, l(f.videos), l(f.shots), f.apks.filter { it.isFile }, f.files.filter { it.isFile }) }
}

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
        val v = if (Boxy.on) Boxy.box(a, "image", "Same picture, lower quality", " ", act = act) else linkRow(a, "image", "Same picture, lower quality", " ", act); line = if (Boxy.on) Boxy.sub(v) else ((v as android.view.ViewGroup).getChildAt(1) as android.view.ViewGroup).getChildAt(1) as android.widget.TextView; words(); if (Alike.busy) { PageClock.stop(beat); PageClock.next(beat, 500) }; return v }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "restore", "Look again") { Clean.forget(); Lib.load(a, true) }) }
    private fun look() { val t = ++turn; val app = a.applicationContext
        if (!Safe.allowed()) { box.removeAllViews(); box.addView(Ui.card(a).apply { addView(Ui.title(a, "Allow all files access")); addView(Ui.label(a, "Needed to compare files and to delete here.", 13.5f, Ui.muted).apply { setPadding(0, 0, 0, Ui.dp(a, 12)) }); addView(Ui.button(a, "Allow") { Act.ready(a) {} }) }); return }
        val say = Ui.label(a, "Looking through your phone…", 14f, Ui.muted); if (Clean.last == null || box.childCount == 0) { box.removeAllViews(); box.addView(Ui.card(a).apply { addView(say); addView(Skeleton(a, 5)) }) } else Clean.soon()?.let { draw(it) }
        bg { val f = Clean.find(app) { i, n -> ui { say.text = "Comparing $i of $n" } }; ui { if (t == turn) draw(f) } } }
    private fun draw(f: Clean.Found) { box.removeAllViews()
        fun row(icon: String, name: String, count: Int, size: Long, act: () -> Unit): View = if (Boxy.on) Boxy.box(a, icon, name, if (count == 0) "Nothing found" else "${n(count, "file")}\n${Tools.size(size)}", if (count == 0) Ui.muted else Boxy.ink(icon)) { if (count > 0) act() } else linkRow(a, icon, name, if (count == 0) "Nothing found" else "${n(count, "file")}  ·  ${Tools.size(size)}") { if (count > 0) act() }.apply { if (count == 0) alpha = 0.5f }
        fun put(l: List<View>) = if (Boxy.on) box.addView(Boxy.grid(a, l)) else box.addView(Ui.card(a).apply { val p = Ui.dp(a, 16); setPadding(p, Ui.dp(a, 6), p, Ui.dp(a, 6)); for (v in l) addView(v) })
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
