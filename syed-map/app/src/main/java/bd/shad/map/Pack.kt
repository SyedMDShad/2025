package bd.shad.map

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

private const val DATA = "https://github.com/SyedMDShad/2025/releases/download/map-data-2/"

/** A piece of a file, small enough to fetch again when the line drops. */
class Chunk(val name: String, val size: Long, val raw: Long, val sha: String)

/** One file of the offline map: the map itself, the buildings, the road network or the places. */
class Part(val id: String, val file: String, val raw: Long, val chunks: List<Chunk>) {
    val size = chunks.sumOf { it.size }
}

class PackInfo(val version: Int, val date: String, val parts: List<Part>) {
    val size = parts.sumOf { it.size }
    val raw = parts.sumOf { it.raw }

    companion object {
        fun parse(s: String): PackInfo {
            val o = JSONObject(s)
            fun <T> JSONArray.each(f: (JSONObject) -> T) = List(length()) { f(getJSONObject(it)) }
            return PackInfo(o.getInt("version"), o.optString("date"), o.getJSONArray("parts").each { p ->
                Part(p.getString("id"), p.getString("file"), p.getLong("raw"), p.getJSONArray("chunks").each { c ->
                    Chunk(c.getString("name"), c.getLong("size"), c.getLong("raw"), c.getString("sha256"))
                })
            })
        }
    }
}

/** A piece of a file for one division: [raw] bytes that belong at [at], with zeros where the division has nothing. */
class Slice(val file: String, val at: Long, val chunk: Chunk)

/** One division (or "base", which every phone needs: all places, the main roads and the map from far away). */
class Division(val id: String, val name: String, val slices: List<Slice>) {
    val size = slices.sumOf { it.chunk.size }
}

/** What divisions.json tells (data/divide.py). All divisions together are exactly the files of the whole country. */
class SplitInfo(val version: Int, val date: String, val files: Map<String, Pair<Long, String>>, val list: List<Division>, val squares: JSONObject) {
    val base get() = list.first { it.id == "base" }
    val divisions get() = list.filter { it.id != "base" }

    companion object {
        fun parse(s: String): SplitInfo {
            val o = JSONObject(s)
            fun <T> JSONArray.each(f: (JSONObject) -> T) = List(length()) { f(getJSONObject(it)) }
            return SplitInfo(o.getInt("version"), o.optString("date"), o.getJSONArray("files").each { it.getString("file") to (it.getLong("raw") to it.getString("sha256")) }.toMap(),
                o.getJSONArray("divisions").each { d ->
                    Division(d.getString("id"), d.getString("name"), d.getJSONArray("parts").each { p -> p.getJSONArray("chunks").each { c -> Slice(p.getString("file"), c.getLong("at"), Chunk(c.getString("name"), c.getLong("size"), c.getLong("raw"), c.getString("sha256"))) } }.flatten())
                }, o.getJSONObject("squares"))
        }
    }
}

enum class Phase { IDLE, STARTING, DOWNLOADING, NO_WIFI, ERROR }

/** The offline map of Bangladesh: what is on the phone, what can be fetched, and fetching it. */
object Pack {
    private lateinit var app: Context
    private lateinit var root: File

    /** Newest one on the server, as far as known. */
    var info by mutableStateOf<PackInfo?>(null); private set
    var infoError by mutableStateOf(false); private set
    /** Version on the phone, 0 when there is none yet. */
    var have by mutableIntStateOf(0); private set
    var haveDate by mutableStateOf(""); private set
    /** The divisions on the phone; null = the whole country (or nothing, when [have] is 0). */
    var parts by mutableStateOf<Set<String>?>(null); private set
    var split by mutableStateOf<SplitInfo?>(null); private set
    /** the division that is coming now, "" for the whole country */
    var doing by mutableStateOf(""); private set
    /** Goes up when the files on the phone change. */
    var changed by mutableIntStateOf(0); private set

