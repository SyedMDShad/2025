package bd.shad.cctv

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray

/** Saved times, kept in the app's storage so they stay across updates. */
object Notes {
    val list = mutableStateListOf<TimeNote>()
    private lateinit var p: SharedPreferences

    fun init(ctx: Context) {
        if (::p.isInitialized) return
        p = ctx.applicationContext.getSharedPreferences("cctv_notes", Context.MODE_PRIVATE)
        runCatching {
            val a = JSONArray(p.getString("notes", "[]"))
            for (i in 0 until a.length()) list += TimeNote.of(a.getJSONObject(i))
        }
    }

    private fun save() = p.edit().putString("notes", JSONArray().apply { list.forEach { put(it.json()) } }.toString()).apply()

    fun put(n: TimeNote) {
        val i = list.indexOfFirst { it.id == n.id }
        if (i >= 0) list[i] = n else list.add(0, n)
        save()
    }

    fun remove(id: String) { list.removeAll { it.id == id }; save() }

    /** Pending, Waiting, Downloading, Paused, Failed or Done, from the downloads it started. */
    fun status(n: TimeNote): String {
        if (n.jobs.isEmpty()) return if (n.done) "Done" else "Pending"
        val js = Downloads.jobs.filter { it.id in n.jobs }
        if (js.isEmpty()) return if (n.done) "Done" else "Pending"
        return when {
            js.all { it.state == "done" } && js.any { it.dest == "drive" && it.up != "done" } -> "Uploading"
            js.all { it.state == "done" } -> "Done"
            js.any { it.state == "run" || it.state == "convert" } -> "Downloading"
            js.any { it.state == "fail" } -> "Failed"
            js.any { it.state == "pause" } -> "Paused"
            else -> "Waiting"
        }
    }

    fun download(ctx: Context, n: TimeNote) {
        val site = Store.site(n.serial) ?: return
        // A failed or paused earlier try is cleared first, so a note is downloaded once.
        n.jobs.forEach { id -> Downloads.jobs.firstOrNull { it.id == id }?.let { if (it.state != "done") Downloads.remove(id) } }
        val mins = java.time.Duration.between(n.fromT, n.toT).toMinutes()
        val ids = Downloads.add(ctx, site, n.ch, n.fromT, n.toT, if (mins <= 180) 180 else 60, Drive.defaultDest(ctx))
        put(n.copy(jobs = ids, done = false, pick = false))
    }

    /** Can be ticked and downloaded: new, failed, or saved before (then it is fetched once more). */
    fun free(n: TimeNote): Boolean = status(n) in setOf("Pending", "Failed", "Done")

    fun chosen(): List<TimeNote> = list.filter { it.pick && free(it) }
}
