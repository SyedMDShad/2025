package bd.shad.map.route

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LL(val lat: Double, val lon: Double)

private const val EARTH = 6371008.8

fun distance(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
    val p = PI / 180
    val s = sin((bLat - aLat) * p / 2)
    val t = sin((bLon - aLon) * p / 2)
    val h = s * s + cos(aLat * p) * cos(bLat * p) * t * t
    return 2 * EARTH * atan2(sqrt(h), sqrt(1 - h))
}

fun distance(a: LL, b: LL) = distance(a.lat, a.lon, b.lat, b.lon)

/** Compass direction from a to b, 0 to 360. */
fun bearing(a: LL, b: LL): Double {
    val p = PI / 180
    val dl = (b.lon - a.lon) * p
    val y = sin(dl) * cos(b.lat * p)
    val x = cos(a.lat * p) * sin(b.lat * p) - sin(a.lat * p) * cos(b.lat * p) * cos(dl)
    return (atan2(y, x) / p + 360) % 360
}

/** How far to turn from one direction to another: right is positive, -180 to 180. */
fun turnAngle(from: Double, to: Double): Double {
    var d = (to - from) % 360
    if (d > 180) d -= 360
    if (d <= -180) d += 360
    return d
}

/** The point of the line a-b that is closest to p: how far along (0..1) and how many metres away. */
fun closest(p: LL, a: LL, b: LL): Pair<Double, Double> {
    val kx = cos(p.lat * PI / 180)
    val ax = (b.lon - a.lon) * kx
    val ay = b.lat - a.lat
    val len = ax * ax + ay * ay
    val t = if (len == 0.0) 0.0 else (((p.lon - a.lon) * kx * ax + (p.lat - a.lat) * ay) / len).coerceIn(0.0, 1.0)
    return t to distance(p.lat, p.lon, a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
}

fun between(a: LL, b: LL, t: Double) = LL(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)

fun length(points: List<LL>): Double {
    var d = 0.0
    for (i in 1 until points.size) d += distance(points[i - 1], points[i])
    return d
}

internal fun sameWay(a: Double, b: Double, within: Double) = abs(turnAngle(a, b)) <= within
