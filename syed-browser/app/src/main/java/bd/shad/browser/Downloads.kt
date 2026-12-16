package bd.shad.browser

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap

data class DlStatus(val state: Int, val done: Long, val total: Long)

/**
 * Downloads go to the phone's Downloads folder, inside "SYED Browser".
 * Normal links use Android's own download manager (works in the background, with your VPN on),
 * and files made inside a page (blob: and data: links) are saved straight from the page.
 */
object Downloads {
    const val FOLDER = "SYED Browser"
    const val RUNNING = 0; const val DONE = 1; const val FAILED = 2; const val PAUSED = 3

    fun ask(tab: Tab, url: String, ua: String, cd: String?, mime: String?, size: Long) {
        val name = cleanName(URLUtil.guessFileName(url, cd, mime))
        val m = mime?.takeIf { it.isNotBlank() && it != "application/octet-stream" } ?: guessMime(name)
        val a = DlAsk(tab, url, ua, m, size, name, tab.webView?.url ?: "")
        if (Browser.prefs.askDownload) Browser.dlAsk = a else start(a)
    }

    /** A link chosen from a long press or from the media list. */
    fun askLink(tab: Tab, url: String) {
        val name = cleanName(URLUtil.guessFileName(url, null, null))
        Browser.dlAsk = DlAsk(tab, url, tab.webView?.settings?.userAgentString ?: "", guessMime(name), -1, name, tab.webView?.url ?: "")
    }

    fun guessMime(name: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

    fun cleanName(n: String): String = n.replace(Regex("[\\\\/:*?\"<>|\\n\\r]"), "_").trim().ifEmpty { "download" }.take(120)

    fun start(a: DlAsk, nameOverride: String? = null) {
        val ctx = Browser.app
        val name = cleanName(nameOverride ?: a.name)
        when {
            a.url.startsWith("blob:") -> {
                val id = System.nanoTime().toString()
                pendingNames[id] = name
                a.tab.webView?.evaluateJavascript(Scripts.blob(a.url, name, a.mime, id), null)
                Browser.toast("Saving $name")
            }
            a.url.startsWith("data:") -> saveData(ctx, a.url, name, a.mime)
            a.url.startsWith("http://") || a.url.startsWith("https://") -> {
                try {
                    val r = DownloadManager.Request(Uri.parse(a.url))
                    Incognito.cookies(a.tab.incognito).getCookie(a.url)?.let { r.addRequestHeader("Cookie", it) }
                    if (a.ua.isNotEmpty()) r.addRequestHeader("User-Agent", a.ua)
                    if (a.referer.startsWith("http")) r.addRequestHeader("Referer", a.referer)
                    r.setMimeType(a.mime)
                    r.setTitle(name)
                    r.setDescription("SYED Browser")
                    r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "$FOLDER/$name")
                    val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    val id = dm.enqueue(r)
                    Browser.db.addDownload(id, name, a.url, "", a.mime, a.size)
                    Browser.dataVersion++
                    Browser.toast("Downloading $name")
                } catch (e: Exception) {
                    Log.w("SyedBrowser", "download: $e")
                    Browser.toast("This file can't be downloaded")
                }
            }
            else -> Browser.toast("This file can't be downloaded")
        }
    }

