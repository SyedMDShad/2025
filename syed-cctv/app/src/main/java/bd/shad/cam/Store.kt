package bd.shad.cam

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom

enum class Mode(val key: String, val label: String, val short: String) {
    CCTV("cctv", "CCTV camera", "CCTV"),
    BABY("baby", "Baby monitor", "Baby"),
    DASH("dash", "Dashcam", "Dashcam");
    companion object { fun of(k: String?) = entries.firstOrNull { it.key == k } ?: CCTV }
}

/** Settings. Kept in the app's own storage, so they stay across updates. */
object Prefs {
    private lateinit var p: SharedPreferences
    fun init(ctx: Context) {
        if (::p.isInitialized) return
        reload(ctx)
    }

    /** Reads the settings again (used after they came over from the old SYED Cam app). */
    fun reload(ctx: Context) {
        p = ctx.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (p.getString("pin", null) == null) p.edit().putString("pin", newPin()).apply()
        if (p.getString("token", null) == null) p.edit().putString("token", newToken()).apply()
        // The phone's own name (like "Galaxy S25 Ultra") reads better than its model code.
        deviceName = runCatching { android.provider.Settings.Global.getString(ctx.contentResolver, android.provider.Settings.Global.DEVICE_NAME) }
            .getOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: Build.MODEL ?: "Camera"
    }
    private var deviceName = "Camera"

    fun newPin(): String = (100000 + SecureRandom().nextInt(900000)).toString()
    private fun newToken(): String = (1..16).map { "abcdefghjkmnpqrstuvwxyz23456789"[SecureRandom().nextInt(31)] }.joinToString("")

    private fun i(k: String, d: Int) = p.getInt(k, d)
    private fun b(k: String, d: Boolean) = p.getBoolean(k, d)
    private fun s(k: String, d: String) = p.getString(k, d) ?: d
    private fun put(k: String, v: Any) {
        val e = p.edit()
        when (v) { is Int -> e.putInt(k, v); is Boolean -> e.putBoolean(k, v); is String -> e.putString(k, v); is Long -> e.putLong(k, v) }
        e.apply()
    }

    var theme: Int get() = i("theme", 2); set(v) = put("theme", v)
    var tab: Int get() = i("tab", 0); set(v) = put("tab", v)
    var camName: String get() = s("camName", deviceName); set(v) = put("camName", v.trim().ifBlank { deviceName })
    var pin: String get() = s("pin", "000000"); set(v) = put("pin", v)
    /** A long random id for this phone, so a viewer can find it again when its address changes. */
    val token: String get() = s("token", "x")
    var port: Int get() = i("port", 8765); set(v) = put("port", v)
    var mode: Mode get() = Mode.of(p.getString("mode", "cctv")); set(v) = put("mode", v.key)
    var front: Boolean get() = b("front", false); set(v) = put("front", v)
    /** 0 = 480p, 1 = 720p, 2 = 1080p */
    var quality: Int get() = i("quality", 1); set(v) = put("quality", v)
    /** 0 = follow the phone, 1 = portrait, 2 = landscape */
    var orient: Int get() = i("orient", 0); set(v) = put("orient", v)
    var recordAudio: Boolean get() = b("recordAudio", true); set(v) = put("recordAudio", v)
    var limitGb: Int get() = i("limitGb", 8); set(v) = put("limitGb", v)
    var dimAfter: Boolean get() = b("dimAfter", true); set(v) = put("dimAfter", v)

    // CCTV: 0 = live only, 1 = record on motion, 2 = record all the time
    var cctvRecord: Int get() = i("cctvRecord", 1); set(v) = put("cctvRecord", v)
    var motionSens: Int get() = i("motionSens", 6); set(v) = put("motionSens", v)
    var motionAlert: Boolean get() = b("motionAlert", true); set(v) = put("motionAlert", v)
    /** 0 = off, 1 = auto when dark, 2 = always */
    var cctvNight: Int get() = i("cctvNight", 1); set(v) = put("cctvNight", v)

    // Baby monitor: 0 = live only, 1 = record when there is sound, 2 = record all the time
    var babyRecord: Int get() = i("babyRecord", 0); set(v) = put("babyRecord", v)
    var soundSens: Int get() = i("soundSens", 6); set(v) = put("soundSens", v)
    var babyNight: Int get() = i("babyNight", 1); set(v) = put("babyNight", v)
    var babyMotion: Boolean get() = b("babyMotion", false); set(v) = put("babyMotion", v)

