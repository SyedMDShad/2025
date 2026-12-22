package bd.shad.cctv

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.MediaStore
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

data class Job(
    val id: String, val serial: String, val ch: Int, val siteName: String, val camName: String,
    val from: String, val to: String,
    val state: String = "wait", // wait, run, convert, done, fail
    val bytes: Long = 0, val total: Long = 0, val progress: Float = 0f,
    val uri: String = "", val file: String = "", val err: String = "",
) {
    val fromT: LocalDateTime get() = LocalDateTime.parse(from)
    val toT: LocalDateTime get() = LocalDateTime.parse(to)
    fun json(): JSONObject = JSONObject().put("id", id).put("serial", serial).put("ch", ch).put("site", siteName).put("cam", camName)
        .put("from", from).put("to", to).put("state", state).put("bytes", bytes).put("total", total)
        .put("uri", uri).put("file", file).put("err", err)
    companion object {
        fun of(o: JSONObject) = Job(o.getString("id"), o.getString("serial"), o.getInt("ch"), o.optString("site"), o.optString("cam"),
            o.getString("from"), o.getString("to"), o.optString("state", "wait"), o.optLong("bytes"), o.optLong("total"), 0f,
            o.optString("uri"), o.optString("file"), o.optString("err"))
    }
}

/** The download list. Kept in the app's storage, so it survives restarts and updates. */
object Downloads {
    val jobs = mutableStateListOf<Job>()
    private lateinit var p: SharedPreferences
    private val main = Handler(Looper.getMainLooper())

    fun init(ctx: Context) {
        if (::p.isInitialized) return
        p = ctx.applicationContext.getSharedPreferences("cctv_dl", Context.MODE_PRIVATE)
        runCatching {
            val a = JSONArray(p.getString("jobs", "[]"))
            for (i in 0 until a.length()) {
                var j = Job.of(a.getJSONObject(i))
                if (j.state == "run" || j.state == "convert") j = j.copy(state = "wait", bytes = 0)
                jobs += j
            }
        }
    }

    private fun save() = p.edit().putString("jobs", JSONArray().apply { jobs.forEach { put(it.json()) } }.toString()).apply()

    fun update(id: String, persist: Boolean = true, f: (Job) -> Job) = main.post {
        val i = jobs.indexOfFirst { it.id == id }
        if (i >= 0) { jobs[i] = f(jobs[i]); if (persist) save() }
    }

    /** Splits [from]..[to] into pieces of [pieceMin] minutes and queues them. */
    fun add(ctx: Context, site: Site, ch: Int, from: LocalDateTime, to: LocalDateTime, pieceMin: Int) {
        var t = from
        val list = ArrayList<Job>()
        while (t.isBefore(to)) {
            val e = minOf(t.plusMinutes(pieceMin.toLong()), to)
            list += Job(UUID.randomUUID().toString(), site.serial, ch, site.name, site.camName(ch), t.toString(), e.toString())
            t = e
        }
        main.post {
            jobs.addAll(list)
            save()
            DownloadService.start(ctx)
        }
    }

    fun remove(id: String) = main.post { jobs.removeAll { it.id == id }; save() }
    fun retry(id: String, ctx: Context) { update(id) { it.copy(state = "wait", err = "", bytes = 0) }; main.post { DownloadService.start(ctx) } }
    fun clearDone() = main.post { jobs.removeAll { it.state == "done" }; save() }

    fun next(): Job? = jobs.firstOrNull { it.state == "wait" }
}