    var phase by mutableStateOf(Phase.IDLE)
    var done by mutableStateOf(0L)
    var total by mutableStateOf(0L)
    var error by mutableStateOf("")

    private val prefs get() = app.getSharedPreferences("pack", Context.MODE_PRIVATE)
    var wifiOnly by mutableStateOf(true); private set
    val busy get() = phase == Phase.STARTING || phase == Phase.DOWNLOADING

    fun init(ctx: Context) {
        app = ctx.applicationContext
        root = File(app.filesDir, "bd").apply { mkdirs() }
        wifiOnly = prefs.getBoolean("wifi", true)
        runCatching { info = PackInfo.parse(File(root, "packs.json").readText()) }
        runCatching { split = SplitInfo.parse(File(root, "divisions.json").readText()) }
        look()
    }

    fun chooseWifi(v: Boolean) {
        wifiOnly = v
        prefs.edit().putBoolean("wifi", v).apply()
        if (!v && phase == Phase.NO_WIFI) begin(app)
    }

    private fun dir(v: Int) = File(root, "v$v")
    fun file(name: String): File? = MapFiles.file(app, name)

    private fun look() {
        val h = MapFiles.have(app)
        have = h?.version ?: 0
        haveDate = h?.date ?: ""
        parts = h?.parts
    }

    /** With only some divisions on the phone: which squares of the map are there. */
    fun squares(): Pair<Squares, Int>? {
        val h = MapFiles.have(app) ?: return null
        val on = h.parts ?: return null
        return runCatching {
            val i = SplitInfo.parse(File(h.dir, "divisions.json").readText())
            Squares.parse(i.squares) to i.divisions.withIndex().sumOf { (n, d) -> if (d.id in on) 1 shl n else 0 }
        }.getOrNull()
    }

    /** Map files of version 1.0.7 and before. They stay in use until the new map is on the phone. */
    fun oldMaps(): List<File> = if (have > 0) emptyList() else
        File(app.filesDir, "packs").listFiles().orEmpty().filter { !it.name.startsWith(".") }
            .mapNotNull { d -> File(d, d.name + ".map").takeIf { it.exists() } }

    fun hasUpdate() = have > 0 && (if (parts == null) info?.version ?: 0 else split?.version ?: 0) > have

    /** Asks the server what is new. Only a few KB. */
    fun refresh(): Boolean = try {
        val text = Net.text(DATA + "packs.json")
        val i = PackInfo.parse(text)
        File(root, "packs.json").writeText(text)
        info = i
        infoError = false
        // the list of divisions is only needed by someone who has not the whole country
        if (parts != null) refreshSplit()
        true
    } catch (e: Exception) {
        infoError = info == null
        false
    }

    fun refreshSplit(): Boolean = try {
        val text = Net.text(DATA + "divisions.json")
        val i = SplitInfo.parse(text)
        File(root, "divisions.json").writeText(text)
        split = i
        true
    } catch (e: Exception) {
        false
    }

    /** Fetches one division (with the base when it is the first). */
    fun get(ctx: Context, id: String) {
        val now = prefs.getString("wantParts", "").orEmpty().split(',').filter { it.isNotEmpty() }
        prefs.edit().putString("wantParts", (now + id).distinct().joinToString(",")).apply()
        if (phase == Phase.ERROR) phase = Phase.IDLE
        begin(ctx)
    }

    /** The newer map of the divisions that are here. */
    fun renew(ctx: Context) {
        prefs.edit().putString("wantParts", parts.orEmpty().filter { it != "base" }.joinToString(",").ifEmpty { "base" }).apply()
        begin(ctx)
    }

    /** Fetches the whole country. Whoever has some divisions gets only the ones that are missing. */
    fun start(ctx: Context) {
        val on = parts
        val i = split
        val some = on != null && i != null && i.version == have
        prefs.edit().putString("wantParts", if (some) i!!.divisions.map { it.id }.filter { it !in on!! }.joinToString(",") else "").apply()
        begin(ctx)
    }

