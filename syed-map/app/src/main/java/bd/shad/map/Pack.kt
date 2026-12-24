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
        look()
    }

    fun chooseWifi(v: Boolean) {
        wifiOnly = v
        prefs.edit().putBoolean("wifi", v).apply()
        if (!v && phase == Phase.NO_WIFI) start(app)
    }

    private fun dir(v: Int) = File(root, "v$v")
    fun file(name: String): File? = if (have > 0) File(dir(have), name).takeIf { it.exists() } else null

    private fun look() {
        runCatching {
            val o = JSONObject(File(root, "ready.json").readText())
            val v = o.getInt("version")
            if (listOf("bd.map", "bd.graph", "bd.places").all { File(dir(v), it).exists() }) {
                have = v
                haveDate = o.optString("date")
            }
        }
    }

    /** Map files of version 1.0.7 and before. They stay in use until the new map is on the phone. */
    fun oldMaps(): List<File> = if (have > 0) emptyList() else
        File(app.filesDir, "packs").listFiles().orEmpty().filter { !it.name.startsWith(".") }
            .mapNotNull { d -> File(d, d.name + ".map").takeIf { it.exists() } }

    fun hasUpdate() = have > 0 && (info?.version ?: 0) > have

    /** Asks the server what is new. Only a few KB. */
    fun refresh(): Boolean = try {
        val text = Net.text(DATA + "packs.json")
        val i = PackInfo.parse(text)
        File(root, "packs.json").writeText(text)
        info = i
        infoError = false
        true
    } catch (e: Exception) {
        infoError = info == null
        false
    }

    private fun wanted() = prefs.getBoolean("want", false)

    /** Carries on with a download that the phone or the network stopped. */
    fun resume(ctx: Context) {
        if (wanted() && !busy && phase != Phase.ERROR) start(ctx)
    }

    fun start(ctx: Context) {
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
        prefs.edit().remove("want").apply()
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

    fun used(): Long = root.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun removeAll() {
        have = 0
        changed++
        root.listFiles().orEmpty().filter { it.name != "packs.json" }.forEach { it.deleteRecursively() }
    }

    /** The small map that comes with the app: main roads, rivers and towns. */
    fun overview(): File? {
        val f = File(app.filesDir, "overview.map")
        val stamp = File(app.filesDir, "overview.stamp")
        val ver = BuildConfig.VERSION_CODE.toString()
        if (f.exists() && stamp.exists() && stamp.readText() == ver) return f
        return try {
            val tmp = File(app.filesDir, "overview.tmp")
            app.assets.open("overview.map").use { i -> tmp.outputStream().use { i.copyTo(it) } }
            tmp.renameTo(f)
            stamp.writeText(ver)
            f
        } catch (e: Exception) {
            f.takeIf { it.exists() }
        }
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
