package bd.shad.islam

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.time.LocalDateTime
import java.time.ZoneId

/** Home screen widget: the next prayer and today's five times. It wakes only at prayer times to move on. */
class PrayerWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        runCatching { refresh(ctx) }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action == ACTION) runCatching { refresh(ctx) }
    }

    override fun onDisabled(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java)?.cancel(pending(ctx))
    }

    companion object {
        private const val ACTION = "bd.shad.islam.WIDGET_REFRESH"
        private fun pending(ctx: Context) = PendingIntent.getBroadcast(ctx, 11,
            Intent(ctx, PrayerWidget::class.java).setAction(ACTION), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        fun refresh(ctx0: Context) {
            val ctx = ctx0.applicationContext
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, PrayerWidget::class.java))
            if (ids.isEmpty()) return
            val s = Settings(ctx)
            Lang.bn = s.lang == "bn"
            val zone = if (s.place != null || s.inBangladesh()) ZoneId.of("Asia/Dhaka") else ZoneId.systemDefault()
            val now = LocalDateTime.now(zone)
            val today = PrayerCalc.forPlace(now.toLocalDate(), s)
            val tomorrow = PrayerCalc.forPlace(now.toLocalDate().plusDays(1), s)
            val next = nextPrayer(now, today, tomorrow)
            val v = RemoteViews(ctx.packageName, R.layout.widget_prayer)
            v.setTextViewText(R.id.w_next_label, (if (next.index == 1) tr("Sunrise") else tr("Next") + ": " + tr(next.name)) + " · " + leftText(next.minutesLeft))
            v.setTextViewText(R.id.w_next_time, fmtTime(next.atMin, s.use24h))
            v.setTextViewText(R.id.w_hijri, HijriCal.of(now.toLocalDate(), s.hijriAdjust).text)
            v.setTextViewText(R.id.w_place, s.placeName())
            val rows = listOf(0, 2, 3, 4, 5)
            val nIds = listOf(R.id.w_n0, R.id.w_n1, R.id.w_n2, R.id.w_n3, R.id.w_n4)
            val tIds = listOf(R.id.w_t0, R.id.w_t1, R.id.w_t2, R.id.w_t3, R.id.w_t4)
            rows.forEachIndexed { k, r ->
                v.setTextViewText(nIds[k], tr(PrayerNames[r]))
                v.setTextViewText(tIds[k], fmtShort(today.minutes[r], s.use24h))
            }
            val open = PendingIntent.getActivity(ctx, 1, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.w_root, open)
            mgr.updateAppWidget(ids, v)
            // Wake once at the next prayer time (or at midnight) to move on; not exact, so it costs no battery.
            val at = now.atZone(zone).plusMinutes(next.minutesLeft.toLong()).plusSeconds(30)
            val mid = now.toLocalDate().plusDays(1).atStartOfDay(zone).plusMinutes(1)
            val whenAt = if (at.isBefore(mid)) at else mid
            ctx.getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(AlarmManager.RTC, whenAt.toInstant().toEpochMilli(), pending(ctx))
        }
    }
}