    private fun wanted() = prefs.getBoolean("want", false)

    /** Carries on with a download that the phone or the network stopped. */
    fun resume(ctx: Context) {
        if (wanted() && !busy && phase != Phase.ERROR) begin(ctx)
    }

    private fun begin(ctx: Context) {
        if (busy) return
        prefs.edit().putBoolean("want", true).apply()
        stop = false
        error = ""
        if (wifiOnly && !onWifi()) {
            phase = Phase.NO_WIFI
            return
        }
        phase = Phase.STARTING
        try {
            ContextCompat.startForegroundService(ctx, Intent(ctx, PackService::class.java))
        } catch (e: Exception) {
            phase = Phase.IDLE
        }
    }

    @Volatile private var stop = false

    fun cancel() {
        stop = true
        prefs.edit().remove("want").remove("wantParts").apply()
        if (!busy) phase = Phase.IDLE
    }

    fun onWifi(): Boolean {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val c = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        if (c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return false
        return c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private class Halt(val why: Phase) : Exception()

    private fun check() {
        if (stop) throw Halt(Phase.IDLE)
        if (wifiOnly && !onWifi()) throw Halt(Phase.NO_WIFI)
    }

    /** Fetches what is wanted. Runs on the service's thread. */
    fun work(progress: () -> Unit) {
        try {
            if (!refresh() && info == null) error("Can't reach the server. Check the internet and try again.")
            val ids = prefs.getString("wantParts", "").orEmpty().split(',').filter { it.isNotEmpty() }
            if (ids.isNotEmpty()) {
                some(ids, progress)
                return
            }
            doing = ""
            val i = info!!
            val v = i.version
            val d = dir(v).apply { mkdirs() }
            val parts = i.parts
            total = parts.sumOf { it.size }
            var before = 0L
            for (p in parts) {
                fetch(p, d, before, progress)
                before += p.size
            }
            // Ready: from now on this version is used, and older files can go
            val tmp = File(root, "ready.tmp")
            tmp.writeText(JSONObject().put("version", v).put("date", i.date).toString())
            if (!tmp.renameTo(File(root, "ready.json"))) error("Could not save the map")
            prefs.edit().remove("want").apply()
            root.listFiles().orEmpty().filter { it.isDirectory && it.name != "v$v" }.forEach { it.deleteRecursively() }
            File(root, "parts.json").delete()
            File(app.filesDir, "packs").deleteRecursively()
            File(app.filesDir, "regions.json").delete()
            look()
            changed++
            phase = Phase.IDLE
        } catch (e: Halt) {
            phase = e.why
        } catch (e: Exception) {
            error = when (e) {
                is java.io.IOException -> if (app.filesDir.usableSpace < 100_000_000) "The phone is out of space." else "The internet stopped. What is already here is kept."
                else -> e.message ?: "Something went wrong"
            }
            phase = Phase.ERROR
        }
    }

    /**
     * Divisions, one after the other. The files have the full length from the start; every piece is laid over what is there (OR), which only
     * ever adds. What has arrived is noted in parts.done, so a stopped download goes on where it was.
     */
    private fun some(first: List<String>, progress: () -> Unit) {
        if (!refreshSplit() && split == null) error("Can't reach the server. Check the internet and try again.")
        val i = split!!
        val v = i.version
        val d = File(root, "parts$v").apply { mkdirs() }
        val old = MapFiles.some(app)
        File(d, "divisions.json").writeText(File(root, "divisions.json").readText())
        val log = File(d, "parts.done")
        val there = runCatching { log.readLines().toHashSet() }.getOrDefault(HashSet())
        val here = LinkedHashSet<String>(if (old?.version == v) old.parts!! else emptySet())
        // a newer map: the divisions of the old one come too
        val before = if (old != null && old.version != v) old.parts!!.filter { it != "base" } else emptyList()
        while (true) {
            val want = prefs.getString("wantParts", "").orEmpty().split(',').filter { w -> w.isNotEmpty() && i.list.any { it.id == w } }
            val todo = (listOf("base") + before + first + want).distinct().filter { it !in here }
            if (todo.isEmpty()) break
            val now = i.list.first { it.id == todo[0] }
            doing = if (now.id == "base" && todo.size > 1) i.list.first { it.id == todo[1] }.name else now.name
            val all = i.list.filter { it.id in todo }.flatMap { it.slices }
            total = all.sumOf { it.chunk.size }
            var got = all.filter { it.chunk.name in there }.sumOf { it.chunk.size }
            for ((name, f) in i.files) RandomAccessFile(File(d, name), "rw").use { if (it.length() != f.first) it.setLength(f.first) }
            for (s in now.slices) {
                if (s.chunk.name in there) continue
                if (app.filesDir.usableSpace < s.chunk.raw * 2 + 60_000_000) error("Not enough space. Free some, then go on.")
                val gz = chunk(s.chunk) { x -> done = got + x; progress() }
                val b = GZIPInputStream(gz.inputStream(), 1 shl 16).use { it.readBytes() }
                if (b.size.toLong() != s.chunk.raw) error("The download was damaged. Try again.")
                RandomAccessFile(File(d, s.file), "rw").use { f ->
                    // block by block; blocks of zeros are not written, so they take no space on the phone
                    val was = ByteArray(1 shl 16)
                    var at = 0
                    while (at < b.size) {
                        val n = minOf(was.size, b.size - at)
                        if ((at until at + n).any { b[it].toInt() != 0 }) {
                            f.seek(s.at + at)
                            f.readFully(was, 0, n)
                            for (k in 0 until n) was[k] = (was[k].toInt() or b[at + k].toInt()).toByte()
                            f.seek(s.at + at)
                            f.write(was, 0, n)
                        }
                        at += n
                    }
                    f.fd.sync()
                }
                log.appendText(s.chunk.name + "\n")
                there += s.chunk.name
                got += s.chunk.size
                done = got
                progress()
            }
            here += now.id
            // a newer map takes over only when it has everything of the old one
            if (before.any { it !in here }) continue
            if (i.list.all { it.id in here }) {
                whole(i, d)
                break
            }
            val tmp = File(root, "parts.tmp")
            tmp.writeText(JSONObject().put("version", v).put("date", i.date).put("have", JSONArray(here.toList())).toString())
            if (!tmp.renameTo(File(root, "parts.json"))) error("Could not save the map")
            root.listFiles().orEmpty().filter { it.isDirectory && it.name.startsWith("parts") && it.name != "parts$v" }.forEach { it.deleteRecursively() }
            look()
            changed++
        }
        prefs.edit().remove("want").remove("wantParts").apply()
        doing = ""
        phase = Phase.IDLE
    }

    /** All divisions are here: together they are the files of the whole country. Checked, then kept as if they had come in one piece. */
    private fun whole(i: SplitInfo, d: File) {
        for ((name, f) in i.files) {
            val sha = MessageDigest.getInstance("SHA-256")
            File(d, name).inputStream().use { s -> val b = ByteArray(1 shl 18); while (true) { val k = s.read(b); if (k < 0) break; sha.update(b, 0, k) } }
            if (sha.digest().joinToString("") { "%02x".format(it) } != f.second) {
                File(d, "parts.done").delete()
                error("The map was damaged. Touch Go on to fetch it again.")
            }
        }
        val to = dir(i.version)
        to.deleteRecursively()
        if (!d.renameTo(to)) error("Could not save the map")
        val tmp = File(root, "ready.tmp")
        tmp.writeText(JSONObject().put("version", i.version).put("date", i.date).toString())
        if (!tmp.renameTo(File(root, "ready.json"))) error("Could not save the map")
        File(root, "parts.json").delete()
        look()
        changed++
    }

    private fun fetch(p: Part, d: File, before: Long, progress: () -> Unit) {
        val end = File(d, p.file)
        if (end.exists() && end.length() == p.raw) {
            done = before + p.size
            return
        }
        val part = File(d, p.file + ".part")
        val left = p.raw - part.length()
        if (app.filesDir.usableSpace < left + 60_000_000) error("Not enough space. ${sizeText(left)} more is needed.")
        RandomAccessFile(part, "rw").use { f ->
            // Whole chunks are kept; a half one is fetched again
            var at = 0L
            var got = 0L
            var n = 0
            while (n < p.chunks.size && at + p.chunks[n].raw <= f.length()) {
                at += p.chunks[n].raw
                got += p.chunks[n].size
                n++
            }
            f.setLength(at)
            f.seek(at)
            while (n < p.chunks.size) {
                val c = p.chunks[n]
                val gz = chunk(c) { have -> done = before + got + have; progress() }
                GZIPInputStream(gz.inputStream(), 1 shl 16).use { s ->
                    val b = ByteArray(1 shl 16)
                    while (true) {
                        val k = s.read(b)
                        if (k < 0) break
                        f.write(b, 0, k)
                    }
                }
                f.fd.sync()
                at += c.raw
                if (f.length() != at) error("The download was damaged. Try again.")
                got += c.size
                n++
                done = before + got
                progress()
            }
        }
        if (!part.renameTo(end)) error("Could not save the map")
    }

    private fun chunk(c: Chunk, progress: (Long) -> Unit): ByteArray {
        var tries = 0
        while (true) {
            check()
            try {
                val out = ByteArrayOutputStream(c.size.toInt())
                Net.stream(DATA + c.name) { s ->
                    val b = ByteArray(1 shl 16)
                    var last = 0L
                    while (true) {
                        val k = s.read(b)
                        if (k < 0) break
                        out.write(b, 0, k)
                        val now = System.currentTimeMillis()
                        if (now - last > 300) {
                            check()
                            progress(out.size().toLong())
                            last = now
                        }
                    }
                }
                val bytes = out.toByteArray()
                val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                if (sha == c.sha) return bytes
                throw java.io.IOException("damaged")
            } catch (e: Halt) {
                throw e
            } catch (e: Exception) {
                if (++tries >= 6) throw java.io.IOException(e.message)
                Thread.sleep(2000L * tries)
            }
        }
    }

    /** Bytes on the phone. The files of single divisions have holes, so the blocks count, not the length. */
    fun used(): Long = root.walkTopDown().filter { it.isFile }.sumOf { f -> if (parts == null) f.length() else runCatching { android.system.Os.stat(f.path).st_blocks * 512 }.getOrDefault(0L) }

    fun removeAll() {
        have = 0
        parts = null
        changed++
        root.listFiles().orEmpty().filter { it.name != "packs.json" && it.name != "divisions.json" }.forEach { it.deleteRecursively() }
    }
}

object Net {
    fun stream(from: String, read: (java.io.InputStream) -> Unit) {
        var url = from
        var hops = 0
        while (true) {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = 20000
                c.readTimeout = 40000
                c.setRequestProperty("User-Agent", "BD-Map")
                val code = c.responseCode
                if (code in 300..399 && hops++ < 6) {
                    url = URL(URL(url), c.getHeaderField("Location")).toString()
                    continue
                }
                if (code != 200) throw java.io.IOException("Server answered $code")
                c.inputStream.use(read)
                return
            } finally {
                c.disconnect()
            }
        }
    }

    fun text(url: String): String {
        var s = ""
        stream(url) { s = it.bufferedReader().readText() }
        return s
    }
}

fun sizeText(b: Long): String = when {
    b >= 1_000_000_000 -> "%.1f GB".format(b / 1e9)
    b >= 1_000_000 -> "%.0f MB".format(b / 1e6)
    else -> "%.0f KB".format(b / 1e3)
}
