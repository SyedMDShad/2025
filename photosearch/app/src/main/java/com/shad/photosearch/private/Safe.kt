package com.shad.photosearch

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.CRC32

/**
 * Everything that touches the user's own files is in this one file. The rules:
 * - Delete sends to Android's bin, where a file stays 30 days, also when this app is removed.
 * - A move is a rename in place, so there is never a moment with half a file. Only between two storages is it a copy, and the
 *   original goes only after the copy was read back and is the same.
 * - No file is ever written over: a name that is taken gets a number.
 * - Nothing is deleted for good without a question before it, and every result is checked on the disk, never assumed.
 * - One job at a time, in order.
 */
object Safe {
    private const val TAG = "SyedGallery"
    val worker = Executors.newSingleThreadExecutor()
    val storage: File get() = Environment.getExternalStorageDirectory()
    /** only for the build's own tests */
    @Volatile internal var sure = false
    fun allowed() = sure || Environment.isExternalStorageManager()

    class Result(val done: Int, val failed: List<Media>, val why: String = "")
    /** one job over many files; [each] says whether the file really is where it should be */
    private fun run(list: List<Media>, step: (Int) -> Unit, each: (Media) -> Boolean): Result {
        var ok = 0; val bad = ArrayList<Media>(); var why = ""
        for ((i, m) in list.withIndex()) {
            try { if (each(m)) ok++ else bad += m } catch (e: Exception) { Log.w(TAG, "file job", e); bad += m; if (why.isEmpty()) why = e.message ?: "" }
            step(i + 1)
        }
        return Result(ok, bad, why)
    }

    // ───────────── Android's bin ─────────────

