package com.shad.photosearch

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.text.InputType
import android.text.SpannableString
import android.text.style.BackgroundColorSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.Charset
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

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
    fun share(a: Activity, f: File) = Near.choose(a, listOf(f)) { shareOther(a, f) }
    private fun shareOther(a: Activity, f: File) { try { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(mime(f)).putExtra(Intent.EXTRA_STREAM, uri(a, f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) } catch (_: Exception) { android.widget.Toast.makeText(a, "No app can take it", android.widget.Toast.LENGTH_SHORT).show() } }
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

// ───────────── The list in the app ─────────────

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
    init { val m = Ui.dp(a, 14); box.addView(hbox(a).apply { setPadding(m, 0, m, Ui.dp(a, 8)); for ((i, n, f) in listOf(Triple("code", "Scan paper", { scanPaper(a) }), Triple("image", "Pictures to PDF", { picturesToPdf(a) }), Triple("plus", "Join PDFs", { join(emptyList()) }))) addView(vbox(a).apply { gravity = Gravity.CENTER; background = Ui.cardBg(a); val q = Ui.dp(a, 10); setPadding(q, Ui.dp(a, 13), q, Ui.dp(a, 13)); addView(IconView(a, i, Ui.accent, 24), LinearLayout.LayoutParams(Ui.dp(a, 24), Ui.dp(a, 24))); addView(Ui.label(a, n, 12f, Ui.text, true).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 7), 0, 0) }); isFocusable = true; Ui.pressable(this); setOnClickListener { f() } }, LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = Ui.dp(a, 4); marginEnd = Ui.dp(a, 4) }) })
        box.addView(find, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, 0, m, Ui.dp(a, 6)) }); box.addView(chips, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, 0, m, Ui.dp(a, 4)) }); box.addView(FrameLayout(a).apply { addView(none); addView(list, FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(-1, 0, 1f)); list.layoutManager = LinearLayoutManager(a); list.adapter = ad; list.clipToPadding = false; list.setPadding(m, 0, m, Ui.dp(a, 60)); list.overScrollMode = View.OVER_SCROLL_NEVER
        find.addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun afterTextChanged(s: android.text.Editable?) { mainHandler.removeCallbacks(run); mainHandler.postDelayed(run, 250) } }) }
    private val run = Runnable { show() }
    override fun start() { val t = ++turn; if (!Safe.allowed()) { none.text = "Allow all files access to see your files here."; Act.ready(a) {}; return }; if (!got) none.text = "Looking for your files…"; bg { val x = Docs.list(a.applicationContext); ui { if (t == turn) { all = x; got = true; show() } } } }
    private fun show() { chips.removeAllViews(); for ((k, n) in listOf(0 to "All", Docs.PDF to "PDF", Docs.TEXT to "Text", Docs.WORD to "Word")) chips.addView(Ui.chip(a, "$n  ${if (k == 0) all.size else all.count { Docs.kind(it) == k }}", k == kind) { kind = k; show() })
        val q = find.text.toString().trim(); val t = turn; val base = all.filter { kind == 0 || Docs.kind(it) == kind }; fun lay(x: List<File>) { l = x; ad.notifyDataSetChanged(); none.text = if (x.isEmpty()) (if (q.isEmpty()) "No files here" else "Nothing found") else ""; a.headline(title, n(x.size, "file")) }
        if (q.isEmpty()) { bg { val x = put(base); ui { if (t == turn) lay(x) } }; return }
        bg { val inside = Db.get(a.applicationContext).search(q).filter { !Reader.isImage(it.mime) }.map { it.name + "|" + it.mtime }.toSet(); val x = put(base.filter { it.name.contains(q, true) || (it.name + "|" + it.lastModified() / 1000) in inside }); ui { if (t == turn && q == find.text.toString().trim()) lay(x) } } }
    private fun menu(f: File) = Sheet(a, f.name, Tools.size(f.length())).apply { row("send", "Share") { Docs.share(a, f) }; if (Docs.kind(f) == Docs.PDF) row("plus", "Join with other PDFs") { join(listOf(f)) }
        row("doc", "Rename") { Act.askName(a, "Rename", f.nameWithoutExtension, "Name", "Rename") { t -> val to = File(f.parentFile, t + (if (f.extension.isEmpty()) "" else "." + f.extension)); if (to.name == f.name) null else if (to.exists()) "Another file here has this name" else if (f.renameTo(to)) { bg { Safe.rescan(a.applicationContext, f, to); ui { start() } }; null } else "The name could not be changed" } }
        row("lock", "Hide in Private") { hideFiles(a, listOf(f)) { start() } }
        row("trash", "Delete", "", Ui.bad) { Sheet(a, "Delete this file for good?", f.name).apply { buttons("Delete for good", true) { bg { val k = Safe.eraseFiles(a.applicationContext, listOf(f)); ui { a.toast(if (k == 1) "Deleted" else "It could not be deleted"); start() } }; true } }.show() } }.show()
    private fun join(first: List<File>) = a.open("Join PDFs", JoinPage(a, all.filter { Docs.kind(it) == Docs.PDF }, first))
}
fun hideFiles(a: Host, l: List<File>, after: () -> Unit) = Act.ready(a) { Lock.guard(a) { Act.privateAlbum(a, "Hide in") { album -> Act.job(a, "Hiding", l.size, "hidden", { Safe.hideFiles(a, l, album, it) }) { after() } } } }
fun picturesToPdf(a: MainActivity) = Act.ready(a) { a.ask(Intent(a, PickActivity::class.java).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true).putExtra("max", 100)) { r -> val d = r.data; val l = d?.clipData?.let { c -> (0 until c.itemCount).map { c.getItemAt(it).uri } } ?: listOfNotNull(d?.data); if (l.isNotEmpty()) makePdf(a, l) } }
fun makePdf(a: Activity, l: List<Uri>, after: () -> Unit = {}) = Act.ready(a) { Act.askName(a, "Make a PDF", "Pictures ${Docs.stamp()}", "Name", "Make") { t -> val app = a.applicationContext; busy(a, "Making the PDF", { say -> Docs.fromPictures(app, l, t) { say("$it of ${l.size}") } }) { after(); FileActivity.open(a, it) }; null } }
/** Google's paper scanner finds the edges, straightens and cleans the page. It is part of Google Play services and works on the phone. */
fun scanPaper(a: Host) = Act.ready(a) { try { com.google.mlkit.vision.documentscanner.GmsDocumentScanning.getClient(com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.Builder().setGalleryImportAllowed(true).setPageLimit(50).setResultFormats(com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.RESULT_FORMAT_PDF).setScannerMode(com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.SCANNER_MODE_FULL).build()).getStartScanIntent(a)
    .addOnSuccessListener { s -> a.askSender(s) { r -> val u = com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult.fromActivityResultIntent(r.data)?.pdf?.uri; if (u != null) { val app = a.applicationContext; busy(a, "Saving the scan", { _ -> Docs.make(app, "Scan ${Docs.stamp()}") { f -> app.contentResolver.openInputStream(u)!!.use { i -> FileOutputStream(f).use { o -> i.copyTo(o); o.fd.sync() } } } }) { FileActivity.open(a, it) } } } }.addOnFailureListener { a.toast("The paper scanner is not ready yet. Try again in a minute.") } } catch (_: Throwable) { a.toast("The paper scanner cannot start on this phone") } }

