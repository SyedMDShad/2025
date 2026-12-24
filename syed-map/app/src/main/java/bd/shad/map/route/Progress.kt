package bd.shad.map.route

import kotlin.math.max

/** Where on the route a traveller is. */
class Spot(
    val at: LL, val index: Int, val done: Double, val left: Double, val secondsLeft: Double,
    /** The instruction that comes next, its number, and the metres to it. */
    val next: Step?, val nextNo: Int, val toNext: Double, val off: Double, val offRoute: Boolean
)

/** Follows a route with positions from GPS. Small errors of the position don't make it jump or call for a new route. */
class Progress(val route: Route) {
    private val p = route.points
    private val at = DoubleArray(p.size).also { for (i in 1 until p.size) it[i] = it[i - 1] + distance(p[i - 1], p[i]) }
    private var done = 0.0
    private var started = false
    private var away = 0

    /** The way the route goes at [s]: toward the point 20 m further on, so a small bend turns the map softly. */
    fun way(s: Spot): Double? {
        val goal = s.done + 20
        for (i in s.index until p.size) if (at[i] >= goal || i == p.lastIndex) {
            val long = at[i] - at[i - 1]
            val q = if (long > 0) between(p[i - 1], p[i], ((goal - at[i - 1]) / long).coerceIn(0.0, 1.0)) else p[i]
            return if (distance(s.at, q) > 3) bearing(s.at, q) else null
        }
        return null
    }

    fun update(here: LL, accuracy: Double, heading: Double?, speed: Double): Spot {
        val slack = max(accuracy, 12.0).coerceAtMost(60.0)
        var best = -1
        var bestT = 0.0
        var bestOff = Double.MAX_VALUE
        var bestScore = Double.MAX_VALUE
        for (i in 1 until p.size) {
            // Look near the last place first; farther along only when nothing is close
            if (started && at[i] < done - 80) continue
            if (started && at[i - 1] > done + 3000 && bestOff < slack * 2) break
            val (t, off) = closest(here, p[i - 1], p[i])
            val pos = at[i - 1] + (at[i] - at[i - 1]) * t
            var score = off
            if (started) score += max(0.0, pos - done - max(speed, 5.0) * 8) * 0.02
            if (heading != null && speed > 2 && !sameWay(heading, bearing(p[i - 1], p[i]), 100.0)) score += 40
            if (score < bestScore) {
                bestScore = score
                bestOff = off
                best = i
                bestT = t
            }
        }
        if (best < 0) best = p.lastIndex
        val limit = slack + if (route.travel == Travel.WALK) 25.0 else 35.0
        away = if (bestOff > limit) away + 1 else 0
        if (bestOff <= limit || !started) {
            val pos = at[best - 1] + (at[best] - at[best - 1]) * bestT
            done = if (started) max(pos, done - 30) else pos
            started = true
        }
        val left = max(0.0, route.meters - done)
        val no = route.steps.indexOfFirst { at[it.index] > done + 3 || it.turn == Turn.ARRIVE && it === route.steps.last() }
        val next = route.steps.getOrNull(no)
        return Spot(
            between(p[best - 1], p[best], bestT), best, done, left, if (route.meters > 0) route.seconds * left / route.meters else 0.0,
            next, no, next?.let { max(0.0, at[it.index] - done) } ?: 0.0, bestOff, away >= if (bestOff > limit * 3) 2 else 4
        )
    }
}
