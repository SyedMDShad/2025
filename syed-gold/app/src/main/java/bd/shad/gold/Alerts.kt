package bd.shad.gold

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

object Alerts {
    private const val CHANNEL = "price"
    private const val WORK = "rate-check"

    fun channel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Price alerts", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "When the BAJUS gold or silver price changes, or reaches your target"
        })
    }

    /** Starts (or restarts) the background price check. Needs internet; Android picks the exact moment. */
    fun schedule(ctx: Context, replace: Boolean = false) {
        val needed = Prefs.alertChange || Prefs.alertBelow > 0 || Prefs.alertAbove > 0
        val wm = WorkManager.getInstance(ctx)
        if (!needed) { wm.cancelUniqueWork(WORK); return }
        val hours = Prefs.checkHours.coerceIn(1, 12).toLong()
        val req = PeriodicWorkRequestBuilder<RateWorker>(hours, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        wm.enqueueUniquePeriodicWork(WORK, if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun canNotify(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun notify(ctx: Context, id: Int, title: String, text: String) {
        if (!canNotify(ctx)) return
        channel(ctx)
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_note)
            .setColor(0xFFD4AF37.toInt())
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true).build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }

    /** Looks at a new price result and sends the alerts the person turned on. */
    fun afterRefresh(ctx: Context, out: Repo.Outcome) {
        val local = out.local ?: return
        if (out.changed && Prefs.alertChange) {
            val now = local.price(Metal.GOLD, Grade.K22)
            val old = out.previous?.price(Metal.GOLD, Grade.K22)
            val head = if (now != null && old != null) {
                val d = now - old
                when {
                    d > 0.5 -> "Gold price went up ${Fmt.tk(d)}"
                    d < -0.5 -> "Gold price went down ${Fmt.tk(-d)}"
                    else -> "BAJUS changed the silver price"
                }
            } else "BAJUS changed the price"
            val lines = Grade.entries.mapNotNull { g -> local.gold[g]?.let { "${g.label}: ${Fmt.tk(it)}" } }
            val silver = local.silver[Grade.K22]?.let { "  Silver 22K: ${Fmt.tk(it)}" } ?: ""
            notify(ctx, 1, head, "Per vori. " + lines.joinToString(", ") + "." + silver)
        }
        val g = Grade.of(Prefs.alertGrade)
        val p = local.price(Metal.GOLD, g) ?: return
        val below = Prefs.alertBelow
        if (below > 0) {
            if (p <= below && !Prefs.belowSent) {
                notify(ctx, 2, "Gold is at your target", "${g.label} gold is now ${Fmt.tk(p)} per vori, at or below your ${Fmt.tk(below)}.")
                Prefs.belowSent = true
            } else if (p > below) Prefs.belowSent = false
        }
        val above = Prefs.alertAbove
        if (above > 0) {
            if (p >= above && !Prefs.aboveSent) {
                notify(ctx, 3, "Gold passed your mark", "${g.label} gold is now ${Fmt.tk(p)} per vori, at or above your ${Fmt.tk(above)}.")
                Prefs.aboveSent = true
            } else if (p < above) Prefs.aboveSent = false
        }
    }
}

class RateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Repo.init(applicationContext)
        if (Net.webUa == null) Net.webUa = runCatching { android.webkit.WebSettings.getDefaultUserAgent(applicationContext) }.getOrNull()
        val out = runCatching { Repo.refresh(null) }.getOrElse { Log.w(TAG, "worker: ${it.message}"); return Result.retry() }
        Log.i(TAG, "worker check done, local=${out.local != null} changed=${out.changed}")
        Alerts.afterRefresh(applicationContext, out)
        return Result.success()
    }
}