    private val withTrash = Bundle().apply { putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE) }
    /** 1 in the bin, 0 not in the bin, -1 not known to Android any more */
    private fun trashed(c: Context, u: Uri): Int = c.contentResolver.query(u, arrayOf(MediaStore.MediaColumns.IS_TRASHED), withTrash, null)?.use { if (it.moveToFirst()) it.getInt(0) else -1 } ?: -1
    private fun flag(c: Context, u: Uri, key: String, on: Boolean) = c.contentResolver.update(u, ContentValues().apply { put(key, if (on) 1 else 0) }, withTrash)
    fun trash(c: Context, l: List<Media>, step: (Int) -> Unit) = run(l, step) { m -> flag(c, m.uri, MediaStore.MediaColumns.IS_TRASHED, true); trashed(c, m.uri) == 1 }
    fun restore(c: Context, l: List<Media>, step: (Int) -> Unit) = run(l, step) { m -> flag(c, m.uri, MediaStore.MediaColumns.IS_TRASHED, false); trashed(c, m.uri) == 0 }
    /** Only for files that are in the bin already, and only after the user said yes. */
    fun erase(c: Context, l: List<Media>, step: (Int) -> Unit) = run(l, step) { m ->
        if (trashed(c, m.uri) != 1) error("This file is not in the bin")
        c.contentResolver.delete(m.uri, withTrash); trashed(c, m.uri) == -1 }
    /** Files that are no pictures (installers and the like) have no bin; only after the user said yes. Returns how many are gone. */
    fun eraseFiles(c: Context, l: List<File>): Int { val gone = l.filter { f -> f.isFile && try { f.delete() && !f.exists() } catch (_: Exception) { false } }; rescan(c, *gone.toTypedArray()); return gone.size }
    fun favorite(c: Context, l: List<Media>, on: Boolean, step: (Int) -> Unit = {}) = run(l, step) { m -> flag(c, m.uri, MediaStore.MediaColumns.IS_FAVORITE, on)
        val now = c.contentResolver.query(m.uri, arrayOf(MediaStore.MediaColumns.IS_FAVORITE), null, null, null)?.use { if (it.moveToFirst()) it.getInt(0) else -1 }; if (now == (if (on) 1 else 0)) { m.favorite = on; true } else false }

    // ───────────── names and places ─────────────

    private fun split(n: String): Pair<String, String> { val i = n.lastIndexOf('.'); return if (i > 0) n.substring(0, i) to n.substring(i) else n to "" }
    /** a name in [dir] that no file has */
    fun free(dir: File, name: String): File { var f = File(dir, name); if (!f.exists()) return f; val (a, b) = split(name); var n = 1; while (true) { f = File(dir, "$a ($n)$b"); if (!f.exists()) return f; n++ } }
    fun cleanName(s: String) = s.trim().replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "").trim('.', ' ').take(100)
    private fun folder(d: File): File { if (!d.isDirectory && !d.mkdirs() && !d.isDirectory) error("The folder could not be made"); return d }
    /** Android looks at these paths again; waits a little for it */
    fun rescan(c: Context, vararg f: File) { if (f.isEmpty()) return; val left = CountDownLatch(f.size); MediaScannerConnection.scanFile(c.applicationContext, f.map { it.path }.toTypedArray(), null) { _, _ -> left.countDown() }; left.await(minOf(20L, 3L + f.size), TimeUnit.SECONDS) }
    fun uriOf(c: Context, f: File, video: Boolean): Uri? { val base = if (video) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL) else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        return c.contentResolver.query(base, arrayOf("_id"), "_data=?", arrayOf(f.path), null)?.use { if (it.moveToFirst()) ContentUris.withAppendedId(base, it.getLong(0)) else null } }

    // ───────────── move and copy ─────────────

    private fun sum(f: File): Long { val crc = CRC32(); val b = ByteArray(1 shl 18); FileInputStream(f).use { i -> while (true) { val n = i.read(b); if (n < 0) break; crc.update(b, 0, n) } }; return crc.value }
    /** Writes a full copy under a temporary name, reads it back, and only then gives it its real name. */
    private fun copyFile(src: File, dir: File, name: String): File {
        folder(dir); val size = src.length(); if (dir.usableSpace < size + (50L shl 20)) error("Not enough free space")
        val tmp = File(dir, ".syed-${System.nanoTime()}.part"); val crc = CRC32()
        try {
            FileInputStream(src).use { i -> FileOutputStream(tmp).use { o -> val b = ByteArray(1 shl 18); while (true) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); crc.update(b, 0, n) }; o.flush(); o.fd.sync() } }
            if (tmp.length() != size || src.length() != size || sum(tmp) != crc.value) error("The copy was not the same, so it was thrown away")
            tmp.setLastModified(src.lastModified())
            val to = free(dir, name); if (!tmp.renameTo(to) || to.length() != size) error("The copy could not get its name")
            return to
        } finally { if (tmp.exists()) tmp.delete() }
    }
    /** Takes a file to another folder. Returns where it is now; on any doubt it throws and the original is still in its place. */
    private fun moveFile(src: File, dir: File, name: String = src.name): File {
        if (!src.isFile) error("The file is not there any more"); folder(dir); val size = src.length(); val to = free(dir, name)
        if (src.renameTo(to)) { if (to.isFile && to.length() == size) return to; error("The phone did not finish the move") }
        if (!src.isFile || src.length() != size) error("The phone did not finish the move")
        val copy = copyFile(src, dir, name)
        if (!src.delete()) { copy.delete(); error("The original could not be moved") }   // both were there: the new copy goes, the original stays
        return copy
    }

    /** for [FolderBin]: one file to another folder, checked; on any doubt it throws and the file is still in its place */
    internal fun shift(src: File, dir: File, name: String) = moveFile(src, dir, name)

    fun move(c: Context, l: List<Media>, dir: File, step: (Int) -> Unit): Result { val touched = ArrayList<File>(); val hearts = ArrayList<Pair<File, Boolean>>()
        val r = run(l, step) { m -> val src = File(m.path); if (src.parentFile == dir) return@run true; val to = moveFile(src, dir); touched += src; touched += to; if (m.favorite) hearts += to to m.video; true }
        rescan(c, *touched.toTypedArray()); for ((f, v) in hearts) try { uriOf(c, f, v)?.let { flag(c, it, MediaStore.MediaColumns.IS_FAVORITE, true) } } catch (_: Exception) { }
        return r }
    fun copy(c: Context, l: List<Media>, dir: File, step: (Int) -> Unit): Result { val made = ArrayList<File>(); val r = run(l, step) { m -> made += copyFile(File(m.path), dir, m.name); true }; rescan(c, *made.toTypedArray()); return r }
    fun rename(c: Context, m: Media, name: String): String? { val n = cleanName(name); if (n.isEmpty()) return "Write a name"; val src = File(m.path); val to = File(src.parentFile, n + split(src.name).second)
        if (to.name == src.name) return null; if (to.exists()) return "Another file here has this name"; if (!src.renameTo(to) || !to.isFile) return "The name could not be changed"
        rescan(c, src, to); if (m.favorite) try { uriOf(c, to, m.video)?.let { flag(c, it, MediaStore.MediaColumns.IS_FAVORITE, true) } } catch (_: Exception) { }; return null }

    // ───────────── private pictures ─────────────

    /** On the shared storage on purpose: it stays when the app is removed, and is found again when the app comes back. */
    val privateDir get() = File(storage, ".SYED Gallery Private")
    private val binDir get() = File(privateDir, ".bin")
    private val book get() = File(privateDir, "private.json")
    fun privateExists() = privateDir.isDirectory
    /** file (its path inside the private folder) → where it came from and when it was taken. Only a help: the files themselves are the truth. */
    private fun readBook(): JSONObject { for (f in listOf(book, File(privateDir, "private-copy.json"))) try { if (f.isFile) return JSONObject(f.readText()) } catch (_: Exception) { }; return JSONObject() }
    private fun writeBook(o: JSONObject) { val s = o.toString(); val tmp = File(privateDir, "private.tmp"); FileOutputStream(tmp).use { it.write(s.toByteArray()); it.fd.sync() }; if (tmp.length() > 0) tmp.renameTo(book); try { File(privateDir, "private-copy.json").writeText(s) } catch (_: Exception) { } }
    /** the files are the truth: a book that cannot be written never makes a finished move look like a failed one */
    private fun noteBook(o: JSONObject) { try { writeBook(o) } catch (e: Exception) { Log.w(TAG, "book", e) } }
    private fun prepare() { folder(privateDir); val no = File(privateDir, ".nomedia"); if (!no.exists()) no.createNewFile(); if (!no.exists()) error("The private folder could not be made ready") }
    private fun key(f: File) = f.path.removePrefix(privateDir.path + "/")

    fun hide(c: Context, l: List<Media>, album: String, step: (Int) -> Unit): Result { prepare(); val touched = ArrayList<File>(); val o = readBook()
        val r = run(l, step) { m -> val src = File(m.path); val to = moveFile(src, File(privateDir, album))
            o.put(key(to), JSONObject().put("from", src.parent).put("name", src.name).put("taken", m.taken).put("w", m.width).put("h", m.height).put("dur", m.duration).put("fav", m.favorite)); noteBook(o); touched += src; true }
        rescan(c, *touched.toTypedArray()); return r }
    private val PICS = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "avif", "dng"); private val VIDS = setOf("mp4", "mkv", "mov", "3gp", "webm", "avi", "m4v", "ts", "mpg", "mpeg", "wmv", "flv")
    private fun toMedia(f: File, o: JSONObject): Media { val j = o.optJSONObject(key(f)) ?: JSONObject(); val ext = f.extension.lowercase(); val vid = ext in VIDS
        return Media().apply { path = f.path; name = f.name; folder = ""; album = f.parentFile?.name ?: ""; video = vid; mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: if (vid) "video/*" else "image/*"
            size = f.length(); modified = f.lastModified() / 1000; taken = j.optLong("taken", f.lastModified()); width = j.optInt("w"); height = j.optInt("h"); duration = j.optLong("dur"); id = -Math.abs(f.path.hashCode().toLong()) - 1; uri = Uri.fromFile(f) } }
    private val OWN = setOf("private.json", "private-copy.json", "private.tmp", "notes.json", "notes-copy.json", "notes.json.new", "notes-copy.json.new")
    fun openPrivate() = prepare()
    /** a picture made here that goes straight into Private and never shows anywhere else */
    fun keepPrivate(b: android.graphics.Bitmap, name: String): Boolean { prepare(); val d = folder(File(privateDir, "Private")); val tmp = File(d, ".new-${System.nanoTime()}"); return try { FileOutputStream(tmp).use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) && run { it.fd.sync(); true } } && tmp.renameTo(free(d, cleanName(name).ifEmpty { "Note" } + ".png")) } finally { if (tmp.exists()) tmp.delete() } }
    private val File.shows get() = extension.lowercase().let { it in PICS || it in VIDS }
    /** other files that were hidden: PDFs, texts and whatever else is not a picture; with the album they lie in */
    fun privateDocs(): List<File> = if (!privateExists()) emptyList() else (listOf(privateDir) + (privateDir.listFiles()?.filter { it.isDirectory && it.name != ".bin" } ?: emptyList())).flatMap { every(it) }.filter { !it.shows }.sortedByDescending { it.lastModified() }
    fun privateDocsBin(): List<File> = every(binDir).filter { !it.shows }
    fun hideFiles(c: Context, l: List<File>, album: String, step: (Int) -> Unit): Result { val m = l.map { f -> Media().apply { path = f.path; name = f.name; taken = f.lastModified(); size = f.length() } }; return hide(c, m, album, step) }
    fun asMedia(l: List<File>): List<Media> { val o = readBook(); return l.map { toMedia(it, o) } }
    /** a whole folder: its pictures and also the other files in it; folders inside it are left as they are */
    fun others(d: File): List<File> = d.listFiles()?.filter { it.isFile && !it.name.startsWith(".") && !it.shows } ?: emptyList()
    fun renamePrivateAlbum(from: String, to: String): Boolean { val a = File(privateDir, from); val b = File(privateDir, to); if (from.isEmpty() || to.isEmpty() || !a.isDirectory || b.exists() || !a.renameTo(b)) return false; val o = readBook(); val n = JSONObject(); for (k in o.keys()) n.put(if (k.startsWith("$from/")) to + k.removePrefix(from) else k, o.get(k)); noteBook(n); return true }
    private fun files(d: File) = every(d).filter { it.shows }
    private fun every(d: File) = d.listFiles()?.filter { it.isFile && !it.name.startsWith(".") && !(d == privateDir && it.name in OWN) } ?: emptyList()
    /** album name → its files, newest first. Every file in the folder shows, also one that the book does not know. */
    fun privateAlbums(): Map<String, List<Media>> { if (!privateExists()) return emptyMap(); val o = readBook(); val out = LinkedHashMap<String, List<Media>>()
        files(privateDir).takeIf { it.isNotEmpty() }?.let { out[""] = it.map { f -> toMedia(f, o) }.sortedByDescending { m -> m.taken } }
        for (d in privateDir.listFiles()?.filter { it.isDirectory && it.name != ".bin" }?.sortedBy { it.name.lowercase() } ?: emptyList()) out[d.name] = files(d).map { toMedia(it, o) }.sortedByDescending { it.taken }
        return out }
    fun privateBin(): List<Media> { val o = readBook(); return files(binDir).map { toMedia(it, o) }.sortedByDescending { it.taken } }
    fun newPrivateAlbum(name: String): Boolean = try { prepare(); File(privateDir, name).let { it.isDirectory || it.mkdirs() } } catch (_: Exception) { false }
    /** only an empty album goes */
    fun dropPrivateAlbum(name: String): Boolean { val d = File(privateDir, name); return name.isNotEmpty() && d.isDirectory && d.listFiles()?.isEmpty() == true && d.delete() }

    /** Back to the folder it came from, or to Pictures/SYED Gallery when that is not possible. */
    fun unhide(c: Context, l: List<Media>, step: (Int) -> Unit): Result { val o = readBook(); val made = ArrayList<File>(); val hearts = ArrayList<Pair<File, Boolean>>(); val spare = File(storage, "Pictures/SYED Gallery")
        val r = run(l, step) { m -> val src = File(m.path); val j = o.optJSONObject(key(src)); val from = j?.optString("from").orEmpty(); val home = File(from).takeIf { from.startsWith(storage.path + "/") && !from.contains("/.") } ?: spare
            val name = j?.optString("name").orEmpty().ifEmpty { src.name }
            val to = try { moveFile(src, home, name) } catch (e: Exception) { if (home == spare || !src.isFile) throw e; moveFile(src, spare, name) }
            if (j?.optBoolean("fav") == true) hearts += to to m.video; made += to; o.remove(key(src)); noteBook(o); true }
        Recent.note(c, made.map { it.path }, Recent.UNHIDDEN); rescan(c, *made.toTypedArray()); for ((f, v) in hearts) try { uriOf(c, f, v)?.let { flag(c, it, MediaStore.MediaColumns.IS_FAVORITE, true) } } catch (_: Exception) { }
        return r }
    private fun inside(l: List<Media>, dir: File, o: JSONObject, step: (Int) -> Unit) = run(l, step) { m -> val src = File(m.path); if (src.parentFile == dir) return@run true; val was = o.optJSONObject(key(src)); val to = moveFile(src, dir); if (was != null) { o.remove(key(src)); o.put(key(to), was) }; noteBook(o); true }
    fun privateMove(l: List<Media>, album: String, step: (Int) -> Unit): Result { prepare(); return inside(l, File(privateDir, album), readBook(), step) }
    /** The bin of the private folder is emptied only by hand. */
    fun privateTrash(l: List<Media>, step: (Int) -> Unit): Result { prepare(); return inside(l, binDir, readBook(), step) }
    fun privateErase(l: List<Media>, step: (Int) -> Unit): Result { val o = readBook(); val r = run(l, step) { m -> val f = File(m.path); if (f.parentFile != binDir) error("This file is not in the bin"); if (f.delete() || !f.exists()) { o.remove(key(f)); true } else false }; noteBook(o); return r }
}
