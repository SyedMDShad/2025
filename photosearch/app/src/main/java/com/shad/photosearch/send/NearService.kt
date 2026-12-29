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

/** Keeps the transfer going while other apps are used or the screen is off. */
class NearService : Service() {
    private var run = false; private var wake: PowerManager.WakeLock? = null; private var wifi: WifiManager.WifiLock? = null; private lateinit var nm: NotificationManager
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int { nm = getSystemService(NotificationManager::class.java); nm.createNotificationChannel(NotificationChannel("near", "Sending nearby", NotificationManager.IMPORTANCE_LOW)); nm.createNotificationChannel(NotificationChannel("nearend", "Sending finished", NotificationManager.IMPORTANCE_DEFAULT))
        if (i?.action == "cancel") Near.round?.close("Cancelled")
        val r = Near.round; try { startForeground(RUN, note(r), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) } catch (e: Exception) { Near.trouble = "Android did not let it run in the background, so keep this page open"; if (r == null) stopSelf() }
        if (r == null) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY }
        if (!run) { run = true; Thread { try { loop() } finally { hold(false); ui { run = false; if (Near.busy) startService(Intent(this, NearService::class.java)) else { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() } } } }.start() }; return START_NOT_STICKY }
    private fun loop() { var r = Near.round ?: return; var last = 0L; var k = 0; var shown = ""; var moved = 0L
        while (true) { val x = Near.round ?: return; if (x !== r) { finish(r); r = x; last = 0; moved = 0 }; if (r.over) break
            val m = Near.tick(r, last); if (m != last || r.pushing) moved = System.currentTimeMillis(); last = m; hold(System.currentTimeMillis() - moved < 20_000); if (k++ % 3 == 0) Near.open(r)
            val t = text(r); if (t != shown) { shown = t; nm.notify(RUN, note(r)) }; Thread.sleep(1000) }
        Near.gates.forEach { it.close() }; Near.speed = 0; finish(r) }
    private fun finish(r: Round) { if (r.done == 0 && r.end?.startsWith("Cancelled") == true) return; Near.keep(this, r)
        nm.notify(END, Notification.Builder(this, "nearend").setSmallIcon(android.R.drawable.stat_sys_upload_done).setContentTitle(if (r.done == r.gives.size) "Sending finished" else if (r.done == 0) "Nothing was sent" else "Sending stopped").setContentText(Near.words(r)).setStyle(Notification.BigTextStyle().bigText(Near.words(r) + if (r.gives.any { it.state == Give.ARRIVED }) "\nThey stay on this phone. Tap if you want to delete them here." else "")).setAutoCancel(true).setContentIntent(open(2)).apply { if (r.gives.any { it.state == Give.ARRIVED }) addAction(Notification.Action.Builder(null, "Delete from phone…", open(2)).build()) }.build()) }
    private fun open(k: Int) = PendingIntent.getActivity(this, k, Intent(this, NearActivity::class.java).putExtra("end", k == 2).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun text(r: Round) = if (r.waiting) "The connection is gone. It goes on by itself when it is back" else if (r.moved.get() == 0L && r.mac.isEmpty()) "Waiting for the other phone or computer" else "${r.done} of ${r.gives.size}, ${fmtBytes(r.sent.toDouble())} of ${fmtBytes(r.bytes.toDouble())}" + if (Near.speed > 1000) ", ${fmtBytes(Near.speed.toDouble())}/s" else ""
    private fun note(r: Round?): Notification { val b = Notification.Builder(this, "near").setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle(r?.let { "Sending ${n(it.gives.size, "file")}" } ?: "Sending").setOnlyAlertOnce(true).setOngoing(true).setContentIntent(open(1)).setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        if (r != null) { b.setContentText(text(r)); if (r.moved.get() > 0) b.setProgress(1000, (r.sent * 1000 / maxOf(1, r.bytes)).toInt(), false) }
        val no = PendingIntent.getService(this, 3, Intent(this, NearService::class.java).setAction("cancel"), PendingIntent.FLAG_IMMUTABLE); return b.addAction(Notification.Action.Builder(null, "Cancel", no).build()).build() }
    @Suppress("DEPRECATION") private fun hold(on: Boolean) { try { if (on) { if (wake == null) { wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gallery:near").apply { setReferenceCounted(false); acquire(6 * 3_600_000L) }; wifi = applicationContext.getSystemService(WifiManager::class.java).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "gallery:near").apply { setReferenceCounted(false); acquire() } } }
        else { wake?.let { if (it.isHeld) it.release() }; wifi?.let { if (it.isHeld) it.release() }; wake = null; wifi = null } } catch (_: Exception) { } }
    companion object { const val RUN = 41; const val END = 42 }
}
