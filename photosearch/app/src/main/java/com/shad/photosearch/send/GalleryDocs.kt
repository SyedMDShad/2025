package com.shad.photosearch

import android.content.ContentUris
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Point
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.content.res.AssetFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.provider.MediaStore
import android.util.Size
import com.shad.syed.core.*
import java.io.FileNotFoundException

/**
 * Gallery as a place in the phone's own page for choosing files, so that a browser or another app that opens that page finds the pictures, videos and sounds here too.
 * Read only. Locked albums, hidden files and what Sensitive keeps out of sight are not in it, and nothing at all while the whole app is locked.
 */
class GalleryDocs : DocumentsProvider() {
    private companion object { const val ROOT = "gallery"; const val TOP = "top"; const val NEW = "new"; const val SOUNDS = "sounds"
        val ROOTS = arrayOf(Root.COLUMN_ROOT_ID, Root.COLUMN_MIME_TYPES, Root.COLUMN_FLAGS, Root.COLUMN_ICON, Root.COLUMN_TITLE, Root.COLUMN_DOCUMENT_ID)
        val DOCS = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS, Document.COLUMN_SIZE) }
    private val app get() = context!!.applicationContext
    private val shut: Boolean get() { Api.init(app); return Lock.app }
    override fun onCreate() = true
    /** newest first */
    private fun all(): List<Media> { if (shut || !Indexer.allowed(app)) return emptyList(); if (Lib.ready) return Lib.open(); val l = Media.load(app.contentResolver, false).asReversed(); Sens.early(app, l); val veil = Sens.veil; return l.filter { !Opt.locked(it.bucket.toString()) && it.id !in veil } }

    override fun queryRoots(p: Array<String>?): Cursor { val c = MatrixCursor(p ?: ROOTS); if (!shut) c.newRow().add(Root.COLUMN_ROOT_ID, ROOT).add(Root.COLUMN_MIME_TYPES, "image/*\nvideo/*\naudio/*").add(Root.COLUMN_FLAGS, Root.FLAG_LOCAL_ONLY or Root.FLAG_SUPPORTS_RECENTS or Root.FLAG_SUPPORTS_SEARCH).add(Root.COLUMN_ICON, R.mipmap.ic_3).add(Root.COLUMN_TITLE, "Gallery").add(Root.COLUMN_DOCUMENT_ID, TOP); return c }
    private fun MatrixCursor.dir(id: String, name: String, at: Long = 0) = newRow().add(Document.COLUMN_DOCUMENT_ID, id).add(Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR).add(Document.COLUMN_DISPLAY_NAME, name).add(Document.COLUMN_LAST_MODIFIED, at.takeIf { it > 0 }).add(Document.COLUMN_FLAGS, Document.FLAG_DIR_PREFERS_GRID or Document.FLAG_DIR_PREFERS_LAST_MODIFIED)
    private fun MatrixCursor.pic(m: Media) = newRow().add(Document.COLUMN_DOCUMENT_ID, (if (m.video) "v:" else "i:") + m.id).add(Document.COLUMN_MIME_TYPE, m.mime).add(Document.COLUMN_DISPLAY_NAME, m.name).add(Document.COLUMN_LAST_MODIFIED, m.taken).add(Document.COLUMN_FLAGS, Document.FLAG_SUPPORTS_THUMBNAIL).add(Document.COLUMN_SIZE, m.size)
    private fun MatrixCursor.sound(s: Song) = newRow().add(Document.COLUMN_DOCUMENT_ID, "s:" + s.id).add(Document.COLUMN_MIME_TYPE, app.contentResolver.getType(s.uri) ?: "audio/mpeg").add(Document.COLUMN_DISPLAY_NAME, s.path.substringAfterLast('/').ifEmpty { s.name }).add(Document.COLUMN_LAST_MODIFIED, s.time).add(Document.COLUMN_FLAGS, 0).add(Document.COLUMN_SIZE, s.size)
    private fun uri(id: String): Uri { val n = id.substring(2).toLongOrNull() ?: throw FileNotFoundException(id); return ContentUris.withAppendedId(when (id.take(2)) { "v:" -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL); "s:" -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL); "i:" -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL); else -> throw FileNotFoundException(id) }, n) }
    /** another app holds only what was chosen for it; the number of a file in a locked album or a veiled one opens nothing */
    private fun may(id: String): Media? { val n = id.substring(2).toLongOrNull() ?: throw FileNotFoundException(id); return all().firstOrNull { it.id == n } ?: throw FileNotFoundException(id) }

    override fun queryDocument(id: String, p: Array<String>?): Cursor { val c = MatrixCursor(p ?: DOCS); when { id == TOP -> c.dir(TOP, "Gallery"); id == NEW -> c.dir(NEW, "Recent"); id == SOUNDS -> c.dir(SOUNDS, "Sounds"); id.startsWith("a:") -> c.dir(id, all().firstOrNull { it.bucket.toString() == id.substring(2) }?.album ?: "Album"); id.startsWith("s:") -> c.sound(Song.all(app).firstOrNull { "s:${it.id}" == id } ?: throw FileNotFoundException(id)); else -> c.pic(may(id)!!) }; return c }
    override fun queryChildDocuments(id: String, p: Array<String>?, order: String?): Cursor { val c = MatrixCursor(p ?: DOCS); if (shut) return c
        when { id == TOP -> { val l = all(); c.dir(NEW, "Recent", l.firstOrNull()?.taken ?: 0); for ((k, v) in l.groupBy { it.bucket }) c.dir("a:$k", v[0].album, v[0].taken); c.dir(SOUNDS, "Sounds") }
            id == NEW -> all().take(600).forEach { c.pic(it) }; id == SOUNDS -> Song.all(app).take(3000).forEach { c.sound(it) }; id.startsWith("a:") -> { val k = id.substring(2); all().filter { it.bucket.toString() == k }.forEach { c.pic(it) } } }; return c }
    override fun queryRecentDocuments(root: String, p: Array<String>?): Cursor = MatrixCursor(p ?: DOCS).also { c -> all().take(64).forEach { c.pic(it) } }
    override fun querySearchDocuments(root: String, q: String, p: Array<String>?): Cursor = MatrixCursor(p ?: DOCS).also { c -> if (!shut) { all().filter { it.name.contains(q, true) || it.album.contains(q, true) }.take(300).forEach { c.pic(it) }; Song.all(app).filter { it.name.contains(q, true) }.take(100).forEach { c.sound(it) } } }
    override fun getDocumentType(id: String): String = if (id == TOP || id == NEW || id == SOUNDS || id.startsWith("a:")) Document.MIME_TYPE_DIR else app.contentResolver.getType(uri(id)) ?: "application/octet-stream"
    override fun openDocument(id: String, mode: String, stop: CancellationSignal?): ParcelFileDescriptor { if (mode != "r") throw FileNotFoundException("read only"); if (!id.startsWith("s:")) may(id); return app.contentResolver.openFileDescriptor(uri(id), "r", stop) ?: throw FileNotFoundException(id) }
    override fun openDocumentThumbnail(id: String, size: Point, stop: CancellationSignal?): AssetFileDescriptor { may(id); val b = app.contentResolver.loadThumbnail(uri(id), Size(size.x.coerceIn(64, 1024), size.y.coerceIn(64, 1024)), stop); val p = ParcelFileDescriptor.createReliablePipe()
        Thread { try { ParcelFileDescriptor.AutoCloseOutputStream(p[1]).use { b.compress(Bitmap.CompressFormat.JPEG, 85, it) } } catch (_: Exception) { } }.start(); return AssetFileDescriptor(p[0], 0, AssetFileDescriptor.UNKNOWN_LENGTH) }
}
