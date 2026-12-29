package com.shad.photosearch

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.shad.syed.core.*
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.CRC32

/** One file or folder on a pen drive. */
class Stick(val id: String, val uri: Uri, val name: String, val mime: String, val size: Long, val time: Long) { val dir get() = mime == Document.MIME_TYPE_DIR; val shows get() = mime.startsWith("image/") || mime.startsWith("video/") }

/** Files to and from a pen drive or memory card. Each copy is read back and compared; nothing on the drive is ever deleted. */
object Usb {
    fun volumes(c: Context): List<StorageVolume> = c.getSystemService(StorageManager::class.java).storageVolumes.filter { it.isRemovable && it.state in listOf(Environment.MEDIA_MOUNTED, Environment.MEDIA_MOUNTED_READ_ONLY) }
    /** the drive, when the owner has let the app in */
    fun tree(c: Context, v: StorageVolume): Uri? { val id = v.uuid ?: return null; return c.contentResolver.persistedUriPermissions.firstOrNull { it.isReadPermission && try { DocumentsContract.getTreeDocumentId(it.uri).startsWith("$id:") } catch (_: Exception) { false } }?.uri }
    fun list(c: Context, tree: Uri, id: String): List<Stick> { val out = ArrayList<Stick>(); c.contentResolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, id), arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED), null, null, null)?.use { q -> while (q.moveToNext()) { val n = q.getString(1) ?: continue; if (n.startsWith(".") || n in HIDDEN) continue; out += Stick(q.getString(0), DocumentsContract.buildDocumentUriUsingTree(tree, q.getString(0)), n, q.getString(2) ?: "", q.getLong(3), q.getLong(4)) } } ?: error("gone")
        return out.sortedWith(compareByDescending<Stick> { it.dir }.thenBy { if (it.dir) it.name.lowercase() else "" }.thenByDescending { it.time }) }
    private val HIDDEN = setOf("System Volume Information", "Android", "LOST.DIR", "\$RECYCLE.BIN")
    /** free and whole, in bytes; null when the phone does not tell */
    fun room(c: Context, v: StorageVolume, any: Uri?): Pair<Long, Long>? { try { v.directory?.let { if (it.totalSpace > 0) return it.usableSpace to it.totalSpace } } catch (_: Exception) { }; if (any == null) return null; return try { c.contentResolver.openFileDescriptor(any, "r")?.use { val s = android.system.Os.fstatvfs(it.fileDescriptor); val k = if (s.f_frsize > 0) s.f_frsize else s.f_bsize; (s.f_bavail * k to s.f_blocks * k).takeIf { x -> x.second > 0 } } } catch (_: Exception) { null } }
    private fun sum(i: InputStream, each: (ByteArray, Int) -> Unit = { _, _ -> }): Pair<Long, Long> { val crc = CRC32(); val b = ByteArray(1 shl 18); var n = 0L; while (true) { val k = i.read(b); if (k < 0) break; crc.update(b, 0, k); n += k; each(b, k) }; return crc.value to n }
    /** from the drive to a folder of the phone: under a spare name first, read back, then its real name */
    fun take(c: Context, s: Stick, dir: File): File { if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) error("The folder could not be made"); if (dir.usableSpace < s.size + (50L shl 20)) error("Not enough free space on the phone"); val same = File(dir, s.name); if (same.isFile && same.length() == s.size && s.size > 0 && c.contentResolver.openInputStream(s.uri)!!.use { sum(it) } == same.inputStream().use { sum(it) }) return same
        val tmp = File(dir, ".usb-${System.nanoTime()}.part"); try { val a = c.contentResolver.openInputStream(s.uri)!!.use { i -> FileOutputStream(tmp).use { o -> val r = sum(i) { b, k -> o.write(b, 0, k) }; o.fd.sync(); r } }; if (s.size > 0 && a.second != s.size || tmp.inputStream().use { sum(it) } != a) error("The copy was not the same, so it was thrown away"); if (s.time > 0) tmp.setLastModified(s.time); val to = Safe.free(dir, Safe.cleanName(s.name).ifEmpty { "File" }); if (!tmp.renameTo(to)) error("The copy could not get its name"); return to } finally { tmp.delete() } }
    /** from the phone into a folder of the drive; [there] is what lies in it already */
    fun give(c: Context, m: Media, into: Uri, there: List<Stick>) { val f = File(m.path); val a = f.inputStream().use { sum(it) }; there.firstOrNull { it.name == m.name && it.size == f.length() }?.let { s -> if (c.contentResolver.openInputStream(s.uri)!!.use { sum(it) } == a) return }
        val to = DocumentsContract.createDocument(c.contentResolver, into, m.mime, m.name) ?: error("The drive did not take the file"); var ok = false
        try { c.contentResolver.openFileDescriptor(to, "w")!!.use { p -> FileOutputStream(p.fileDescriptor).use { o -> f.inputStream().use { i -> sum(i) { b, k -> o.write(b, 0, k) } }; o.flush(); try { o.fd.sync() } catch (_: Exception) { } } }; if (c.contentResolver.openInputStream(to)!!.use { sum(it) } != a) error("The copy on the drive was not the same"); ok = true }
        catch (e: java.io.IOException) { error(if ("ENOSPC" in (e.message ?: "")) "The drive is full" else "The drive stopped") }
        finally { if (!ok) try { DocumentsContract.deleteDocument(c.contentResolver, to) } catch (_: Exception) { } } }   // only the half copy that was just begun
    fun many(l: List<Media>, step: (Int) -> Unit, each: (Media) -> Unit): Safe.Result { var ok = 0; var why = ""; val bad = ArrayList<Media>(); for ((i, m) in l.withIndex()) { try { each(m); ok++ } catch (e: Exception) { bad += m; if (why.isEmpty()) why = e.message?.takeIf { it.length < 120 } ?: "The drive did not answer." }; step(i + 1) }; return Safe.Result(ok, bad, why) }
}
