package bd.shad.cam

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.app.Service
import android.net.wifi.WifiManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.ConcurrentHashMap

/** What the viewer side knows about each saved camera. */
object Watch {
    /** camera id -> "online", "offline", "pin" */
    val state = MutableStateFlow<Map<String, String>>(emptyMap())
    /** The camera whose sound plays in the background, or "" */
    val listening = MutableStateFlow("")
    val level = MutableStateFlow(0f)
    fun set(id: String, s: String) { if (state.value[id] != s) state.value = state.value + (id to s) }
}

/**
 * Runs on the viewer phone while any saved camera has alerts or background listening turned on.
 * It keeps a link to those cameras and shows a notification for motion, crying and other alerts.
 */
class ViewerService : Service() {
    companion object {
        const val CH_WATCH = "watch"
        private const val NOTE_ID = 52
        @Volatile var instance: ViewerService? = null; private set

        /** Starts or stops the service to match the saved cameras' settings. */
        fun sync(ctx: Context) {
            Data.init(ctx)
            val need = Data.cams.any { it.alerts || it.listen }
            if (need) runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, ViewerService::class.java)) }
            else instance?.let { it.stopNow() }
        }
    }

    private val links = ConcurrentHashMap<String, Thread>()
    private val socks = ConcurrentHashMap<String, java.net.Socket>()
    private var player: AudioPlayer? = null
    private var playerCam = ""
    private var wake: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    @Volatile private var on = false
    private var nextId = 1000

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this); Data.init(this); Net.init(this)
        CamService.channels(this)
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val listen = Data.cams.any { it.listen }
        val type = if (Build.VERSION.SDK_INT >= 34)
            (if (listen) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0) or ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        else if (listen) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        try {
            ServiceCompat.startForeground(this, NOTE_ID, note(), type)
        } catch (t: Throwable) {
            Log.w("SyedCam", "viewer service could not start", t)
            stopSelf(); return START_NOT_STICKY
        }
        on = true
        if (wake == null) wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SyedCam:watch").apply { setReferenceCounted(false); acquire() }
        if (wifiLock == null) wifiLock = runCatching {
            (applicationContext.getSystemService(WIFI_SERVICE) as WifiManager).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "SyedCam:watch").apply { setReferenceCounted(false); acquire() }
        }.getOrNull()
        refresh()
        return START_STICKY
    }

    /** Matches the open links to the saved settings. */
    fun refresh() {
        val cams = Data.cams
        if (cams.none { it.alerts || it.listen }) { stopNow(); return }
        for (c in cams) {
            if (c.alerts && links[c.id] == null) startLink(c.id)
            if (!c.alerts) { links.remove(c.id)?.interrupt(); socks.remove(c.id)?.let { runCatching { it.close() } } }
        }
        val lc = cams.firstOrNull { it.listen }
        if (lc == null) { player?.stop(); player = null; playerCam = ""; Watch.listening.value = "" }
        else if (playerCam != lc.id) {
            player?.stop()
            playerCam = lc.id
            Watch.listening.value = lc.id
            player = AudioPlayer({ Data.cams.firstOrNull { it.id == lc.id } ?: lc }) { Watch.level.value = it }.also { it.start() }
        }
        runCatching { getSystemService(NotificationManager::class.java).notify(NOTE_ID, note()) }
    }

    private fun startLink(id: String) {
        val t = Thread({ link(id) }, "events-$id")
        links[id] = t
        t.start()
    }

    private fun link(id: String) {
        var offlineSince = 0L
        var toldOffline = false
        var since = System.currentTimeMillis()
        while (on && links[id] == Thread.currentThread()) {
            var cam = Data.cams.firstOrNull { it.id == id } ?: break
            if (!cam.alerts) break
            try {
                val r = Net.request(cam.host, cam.port, cam.pin, "GET", "/events", 45_000)
                socks[id] = r.sock
                if (r.code == 401) { r.close(); Watch.set(id, "pin"); Thread.sleep(30_000); continue }
                if (r.code != 200) { r.close(); throw java.io.IOException("HTTP ${r.code}") }
                Watch.set(id, "online")
                if (toldOffline) notifyAlert(cam, CamEvent(System.currentTimeMillis(), "online", "Camera is back online"), null)
                offlineSince = 0L; toldOffline = false
                // Alerts that came while the link was down
                runCatching {
                    val a = org.json.JSONArray(Net.get(cam, "/events/list?since=$since").text())
                    for (k in (a.length() - 1) downTo 0) { val e = CamEvent.from(a.getJSONObject(k)); if (e.time > since) { show(cam, e); since = maxOf(since, e.time) } }
                }
                val br = BufferedReader(InputStreamReader(r.body))
                while (on) {
                    val l = br.readLine() ?: break
                    val o = runCatching { JSONObject(l) }.getOrNull() ?: continue
                    if (o.optBoolean("event")) {
                        val e = CamEvent.from(o)
                        since = maxOf(since, e.time)
                        cam = Data.cams.firstOrNull { it.id == id } ?: cam
                        show(cam, e)
                    }
                }
                r.close()
            } catch (_: InterruptedException) {
                break
            } catch (t: Throwable) {
                if (!on) break
                Watch.set(id, "offline")
                val now = System.currentTimeMillis()
                if (offlineSince == 0L) offlineSince = now
                if (!toldOffline && now - offlineSince > 90_000) {
                    toldOffline = true
                    notifyAlert(cam, CamEvent(now, "offline", "Lost the link to this camera"), null)
                }
                // The camera may have a new address on the Wi-Fi.
                if (now - offlineSince > 20_000) runCatching { Cams.relocate(this, cam) }
                runCatching { Thread.sleep(5000) }
            }
        }
        socks.remove(id)
    }

    private fun show(cam: SavedCam, e: CamEvent) {
        val pic = if (e.snap.isNotEmpty()) runCatching {
            val b = Net.get(cam, "/event/${e.snap}").bytes()
            BitmapFactory.decodeByteArray(b, 0, b.size)
        }.getOrNull() else null
        notifyAlert(cam, e, pic)
    }

    private fun notifyAlert(cam: SavedCam, e: CamEvent, pic: android.graphics.Bitmap?) {
        val open = PendingIntent.getActivity(this, cam.id.hashCode(), Intent(this, MainActivity::class.java)
            .putExtra("open_cam", cam.id).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(this, CamService.CH_ALERTS)
            .setSmallIcon(bd.shad.cctv.R.drawable.ic_cam_note)
            .setContentTitle(e.text)
            .setContentText("${cam.name} · ${Fmt.clock(e.time)}")
            .setWhen(e.time).setShowWhen(true)
            .setColor(0xFFFF3B30.toInt())
            .setAutoCancel(true)
            .setContentIntent(open)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
        if (pic != null) b.setLargeIcon(pic).setStyle(NotificationCompat.BigPictureStyle().bigPicture(pic).bigLargeIcon(null as android.graphics.Bitmap?))
        runCatching { getSystemService(NotificationManager::class.java).notify(nextId++, b.build()) }
    }

    private fun note(): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Data.cams.count { it.alerts }
        val l = Data.cams.firstOrNull { it.listen }
        val text = buildString {
            if (n > 0) append("Alerts from $n camera${if (n > 1) "s" else ""}")
            if (l != null) { if (isNotEmpty()) append(" · "); append("Listening to ${l.name}") }
        }
        return NotificationCompat.Builder(this, CH_WATCH)
            .setSmallIcon(bd.shad.cctv.R.drawable.ic_cam_note)
            .setContentTitle("CCTV is watching")
            .setContentText(text)
            .setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
    }

    fun stopNow() {
        on = false
        links.values.forEach { it.interrupt() }; links.clear()
        socks.values.forEach { runCatching { it.close() } }; socks.clear()
        player?.stop(); player = null; playerCam = ""
        Watch.listening.value = ""
        runCatching { wake?.release() }; wake = null
        runCatching { wifiLock?.release() }; wifiLock = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        on = false
        links.values.forEach { it.interrupt() }
        socks.values.forEach { runCatching { it.close() } }
        player?.stop()
        Watch.listening.value = ""
        instance = null
        super.onDestroy()
    }
}
