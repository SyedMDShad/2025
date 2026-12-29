package bd.shad.cctv

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf

/** What the sharing phone shows on screen. */
object ShareState {
    val running = mutableStateOf(false)
    val dvrs = mutableStateOf<List<Relay.Target>>(emptyList())
    val viewers = mutableIntStateOf(0)
    val streams = mutableIntStateOf(0)
}

/**
 * Keeps this phone's recorder reachable for the owner's paired phone. Only outgoing connections are used
 * (no port forwarding). Runs in the background with a small notification.
 */
class ShareService : Service() {
    private var relay: Relay? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var wake: PowerManager.WakeLock? = null
    private val main = Handler(Looper.getMainLooper())

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Store.init(this); Net.init(this)
        val n = note("Sharing is on")
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(ID, n)
        if (!Store.shareOn.value) { stopSelf(); return START_NOT_STICKY }
        if (relay == null) {
            @Suppress("DEPRECATION")
            wifiLock = (applicationContext.getSystemService(WIFI_SERVICE) as WifiManager)
                .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "syedcctv:share").apply { setReferenceCounted(false) }
            wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "syedcctv:share")
                .apply { setReferenceCounted(false) }
            val r = Relay(this, Store.shareCode())
            r.onNote = { runCatching { wake?.acquire(60_000) }; main.post { awakeUntil = android.os.SystemClock.elapsedRealtime() + 60_000; awake() } }
            r.onChange = {
                main.post {
                    ShareState.dvrs.value = r.dvrs
                    ShareState.viewers.intValue = r.viewers()
                    ShareState.streams.intValue = r.active.get()
                    val names = r.dvrs.joinToString { it.name.ifBlank { it.model } }
                    awake()
                    nm().notify(ID, note(when {
                        r.dvrs.isEmpty() -> "Sharing is on. No recorder found on this Wi-Fi yet."
                        r.viewers() > 0 -> "Sharing $names. Your phone is watching."
                        else -> "Sharing $names"
                    }))
                }
            }
            relay = r
            watch()
            ShareState.running.value = true
            Thread { r.run() }.apply { name = "relay" }.start()
        } else if (intent?.action == "recheck") {
            // Scheduled wake: look for the recorder again, so a changed address or a restarted recorder is found.
            relay?.let { r -> Thread { runCatching { r.refresh() } }.start() }
        }
        return START_STICKY
    }

    private var awakeUntil = 0L
    private var plugged = false

    /**
     * Fully awake only while a phone is linked, a note is being answered, or this phone is on its charger. The rest of the time it
     * just waits on one quiet line, and the phone may sleep: a note wakes it.
     */
    private fun awake() {
        val r = relay
        val now = android.os.SystemClock.elapsedRealtime()
        val on = r != null && (plugged || r.viewers() > 0 || now < awakeUntil)
        runCatching { if (on) { wake?.acquire(); wifiLock?.acquire() } else { wifiLock?.release(); wake?.release() } }
        main.removeCallbacks(later); if (now < awakeUntil) main.postDelayed(later, awakeUntil - now + 500)
    }
    private val later = Runnable { awake() }

    private val power = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { plugged = i.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) != 0; awake() }
    }
    private var net: android.net.ConnectivityManager.NetworkCallback? = null
    private fun watch() {
        runCatching { registerReceiver(power, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
        val cb = object : android.net.ConnectivityManager.NetworkCallback() {
            private var last = ""
            private fun look() { val id = "${Net.wifi()} ${Net.online()}"; if (last.isNotEmpty() && id != last) relay?.rejoin(); last = id }
            override fun onAvailable(n: android.net.Network) = look()
            override fun onLost(n: android.net.Network) = look()
        }
        val rq = android.net.NetworkRequest.Builder().addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        if (runCatching { getSystemService(android.net.ConnectivityManager::class.java).registerNetworkCallback(rq, cb) }.isSuccess) net = cb
    }
    private fun unwatch() {
        runCatching { unregisterReceiver(power) }
        net?.let { n -> runCatching { getSystemService(android.net.ConnectivityManager::class.java).unregisterNetworkCallback(n) } }; net = null
        main.removeCallbacks(later)
    }

    /** Swiped away from recent apps: come back by itself in a moment. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (Store.shareOn.value) ShareWatch.kick(this, 2000)
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        if (Store.shareOn.value) ShareWatch.kick(this, 5000)
        unwatch()
        relay?.stop(); relay = null
        ShareState.running.value = false
        ShareState.viewers.intValue = 0; ShareState.streams.intValue = 0
        runCatching { wifiLock?.release() }; runCatching { wake?.release() }
        super.onDestroy()
    }

    private fun nm() = getSystemService(NotificationManager::class.java)

    private fun note(text: String): Notification {
        nm().createNotificationChannel(NotificationChannel("share", "Sharing", NotificationManager.IMPORTANCE_LOW))
        val pi = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java).putExtra("open", "share"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, "share").setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("CCTV").setContentText(text).setOngoing(true).setContentIntent(pi).build()
    }

    companion object {
        private const val ID = 32
        fun start(ctx: Context) {
            runCatching { ctx.startForegroundService(Intent(ctx, ShareService::class.java)) }
            ShareWatch.schedule(ctx)
        }
        fun stop(ctx: Context) { ShareWatch.cancel(ctx); ctx.stopService(Intent(ctx, ShareService::class.java)) }
        fun restart(ctx: Context) { stop(ctx); Handler(Looper.getMainLooper()).postDelayed({ start(ctx) }, 800) }
    }
}
