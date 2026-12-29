package bd.shad.map

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.Looper
import android.os.PowerManager

/** Keeps the map download going while the app is closed, with its progress in the notifications. */
class PackService : Service() {
    companion object {
        private const val CH = "packs"
        private const val ID = 41
        @Volatile private var running = false
    }

    private val main = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?) = null

    private fun note(text: String, percent: Int): Notification {
        val open = PendingIntent.getActivity(
            this, 0, bd.shad.map.tools.MainBar.open(this, bd.shad.map.tools.MainBar.MORE), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, CH).setSmallIcon(R.drawable.ic_note).setContentTitle("Offline map of Bangladesh").setContentText(text)
            .setProgress(100, percent.coerceIn(0, 100), percent < 0).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open).build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "Map downloads", NotificationManager.IMPORTANCE_LOW))
        startForeground(ID, note("Starting", -1), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        if (running) return START_NOT_STICKY
        running = true
        val wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bdmap:packs")
        wake.acquire(4 * 60 * 60 * 1000L)
        Thread({
            var last = 0L
            try {
                Pack.phase = Phase.DOWNLOADING
                Pack.work {
                    val now = System.currentTimeMillis()
                    if (now - last > 1000 && Pack.total > 0) {
                        last = now
                        nm.notify(ID, note("${sizeText(Pack.done)} of ${sizeText(Pack.total)}", (Pack.done * 100 / Pack.total).toInt()))
                    }
                }
            } finally {
                running = false
                runCatching { wake.release() }
                main.post {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }, "packs").start()
        return START_NOT_STICKY
    }

    /** Android 15 and later stop long downloads after some hours; it carries on when the app opens again. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
}
