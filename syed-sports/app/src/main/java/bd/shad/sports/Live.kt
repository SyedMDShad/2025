package bd.shad.sports

import android.Manifest
import android.app.AlarmManager
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/* ============================== notifications ============================== */

object Notifier {
    const val CH_ALERTS = "alerts"
    const val CH_LIVE = "live"
    const val LIVE_ID = 7001

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_ALERTS, "Match alerts", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Start, goals, wickets and results of your teams"
        })
        nm.createNotificationChannel(NotificationChannel(CH_LIVE, "Live score", NotificationManager.IMPORTANCE_LOW).apply {
            description = "The score of your team's match while it is on"
            setShowBadge(false)
        })
    }

    fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun canPost(ctx: Context): Boolean = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun alert(ctx: Context, id: Int, title: String, text: String) {
        if (!canPost(ctx)) return
        channels(ctx)
        val n = NotificationCompat.Builder(ctx, CH_ALERTS)
            .setSmallIcon(R.drawable.ic_note)
            .setColor(0xFF2F6BFF.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(id, n) }
    }

    fun live(ctx: Context, title: String, text: String): Notification {
        channels(ctx)
        return NotificationCompat.Builder(ctx, CH_LIVE)
            .setSmallIcon(R.drawable.ic_note)
            .setColor(0xFF2F6BFF.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openApp(ctx))
            .build()
    }
}

/* ============================== planning ============================== */

object Planner {
    private const val WORK = "plan"

    /** Starts the half-hourly check and works out the next alarm now. Safe to call often. */
    fun plan(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<PlanWorker>(30, TimeUnit.MINUTES).build())
        wm.enqueueUniqueWork("$WORK-now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<PlanWorker>().build())
    }

    fun alarmIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 1, Intent(ctx, MatchAlarmReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun canExact(ctx: Context): Boolean {
        val am = ctx.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
    }

    fun setAlarm(ctx: Context, at: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = alarmIntent(ctx)
        runCatching {
            if (canExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
        Store.putString("next_alarm", at.toString())
    }

    fun cancelAlarm(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java).cancel(alarmIntent(ctx))
        Store.putString("next_alarm", null)
    }

    /** The matches of favourite teams in the next few days (and any live now). */
    suspend fun favouriteMatches(): List<Match> {
        val favs = Store.favourites.toList()
        if (favs.isEmpty()) return emptyList()
        val out = ArrayList<Match>()
        if (favs.any { it.sport == Sport.CRICKET }) out += Feed.cricketRange(-1, 3).first
        val fb = favs.filter { it.sport == Sport.FOOTBALL }
        if (fb.isNotEmpty()) {
            fb.forEach { f -> runCatching { out += Espn.teamSchedule(f.id, true) } }
            runCatching { out += Espn.day(Sport.FOOTBALL, LocalDate.now()).first.flatMap { it.matches } }
        }
        return Feed.distinct(out).filter { Store.follows(it) }
    }

    suspend fun compute(ctx: Context) {
        if (!anyAlertOn()) { cancelAlarm(ctx); return }
        val ms = runCatching { favouriteMatches() }.getOrNull() ?: return
        val now = System.currentTimeMillis()
        if (ms.any { it.live }) {
            // If the tracker just stopped (ESPN's live list can lag), wait a little before starting it again.
            val ended = Store.getString("svc_end")?.toLongOrNull() ?: 0L
            setAlarm(ctx, if (now - ended < 10 * 60_000L) ended + 10 * 60_000L else now + 1000); return
        }
        val next = ms.filter { it.upcoming && it.start > now - 3 * 3600_000L }.minByOrNull { it.start }
        if (next == null) { cancelAlarm(ctx); return }
        setAlarm(ctx, maxOf(now + 1000, next.start - 2 * 60_000L))
    }

    /** true once Live Sports & TV has taken the teams over: this app then stays quiet, so nobody is told twice. */
    fun anyAlertOn() = Store.getBool("moved") != true && (Store.alertStart.value || Store.alertGoals.value || Store.alertWickets.value || Store.alertResult.value || Store.liveBar.value)
}

class PlanWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Store.init(applicationContext)
        Planner.compute(applicationContext)
        Net.trim()
        return Result.success()
    }
}

class MatchAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx)
        if (Planner.anyAlertOn()) LiveService.start(ctx)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx)
        Planner.plan(ctx)
    }
}

/* ============================== live tracker ============================== */

/** Small pure helpers for the alerts, kept apart so they can be unit tested. */
object Alerts {
    data class Snap(val state: String, val s1: String, val s2: String)

    fun goals(score: String): Int? = score.trim().toIntOrNull()

