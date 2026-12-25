package bd.shad.sleep

import android.content.Context
import android.content.SharedPreferences
import android.text.format.DateFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** One snore recording saved on the phone. */
data class Clip(val file: String, val at: Long, val ms: Long, val snores: Int, val peak: Double)

/** One night (or nap). end = 0 while you are still asleep. */
data class Night(
    val id: Long,
    val start: Long,
    val end: Long = 0,
    val listened: Boolean = false,
    val snores: Int = 0,
    val snoreMs: Long = 0,
    val buckets: List<Int> = emptyList(), // snores in each 10 minutes from bedtime
    val clips: List<Clip> = emptyList(),
    val problem: String = "",
    val manual: Boolean = false,
    val heartbeat: Long = 0
) {
    val active get() = end == 0L
    val duration get() = (if (end == 0L) System.currentTimeMillis() else end) - start
    /** The evening this night belongs to: going to bed at 1 AM on Tuesday is still Monday night. */
    val nightOf get() = start - 12 * 3600_000L
}

const val BUCKET_MS = 10 * 60_000L

/**
 * Keeps every night and setting in the app's own storage. It's a plain file that Android keeps
 * through every app update, and it is only removed when you delete a night yourself or uninstall the app.
 */
class Store private constructor(ctx: Context) {
    private val dir = File(ctx.filesDir, "sleep/data").apply { mkdirs() }
    val clipDir = File(ctx.filesDir, "sleep/clips").apply { mkdirs() }
    private val file = File(dir, "sleep.json")
    private val prefs: SharedPreferences = ctx.getSharedPreferences("sleep_settings", Context.MODE_PRIVATE)
    private val _nights = MutableStateFlow(load())
    val nights: StateFlow<List<Night>> = _nights

    var setupDone: Boolean
        get() = prefs.getBoolean("setupDone", false)
        set(v) = prefs.edit().putBoolean("setupDone", v).apply()
    var goalMin: Int
        get() = prefs.getInt("goalMin", 480)
        set(v) = prefs.edit().putInt("goalMin", v).apply()
    var sensitivity: Int
        get() = prefs.getInt("sensitivity", 1)
        set(v) = prefs.edit().putInt("sensitivity", v).apply()
    var listen: Boolean
        get() = prefs.getBoolean("listen", true)
        set(v) = prefs.edit().putBoolean("listen", v).apply()

    val active: Night? get() = _nights.value.firstOrNull { it.active }
    fun night(id: Long): Night? = _nights.value.firstOrNull { it.id == id }

    @Synchronized
    fun update(id: Long, change: (Night) -> Night) {
        val list = _nights.value.map { if (it.id == id) change(it) else it }
        save(list)
    }

    @Synchronized
    fun add(n: Night) {
        save((_nights.value.filter { it.id != n.id } + n).sortedByDescending { it.start })
    }

    @Synchronized
    fun delete(id: Long) {
        val n = night(id) ?: return
        n.clips.forEach { File(clipDir, it.file).delete() }
        save(_nights.value.filter { it.id != id })
    }

    @Synchronized
    fun deleteClip(id: Long, clip: Clip) {
        File(clipDir, clip.file).delete()
        update(id) { it.copy(clips = it.clips.filter { c -> c.file != clip.file }) }
    }

    fun startNight(listen: Boolean): Night {
        val now = System.currentTimeMillis()
        val n = Night(id = now, start = now, listened = listen, heartbeat = now)
        add(n); return n
    }

    fun clipBytes(): Long = clipDir.listFiles()?.sumOf { it.length() } ?: 0L

    /** Every finished night as text, for the backup file. */
    fun exportText(): String = JSONObject().put("app", "SYED Sleep").put("version", 1)
        .put("nights", JSONArray().apply { _nights.value.filter { !it.active }.forEach { put(toJson(it)) } }).toString()

    /** Adds nights that are not here yet. Returns how many, or -1 when the text is not a sleep backup. */
    @Synchronized
    fun mergeText(text: String): Int {
        val list = runCatching {
            val arr = JSONObject(text).getJSONArray("nights")
            (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }.filter { !it.active }
        }.getOrNull() ?: return -1
        val have = _nights.value.map { it.id }.toSet()
        val fresh = list.filter { it.id !in have }
        if (fresh.isNotEmpty()) save((_nights.value + fresh).sortedByDescending { it.start })
        return fresh.size
    }

    private fun save(list: List<Night>) {
        _nights.value = list
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        val root = JSONObject().put("version", 1).put("nights", arr)
        val tmp = File(dir, "sleep.json.tmp")
        tmp.writeText(root.toString())
        if (!tmp.renameTo(file)) { file.writeText(root.toString()); tmp.delete() }
    }

