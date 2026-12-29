package bd.shad.cctv

import kotlin.math.abs

/**
 * Lays pieces of sound on one unbroken line that begins with the first picture (time 0, 90 kHz). Small shakes in the times are
 * ignored, holes become silence and doubled sound at a join is dropped, so sound and picture stay together however long the clip is.
 */
class SoundLine(private val rate: Int) {
    var pos = 0L; private set
    private var begun = false

    /** The samples to add to the line for this piece. Silence of a long hole is given to [silence] in small bits first. */
    fun add(ts: Long, pcm: ShortArray, silence: (ShortArray) -> Unit): ShortArray {
        val want = ts * rate / 90000
        var diff = want - pos
        if (begun && abs(diff) < rate * 8 / 100) diff = 0
        var from = 0
        if (diff > 0) { var n = diff; while (n > 0) { val k = minOf(n, rate.toLong()).toInt(); silence(ShortArray(k)); n -= k }; pos += diff }
        else if (diff < 0) from = minOf(-diff, pcm.size.toLong()).toInt()
        val out = if (from == 0) pcm else pcm.copyOfRange(from, pcm.size)
        if (out.isNotEmpty()) begun = true
        pos += out.size
        return out
    }
}