class JoinPage(private val a: Host, private val all: List<File>, first: List<File>) : Screen {
    override val title = "Join PDFs"; private val box = vbox(a); private val sc = scroll(a, box); override val view: View = sc; private val l = ArrayList(first)
    override fun start() { val y = sc.scrollY; box.removeAllViews(); fun small(i: String, s: String, f: () -> Unit) = FrameLayout(a).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(a, 38), Ui.dp(a, 44)); contentDescription = s; addView(IconView(a, i, Ui.accent, 18), FrameLayout.LayoutParams(Ui.dp(a, 18), Ui.dp(a, 18), Gravity.CENTER)); setOnClickListener { f(); start() } }
        if (l.isNotEmpty()) box.addView(Ui.card(a).apply { addView(Ui.title(a, "In this order")); l.toList().forEachIndexed { i, f -> addView(hbox(a).apply { addView(Ui.label(a, "${i + 1}.  ${f.nameWithoutExtension}", 14.5f, Ui.text).apply { maxLines = 2 }, LinearLayout.LayoutParams(0, -2, 1f)); if (i > 0) addView(small("up", "Earlier") { java.util.Collections.swap(l, i, i - 1) }); addView(small("close", "Take out") { l.removeAt(i) }) }) }
            addView(Ui.button(a, if (l.size < 2) "Choose at least 2" else "Join ${l.size} PDFs") { if (l.size > 1) Act.askName(a, "Name of the new PDF", "Joined ${Docs.stamp()}", "Name", "Join") { t -> val x = l.toList(); val app = a.applicationContext; busy(a, "Joining", { _ -> Docs.make(app, t) { o -> Pdf.merge(x.map { it to null }, o) } }) { FileActivity.open(a, it); a.pop() }; null } }.apply { alpha = if (l.size < 2) 0.5f else 1f; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(a, 12) } }) })
        box.addView(Ui.label(a, "Touch to add", 13f, Ui.muted, true).apply { setPadding(Ui.dp(a, 6), 0, 0, Ui.dp(a, 8)) }); box.addView(Ui.card(a).apply { for (f in all.filter { it !in l }.take(200)) addView(linkRow(a, "print", f.nameWithoutExtension, Tools.size(f.length())) { l += f; start() }) }); sc.post { sc.scrollTo(0, y) } }
}

// ───────────── One file, opened ─────────────

