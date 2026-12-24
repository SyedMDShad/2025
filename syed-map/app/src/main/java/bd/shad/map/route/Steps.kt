package bd.shad.map.route

import kotlin.math.abs

enum class Turn { START, STRAIGHT, SLIGHT_LEFT, LEFT, SHARP_LEFT, SLIGHT_RIGHT, RIGHT, SHARP_RIGHT, UTURN, ROUNDABOUT, FERRY, ARRIVE }

/** One instruction: what to do at [at] (point [index] of the route), and how far the road goes on after it. */
data class Step(
    val turn: Turn, val road: RoadName?, val meters: Double, val seconds: Double, val at: LL, val index: Int, val exit: Int = 0,
    val heading: Double = 0.0
)

private fun turnOf(angle: Double) = when {
    abs(angle) >= 165 -> Turn.UTURN
    angle > 115 -> Turn.SHARP_RIGHT
    angle > 45 -> Turn.RIGHT
    angle > 18 -> Turn.SLIGHT_RIGHT
    angle < -115 -> Turn.SHARP_LEFT
    angle < -45 -> Turn.LEFT
    angle < -18 -> Turn.SLIGHT_LEFT
    else -> Turn.STRAIGHT
}

/** Puts the found edges together to a line on the map with instructions. */
internal fun assemble(graph: RoadGraph, legs: List<Router.Leg>, stops: List<LL>, travel: Travel): Route {
    val points = ArrayList<LL>()
    val raw = ArrayList<Step>()
    val all = HashSet<Int>()
    val byRoad = HashMap<String, Double>()
    val sample = HashMap<String, RoadName>()
    var ferry = false
    var seconds = 0.0

    legs.forEachIndexed { legNo, leg ->
        seconds += leg.seconds
        var prevDir = Double.NaN
        var ring = false
        var ringExits = 0
        var ringStep = -1
        leg.path.forEachIndexed { i, h ->
            val e = h shr 1
            all.add(e)
            val info = graph.info(e)
            var s = graph.shape(e)
            val from = if (i == 0) leg.start.along else if (h and 1 == 0) 0.0 else Double.MAX_VALUE
            val to = if (i == leg.path.lastIndex) leg.end.along else if (h and 1 == 0) Double.MAX_VALUE else 0.0
            s = piece(s, from, to)
            val name = graph.name(e)
            if (name != null) {
                val key = name.ref.ifEmpty { name.english }
                byRoad.merge(key, length(s), Double::plus)
                if (sample[key]?.en.isNullOrEmpty()) sample[key] = name
            }
            val dir = directionAt(s, 12.0)
            val isRing = info shr 13 and 1 != 0
            val isFerry = info and 31 == Router.FERRY
            val here = points.size
            if (points.isEmpty()) points.add(s.first())
            val index = points.size - 1
            for (k in 1 until s.size) if (s[k] != points.last()) points.add(s[k])
            if (i == 0) {
                raw.add(Step(Turn.START, name, 0.0, 0.0, s.first(), if (here == 0) 0 else index, heading = dir))
            } else {
                val n = graph.from(h)
                val others = graph.firstHalf(n + 1) - graph.firstHalf(n)
                val angle = turnAngle(prevDir, dir)
                val last = raw.last()
                when {
                    isFerry -> {
                        if (last.turn != Turn.FERRY) raw.add(Step(Turn.FERRY, name, 0.0, 0.0, s.first(), index))
                        ferry = true
                    }
                    isRing && !ring -> {
                        ringExits = 0
                        ringStep = raw.size
                        raw.add(Step(Turn.ROUNDABOUT, name, 0.0, 0.0, s.first(), index))
                    }
                    ring && isRing -> if (exitsHere(graph, n, travel)) ringExits++
                    ring -> {
                        raw[ringStep] = raw[ringStep].copy(exit = ringExits + 1, road = name)
                    }
                    last.turn == Turn.FERRY && graph.info(leg.path[i - 1] shr 1) and 31 == Router.FERRY ->
                        raw.add(Step(Turn.STRAIGHT, name, 0.0, 0.0, s.first(), index))
                    else -> {
                        val turn = turnOf(angle)
                        val same = name != null && last.road != null && (name.local == last.road.local && name.local.isNotEmpty() ||
                            name.ref == last.road.ref && name.ref.isNotEmpty())
                        val sharp = abs(angle) > 45
                        if (others > 2 && turn != Turn.STRAIGHT && (sharp || !same && forks(graph, h, n, prevDir, dir)) || turn == Turn.UTURN) {
                            raw.add(Step(turn, name, 0.0, 0.0, s.first(), index))
                        } else if (last.road == null && name != null && !same) {
                            raw[raw.lastIndex] = last.copy(road = name)
                        } else if (name != null && !same && others > 2 && graph.info(e) and 31 <= 4) {
                            raw.add(Step(Turn.STRAIGHT, name, 0.0, 0.0, s.first(), index))
                        }
                    }
                }
            }
            ring = isRing
            prevDir = if (s.size > 1) directionBefore(s) else prevDir
        }
        raw.add(Step(Turn.ARRIVE, null, 0.0, 0.0, leg.end.at, points.size - 1, exit = legNo + 1))
    }

    val at = DoubleArray(points.size)
    for (i in 1 until points.size) at[i] = at[i - 1] + distance(points[i - 1], points[i])
    val meters = at.lastOrNull() ?: 0.0
    val kept = ArrayList<Step>()
    raw.forEachIndexed { i, s ->
        val end = raw.getOrNull(i + 1)?.index ?: points.lastIndex
        val m = at[end] - at[s.index.coerceIn(0, points.lastIndex)]
        // "Go on along …" for a few metres only is noise
        val noise = s.turn == Turn.STRAIGHT && kept.isNotEmpty() && (m < 150 || kept.last().meters < 60)
        if (noise) kept[kept.lastIndex] = kept.last().let { it.copy(meters = it.meters + m) }
        else kept.add(s.copy(meters = m))
    }
    val steps = kept.map { it.copy(seconds = if (meters > 0) seconds * it.meters / meters else 0.0) }
    val via = byRoad.maxByOrNull { it.value }?.takeIf { it.value > meters * 0.15 }?.key
    val w1 = legs.first().start.off
    val w2 = legs.last().end.off
    return Route(
        points, meters, seconds, steps, travel, ferry, via?.let { sample[it] },
        if (w1 > 25) distance(stops.first(), legs.first().start.at) else 0.0,
        if (w2 > 25) distance(stops.last(), legs.last().end.at) else 0.0, all
    )
}

