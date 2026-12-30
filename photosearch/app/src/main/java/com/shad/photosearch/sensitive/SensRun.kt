package com.shad.photosearch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.shad.syed.core.*

/** The scan itself. One at a time. Every file is noted at once, so it goes on where it stopped, also after the app was closed. */
object SensRun {
    @Volatile var busy = false; private set
    @Volatile var byHand = false; private set
    @Volatile var paused = false
    @Volatile var stop = false
    @Volatile var done = 0; private set
    @Volatile var total = 0; private set
    @Volatile var word = ""; private set

    /** True when nothing is left. [go]: may it go on; it may also wait inside. */
    fun run(c: Context, hand: Boolean, go: () -> Boolean): Boolean { synchronized(this) { if (busy) return false; busy = true; byHand = hand; paused = false; stop = false; done = 0; total = 0; word = "Getting ready" }
        try { if (!Indexer.allowed(c)) return true
            val l = Sens.db(c).left(Sens.files(c)).let { Sens.wanted(it) }; total = l.size; if (l.isEmpty()) { Sens.last = System.currentTimeMillis(); return true }
            val d = Sens.db(c); var news = 0; var shown = System.currentTimeMillis()
            SensFinder(c).use { f -> for (m in l) { if (!on(c, go)) return false; word = ""
                d.begin(m); try { val r = f.file(c, m) { on(c, go) }; if (r == null) { d.undo(m); return false }; d.put(m, r); news += r.size } catch (e: Exception) { android.util.Log.w("Gallery", "could not look at a file", e) } catch (e: OutOfMemoryError) { android.util.Log.w("Gallery", "too big to look at", e) }
                done++; if (news > 0 && System.currentTimeMillis() - shown > 4_000) { shown = System.currentTimeMillis(); news = 0; Sens.load(c) } } }
            Sens.last = System.currentTimeMillis(); return true
        } finally { busy = false; paused = false; word = ""; Sens.load(c) { Sens.gather(c) } } }
    /** waits while it is paused or the phone is warm */
    private fun on(c: Context, go: () -> Boolean): Boolean { val p = c.getSystemService(PowerManager::class.java)
        while (true) { if (stop || !go()) return false; val warm = p.currentThermalStatus >= if (byHand) PowerManager.THERMAL_STATUS_MODERATE else PowerManager.THERMAL_STATUS_LIGHT; if (!paused && !warm) return true; word = if (paused) "Paused" else "Resting, the phone is warm"; Thread.sleep(400) } }
}

/** A scan by hand goes on when the owner leaves the app, with a notification to stop it. */
class SensService : Service() {
    private var lock: PowerManager.WakeLock? = null; private var on = false
    override fun onBind(i: Intent?) = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int { getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("scan", "Reading", NotificationManager.IMPORTANCE_LOW))
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(ID, note())
        if (i?.action == STOP) { SensRun.stop = true; if (!on) end(); return START_NOT_STICKY }; if (on) return START_NOT_STICKY; on = true
        lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "photosearch:sensitive").apply { setReferenceCounted(false) }
        Thread { try { // the charger's own scan makes room for this one
            var n = 0; while (SensRun.busy && n++ < 100) { SensRun.stop = true; Thread.sleep(100) }; SensRun.run(this, true) { true } } catch (e: Throwable) { android.util.Log.e("Gallery", "scan", e) } finally { ui { end() } } }.start(); mainHandler.post(tick); return START_NOT_STICKY }
    private val tick = object : Runnable { override fun run() { if (!on) return; if (!SensRun.paused) lock?.acquire(60_000) else lock?.let { if (it.isHeld) it.release() }; getSystemService(NotificationManager::class.java).notify(ID, note()); mainHandler.postDelayed(this, 3000) } }
    private fun note(): Notification = Notification.Builder(this, "scan").setSmallIcon(android.R.drawable.ic_menu_search).setContentTitle("Gallery").setContentText(SensRun.word.ifEmpty { "Looking through files, ${SensRun.done} of ${SensRun.total}" }).setProgress(maxOf(1, SensRun.total), SensRun.done, SensRun.total == 0)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, HomeActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).setOngoing(true).setOnlyAlertOnce(true)
        .addAction(Notification.Action.Builder(null, "Stop", PendingIntent.getService(this, 61, Intent(this, SensService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)).build()).build()
    private fun end() { on = false; mainHandler.removeCallbacks(tick); lock?.let { if (it.isHeld) it.release() }; stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
    override fun onDestroy() { if (on) SensRun.stop = true; on = false; mainHandler.removeCallbacks(tick); lock?.let { if (it.isHeld) it.release() }; super.onDestroy() }
    companion object { private const val ID = 61; private const val STOP = "stop"
        fun start(c: Context) = c.startForegroundService(Intent(c, SensService::class.java)) }
}

/** The scan by itself: only new files, only on the charger with a dark screen, only when the owner turned it on. */
class SensJob : JobService() {
    @Volatile private var go = true
    override fun onStartJob(p: JobParameters): Boolean { Api.init(this); if (!Sens.auto) return false; go = true; val c = applicationContext
        Thread { val before = Sens.list.size.takeIf { Sens.ready } ?: -1; val since = System.currentTimeMillis(); val all = try { SensRun.run(c, false) { still(c) } } catch (e: Throwable) { android.util.Log.e("Gallery", "scan", e); true }
            Sens.line.execute { val fresh = Sens.list.count { it.seen >= since }; if (all && fresh > 0 && before != Sens.list.size && Sens.tell) tell(c, fresh); ui { jobFinished(p, !all && !SensRun.stop); if (all) plan(c, DAY) } } }.start(); return true }
    override fun onStopJob(p: JobParameters): Boolean { go = false; return Sens.auto }
    private fun still(c: Context): Boolean { val power = c.getSystemService(PowerManager::class.java); val b = c.getSystemService(BatteryManager::class.java); while (go && b.isCharging) { if (!power.isInteractive) return true; Thread.sleep(5_000) }; return false }
    private fun tell(c: Context, n: Int) { val m = c.getSystemService(NotificationManager::class.java); m.createNotificationChannel(NotificationChannel("found", "New in Tools", NotificationManager.IMPORTANCE_LOW))
        m.notify(62, Notification.Builder(c, "found").setSmallIcon(android.R.drawable.ic_menu_gallery).setContentTitle("Gallery").setContentText("$n new to look at in Tools").setAutoCancel(true).setContentIntent(PendingIntent.getActivity(c, 62, Intent(c, HomeActivity::class.java).putExtra("sens", true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()) }
    companion object { private const val JOB = 2806; private const val DAY = 20 * 3_600_000L
        /** when the app opens: soon, on the next charging; after a full run: not before the next day */
        fun plan(c: Context, wait: Long = 60_000) { try { val j = c.getSystemService(JobScheduler::class.java); if (!Sens.auto) { j.cancel(JOB); return }; if (SensRun.busy) return
            if (wait < DAY && j.getPendingJob(JOB)?.minLatencyMillis == wait) return
            j.schedule(JobInfo.Builder(JOB, ComponentName(c, SensJob::class.java)).setRequiresCharging(true).setRequiresBatteryNotLow(true).setMinimumLatency(wait).setPersisted(true).setBackoffCriteria(30_000, JobInfo.BACKOFF_POLICY_LINEAR).build()) } catch (_: Exception) { } } }
}
