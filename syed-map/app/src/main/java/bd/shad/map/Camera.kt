package bd.shad.map

import android.view.Choreographer
import bd.shad.map.route.LL
import org.oscim.core.MapPosition
import org.oscim.core.MercatorProjection
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Moves the map and the position dot together, once for every picture the screen shows.
 *
 * GPS gives a position once a second or slower. Between two of them the dot goes on with the known speed, and every new
 * position is reached softly, so nothing jumps. When nothing moves, nothing is drawn, which saves the battery.
 */
class Camera(private val map: org.oscim.map.Map, private val dot: (x: Double, y: Double, accuracy: Double) -> Unit) : Choreographer.FrameCallback {
    // ---- the newest position
    private var fixX = 0.0
    private var fixY = 0.0
    private var fixSpeed = 0f
    private var fixCourse: Float? = null
    private var fixAccuracy = 0.0
    private var fixAt = 0L
    private var hasFix = false
    // ---- where the dot is drawn
    private var x = 0.0
    private var y = 0.0
    private var accuracy = 0.0

    // ---- following
    var follow = false
        set(v) { if (field != v) { field = v; if (v) { fly = null; wake() } } }
    /** While a trip is guided: turned the way of the trip, tilted, and the dot low on the screen. */
    private var guided = false
    private var walk = false
    /** The zoom chosen with two fingers while following, null for the usual one. */
    private var ownZoom: Double? = null

    // ---- one move from here to there
    private class Fly(val from: MapPosition, val to: MapPosition, val turn: Float, val start: Long, val ms: Long, val lift: Float)
    private var fly: Fly? = null

    private var lift = 0f
    private var touched = false
    private var touchZoom = 0.0
    private var running = false
    private var last = 0L

    // ---- the arrow
    private var headingTo: Float? = null
    @Volatile var heading: Float? = null; private set

    fun point(deg: Float?) {
        headingTo = deg
        if (deg == null) heading = null else if (heading == null) heading = deg
        val h = heading ?: return
        if (abs(turn(h, deg!!)) > 2.5f) wake()
    }

    fun fix(p: LL, acc: Float, speed: Float, course: Float?) {
        val nx = MercatorProjection.longitudeToX(p.lon)
        val ny = MercatorProjection.latitudeToY(p.lat)
        val m = metre(p.lat)
        val away = hypot(nx - fixX, ny - fixY) / m
        // Someone who stands still doesn't walk around the block: small jumps of GPS are not shown
        if (hasFix && speed < 0.6f && away < max(3.0, min(12.0, acc * 0.35))) {
            fixSpeed = 0f
            fixAt = now()
            fixAccuracy = acc.toDouble()
            wake()
            return
        }
        fixX = nx; fixY = ny
        fixSpeed = if (speed < 0.6f) 0f else speed
        fixCourse = course
        fixAccuracy = acc.toDouble()
        fixAt = now()
        if (!hasFix || away > 1500) { x = nx; y = ny; accuracy = fixAccuracy }
        hasFix = true
        wake()
    }

    fun guide(on: Boolean, walking: Boolean) {
        if (guided == on && walk == walking) return
        guided = on
        walk = walking
        ownZoom = null
        wake()
    }

    /** Forgets a zoom chosen by hand, for "Back to me". */
    fun usualZoom() { ownZoom = null }

    fun go(to: MapPosition, ms: Long) {
        val from = map.mapPosition
        fly = Fly(from, to, turn(from.bearing, to.bearing), now(), ms, lift)
        wake()
    }

    fun jump(to: MapPosition) {
        fly = null
        if (!guided || !follow) place(0f)
        map.setMapPosition(to)
        map.updateMap(true)
    }

    fun stop() { fly = null }

    /** A finger is on the map: the map belongs to it. */
    fun touch(down: Boolean) {
        if (down) {
            touched = true
            touchZoom = zoom()
            fly = null
        } else {
            touched = false
            if (follow && abs(zoom() - touchZoom) > 0.08) ownZoom = zoom()
            wake()
        }
    }

    private fun zoom() = ln(map.mapPosition.scale) / ln(2.0)
    private fun now() = System.nanoTime() / 1_000_000
    private fun metre(lat: Double) = 1 / (40075016.7 * cos(Math.toRadians(lat)))