/** Shows a PDF or a text, from this app or from any other. */
class FileActivity : Host() {
    companion object { fun open(a: Activity, f: File) { if (Docs.kind(f) == 0) { try { a.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Docs.uri(a, f), Docs.mime(f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } catch (_: Exception) { android.widget.Toast.makeText(a, "No app can open it", android.widget.Toast.LENGTH_SHORT).show() } } else a.startActivity(Intent(a, FileActivity::class.java).putExtra("path", f.path)) } }
    lateinit var file: File; private var secret = false; private var name = ""; private val door = object : Screen { /* made only when it is asked for: a view cannot be made before Android has given the activity its context */ val box by lazy { FrameLayout(this@FileActivity).apply { addView(android.widget.ProgressBar(context), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)) } }; override val view: View get() = box; var inner: Screen? = null; override val title get() = name
        override fun start() { inner?.start() }; override fun stop() { inner?.stop() }; override fun onBack() = inner?.onBack() ?: false; override fun head(b: LinearLayout) { inner?.head(b) } }
    val private get() = secret
    override fun home(): Screen = door
    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); super.onCreate(b); val p = intent.getStringExtra("path"); val u = intent.data
        secret = p != null && p.startsWith(Safe.privateDir.path + "/"); if (secret) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        bg { val app = applicationContext; var kind = 0; val f = try { if (p != null) File(p).also { kind = Docs.kind(it) } else if (u != null) { var n = "Document"; var path: String? = if (u.scheme == "file") u.path else null; if (u.scheme == "content") try { contentResolver.query(u, null, null, null, null)?.use { c -> if (c.moveToFirst()) { c.getColumnIndex("_display_name").let { if (it >= 0) n = c.getString(it) ?: n }; if (u.authority == "media") c.getColumnIndex("_data").let { if (it >= 0) path = c.getString(it) } } } } catch (_: Exception) { }
                    kind = Docs.kindOf(intent.type ?: contentResolver.getType(u)).takeIf { it > 0 } ?: Docs.kind(File(n)); val x = path?.let { File(it) }; if (x != null && x.isFile && x.canRead()) x else { val d = File(cacheDir, "opened").apply { mkdirs(); listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 86_400_000) it.delete() } }; File(d, Safe.cleanName(n).ifEmpty { "Document" }).also { o -> contentResolver.openInputStream(u)!!.use { i -> o.outputStream().use { i.copyTo(it) } } } } } else null } catch (_: Exception) { null }
            ui { if (isDestroyed) return@ui; if (f == null || !f.isFile) { toast("This file cannot be opened"); finish(); return@ui }; file = f; name = f.nameWithoutExtension; if (kind == 0) kind = Docs.TEXT; if (kind == Docs.PDF) pdf(null) else door(TextPage(this) { say -> if (kind == Docs.WORD) Reader(app).use { it.latin(Uri.fromFile(f), "application/vnd.openxmlformats-officedocument.wordprocessingml.document") } else { val b = f.inputStream().use { i -> val o = java.io.ByteArrayOutputStream(); val k = ByteArray(65536); while (o.size() < 6_000_000) { val n = i.read(k); if (n < 0) break; o.write(k, 0, n) }; o.toByteArray() }; Docs.words(b) } }) } } }
    private fun door(s: Screen) { door.box.removeAllViews(); door.inner = s; door.box.addView(s.view, FrameLayout.LayoutParams(-1, -1)); headline(); s.start() }
    /** [pw] opens a locked PDF; what is shown then is a copy without it in the app's own cache, gone when the page closes */
    fun pdf(pw: String?) { val f = file; bg { var show = f; var r: PageRenderer? = null; var locked = false
        // Android's own reader opens the file; only a locked one is taken into memory, to open it with its password
        try { r = PageRenderer(f) } catch (_: SecurityException) { locked = true } catch (_: Throwable) { }
        if (locked && pw != null) try { Pdf.init(this); if (Pdf.checkPassword(f, pw)) { show = File(cacheDir, "open-${System.nanoTime()}.pdf"); Pdf.unlock(f, pw, show); r = PageRenderer(show); locked = false } } catch (_: Throwable) { locked = false }
        try { r?.sizes } catch (_: Throwable) { r?.close(); r = null }; val x = r
        ui { if (isDestroyed) { x?.close(); if (show != f) show.delete() } else if (locked) ask(pw != null) else if (x == null || x.sizes.isEmpty()) { toast("This PDF is damaged and cannot be opened"); finish() } else door(PdfPage(this, f, pw, x, if (show == f) null else show)) } } }
    private fun ask(again: Boolean) { val s = Sheet(this, "This PDF has a password", if (again) "That was not the password." else ""); val e = edit(this, "Password").apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }; s.box.addView(e); s.buttons("Open") { pdf(e.text.toString()); true }; s.d.setOnCancelListener { finish() }; s.show(); e.requestFocus() }
    override fun onResume() { super.onResume(); if (secret && !Lock.openPrivate) finish() }
    override fun onDestroy() { super.onDestroy(); (door.inner as? PdfPage)?.close() }
}

