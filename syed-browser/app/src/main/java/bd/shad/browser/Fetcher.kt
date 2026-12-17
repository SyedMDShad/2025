package bd.shad.browser

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import android.util.Log
import android.webkit.URLUtil
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * The app's own downloader: pause, resume, speed, works in the background with a notification.
 * Files go to Downloads/SYED Browser. Rows use dm_id = ENGINE so older Android-download rows keep working.
 */
object Fetcher {
    const val ENGINE = -2L
    private const val UA_FALLBACK = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    class Job(val id: Long, val url: String, @Volatile var name: String, val mime: String, val uri: Uri,
              val cookie: String?, val ua: String, val referer: String) {
        @Volatile var done = 0L
        @Volatile var total = -1L
        @Volatile var speed = 0L          // bytes per second
        @Volatile var state = Downloads.RUNNING
        @Volatile var stop = false
        @Volatile var error = ""
        @Volatile var conn: HttpURLConnection? = null
        @Volatile var thread: Thread? = null
    }

    val jobs = ConcurrentHashMap<Long, Job>()
    var version by mutableIntStateOf(0)
        private set
    private fun bump() = Browser.handler.post { version++ }

    fun running(): List<Job> = jobs.values.filter { it.state == Downloads.RUNNING }

    /** Starts a new download. Returns false when the file can't be made. */
    fun add(url: String, name: String, mime: String, size: Long, cookie: String?, ua: String, referer: String): Boolean {
        val ctx = Browser.app
        val clean = Downloads.cleanName(name)
        val uri = newFile(ctx, clean, mime) ?: return false
        val id = Browser.db.addDownload(ENGINE, clean, url, uri.toString(), mime, size)
        Browser.db.setDownload(id, 0, size, Downloads.RUNNING)
        val j = Job(id, url, clean, mime, uri, cookie, ua.ifBlank { UA_FALLBACK }, referer)
        j.total = size
        jobs[id] = j
        launch(j)
        Browser.dataVersion++
        return true
    }

    fun pause(id: Long) {
        val j = jobs[id] ?: return
        j.stop = true
        Thread { try { j.conn?.disconnect() } catch (_: Exception) {} }.start()
    }

    fun resume(d: Dl) {
        val j = jobs[d.id] ?: Job(d.id, d.url, d.name, d.mime, Uri.parse(d.uri), Incognito.cookies(false).getCookie(d.url), UA_FALLBACK, "").also {
            it.done = d.done; it.total = d.size; jobs[d.id] = it
        }
        if (j.state == Downloads.RUNNING && !j.stop) return
        launch(j)
    }

    fun cancel(d: Dl) {
        jobs.remove(d.id)?.let { j -> j.stop = true; Thread { try { j.conn?.disconnect() } catch (_: Exception) {} }.start() }
        try { Browser.app.contentResolver.delete(Uri.parse(d.uri), null, null) } catch (_: Exception) {}
        Browser.db.deleteDownload(d.id)
        Browser.dataVersion++
        DownloadService.refresh()
    }

    private fun launch(j: Job) {
        j.stop = false; j.state = Downloads.RUNNING; j.error = ""
        DownloadService.ensure()
        if (j.thread?.isAlive != true) j.thread = Thread({ run(j) }, "syed-dl-${j.id}").also { it.start() }
        bump()
    }

    private fun run(j: Job) {
        var tries = 0
        while (true) {
            try {
                fetch(j)
                return
            } catch (e: IOException) {
                Log.w("SyedBrowser", "download ${j.id}: $e")
                if (jobs[j.id] !== j) return
                if (j.stop) { finishPaused(j); return }
                if (++tries > 4) { fail(j, "Network problem. Tap resume to try again."); return }
                Thread.sleep(1500L * tries)
            } catch (e: Exception) {
                Log.w("SyedBrowser", "download ${j.id} failed: $e")
                fail(j, "This file can't be downloaded"); return
            }
        }
    }

