package bd.shad.kitchen

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Kitchen timers. Each running timer has an exact alarm, so it rings on time even when the app
 * is closed or the phone is asleep. The ring is a notification with the phone's alarm sound,
 * repeating until she taps Stop.
 */
object Timers {
    const val CHANNEL = "timers2"
    private const val ACTION_RING = "bd.shad.kitchen.TIMER_RING"
    const val ACTION_STOP = "bd.shad.kitchen.TIMER_STOP"

    fun channel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val ch = NotificationChannel(CHANNEL, L.t("Kitchen timers", "রান্নার টাইমার"), NotificationManager.IMPORTANCE_HIGH).apply {
            description = L.t("Rings when a cooking timer is done", "রান্নার টাইমার শেষ হলে বাজে")
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 400, 600, 400, 600)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(ch)
    }

    fun canNotify(ctx: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    fun start(ctx: Context, label: String, ms: Long): KTimer {
        val now = System.currentTimeMillis()
        val t = KTimer(Repo.nextTimerId(), label.ifBlank { "Timer" }, ms, now + ms)
        Repo.putTimer(t); schedule(ctx, t)
        return t
    }

    fun pause(ctx: Context, t: KTimer) {
        if (t.paused) return
        val left = t.leftMs(System.currentTimeMillis())
        cancelAlarm(ctx, t.id)
        Repo.putTimer(t.copy(pausedLeft = left))
    }

    fun resume(ctx: Context, t: KTimer) {
        if (!t.paused) return
        val n = t.copy(endAt = System.currentTimeMillis() + t.pausedLeft, pausedLeft = -1L)
        Repo.putTimer(n); schedule(ctx, n)
    }

    fun addMinute(ctx: Context, t: KTimer) {
        val now = System.currentTimeMillis()
        val n = if (t.paused) t.copy(pausedLeft = t.pausedLeft + 60_000L, totalMs = t.totalMs + 60_000L)
        else if (t.endAt <= now) t.copy(endAt = now + 60_000L, totalMs = 60_000L)
        else t.copy(endAt = t.endAt + 60_000L, totalMs = t.totalMs + 60_000L)
        Repo.putTimer(n)
        stopRing(ctx, t.id)
        if (!n.paused) schedule(ctx, n)
    }

    fun cancel(ctx: Context, t: KTimer) {
        cancelAlarm(ctx, t.id); stopRing(ctx, t.id); Repo.removeTimer(t.id)
    }

    /** After a phone restart or an update, alarms are gone; set them again for timers still running. */
    fun resync(ctx: Context) {
        val now = System.currentTimeMillis()
        Repo.timers.toList().forEach { t -> if (!t.paused && t.endAt > now) schedule(ctx, t) }
    }

    private fun pending(ctx: Context, id: Int, action: String, flags: Int = PendingIntent.FLAG_UPDATE_CURRENT): PendingIntent? =
        PendingIntent.getBroadcast(ctx, id + if (action == ACTION_STOP) 100_000 else 0,
            Intent(ctx, TimerReceiver::class.java).setAction(action).putExtra("id", id), flags or PendingIntent.FLAG_IMMUTABLE)

    private fun schedule(ctx: Context, t: KTimer) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(ctx, t.id, ACTION_RING) ?: return
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.endAt, pi)
            } else {
                val show = PendingIntent.getActivity(ctx, 1, Intent(ctx, MainActivity::class.java).putExtra("tab", 2),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                am.setAlarmClock(AlarmManager.AlarmClockInfo(t.endAt, show), pi)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "exact alarm refused, using inexact", e)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.endAt, pi)
        }
    }

    private fun cancelAlarm(ctx: Context, id: Int) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        pending(ctx, id, ACTION_RING, PendingIntent.FLAG_NO_CREATE)?.let { am.cancel(it); it.cancel() }
    }

    fun stopRing(ctx: Context, id: Int) = NotificationManagerCompat.from(ctx).cancel(5000 + id)

    fun ring(ctx: Context, t: KTimer) {
        channel(ctx)
        if (!canNotify(ctx)) return
        val open = PendingIntent.getActivity(ctx, 2, Intent(ctx, MainActivity::class.java).putExtra("tab", 2)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = pending(ctx, t.id, ACTION_STOP)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(bd.shad.health.R.drawable.kitchen_ic_stat_timer)
            .setContentTitle(L.t("${t.label} is done", "${t.label} শেষ"))
            .setContentText(Fmt.minutes(((t.totalMs + 59_999) / 60_000).toInt()).let { m -> L.t("Your ${m.ifBlank { "short" }} timer has finished.", "${m.ifBlank { "ছোট" }} টাইমার শেষ হয়েছে।") })
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setDeleteIntent(stop)
            .apply { if (stop != null) addAction(0, L.t("Stop", "বন্ধ"), stop) }
            .build()
        n.flags = n.flags or android.app.Notification.FLAG_INSISTENT
        runCatching { NotificationManagerCompat.from(ctx).notify(5000 + t.id, n) }.onFailure { Log.w(TAG, "notify failed", it) }
    }
}

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Repo.init(ctx)
        val id = intent.getIntExtra("id", -1)
        val t = Repo.timers.firstOrNull { it.id == id }
        when (intent.action) {
            Timers.ACTION_STOP -> {
                Timers.stopRing(ctx, id)
                if (t != null && !t.paused && t.leftMs(System.currentTimeMillis()) == 0L) Repo.removeTimer(id)
            }
            else -> if (t != null && !t.paused) Timers.ring(ctx, t)
        }
    }
}
