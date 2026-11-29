package com.saad.netpulse

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.Process
import java.time.LocalDate

object Collector {
    fun hasAccess(ctx: Context): Boolean {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun total(nsm: NetworkStatsManager, type: Int, s: Long, e: Long): Long = try {
        val b = nsm.querySummaryForDevice(type, null, s, e)
        b.rxBytes + b.txBytes
    } catch (t: Throwable) {
        -1L
    }

    private fun keyFor(ctx: Context, uid: Int, cache: HashMap<Int, String>): String = cache.getOrPut(uid) {
        when (uid) {
            NetworkStats.Bucket.UID_TETHERING -> "tether"
            NetworkStats.Bucket.UID_REMOVED -> "removed"
            1000 -> "android"
            else -> try {
                ctx.packageManager.getPackagesForUid(uid)?.firstOrNull() ?: "uid:$uid"
            } catch (t: Throwable) {
                "uid:$uid"
            }
        }
    }

    private fun perApp(nsm: NetworkStatsManager, ctx: Context, type: Int, s: Long, e: Long, cache: HashMap<Int, String>): Map<String, Long> {
        val m = HashMap<String, Long>()
        try {
            val st = nsm.querySummary(type, null, s, e)
            val b = NetworkStats.Bucket()
            while (st.hasNextBucket()) {
                st.getNextBucket(b)
                val k = keyFor(ctx, b.uid, cache)
                m[k] = (m[k] ?: 0L) + b.rxBytes + b.txBytes
            }
            st.close()
        } catch (t: Throwable) {
        }
        return m
    }

    /** Snapshot the last [days] days into the permanent database. */
    fun collect(ctx: Context, days: Int, appDays: Int = 2) {
        if (!hasAccess(ctx)) return
        val nsm = ctx.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
        val db = Db.get(ctx)
        val sh = Prefs.i(ctx, "startHour", 0)
        val now = System.currentTimeMillis()
        val today = dayOf(now, sh)
        val cache = HashMap<Int, String>()
        for (i in 0 until days) {
            val d: LocalDate = today.minusDays(i.toLong())
            val (s, e) = dayRange(d, sh)
            if (s > now) continue
            val end = minOf(e, now)
            val m = total(nsm, ConnectivityManager.TYPE_MOBILE, s, end)
            val w = total(nsm, ConnectivityManager.TYPE_WIFI, s, end)
            if (m < 0 && w < 0) continue
            db.upsertDay(d.toString(), maxOf(m, 0L), maxOf(w, 0L))
            if (i < appDays) {
                val am = perApp(nsm, ctx, ConnectivityManager.TYPE_MOBILE, s, end, cache)
                val aw = perApp(nsm, ctx, ConnectivityManager.TYPE_WIFI, s, end, cache)
                for (k in am.keys + aw.keys) db.upsertApp(d.toString(), k, am[k] ?: 0L, aw[k] ?: 0L)
            }
        }
    }

    fun appLabel(ctx: Context, key: String): String = when {
        key == "tether" -> L.t("Hotspot / Tethering", "হটস্পট / টিথারিং")
        key == "removed" -> L.t("Removed apps", "মুছে ফেলা অ্যাপ")
        key == "android" -> "Android System"
        key.startsWith("uid:") -> key
        else -> try {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(key, 0)).toString()
        } catch (t: Throwable) {
            key
        }
    }
}
