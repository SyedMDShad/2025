package com.shad.photosearch

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * The bin for whole folders and for files that are no pictures, because Android's own bin takes only pictures and videos.
 * It lies on the same storage as the files, hidden (".Gallery Bin"), so putting something in is a rename and never half a file. Every entry is one folder:
 * info.json says where it came from, "f" holds the files with their folders. After 30 days an entry goes for good, like in Android's bin.
 */
object FolderBin {
    const val DIR = ".Gallery Bin"; const val DAYS = 30; private const val DAY = 86_400_000L
    /** goes up whenever files left or came back, so that open pages count again */
    @Volatile var turn = 0
    @Volatile var count = 0; private set

    class Kept(val dir: File, val name: String, val from: String, val time: Long, val folder: Boolean, val files: List<File>, val dirs: List<String>) { val size = files.sumOf { it.length() }
        val days get() = if (time <= 0) DAYS else ((time + DAYS * DAY - System.currentTimeMillis() + DAY - 1) / DAY).toInt().coerceIn(0, DAYS) }
    /** what happened to one folder: [left] are the files that are still in it, [whole] = the folder is not on the phone any more */
    class Gone(val name: String, val moved: Int, val size: Long, val left: List<File>, val whole: Boolean, val why: String, val kept: File?)

    /** the storage a file lies on: the phone itself or a memory card */
    fun root(f: File): File { val s = Safe.storage; if (f == s || f.path.startsWith(s.path + "/")) return s; val p = f.path.split('/'); return if (p.size > 2 && p[1] == "storage") File("/storage/" + p[2]) else s }
    private fun box(root: File, name: String, from: File, folder: Boolean, dirs: List<String>): File { val bin = File(root, DIR); if (!bin.isDirectory && !bin.mkdirs() && !bin.isDirectory) error("The bin could not be made"); File(bin, ".nomedia").let { if (!it.exists()) it.createNewFile() }
        val now = System.currentTimeMillis(); var k = 0; var d: File; do { d = File(bin, "$now-${k++}") } while (d.exists()); if (!File(d, "f").mkdirs()) error("The bin could not be made")
        FileOutputStream(File(d, "info.json")).use { it.write(JSONObject().put("name", name).put("from", from.path).put("time", now).put("folder", folder).put("dirs", JSONArray(dirs)).toString().toByteArray()); it.fd.sync() }; return d }
    /** an entry that got no file goes again; one with a file never does */
    private fun dropEmpty(d: File) { if (d.walkTopDown().none { it.isFile && it.name != "info.json" }) d.deleteRecursively() }
    private val TRASHED = Regex("""\.trashed-\d+-(.+)""")

    /**
     * Takes a folder that was sent out of the phone. Only the files in [ok] go, each only when [same] still says that it is what was sent; anything else in the folder stays, and then the folder stays too.
     * When nothing else is left the folder itself goes with its empty folders. Marks without content (.nomedia) and pictures that lie in Android's bin already go along with it.
     */
    fun putFolder(c: Context, top: File, ok: List<File>, same: (File) -> Boolean, step: () -> Unit = {}): Gone { val from = top.parentFile ?: error("no folder"); val root = root(top); if (top == root || top.path == Safe.storage.path) return putFiles(c, ok, same, step).let { Gone(top.name, it.sumOf { x -> x.moved }, it.sumOf { x -> x.size }, ok.filter { f -> f.isFile }, false, it.firstOrNull { x -> x.why.isNotEmpty() }?.why ?: "", null) }
        fun rel(f: File) = f.path.removePrefix(from.path).trim('/')
        val box = box(root, top.name, from, true, top.walkTopDown().filter { it.isDirectory }.map { rel(it) }.toList()); val into = File(box, "f"); val was = ArrayList<File>(); var size = 0L; var why = ""
        fun go(f: File, name: String = f.name) { val z = f.length(); try { Safe.shift(f, File(into, rel(f.parentFile!!)), name); was += f; size += z } catch (e: Exception) { Log.w("Gallery", "bin", e); if (why.isEmpty()) why = e.message ?: "" } }
        for (f in ok) { if (f.path.startsWith(top.path + "/") && same(f)) go(f); step() }
        val moved = was.size
        fun rest() = top.walkTopDown().filter { !it.isDirectory }.toList()
        val more = rest(); fun mark(f: File) = f.name == ".nomedia" && f.length() == 0L || TRASHED.matches(f.name)
        if (more.all { mark(it) }) for (f in more) go(f, TRASHED.matchEntire(f.name)?.groupValues?.get(1) ?: f.name)
        val left = rest()
        // File.delete takes only an empty folder, so a file that came in this very moment is safe
        if (left.isEmpty()) top.walkBottomUp().filter { it.isDirectory }.toList().forEach { it.delete() }
        else for (d in was.mapNotNull { it.parentFile }.distinct().sortedByDescending { it.path.length }) { var x: File? = d; while (x != null && x != top && x.path.startsWith(top.path + "/") && x.delete()) x = x.parentFile }
        val whole = !top.exists(); if (was.isEmpty() && !whole) dropEmpty(box); turn++; Safe.rescan(c, *was.toTypedArray(), top); all(c)
        return Gone(top.name, moved, size, left, whole, why, box.takeIf { it.isDirectory }) }

