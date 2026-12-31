package com.shad.photosearch

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File

/** Files of any other app or folder: what they are, and one sheet with everything Gallery can do with them. */
object Arrive {
    class One(val uri: Uri, val name: String, val size: Long, val mime: String) {
        val image get() = mime.startsWith("image/"); val video get() = mime.startsWith("video/"); val sound get() = mime.startsWith("audio/") || mime == "application/ogg"; val doc get() = Docs.kindOf(mime) > 0 || Docs.kind(File(name)) > 0
        fun media() = Media().also { m -> m.uri = uri; m.mime = mime; m.video = video; m.name = name; m.size = size; m.id = -1 } }
    private fun String.real() = isNotEmpty() && '*' !in this && this != "application/octet-stream"
    /** asks the other app for name, size and kind; [said] is the kind it named itself */
    fun of(c: Context, u: Uri, said: String? = null): One { var n = u.lastPathSegment?.substringAfterLast('/') ?: ""; var z = 0L
        if (u.scheme == "file") z = u.path?.let { File(it).length() } ?: 0 else try { c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { q -> if (q.moveToFirst()) { n = q.getString(0) ?: n; z = q.getLong(1) } } } catch (_: Exception) { }
        val own = try { c.contentResolver.getType(u) } catch (_: Exception) { null } ?: ""; val t = said ?: ""
        val m = if (own.real()) own else if (t.real()) t else MimeTypeMap.getSingleton().getMimeTypeFromExtension(n.substringAfterLast('.', "").lowercase()) ?: own.ifEmpty { t }.ifEmpty { "application/octet-stream" }
        return One(u, n.ifEmpty { "File" }, z, m) }
    @Suppress("DEPRECATION") fun uris(i: Intent): List<Uri> { val l = when (i.action) { Intent.ACTION_SEND -> listOfNotNull(i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)); Intent.ACTION_SEND_MULTIPLE -> i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.filterNotNull() ?: emptyList(); else -> emptyList() }
        return l.ifEmpty { i.clipData?.let { c -> (0 until c.itemCount).mapNotNull { c.getItemAt(it).uri } } ?: emptyList() } }

    // ── the sheet ──
    /** [open]: also View, Play, Edit and Save; [left]: a page of Gallery is shown over the sheet and the owner comes back to it */
    fun sheet(a: Activity, l: List<One>, open: Boolean, left: () -> Unit = {}): Sheet { val s = Sheet(a, if (l.size == 1) l[0].name else n(l.size, "file"), l.sumOf { it.size }.let { if (it > 0) Tools.size(it) else "" }); val see = l.filter { it.image || it.video }; val songs = l.filter { it.sound }; val one = l.singleOrNull()
        if (open) { val o = ArrayList<Sheet.Do>()
            if (see.size == l.size && one?.video != true) o += Sheet.Do("image", "View") { left(); view(a, see) } else if (one != null && one.doc && !one.sound) o += Sheet.Do("doc", "View") { left(); show(a, one, FileActivity::class.java) }
            if (one?.video == true) o += Sheet.Do("play", "Play") { left(); show(a, one, ViewerActivity::class.java) } else if (songs.isNotEmpty() && songs.size == l.size) o += Sheet.Do("play", "Play") { left(); play(a, songs) }
            if (one?.image == true) o += Sheet.Do("edit", "Edit") { left(); PhotoEditor.open(a, one.uri) }
            o += Sheet.Do("download", "Save", "In Gallery") { files(a, l) { f -> save(a, f) } }; s.part("Open", Boxes.ink("Photo"), o) }
        val to = arrayListOf(Sheet.Do("hotspot", "Nearby", "Phone or computer") { files(a, l) { f -> Near.open(a, f) } })
        if (Mac.on) to.add(0, Sheet.Do("mac", "MacBook", "Straight to it") { files(a, l) { f -> Near.open(a, f, true) } })
        if (see.size == l.size) to += Sheet.Do("cloud", "Google Photos") { files(a, l) { f -> SendOut.go(a, f.map { uri(a, it) }, kind(f), Act.PHOTOS, "Google Photos is not on this phone") } }
        to += Sheet.Do("upload", "Drive") { files(a, l) { f -> if (Drive.send(a, f.map { Drive.of(a, it) }) && f.size > Drive.MOST) android.widget.Toast.makeText(a, "Drive takes ${Drive.MOST} at a time, the first ones go now", android.widget.Toast.LENGTH_LONG).show() } }
        to += Sheet.Do("secure", SendOut.SECURE, SendOut.SAMSUNG) { files(a, l) { f -> SendOut.go(a, f.map { uri(a, it) }, kind(f)) } }
        to += Sheet.Do("share", "Other apps") { files(a, l) { f -> SendOut.go(a, f.map { uri(a, it) }, kind(f)) } }
        s.part("Send", Ui.accent, to); return s }
    /** only the ways to send, for a page that shows a file of another app */
    fun send(a: Activity, vararg u: Uri, mime: String? = null) { val app = a.applicationContext; bg { val l = u.map { of(app, it, mime) }; ui { if (!a.isDestroyed) sheet(a, l, false).show() } } }

    // ── View and Play ──
    private fun show(a: Activity, x: One, page: Class<*>) = a.startActivity(Intent(a, page).setDataAndType(x.uri, x.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    private fun view(a: Activity, l: List<One>) { if (l.size == 1) { show(a, l[0], ViewerActivity::class.java); return }; Viewing.list = l.map { it.media() }; Viewing.kind = Viewing.OUTSIDE; Viewing.spot = null; Viewing.secret = false; Viewing.show = false; a.startActivity(Intent(a, ViewerActivity::class.java)) }
    private fun play(a: Activity, l: List<One>) = a.startActivity(Intent(a, SongActivity::class.java).setDataAndType(l[0].uri, l[0].mime).apply { if (l.size > 1) putParcelableArrayListExtra("more", ArrayList(l.drop(1).map { it.uri })) }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))

    // ── real files ──
    private fun uri(c: Context, f: File): Uri = Docs.uri(c, f)
    private fun kind(l: List<File>) = SendOut.kind(l.map { Docs.mime(it) })
    /** Gets them as files, one after the other and never whole in memory, so size and number do not matter; then goes on. A file this app may read stays where it is, any other is copied. */
    private fun files(a: Activity, l: List<One>, then: (List<File>) -> Unit) { val app = a.applicationContext
        busy(a, if (l.size == 1) "Getting the file" else "Getting ${l.size} files", { say -> val into = File(app.cacheDir, "shared"); if (!Near.busy) into.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 3_600_000) it.deleteRecursively() }
            val dir = File(into, "${System.nanoTime()}"); val f = l.mapIndexedNotNull { k, x -> if (l.size > 1) say("${k + 1} of ${l.size}"); file(app, x, File(dir, "$k")) }; if (f.isEmpty()) error(if (l.sumOf { it.size } > app.cacheDir.usableSpace) "There is not enough free space for a copy" else "It cannot be read"); f }) { f -> if (f.size < l.size) android.widget.Toast.makeText(app, "${l.size - f.size} of ${l.size} cannot be read", android.widget.Toast.LENGTH_LONG).show(); then(f) } }
    fun file(c: Context, x: One, dir: File): File? { var to: File? = null; return try { var path: String? = if (x.uri.scheme == "file") x.uri.path else null
        if (x.uri.authority == "media") c.contentResolver.query(x.uri, arrayOf("_data"), null, null, null)?.use { q -> if (q.moveToFirst()) path = q.getString(0) }
        path?.let { File(it) }?.takeIf { Near.may(it) } ?: File(dir.apply { mkdirs() }, named(x)).also { o -> to = o; c.contentResolver.openInputStream(x.uri)!!.use { i -> o.outputStream().use { i.copyTo(it, 1 shl 16) } } } } catch (_: Exception) { to?.delete(); null } }
    /** a name with its ending, so that the next app knows what it gets */
    private fun named(x: One): String { val n = Inbox.clean(x.name); return if ('.' in n) n else MimeTypeMap.getSingleton().getExtensionFromMimeType(x.mime)?.let { "$n.$it" } ?: n }
    private fun save(a: Activity, l: List<File>) { val app = a.applicationContext; busy(a, "Saving", { say -> var k = 0; for (f in l) { if (f.path.startsWith(app.cacheDir.path)) Take.save(app, f, f.name, 0); say("${++k} of ${l.size}") }; k }) { k -> Lib.load(app, true); android.widget.Toast.makeText(app, "${n(k, "file")} saved in Gallery", android.widget.Toast.LENGTH_SHORT).show(); (a as? ShareInActivity)?.finish() } }
}

