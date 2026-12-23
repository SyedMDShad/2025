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
import android.os.PowerManager

/** Runs only while the light is on. */
class TorchService : Service() {
    private var lastStart = 0
    private var watching = false
    private val watch: () -> Unit = { if (Flash.isLit()) show() else end() }
    /** SOS, strobe and the auto off timer need the phone awake with the screen off. A steady light does not. */
    private val awake by lazy {
        getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "syedflash:light").apply { setReferenceCounted(false) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Torch.init(this)
        lastStart = startId
        // Android brought the service back after closing the app: the light is out, so only the widgets need putting right.
        if (intent == null) { Widgets.updateAll(this); stopSelf(startId); return START_NOT_STICKY }
        if (intent.action == ACTION_OFF) Flash.off(this)
        show()
        if (!watching) { watching = true; Torch.onChange(watch) }
        if (!Flash.isLit()) end()
        return START_STICKY
    }

    /** Ends only if no newer start is on its way, because Android closes the app when that one is cut off. */
    private fun end() {
        if (stopSelfResult(lastStart)) stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun show() {
        if (Torch.blinking || Flash.offAt.value > 0) { if (!awake.isHeld) awake.acquire() } else if (awake.isHeld) awake.release()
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
            .apply { if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }
            .addAction(Notification.Action.Builder(null, "Turn off", off).build())
            .build()
        runCatching {
            if (Build.VERSION.SDK_INT >= 34) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(7, n)
        }
    }

    override fun onDestroy() {
        watching = false
        if (awake.isHeld) awake.release()
        Torch.removeListener(watch)
        super.onDestroy()
    }

    companion object {
        const val CH = "torch"
        const val ACTION_OFF = "bd.shad.flash.OFF"
    }
}
