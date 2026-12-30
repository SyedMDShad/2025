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
import android.os.SystemClock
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
    /** nothing is done now: paused by the owner, or the phone cools down */
    @Volatile var resting = false; private set
    /** the page Sensitive is open, so what is found may show at once */
    @Volatile var seen = false

    /** True when nothing is left. [go]: may it go on; it may also wait inside. */
    fun run(c: Context, hand: Boolean, go: () -> Boolean): Boolean { synchronized(this) { if (busy) return false; busy = true; byHand = hand; paused = false; stop = false; done = 0; total = 0; word = "Getting ready" }
        try { if (!Indexer.allowed(c)) return true
            val todo = Sens.wanted(Sens.db(c).left(Sens.files(c))); val (had, met) = Sens.db(c).known(); val l = todo.sortedBy { it.uri.toString() !in had } // what was found by older rules comes first
            total = l.size; if (l.isEmpty()) { Sens.last = System.currentTimeMillis(); Sens.rules = SensRules.NOW; return true }
            val d = Sens.db(c); var news = 0; var shown = System.currentTimeMillis()
            SensFinder(c).use { f -> for (m in l) { if (!on(c, go)) return false; word = ""
                d.begin(m); try { val r = f.file(c, m, m.uri.toString().let { "$it|${m.size}" in met && it !in had }) { on(c, go) }; if (r == null) { d.undo(m); return false }; d.put(m, r); news += r.size } catch (e: Exception) { android.util.Log.w("Gallery", "could not look at a file", e) } catch (e: OutOfMemoryError) { android.util.Log.w("Gallery", "too big to look at", e) }
                done++; if (seen && news > 0 && System.currentTimeMillis() - shown > 20_000) { // reading all lists again is work too: only for somebody who looks, and not often
                    shown = System.currentTimeMillis(); news = 0; Sens.load(c) } } }
            Sens.last = System.currentTimeMillis(); Sens.rules = SensRules.NOW; return true
        } finally { busy = false; paused = false; resting = false; word = ""; Sens.load(c) { Sens.gather(c) } } }
    /** the warmth of the battery in degrees; every app may read it */
    fun warmth(c: Context): Float = (c.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
    private var warm = false; private var looked = 0L
    /** By hand the owner's own limit counts, and after a rest it has to be a degree cooler, so that it does not start and stop all the time. By itself: as the phone says. */
    private fun warm(c: Context, p: PowerManager): Boolean { if (!byHand) return p.currentThermalStatus >= PowerManager.THERMAL_STATUS_LIGHT; val most = Sens.heat; if (most == Sens.ANY) return false; val now = SystemClock.elapsedRealtime(); if (now - looked > 5_000 || resting) { looked = now; val t = warmth(c); warm = t >= if (warm) most - 1f else most.toFloat() }; return warm }
    /** waits while it is paused or the phone is too warm */
    private fun on(c: Context, go: () -> Boolean): Boolean { val p = c.getSystemService(PowerManager::class.java)
        while (true) { if (stop || !go()) { resting = false; return false }; val hot = warm(c, p); if (!paused && !hot) { if (resting) { resting = false; word = "" }; return true }; resting = true; word = if (paused) "Paused" else if (byHand) "Resting, the phone is at ${warmth(c).toInt()} °C. It goes on below ${Sens.heat - 1}" else "Resting, the phone is warm"; val until = SystemClock.elapsedRealtime() + if (paused) 600 else 10_000; val was = Sens.heat; while (!stop && go() && SystemClock.elapsedRealtime() < until && Sens.heat == was && (paused || hot)) { Thread.sleep(400); if (!paused && word == "Paused") break } } }
}

/** A scan by hand goes on when the owner leaves the app, with a notification to stop it. */
class SensService : Service() {
    private var lock: PowerManager.WakeLock? = null; private var on = false
    override fun onBind(i: Intent?) = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int { getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("scan", "Reading", NotificationManager.IMPORTANCE_LOW))
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(ID, note())
        if (i?.action == LOOK) { if (!on) { end(); return START_NOT_STICKY }; lock?.acquire(15_000); wake(); return START_NOT_STICKY }
        if (i?.action == STOP) { SensRun.stop = true; if (!on) end(); return START_NOT_STICKY }; if (on) return START_NOT_STICKY; on = true
        lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "photosearch:sensitive").apply { setReferenceCounted(false) }
        Thread { try { // the charger's own scan makes room for this one
            var n = 0; while (SensRun.busy && n++ < 100) { SensRun.stop = true; Thread.sleep(100) }; SensRun.run(this, true) { true } } catch (e: Throwable) { android.util.Log.e("Gallery", "scan", e) } finally { ui { end() } } }.start(); mainHandler.post(tick); return START_NOT_STICKY }
    private val tick = object : Runnable { override fun run() { if (!on) return; val rest = SensRun.resting; if (!rest) lock?.acquire(60_000) else if (still == 0) lock?.let { if (it.isHeld) it.release() }; val k = if (!rest) 0 else if (SensRun.paused) 1 else 2; if (k != still) { still = k; wake() }
        val t = SensRun.word + SensRun.done / (if (App.visible) 1 else 20); if (t != told) { told = t; getSystemService(NotificationManager::class.java).notify(ID, note()) }; mainHandler.postDelayed(this, if (rest) 5000 else 3000) } }
    /** While it rests the phone may sleep. A clock looks now and then whether it is cool enough; pausing by hand needs no clock. */
    /** 0 at work, 1 paused by hand, 2 cooling down */ private var still = 0; private var told = ""
    private fun wake() { val m = getSystemService(android.app.AlarmManager::class.java); val i = PendingIntent.getService(this, 63, Intent(this, SensService::class.java).setAction(LOOK), PendingIntent.FLAG_IMMUTABLE); if (still == 2 && on) m.setAndAllowWhileIdle(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 120_000, i) else m.cancel(i) }
    private fun note(): Notification = Notification.Builder(this, "scan").setSmallIcon(android.R.drawable.ic_menu_search).setContentTitle("Gallery").setContentText(SensRun.word.ifEmpty { "Looking through files, ${SensRun.done} of ${SensRun.total}" }).setProgress(maxOf(1, SensRun.total), SensRun.done, SensRun.total == 0)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, HomeActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).setOngoing(true).setOnlyAlertOnce(true)
        .addAction(Notification.Action.Builder(null, "Stop", PendingIntent.getService(this, 61, Intent(this, SensService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)).build()).build()
    private fun end() { on = false; wake(); mainHandler.removeCallbacks(tick); lock?.let { if (it.isHeld) it.release() }; stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
    override fun onDestroy() { if (on) SensRun.stop = true; on = false; mainHandler.removeCallbacks(tick); lock?.let { if (it.isHeld) it.release() }; super.onDestroy() }
    companion object { private const val ID = 61; private const val STOP = "stop"; private const val LOOK = "look"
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
