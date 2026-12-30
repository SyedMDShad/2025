package com.shad.photosearch

import kotlin.math.max

/**
 * One group of the Sensitive page. A new group is one line in [Sens.KINDS].
 * [test]: what the two models say about one look at a picture, and how strict the owner wants it: 2 = surely, 1 = perhaps, 0 = no.
 */
class SensKind(val id: Int, val name: String, val icon: String, val ink: () -> Int, val test: (FloatArray, Int) -> Int)

/** The numbers without the models, so they can be tested. A look is 7 numbers from 0 to 1, see the names below. */
object SensRules {
    /** first model: blood and wounds, naked, harmless (its surest answer is about 0.93). Second model: naked, blood and wounds, suggestive, is it a photo */
    const val A_BLOOD = 0; const val A_BODY = 1; const val A_FINE = 2; const val B_BODY = 3; const val B_BLOOD = 4; const val B_SUGGEST = 5; const val B_PHOTO = 6; const val LEN = 7
    const val LOW = 0; const val MEDIUM = 1; const val HIGH = 2

    /** the limits of the second model's makers: 3 %, 1 % and 0.1 % false alarms, for photos and for drawings */
    private val PHOTO = floatArrayOf(0.0734f, 0.4252f, 0.9376f); private val DRAWN = floatArrayOf(0.8858f, 0.9346f, 0.9691f)
    /** Both models have to agree to be sure. When only one of them is very sure, the owner decides (Not sure). */
    fun body(s: FloatArray, strict: Int): Int { val t = if (s[B_PHOTO] >= 0.5f) PHOTO else DRAWN; val a = s[A_BODY]; val b = s[B_BODY]
        return when (strict) { LOW -> if (a >= 0.7f && b >= t[1]) 2 else if (a >= 0.88f || b >= t[2]) 1 else 0
            HIGH -> if (a >= 0.35f && b >= t[0]) 2 else if (a >= 0.5f || b >= t[1]) 1 else 0
            else -> if (a >= 0.5f && b >= t[0]) 2 else if (a >= 0.75f || b >= t[2]) 1 else 0 } }
    fun blood(s: FloatArray, strict: Int): Int { val a = s[A_BLOOD]; val b = s[B_BLOOD]
        return when (strict) { LOW -> if (a >= 0.7f && b >= 0.6f) 2 else if (a >= 0.88f || b >= 0.95f) 1 else 0
            HIGH -> if (a >= 0.3f && b >= 0.15f) 2 else if (a >= 0.5f || b >= 0.6f) 1 else 0
            else -> if (a >= 0.5f && b >= 0.326f) 2 else if (a >= 0.75f || b >= 0.87f) 1 else 0 } }

    /** worth keeping: anything that could count at any strictness, now or for a later group */
    fun keep(s: FloatArray) = s[A_BLOOD] >= 0.25f || s[A_BODY] >= 0.3f || s[B_BODY] >= 0.07f || s[B_BLOOD] >= 0.12f || s[B_SUGGEST] >= 0.5f

    /** the group of a file from all looks at it: the surest one wins; [Sens.UNSURE] when no group is sure, 0 when nothing was found */
    fun group(looks: List<FloatArray>, strict: Int, kinds: List<SensKind>): Int { var perhaps = false
        for (k in kinds) { val m = looks.maxOfOrNull { k.test(it, strict) } ?: 0; if (m == 2) return k.id; if (m == 1) perhaps = true }; return if (perhaps) Sens.UNSURE else 0 }
    /** the looks that count for the marks in a video */
    fun counts(s: FloatArray, strict: Int, kinds: List<SensKind>) = kinds.any { it.test(s, strict) > 0 }

    /** the moments of a video that are looked at: every 4 seconds, in a long one spread over all of it */
    fun moments(ms: Long): List<Long> { if (ms < 2_000) return listOf(ms / 2); val step = max(4_000L, ms / 90); val l = ArrayList<Long>(); var t = 500L; while (t < ms) { l += t; t += step }; return l }
    /** marks that lie close together are one place; its first moment stands for it */
    fun places(l: List<Long>, ms: Long): List<Long> { val gap = max(9_000L, ms / 40); val o = ArrayList<Long>(); var last = Long.MIN_VALUE / 2; for (t in l.sorted()) { if (t - last > gap) o += t; last = t }; return o }

    /** a very long picture, such as a long screenshot, is looked at piece by piece: from where to where along its long side */
    fun pieces(long: Int, short: Int): List<IntRange> { if (short <= 0 || long <= short * 2.5f) return listOf(0 until long); val w = (short * 1.5f).toInt().coerceIn(1, long); val n = ((long - w) / (w * 0.75f)).toInt().let { if (it * w * 0.75f < long - w) it + 2 else it + 1 }.coerceIn(2, 8)
        return List(n) { val a = ((long - w).toLong() * it / (n - 1)).toInt(); a until a + w } }
}
