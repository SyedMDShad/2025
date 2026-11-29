package com.saad.netpulse

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.TrafficStats
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

object Boot {
    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<CollectWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(ctx.applicationContext)
            .enqueueUniquePeriodicWork("collect", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun startService(ctx: Context) {
        try {
            ContextCompat.startForegroundService(ctx, Intent(ctx, SpeedService::class.java))
        } catch (t: Throwable) {
        }
    }

    fun stopService(ctx: Context) {
        ctx.stopService(Intent(ctx, SpeedService::class.java))
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        Boot.schedule(ctx)
        if (Prefs.b(ctx, "svc", true)) Boot.startService(ctx)
    }
}

class CollectWorker(private val c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        try {
            Collector.collect(c, 10)
            NetInfo.logCell(c)
            val last = Prefs.l(c, "lastPush", 0L)
            if (Prefs.b(c, "autoSync", true) && System.currentTimeMillis() - last > 3 * 3600_000L) {
                Sync.push(c)
            }
        } catch (t: Throwable) {
        }
        return Result.success()
    }
}

class SpeedService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: kotlinx.coroutines.Job? = null
    private var lastIconKey = ""
    private var lastIcon: IconCompat? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        ensureChannel()
        val n = build("NetPulse", "…", null, null)
        ServiceCompat.startForeground(this, 1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        if (job == null) job = scope.launch { loop() }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CH) == null) {
            val ch = NotificationChannel(CH, "Speed & usage", NotificationManager.IMPORTANCE_LOW)
            ch.setShowBadge(false)
            nm.createNotificationChannel(ch)
        }
    }

    private fun speedIcon(top: String, bottom: String): IconCompat {
        val key = "$top|$bottom"
        if (key == lastIconKey && lastIcon != null) return lastIcon!!
        val s = 96
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.WHITE
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = 62f
        while (p.measureText(top) > s - 4 && p.textSize > 20f) p.textSize -= 3f
        c.drawText(top, s / 2f, 56f, p)
        p.textSize = 34f
        while (p.measureText(bottom) > s - 2 && p.textSize > 16f) p.textSize -= 2f
        c.drawText(bottom, s / 2f, 92f, p)
        val ic = IconCompat.createWithBitmap(bmp)
        lastIconKey = key
        lastIcon = ic
        return ic
    }

    private fun build(title: String, text: String, icon: IconCompat?, big: String?): Notification {
        val tap = Prefs.s(this, "tap", "app")
        val intent = Intent(this, MainActivity::class.java)
            .putExtra("tab", if (tap == "network") 1 else 0)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(this, CH)
            .setContentTitle(title).setContentText(text)
            .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(pi)
            .setVisibility(if (Prefs.b(this, "hideLock", false)) NotificationCompat.VISIBILITY_SECRET else NotificationCompat.VISIBILITY_PRIVATE)
            .setSmallIcon(icon ?: IconCompat.createWithResource(this, R.drawable.ic_stat))
        if (big != null) b.setStyle(NotificationCompat.BigTextStyle().bigText(big))
        return b.build()
    }

    private suspend fun loop() {
        var lastRx = TrafficStats.getTotalRxBytes()
        var lastTx = TrafficStats.getTotalTxBytes()
        var lastT = SystemClock.elapsedRealtime()
        var tick = 0
        var todayM = 0L
        var todayW = 0L
        var monthM = 0L
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        while (scope.isActive) {
            delay(1000)
            val rx = TrafficStats.getTotalRxBytes()
            val tx = TrafficStats.getTotalTxBytes()
            val t = SystemClock.elapsedRealtime()
            val dt = (t - lastT) / 1000.0
            val down = if (rx >= 0 && lastRx >= 0 && dt > 0) maxOf(0.0, (rx - lastRx) / dt) else 0.0
            val up = if (tx >= 0 && lastTx >= 0 && dt > 0) maxOf(0.0, (tx - lastTx) / dt) else 0.0
            lastRx = rx; lastTx = tx; lastT = t

            if (tick % 30 == 0) {
                try {
                    Collector.collect(this, 1, 0)
                    val sh = Prefs.i(this, "startHour", 0)
                    val today = dayOf(System.currentTimeMillis(), sh)
                    val rows = Db.get(this).daily()
                    rows.lastOrNull { it.day == today.toString() }?.let { todayM = it.m; todayW = it.w }
                    val ym = today.toString().substring(0, 7)
                    monthM = rows.filter { it.day.startsWith(ym) }.sumOf { it.m }
                } catch (t2: Throwable) {
                }
            }
            tick++

            val bits = Prefs.s(this, "units", "bytes") == "bits"
            val title = "↓ ${fmtSpeed(down, bits)}   ↑ ${fmtSpeed(up, bits)}"
            val sb = StringBuilder()
            if (Prefs.b(this, "notifUsage", true)) {
                sb.append("Today: 📶 ${fmtBytes(todayM)}  Wi-Fi ${fmtBytes(todayW)}")
            }
            val limit = Prefs.l(this, "limitMb", 0L)
            if (limit > 0) sb.append("  |  Month ${fmtBytes(monthM)} / ${fmtBytes(limit * 1024 * 1024)}")
            if (Prefs.b(this, "notifSignal", true)) {
                NetInfo.signalPercent(this)?.let { sb.append("  |  Signal $it%") }
            }
            val icon = if (Prefs.b(this, "iconSpeed", true)) {
                val (n, u) = speedParts(down + up, bits)
                speedIcon(n, u)
            } else null
            try {
                nm.notify(1, build(title, sb.toString(), icon, sb.toString()))
            } catch (t3: Throwable) {
            }
        }
    }

    companion object {
        const val CH = "np_speed"
    }
}