    private fun newFile(ctx: Context, name: String, mime: String): Uri? {
        val v = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        return ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)
    }

    private fun finish(ctx: Context, uri: Uri) {
        ctx.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
    }

    private fun saveData(ctx: Context, url: String, name: String, mime: String) {
        try {
            val comma = url.indexOf(',')
            val meta = url.substring(5, comma)
            val bytes = if (meta.endsWith(";base64")) Base64.decode(url.substring(comma + 1), Base64.DEFAULT)
            else Uri.decode(url.substring(comma + 1)).toByteArray()
            val m = meta.substringBefore(';').ifEmpty { mime }
            val uri = newFile(ctx, name, m) ?: error("no file")
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            finish(ctx, uri)
            Browser.db.addDownload(-1, name, "data:", uri.toString(), m, bytes.size.toLong())
            Browser.dataVersion++
            Browser.toast("Saved $name")
        } catch (e: Exception) {
            Browser.toast("This file can't be saved")
        }
    }

    // ---------- files built inside the page (blob:), sent over in pieces
    private class BlobFile(val uri: Uri, val out: OutputStream, val name: String, val mime: String, var size: Long = 0)
    private val blobs = ConcurrentHashMap<String, BlobFile>()
    private val pendingNames = ConcurrentHashMap<String, String>()

    fun blobStart(id: String, name: String, mime: String, size: Long) {
        val ctx = Browser.app
        val n = cleanName(pendingNames.remove(id) ?: name)
        try {
            val uri = newFile(ctx, n, mime.ifBlank { guessMime(n) }) ?: error("no file")
            val out = ctx.contentResolver.openOutputStream(uri) ?: error("no stream")
            blobs[id] = BlobFile(uri, out, n, mime.ifBlank { guessMime(n) })
        } catch (e: Exception) {
            Browser.handler.post { Browser.toast("This file can't be saved") }
        }
    }

    fun blobChunk(id: String, b64: String) {
        val f = blobs[id] ?: return
        try { val bytes = Base64.decode(b64, Base64.DEFAULT); f.out.write(bytes); f.size += bytes.size } catch (e: Exception) { blobFail(id) }
    }

    fun blobEnd(id: String) {
        val f = blobs.remove(id) ?: return
        try { f.out.close() } catch (_: Exception) {}
        finish(Browser.app, f.uri)
        Browser.handler.post {
            Browser.db.addDownload(-1, f.name, "blob:", f.uri.toString(), f.mime, f.size)
            Browser.dataVersion++
            Browser.toast("Saved ${f.name}")
        }
    }

    fun blobFail(id: String) {
        val f = blobs.remove(id)
        if (f != null) { try { f.out.close() } catch (_: Exception) {}; try { Browser.app.contentResolver.delete(f.uri, null, null) } catch (_: Exception) {} }
        Browser.handler.post { Browser.toast("This file can't be saved") }
    }

    // ---------- list screen helpers
    fun status(ctx: Context, d: Dl): DlStatus {
        if (d.dmId < 0) return DlStatus(DONE, d.size, d.size)
        val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.query(DownloadManager.Query().setFilterById(d.dmId))?.use { c ->
            if (c.moveToFirst()) {
                val st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                val s = when (st) {
                    DownloadManager.STATUS_SUCCESSFUL -> DONE
                    DownloadManager.STATUS_FAILED -> FAILED
                    DownloadManager.STATUS_PAUSED -> PAUSED
                    else -> RUNNING
                }
                return DlStatus(s, done, total)
            }
        }
        return DlStatus(FAILED, 0, d.size)
    }

    private fun uriOf(ctx: Context, d: Dl): Uri? = if (d.dmId < 0) Uri.parse(d.uri) else
        (ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).getUriForDownloadedFile(d.dmId)

    fun open(ctx: Context, d: Dl) {
        val uri = uriOf(ctx, d) ?: run { Browser.toast("The file is not there any more"); return }
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, d.mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) { Browser.toast("No app on this phone can open this file") }
    }

    fun share(ctx: Context, d: Dl) {
        val uri = uriOf(ctx, d) ?: return
        try {
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(d.mime).putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share file").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {}
    }

    /** Deletes the file from the phone and the row from the list. */
    fun delete(ctx: Context, d: Dl) {
        try {
            if (d.dmId >= 0) (ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).remove(d.dmId)
            else ctx.contentResolver.delete(Uri.parse(d.uri), null, null)
        } catch (_: Exception) {}
        Browser.db.deleteDownload(d.id)
        Browser.dataVersion++
    }
}
