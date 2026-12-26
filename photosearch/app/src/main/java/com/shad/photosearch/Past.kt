package com.shad.photosearch

import android.content.Context
import java.io.File

/** Lists of what was received or recorded. Clearing one only hides its lines; every file stays where it is. */
object Past {
    private fun file(c: Context, name: String) = File(c.filesDir, "past_$name.txt")
    fun key(f: File) = "${f.length()}|${f.path}"
    private fun gone(c: Context, name: String): Set<String> = try { file(c, name).readLines().toHashSet() } catch (_: Exception) { emptySet() }
    /** what still shows */
    @Synchronized fun left(c: Context, name: String, l: List<File>): List<File> { val g = gone(c, name); return if (g.isEmpty()) l else l.filter { key(it) !in g } }
    @Synchronized fun clear(c: Context, name: String, l: List<File>) { val now = l.mapTo(LinkedHashSet()) { key(it) }; file(c, name).writeText(now.joinToString("\n")) }

    // ── when a file came in: its own date is the day the picture was made ──
    private fun log(c: Context) = File(c.filesDir, "arrived.txt")
    @Synchronized fun came(c: Context, f: File, at: Long = System.currentTimeMillis()) { try { log(c).appendText("$at ${f.path}\n") } catch (_: Exception) { } }
    @Synchronized fun times(c: Context): Map<String, Long> { val m = HashMap<String, Long>(); try { log(c).forEachLine { val k = it.indexOf(' '); if (k > 0) m[it.substring(k + 1)] = it.substring(0, k).toLongOrNull() ?: 0L } } catch (_: Exception) { }; return m }
}