    /** single files; those of one folder become one entry */
    fun putFiles(c: Context, l: List<File>, same: (File) -> Boolean, step: () -> Unit = {}): List<Gone> { val out = l.groupBy { it.parentFile!! }.map { (d, fs) -> val name = if (fs.size == 1) fs[0].name else "${n(fs.size, "file")} from ${if (d == Safe.storage) "Phone" else d.name}"; val box = box(root(d), name, d, false, emptyList()); val was = ArrayList<File>(); var size = 0L; var why = ""
            for (f in fs) { val z = f.length(); if (same(f)) try { Safe.shift(f, File(box, "f"), f.name); was += f; size += z } catch (e: Exception) { Log.w("Gallery", "bin", e); if (why.isEmpty()) why = e.message ?: "" }; step() }
            dropEmpty(box); Safe.rescan(c, *was.toTypedArray()); Gone(name, was.size, size, fs.filter { it.exists() }, false, why, box.takeIf { it.isDirectory }) }; turn++; all(c); return out }

    private fun roots(c: Context) = (listOf(Safe.storage) + c.getExternalFilesDirs(null).filterNotNull().map { File(it.path.substringBefore("/Android/")) }).distinctBy { it.path }
    fun read(d: File): Kept? { val f = File(d, "f"); if (!f.isDirectory) return null; val j = try { JSONObject(File(d, "info.json").readText()) } catch (_: Exception) { JSONObject() }; val files = f.walkTopDown().filter { it.isFile }.toList(); val dirs = j.optJSONArray("dirs")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(); if (files.isEmpty() && dirs.isEmpty()) return null
        return Kept(d, j.optString("name").ifEmpty { f.list()?.firstOrNull() ?: "Files" }, j.optString("from"), j.optLong("time"), j.optBoolean("folder"), files, dirs) }
    fun all(c: Context): List<Kept> = roots(c).flatMap { r -> File(r, DIR).listFiles()?.filter { it.isDirectory }?.mapNotNull { read(it) } ?: emptyList() }.sortedByDescending { it.time }.also { count = it.size }

    /** Everything back to where it was, with its folders. A name that is taken in the meantime gets a number. What cannot go back stays in the bin. Returns how many came back and how many did not. */
    fun restore(c: Context, k: Kept, step: () -> Unit = {}): Pair<Int, Int> { val into = File(k.dir, "f"); val old = File(k.from); val base = if (k.from.startsWith(root(k.dir).path) && "/." !in k.from) old else File(Safe.storage, "Download"); val made = ArrayList<File>(); var bad = 0
        for (d in k.dirs) if (".." !in d.split('/')) File(base, d).mkdirs()
        for (f in k.files) { val r = f.parentFile!!.path.removePrefix(into.path).trim('/'); try { made += Safe.shift(f, if (r.isEmpty()) base else File(base, r), f.name) } catch (e: Exception) { Log.w("Gallery", "bin back", e); bad++ }; step() }
        if (into.walkTopDown().none { it.isFile }) k.dir.deleteRecursively(); turn++; Safe.rescan(c, *made.toTypedArray()); all(c); return made.size to bad }
    /** for good; only after the owner said yes, or when the 30 days are over */
    fun erase(c: Context, k: Kept): Boolean { if (k.dir.parentFile?.name != DIR) return false; k.dir.deleteRecursively(); all(c); return !k.dir.exists() }
    fun purge(c: Context, now: Long = System.currentTimeMillis()) { for (k in all(c)) if (k.time > 0 && now - k.time > DAYS * DAY) erase(c, k) }
}
