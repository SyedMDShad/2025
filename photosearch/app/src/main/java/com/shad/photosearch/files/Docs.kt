package com.shad.photosearch

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import android.widget.LinearLayout
import androidx.core.content.FileProvider
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.Charset

/** PDFs and text files of the phone. A tool always writes a new file and never touches the one it reads. */
object Docs {
    const val PDF = 1; const val TEXT = 2; const val WORD = 3
    private val T = setOf("txt", "csv", "md", "log", "json", "xml", "srt", "vtt", "ini", "html", "htm", "yml", "yaml", "tsv")
    fun kind(f: File) = when (f.extension.lowercase()) { "pdf" -> PDF; "docx" -> WORD; in T -> TEXT; else -> 0 }
    fun kindOf(mime: String?) = when { mime == null -> 0; mime == "application/pdf" -> PDF; mime.contains("wordprocessingml") -> WORD; mime.startsWith("text/") || mime == "application/json" || mime == "application/xml" -> TEXT; else -> 0 }
    val folder get() = File(Safe.storage, "Documents/Gallery PDF")
    fun list(c: Context): List<File> { val out = ArrayList<File>(); val ext = (T + "pdf" + "docx").joinToString(" OR ") { "_data LIKE '%.$it'" }
        try { c.contentResolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), arrayOf("_data"), ext, null, "date_modified DESC")?.use { q -> while (q.moveToNext()) { val p = q.getString(0) ?: continue; if (p.contains("/.") || p.contains("/Android/data/") || p.contains("/Documents/Gallery/notes-copy")) continue; val f = File(p); if (f.isFile && f.length() > 0) out += f } } } catch (_: Exception) { }
        return out }
    /** makes a new PDF under a name that is still free; a half-written file never keeps its name */
    fun make(c: Context, name: String, write: (File) -> Unit): File { Pdf.init(c); val d = folder; if (!d.isDirectory && !d.mkdirs() && !d.isDirectory) error("The folder could not be made"); val tmp = File(d, ".new-${System.nanoTime()}.pdf")
        try { write(tmp); if (tmp.length() == 0L) error("The new file is empty"); val to = Safe.free(d, Safe.cleanName(name).ifEmpty { "Document" } + ".pdf"); if (!tmp.renameTo(to)) error("The new file could not get its name"); Safe.rescan(c, to); return to } finally { tmp.delete(); File(d, tmp.name + ".part").delete() } }
    /** pictures, the right way up, each on its own page */
    fun fromPictures(c: Context, l: List<Uri>, name: String, step: (Int) -> Unit): File { val dir = File(c.cacheDir, "topdf-${System.nanoTime()}").apply { mkdirs() }
        try { val f = l.mapIndexed { i, u -> val b = Tools.load(c, u, 2400); val x = File(dir, "%04d.jpg".format(i)); val flat = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888); Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(b, 0f, 0f, null) }; b.recycle(); FileOutputStream(x).use { flat.compress(Bitmap.CompressFormat.JPEG, 88, it) }; flat.recycle(); step(i + 1); x }; return make(c, name) { Pdf.fromImages(f, it, "A4", 88) } } finally { dir.listFiles()?.forEach { it.delete() }; dir.delete() } }
    fun uri(c: Context, f: File): Uri = FileProvider.getUriForFile(c, c.packageName + ".files", f)
    fun mime(f: File) = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: if (kind(f) == TEXT) "text/plain" else "application/octet-stream"
    /** a file of another app: all ways to send in one sheet */
    fun share(a: Activity, f: File) { val u = (a as? FileActivity)?.intent?.data; if (u != null) Arrive.send(a, u, mime = a.intent.type) else Near.choose(a, listOf(f)) { shareOther(a, f) } }
    private fun shareOther(a: Activity, f: File) = SendOut.go(a, listOf(uri(a, f)), mime(f))
    fun stamp(): String = java.text.SimpleDateFormat("d MMM yyyy, H.mm", java.util.Locale.ENGLISH).format(java.util.Date())
    /** UTF-8 with or without its mark, UTF-16, and the old Windows letters for what is neither */
    fun words(b: ByteArray): String { if (b.size > 1 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte()) return String(b, 2, b.size - 2, Charsets.UTF_16LE); if (b.size > 1 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte()) return String(b, 2, b.size - 2, Charsets.UTF_16BE)
        val s = if (b.size > 2 && b[0] == 0xEF.toByte() && b[1] == 0xBB.toByte() && b[2] == 0xBF.toByte()) 3 else 0; val t = String(b, s, b.size - s, Charsets.UTF_8); val odd = t.count { it == '\uFFFD' }; return if (odd > 2 && odd > t.length / 200) String(b, Charset.forName("windows-1252")) else t }
}

/** Runs something that takes a while, with a word about it on the screen. */
fun <T : Any> busy(a: Activity, name: String, work: ((String) -> Unit) -> T, then: (T) -> Unit) { val s = Sheet(a, name, "Keep the app open until this is done."); val say = Ui.label(a, "", 13f, Ui.muted).apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 10)) }
    s.box.addView(android.widget.ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { isIndeterminate = true; indeterminateTintList = android.content.res.ColorStateList.valueOf(Ui.accent) }, LinearLayout.LayoutParams(-1, Ui.dp(a, 10))); s.box.addView(say); s.d.setCancelable(false); var over = false; mainHandler.postDelayed({ if (!over) s.show() }, 300)
    Thread { var bad: String? = null; val r = try { work { t -> ui { say.text = t } } } catch (_: WrongPasswordException) { bad = "This PDF has a password. Open it first and take the password off."; null } catch (_: OutOfMemoryError) { bad = "This file is too big for the phone's memory"; null } catch (e: Throwable) { bad = e.message?.takeIf { it.length < 120 } ?: "That did not work"; null }
        ui { over = true; s.close(); if (r != null) then(r) else android.widget.Toast.makeText(a, bad, android.widget.Toast.LENGTH_LONG).show() } }.start() }

fun hideFiles(a: Host, l: List<File>, after: () -> Unit) = Act.ready(a) { Lock.guard(a) { Act.privateAlbum(a, "Hide in") { album -> Act.job(a, "Hiding", l.size, "hidden", { Safe.hideFiles(a, l, album, it) }) { after() } } } }

fun makePdf(a: Activity, l: List<Uri>, after: () -> Unit = {}) = Act.ready(a) { Act.askName(a, "Make a PDF", "Pictures ${Docs.stamp()}", "Name", "Make") { t -> val app = a.applicationContext; busy(a, "Making the PDF", { say -> Docs.fromPictures(app, l, t) { say("$it of ${l.size}") } }) { after(); FileActivity.open(a, it) }; null } }
