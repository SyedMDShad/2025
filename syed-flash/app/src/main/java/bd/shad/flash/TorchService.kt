package bd.shad.flash

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/** Runs only while the light is on. */
class TorchService : Service() {
    private val watch: () -> Unit = { if (!Flash.isLit()) stopSelf() else show() }
    private var watching = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Torch.init(this)
        if (intent?.action == ACTION_OFF) { show(); Flash.off(this); return START_NOT_STICKY }
        show()
        if (!watching) { watching = true; Torch.onChange(watch) }
        if (!Flash.isLit()) stopSelf()
        return START_NOT_STICKY
    }

    private fun show() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH) == null)
            nm.createNotificationChannel(NotificationChannel(CH, "Flashlight on", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val off = PendingIntent.getService(this, 1, Intent(this, TorchService::class.java).setAction(ACTION_OFF), PendingIntent.FLAG_IMMUTABLE)
        val what = when (Flash.mode.value) { Mode.STEADY -> "Level ${Torch.level.value} of ${Torch.maxLevel}"; Mode.SOS -> "SOS signal"; Mode.STROBE -> "Strobe" }
        val n = Notification.Builder(this, CH)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle("Flashlight is on")
            .setContentText(what)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Turn off", off).build())
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(7, n)
    }

    override fun onDestroy() {
        watching = false
        Torch.removeListener(watch)
        super.onDestroy()
    }

    companion object {
        const val CH = "torch"
        const val ACTION_OFF = "bd.shad.flash.OFF"
    }
}
