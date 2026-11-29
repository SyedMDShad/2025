package com.saad.netpulse

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import rikka.shizuku.Shizuku

/**
 * Turns mobile data off/on when the chosen GB limit is used up.
 * Android gives normal apps no way to do this, so it goes through Shizuku (shell `svc data`).
 */
object Blocker {
    const val REQ = 4711

    fun running(): Boolean = try { Shizuku.pingBinder() } catch (t: Throwable) { false }

    fun granted(): Boolean = try {
        running() && !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (t: Throwable) { false }

    fun request() {
        try { if (running()) Shizuku.requestPermission(REQ) } catch (t: Throwable) { }
    }

    fun installed(ctx: Context): Boolean = try {
        ctx.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0); true
    } catch (t: Throwable) { false }

    fun openShizuku(ctx: Context) {
        try {
            val i = ctx.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
            if (i != null) ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (t: Throwable) { }
    }

    /** Runs "svc data enable|disable" as the shell user. Returns true on success. */
    fun setData(enabled: Boolean): Boolean {
        if (!granted()) return false
        return try {
            val m = Shizuku::class.java.getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
            m.isAccessible = true
            val p = m.invoke(null, arrayOf("sh", "-c", "svc data " + if (enabled) "enable" else "disable"), null, null) as Process
            p.waitFor() == 0
        } catch (t: Throwable) {
            false
        }
    }

    private fun note(ctx: Context, id: Int, title: String, text: String) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel("np_alert") == null) {
                nm.createNotificationChannel(NotificationChannel("np_alert", "Data alerts", NotificationManager.IMPORTANCE_DEFAULT))
            }
            nm.notify(id, NotificationCompat.Builder(ctx, "np_alert").setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title).setContentText(text).setAutoCancel(true).build())
        } catch (t: Throwable) { }
    }

    /** Called about every 30 s with the mobile bytes used in the current pack (or month). */
    fun enforce(ctx: Context, usedBytes: Long) {
        val limit = Prefs.l(ctx, "blockMb", 0L) * 1024L * 1024L
        val blocked = Prefs.b(ctx, "blockedByUs", false)
        if (limit <= 0L) {
            if (blocked && setData(true)) Prefs.put(ctx, "blockedByUs", false)
            return
        }
        if (usedBytes >= limit && !blocked) {
            if (setData(false)) {
                Prefs.put(ctx, "blockedByUs", true)
                note(ctx, 2001, L.t("Mobile data turned off", "মোবাইল ডেটা বন্ধ করা হয়েছে"), L.t("Your ${fmtBytes(limit)} limit is used up.", "আপনার ${fmtBytes(limit)} লিমিট শেষ।"))
            } else if (!Prefs.b(ctx, "blockWarned", false)) {
                Prefs.put(ctx, "blockWarned", true)
                note(ctx, 2002, L.t("Limit reached – cannot block", "লিমিট শেষ – ব্লক করা যায়নি"), L.t("Start Shizuku and allow NetPulse, then data will be turned off automatically.", "Shizuku চালু করে NetPulse-কে অনুমতি দিন, তাহলে ডেটা নিজে বন্ধ হবে।"))
            }
        } else if (usedBytes < limit && blocked) {
            if (setData(true)) {
                Prefs.put(ctx, "blockedByUs", false)
                Prefs.put(ctx, "blockWarned", false)
                note(ctx, 2003, L.t("Mobile data turned on", "মোবাইল ডেটা চালু করা হয়েছে"), L.t("Usage is below your limit again.", "ব্যবহার আবার লিমিটের নিচে।"))
            }
        }
    }
}