/** Is there another road to mix this one up with? */
private fun forks(graph: RoadGraph, h: Int, n: Int, before: Double, dir: Double): Boolean {
    for (k in graph.firstHalf(n) until graph.firstHalf(n + 1)) {
        val o = graph.halfAt(k)
        if (o == h || o shr 1 == h shr 1) continue
        val d = out(graph, o)
        if (sameWay(before, d, 60.0) && !sameWay(d, dir, 5.0)) return true
    }
    return false
}

private fun out(graph: RoadGraph, h: Int): Double {
    val s = graph.shape(h shr 1)
    return directionAt(if (h and 1 == 0) s else s.asReversed(), 12.0)
}

private fun exitsHere(graph: RoadGraph, n: Int, travel: Travel): Boolean {
    for (k in graph.firstHalf(n) until graph.firstHalf(n + 1)) {
        val o = graph.halfAt(k)
        val i = graph.info(o shr 1)
        if (i shr 13 and 1 == 0 && i shr (if (o and 1 == 0) 5 else 9) and travel.bit != 0) return true
    }
    return false
}

private fun directionBefore(s: List<LL>): Double = turnAngle(180.0, directionAt(s.asReversed(), 12.0)).let { (it + 360) % 360 }

/** The part of a line between two distances from its start; reversed when [from] is the farther one. */
internal fun piece(s: List<LL>, from: Double, to: Double): List<LL> {
    val lo = minOf(from, to)
    val hi = maxOf(from, to)
    val out = ArrayList<LL>()
    var d = 0.0
    for (i in 1 until s.size) {
        val len = distance(s[i - 1], s[i])
        if (d + len >= lo && d <= hi) {
            if (out.isEmpty()) out.add(if (len > 0) between(s[i - 1], s[i], ((lo - d) / len).coerceIn(0.0, 1.0)) else s[i - 1])
            out.add(if (len > 0) between(s[i - 1], s[i], ((hi - d) / len).coerceIn(0.0, 1.0)) else s[i])
        }
        d += len
    }
    if (out.size < 2) return listOf(s.last(), s.last())
    return if (from > to) out.asReversed().toList() else out
}