    /** What to tell the user about one match, comparing the last snapshot with now. */
    fun changes(prev: Snap?, m: Match, now: Long): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        val vs = "${m.first.name} vs ${m.second.name}"
        if (m.live && (prev?.state == "pre" || (prev == null && now - m.start in 0..20 * 60_000L))) {
            if (Store.alertStart.value) out += "Match started" to (vs + if (m.leagueName.isNotBlank()) " · ${m.leagueName}" else "")
        }
        if (prev != null && prev.state != "post" && m.state != "pre") {
            if (m.sport == Sport.FOOTBALL) {
                val p1 = goals(prev.s1) ?: 0; val p2 = goals(prev.s2) ?: 0
                val n1 = goals(m.first.score) ?: p1; val n2 = goals(m.second.score) ?: p2
                if ((n1 > p1 || n2 > p2) && Store.alertGoals.value) {
                    val who = if (n1 > p1) m.first.name else m.second.name
                    out += "GOAL! $who" to "${m.first.name} $n1 - $n2 ${m.second.name}" + (if (m.status.isNotBlank() && m.live) " · ${m.status}" else "")
                }
            } else if (Store.alertWickets.value) {
                listOf(prev.s1 to m.first, prev.s2 to m.second).forEach { (old, side) ->
                    val a = Espn.currentInnings(old); val b = Espn.currentInnings(side.score)
                    val sameInnings = Espn.inningsCount(old) == Espn.inningsCount(side.score)
                    val w0 = a?.second; val w1 = b?.second
                    if (sameInnings && w0 != null && w1 != null && w1 > w0) {
                        out += "WICKET! ${side.name}" to "${side.name} ${side.score}" + if (m.detail.isNotBlank()) "\n${m.detail}" else ""
                    } else if (sameInnings && w0 != null && w0 >= 7 && w1 == null && b != null && a != null && b.first >= a.first) {
                        // The score stops showing wickets when the side is all out.
                        out += "WICKET! ${side.name} all out" to "${side.name} ${side.score}" + if (m.detail.isNotBlank()) "\n${m.detail}" else ""
                    }
                }
            }
        }
        if (m.finished && prev != null && prev.state == "in" && Store.alertResult.value) {
            val line = m.detail.ifBlank { if (m.sport == Sport.FOOTBALL) "${m.first.name} ${m.first.score} - ${m.second.score} ${m.second.name}" else m.status }
            out += "Result: $vs" to line
        }
        return out
    }

    fun liveLine(m: Match): String = if (m.sport == Sport.FOOTBALL)
        "${m.first.abbr.ifBlank { m.first.name }} ${m.first.score.ifBlank { "0" }} - ${m.second.score.ifBlank { "0" }} ${m.second.abbr.ifBlank { m.second.name }}" + (if (m.status.isNotBlank()) "  ${m.status}" else "")
    else listOf(m.first, m.second).filter { it.score.isNotBlank() }.joinToString("  ·  ") { "${it.abbr.ifBlank { it.name }} ${it.score}" }
        .ifBlank { "${m.first.name} vs ${m.second.name}" } + if (m.detail.isNotBlank()) "\n${m.detail}" else ""
}

class LiveService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loop: Job? = null
    private var nextId = 7100

    companion object {
        fun start(ctx: Context) {
            val i = Intent(ctx, LiveService::class.java)
            try {
                ContextCompat.startForegroundService(ctx, i)
            } catch (e: Exception) {
                val blocked = Build.VERSION.SDK_INT >= 31 && e is ForegroundServiceStartNotAllowedException
                if (blocked || e is IllegalStateException) {
                    // Android would not let the tracker start. Check once and plan again.
                    Planner.plan(ctx)
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Store.init(this)
        val n = Notifier.live(this, "SYED Sports", "Following your teams")
        val ok = runCatching {
            ServiceCompat.startForeground(this, Notifier.LIVE_ID, n,
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        }.isSuccess
        if (!ok) { stopSelf(); return START_NOT_STICKY }
        if (loop?.isActive != true) loop = scope.launch { run() }
        return START_NOT_STICKY
    }

    private fun loadSnaps(): MutableMap<String, Alerts.Snap> {
        val raw = Store.getString("snaps") ?: return mutableMapOf()
        return runCatching {
            val o = JSONObject(raw)
            o.keys().asSequence().associateWith { k ->
                val v = o.getJSONObject(k); Alerts.Snap(v.optString("st"), v.optString("a"), v.optString("b"))
            }.toMutableMap()
        }.getOrElse { mutableMapOf() }
    }

    private fun saveSnaps(m: Map<String, Alerts.Snap>) {
        val o = JSONObject()
        m.forEach { (k, v) -> o.put(k, JSONObject().put("st", v.state).put("a", v.s1).put("b", v.s2)) }
        Store.putString("snaps", o.toString())
    }

    private suspend fun run() {
        val snaps = loadSnaps()
        var idle = 0
        while (scope.isActive) {
            val favs = Store.favourites.toList()
            val ms = ArrayList<Match>()
            if (favs.any { it.sport == Sport.CRICKET }) runCatching { ms += Espn.current(Sport.CRICKET) }
            if (favs.any { it.sport == Sport.FOOTBALL }) runCatching { ms += Espn.current(Sport.FOOTBALL) }
            val mine = Feed.distinct(ms).filter { Store.follows(it) }
            val now = System.currentTimeMillis()
            for (m in mine) {
                val key = m.sport.key + ":" + m.id
                val prev = snaps[key]
                Alerts.changes(prev, m, now).forEach { (t, x) ->
                    nextId = if (nextId >= 7999) 7100 else nextId + 1
                    Notifier.alert(this, nextId, t, x)
                }
                snaps[key] = Alerts.Snap(m.state, m.first.score, m.second.score)
            }
            if (snaps.size > 60) snaps.keys.toList().take(snaps.size - 60).forEach { snaps.remove(it) }
            saveSnaps(snaps)

            val live = mine.filter { it.live }
            val soon = mine.any { it.upcoming && it.start - now < 20 * 60_000L && now - it.start < 60 * 60_000L }
            if (live.isNotEmpty()) {
                idle = 0
                val title = if (live.size == 1) "${live[0].first.name} vs ${live[0].second.name}" else "${live.size} matches live"
                val text = live.joinToString("\n") { Alerts.liveLine(it) }
                val n = if (Store.liveBar.value) Notifier.live(this, title, text) else Notifier.live(this, "SYED Sports", "Following your teams")
                runCatching { getSystemService(NotificationManager::class.java).notify(Notifier.LIVE_ID, n) }
            } else if (!soon) {
                idle++
                if (idle >= 2) break
            }
            delay(if (live.any { it.sport == Sport.FOOTBALL }) 60_000L else 90_000L)
        }
        Store.putString("svc_end", System.currentTimeMillis().toString())
        Planner.plan(this)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
