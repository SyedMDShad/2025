package bd.shad.cctv

import java.io.File
import java.io.OutputStream
import kotlin.math.abs

/**
 * Joins the parts of a download into one video. Each part runs a few seconds into the next one, so the first picture of
 * the next part is found again inside this one and the cut falls on exactly that picture: nothing twice, nothing missing.
 */
object Join {
    /** [lens]: the planned length of each part (90 kHz). False when there is no picture at all. */
    fun run(files: List<File>, lens: LongArray, out: OutputStream, progress: (Float) -> Unit = {}): Boolean {
        val firsts = files.map { f -> if (f.length() == 0L) null else PartReader(f).use { it.head()?.mark } }
        val live = files.indices.filter { firsts[it] != null }
        var ps: PsWriter? = null
        var base = 0L
        for ((k, i) in live.withIndex()) {
            val next = live.getOrNull(k + 1)
            // The last part may have begun a moment early (at the picture before the time), so it may also end 2 seconds later.
            var cut = if (next == null) lens[i] + 180_000 else lens[i]
            if (next == i + 1) find(files[i], firsts[next]!!, lens[i])?.let { cut = it }
            val at = base
            PartReader(files[i], { s -> if (s.ts < cut) ps?.sound(s, at + s.ts) }).use { r ->
                val w = ps ?: PsWriter(out, r.hevc).also { ps = it }
                for (p in r.params) w.param(p)
                while (true) {
                    val h = r.head() ?: break
                    // Sound can come a little later than the pictures it belongs to.
                    if (h.ts >= cut + 180_000) break
                    if (h.ts >= cut) r.skip(h) else w.au(r.nals(h), base + h.ts)
                }
            }
            base += cut
            progress((k + 1f) / live.size)
        }
        ps?.flush()
        return ps != null
    }

    /** Where the picture [mark] stands in a part, the one closest to the planned end; null when it isn't there. */
    private fun find(f: File, mark: Int, len: Long): Long? {
        var best: Long? = null
        PartReader(f).use { r ->
            while (true) {
                val h = r.head() ?: break
                if (h.key && h.mark == mark && h.ts > 0 && h.ts > len - 60 * 90_000L && abs(h.ts - len) < abs((best ?: Long.MAX_VALUE / 2) - len)) best = h.ts
                r.skip(h)
            }
        }
        return best
    }
}