private val COMPASS = arrayOf("north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest")
private val COMPASS_BN = arrayOf("উত্তর", "উত্তর-পূর্ব", "পূর্ব", "দক্ষিণ-পূর্ব", "দক্ষিণ", "দক্ষিণ-পশ্চিম", "পশ্চিম", "উত্তর-পশ্চিম")
private val ORDINAL = arrayOf("first", "second", "third", "fourth", "fifth", "sixth")
private val ORDINAL_BN = arrayOf("প্রথম", "দ্বিতীয়", "তৃতীয়", "চতুর্থ", "পঞ্চম", "ষষ্ঠ")

/** The instruction as a sentence, to read and to speak. */
fun Step.say(bangla: Boolean): String = if (bangla) sayBangla() else sayEnglish()

private fun Step.sayEnglish(): String {
    val r = road?.english ?: ""
    val onto = if (r.isEmpty()) "" else " onto $r"
    return when (turn) {
        Turn.START -> "Go ${COMPASS[((heading + 22.5) / 45).toInt() % 8]}" + if (r.isEmpty()) "" else " on $r"
        Turn.STRAIGHT -> "Go straight" + if (r.isEmpty()) "" else " on $r"
        Turn.SLIGHT_LEFT -> "Keep left$onto"
        Turn.LEFT -> "Turn left$onto"
        Turn.SHARP_LEFT -> "Turn sharp left$onto"
        Turn.SLIGHT_RIGHT -> "Keep right$onto"
        Turn.RIGHT -> "Turn right$onto"
        Turn.SHARP_RIGHT -> "Turn sharp right$onto"
        Turn.UTURN -> "Make a U-turn"
        Turn.ROUNDABOUT -> if (exit in 1..6) "At the roundabout, take the ${ORDINAL[exit - 1]} exit$onto" else "Enter the roundabout"
        Turn.FERRY -> "Take the ferry" + if (r.isEmpty()) "" else ", $r"
        Turn.ARRIVE -> "You have arrived"
    }
}

private fun Step.sayBangla(): String {
    val r = road?.bangla ?: ""
    val on = if (r.isEmpty()) "" else ", $r"
    return when (turn) {
        Turn.START -> "${COMPASS_BN[((heading + 22.5) / 45).toInt() % 8]} দিকে যান$on"
        Turn.STRAIGHT -> "সোজা যান$on"
        Turn.SLIGHT_LEFT -> "বাঁ দিকে থাকুন$on"
        Turn.LEFT -> "বামে মোড় নিন$on"
        Turn.SHARP_LEFT -> "একদম বামে ঘুরুন$on"
        Turn.SLIGHT_RIGHT -> "ডান দিকে থাকুন$on"
        Turn.RIGHT -> "ডানে মোড় নিন$on"
        Turn.SHARP_RIGHT -> "একদম ডানে ঘুরুন$on"
        Turn.UTURN -> "ইউ টার্ন নিন"
        Turn.ROUNDABOUT -> if (exit in 1..6) "গোলচত্বরে ${ORDINAL_BN[exit - 1]} রাস্তা দিয়ে বের হোন$on" else "গোলচত্বরে ঢুকুন"
        Turn.FERRY -> "ফেরিতে উঠুন$on"
        Turn.ARRIVE -> "আপনি পৌঁছে গেছেন"
    }
}