/** a list that can be pulled bigger with two fingers */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class ZoomList(c: Context) : RecyclerView(c) { private var z = 1f; private var tx = 0f; private var lx = 0f; private var ly = 0f; private var two = false
    private val pinch = ScaleGestureDetector(c, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { override fun onScale(g: ScaleGestureDetector): Boolean { val n = (z * g.scaleFactor).coerceIn(1f, 5f); val k = n / z; tx = g.focusX - (g.focusX - tx) * k; val y = g.focusY / z; z = n; scrollBy(0, (y - g.focusY / z).toInt()); keep(); return true } }).apply { isQuickScaleEnabled = false }
    private fun keep() { tx = tx.coerceIn(width - width * z, 0f); invalidate() }
    override fun dispatchTouchEvent(e: MotionEvent): Boolean { pinch.onTouchEvent(e); if (e.actionMasked == MotionEvent.ACTION_DOWN) { two = false; lx = e.x }; if (e.pointerCount > 1) { if (!two) { two = true; val x = MotionEvent.obtain(e); x.action = MotionEvent.ACTION_CANCEL; super.dispatchTouchEvent(x); x.recycle() }; return true }; if (two) return true
        if (z > 1.01f) { if (e.actionMasked == MotionEvent.ACTION_MOVE) { tx += e.x - lx; keep() }; lx = e.x }
        val x = MotionEvent.obtain(e); x.setLocation((e.x - tx) / z, e.y / z); val r = super.dispatchTouchEvent(x); x.recycle(); return r }
    override fun dispatchDraw(cv: Canvas) { cv.save(); cv.translate(tx, 0f); cv.scale(z, z); super.dispatchDraw(cv); cv.restore() }
}