    private fun open(url: String, j: Job, from: Long): HttpURLConnection {
        var u = URL(url)
        repeat(8) {
            val c = u.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 20000; c.readTimeout = 30000
            c.setRequestProperty("User-Agent", j.ua)
            c.setRequestProperty("Accept-Encoding", "identity")
            j.cookie?.takeIf { it.isNotBlank() }?.let { c.setRequestProperty("Cookie", it) }
            if (j.referer.startsWith("http")) c.setRequestProperty("Referer", j.referer)
            if (from > 0) c.setRequestProperty("Range", "bytes=$from-")
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location") ?: throw IOException("redirect without place")
                c.disconnect()
                u = URL(u, loc)
                return@repeat
            }
            return c
        }
        throw IOException("too many redirects")
    }

    private fun fetch(j: Job) {
        val from = j.done
        val c = open(j.url, j, from)
        j.conn = c
        try {
            val code = c.responseCode
            if (code == 416 && from > 0 && j.total > 0 && from >= j.total) { complete(j); return }
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            val ranged = code == 206 && from > 0
            if (!ranged) j.done = 0
            val len = c.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
            j.total = if (len > 0) (if (ranged) from + len else len) else -1L
            Browser.app.contentResolver.openFileDescriptor(j.uri, "rw")?.use { pfd ->
                FileOutputStream(pfd.fileDescriptor).use { fos ->
                    val ch = fos.channel
                    if (!ranged) ch.truncate(0)
                    ch.position(j.done)
                    val buf = ByteArray(128 * 1024)
                    val input = c.inputStream
                    var mark = System.currentTimeMillis(); var markBytes = j.done; var saved = mark
                    while (true) {
                        if (j.stop) { finishPaused(j); return }
                        val n = input.read(buf)
                        if (n < 0) break
                        fos.write(buf, 0, n)
                        j.done += n
                        val now = System.currentTimeMillis()
                        if (now - mark >= 700) {
                            j.speed = (j.done - markBytes) * 1000 / (now - mark)
                            mark = now; markBytes = j.done
                            bump(); DownloadService.refresh()
                        }
                        if (now - saved > 3000) { Browser.db.setDownload(j.id, j.done, j.total, Downloads.RUNNING); saved = now }
                    }
                    fos.fd.sync()
                }
            } ?: throw IllegalStateException("no file")
            if (j.total > 0 && j.done < j.total) throw IOException("cut off at ${j.done} of ${j.total}")
            complete(j)
        } finally { j.conn = null; c.disconnect() }
    }

    private fun complete(j: Job) {
        j.state = Downloads.DONE; j.speed = 0
        if (j.total <= 0) j.total = j.done
        Browser.app.contentResolver.update(j.uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        Browser.db.setDownload(j.id, j.done, j.total, Downloads.DONE)
        jobs.remove(j.id)
        Browser.handler.post { Browser.dataVersion++; Browser.toast("Downloaded ${j.name}") }
        DownloadService.finished(j.name, j.uri, j.mime)
        bump(); DownloadService.refresh()
    }

    private fun finishPaused(j: Job) {
        if (jobs[j.id] !== j) return
        j.state = Downloads.PAUSED; j.speed = 0
        Browser.db.setDownload(j.id, j.done, j.total, Downloads.PAUSED)
        bump(); DownloadService.refresh()
    }

    private fun fail(j: Job, why: String) {
        j.state = Downloads.FAILED; j.speed = 0; j.error = why
        Browser.db.setDownload(j.id, j.done, j.total, Downloads.FAILED)
        bump(); DownloadService.refresh()
    }

    private fun newFile(ctx: Context, name: String, mime: String): Uri? = try {
        ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + Downloads.FOLDER)
            put(MediaStore.Downloads.IS_PENDING, 1)
        })
    } catch (e: Exception) { Log.w("SyedBrowser", "new file: $e"); null }

    /** Rows that were running when the app was closed come back as paused. */
    fun restore() {
        Thread {
            try {
                Browser.db.downloads().filter { it.dmId == ENGINE && it.state == Downloads.RUNNING && jobs[it.id] == null }
                    .forEach { Browser.db.setDownload(it.id, it.done, it.size, Downloads.PAUSED) }
                Browser.handler.post { Browser.dataVersion++ }
            } catch (_: Exception) {}
        }.start()
    }
}

/**
 * What a pasted link points to: a file to save straight away, or a web page with video files inside it.
 */
object Grabber {
    class Found(val url: String, val height: Int, val label: String, val stream: Boolean)
    class Result(val direct: Boolean, val name: String, val mime: String, val size: Long, val files: List<Found>, val message: String)

