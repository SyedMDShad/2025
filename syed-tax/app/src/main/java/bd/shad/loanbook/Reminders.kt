package bd.shad.loanbook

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
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Once a day, at the hour set in Settings, the app looks for loans that are due soon or late and
 * shows one notification for each (up to 6). It needs no internet. The alarm comes back by itself
 * after the phone restarts or the app is updated.
 */
object Reminders {
    private const val CHANNEL = "due"

    fun channel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Due date reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Loans that are due soon or late"
        })
    }

    private fun pending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 7, Intent(ctx, ReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Sets the next daily check. Call after any change to the reminder settings. */
    fun schedule(ctx: Context) {
        Repo.init(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = pending(ctx)
        am.cancel(pi)
        if (!Prefs.remind) return
        val zone = ZoneId.systemDefault()
        var at = LocalDate.now().atTime(LocalTime.of(Prefs.remindHour.coerceIn(0, 23), 0)).atZone(zone)
        if (!at.toInstant().isAfter(java.time.Instant.now().plusSeconds(30))) at = at.plusDays(1)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toInstant().toEpochMilli(), pi)
        Log.i(TAG, "next reminder check at $at")
    }

    fun canNotify(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Shows today's reminders. Returns how many loans it told about. */
    fun check(ctx: Context, force: Boolean = false): Int {
        Repo.init(ctx)
        val today = LedgerClock.today()
        if (!force && Prefs.lastRemindDay == today) return 0
        val list = Ledger.dueSoon(Repo.loans.toList(), today, Prefs.remindBefore)
        Prefs.lastRemindDay = today
        if (list.isEmpty() || !canNotify(ctx)) return 0
        channel(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        list.take(6).forEachIndexed { i, l ->
            val p = Repo.person(l.personId)?.name ?: "Someone"
            val title = if (l.kind == Kind.LENT) "$p owes you ${Fmt.tk(l.left)}" else "You owe $p ${Fmt.tk(l.left)}"
            val text = Fmt.dueText(l.due!!, today) + " (" + Fmt.date(l.due) + ")" + if (l.note.isNotBlank()) ". " + l.note else ""
            val open = PendingIntent.getActivity(ctx, 100 + i,
                Intent(ctx, MainActivity::class.java).putExtra("loan", l.id).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(bd.shad.tax.R.drawable.loanbook_ic_note).setColor(0xFFB4592F.toInt())
                .setContentTitle(title).setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open).setAutoCancel(true).build()
            runCatching { nm.notify(l.id.hashCode(), n) }
        }
        return list.size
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
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) Reminders.schedule(ctx)
    }
}
