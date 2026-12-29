package bd.shad.cctv

import android.content.Context
import android.content.Intent

/** Alarm: background update check. */
class UpdateWatch : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val r = goAsync()
        Thread { try { Updater.autoRun(ctx) } finally { r.finish() } }.start()
    }
}

/** What the package installer says about an update. */
class UpdateResult : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val st = intent.getIntExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, -999)
        if (st == android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = (if (android.os.Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                           else intent.getParcelableExtra(Intent.EXTRA_INTENT)) ?: return
            if (Nav.visible) runCatching { ctx.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { Updater.notifyTap(ctx, confirm, "A new version is ready. Tap to install it.") }
            else Updater.notifyTap(ctx, confirm, "A new version is ready. Tap to install it.")
        } else if (st != android.content.pm.PackageInstaller.STATUS_SUCCESS && Nav.visible) {
            // The phone stopped the app's own install (not you): its normal installer gets the same file.
            val why = intent.getStringExtra(android.content.pm.PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""
            if (!why.contains("rejected", true)) runCatching { Updater.phoneInstall(ctx) }
        }
    }
}
