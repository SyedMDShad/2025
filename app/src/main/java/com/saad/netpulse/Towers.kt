package com.saad.netpulse

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object Towers {
    fun key(c: CellRow) = "${c.mcc}-${c.mnc}-${c.tacRaw}-${c.ciRaw}"

    @SuppressLint("MissingPermission")
    fun myLocation(ctx: Context, fresh: Boolean): Location? {
        if (!NetInfo.hasLocation(ctx)) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var best: Location? = null
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)) {
            try {
                val l = lm.getLastKnownLocation(p)
                val b = best
                if (l != null && (b == null || l.time > b.time)) best = l
            } catch (t: Throwable) {
            }
        }
        val b2 = best
        if (fresh && Build.VERSION.SDK_INT >= 30 && (b2 == null || System.currentTimeMillis() - b2.time > 120_000L)) {
            try {
                val latch = CountDownLatch(1)
                var got: Location? = null
                lm.getCurrentLocation(LocationManager.NETWORK_PROVIDER, null, Executor { it.run() },
                    java.util.function.Consumer<Location?> { loc -> got = loc; latch.countDown() })
                latch.await(3, TimeUnit.SECONDS)
                val g = got
                if (g != null) best = g
            } catch (t: Throwable) {
            }
        }
        return best
    }

    fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dp = Math.toRadians(lat2 - lat1)
        val dl = Math.toRadians(lon2 - lon1)
        val a = sin(dp / 2).pow(2) + cos(p1) * cos(p2) * sin(dl / 2).pow(2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    fun direction(lat1: Double, lon1: Double, lat2: Double, lon2: Double): String {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dl = Math.toRadians(lon2 - lon1)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        val b = (Math.toDegrees(atan2(y, x)) + 360) % 360
        val names = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        return names[((b + 22.5) / 45).toInt() % 8]
    }

    fun fmtDist(m: Double): String = if (m < 1000) "${m.toInt()} m" else String.format(java.util.Locale.US, "%.2f km", m / 1000)

    /** Cached tower position; asks OpenCellID if a key is set. Call from a background thread. */
    fun lookup(ctx: Context, c: CellRow): TowerRow? {
        if (c.ciRaw < 0 || c.tacRaw < 0) return null
        val db = Db.get(ctx)
        val k = key(c)
        val cached = db.tower(k)
        val fresh = cached != null && System.currentTimeMillis() - cached.ts < 24 * 3600_000L
        if (cached != null && (cached.src != "none" || fresh)) return if (cached.src == "none") null else cached
        val api = Prefs.s(ctx, "ocidKey").trim()
        if (api.isEmpty()) return null
        val mnc = c.mnc.toIntOrNull() ?: return null
        val url = "https://opencellid.org/cell/get?key=$api&mcc=${c.mcc}&mnc=$mnc&lac=${c.tacRaw}&cellid=${c.ciRaw}&format=json"
        val txt = NetTools.httpGet(url, 8000) ?: return null
        return try {
            val o = JSONObject(txt)
            if (o.has("lat") && o.has("lon")) {
                db.putTower(k, o.getDouble("lat"), o.getDouble("lon"), "OpenCellID")
                db.tower(k)
            } else {
                db.putTower(k, 0.0, 0.0, "none")
                null
            }
        } catch (t: Throwable) {
            null
        }
    }
}
