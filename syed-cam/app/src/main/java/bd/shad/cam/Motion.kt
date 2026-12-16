package bd.shad.cam

import kotlin.math.abs

/**
 * Finds movement by comparing a tiny grey copy of each picture with a slowly updated background.
 * A whole-picture change in brightness (lights, clouds, camera exposure) is ignored.
 */
class MotionDetector(private val n: Int) {
    private var bg: FloatArray? = null

    fun reset() { bg = null }

    /** Pixel difference that counts as changed, for sensitivity 1 (least) to 10 (most). */
    fun pixelThreshold(sens: Int) = 40 - sens.coerceIn(1, 10) * 3

    /** Share of the picture that must change to count as motion. */
    fun trigger(sens: Int) = 0.03f - sens.coerceIn(1, 10) * 0.0025f

    /** Returns the share (0..1) of the picture that changed. */
    fun update(gray: IntArray, sens: Int): Float {
        val b = bg
        if (b == null || b.size != n) {
            bg = FloatArray(n) { gray[it].toFloat() }
            return 0f
        }
        var meanG = 0f; var meanB = 0f
        for (i in 0 until n) { meanG += gray[i]; meanB += b[i] }
        meanG /= n; meanB /= n
        val shift = meanG - meanB
        if (abs(shift) > 45) { // the light changed a lot: start again
            for (i in 0 until n) b[i] = gray[i].toFloat()
            return 0f
        }
        val thr = pixelThreshold(sens)
        var changed = 0
        for (i in 0 until n) {
            if (abs(gray[i] - b[i] - shift) > thr) changed++
            b[i] = b[i] * 0.9f + gray[i] * 0.1f
        }
        return changed.toFloat() / n
    }
}
