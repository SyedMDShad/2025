package bd.shad.cam

import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Decides when a sound is worth an alert. A sound has to stay loud for about 1.5 seconds.
 * Crying is told apart from other noise by its pitch (how often the wave crosses zero).
 */
class SoundDetector(private val chunkMs: Int = 20) {
    private val window = 3000 / chunkMs
    private val loud = BooleanArray(window)
    private val zcr = FloatArray(window)
    private var pos = 0

    /** dBFS level that counts as loud for a sensitivity of 1 (least) to 10 (most). */
    fun threshold(sens: Int) = -20.0 - sens.coerceIn(1, 10) * 3.5

    /** Returns "cry", "loud" or null for each piece of sound. */
    fun feed(db: Double, crossingsPerSec: Float, sens: Int): String? {
        loud[pos] = db > threshold(sens)
        zcr[pos] = crossingsPerSec
        pos = (pos + 1) % window
        val half = window / 2
        var count = 0; var z = 0f
        for (i in 1..half) {
            val k = (pos - i + window) % window
            if (loud[k]) { count++; z += zcr[k] }
        }
        if (count < half * 0.6) return null
        val avgZ = z / count
        java.util.Arrays.fill(loud, false)
        return if (avgZ in 500f..3500f) "cry" else "loud"
    }

    companion object {
        fun level(samples: ShortArray, n: Int): Pair<Double, Float> {
            if (n <= 0) return -100.0 to 0f
            var sum = 0.0; var cross = 0
            var prev = samples[0].toInt()
            for (i in 0 until n) {
                val v = samples[i].toInt()
                sum += v.toDouble() * v
                if ((v >= 0) != (prev >= 0)) cross++
                prev = v
            }
            val rms = sqrt(sum / n)
            val db = if (rms < 1) -100.0 else 20 * log10(rms / 32768.0)
            return db to cross.toFloat()
        }
    }
}
