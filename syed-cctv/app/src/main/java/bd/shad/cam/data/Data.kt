package bd.shad.cam

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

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