    fun wake() {
        if (running) return
        running = true
        last = 0
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun sleep() {
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun doFrame(t: Long) {
        if (!running) return
        val ms = t / 1_000_000
        val dt = if (last == 0L) 0.016 else ((ms - last) / 1000.0).coerceIn(0.001, 0.1)
        last = ms
        var moving = false
        var draw = false

        // ---- arrow
        val ht = headingTo
        val h = heading
        if (ht != null && h != null) {
            val d = turn(h, ht)
            if (abs(d) > 0.6f) {
                heading = h + (d * soft(dt, 0.12)).toFloat()
                moving = true
                draw = true
            }
        }

        // ---- dot
        if (hasFix) {
            val age = ((now() - fixAt) / 1000.0).coerceIn(0.0, 2.0)
            var gx = fixX
            var gy = fixY
            val c = fixCourse
            if (fixSpeed > 0 && c != null) {
                val far = fixSpeed * age * metre(MercatorProjection.toLatitude(fixY))
                gx += far * sin(Math.toRadians(c.toDouble()))
                gy -= far * cos(Math.toRadians(c.toDouble()))
                if (age < 2.0) moving = true
            }
            val k = soft(dt, 0.28)
            var dx = gx - x
            var dy = gy - y
            if (fixSpeed > 0 && c != null) {
                // The new position lies a little behind the dot: the dot waits for it and never steps back
                val ex = sin(Math.toRadians(c.toDouble()))
                val ey = -cos(Math.toRadians(c.toDouble()))
                val along = dx * ex + dy * ey
                if (along < 0 && -along < fixSpeed * 1.5 * metre(MercatorProjection.toLatitude(fixY))) {
                    dx -= along * ex
                    dy -= along * ey
                }
            }
            val px = hypot(dx, dy) * map.mapPosition.scale * org.oscim.core.Tile.SIZE
            if (px > 0.25) {
                x += dx * k
                y += dy * k
                moving = true
                draw = true
            }
            val da = fixAccuracy - accuracy
            if (abs(da) > 0.5) { accuracy += da * k; moving = true; draw = true }
            if (draw) dot(x, y, accuracy)
        }

        // ---- map
        val f = fly
        if (f != null) {
            val p = ((now() - f.start).toDouble() / f.ms).coerceIn(0.0, 1.0)
            val e = p * p * (3 - 2 * p)
            val a = ln(f.from.scale)
            val b = ln(f.to.scale)
            val s = exp(a + (b - a) * e)
            // While the scale changes, the middle has to move with it, or the goal would swing past
            val q = if (abs(b - a) < 1e-6) e else ((1 / f.from.scale - 1 / s) / (1 / f.from.scale - 1 / f.to.scale)).coerceIn(0.0, 1.0)
            val to = MapPosition()
            to.x = f.from.x + (f.to.x - f.from.x) * q
            to.y = f.from.y + (f.to.y - f.from.y) * q
            to.scale = s
            to.bearing = (f.from.bearing + f.turn * e).toFloat()
            to.tilt = (f.from.tilt + (f.to.tilt - f.from.tilt) * e).toFloat()
            place((f.lift * (1 - e)).toFloat())
            map.setMapPosition(to)
            if (p >= 1) fly = null else moving = true
            draw = true
        } else if (follow && hasFix && !touched) {
            val at = map.mapPosition
            val wantLift: Float
            val wantTilt: Float
            val wantZoom: Double
            var wantTurn = at.bearing
            if (guided) {
                wantLift = 0.42f
                wantTilt = if (walk) 20f else 45f
                // Faster: a little further out
                wantZoom = ownZoom ?: if (walk) 18.3 else 17.4 - ((fixSpeed - 8f) / 20f).coerceIn(0f, 1f) * 1.0
                fixCourse?.let { wantTurn = -it }
            } else {
                wantLift = 0f
                wantTilt = 0f
                wantZoom = ownZoom ?: ln(at.scale) / ln(2.0)
            }
            val z = ln(at.scale) / ln(2.0)
            val dz = wantZoom - z
            val db = turn(at.bearing, wantTurn)
            val dl = wantLift - lift
            val di = wantTilt - at.tilt
            val px = hypot(x - at.x, y - at.y) * at.scale * org.oscim.core.Tile.SIZE
            if (px > 0.25 || abs(dz) > 0.003 || abs(db) > 0.1f || abs(dl) > 0.001f || abs(di) > 0.1f) {
                // Close by, the map is tied to the dot. From further away it comes softly.
                val k = if (px < 24) 1.0 else soft(dt, 0.16)
                val to = MapPosition()
                to.x = at.x + (x - at.x) * k
                to.y = at.y + (y - at.y) * k
                to.scale = Math.pow(2.0, z + dz * soft(dt, 0.5))
                to.bearing = (at.bearing + db * soft(dt, 0.35)).toFloat()
                to.tilt = (at.tilt + di * soft(dt, 0.4)).toFloat()
                place((lift + dl * soft(dt, 0.4)).toFloat())
                map.setMapPosition(to)
                moving = true
                draw = true
            }
        }
        if (draw) map.updateMap(true)
        if (moving) Choreographer.getInstance().postFrameCallback(this) else running = false
    }

    private fun place(v: Float) {
        if (v == lift) return
        lift = v
        map.viewport().setMapViewCenter(0f, v)
    }

    private fun soft(dt: Double, time: Double) = 1 - exp(-dt / time)

    private fun turn(from: Float, to: Float): Float {
        var d = (to - from) % 360f
        if (d > 180) d -= 360f
        if (d < -180) d += 360f
        return d
    }
}
