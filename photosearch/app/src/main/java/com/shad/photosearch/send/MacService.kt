package com.shad.photosearch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import com.shad.syed.core.*
import java.io.File
import java.io.IOException

/** Brings files from the MacBook, also while other apps are used. */
class MacService : Service() {
    companion object { private val line = java.util.concurrent.ConcurrentLinkedQueue<MacTalk.Item>(); @Volatile var busy = false; @Volatile var all = 0; @Volatile var done = 0; @Volatile var bad = 0; @Volatile var out = 0L; @Volatile var size = 0L; @Volatile var stop = false; @Volatile var why = ""
        fun get(c: Context, l: List<MacTalk.Item>) { if (!busy) { all = 0; done = 0; bad = 0; out = 0; size = 0; why = "" }; stop = false; line += l; all += l.size; size += l.sumOf { it.size }; c.startForegroundService(Intent(c, MacService::class.java)) }
        val word get() = if (busy) "${done + bad} of $all, ${fmtBytes(out.toDouble())} of ${fmtBytes(size.toDouble())}" else if (all == 0) "" else "${n(done, "file")} arrived" + (if (bad > 0) ", $bad did not. $why" else "") }
    override fun onBind(i: Intent?): IBinder? = null
    private fun note(): Notification { getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("mac", "Files from the MacBook", NotificationManager.IMPORTANCE_LOW)); return Notification.Builder(this, "mac").setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle("From ${Mac.name}").setContentText(word).setOnlyAlertOnce(true).setOngoing(true).setContentIntent(Take.page(this)).setProgress(1000, (out * 1000 / maxOf(1, size)).toInt(), false).build() }
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int { try { startForeground(47, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) } catch (_: Exception) { }; if (busy) return START_NOT_STICKY; busy = true
        val wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gallery:mac").apply { setReferenceCounted(false); acquire(3 * 3_600_000L) }
        Thread { try { work() } finally { busy = false; try { wake.release() } catch (_: Exception) { }; Lib.load(applicationContext, true); ui { stopForeground(STOP_FOREGROUND_REMOVE); if (line.isEmpty() || stop) { line.clear(); stopSelf() } else startService(Intent(this, MacService::class.java)) } } }.start(); return START_NOT_STICKY }
    private fun work() { val nm = getSystemService(NotificationManager::class.java); var t = Mac.find(); val part = File(Take.files, ".part").apply { mkdirs(); try { File(this, ".nomedia").createNewFile() } catch (_: Exception) { } }; var told = 0L
        while (!stop) { val x = line.poll() ?: break; var ok = false; val to = File(part, "mac-${System.nanoTime()}")
            for (k in 1..3) { if (stop) break; val was = out; try { val m = t ?: Mac.find().also { t = it } ?: throw IOException("${Mac.name} was not found"); if (part.usableSpace < x.size + (200L shl 20)) { why = "Not enough space"; break }
                    m.take(x.path, x.size, to) { out += it; if (stop) throw IOException("stopped"); val now = System.currentTimeMillis(); if (now - told > 1000) { told = now; nm.notify(47, note()) } }; Take.save(applicationContext, to, Inbox.clean(x.name), x.time); ok = true; break } catch (e: Exception) { out = was; why = e.message ?: ""; if (e is MacTalk.No) break; t = null; Thread.sleep(800L * k) } }
            to.delete(); if (ok) done++ else { bad++; out += x.size } } }
}
