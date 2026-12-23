package bd.shad.pods

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object Notifier {
    const val CH_STATUS = "status"
    const val CH_ALERT = "alerts"
    const val CH_ALERT_QUIET = "alerts_quiet"
    const val CH_POPUP = "popup"
    const val ID_STATUS = 1
    const val ID_POPUP = 2
    const val ID_ALERT = 10

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_STATUS, "AirPods status", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Battery and noise control, always shown while SYED Pods runs"
            setShowBadge(false)
        })
        nm.createNotificationChannel(NotificationChannel(CH_ALERT, "Battery warnings", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "When an AirPod or the case runs low"
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
            enableVibration(true)
        })
        nm.createNotificationChannel(NotificationChannel(CH_ALERT_QUIET, "Battery warnings (silent)", NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(null, null); enableVibration(false)
        })
        nm.createNotificationChannel(NotificationChannel(CH_POPUP, "Case opened", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Battery card when you open the AirPods case"
            setSound(null, null)
        })
    }

    private fun openApp(ctx: Context): PendingIntent =
        PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun action(ctx: Context, what: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(ctx, code, Intent(ctx, ActionReceiver::class.java).setAction(what),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** "64%⚡" while fresh; an older reading carries the time it was read: "64% (2:15 PM)". */
    fun pct(b: Batt) = b.level?.let { "$it%" + if (b.chargingNow()) "⚡" else if (!b.fresh() && b.at > 0) " (${PodsHub.clock(b.at)})" else "" } ?: "–"

    fun summary(s: PodsState): String {
        if (!s.hasData) return if (s.connected) "Reading battery…" else "Not connected"
        return "L ${pct(s.left)}   R ${pct(s.right)}   Case ${pct(s.case)}"
    }

    fun status(ctx: Context, s: PodsState): Notification {
        val title = when {
            s.connected -> s.deviceName.ifBlank { s.model }
            s.nearby -> "${s.model} nearby"
            else -> "SYED Pods"
        }
        val text = summary(s) + if (s.full && s.mode != 0) "  ·  " + PodsHub.modeShort(s.mode) else ""
        val b = NotificationCompat.Builder(ctx, CH_STATUS)
            .setSmallIcon(R.drawable.ic_stat_pods)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(openApp(ctx))
            .setColor(0xFF12B886.toInt())
        if (s.full) {
            b.addAction(0, "ANC", action(ctx, ActionReceiver.MODE_ANC, 1))
            b.addAction(0, "Transparency", action(ctx, ActionReceiver.MODE_TRANSPARENCY, 2))
            b.addAction(0, "Adaptive", action(ctx, ActionReceiver.MODE_ADAPTIVE, 3))
        }
        return b.build()
    }

    fun alert(ctx: Context, id: Int, title: String, text: String) {
        val st = Store(ctx)
        val n = NotificationCompat.Builder(ctx, if (st.alertSound) CH_ALERT else CH_ALERT_QUIET)
            .setSmallIcon(R.drawable.ic_stat_pods)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openApp(ctx))
            .setColor(0xFF12B886.toInt())
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(ID_ALERT + id, n) }
    }

    /** Used when the phone does not allow the floating card. */
    fun popupNote(ctx: Context, s: PodsState) {
        val n = NotificationCompat.Builder(ctx, CH_POPUP)
            .setSmallIcon(R.drawable.ic_stat_pods)
            .setContentTitle(s.deviceName.ifBlank { s.model })
            .setContentText(summary(s))
            .setAutoCancel(true)
            .setTimeoutAfter(10_000)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openApp(ctx))
            .setColor(0xFF12B886.toInt())
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(ID_POPUP, n) }
    }
}
