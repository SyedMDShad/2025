package bd.shad.cctv

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Watchdog for sharing: every 15 minutes (or what Settings says), and a moment after the app is swiped away, it starts sharing again if it
 * was turned on and Android stopped it. (Android allows this when the app may run in the background.)
 */
class ShareWatch : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx)
        if (Store.shareOn.value) runCatching { ctx.startForegroundService(Intent(ctx, ShareService::class.java).setAction("recheck")) }
    }

    companion object {
        private fun pi(ctx: Context, code: Int) = PendingIntent.getBroadcast(ctx, code, Intent(ctx, ShareWatch::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        private fun am(ctx: Context) = ctx.getSystemService(android.app.AlarmManager::class.java)

        fun schedule(ctx: Context) = runCatching {
            am(ctx).setInexactRepeating(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP,
                android.os.SystemClock.elapsedRealtime() + Store.wakeMinutes() * 60_000L, Store.wakeMinutes() * 60_000L, pi(ctx, 41))
        }

        fun kick(ctx: Context, delayMs: Long) = runCatching {
            am(ctx).set(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP, android.os.SystemClock.elapsedRealtime() + delayMs, pi(ctx, 42))
        }

        fun cancel(ctx: Context) { runCatching { am(ctx).cancel(pi(ctx, 41)) }; runCatching { am(ctx).cancel(pi(ctx, 42)) } }
    }
}
