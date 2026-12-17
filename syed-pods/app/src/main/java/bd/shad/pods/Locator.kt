package bd.shad.pods

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Where the AirPods were last with this phone: the phone's own location at that moment. */
data class Spot(val lat: Double, val lon: Double, val acc: Float, val time: Long, val kind: String)

object Locator {
    fun allowed(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == 0 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == 0

    fun always(ctx: Context) = Build.VERSION.SDK_INT < 29 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == 0

    fun last(ctx: Context): Spot? = runCatching {
        val o = JSONObject(Store(ctx).lastSpot)
        Spot(o.getDouble("a"), o.getDouble("o"), o.optDouble("c", 0.0).toFloat(), o.getLong("t"), o.optString("k"))
    }.getOrNull()

    private fun save(ctx: Context, l: Location, kind: String) {
        Store(ctx).lastSpot = JSONObject().put("a", l.latitude).put("o", l.longitude).put("c", l.accuracy.toDouble())
            .put("t", System.currentTimeMillis()).put("k", kind).toString()
        PodsHub.note("Saved where the AirPods were ($kind)")
    }

    /** Saves the phone's location now, as the place the AirPods were last seen. Quietly does nothing without permission. */
    @SuppressLint("MissingPermission")
    fun capture(ctx: Context, kind: String) {
        if (!allowed(ctx)) return
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= 31 && lm.hasProvider(LocationManager.FUSED_PROVIDER)) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.GPS_PROVIDER); add(LocationManager.NETWORK_PROVIDER); add(LocationManager.PASSIVE_PROVIDER)
        }.filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        // A recent known fix first, so something is saved at once.
        val known = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .filter { System.currentTimeMillis() - it.time < 10 * 60_000 }.minByOrNull { it.accuracy }
        if (known != null) save(ctx, known, kind)
        val p = providers.firstOrNull { it != LocationManager.PASSIVE_PROVIDER } ?: return
        if (Build.VERSION.SDK_INT >= 30) runCatching {
            lm.getCurrentLocation(p, null, ContextCompat.getMainExecutor(ctx)) { l ->
                if (l != null && (known == null || l.accuracy <= known.accuracy + 20)) save(ctx, l, kind)
            }
        }
    }

    // ---------- small map from OpenStreetMap tiles ----------
    const val ZOOM = 17
    private val tiles = HashMap<String, Bitmap?>()

    /** Tile x/y (with fraction) of a point at [ZOOM]. */
    fun tileXY(lat: Double, lon: Double): Pair<Double, Double> {
        val n = Math.pow(2.0, ZOOM.toDouble())
        val x = (lon + 180.0) / 360.0 * n
        val r = Math.toRadians(lat)
        val y = (1.0 - Math.log(Math.tan(r) + 1.0 / Math.cos(r)) / Math.PI) / 2.0 * n
        return x to y
    }

    suspend fun tile(x: Int, y: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = "$x/$y"
        synchronized(tiles) { if (tiles.containsKey(key)) return@withContext tiles[key] }
        val bmp = runCatching {
            val c = URL("https://tile.openstreetmap.org/$ZOOM/$x/$y.png").openConnection() as HttpURLConnection
            c.setRequestProperty("User-Agent", "SYED-Pods/1.0 (personal Android app)")
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.inputStream.use { BitmapFactory.decodeStream(it) }.also { c.disconnect() }
        }.getOrNull()
        if (bmp != null) synchronized(tiles) { tiles[key] = bmp }
        bmp
    }
}
