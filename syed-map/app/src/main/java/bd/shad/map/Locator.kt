package bd.shad.map

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import bd.shad.map.route.LL

/** Where the person is. GPS works without internet. It only runs while the app is open or a trip is being guided. */
object Locator {
    var last by mutableStateOf<Location?>(null); private set
    val here: LL? get() = last?.let { LL(it.latitude, it.longitude) }
    var off by mutableStateOf(false); private set

    /** The phone gives a position outside Bangladesh. Most often a VPN app does that with a made-up position. */
    var away by mutableStateOf(false); private set

    /** The frame of the map: Bangladesh and a little around it. */
    fun onMap(lat: Double, lon: Double) = lat in 20.3..26.8 && lon in 87.9..92.8

    private var lm: LocationManager? = null
    private var pace = 0L
    private val open = HashSet<String>()
    private val hear = HashSet<(Location) -> Unit>()

    private val listener = object : LocationListener {
        override fun onLocationChanged(l: Location) = accept(l)
        override fun onProviderEnabled(p: String) { off = false }
        override fun onProviderDisabled(p: String) {}
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(p: String?, s: Int, b: android.os.Bundle?) {}
    }

    private fun accept(l: Location) {
        // The map ends at the border. A position far away must never move it there.
        if (!onMap(l.latitude, l.longitude)) {
            if (last == null || l.time - last!!.time > 15_000) away = true
            return
        }
        away = false
        val old = last
        val age = if (old == null) Long.MAX_VALUE else l.time - old.time
        // A rough position from the network must not push away a fresh one from GPS
        val rough = old != null && l.provider != LocationManager.GPS_PROVIDER && age < 12_000 && l.accuracy > old.accuracy * 1.3f
        if (rough) return
        // Some phones leave out the way and the speed. Two positions tell both.
        if (old != null && age in 500..10_000 && l.provider == LocationManager.GPS_PROVIDER) {
            val far = old.distanceTo(l)
            if (!l.hasSpeed()) l.speed = far / (age / 1000f)
            if ((!l.hasBearing() || l.bearing == 0f) && far > 6 && l.speed > 2f) l.bearing = (old.bearingTo(l) + 360) % 360
        }
        last = l
        hear.toList().forEach { it(l) }
    }

    fun listen(f: (Location) -> Unit) { hear += f }
    fun quiet(f: (Location) -> Unit) { hear -= f }

    /** [who] needs the position. "guide" and a map that goes along ask for every second, a still map for less. */
    @SuppressLint("MissingPermission")
    fun start(ctx: Context, who: String) {
        open += who
        val m = lm ?: ctx.applicationContext.getSystemService(LocationManager::class.java).also { lm = it }
        val want = if ("guide" in open || along) 1000L else 3000L
        off = !m.isLocationEnabled
        if (pace == want) return
        runCatching {
            m.removeUpdates(listener)
            val have = m.getProviders(true)
            for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
                if (p !in m.allProviders) continue
                if (p in have) m.getLastKnownLocation(p)?.let { if (System.currentTimeMillis() - it.time < 20 * 60_000) accept(it) }
                m.requestLocationUpdates(p, if (p == LocationManager.GPS_PROVIDER) want else 5000L, 0f, listener, Looper.getMainLooper())
            }
            pace = want
        }
    }

    private var along = false

    /** The map goes along with the position, so it should come every second. */
    fun often(ctx: Context, on: Boolean) {
        along = on
        if (open.isNotEmpty()) start(ctx, open.first())
    }

    fun stop(ctx: Context, who: String) {
        open -= who
        if (open.isEmpty()) {
            runCatching { lm?.removeUpdates(listener) }
            pace = 0
        } else {
            pace = 0
            start(ctx, open.first())
        }
    }

    // ---------------------------------------------------------------- which way the phone points
    /** On a trip: the way of the road under the position. It is steadier than the compass in a car. */
    @Volatile var way: Float? = null
    private var sensors: SensorManager? = null
    private val turn = object : SensorEventListener {
        private val r = FloatArray(9)
        private val o = FloatArray(3)
        override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        override fun onSensorChanged(e: SensorEvent) {
            SensorManager.getRotationMatrixFromVector(r, e.values)
            SensorManager.getOrientation(r, o)
            var d = Math.toDegrees(o[0].toDouble()).toFloat()
            last?.let { d += android.hardware.GeomagneticField(it.latitude.toFloat(), it.longitude.toFloat(), 0f, it.time).declination }
            // While moving, GPS knows better
            val l = last
            val w = way
            if (w != null) d = w
            else if (l != null && l.hasBearing() && l.speed > 2f && System.currentTimeMillis() - l.time < 5000) d = l.bearing
            Engine.point(d)
        }
    }

    fun compass(ctx: Context, on: Boolean) {
        val s = sensors ?: ctx.applicationContext.getSystemService(SensorManager::class.java).also { sensors = it }
        s.unregisterListener(turn)
        if (on) s.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)?.let { s.registerListener(turn, it, SensorManager.SENSOR_DELAY_UI) }
    }
}
