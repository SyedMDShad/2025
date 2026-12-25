package bd.shad.moving

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Local reminders, no internet needed:
 *  - a task's own reminder at the day and time set on the task;
 *  - once a day (at the hour in Settings) a note about tasks due today or late;
 *  - 3 days and 1 day before the moving day, and on the day itself.
 * Only one alarm is set at a time (the next one due). It comes back after a restart or an update.
 */
object Reminders {
    private const val CH_TASKS = "tasks"
    private const val CH_DAILY = "daily"

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_TASKS, "Task reminders", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Reminders you set on a task"
        })
        nm.createNotificationChannel(NotificationChannel(CH_DAILY, "Daily moving plan", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Tasks due today or late, and the moving day countdown"
        })
    }

    private fun pending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 7, Intent(ctx, ReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun digestTime(now: Long): Long {
        val zone = ZoneId.systemDefault()
        var at = LocalDate.now(zone).atTime(LocalTime.of(Prefs.remindHour.coerceIn(0, 23), 0)).atZone(zone).toInstant().toEpochMilli()
        if (at <= now + 30_000 || Prefs.lastDigestDay == Clock.today()) at = LocalDate.now(zone).plusDays(1)
            .atTime(LocalTime.of(Prefs.remindHour.coerceIn(0, 23), 0)).atZone(zone).toInstant().toEpochMilli()
        return at
    }

    /** Sets the next alarm. Call after any change to reminders or tasks with reminders. */
    fun schedule(ctx: Context) {
        Repo.init(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = pending(ctx)
        am.cancel(pi)
        val now = System.currentTimeMillis()
        val times = ArrayList<Long>()
        if (Prefs.remind || Prefs.remindMoveDay) times.add(digestTime(now))
        Repo.tasks.filter { !it.done && !it.reminded && it.remindAt > 0 }.forEach { times.add(maxOf(it.remindAt, now + 5_000)) }
        val next = times.minOrNull() ?: return
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
        Log.i(TAG, "next reminder at ${Instant.ofEpochMilli(next)}")
    }

    fun canNotify(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openIntent(ctx: Context, code: Int, taskId: String? = null): PendingIntent = PendingIntent.getActivity(ctx, code,
        Intent(ctx, MainActivity::class.java).apply { if (taskId != null) putExtra("task", taskId) }
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun show(ctx: Context, channel: String, id: Int, title: String, text: String, open: PendingIntent) {
        if (!canNotify(ctx)) return
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(bd.shad.build.R.drawable.moving_ic_note).setColor(0xFF3A3F8C.toInt())
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true).build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }

    /** Shows what is due now. Returns how many notifications it made. */
    fun check(ctx: Context, forceDigest: Boolean = false): Int {
        Repo.init(ctx)
        channels(ctx)
        val now = System.currentTimeMillis()
        var shown = 0
        // Task reminders that have come due.
        val due = Repo.tasks.filter { !it.done && !it.reminded && it.remindAt in 1..(now + 60_000) }
        due.forEachIndexed { i, t ->
            val m = Repo.move(t.moveId)
            show(ctx, CH_TASKS, t.id.hashCode(), t.title, (m?.name ?: "Move") + if (t.note.isNotBlank()) ". " + t.note else "", openIntent(ctx, 200 + i, t.id))
            shown++
        }
        if (due.isNotEmpty()) {
            val ids = due.map { it.id }.toSet()
            for (i in Repo.tasks.indices) if (Repo.tasks[i].id in ids) Repo.tasks[i] = Repo.tasks[i].copy(reminded = true)
            Repo.save()
        }
        // The daily note, once a day at or after the set hour.
        val today = Clock.today()
        val hourNow = LocalTime.now().hour
        if (forceDigest || (Prefs.lastDigestDay != today && hourNow >= Prefs.remindHour)) {
            Prefs.lastDigestDay = today
            Repo.moves.filter { !it.done }.forEachIndexed { i, m ->
                val left = m.daysLeft(today)
                if (Prefs.remindMoveDay && left != null && left in listOf(3L, 1L, 0L)) {
                    val t = when (left) { 0L -> "Today is moving day"; 1L -> "Moving tomorrow"; else -> "Moving in 3 days" }
                    val p = Plan.progress(m, Repo.tasks, Repo.boxes, Repo.expenses, today)
                    show(ctx, CH_DAILY, ("day" + m.id).hashCode(), "$t: ${m.name}",
                        "${p.tasksTotal - p.tasksDone} tasks left, ${p.boxesPacked} of ${p.boxes} boxes packed.", openIntent(ctx, 300 + i))
                    shown++
                }
                if (Prefs.remind) {
                    val open = Repo.tasksOf(m.id).filter { !it.done && (it.due(m)?.let { d -> d <= today } ?: false) }
                    if (open.isNotEmpty()) {
                        val late = open.count { it.late(m, today) }
                        val title = if (late > 0) "${open.size} tasks to do (${late} late)" else "${open.size} tasks for today"
                        val text = open.sortedBy { it.due(m) }.take(4).joinToString("\n") { "• " + it.title } +
                            if (open.size > 4) "\n+ ${open.size - 4} more" else ""
                        show(ctx, CH_DAILY, ("tasks" + m.id).hashCode(), "$title: ${m.name}", text, openIntent(ctx, 400 + i))
                        shown++
                    }
                }
            }
        }
        return shown
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        runCatching { Reminders.check(ctx) }.onFailure { Log.w(TAG, "check failed: ${it.message}") }
        Reminders.schedule(ctx)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        runCatching { Reminders.schedule(ctx) }
    }
}
