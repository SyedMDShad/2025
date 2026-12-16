package bd.shad.map

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import java.util.Collections
import java.util.concurrent.LinkedBlockingDeque

/** Downloads map packs in the background, one at a time, with a progress notification. */
class PackService : Service() {
    companion object {
        val queue = LinkedBlockingDeque<String>()
        val cancelled: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())
        @Volatile var running = false
        private const val CH = "packs"
        private const val ID = 41
    }

    private val main = Handler(Looper.getMainLooper())
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "Map downloads", NotificationManager.IMPORTANCE_LOW))
    }

    private fun note(title: String, text: String, p: Float): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CH)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title).setContentText(text)
            .setProgress(100, (p * 100).toInt().coerceIn(0, 100), p < 0)
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open).build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = note("SYED Map", "Getting ready", -1f)
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(ID, n)
        if (!running) {
            running = true
            wake = (getSystemService(POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "syedmap:packs").apply { acquire(3 * 60 * 60 * 1000L) }
            Thread(::work, "packs").start()
        }
        return START_NOT_STICKY
    }

    private fun set(id: String, s: PackState?) = main.post { if (s == null) Packs.states.remove(id) else Packs.states[id] = s }

    private fun work() {
        val nm = getSystemService(NotificationManager::class.java)
        try {
            if (Packs.regions.isEmpty()) Packs.refresh()
            while (true) {
                val id = queue.pollFirst() ?: break
                cancelled.remove(id)
                val name = Packs.region(id)?.name ?: id
                var lastNote = 0L
                try {
                    set(id, PackState(Phase.DOWNLOADING, 0f, "Downloading"))
                    Packs.install(id) { p, msg ->
                        set(id, PackState(if (p >= 0.93f) Phase.INSTALLING else Phase.DOWNLOADING, p, msg))
                        val now = System.currentTimeMillis()
                        if (now - lastNote > 1000) { lastNote = now; nm.notify(ID, note(name, "$msg  ${(p * 100).toInt()}%", p)) }
                    }
                    set(id, null)
                } catch (e: Packs.Cancelled) {
                    set(id, null)
                } catch (e: Throwable) {
                    set(id, PackState(Phase.ERROR, 0f, e.message ?: "Download failed"))
                }
            }
        } finally {
            runCatching { wake?.release() }
            running = false
            if (queue.isNotEmpty()) main.post { onStartCommand(null, 0, 0) }
            else main.post { if (!running) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() } }
        }
    }
}
