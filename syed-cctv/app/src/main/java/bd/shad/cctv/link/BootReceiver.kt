package bd.shad.cctv

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Turns sharing back on after the phone restarts or the app updates, if it was on. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx)
        if (Store.shareOn.value) { ShareService.start(ctx) }
        Updater.schedule(ctx)
        // a quiet update must not end the alerts of phone cameras
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) runCatching { bd.shad.cam.ViewerService.sync(ctx) }
    }
}
