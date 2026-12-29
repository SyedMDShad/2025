package bd.shad.cctv

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Changes the sample rate with a small windowed filter, piece by piece without a click between the pieces. */
class Resample(private val from: Int, private val to: Int) {
    private val taps = 16
    private val cut = min(1.0, to.toDouble() / from) * 0.94
    private val wide = if (to < from) taps * from / to else taps
    private var buf = ShortArray(wide) // silence before the first sample
    private var at = wide.toDouble()  // where the next output sample stands in buf
    private val step = from.toDouble() / to

    fun add(x: ShortArray): ShortArray {
        if (from == to) return x
        buf += x
        val out = ShortArray(((buf.size - wide - at) / step).toInt().coerceAtLeast(0) + 2); var o = 0
        while (at + wide < buf.size) {
            val c = at.toInt(); val f = at - c; var s = 0.0
            for (k in -wide + 1..wide) {
                val d = k - f; if (abs(d) >= wide) continue
                val w = 0.5 + 0.5 * cos(PI * d / wide)
                s += buf[c + k] * w * (if (abs(d) < 1e-9) cut else sin(PI * d * cut) / (PI * d))
            }
            out[o++] = s.coerceIn(-32768.0, 32767.0).toInt().toShort()
            at += step
        }
        val drop = (at.toInt() - wide).coerceIn(0, buf.size)
        buf = buf.copyOfRange(drop, buf.size); at -= drop
        return out.copyOf(o)
    }

    fun end(): ShortArray = if (from == to) ShortArray(0) else add(ShortArray(wide + 1))
}