class PdfPage(private val a: FileActivity, private val f: File, private val pw: String?, private val r: PageRenderer, private val copy: File?) : Screen {
    private val list = ZoomList(a); private val no = Ui.label(a, "", 12.5f, Color.WHITE, true).apply { background = Ui.roundBg(a, 0xAA000000.toInt(), 99, 0); val q = Ui.dp(a, 12); setPadding(q, Ui.dp(a, 7), q, Ui.dp(a, 7)) }; override val view: View = FrameLayout(a).apply { addView(list, FrameLayout.LayoutParams(-1, -1)); addView(no, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = a.bottomInset + Ui.dp(a, 16) }) }
    private val sizes = r.sizes; private val line = Executors.newSingleThreadExecutor(); private var open = true; private val w get() = a.resources.displayMetrics.widthPixels
    private class H(val pic: ImageView) : RecyclerView.ViewHolder(pic) { var page = -1 }
    init { val lm = LinearLayoutManager(a); list.layoutManager = lm; list.setItemViewCacheSize(1); list.setPadding(0, 0, 0, a.bottomInset + Ui.dp(a, 50)); list.clipToPadding = false
        list.adapter = object : RecyclerView.Adapter<H>() { override fun getItemCount() = sizes.size; override fun onCreateViewHolder(p: ViewGroup, t: Int) = H(ImageView(a).apply { setBackgroundColor(Color.WHITE); scaleType = ImageView.ScaleType.FIT_XY })
            override fun onBindViewHolder(h: H, i: Int) { h.page = i; h.pic.contentDescription = "Page ${i + 1}"; h.pic.setImageDrawable(null); val (pw, ph) = sizes[i]; h.pic.layoutParams = RecyclerView.LayoutParams(-1, (w.toLong() * ph / max(1, pw)).toInt().coerceIn(Ui.dp(a, 40), 14_000)).apply { bottomMargin = Ui.dp(a, 8) }; line.execute { if (open && h.page == i) { val b = try { r.render(i, min(2200, w * 2)) } catch (_: Throwable) { null }; ui { if (h.page == i && b != null) h.pic.setImageBitmap(b) } } } }
            override fun onViewRecycled(h: H) { h.page = -1; h.pic.setImageDrawable(null) } }
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() { override fun onScrolled(v: RecyclerView, x: Int, y: Int) { no.text = "${lm.findFirstVisibleItemPosition().coerceAtLeast(0) + 1} of ${sizes.size}" } }) }
    fun close() { open = false; line.execute { r.close(); copy?.delete() }; line.shutdown() }
    private val here get() = (list.layoutManager as LinearLayoutManager).findFirstVisibleItemPosition().coerceAtLeast(0)
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "search", "Text") { read() }); box.addView(NamedBtn(a, "send", "Share") { Docs.share(a, f) }); if (!a.private) box.addView(NamedBtn(a, "dots", "Tools") { tools() }) }
    /** the words that lie in the file; a page without any is read from its picture, in English and Bengali */
    private fun read() { val app = a.applicationContext; val src = copy ?: f; a.open(f.nameWithoutExtension, TextPage(a) { say -> val rd = Reader(app); val out = StringBuilder(); try { Pdf.init(app); val typed = try { Pdf.open(src).use { d -> (1..d.numberOfPages).map { p -> PDFTextStripper().apply { startPage = p; endPage = p }.getText(d).trim() } } } catch (_: Throwable) { emptyList() }
            for (i in sizes.indices) { say("Reading page ${i + 1} of ${sizes.size}"); val t = typed.getOrNull(i).orEmpty(); val s = if (t.count { it.isLetter() } >= 20) t else { val b = r.render(i, 1800); val en = try { rd.latin(b.copy(Bitmap.Config.ARGB_8888, false)).trim() } catch (_: Throwable) { "" }; val bn = try { rd.bengali(b).trim() } catch (_: Throwable) { "" }; val k = bn.count { it in '\u0980'..'\u09FF' }; if (k > 15 && k > en.count { it.isLetter() } * 0.6) bn else en }; if (s.isNotBlank()) { if (sizes.size > 1) out.append("Page ${i + 1}\n"); out.append(s).append("\n\n") } } } finally { rd.close() }; out.toString().trim() }) }
    private fun make(say: String, name: String, w: (File) -> Unit) { val app = a.applicationContext; busy(a, say, { _ -> Docs.make(app, name, w) }) { a.toast("Saved as a new PDF"); FileActivity.open(a, it) } }
    private fun tools() = Act.ready(a) { val nm = f.nameWithoutExtension; Sheet(a, nm, "${n(sizes.size, "page")}, ${Tools.size(f.length())}. Each tool saves a new file.").apply {
        row("apps", "Pages", "Turn, move or take out") { a.open("Pages", OrderPage(a, f, pw, r, sizes.size)) }
        row("cut", "Split") { split(nm) }
        row("squeeze", "Make it smaller") { Sheet(a, "How small?").apply { for ((k, t) in listOf("Light" to "Pictures stay sharp", "Balanced" to "Good for WhatsApp and email", "Strong" to "Smallest, softer pictures")) row("squeeze", k, t) { val app = a.applicationContext; busy(a, "Making it smaller", { _ -> val x = Docs.make(app, "$nm small") { Pdf.compress(f, pw, k, it) }; if (x.length() >= f.length() * 0.97) { Safe.eraseFiles(app, listOf(x)); error("This PDF is already as small as it gets") }; x }) { a.toast("${Tools.size(f.length())} became ${Tools.size(it.length())}"); FileActivity.open(a, it) } } }.show() }
        row("edit", "Sign or stamp") { a.open("Sign", SignPage(a, f, pw, r, here, sizes.size)) }
        row("lock", if (pw == null) "Add a password" else "Take the password off") { if (pw != null) make("Taking the password off", "$nm open") { Pdf.unlock(f, pw, it) } else password(nm) }
        row("image", "Save the pages as pictures") { val app = a.applicationContext; busy(a, "Saving pictures", { say -> for (i in sizes.indices) { say("${i + 1} of ${sizes.size}"); val b = r.render(i, 2000); Tools.saveImage(app, b, "%s page %d".format(nm.take(40), i + 1), false); b.recycle() }; sizes.size }) { Lib.load(app, true); a.toast("$it pictures are in your gallery") } }
        row("lock", "Hide in Private") { hideFiles(a, listOf(f)) { a.finish() } } }.show() }
    private fun split(n: String) { val s = Sheet(a, "Split", "Pages 1 to ${sizes.size}. For example 1-3, 5"); val e = edit(a, "Pages"); s.box.addView(e); val err = Ui.label(a, "", 12.5f, Ui.bad); s.box.addView(err); fun go(g: () -> List<List<Int>>) { val l = try { g() } catch (x: Exception) { err.text = x.message; return }; s.close(); val app = a.applicationContext; busy(a, "Splitting", { say -> l.mapIndexed { i, p -> say("${i + 1} of ${l.size}"); Docs.make(app, "$n ${if (p.size == 1) "page ${p[0] + 1}" else "pages ${p.first() + 1} to ${p.last() + 1}"}") { o -> Pdf.split(f, pw, listOf(p), listOf(o)) } } }) { if (it.size == 1) FileActivity.open(a, it[0]) else a.toast("${it.size} new PDFs are in Files and PDF") } }
        s.box.addView(flow(a).apply { addView(Ui.chip(a, "Take these out as one file", true) { go { listOf(Pdf.parseRanges(e.text.toString(), sizes.size).flatten().distinct()) } }); addView(Ui.chip(a, "One file for each part", false) { go { Pdf.parseRanges(e.text.toString(), sizes.size) } }); addView(Ui.chip(a, "Every page on its own", false) { go { sizes.indices.map { listOf(it) } } }) }); s.show() }
    private fun password(n: String) { val s = Sheet(a, "Add a password", "Nobody can open the new file without it, also not you."); fun box(h: String) = edit(a, h).apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        val x = box("Password"); val y = box("The same again"); val err = Ui.label(a, "", 12.5f, Ui.bad); s.box.addView(x); s.box.addView(y); s.box.addView(err); s.buttons("Add") { val p = x.text.toString(); if (p.isEmpty() || p != y.text.toString()) { err.text = "The two are not the same"; false } else { make("Adding the password", "$n locked") { Pdf.protect(f, null, p, it) }; true } }; s.show() }
}

