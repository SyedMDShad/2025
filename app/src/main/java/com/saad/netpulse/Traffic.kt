package com.saad.netpulse

import android.content.Context
import android.net.TrafficStats

/**
 * Permission-free usage counter. Adds the byte delta since the last tick to today's row.
 * Only used when Usage access is NOT granted (otherwise NetworkStatsManager is authoritative).
 */
object Traffic {
    @Synchronized
    fun tick(ctx: Context) {
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        val mrx = TrafficStats.getMobileRxBytes()
        val mtx = TrafficStats.getMobileTxBytes()
        if (rx < 0 || tx < 0 || mrx < 0 || mtx < 0) return
        val tot = rx + tx
        val mob = mrx + mtx
        val lt = Prefs.l(ctx, "tr_t", -1L)
        val lm = Prefs.l(ctx, "tr_m", -1L)
        Prefs.put(ctx, "tr_t", tot)
        Prefs.put(ctx, "tr_m", mob)
        if (lt < 0 || lm < 0) return
        val dt = if (tot >= lt) tot - lt else tot // counters reset after reboot
        var dm = if (mob >= lm) mob - lm else mob
        if (dm > dt) dm = dt
        if (dt == 0L) return
        if (Collector.hasAccess(ctx)) return
        val day = dayOf(System.currentTimeMillis(), 0).toString()
        Db.get(ctx).addDelta(day, dm, dt - dm)
    }
}
