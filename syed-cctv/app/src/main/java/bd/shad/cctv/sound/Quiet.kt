package bd.shad.cctv

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Makes steady background noise (hiss, hum, fan, traffic) quieter and leaves speech as it is. [level] 0 to 10: 0 changes nothing,
 * 5 takes up to 15 dB off the noise, 10 up to 30 dB. It learns the noise from the quietest moments of the last seconds.
 */
class Quiet(rate: Int, private val level: Int) {
    private val n = Integer.highestOneBit(max(128, rate * 32 / 1000) * 2 - 1).let { if (it < 128) 128 else it }
    private val hop = n / 4
    private val half = n / 2 + 1
    private val win = DoubleArray(n) { sqrt(0.5 - 0.5 * cos(2 * PI * it / n)) }
    private val cs = DoubleArray(n / 2) { cos(2 * PI * it / n) }
    private val sn = DoubleArray(n / 2) { sin(2 * PI * it / n) }
    private val floor = 10.0.pow(-3.0 * level / 20)
    private val over = 0.7 + 0.06 * level
    private val lowCut = 80 * n / rate

    private var inp = DoubleArray(n); private var fill = n - hop
    private val ola = DoubleArray(n)
    private val pw = DoubleArray(half); private val gain = DoubleArray(half) { 1.0 }; private val lastPost = DoubleArray(half) { 1.0 }
    private val cur = DoubleArray(half) { Double.MAX_VALUE }
    private val subs = 8; private val perSub = max(1, (1.6 * rate / hop / subs).toInt())
    private val mins = Array(subs) { DoubleArray(half) { Double.MAX_VALUE } }
    private var frames = 0
    private var skip = n - hop

    fun add(x: ShortArray): ShortArray {
        if (level <= 0) return x
        val out = ShortArray(x.size + n); var o = 0
        for (s in x) {
            inp[fill++] = s.toDouble()
            if (fill == n) { o = frame(out, o); System.arraycopy(inp, hop, inp, 0, n - hop); fill = n - hop }
        }
        return out.copyOf(o)
    }

    /** What is still inside at the end. */
    fun end(): ShortArray = if (level <= 0) ShortArray(0) else add(ShortArray(n))

    private fun frame(out: ShortArray, o0: Int): Int {
        val re = DoubleArray(n) { inp[it] * win[it] }; val im = DoubleArray(n)
        fft(re, im, false)
        val sub = (frames / perSub) % subs
        if (frames % perSub == 0) mins[sub].fill(Double.MAX_VALUE)
        for (k in 0 until half) {
            val p = re[k] * re[k] + im[k] * im[k]
            pw[k] = if (frames == 0) p else 0.85 * pw[k] + 0.15 * p
            if (pw[k] < mins[sub][k]) mins[sub][k] = pw[k]
            var m = Double.MAX_VALUE; for (a in mins) if (a[k] < m) m = a[k]
            val noise = m * 1.7 * over + 1.0
            val post = p / noise
            val prio = 0.96 * gain[k] * gain[k] * lastPost[k] + 0.04 * max(post - 1, 0.0)
            cur[k] = max(floor, prio / (1 + prio))
            lastPost[k] = min(post, 1e4)
        }
        for (k in 0 until half) gain[k] = cur[k]
        for (k in 0 until half) {
            var g = (cur[max(0, k - 1)] + 2 * cur[k] + cur[min(half - 1, k + 1)]) / 4
            if (k < lowCut) g = min(g, floor)
            re[k] *= g; im[k] *= g
            if (k in 1 until n / 2) { re[n - k] = re[k]; im[n - k] = -im[k] }
        }
        fft(re, im, true)
        for (i in 0 until n) ola[i] += re[i] * win[i] / 2
        var o = o0
        for (i in 0 until hop) if (skip > 0) skip-- else out[o++] = ola[i].coerceIn(-32768.0, 32767.0).toInt().toShort()
        System.arraycopy(ola, hop, ola, 0, n - hop); ola.fill(0.0, n - hop, n)
        frames++
        return o
    }

    private fun fft(re: DoubleArray, im: DoubleArray, back: Boolean) {
        var j = 0
        for (i in 1 until n) { var bit = n shr 1; while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }; j = j or bit
            if (i < j) { var t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t } }
        var len = 2
        while (len <= n) {
            val st = n / len; val h = len / 2
            for (i in 0 until n step len) for (k in 0 until h) {
                val c = cs[k * st]; val s = if (back) sn[k * st] else -sn[k * st]
                val a = i + k; val b = a + h
                val tr = re[b] * c - im[b] * s; val ti = re[b] * s + im[b] * c
                re[b] = re[a] - tr; im[b] = im[a] - ti; re[a] += tr; im[a] += ti
            }
            len = len shl 1
        }
        if (back) for (i in 0 until n) { re[i] /= n; im[i] /= n }
    }
}