/** All pages small, to turn, move and take out. */
class OrderPage(private val a: FileActivity, private val f: File, private val pw: String?, private val r: PageRenderer, count: Int) : Screen {
    override val title = "Pages"; private val l = ArrayList((0 until count).map { PageOp(it) }); private val on = LinkedHashSet<Int>(); private val list = RecyclerView(a); private val bar = hbox(a); override val view: View = vbox(a).apply { addView(list, LinearLayout.LayoutParams(-1, 0, 1f)); addView(bar) }; private val line = Executors.newSingleThreadExecutor(); private val seen = android.util.LruCache<Int, Bitmap>(60)
    private class H(v: View, val pic: ImageView, val no: TextView, val mark: Mark) : RecyclerView.ViewHolder(v) { var page = -1 }
    private val ad = object : RecyclerView.Adapter<H>() { override fun getItemCount() = l.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int): H { val pic = ImageView(a).apply { scaleType = ImageView.ScaleType.FIT_CENTER; val q = Ui.dp(a, 8); setPadding(q, q, q, q) }; val m = Mark(a); val no = Ui.label(a, "", 12.5f, Ui.muted, true).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 5), 0, 0) }; val g = Ui.dp(a, 5); val h = H(vbox(a).apply { layoutParams = RecyclerView.LayoutParams(-1, -2); setPadding(g, g, g, g); addView(FrameLayout(a).apply { background = Ui.cardBg(a); addView(pic, FrameLayout.LayoutParams(-1, -1)); addView(m, FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(-1, Ui.dp(a, 158))); addView(no) }, pic, no, m); h.itemView.setOnClickListener { val i = h.bindingAdapterPosition; if (i >= 0) { if (!on.remove(i)) on += i; draw() } }; return h }
        override fun onBindViewHolder(h: H, i: Int) { val o = l[i]; h.page = o.index; h.no.text = "${i + 1}"; h.mark.set(true, i in on); h.pic.rotation = o.turn.toFloat(); val b = seen.get(o.index); h.pic.setImageBitmap(b); if (b == null) line.execute { if (h.page == o.index) { val x = try { r.render(o.index, 260) } catch (_: Throwable) { null }; ui { if (x != null) { seen.put(o.index, x); if (h.page == o.index) h.pic.setImageBitmap(x) } } } } } }
    init { list.layoutManager = GridLayoutManager(a, 3); list.adapter = ad; list.itemAnimator = null; val q = Ui.dp(a, 10); list.setPadding(q, 0, q, q); list.clipToPadding = false
        bar.setPadding(q, Ui.dp(a, 6), q, a.bottomInset + Ui.dp(a, 10)); fun b(i: String, n: String, act: () -> Unit) = bar.addView(NamedBtn(a, i, n) { if (on.isEmpty()) a.toast("Touch pages first") else { act(); draw() } }.apply { layoutParams = LinearLayout.LayoutParams(0, Ui.dp(a, 52), 1f) })
        b("rotate", "Turn") { for (i in on) l[i] = l[i].copy(turn = (l[i].turn + 90) % 360) }; b("back", "Earlier") { shift(-1) }; b("next", "Later") { shift(1) }; b("trash", "Take out") { if (on.size < l.size) { for (i in on.sortedDescending()) l.removeAt(i); on.clear() } else a.toast("At least one page has to stay") } }
    private fun shift(d: Int) { val s = if (d < 0) on.sorted() else on.sortedDescending(); if (s.first() + d !in l.indices) return; on.clear(); for (i in s) { val o = l.removeAt(i); l.add(i + d, o); on += i + d } }
    private fun draw() { ad.notifyDataSetChanged(); a.headline(title, if (on.isEmpty()) n(l.size, "page") else "${on.size} chosen") }
    override fun start() = draw(); override fun stop() { }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "check", "Save", Ui.accent) { val x = l.toList(); val app = a.applicationContext; busy(a, "Saving", { _ -> Docs.make(app, f.nameWithoutExtension + " edited") { Pdf.organize(f, pw, x, it) } }) { a.toast("Saved as a new PDF"); FileActivity.open(a, it); if (a.page === this) a.pop() } }) }
}