    private fun load(): List<Night> {
        val f = if (file.exists()) file else File(dir, "sleep.json.tmp").takeIf { it.exists() } ?: return emptyList()
        return runCatching {
            val arr = JSONObject(f.readText()).getJSONArray("nights")
            (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }.sortedByDescending { it.start }
        }.getOrElse {
            // Never lose a damaged file: keep a copy beside it.
            f.copyTo(File(dir, "sleep-damaged-${System.currentTimeMillis()}.json"), overwrite = true)
            emptyList()
        }
    }

    private fun toJson(n: Night) = JSONObject().apply {
        put("id", n.id); put("start", n.start); put("end", n.end); put("listened", n.listened)
        put("snores", n.snores); put("snoreMs", n.snoreMs); put("problem", n.problem); put("manual", n.manual)
        put("heartbeat", n.heartbeat)
        put("buckets", JSONArray(n.buckets))
        put("clips", JSONArray().apply {
            n.clips.forEach { c -> put(JSONObject().put("file", c.file).put("at", c.at).put("ms", c.ms).put("snores", c.snores).put("peak", c.peak)) }
        })
    }

    private fun fromJson(o: JSONObject): Night {
        val b = o.optJSONArray("buckets") ?: JSONArray()
        val c = o.optJSONArray("clips") ?: JSONArray()
        return Night(
            id = o.getLong("id"), start = o.getLong("start"), end = o.optLong("end"),
            listened = o.optBoolean("listened"), snores = o.optInt("snores"), snoreMs = o.optLong("snoreMs"),
            buckets = (0 until b.length()).map { b.getInt(it) },
            clips = (0 until c.length()).map {
                val j = c.getJSONObject(it)
                Clip(j.getString("file"), j.getLong("at"), j.getLong("ms"), j.optInt("snores"), j.optDouble("peak", -40.0))
            },
            problem = o.optString("problem"), manual = o.optBoolean("manual"), heartbeat = o.optLong("heartbeat")
        )
    }

    companion object {
        @Volatile private var inst: Store? = null
        /** Reads the file again after the old app's nights came over. */
        fun reload(ctx: Context) { synchronized(this) { inst = null }; get(ctx) }
        fun get(ctx: Context): Store = inst ?: synchronized(this) { inst ?: Store(ctx.applicationContext).also { inst = it } }
    }
}

// ---------- Words and numbers for the screens

object Fmt {
    var use24 = false
    fun init(ctx: Context) { use24 = DateFormat.is24HourFormat(ctx) }

    fun time(ms: Long): String = SimpleDateFormat(if (use24) "HH:mm" else "h:mm a", Locale.ENGLISH).format(Date(ms))
    fun clock(ms: Long): String = SimpleDateFormat(if (use24) "HH:mm" else "h:mm", Locale.ENGLISH).format(Date(ms))
    fun ampm(ms: Long): String = if (use24) "" else SimpleDateFormat("a", Locale.ENGLISH).format(Date(ms))
    fun day(ms: Long): String = SimpleDateFormat("EEEE, MMM d", Locale.ENGLISH).format(Date(ms))
    fun shortDay(ms: Long): String = SimpleDateFormat("EEE, MMM d", Locale.ENGLISH).format(Date(ms))
    fun weekday(ms: Long): String = SimpleDateFormat("EEE", Locale.ENGLISH).format(Date(ms))
    fun dayNum(ms: Long): String = SimpleDateFormat("d", Locale.ENGLISH).format(Date(ms))
    fun month(ms: Long): String = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(Date(ms))
    fun date(ms: Long): String = SimpleDateFormat("EEE, MMM d, yyyy", Locale.ENGLISH).format(Date(ms))

    fun dur(ms: Long): String {
        val m = (ms / 60_000).toInt().coerceAtLeast(0)
        return if (m < 60) "${m}m" else "${m / 60}h ${m % 60}m"
    }
    fun durLong(ms: Long): String {
        val m = (ms / 60_000).toInt().coerceAtLeast(0)
        val h = m / 60; val r = m % 60
        return when {
            h == 0 -> "$r min"
            r == 0 -> if (h == 1) "1 hour" else "$h hours"
            else -> "$h h $r min"
        }
    }
    fun clipLen(ms: Long): String { val s = (ms / 1000).toInt(); return "%d:%02d".format(s / 60, s % 60) }
    fun minutesOfDay(m: Int): String {
        val c = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, (m / 60) % 24); set(Calendar.MINUTE, m % 60) }
        return time(c.timeInMillis)
    }
    fun size(bytes: Long): String = when {
        bytes < 1024 * 1024 -> "${(bytes / 1024.0).roundToInt()} KB"
        bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / 1048576.0)
        else -> "%.2f GB".format(bytes / 1073741824.0)
    }
    fun plural(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"
}
