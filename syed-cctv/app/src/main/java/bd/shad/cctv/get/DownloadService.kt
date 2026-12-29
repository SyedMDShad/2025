package bd.shad.cctv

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
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.PowerManager
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.format.DateTimeFormatter

/** Works through the download list in the background, one clip at a time, and saves each as an MP4. The parts of a clip: PartRunner. */
class DownloadService : Service() {
    @Volatile private var running = false
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Store.init(this); Downloads.init(this); Net.init(this)
        val n = note("Preparing downloads", 0, true)
        // Android may refuse this when it brings the app back by itself in the background; the list then waits until the app is opened.
        if (runCatching { if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(ID, n) }.isFailure) { stopSelf(); return START_NOT_STICKY }
        if (!running) {
            running = true
            Downloads.sweep(this)
            wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "syedcctv:dl").apply { acquire(6 * 3600_000L) }
            // Without this the Wi-Fi of many phones goes slow as soon as the screen is off.
            @Suppress("DEPRECATION")
            wifi = (applicationContext.getSystemService(WIFI_SERVICE) as WifiManager).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "syedcctv:dl")
                .apply { setReferenceCounted(false); runCatching { acquire() } }
            Thread { loop() }.start()
        }
        return START_STICKY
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
            if (!Nav.visible) Remote.dropAll()
            runCatching { wake?.release() }; runCatching { wifi?.release() }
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

    /** One clip: its parts, then the join, then the MP4. Whatever is finished stays on the phone until the clip is saved or removed. */
    private fun runJob(j: Job) {
        Downloads.ctl.remove(j.id)
        Downloads.update(j.id) { it.copy(state = "run", err = "", info = "Asking the recorder") }
        val site = Store.site(j.serial) ?: run { Downloads.update(j.id) { it.copy(state = "fail", err = "Recorder removed") }; return }
        val dir = Downloads.dir(this, j.id)
        val raw = File(dir, "all.ps"); val whole = File(dir, "all.ok"); val mp4 = File(dir, "all.mp4")
        try {
            if (!whole.exists()) {
                val segs = segments(j, site)
                val plan = PartPlan.load(dir, j.from, j.to) ?: PartPlan.make(dir, segs, j.fromT, j.toT)
                if (plan.parts.isEmpty()) throw NoRecording()
                PartRunner(j.serial, j.ch, plan, segs, { Conn.resolve(this, j.serial) }, { checkCtl(j) }) { show(j, it) }.run()
                saving(j, 0f)
                val any = FileOutputStream(raw).buffered(256 * 1024).use { o ->
                    Join.run(plan.parts.map { it.file }, LongArray(plan.parts.size) { (plan.parts[it].secs * 90000).toLong() }, o) { p -> checkCtl(j); saving(j, p / 2) }
                }
                if (!any || raw.length() < 4096) { raw.delete(); throw NoRecording() }
                whole.createNewFile()
                plan.parts.forEach { it.file.delete() }
            }
            checkCtl(j)
            val cam = site.cam(j.ch)
            mp4.delete()
            val res = RemuxService.run(this, raw, mp4, cam?.w ?: 0, cam?.h ?: 0, Store.quietLevel()) { p -> saving(j, 0.5f + p / 2) }
            val ok = res?.ok == true && mp4.length() > 1024
            val name = fileName(j)
            val uri = if (ok) { raw.delete(); publish(mp4, "$name.mp4", "video/mp4") } else publish(raw, "$name.ps", "video/mp2p")
            dir.deleteRecursively()
            Downloads.update(j.id) { it.copy(state = "done", uri = uri.toString(), file = if (ok) "$name.mp4" else "$name.ps", info = "", parts = emptyList(),
                err = when {
                    !ok -> "Saved in the recorder's own format (.ps). Open it with VLC."
                    res!!.sound == Remux.NONE -> "Saved without sound: the recorder sent none for this camera and time."
                    res.sound != Remux.KEPT -> "Saved without sound: this recorder sends it as ${SoundKind.name(res.sound)}, and this phone can't read that yet."
                    else -> ""
                }) }
        } catch (t: Stop) {
            if (t.why == "cancel") dir.deleteRecursively() else Downloads.update(j.id) { it.copy(state = "pause", info = "", active = 0) }
            Downloads.ctl.remove(j.id)
        } catch (t: LinkLost) {
            Downloads.update(j.id) { it.copy(state = "hold", err = t.message ?: "", info = "", active = 0) }
        } catch (t: Throwable) {
            if (whole.exists() && !raw.exists()) whole.delete()
            Downloads.update(j.id) { it.copy(state = "fail", err = t.message ?: "Couldn't download", info = "", active = 0) }
        }
    }

    /** The recorder's files around the chosen time, with their real start, end and size. Waits while the recorder can't be reached. */
    private fun segments(j: Job, site: Site): List<Seg> {
        val t0 = System.currentTimeMillis()
        var bad = 0
        while (true) {
            checkCtl(j)
            val ep = Conn.resolve(this, j.serial)
            if (ep == null) {
                Downloads.update(j.id, false) { it.copy(link = "down", info = "") }
                nm().notify(ID, note("${j.camName}  Waiting for the recorder", 0, true))
                if (System.currentTimeMillis() - t0 > 30 * 60_000L) throw LinkLost()
                rest(j, if (System.currentTimeMillis() - t0 < 60_000) 3000 else 15_000)
                continue
            }
            try {
                val dvr = Conn.dvr(site, ep)
                var segs = dvr.search(j.ch, j.fromT.minusHours(3), j.toT.plusHours(3)).filter { it.end.isAfter(j.fromT) && it.start.isBefore(j.toT) }
                if (segs.isEmpty()) segs = dvr.search(j.ch, j.fromT, j.toT)
                if (segs.isEmpty()) throw NoRecording()
                return segs
            } catch (e: NoRecording) { throw e
            } catch (e: Dvr.LoginError) { throw e
            } catch (e: Exception) { if (++bad >= 5) throw e; Conn.suspect(j.serial); rest(j, 2000L * bad) }
        }
    }

    private fun rest(j: Job, ms: Long) { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { checkCtl(j); Thread.sleep(300) } }

    private var savedAt = 0L
    private fun saving(j: Job, p: Float) {
        val now = System.currentTimeMillis()
        if (p > 0f && now - savedAt < 500) return
        savedAt = now
        Downloads.update(j.id, false) { it.copy(state = "convert", progress = p, info = "", active = 0) }
        nm().notify(ID, note("Saving ${j.camName}", (p * 100).toInt(), false))
    }

    private var shownAt = 0L
    private fun show(j: Job, p: Progress) {
        val now = System.currentTimeMillis()
        if (now - shownAt < 700) return
        shownAt = now
        val all = if (p.parts.isEmpty()) 0f else p.parts.average().toFloat()
        val left = if (p.leftSec >= 0 && p.link != "down") leftText(p.leftSec) + " left" else ""
        Downloads.update(j.id, false) { if (it.state == "run" || it.state == "wait") it.copy(state = "run", parts = p.parts, bytes = p.bytes, progress = all, active = p.active, link = p.link, info = left, speed = p.speed.toFloat()) else it }
        nm().notify(ID, note("${j.camName}  " + if (p.link == "down") "Link dropped, joining again" else "${(all * 100).toInt()}%  $left", (all * 100).toInt(), false))
    }

    private fun leftText(s: Long) = when {
        s < 60 -> "Under 1 min"
        s < 3600 -> "${(s + 59) / 60} min"
        else -> "${s / 3600} h ${(s % 3600) / 60} min"
    }

    /** Named by the recording's own date and time, e.g. Office_Camera-06_2026-12-21_Monday_04-00AM_to_04-01AM. */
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
            // The chosen folder is gone or not allowed any more: fall back to Download/CCTV.
        }
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/CCTV")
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
            .setContentTitle("CCTV download").setContentText(text).setOngoing(true).setContentIntent(pi)
            .setProgress(100, pct, indeterminate).build()
    }

    companion object {
        private const val ID = 31
        fun start(ctx: Context) { runCatching { ctx.startForegroundService(Intent(ctx, DownloadService::class.java)) } }
        fun mb(b: Long) = if (b >= 1 shl 30) "%.2f GB".format(b / 1073741824.0) else "%.1f MB".format(b / 1048576.0)
    }
}