/** Your signature, drawn with the finger, put where you want it on a page. */
@SuppressLint("ClickableViewAccessibility")
class SignPage(private val a: FileActivity, private val f: File, private val pw: String?, private val r: PageRenderer, private var at: Int, private val count: Int) : Screen {
    override val title = "Sign"; private val file = File(a.filesDir, "signature.png"); private var sign: Bitmap? = null; private var pic: Bitmap? = null; private val foot = hbox(a); private val paper = Paper(); override val view: View = vbox(a).apply { addView(paper, LinearLayout.LayoutParams(-1, 0, 1f)); addView(foot) }
    private inner class Paper : View(a) { val box = RectF(); val s = RectF(0.55f, 0.75f, 0.9f, 0.85f); private var lx = 0f; private var ly = 0f; private var size = false; private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        fun fit() { val g = sign ?: return; val b = pic ?: return; val w = 0.35f; val h = w * b.width / b.height * g.height / g.width; s.set(0.55f, 0.78f - h, 0.55f + w, 0.78f); invalidate() }
        override fun onDraw(c: Canvas) { val b = pic ?: return; val m = Ui.dp(a, 12).toFloat(); val k = min((width - 2 * m) / b.width, (height - 2 * m) / b.height); box.set((width - b.width * k) / 2, (height - b.height * k) / 2, (width + b.width * k) / 2, (height + b.height * k) / 2); p.style = Paint.Style.FILL; c.drawBitmap(b, null, box, p); val g = sign ?: return; val q = on(); c.drawBitmap(g, null, q, p); p.style = Paint.Style.STROKE; p.strokeWidth = Ui.dp(a, 1) + 1f; p.color = Ui.accent; c.drawRect(q, p); p.style = Paint.Style.FILL; c.drawCircle(q.right, q.bottom, Ui.dp(a, 9).toFloat(), p); p.color = Color.BLACK }
        private fun on() = RectF(box.left + s.left * box.width(), box.top + s.top * box.height(), box.left + s.right * box.width(), box.top + s.bottom * box.height())
        override fun onTouchEvent(e: MotionEvent): Boolean { if (sign == null || box.isEmpty) return true; val q = on(); when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { lx = e.x; ly = e.y; val t = Ui.dp(a, 30); size = abs(e.x - q.right) < t && abs(e.y - q.bottom) < t }
            MotionEvent.ACTION_MOVE -> { val dx = (e.x - lx) / box.width(); val dy = (e.y - ly) / box.height(); if (size) { val r = s.height() / s.width(); val w = (s.width() + dx).coerceIn(0.06f, min(1f - s.left, (1f - s.top) / r)); s.right = s.left + w; s.bottom = s.top + w * r } else s.offset(dx.coerceIn(-s.left, 1 - s.right), dy.coerceIn(-s.top, 1 - s.bottom)); lx = e.x; ly = e.y; invalidate() } }; return true } }
    private fun load() { val i = at; bg { val b = r.render(i, 1400); ui { if (i == at) { pic = b; paper.invalidate() } } }; foot.removeAllViews(); val q = Ui.dp(a, 14); foot.setPadding(q, Ui.dp(a, 6), q, a.bottomInset + Ui.dp(a, 10)); fun c(s: String, on: Boolean = false, f: () -> Unit) = foot.addView(Ui.chip(a, s, on) { f() })
        if (at > 0) c("‹") { at--; load() }; foot.addView(Ui.label(a, "Page ${at + 1} of $count", 13.5f, Ui.text).apply { setPadding(0, 0, Ui.dp(a, 8), 0) }); if (at < count - 1) c("›") { at++; load() }; foot.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f)); c(if (sign == null) "Draw a signature" else "Draw a new one", sign == null) { pad() } }
    override fun start() { if (sign == null && file.isFile) { sign = android.graphics.BitmapFactory.decodeFile(file.path); } ; load(); if (sign == null) pad() else paper.post { paper.fit() } }
    private fun pad() { val s = Sheet(a, "Draw your signature"); val lines = ArrayList<ArrayList<PointF>>(); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; strokeWidth = Ui.dp(a, 3).toFloat(); color = 0xFF16244F.toInt() }
        fun path() = Path().apply { for (l in lines) { moveTo(l[0].x, l[0].y); for (i in 1 until l.size) quadTo(l[i - 1].x, l[i - 1].y, (l[i - 1].x + l[i].x) / 2, (l[i - 1].y + l[i].y) / 2); lineTo(l.last().x + 0.1f, l.last().y) } }
        val v = object : View(a) { override fun onDraw(c: Canvas) = c.drawPath(path(), p); override fun onTouchEvent(e: MotionEvent): Boolean { parent.requestDisallowInterceptTouchEvent(true); if (e.actionMasked == MotionEvent.ACTION_DOWN) lines += arrayListOf(PointF(e.x, e.y)) else if (e.actionMasked == MotionEvent.ACTION_MOVE) { for (i in 0 until e.historySize) lines.last() += PointF(e.getHistoricalX(i), e.getHistoricalY(i)); lines.last() += PointF(e.x, e.y) }; invalidate(); return true } }; v.background = Ui.roundBg(a, Color.WHITE, 18); s.box.addView(v, LinearLayout.LayoutParams(-1, Ui.dp(a, 190)).apply { bottomMargin = Ui.dp(a, 8) })
        s.box.addView(Ui.chip(a, "Clear", false) { lines.clear(); v.invalidate() }); s.buttons("Use it") { if (lines.isEmpty()) false else { val b = RectF(); path().computeBounds(b, true); val m = p.strokeWidth * 2; b.inset(-m, -m); val k = 3f; val o = Bitmap.createBitmap(max(1, (b.width() * k).toInt()), max(1, (b.height() * k).toInt()), Bitmap.Config.ARGB_8888); Canvas(o).apply { scale(k, k); translate(-b.left, -b.top); drawPath(path(), p) }; sign = o; bg { FileOutputStream(file).use { o.compress(Bitmap.CompressFormat.PNG, 100, it) } }; load(); paper.fit(); true } }; s.show() }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "check", "Save", Ui.accent) { val g = sign; if (g == null) { pad(); return@NamedBtn }; val q = RectF(paper.s); val i = at; val app = a.applicationContext; busy(a, "Saving", { _ -> Docs.make(app, f.nameWithoutExtension + " signed") { Pdf.stamp(f, pw, i, g, Place(q.left, q.top, q.width(), q.height()), it) } }) { a.toast("Saved as a new PDF"); FileActivity.open(a, it); if (a.page === this) a.pop() } }) }
}

