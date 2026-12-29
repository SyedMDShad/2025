package com.shad.photosearch

import com.shad.syed.core.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*

/** Where the owner stopped in a film or a long recording. The names are kept only as numbers nobody can read. */
object Watch {
    class At(var pos: Long, var dur: Long, var time: Long, var done: Boolean, /** the file of words that was chosen */ var subs: String = "", var late: Long = 0, var audio: String = "") { val part get() = if (dur <= 0) 0f else (pos.toFloat() / dur).coerceIn(0f, 1f) }
    private var map: LinkedHashMap<String, At>? = null; private const val MOST = 600; /** counts up with each change, so that a page knows that it has to draw again */ @Volatile var turn = 0; private set
    fun key(name: String, size: Long): String { var h = -3750763034362895579L; for (b in "$name|$size".toByteArray()) { h = h xor (b.toLong() and 255); h *= 1099511628211L }; return java.lang.Long.toHexString(h) }
    private val names = java.util.concurrent.ConcurrentHashMap<Long, Pair<Long, String>>()
    fun key(m: Media): String { if (m.id <= 0) return key(m.name, m.size); val x = names[m.id]; if (x != null && x.first == m.size + m.modified) return x.second; val k = key(m.name, m.size); names[m.id] = m.size + m.modified to k; return k }
    private fun all(): LinkedHashMap<String, At> { map?.let { return it }; val l = LinkedHashMap<String, At>(); try { val o = JSONObject(Api.sp.getString("watch", "{}")!!); for (k in o.keys()) { val a = o.getJSONArray(k); l[k] = At(a.getLong(0), a.getLong(1), a.getLong(2), a.getInt(3) == 1, a.optString(4), a.optLong(5), a.optString(6)) } } catch (_: Exception) { }; map = l; return l }
    @Synchronized fun of(k: String): At? = all()[k]
    fun of(m: Media): At? = of(key(m))
    /** [pos] of [dur]; the last twentieth counts as seen */
    @Synchronized fun put(k: String, pos: Long, dur: Long, change: (At) -> Unit = {}) { val l = all(); val x = l.remove(k) ?: At(0, 0, 0, false); if (dur > 0) { x.dur = dur; val end = pos >= dur * 95 / 100 || dur > 1_200_000 && dur - pos < 40_000; if (end) x.done = true; x.pos = if (end) 0 else pos }; x.time = System.currentTimeMillis(); change(x); l[k] = x; while (l.size > MOST) l.remove(l.keys.first()); save() }
    @Synchronized fun edit(k: String, f: (At) -> Unit) { val l = all(); val x = l.getOrPut(k) { At(0, 0, System.currentTimeMillis(), false) }; f(x); save() }
    private fun save() { turn++; val l = all(); Api.sp.edit().putString("watch", JSONObject().also { o -> for ((k, x) in l) o.put(k, JSONArray().put(x.pos).put(x.dur).put(x.time).put(if (x.done) 1 else 0).put(x.subs).put(x.late).put(x.audio)) }.toString()).apply() }
}