/** "Gallery" in the share list of every other app: a clear window with the sheet of [Arrive] in it. */
class ShareInActivity : Activity() { private var went = false; private var again = false; private var l: List<Arrive.One> = emptyList()
    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); super.onCreate(b); val app = applicationContext; val u = Arrive.uris(intent)
        if (u.isEmpty()) { val t = intent.getStringExtra(Intent.EXTRA_TEXT) ?: ""; if (Links.address(t) != null) startActivity(Intent(this, LinkActivity::class.java).putExtra(Intent.EXTRA_TEXT, t)) else android.widget.Toast.makeText(app, "There is no file in it", android.widget.Toast.LENGTH_LONG).show(); finish(); return }
        val t = intent.type; bg { val x = u.map { Arrive.of(app, it, t) }; ui { if (!isDestroyed) { l = x; sheet() } } } }
    private fun sheet() { var chosen = false; Arrive.sheet(this, l, true) { chosen = true; again = true }.apply { did = { chosen = true }; d.setOnDismissListener { if (!chosen) finish() } }.show() }
    override fun startActivity(i: Intent, o: Bundle?) { super.startActivity(i, o); went = true }
    /** back from a page of Gallery the sheet stands there again; back from sending, the other app does */
    override fun onResume() { super.onResume(); if (!went) return; went = false; if (again) { again = false; sheet() } else if (!SendOut.more) finish() }
    /** nothing is open any more: a touch goes back to the other app */
    override fun onTouchEvent(e: android.view.MotionEvent?): Boolean { if (e?.actionMasked == android.view.MotionEvent.ACTION_UP) finish(); return true }
}
