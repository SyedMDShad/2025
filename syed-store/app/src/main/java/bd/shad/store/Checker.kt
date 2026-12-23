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

/** Looks for new builds every six hours and tells you when installed apps have updates. */
class CheckWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Prefs.init(applicationContext)
        if (!Prefs.autoCheck) return Result.success()
        val apps = runCatching { Repo.fetch(applicationContext) }.getOrElse { return Result.retry() }
        Prefs.lastCheck = System.currentTimeMillis()
        val pm = applicationContext.packageManager
        var ups = apps.filter { a ->
            val inst = Repo.installedInfo(pm, a.app.pkg)
            actionFor(a.latest, inst?.code) == Action.UPDATE
        }
        Installer.init(applicationContext)
        if (Prefs.autoUpdate && ups.isNotEmpty() && (Prefs.autoMobile || NetState.onWifi(applicationContext))) ups = Installer.updateQuietly(applicationContext, ups)
        Checker.notifyUpdates(applicationContext, ups)
        Checker.notifyNewApps(applicationContext, apps)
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
        val req = PeriodicWorkRequestBuilder<CheckWorker>(6, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build())
            .setInitialDelay(1, TimeUnit.HOURS)
            .build()
        wm.enqueueUniquePeriodicWork("check", ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    fun askNotify(ctx: Context) {
        runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun canNotify(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Tells you once about each app that is new in the store. The first check only learns what is there. */
    fun notifyNewApps(ctx: Context, apps: List<StoreApp>) {
        val now = apps.filter { it.latest != null }.map { it.app.id }.toSet()
        val known = Prefs.knownIds
        Prefs.knownIds = known + now
        if (known.isEmpty() || !canNotify(ctx)) return
        val fresh = apps.filter { it.app.id in now && it.app.id !in known }
        if (fresh.isEmpty()) return
        val open = PendingIntent.getActivity(ctx, 2, Intent(ctx, MainActivity::class.java).putExtra("tab", 0)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val title = if (fresh.size == 1) "New in SYED Store: ${fresh[0].app.name}" else "${fresh.size} new apps in SYED Store"
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(fresh.joinToString(", ") { it.app.name.removePrefix("SYED ") })
            .setContentIntent(open).setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(8, n) }
    }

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
            .setContentText("Tap to update: " + ups.joinToString(", ") { it.app.name.removePrefix("SYED ") })
            .setContentIntent(open).setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(7, n) }
    }
}