    private val MEDIA = Regex("""https?:(?:\\?/){2}[^"'\s<>()]+?\.(?:mp4|webm|m4v|mov|mkv|mp3|m4a|m3u8)(?:\?[^"'\s<>()]*)?""", RegexOption.IGNORE_CASE)
    private val ATTR = Regex("""<(?:video|source)[^>]+src\s*=\s*["']([^"']+)["'][^>]*>""", RegexOption.IGNORE_CASE)
    private val META = Regex("""<meta[^>]+(?:property|name)\s*=\s*["'](?:og:video(?::secure_url|:url)?|twitter:player:stream)["'][^>]*content\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val LD = Regex(""""contentUrl"\s*:\s*"([^"]+)"""")

    fun resolve(link: String): Result {
        val url = link.trim().let { if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it" }
        val host = try { Uri.parse(url).host ?: "" } catch (_: Exception) { "" }
        if (host.isEmpty()) return Result(false, "", "", -1, emptyList(), "This doesn't look like a web link")
        if (Media.protectedHost(host)) return Result(false, "", "", -1, emptyList(), "YouTube links are not supported")
        val c = URL(url).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = true
        c.connectTimeout = 15000; c.readTimeout = 20000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")
        Incognito.cookies(false).getCookie(url)?.let { c.setRequestProperty("Cookie", it) }
        try {
            val code = c.responseCode
            if (code !in 200..299) return Result(false, "", "", -1, emptyList(), "The site answered with an error ($code)")
            val type = (c.contentType ?: "").lowercase()
            val finalUrl = c.url.toString()
            if (Media.protectedHost(c.url.host ?: "")) return Result(false, "", "", -1, emptyList(), "YouTube links are not supported")
            if (!type.startsWith("text/html") && !type.startsWith("application/xhtml")) {
                val name = Downloads.cleanName(URLUtil.guessFileName(finalUrl, c.getHeaderField("Content-Disposition"), type.substringBefore(';')))
                val mime = type.substringBefore(';').trim().takeIf { it.isNotBlank() && it != "application/octet-stream" } ?: Downloads.guessMime(name)
                return Result(true, name, mime, c.contentLengthLong, listOf(Found(finalUrl, Media.guessHeight(finalUrl), "", false)), "")
            }
            val html = c.inputStream.bufferedReader().use { r ->
                val sb = StringBuilder(); val buf = CharArray(16384); var total = 0
                while (total < 3_000_000) { val n = r.read(buf); if (n < 0) break; sb.append(buf, 0, n); total += n }
                sb.toString()
            }
            val base = URL(finalUrl)
            val seen = LinkedHashMap<String, Found>()
            fun put(raw: String, label: String = "") {
                val u0 = raw.replace("\\/", "/").replace("&amp;", "&").trim()
                val u = try { URL(base, u0).toString() } catch (_: Exception) { return }
                if (!u.startsWith("http")) return
                val h = try { URL(u).host } catch (_: Exception) { return }
                if (Media.protectedHost(h)) return
                val stream = u.substringBefore('?').lowercase().let { it.endsWith(".m3u8") || it.endsWith(".mpd") }
                val q = maxOf(Media.guessHeight(u), Media.guessHeight(label))
                val old = seen[u]
                if (old == null || q > old.height) seen[u] = Found(u, q, label, stream)
            }
            META.findAll(html).forEach { put(it.groupValues[1]) }
            ATTR.findAll(html).forEach { m -> put(m.groupValues[1], Regex("""(?:label|size|res|title|data-quality)\s*=\s*["']([^"']+)""").find(m.value)?.groupValues?.get(1) ?: "") }
            LD.findAll(html).forEach { put(it.groupValues[1]) }
            MEDIA.findAll(html).forEach { put(it.value) }
            val list = seen.values.sortedWith(compareBy<Found> { it.stream }.thenByDescending { it.height }).take(20)
            if (list.none { !it.stream }) return Result(false, "", "", -1, list,
                if (list.isEmpty()) "No video file found on this page. Open it in the browser, play the video, then use Media in the menu."
                else "This video plays in small pieces (a stream), so it can't be saved as one file.")
            return Result(false, "", "", -1, list, "")
        } finally { c.disconnect() }
    }
}

/** Keeps downloads going when you leave the app, with one notification that shows progress and speed. */
class DownloadService : Service() {
    companion object {
        private const val CH = "downloads"
        private const val CH_DONE = "downloads_done"
        private const val ID = 4201
        @Volatile private var instance: DownloadService? = null
        private var lastPost = 0L

        fun ensure() {
            if (instance != null) { refresh(); return }
            val ctx = Browser.app
            try { androidx.core.content.ContextCompat.startForegroundService(ctx, Intent(ctx, DownloadService::class.java)) }
            catch (e: Exception) { Log.w("SyedBrowser", "download service: $e") }
        }

        fun refresh() {
            val s = instance ?: return
            Browser.handler.post { s.update() }
        }

        fun finished(name: String, uri: Uri, mime: String) {
            val ctx = Browser.app
            channels(ctx)
            val open = PendingIntent.getActivity(ctx, name.hashCode(), Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
            val n = Notification.Builder(ctx, CH_DONE).setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(name).setContentText("Download complete").setContentIntent(open).setAutoCancel(true).build()
            try { ctx.getSystemService(NotificationManager::class.java).notify(name.hashCode(), n) } catch (_: Exception) {}
        }

        private fun channels(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CH, "Downloads in progress", NotificationManager.IMPORTANCE_LOW))
            nm.createNotificationChannel(NotificationChannel(CH_DONE, "Finished downloads", NotificationManager.IMPORTANCE_DEFAULT))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        channels(this)
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(ID, n)
        update()
        return START_NOT_STICKY
    }

    override fun onDestroy() { instance = null; super.onDestroy() }

    private fun build(): Notification {
        val run = Fetcher.running()
        val done = run.sumOf { it.done }
        val total = run.sumOf { maxOf(it.total, 0L) }
        val speed = run.sumOf { it.speed }
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java).putExtra("screen", "downloads")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val title = when (run.size) { 0 -> "Downloads"; 1 -> run[0].name; else -> "Downloading ${run.size} files" }
        val text = if (total > 0) "${sizeText(done)} of ${sizeText(total)} · ${sizeText(speed)}/s" else "${sizeText(done)} · ${sizeText(speed)}/s"
        val b = Notification.Builder(this, CH).setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title).setContentText(text).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open)
        if (total > 0) b.setProgress(1000, (done * 1000 / total).toInt(), false) else b.setProgress(0, 0, run.isNotEmpty())
        return b.build()
    }

    fun update() {
        if (Fetcher.running().isEmpty()) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastPost < 900) return
        lastPost = now
        try { getSystemService(NotificationManager::class.java).notify(ID, build()) } catch (_: Exception) {}
    }
}
