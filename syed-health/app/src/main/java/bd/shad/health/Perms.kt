package bd.shad.health

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/** What the phone must allow so medicine alarms always ring, and where to turn each one on. */
object Perms {
    fun notes(ctx: Context) = Notes.allowed(ctx)
    fun exact(ctx: Context) = Alarms.canExact(ctx)
    fun fullScreen(ctx: Context) = Build.VERSION.SDK_INT < 34 ||
        ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
    fun battery(ctx: Context) = (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)
    fun allGood(ctx: Context) = notes(ctx) && exact(ctx) && fullScreen(ctx) && battery(ctx)

    @SuppressLint("BatteryLife")
    fun askBattery(ctx: Context) {
        val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName))
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { openAppInfo(ctx) }
    }

    fun askExact(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 31) runCatching {
            ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { openAppInfo(ctx) }
    }

    fun askFullScreen(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 34) runCatching {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + ctx.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { openAppInfo(ctx) }
    }

    fun openNoteSettings(ctx: Context) {
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { openAppInfo(ctx) }
    }

    fun openAppInfo(ctx: Context) {
        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
