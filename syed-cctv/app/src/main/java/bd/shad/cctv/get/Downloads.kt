package bd.shad.cctv

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import java.io.File
import java.time.LocalDateTime
import java.util.UUID

/** The download list. Kept in the app's storage, so it survives restarts and updates. */
object Downloads {
    val jobs = mutableStateListOf<Job>()
    private lateinit var p: SharedPreferences
    private val main = Handler(Looper.getMainLooper())

    fun init(ctx: Context) {
        if (::p.isInitialized) return
        p = ctx.applicationContext.getSharedPreferences("cctv_dl", Context.MODE_PRIVATE)
        runCatching {
            val a = JSONArray(p.getString("jobs", "[]"))
            for (i in 0 until a.length()) {
                var j = Job.of(a.getJSONObject(i))
                if (j.state == "run" || j.state == "convert" || j.state == "hold") j = j.copy(state = "wait", info = "", err = "")
                if (j.up == "run") j = j.copy(up = "wait")
                jobs += j
            }
        }
    }

    private fun save() = p.edit().putString("jobs", JSONArray().apply { jobs.forEach { put(it.json()) } }.toString()).apply()

    fun update(id: String, persist: Boolean = true, f: (Job) -> Job) = main.post {
        val i = jobs.indexOfFirst { it.id == id }
        if (i >= 0) { jobs[i] = f(jobs[i]); if (persist) save() }
    }

    /** Splits [from]..[to] into pieces of [pieceMin] minutes and queues them. */
    fun add(ctx: Context, site: Site, ch: Int, from: LocalDateTime, to: LocalDateTime, pieceMin0: Int, dest: String = Drive.defaultDest(ctx)): List<String> {
        // For Drive, smaller pieces: each is uploaded and removed from the phone before the next one comes.
        val pieceMin = if (dest == "drive") minOf(pieceMin0, 30) else pieceMin0
        var t = from
        val list = ArrayList<Job>()
        while (t.isBefore(to)) {
            val e = minOf(t.plusMinutes(pieceMin.toLong()), to)
            list += Job(UUID.randomUUID().toString(), site.serial, ch, site.name, site.camName(ch), t.toString(), e.toString(), dest = dest)
            t = e
        }
        main.post {
            jobs.addAll(list)
            save()
            DownloadService.start(ctx)
        }
        return list.map { it.id }
    }

    /** Requests to the running download: "pause" or "cancel". */
    val ctl = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Where the parts of a clip are kept until it is saved. App storage, not the cache, so Android can't clear it. */
    fun dir(ctx: Context, id: String) = File(File(ctx.filesDir, "dl"), id)

    /** Deletes what belongs to no clip in the list any more. */
    fun sweep(ctx: Context) {
        val ids = jobs.toList().filter { it.state != "done" }.map { it.id }.toSet()
        runCatching { File(ctx.filesDir, "dl").listFiles()?.forEach { if (it.name !in ids) it.deleteRecursively() } }
    }

    fun remove(id: String) { ctl[id] = "cancel"; main.post { jobs.removeAll { it.id == id }; save() } }
    fun retry(id: String, ctx: Context) { ctl.remove(id); update(id) { it.copy(state = "wait", err = "", info = "") }; main.post { DownloadService.start(ctx) } }
    fun pause(id: String) { ctl[id] = "pause"; update(id) { it.copy(state = "pause", info = "") } }
    fun resume(id: String, ctx: Context) = retry(id, ctx)

    /** The app came to the front or the link is back: clips that lost their recorder go on. */
    fun wakeUp(ctx: Context) {
        val held = jobs.filter { it.state == "hold" }
        held.forEach { j -> update(j.id) { it.copy(state = "wait", err = "") } }
        if (held.isNotEmpty()) main.post { DownloadService.start(ctx) }
    }

    /** Where finished clips go: a folder the owner picked, or (when empty) Download/CCTV. */
    var folder: String
        get() = p.getString("folder", "") ?: ""
        set(v) { p.edit().putString("folder", v).apply() }

    fun folderName(ctx: Context): String {
        val f = folder
        if (f.isEmpty()) return "Download/CCTV"
        return runCatching {
            val id = android.provider.DocumentsContract.getTreeDocumentId(Uri.parse(f))
            id.substringAfter(':').ifEmpty { id }.let { if (id.startsWith("primary:")) it else id }
        }.getOrDefault("Chosen folder")
    }

    /**
     * About how big the clip will be, from the size and length of the recorder's own files around it.
     * Null when the recorder doesn't say.
     */
    fun estimate(ctx: Context, site: Site, ch: Int, from: LocalDateTime, to: LocalDateTime): Long? {
        val ep = Conn.resolve(ctx, site.serial) ?: return null
        val segs = Conn.dvr(site, ep).search(ch, from.minusHours(3), to.plusHours(3))
        var total = 0.0; var known = false
        for (sg in segs) {
            val a = maxOf(sg.start, from); val b = minOf(sg.end, to)
            if (!a.isBefore(b)) continue
            val dur = java.time.Duration.between(sg.start, sg.end).seconds
            if (sg.size <= 0 || dur <= 0) continue
            known = true
            total += sg.size.toDouble() / dur * java.time.Duration.between(a, b).seconds
        }
        return if (known) total.toLong() else null
    }
    fun clearDone() = main.post { jobs.removeAll { it.state == "done" }; save() }

    /** A download is running or waiting. */
    fun busy(): Boolean = jobs.toList().any { it.state == "run" || it.state == "wait" || it.state == "convert" || it.up == "run" }

    /** A finished Drive clip still to upload, when the network allows it now. */
    fun nextUpload(ctx: Context): Job? = if (!Drive.connected(ctx) || !Drive.networkOk(ctx)) null
        else jobs.toList().firstOrNull { it.state == "done" && it.dest == "drive" && it.up in setOf("", "wait") }

    fun uploadsWaiting(): Boolean = jobs.toList().any { it.state == "done" && it.dest == "drive" && it.up in setOf("", "wait", "fail") }

    fun retryUpload(id: String, ctx: Context) { update(id) { it.copy(up = "wait", upErr = "") }; main.post { DownloadService.start(ctx) } }

    fun next(): Job? = jobs.toList().firstOrNull { it.state == "wait" }
}
