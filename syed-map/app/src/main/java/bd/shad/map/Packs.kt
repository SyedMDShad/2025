package bd.shad.map

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

const val DATA_BASE = "https://github.com/SyedMDShad/2025/releases/download/map-data/"

data class PackFile(val name: String, val size: Long, val raw: Long, val sha256: String)

data class Region(
    val id: String, val name: String, val areas: String, val bbox: DoubleArray, val major: Boolean,
    val version: Int, val date: String, val files: Map<String, PackFile>
) {
    val downloadSize get() = files.values.sumOf { it.size }
    val diskSize get() = files.values.sumOf { it.raw }
    fun contains(lat: Double, lon: Double) = lat in bbox[0]..bbox[2] && lon in bbox[1]..bbox[3]
}

enum class Phase { IDLE, WAITING, DOWNLOADING, INSTALLING, ERROR }
data class PackState(val phase: Phase, val progress: Float = 0f, val msg: String = "")

/** Lists, downloads, installs and removes the offline map packs. */
object Packs {
    private lateinit var app: Context
    lateinit var dir: File; private set

    var regions by mutableStateOf(listOf<Region>()); private set
    var manifestError by mutableStateOf(""); private set
    var refreshing by mutableStateOf(false); private set
    val states = mutableStateMapOf<String, PackState>()
    /** Goes up each time a pack is installed or removed, so the map and search reload. */
    var dataVersion by mutableIntStateOf(0); private set
    var installed by mutableStateOf(mapOf<String, Int>()); private set

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        dir = File(app.filesDir, "packs").apply { mkdirs() }
        runCatching { File(app.filesDir, "regions.json").takeIf { it.exists() }?.let { regions = parse(it.readText()) } }
        scanInstalled()
    }

    fun packDir(id: String) = File(dir, id)
    fun mapFile(id: String) = File(packDir(id), "$id.map")
    fun graphFile(id: String) = File(packDir(id), "$id.graph")
    fun placesFile(id: String) = File(packDir(id), "$id.places")

    fun scanInstalled() {
        val m = mutableMapOf<String, Int>()
        dir.listFiles()?.forEach { d ->
            val info = File(d, "info.json")
            if (info.exists() && mapFile(d.name).exists()) runCatching { m[d.name] = JSONObject(info.readText()).optInt("version") }
        }
        installed = m
    }

    fun region(id: String) = regions.firstOrNull { it.id == id }

    /** Names of the installed packs, in the order the map should use them (small detailed ones first). */
    fun installedInOrder(): List<String> {
        val ids = installed.keys
        val known = regions.filter { it.id in ids }.sortedBy { if (it.major) 1 else 0 }.map { it.id }
        return known + ids.filter { it !in known }.sorted()
    }

    fun hasUpdate(id: String): Boolean {
        val have = installed[id] ?: return false
        val r = region(id) ?: return false
        return r.version > have
    }

    private fun parse(text: String): List<Region> {
        val o = JSONObject(text)
        val a = o.getJSONArray("regions")
        return List(a.length()) { i ->
            val r = a.getJSONObject(i)
            val b = r.getJSONArray("bbox")
            val fo = r.getJSONObject("files")
            val files = fo.keys().asSequence().associateWith { k ->
                val f = fo.getJSONObject(k)
                PackFile(f.getString("name"), f.optLong("size"), f.optLong("raw"), f.optString("sha256"))
            }
            Region(
                r.getString("id"), r.optString("name"), r.optString("areas"),
                DoubleArray(4) { b.getDouble(it) }, r.optBoolean("major"), r.optInt("version"), r.optString("date"), files
            )
        }
    }

    /** Reads the newest list of map packs (needs internet once; the list is kept for offline use). */
    fun refresh(): Boolean {
        refreshing = true
        try {
            val text = Net.getText(DATA_BASE + "regions.json")
            val list = parse(text)
            File(app.filesDir, "regions.json").writeText(text)
            regions = list
            manifestError = ""
            return true
        } catch (e: Exception) {
            manifestError = if (regions.isEmpty()) "Could not reach the map list. Connect to the internet and try again." else ""
            return false
        } finally { refreshing = false }
    }

    fun start(ctx: Context, id: String) {
        if (states[id]?.phase in listOf(Phase.WAITING, Phase.DOWNLOADING, Phase.INSTALLING)) return
        states[id] = PackState(Phase.WAITING)
        PackService.queue.add(id)
        ContextCompat.startForegroundService(ctx, Intent(ctx, PackService::class.java))
    }

    fun cancel(id: String) {
        PackService.queue.remove(id)
        PackService.cancelled.add(id)
        if (states[id]?.phase == Phase.WAITING) states.remove(id)
    }

    fun delete(id: String) {
        packDir(id).deleteRecursively()
        scanInstalled()
        dataVersion++
    }

    fun usedBytes(): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    // ---------------------------------------------------------------- one pack
    class Cancelled : Exception()

    /** Downloads and installs one pack. Runs on the download service's thread. */
    fun install(id: String, onProgress: (Float, String) -> Unit) {
        val r = region(id) ?: error("Unknown map")
        val need = r.downloadSize + r.diskSize
        if (app.filesDir.usableSpace < need + 50_000_000L) error("Not enough free space (needs ${fmtSize(need)})")
        val tmp = File(dir, ".dl-$id").apply { mkdirs() }
        val order = listOf("map", "graph", "places").filter { r.files.containsKey(it) }
        val total = order.sumOf { r.files.getValue(it).size }.coerceAtLeast(1)
        var before = 0L
        for (k in order) {
            val f = r.files.getValue(k)
            val gz = File(tmp, f.name)
            val done = before
            if (!(gz.exists() && gz.length() == f.size && sha(gz) == f.sha256)) {
                Net.download(DATA_BASE + f.name, gz, f.size, { cancelled(id) }) { got ->
                    onProgress((done + got).toFloat() / total * 0.92f, "Downloading")
                }
                if (f.sha256.isNotEmpty() && sha(gz) != f.sha256) { gz.delete(); error("The download was damaged. Please try again.") }
            }
            before += f.size
        }
        onProgress(0.93f, "Installing")
        val out = File(dir, ".new-$id").apply { deleteRecursively(); mkdirs() }
        for (k in order) {
            if (cancelled(id)) throw Cancelled()
            val f = r.files.getValue(k)
            GZIPInputStream(File(tmp, f.name).inputStream().buffered(1 shl 16)).use { input ->
                File(out, "$id.$k").outputStream().buffered(1 shl 16).use { input.copyTo(it, 1 shl 16) }
            }
        }
        File(out, "info.json").writeText(JSONObject().put("version", r.version).put("date", r.date).put("name", r.name).toString())
        // swap in: the old pack (if any) is replaced in one step
        val target = packDir(id)
        val old = File(dir, ".old-$id")
        old.deleteRecursively()
        if (target.exists()) target.renameTo(old)
        if (!out.renameTo(target)) { old.renameTo(target); error("Could not save the map") }
        old.deleteRecursively()
        tmp.deleteRecursively()
        scanInstalled()
        dataVersion++
        onProgress(1f, "Ready")
    }

    private fun cancelled(id: String) = PackService.cancelled.contains(id)

    fun sha(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().buffered(1 shl 16).use { s ->
            val b = ByteArray(1 shl 16)
            while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** The overview of Bangladesh that ships inside the app, so the map is never empty. */
    fun overviewFile(ctx: Context): File? {
        val f = File(ctx.filesDir, "overview.map")
        val stamp = File(ctx.filesDir, "overview.stamp")
        val ver = BuildConfig.VERSION_CODE.toString()
        if (f.exists() && stamp.exists() && stamp.readText() == ver) return f
        return try {
            val tmp = File(ctx.filesDir, "overview.tmp")
            ctx.assets.open("overview.map").use { i -> tmp.outputStream().use { i.copyTo(it) } }
            tmp.renameTo(f); stamp.writeText(ver); f
        } catch (e: Exception) { if (f.exists()) f else null }
    }
}

object Net {
    private fun open(url0: String, range: Long = 0): HttpURLConnection {
        var url = url0
        var hops = 0
        while (true) {
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 20000; c.readTimeout = 60000
            c.setRequestProperty("User-Agent", "SYED-Map")
            if (range > 0) c.setRequestProperty("Range", "bytes=$range-")
            val code = c.responseCode
            if (code in 300..399 && hops < 6) { url = c.getHeaderField("Location"); c.disconnect(); hops++; continue }
            if (code != 200 && code != 206) { c.disconnect(); error("Server answered $code") }
            return c
        }
    }

    fun getText(url: String): String {
        val c = open(url)
        try { return c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }

    /** Downloads to [out], carrying on from where an earlier try stopped. */
    fun download(url: String, out: File, size: Long, cancel: () -> Boolean, progress: (Long) -> Unit) {
        var tries = 0
        while (true) {
            val have = if (out.exists()) out.length() else 0L
            if (size > 0 && have == size) return
            if (size > 0 && have > size) out.delete()
            try {
                val c = open(url, if (out.exists()) out.length() else 0L)
                val append = c.responseCode == 206
                if (!append) out.delete()
                try {
                    c.inputStream.use { input ->
                        java.io.FileOutputStream(out, append).use { o ->
                            val buf = ByteArray(1 shl 16)
                            var got = out.length()
                            var last = 0L
                            while (true) {
                                if (cancel()) throw Packs.Cancelled()
                                val n = input.read(buf); if (n < 0) break
                                o.write(buf, 0, n); got += n
                                val now = System.currentTimeMillis()
                                if (now - last > 250) { progress(got); last = now }
                            }
                        }
                    }
                } finally { c.disconnect() }
                if (size <= 0 || out.length() == size) return
            } catch (e: Packs.Cancelled) {
                throw e
            } catch (e: Exception) {
                if (++tries >= 6) throw java.io.IOException("Download stopped. Check the internet and try again.")
                Thread.sleep(3000L * tries)
            }
        }
    }
}

fun fmtSize(b: Long): String = when {
    b >= 1_000_000_000 -> "%.1f GB".format(b / 1e9)
    b >= 1_000_000 -> "%.0f MB".format(b / 1e6)
    b >= 1_000 -> "%.0f KB".format(b / 1e3)
    else -> "$b B"
}