    // Dashcam
    var dashSegMin: Int get() = i("dashSegMin", 3); set(v) = put("dashSegMin", v)
    var dashAutoRec: Boolean get() = b("dashAutoRec", true); set(v) = put("dashAutoRec", v)
    var dashOpenStart: Boolean get() = b("dashOpenStart", false); set(v) = put("dashOpenStart", v)
    var dashSpeed: Boolean get() = b("dashSpeed", true); set(v) = put("dashSpeed", v)
    var dashBumpLock: Boolean get() = b("dashBumpLock", true); set(v) = put("dashBumpLock", v)
    var dashNight: Int get() = i("dashNight", 0); set(v) = put("dashNight", v)

    var askedNotify: Boolean get() = b("askedNotify", false); set(v) = put("askedNotify", v)
    var lastBuildSeen: Int get() = i("lastBuildSeen", 0); set(v) = put("lastBuildSeen", v)
}

data class SavedCam(
    val id: String, val name: String, val host: String, val port: Int, val pin: String,
    val alerts: Boolean = false, val listen: Boolean = false
) {
    fun json() = JSONObject().put("id", id).put("name", name).put("host", host).put("port", port).put("pin", pin)
        .put("alerts", alerts).put("listen", listen)
    companion object {
        fun from(o: JSONObject) = SavedCam(
            o.optString("id"), o.optString("name"), o.optString("host"), o.optInt("port", 8765), o.optString("pin"),
            o.optBoolean("alerts"), o.optBoolean("listen")
        )
    }
}

data class CamEvent(val time: Long, val type: String, val text: String, val snap: String = "") {
    fun json() = JSONObject().put("t", time).put("type", type).put("text", text).put("snap", snap)
    companion object { fun from(o: JSONObject) = CamEvent(o.optLong("t"), o.optString("type"), o.optString("text"), o.optString("snap")) }
}

/** Small JSON files in the app's own storage, each written with a backup copy so nothing is lost. */
object Data {
    private lateinit var dir: File
    lateinit var eventsDir: File
    fun init(ctx: Context) {
        if (::dir.isInitialized) return
        reload(ctx)
    }

    fun reload(ctx: Context) {
        dir = File(ctx.filesDir, "data").apply { mkdirs() }
        eventsDir = File(ctx.filesDir, "events").apply { mkdirs() }
        cams = read("cameras.json")?.let { a -> (0 until a.length()).map { SavedCam.from(a.getJSONObject(it)) } } ?: emptyList()
        events = read("events.json")?.let { a -> (0 until a.length()).map { CamEvent.from(a.getJSONObject(it)) } } ?: emptyList()
    }

    @Volatile var cams: List<SavedCam> = emptyList(); private set
    @Volatile var events: List<CamEvent> = emptyList(); private set

    private fun read(name: String): JSONArray? {
        for (f in listOf(File(dir, name), File(dir, "$name.bak"))) {
            val a = runCatching { JSONArray(f.readText()) }.getOrNull()
            if (a != null) return a
        }
        return null
    }

    @Synchronized private fun write(name: String, a: JSONArray) {
        val f = File(dir, name)
        val tmp = File(dir, "$name.tmp")
        tmp.writeText(a.toString())
        if (f.exists()) f.copyTo(File(dir, "$name.bak"), overwrite = true)
        if (!tmp.renameTo(f)) { f.writeText(a.toString()); tmp.delete() }
    }

    @Synchronized fun saveCam(c: SavedCam) {
        cams = cams.filter { it.id != c.id } + c
        write("cameras.json", JSONArray().apply { cams.forEach { put(it.json()) } })
    }

    @Synchronized fun removeCam(id: String) {
        cams = cams.filter { it.id != id }
        write("cameras.json", JSONArray().apply { cams.forEach { put(it.json()) } })
    }

    @Synchronized fun addEvent(e: CamEvent) {
        var list = listOf(e) + events
        if (list.size > 400) {
            list.drop(400).forEach { if (it.snap.isNotBlank()) File(eventsDir, it.snap).delete() }
            list = list.take(400)
        }
        events = list
        write("events.json", JSONArray().apply { list.forEach { put(it.json()) } })
    }

    /** Alerts of the old SYED Cam app, joined with the ones here, newest first. */
    @Synchronized fun addOldEvents(old: List<CamEvent>) {
        val list = (events + old.filter { o -> events.none { it.time == o.time && it.type == o.type } }).sortedByDescending { it.time }.take(400)
        events = list
        write("events.json", JSONArray().apply { list.forEach { put(it.json()) } })
    }

    @Synchronized fun clearEvents() {
        events.forEach { if (it.snap.isNotBlank()) File(eventsDir, it.snap).delete() }
        events = emptyList()
        write("events.json", JSONArray())
    }
}
