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
    val info: String = "",
    /** "phone" or "drive" */
    val dest: String = "phone",
    /** Drive upload: "" none, "wait", "run", "done", "fail" */
    val up: String = "", val upErr: String = "", val upSession: String = "", val upPct: Float = 0f,
) {
    val fromT: LocalDateTime get() = LocalDateTime.parse(from)
    val toT: LocalDateTime get() = LocalDateTime.parse(to)
    fun json(): JSONObject = JSONObject().put("id", id).put("serial", serial).put("ch", ch).put("site", siteName).put("cam", camName)
        .put("from", from).put("to", to).put("state", state).put("bytes", bytes).put("total", total)
        .put("uri", uri).put("file", file).put("err", err)
        .put("dest", dest).put("up", up).put("upErr", upErr).put("upSession", upSession)
    companion object {
        fun of(o: JSONObject) = Job(o.getString("id"), o.getString("serial"), o.getInt("ch"), o.optString("site"), o.optString("cam"),
            o.getString("from"), o.getString("to"), o.optString("state", "wait"), o.optLong("bytes"), o.optLong("total"), 0f,
            o.optString("uri"), o.optString("file"), o.optString("err"), "",
            o.optString("dest", "phone"), o.optString("up"), o.optString("upErr"), o.optString("upSession"))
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
                if (j.state == "run" || j.state == "convert") j = j.copy(state = "wait", bytes = 0, info = "")
                if (j.up == "run") j = j.copy(up = "wait")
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
    fun add(ctx: Context, site: Site, ch: Int, from: LocalDateTime, to: LocalDateTime, pieceMin0: Int, dest: String = Drive.defaultDest(ctx)): List<String> {
        // For Drive, smaller pieces: each is uploaded and removed from the phone before the next one comes.
        val pieceMin = if (dest == "drive") minOf(pieceMin0, 30) else pieceMin0
        var t = from
        val list = ArrayList<Job>()
        while (t.isBefore(to)) {
            val e = minOf(t.plusMinutes(pieceMin.toLong()), to)
            list += Job(UUID.randomUUID().toString(), site.serial, ch, site.name, site.camName(ch), t.toString(), e.toString(), dest = dest)
            t = e
        }
        main.post {
            jobs.addAll(list)
            save()
            DownloadService.start(ctx)
        }
        return list.map { it.id }
    }

    /** Requests to the running download: "pause" or "cancel". */
    val ctl = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun remove(id: String) { ctl[id] = "cancel"; main.post { jobs.removeAll { it.id == id }; save() } }
    fun retry(id: String, ctx: Context) { ctl.remove(id); update(id) { it.copy(state = "wait", err = "", bytes = 0, info = "") }; main.post { DownloadService.start(ctx) } }
    fun pause(id: String) { ctl[id] = "pause"; update(id) { it.copy(state = "pause", info = "") } }
    fun resume(id: String, ctx: Context) = retry(id, ctx)

    /** Where finished clips go: a folder the owner picked, or (when empty) Download/SYED CCTV. */
    var folder: String
        get() = p.getString("folder", "") ?: ""
        set(v) { p.edit().putString("folder", v).apply() }

    fun folderName(ctx: Context): String {
        val f = folder
        if (f.isEmpty()) return "Download/SYED CCTV"
        return runCatching {
            val id = android.provider.DocumentsContract.getTreeDocumentId(Uri.parse(f))
            id.substringAfter(':').ifEmpty { id }.let { if (id.startsWith("primary:")) it else id }
        }.getOrDefault("Chosen folder")
    }

    /**
     * About how big the clip will be, from the size and length of the recorder's own files around it.
     * Null when the recorder doesn't say.
     */
    fun estimate(ctx: Context, site: Site, ch: Int, from: LocalDateTime, to: LocalDateTime): Long? {
        val ep = Conn.resolve(ctx, site.serial) ?: return null
        val segs = Conn.dvr(site, ep).search(ch, from.minusHours(3), to.plusHours(3))
        var total = 0.0; var known = false
        for (sg in segs) {
            val a = maxOf(sg.start, from); val b = minOf(sg.end, to)
            if (!a.isBefore(b)) continue
            val dur = java.time.Duration.between(sg.start, sg.end).seconds
            if (sg.size <= 0 || dur <= 0) continue
            known = true
            total += sg.size.toDouble() / dur * java.time.Duration.between(a, b).seconds
        }
        return if (known) total.toLong() else null
    }
    fun clearDone() = main.post { jobs.removeAll { it.state == "done" }; save() }

    /** A download is running or waiting. */
    fun busy(): Boolean = jobs.toList().any { it.state == "run" || it.state == "wait" || it.state == "convert" || it.up == "run" }

    /** A finished Drive clip still to upload, when the network allows it now. */
    fun nextUpload(ctx: Context): Job? = if (!Drive.connected(ctx) || !Drive.networkOk(ctx)) null
        else jobs.toList().firstOrNull { it.state == "done" && it.dest == "drive" && it.up in setOf("", "wait") }

    fun uploadsWaiting(): Boolean = jobs.toList().any { it.state == "done" && it.dest == "drive" && it.up in setOf("", "wait", "fail") }

    fun retryUpload(id: String, ctx: Context) { update(id) { it.copy(up = "wait", upErr = "") }; main.post { DownloadService.start(ctx) } }

    fun next(): Job? = jobs.toList().firstOrNull { it.state == "wait" }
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
            // Leftover pieces from a download that was stopped by force.
            runCatching { File(filesDir, "dl").listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 6 * 3600_000L) it.delete() } }
            wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "syedcctv:dl").apply { acquire(6 * 3600_000L) }
            Thread { loop() }.start()
        }
        return START_NOT_STICKY
    }

    /** Android 15 limits data downloads in the background to 6 hours a day; stop cleanly instead of being closed. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        Downloads.jobs.toList().filter { it.state == "run" || it.state == "convert" }.forEach { Downloads.ctl[it.id] = "pause" }
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun loop() {
        try {
            while (true) {
                Thread.sleep(300)
                val u = Downloads.nextUpload(this)
                if (u != null) { runUpload(u); continue }
                // With Drive chosen, the next piece waits until the last one has left the phone (it may be short of space).
                val j = Downloads.next() ?: break
                if (j.dest == "drive" && Downloads.jobs.toList().any { it.dest == "drive" && it.state == "done" && it.up in setOf("", "wait") && Drive.connected(this) }) {
                    if (!Drive.networkOk(this)) { Thread.sleep(30_000); continue }
                }
                try { runJob(j) } catch (t: Throwable) {
                    Downloads.update(j.id) { it.copy(state = "fail", err = t.message ?: t.javaClass.simpleName, info = "") }
                }
            }
        } finally {
            running = false
            runCatching { wake?.release() }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun runUpload(j: Job) {
        Downloads.update(j.id) { it.copy(up = "run", upErr = "", upPct = 0f) }
        var last = 0L
        try {
            Drive.upload(this, j, { done, total ->
                val now = System.currentTimeMillis()
                if (now - last > 700) {
                    last = now
                    val pct = done.toFloat() / total.coerceAtLeast(1)
                    Downloads.update(j.id, false) { it.copy(upPct = pct) }
                    nm().notify(ID, note("Uploading ${j.camName} to Drive  ${(pct * 100).toInt()}%", (pct * 100).toInt(), false))
                }
            }, { Downloads.ctl[j.id] == "cancel" })
            Downloads.update(j.id) { it.copy(up = "done", upErr = "", upPct = 1f, upSession = "") }
        } catch (w: Drive.Waiting) {
            Downloads.update(j.id) { it.copy(up = "wait", upErr = w.message ?: "") }
            Thread.sleep(15000)
        } catch (t: Throwable) {
            Downloads.update(j.id) { it.copy(up = "fail", upErr = t.message ?: "Upload failed") }
        }
    }

    private class Stop(val why: String) : Exception(why)

    private fun checkCtl(j: Job) { Downloads.ctl[j.id]?.let { throw Stop(it) } }

    private fun runJob(j: Job) {
        Downloads.ctl.remove(j.id)
        Downloads.update(j.id) { it.copy(state = "run", err = "", bytes = 0, info = "Asking the recorder…") }
        val site = Store.site(j.serial) ?: run { Downloads.update(j.id) { it.copy(state = "fail", err = "Recorder removed") }; return }
        // App storage (not the cache), so Android can't clear it while a long download runs.
        val dir = File(filesDir, "dl").apply { mkdirs() }
        var lastErr = "Couldn't download"
        for (attempt in 1..3) {
            val raw = File(dir, "${j.id}-$attempt.ps")
            val mp4 = File(dir, "${j.id}-$attempt.mp4")
            try {
                checkCtl(j)
                val ep = Conn.resolve(this, j.serial) ?: throw IOException(Remote.lastError[j.serial] ?: "The recorder can't be reached right now")
                val dvr = Conn.dvr(site, ep)
                raw.delete()
                // The recorder's files around the chosen time, with their real start, end and size.
                var segs = dvr.search(j.ch, j.fromT.minusHours(3), j.toT.plusHours(3)).filter { it.end.isAfter(j.fromT) && it.start.isBefore(j.toT) }
                if (segs.isEmpty()) segs = dvr.search(j.ch, j.fromT, j.toT)
                if (segs.isEmpty()) throw IOException("No recording in this time")
                FileOutputStream(raw, false).use { out ->
                    for (sg in segs) {
                        val a = maxOf(sg.start, j.fromT); val b = minOf(sg.end, j.toT)
                        if (!a.isBefore(b)) continue
                        piece(dvr, j, sg, a, b, out)
                    }
                }
                if (raw.length() < 4096) throw IOException("No recording in this time")
                checkCtl(j)
                Downloads.update(j.id, false) { it.copy(state = "convert", progress = 0f, info = "") }
                note("Saving ${j.camName}", 0, true).let { nm().notify(ID, it) }
                val cam = site.cam(j.ch)
                val res = RemuxService.run(this, raw, mp4, cam?.w ?: 0, cam?.h ?: 0) { p -> Downloads.update(j.id, false) { it.copy(progress = p) } }
                val ok = res == true && mp4.length() > 1024
                val name = fileName(j)
                val uri = if (ok) publish(mp4, "$name.mp4", "video/mp4") else publish(raw, "$name.ps", "video/mp2p")
                raw.delete(); mp4.delete()
                Downloads.update(j.id) { it.copy(state = "done", uri = uri.toString(), file = if (ok) "$name.mp4" else "$name.ps", info = "",
                    err = if (ok) "" else "Saved in the recorder's own format (.ps). Open it with VLC.") }
                return
            } catch (t: Throwable) {
                raw.delete(); mp4.delete()
                if (t is Stop) {
                    if (t.why == "pause") Downloads.update(j.id) { it.copy(state = "pause", info = "", bytes = 0) }
                    Downloads.ctl.remove(j.id)
                    return
                }
                lastErr = t.message ?: "Couldn't download"
                if (t is Dvr.LoginError) break
                Thread.sleep(3000L * attempt)
            }
        }
        Downloads.update(j.id) { it.copy(state = "fail", err = lastErr, info = "") }
    }

    private fun secs(a: LocalDateTime, b: LocalDateTime) = java.time.Duration.between(a, b).toMillis() / 1000.0

    /**
     * Gets [a]..[b] out of one recorder file. Some recorders send only the asked time; others send the whole file
     * (about 1 GB). A whole file is cut on the fly, and where the recorder allows it, reading starts close to the
     * asked time instead of at the file's start.
     */
    private fun piece(dvr: Dvr, j: Job, sg: Seg, a: LocalDateTime, b: LocalDateTime, out: java.io.OutputStream) {
        checkCtl(j)
        // This recorder is known to send whole files only: go straight to its playback stream.
        if (Store.dlMode(j.serial) == "rtsp") {
            val site = Store.site(j.serial) ?: throw IOException("Recorder removed")
            try { rtspPiece(site, dvr.ep, j, a, b, out); return }
            catch (e: Stop) { throw e } catch (e: Dvr.LoginError) { throw e }
            catch (e: Throwable) { Store.setDlMode(j.serial, "") } // try the other ways below once more
        }
        val mins = secs(a, b) / 60.0
        val expect = (mins * 60 + 30).toLong() shl 20 // about 8 Mbit/s, more than these recorders record
        val size = sg.size
        val o = dvr.openDownload(j.ch, a, b, sg.uri)
        val len = o.resp.length
        val whole = (size > 0 && len >= size * 9 / 10) || len > expect
        if (!whole) {
            val guard = if (size > 0) minOf(expect * 3, size * 9 / 10) else expect * 3
            val got = copyPlain(o.resp, j, out, guard)
            if (got) { Store.setDlMode(j.serial, "clip"); return }
            // It kept sending past what this time could hold: it is the whole file after all.
        } else o.resp.close()
        val startSec = secs(sg.start, a)
        // Near the file's start, reading the file is quickest.
        if (startSec <= 180) { cut(dvr, j, o.uri, o.method, sg, a, b, out, allowFromStart = true); return }
        // Further in: jump into the file if the recorder allows it, else take the time straight from its video stream.
        if (runCatching { cut(dvr, j, o.uri, o.method, sg, a, b, out, allowFromStart = false) }.isSuccess) return
        checkCtl(j)
        val site = Store.site(j.serial) ?: throw IOException("Recorder removed")
        try { rtspPiece(site, dvr.ep, j, a, b, out); return }
        catch (e: Stop) { throw e }
        catch (e: Dvr.LoginError) { throw e }
        catch (e: Throwable) { if (e is NeedFallback) Unit else throw e }
        cut(dvr, j, o.uri, o.method, sg, a, b, out, allowFromStart = true)
    }

    private class NeedFallback : Exception()
    private class NoRange : Exception()

    /**
     * Saves [a]..[b] from the recorder's playback stream, which starts exactly at [a]. The video is the recorder's own
     * (no re-encoding); it is wrapped into the same MPEG-PS form as a downloaded file. The recorder is asked to send
     * it as fast as it can; if it doesn't, it comes at normal speed.
     */
    private fun rtspPiece(site: Site, ep: Endpoint, j: Job, a: LocalDateTime, b: LocalDateTime, out: java.io.OutputStream) {
        val dur = secs(a, b)
        // Longer clips are fetched as a few pieces at the same time, then joined in order. Fewer pieces from far away.
        val k = when { dur < 150 -> 1; ep.remote -> 2; else -> 3 }.coerceAtMost(((dur / 60).toInt()).coerceAtLeast(1))
        val parts = (0 until k).map { i ->
            val pa = a.plusNanos((dur * i / k * 1e9).toLong()).withNano(0)
            val pb = if (i == k - 1) b else a.plusNanos((dur * (i + 1) / k * 1e9).toLong()).withNano(0)
            Triple(i, pa, pb)
        }
        val done = DoubleArray(k)
        val bytes = LongArray(k)
        val files = Array(k) { File(filesDir, "dl/${j.id}-p$it.ps") }
        val errors = arrayOfNulls<Throwable>(k)
        val fmt = DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.US)
        val t0 = System.currentTimeMillis()
        val ui = Thread {
            try {
                while (!Thread.currentThread().isInterrupted) {
                    Thread.sleep(800)
                    val got = done.sum()
                    val el = ((System.currentTimeMillis() - t0) / 1000.0).coerceAtLeast(1.0)
                    val speed = got / el
                    val left = if (speed > 0.05) ((dur - got) / speed).toLong().coerceAtLeast(0) else -1
                    val info = (if (got <= 0) "Starting" else "%.1fx speed".format(speed)) +
                        (if (left >= 0 && got > 0) " · " + leftText(left) + " left" else "") +
                        (if (k > 1) " · $k pieces at once" else "")
                    val prog = (got / dur).toFloat().coerceIn(0f, 1f)
                    Downloads.update(j.id, false) { it.copy(bytes = bytes.sum(), total = 0, progress = prog, info = info) }
                    nm().notify(ID, note("${j.camName}  ${fmt.format(a)}  $info", (prog * 100).toInt(), false))
                }
            } catch (_: InterruptedException) {}
        }.apply { isDaemon = true; start() }
        try {
            val workers = parts.map { (i, pa, pb) ->
                Thread {
                    for (attempt in 1..3) {
                        try {
                            if (attempt > 1) Thread.sleep(2500L * attempt) // the recorder may be busy with the other pieces
                            done[i] = 0.0; bytes[i] = 0
                            rtspPart(site, ep, j, pa, pb, (secs(a, pa) * 90000).toLong(), files[i]) { d, by -> done[i] = d; bytes[i] = by }
                            errors[i] = null
                            return@Thread
                        } catch (e: Stop) { errors[i] = e; return@Thread }
                        catch (e: Throwable) { errors[i] = e }
                    }
                }.apply { start() }
            }
            workers.forEach { it.join() }
            errors.firstOrNull { it is Stop }?.let { throw it }
            errors.firstOrNull { it != null }?.let { e ->
                if (e is NeedFallback && k == 1) throw e
                throw if (e is IOException) e else IOException(e.message ?: "Couldn't download")
            }
            for (f in files) if (f.exists()) f.inputStream().use { it.copyTo(out, 256 * 1024) }
            if (k == 1 && (files[0].length() < 4096)) throw IOException("No recording in this time")
            Store.setDlMode(site.serial, "rtsp")
        } finally {
            ui.interrupt()
            files.forEach { it.delete() }
        }
    }

    private fun leftText(s: Long) = when {
        s < 60 -> "${s}s"
        s < 3600 -> "${s / 60} min"
        else -> "${s / 3600} h ${(s % 3600) / 60} min"
    }

    /**
     * One piece from the recorder's playback stream, which starts exactly at [a]. The video is the recorder's own
     * (no re-encoding), wrapped into MPEG-PS like a downloaded file. [ptsOffset] places it after the pieces before it.
     */
    private fun rtspPart(site: Site, ep: Endpoint, j: Job, a: LocalDateTime, b: LocalDateTime, ptsOffset: Long, file: File,
                         onProgress: (Double, Long) -> Unit) {
        val dur = secs(a, b)
        val url = Conn.playbackUrl(site, ep, j.ch, a, b, hd = true)
        var sess: RtspSession? = null
        var lastErr: Throwable? = null
        for (mode in listOf(1, 2, 0)) {
            checkCtl(j)
            val r = RtspSession(url, ep.factory, ep.remote)
            try { r.open(mode); sess = r; break } catch (e: Throwable) { lastErr = e; r.close() }
        }
        val rs = sess ?: throw (if (lastErr?.message?.contains("No video at this time") == true) IOException("No recording in this time")
                                else lastErr as? IOException ?: NeedFallback())
        var got = 0.0
        try {
            FileOutputStream(file).use { o ->
                val ps = PsWriter(java.io.BufferedOutputStream(o, 256 * 1024), rs.hevc)
                for (p in rs.sdpParams) ps.param(p)
                var base = -1L; var prev = -1L; var wrap = 0L; var lastUi = 0L
                try {
                    while (true) {
                        checkCtl(j)
                        val au = try { rs.next() } catch (e: IOException) { if (got >= dur - 6) break else throw e }
                        var ts = au.ts + wrap
                        if (prev >= 0 && ts < prev - (1L shl 31)) { wrap += 1L shl 32; ts += 1L shl 32 }
                        prev = ts
                        if (base < 0) base = ts
                        got = (ts - base) / 90000.0
                        if (got > dur + 0.3) break
                        ps.au(au.nals, ts - base + ptsOffset)
                        val now = System.currentTimeMillis()
                        if (now - lastUi > 500) { lastUi = now; onProgress(got.coerceAtMost(dur), ps.written) }
                    }
                } finally { ps.flush() }
                onProgress(dur, ps.written)
            }
        } finally { rs.close() }
    }

    /** Copies a clip the recorder already cut. False if it grew past [guard] (then nothing is kept). */
    private fun copyPlain(r: HttpResp, j: Job, out: java.io.OutputStream, guard: Long): Boolean {
        val tmp = File(filesDir, "dl/${j.id}-plain.ps")
        try {
            r.use {
                val total = r.length
                val buf = ByteArray(128 * 1024)
                var done = 0L; var first = true; var lastUi = 0L
                FileOutputStream(tmp).use { o ->
                    while (true) {
                        checkCtl(j)
                        val n = r.body.read(buf); if (n < 0) break
                        var off = 0
                        if (first) { first = false; if (n >= 40 && buf[0] == 'I'.code.toByte() && buf[1] == 'M'.code.toByte() && buf[2] == 'K'.code.toByte() && buf[3] == 'H'.code.toByte()) off = 40 }
                        o.write(buf, off, n - off); done += n
                        if (done > guard) return false
                        val now = System.currentTimeMillis()
                        if (now - lastUi > 700) {
                            lastUi = now
                            Downloads.update(j.id, false) { it.copy(bytes = done, total = if (total > 0) total else 0, info = "") }
                            nm().notify(ID, note("${j.camName}  ${mb(done)}${if (total > 0) " of " + mb(total) else ""}",
                                if (total > 0) (done * 100 / total).toInt() else 0, total <= 0))
                        }
                    }
                }
            }
            tmp.inputStream().use { it.copyTo(out, 256 * 1024) }
            return true
        } finally { tmp.delete() }
    }

    private fun cut(dvr: Dvr, j: Job, uri: String, method: String, sg: Seg, a: LocalDateTime, b: LocalDateTime, out: java.io.OutputStream,
                    allowFromStart: Boolean) {
        val startSec = secs(sg.start, a); val endSec = secs(sg.start, b)
        val fileSec = secs(sg.start, sg.end)
        val size = sg.size
        var base: Long? = null
        var off = 0L
        if (size > 0 && fileSec > 0 && startSec > 90) {
            // The time code of the file's first frame, so a read from the middle still knows where it is.
            base = runCatching {
                dvr.openUri(uri, method, "bytes=0-524287").use { r ->
                    if (r.code != 206) null else { val d = r.bytes(1 shl 20); PsCutter.firstPts(d, d.size) }
                }
            }.getOrNull()
            if (base != null) off = (size * ((startSec - 45) / fileSec)).toLong().coerceAtLeast(0)
        }
        if (!allowFromStart && off <= 0) throw NoRange()
        val fmt = DateTimeFormatter.ofPattern("h:mm:ss a", java.util.Locale.US)
        for (round in 1..5) {
            checkCtl(j)
            val r = dvr.openUri(uri, method, if (off > 0) "bytes=$off-" else null)
            if (r.code !in 200..299) { val t = runCatching { r.text() }.getOrDefault(""); throw IOException("The recorder refused the download (${r.code} ${X.tag(t, "subStatusCode") ?: ""})".replace(" )", ")")) }
            val ranged = off > 0 && r.code == 206
            if (off > 0 && !ranged) { if (!allowFromStart) { r.close(); throw NoRange() }; off = 0; base = null } // range not supported
            // Clip data goes to memory first; it is written out only when this round succeeds.
            val held = java.io.ByteArrayOutputStream()
            val spill = File(filesDir, "dl/${j.id}-cut.ps")
            var sink: java.io.OutputStream = held
            var spillOut: FileOutputStream? = null
            val c = PsCutter(object : java.io.OutputStream() {
                override fun write(x: Int) { sink.write(x) }
                override fun write(x: ByteArray, o: Int, n: Int) {
                    sink.write(x, o, n)
                    if (sink === held && held.size() > 8 shl 20) { spillOut = FileOutputStream(spill); held.writeTo(spillOut!!); held.reset(); sink = spillOut!! }
                }
            }, startSec, endSec, if (ranged) base else null)
            var overshot = false
            var read = 0L; var lastUi = 0L
            try {
                r.use {
                    val buf = ByteArray(128 * 1024)
                    while (!c.done) {
                        checkCtl(j)
                        val n = r.body.read(buf); if (n < 0) { c.finish(); break }
                        c.feed(buf, 0, n); read += n
                        if (ranged && !c.keeping && (c.firstSec ?: -1.0) > startSec - 1) { overshot = true; break }
                        val now = System.currentTimeMillis()
                        if (now - lastUi > 700) {
                            lastUi = now
                            val at = if (c.lastSec >= 0) sg.start.plusNanos((c.lastSec * 1e9).toLong()) else null
                            val info = if (!c.keeping) "Finding ${fmt.format(a)} in the recording" + (at?.let { " · now at ${fmt.format(it)}" } ?: "")
                                       else "Saving · up to ${fmt.format(at ?: a)}"
                            val prog = if (c.keeping) ((c.lastSec - startSec) / (endSec - startSec)).toFloat().coerceIn(0f, 1f) else 0f
                            Downloads.update(j.id, false) { it.copy(bytes = c.kept, total = 0, progress = prog, info = info) }
                            nm().notify(ID, note("${j.camName}  $info", (prog * 100).toInt(), !c.keeping))
                        }
                    }
                }
                if (overshot) {
                    off = (off - size / 8).let { if (it < size / 40) 0L else it }
                    if (off == 0L && !allowFromStart) throw NoRange()
                    if (off == 0L) base = null
                    continue
                }
                if (!c.sawPts) throw IOException("Couldn't read the times inside the recording")
                spillOut?.close(); spillOut = null
                if (spill.exists()) spill.inputStream().use { it.copyTo(out, 256 * 1024) }
                held.writeTo(out)
                return
            } finally {
                runCatching { spillOut?.close() }; spill.delete()
            }
        }
        throw IOException("Couldn't find the chosen time in the recording")
    }

    /** Named by the recording's own date and time, e.g. Madrasa_Camera-06_2026-12-21_Sunday_04-00AM_to_04-01AM. */
    private fun fileName(j: Job): String {
        val d = DateTimeFormatter.ofPattern("yyyy-MM-dd_EEEE", java.util.Locale.US)
        val t = DateTimeFormatter.ofPattern("hh-mma", java.util.Locale.US)
        val clean = { s: String -> s.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().replace(' ', '-').ifEmpty { "cam" } }
        val endDay = if (j.toT.toLocalDate() != j.fromT.toLocalDate()) "_" + d.format(j.toT) else ""
        return "${clean(j.siteName)}_${clean(j.camName)}_${d.format(j.fromT)}_${t.format(j.fromT)}_to${endDay}_${t.format(j.toT)}"
    }

    private fun publish(f: File, name: String, mime: String): Uri {
        val tree = Downloads.folder
        if (tree.isNotEmpty()) {
            val saved = runCatching {
                val t = Uri.parse(tree)
                val parent = android.provider.DocumentsContract.buildDocumentUriUsingTree(t, android.provider.DocumentsContract.getTreeDocumentId(t))
                val doc = android.provider.DocumentsContract.createDocument(contentResolver, parent, mime, name) ?: throw IOException("Can't save the file")
                contentResolver.openOutputStream(doc)?.use { o -> f.inputStream().use { it.copyTo(o, 256 * 1024) } } ?: throw IOException("Can't save the file")
                doc
            }
            saved.getOrNull()?.let { return it }
            // The chosen folder is gone or not allowed any more: fall back to Download/SYED CCTV.
        }
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/SYED CCTV")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = contentResolver.insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), cv) ?: throw IOException("Can't save the file")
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