/** Downloads in the background, one piece at a time, and saves each as an MP4 in Movies/SYED CCTV. */
class DownloadService : Service() {
    @Volatile private var running = false
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Store.init(this); Downloads.init(this); Net.init(this)
        val n = note("Preparing downloads", 0, true)
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(ID, n)
        if (!running) {
            running = true
            wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "syedcctv:dl").apply { acquire(6 * 3600_000L) }
            Thread { loop() }.start()
        }
        return START_NOT_STICKY
    }

    private fun loop() {
        try {
            while (true) {
                Thread.sleep(300)
                val j = Downloads.next() ?: break
                runJob(j)
            }
        } finally {
            running = false
            runCatching { wake?.release() }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun runJob(j: Job) {
        Downloads.update(j.id) { it.copy(state = "run", err = "", bytes = 0) }
        val site = Store.site(j.serial) ?: run { Downloads.update(j.id) { it.copy(state = "fail", err = "Recorder removed") }; return }
        val raw = File(cacheDir, "dl").apply { mkdirs() }.let { File(it, j.id + ".ps") }
        val mp4 = File(cacheDir, "dl/" + j.id + ".mp4")
        var lastErr = "Couldn't download"
        for (attempt in 1..3) {
            try {
                val ep = Conn.resolve(this, j.serial) ?: throw IOException(Remote.lastError[j.serial] ?: "The recorder can't be reached right now")
                val dvr = Conn.dvr(site, ep)
                val direct = runCatching { fetch(dvr, j.fromT, j.toT, j, null, raw) }
                if (direct.exceptionOrNull() is Dvr.LoginError) throw direct.exceptionOrNull()!!
                if (direct.isFailure || raw.length() < 4096) {
                    // Some recorders only accept the exact file address from a search.
                    val segs = dvr.search(j.ch, j.fromT, j.toT)
                    if (segs.isEmpty()) throw IOException("No recording in this time")
                    raw.delete()
                    for (s in segs) {
                        val a = maxOf(s.start, j.fromT); val b = minOf(s.end, j.toT)
                        if (!a.isBefore(b)) continue
                        fetch(dvr, a, b, j, s.uri, raw, append = raw.exists())
                    }
                }
                if (raw.length() < 4096) throw IOException("No recording in this time")
                Downloads.update(j.id, false) { it.copy(state = "convert", progress = 0f) }
                note("Saving ${j.camName}", 0, true).let { nm().notify(ID, it) }
                val cam = site.cam(j.ch)
                val ok = Remux.psToMp4(raw, mp4, cam?.w ?: 0, cam?.h ?: 0) { p -> Downloads.update(j.id, false) { it.copy(progress = p) } }
                val name = fileName(j)
                val uri = if (ok) publish(mp4, "$name.mp4", "video/mp4", true) else publish(raw, "$name.ps", "video/mp2p", false)
                raw.delete(); mp4.delete()
                Downloads.update(j.id) { it.copy(state = "done", uri = uri.toString(), file = if (ok) "$name.mp4" else "$name.ps",
                    err = if (ok) "" else "Saved in the recorder's own format. Open it with VLC.") }
                return
            } catch (t: Throwable) {
                lastErr = t.message ?: "Couldn't download"
                if (t is Dvr.LoginError) break
                Thread.sleep(3000L * attempt)
            }
        }
        raw.delete(); mp4.delete()
        Downloads.update(j.id) { it.copy(state = "fail", err = lastErr) }
    }

    private fun fetch(dvr: Dvr, from: LocalDateTime, to: LocalDateTime, j: Job, segUri: String?, out: File, append: Boolean = false) {
        dvr.openDownload(j.ch, from, to, segUri).use { r ->
            val total = r.length
            FileOutputStream(out, append).use { o ->
                val buf = ByteArray(128 * 1024)
                var done = if (append) out.length() else 0L
                var first = true
                var lastUi = 0L
                while (true) {
                    val n = r.body.read(buf); if (n < 0) break
                    var off = 0
                    if (first) {
                        first = false
                        if (n >= 40 && buf[0] == 'I'.code.toByte() && buf[1] == 'M'.code.toByte() && buf[2] == 'K'.code.toByte() && buf[3] == 'H'.code.toByte()) off = 40
                    }
                    o.write(buf, off, n - off); done += n
                    val now = System.currentTimeMillis()
                    if (now - lastUi > 700) {
                        lastUi = now
                        Downloads.update(j.id, false) { it.copy(bytes = done, total = if (total > 0) total else 0) }
                        nm().notify(ID, note("${j.camName}  ${mb(done)}${if (total > 0) " of " + mb(total) else ""}",
                            if (total > 0) (done * 100 / total).toInt() else 0, total <= 0))
                    }
                }
            }
        }
    }

    private fun fileName(j: Job): String {
        val f = DateTimeFormatter.ofPattern("yyyy-MM-dd_hhmma", java.util.Locale.US)
        val e = DateTimeFormatter.ofPattern("hhmma", java.util.Locale.US)
        val clean = { s: String -> s.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().replace(' ', '-').ifEmpty { "cam" } }
        return "${clean(j.siteName)}_${clean(j.camName)}_${f.format(j.fromT)}-${e.format(j.toT)}"
    }

    private fun publish(f: File, name: String, mime: String, video: Boolean): Uri {
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, (if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_DOWNLOADS) + "/SYED CCTV")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val coll = if (video) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                   else MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = contentResolver.insert(coll, cv) ?: throw IOException("Can't save the file")
        contentResolver.openOutputStream(uri)?.use { o -> f.inputStream().use { it.copyTo(o, 256 * 1024) } } ?: throw IOException("Can't save the file")
        contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        return uri
    }

    private fun nm() = getSystemService(NotificationManager::class.java)

    private fun note(text: String, pct: Int, indeterminate: Boolean): Notification {
        nm().createNotificationChannel(NotificationChannel("dl", "Downloads", NotificationManager.IMPORTANCE_LOW))
        val pi = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java).putExtra("open", "downloads"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, "dl").setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("SYED CCTV download").setContentText(text).setOngoing(true).setContentIntent(pi)
            .setProgress(100, pct, indeterminate).build()
    }

    companion object {
        private const val ID = 31
        fun start(ctx: Context) { runCatching { ctx.startForegroundService(Intent(ctx, DownloadService::class.java)) } }
        fun mb(b: Long) = if (b >= 1 shl 30) "%.2f GB".format(b / 1073741824.0) else "%.1f MB".format(b / 1048576.0)
    }
}
