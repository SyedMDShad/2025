package bd.shad.store

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Looks for new builds twice a day and tells you when installed apps have updates. */
class CheckWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Prefs.init(applicationContext)
        if (!Prefs.autoCheck) return Result.success()
        val apps = runCatching { Repo.fetch(applicationContext) }.getOrElse { return Result.retry() }
        Prefs.lastCheck = System.currentTimeMillis()
        val pm = applicationContext.packageManager
        val ups = apps.filter { a ->
            val inst = Repo.installedInfo(pm, a.app.pkg)
            actionFor(a.latest, inst?.code) == Action.UPDATE
        }
        Checker.notifyUpdates(applicationContext, ups)
        return Result.success()
    }
}

object Checker {
    private const val CHANNEL = "updates"

    fun channel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "When your SYED apps have new versions" })
    }

    fun schedule(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        if (!Prefs.autoCheck) { wm.cancelUniqueWork("check"); return }
        val req = PeriodicWorkRequestBuilder<CheckWorker>(12, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(2, TimeUnit.HOURS)
            .build()
        wm.enqueueUniquePeriodicWork("check", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun canNotify(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun notifyUpdates(ctx: Context, ups: List<StoreApp>) {
        val key = ups.joinToString(",") { it.app.id + ":" + it.latest?.build }
        if (ups.isEmpty()) { Prefs.lastNotified = ""; return }
        if (key == Prefs.lastNotified || !canNotify(ctx)) return
        Prefs.lastNotified = key
        val open = PendingIntent.getActivity(ctx, 1, Intent(ctx, MainActivity::class.java).putExtra("tab", 1)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val title = if (ups.size == 1) "${ups[0].app.name} has an update" else "${ups.size} SYED apps have updates"
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(ups.joinToString(", ") { it.app.name.removePrefix("SYED ") })
            .setContentIntent(open).setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(7, n) }
    }
}
