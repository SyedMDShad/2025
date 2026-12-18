package bd.shad.islam

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.*

/** Keeps "My location" following the phone: checked when the app opens and every time it comes back to the screen. */
object Loc {
    var busy by mutableStateOf(false)
    var msg by mutableStateOf("")

    fun allowed(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    suspend fun refresh(ctx: Context, s: Settings, force: Boolean = false) {
        if ((!s.autoLoc && !force) || busy || !allowed(ctx)) return
        busy = true
        try {
            val l = withContext(Dispatchers.IO) { runCatching { findLocation(ctx) }.getOrNull() }
            if (l == null) { if (force) msg = "Could not find your location. Turn on location and try again."; return }
            val moved = s.myLat.isNaN() || km(s.myLat, s.myLon, l.latitude, l.longitude) > 1.0
            s.myLat = l.latitude; s.myLon = l.longitude
            if (force) s.autoLoc = true
            msg = ""
            if (moved || s.myName.isBlank()) s.myName = withContext(Dispatchers.IO) { nameFor(ctx, l.latitude, l.longitude) }
        } finally { busy = false }
    }

    fun km(a: Double, b: Double, c: Double, d: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(c - a); val dLon = Math.toRadians(d - b)
        val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(a)) * cos(Math.toRadians(c)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(h))
    }

    @Suppress("DEPRECATION")
    private fun nameFor(ctx: Context, lat: Double, lon: Double): String {
        try {
            if (Geocoder.isPresent()) {
                val a = Geocoder(ctx, Locale.ENGLISH).getFromLocation(lat, lon, 1)?.firstOrNull()
                if (a != null) {
                    val n = listOfNotNull(a.subLocality ?: a.locality, a.subAdminArea ?: a.adminArea).distinct().joinToString(", ")
                    if (n.isNotBlank()) return n
                }
            }
        } catch (e: Exception) { Log.w(TAG, "geocoder", e) }
        val near = Places.minByOrNull { km(lat, lon, it.lat, it.lon) }
        if (near != null && km(lat, lon, near.lat, near.lon) < 30) return "Near ${near.name}"
        return "%.2f, %.2f".format(lat, lon)
    }
}
