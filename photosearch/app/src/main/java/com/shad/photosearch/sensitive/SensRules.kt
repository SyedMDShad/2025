package com.shad.photosearch

import kotlin.math.max

/**
 * One group of the Sensitive page. A new group is one line in [Sens.KINDS].
 * [test]: what the two models say about one look at a picture, and how strict the owner wants it: 2 = surely, 1 = perhaps, 0 = no.
 */
class SensKind(val id: Int, val name: String, val icon: String, val ink: () -> Int, val test: (FloatArray, Int) -> Int)

/** The numbers without the models, so they can be tested. A look is 9 numbers from 0 to 1, see the names below. */
object SensRules {
    /** goes up when a model comes or goes: then every file is looked at once more */
    const val NOW = 2
    /** first model: naked (its surest answer is about 0.93). Second model: naked, suggestive, is it a photo. Third model, which searches for parts of the body: breast or genitals bare, buttocks bare. The numbers of the first two for blood are not used any more. */
    const val A_BODY = 1; const val B_BODY = 3; const val B_SUGGEST = 5; const val B_PHOTO = 6; const val C_PART = 7; const val C_BACK = 8; const val LEN = 9
    const val LOW = 0; const val MEDIUM = 1; const val HIGH = 2

    /** the limits of the second model's makers: 3 %, 1 % and 0.1 % false alarms, for photos and for drawings */
    private val PHOTO = floatArrayOf(0.0734f, 0.4252f, 0.9376f); private val DRAWN = floatArrayOf(0.8858f, 0.9346f, 0.9691f)
    private val PART = floatArrayOf(0.65f, 0.5f, 0.35f); private val HALF = floatArrayOf(0.45f, 0.3f, 0.2f); private val MAYBE = floatArrayOf(0.6f, 0.35f, 0.25f); private val BACK = floatArrayOf(0.75f, 0.6f, 0.4f)
    /** Sure: a bare part of the body was found and another model says naked as well. Perhaps: a part alone, or both others very sure without a part (what happens may hide it). A drawing or a game figure needs the part and a very sure second model. */
    fun body(s: FloatArray, strict: Int): Int { if (s.size < LEN) return 0; val a = s[A_BODY]; val b = s[B_BODY]; val p = s[C_PART]; val q = s[C_BACK]; val h = 2 - strict
        if (s[B_PHOTO] < 0.5f) return if (p < PART[strict]) 0 else if (b >= DRAWN[h]) 2 else if (b >= DRAWN[max(0, h - 1)]) 1 else 0
        val some = when (strict) { LOW -> a >= 0.5f || b >= PHOTO[1]; MEDIUM -> a >= 0.35f || b >= PHOTO[0]; else -> a >= 0.2f || b >= PHOTO[0] }; val much = b >= PHOTO[h]
        if (p >= PART[strict] && some || (p >= HALF[strict] || q >= PART[strict]) && much) return 2
        val both = when (strict) { LOW -> a >= 0.88f && b >= 0.9691f; MEDIUM -> a >= 0.75f && b >= PHOTO[2]; else -> a >= 0.5f && b >= PHOTO[1] }
        return if (p >= MAYBE[strict] || q >= BACK[strict] || both) 1 else 0 }
    /** what the rules before said was sure, of a file that was not looked at again yet: only so that it does not come back into Photos meanwhile */
    fun before(s: FloatArray) = s.size < LEN && s[A_BODY] >= 0.5f && s[B_BODY] >= (if (s[B_PHOTO] >= 0.5f) PHOTO else DRAWN)[0]

    /** worth keeping: anything that could count at any strictness, now or for a later group */
    fun keep(s: FloatArray) = part(s[C_PART], s[C_BACK]) || s[A_BODY] >= 0.3f || s[B_BODY] >= 0.07f || s[B_SUGGEST] >= 0.5f
    /** the third model saw something that the others should look at too */
    fun part(p: Float, q: Float) = p >= 0.2f || q >= 0.3f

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
