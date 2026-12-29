package com.shad.photosearch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.IBinder
import android.os.PowerManager
import com.shad.syed.core.*

class TakeService : Service() {
    private var run = false; private var wake: PowerManager.WakeLock? = null; private var wifi: WifiManager.WifiLock? = null
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int { val nm = getSystemService(NotificationManager::class.java); nm.createNotificationChannel(NotificationChannel("take", "Receiving", NotificationManager.IMPORTANCE_LOW)); nm.createNotificationChannel(NotificationChannel("takeask", "Someone wants to send files", NotificationManager.IMPORTANCE_HIGH)); nm.createNotificationChannel(NotificationChannel("takeend", "Files arrived", NotificationManager.IMPORTANCE_DEFAULT))
        when (i?.action) { "stop" -> Take.end(); "yes" -> Take.question?.answer(true); "no" -> Take.question?.answer(false) }
        try { startForeground(Take.RUN, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) } catch (_: Exception) { Take.trouble = "Android did not let it run in the background, so keep this page open" }
        if (!Take.on) { over(); return START_NOT_STICKY }
        if (!run) { run = true; Thread { try { loop() } finally { hold(false); ui { run = false; if (Take.on) startService(Intent(this, TakeService::class.java)) else over() } } }.start() }; return START_NOT_STICKY }
    private fun over() { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
    private fun loop() { val b = Take.box ?: return; val nm = getSystemService(NotificationManager::class.java); var last = 0L; var k = 0; var shown = ""; var moved = 0L; var told = 0
        while (!b.over && b === Take.box) { val now = System.currentTimeMillis(); val m = b.moved.get(); Take.speed = (Take.speed + (m - last)) / 2; if (m != last) moved = now; last = m; hold(now - moved < 20_000); if (k++ % 3 == 0) Take.open(b)
            val t = text(b); if (t != shown) { shown = t; nm.notify(Take.RUN, note()) }
            val a = b.gots.filter { it.state == Give.ARRIVED }; if (a.size > told && now - moved > 3000) { val x = a.drop(told); told = a.size; nm.notify(Take.END, Notification.Builder(this, "takeend").setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle("${n(x.size, "file")} arrived").setContentText(x.take(3).joinToString(", ") { it.name }).setAutoCancel(true).setContentIntent(Take.page(this)).build()); Lib.load(applicationContext, true) }
            if (now - maxOf(b.lastAt, moved) > 15 * 60_000L) Take.end("Turned off after 15 quiet minutes"); Thread.sleep(1000) }
        Take.speed = 0 }
    private fun text(b: Inbox): String { val l = b.gots; val g = l.lastOrNull { it.state == Give.WAIT }; return if (g != null) "${g.name}, ${fmtBytes(g.out.toDouble())} of ${fmtBytes(g.size.toDouble())}" else l.count { it.state == Give.ARRIVED }.let { if (it == 0) "Other phones and computers can send now" else "${n(it, "file")} arrived" } }
    private fun note(): Notification { val b = Take.box; val g = b?.gots?.lastOrNull { it.state == Give.WAIT }; val x = Notification.Builder(this, "take").setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle(if (g != null) "Receiving" else "Ready to receive").setContentText(b?.let { text(it) } ?: "").setOnlyAlertOnce(true).setOngoing(true).setContentIntent(Take.page(this)).setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        if (g != null) x.setProgress(1000, (g.out * 1000 / maxOf(1, g.size)).toInt(), false); return x.addAction(Notification.Action.Builder(null, "Turn off", PendingIntent.getService(this, 13, Intent(this, TakeService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)).build()).build() }
    @Suppress("DEPRECATION") private fun hold(on: Boolean) { try { if (on) { if (wake == null) { wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gallery:take").apply { setReferenceCounted(false); acquire(6 * 3_600_000L) }; wifi = applicationContext.getSystemService(WifiManager::class.java).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "gallery:take").apply { setReferenceCounted(false); acquire() } } }
        else { wake?.let { if (it.isHeld) it.release() }; wifi?.let { if (it.isHeld) it.release() }; wake = null; wifi = null } } catch (_: Exception) { } }
}