/** Words to read, to search in and to copy. */
class TextPage(private val a: FileActivity, private val load: ((String) -> Unit) -> String) : Screen {
    private val box = vbox(a); override val view: View = box; private val list = RecyclerView(a); private val say = Ui.label(a, "Reading…", 14f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(Ui.dp(a, 30), Ui.dp(a, 40), Ui.dp(a, 30), 0) }; private var all = ""; private var parts: List<String> = emptyList(); private var begun = false; private var size = Api.sp.getFloat("text_size", 15.5f); private var hits: List<Int> = emptyList(); private var hit = 0; private var q = ""
    private val bar = hbox(a).apply { visibility = View.GONE; val m = Ui.dp(a, 14); setPadding(m, 0, m, Ui.dp(a, 6)) }; private val field = edit(a, "Find in this text"); private val count = Ui.label(a, "", 12.5f, Ui.muted)
    private class H(val t: TextView) : RecyclerView.ViewHolder(t)
    private val ad = object : RecyclerView.Adapter<H>() { override fun getItemCount() = parts.size; override fun onCreateViewHolder(p: ViewGroup, t: Int) = H(TextView(a).apply { setTextColor(Ui.text); setLineSpacing(0f, 1.3f); setTextIsSelectable(true); layoutParams = RecyclerView.LayoutParams(-1, -2) })
        override fun onBindViewHolder(h: H, i: Int) { h.t.textSize = size; val s = parts[i]; if (q.isEmpty()) h.t.text = s else h.t.text = SpannableString(s).apply { var k = s.indexOf(q, 0, true); while (k >= 0) { setSpan(BackgroundColorSpan(if (Ui.dark) 0x88B58900.toInt() else 0xFFFFE27A.toInt()), k, k + q.length, 0); k = s.indexOf(q, k + q.length, true) } } } }
    init { bar.addView(field, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(a, 10) }); bar.addView(count); bar.addView(Ui.chip(a, "Next", true) { if (hits.isNotEmpty()) { hit = (hit + 1) % hits.size; go() } }.apply { (layoutParams as LinearLayout.LayoutParams).marginStart = Ui.dp(a, 10) }); box.addView(bar); box.addView(say); box.addView(list, LinearLayout.LayoutParams(-1, 0, 1f)); list.layoutManager = LinearLayoutManager(a); list.adapter = ad; val p = Ui.dp(a, 20); list.setPadding(p, Ui.dp(a, 6), p, a.bottomInset + Ui.dp(a, 60)); list.clipToPadding = false; list.itemAnimator = null
        field.addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun afterTextChanged(s: android.text.Editable?) { q = s.toString().trim(); hits = if (q.length < 2) emptyList() else parts.indices.filter { parts[it].contains(q, true) }; if (q.length < 2) q = ""; hit = 0; ad.notifyDataSetChanged(); go() } }) }
    private fun go() { count.text = if (q.isEmpty()) "" else if (hits.isEmpty()) "Not found" else "${hit + 1} of ${hits.size}"; hits.getOrNull(hit)?.let { (list.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(it, Ui.dp(a, 60)) } }
    override fun start() { if (begun) return; begun = true; bg { val t = try { load { s -> ui { say.text = s } } } catch (_: Throwable) { null }; val l = if (t.isNullOrEmpty()) emptyList() else { val o = ArrayList<String>(); val b = StringBuilder(); for (x in t.split("\n")) { for (y in if (x.length > 3000) x.chunked(3000) else listOf(x)) { if (b.isNotEmpty()) b.append('\n'); b.append(y); if (b.length > 1500) { o += b.toString(); b.setLength(0) } } }; if (b.isNotEmpty()) o += b.toString(); o }; ui { all = t ?: ""; parts = l; say.visibility = if (l.isEmpty()) View.VISIBLE else View.GONE; say.text = if (t == null) "This file cannot be read" else "There is no text in it"; ad.notifyDataSetChanged() } } }
    override fun onBack(): Boolean { if (bar.visibility == View.VISIBLE) { bar.visibility = View.GONE; field.setText(""); a.hideKeys(); return true }; return false }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "search", "Find") { bar.visibility = View.VISIBLE; field.requestFocus(); a.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(field, 0) }); box.addView(NamedBtn(a, "clone", "Copy") { if (all.isNotEmpty()) { if (all.length > 400_000) a.toast("This text is too long to copy at once. Hold on a part to choose it.") else copyText(a, all) } })
        box.addView(NamedBtn(a, "dots", "More") { Sheet(a, "Text").apply { row("plus", "Bigger letters") { zoom(1.5f) }; row("squeeze", "Smaller letters") { zoom(-1.5f) }; row("send", "Share the file") { Docs.share(a, a.file) }; if (!a.private && all.isNotEmpty() && all.length < 100_000) row("doc", "Save as a note") { Notes.open.all().add(Note(System.currentTimeMillis(), a.file.nameWithoutExtension, lines = arrayListOf(Line(all)))); Notes.open.later { a.toast(if (it) "It is in Notes" else "It could not be saved") } } }.show() }) }
    private fun zoom(d: Float) { size = (size + d).coerceIn(11f, 30f); Api.sp.edit().putFloat("text_size", size).apply(); ad.notifyDataSetChanged() }
}
