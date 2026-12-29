package bd.shad.map

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import bd.shad.map.transit.Transit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

/** A newer app on the server. [notes] says what is new in it. */
class AppRelease(val build: Int, val url: String, val size: Long, val sha: String, val notes: String, val name: String)

/**
 * Finds a newer app and newer lists of buses, metro and trains, and fetches them from inside the app.
 * Everything the app keeps stays, because the new app is put over the old one.
 */
object Updater {
    private const val EVERY = 6 * 3600_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("update", Context.MODE_PRIVATE)
    private val apks get() = File(app.cacheDir, "apk").apply { mkdirs() }

    var busy by mutableStateOf(false); private set
    var msg by mutableStateOf(""); private set
    var newRelease by mutableStateOf<AppRelease?>(null); private set
    /** 0 to 1 while the new app is on its way, -1 when it isn't. */
    var progress by mutableFloatStateOf(-1f); private set
    /** The card on the map was closed for this version. */
    var later by mutableStateOf(0); private set
    /** He pressed the button and was sent to allow installing first. */
    private var waiting = false

    val card get() = newRelease?.takeIf { it.build != later || progress >= 0f }

    fun init(ctx: Context) {
        app = ctx.applicationContext
        later = prefs.getInt("later", 0)
        runCatching { newer(JSONObject(prefs.getString("app", "")!!)) }
        Newer.read(ctx)?.let { newRelease = it }
    }

    private fun newer(o: JSONObject) {
        newRelease = Newer.parse(o)
        if (newRelease == null) apks.listFiles().orEmpty().forEach { it.delete() }
    }

    /** On opening the app and on coming back to it: a look at a file of 1 KB, at most every 6 hours. */
    fun quiet() {
        if (waiting && canInstall()) {
            waiting = false
            install(app)
            return
        }
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("asked", 0) in 0 until EVERY) return
        check(false)
    }

    fun check(manual: Boolean) {
        if (busy) return
        busy = true
        if (manual) msg = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val text = Net.text(BuildConfig.UPDATES + "app.json")
                    val o = JSONObject(text)
                    Newer.keep(app, text)
                    prefs.edit().putString("app", text).putLong("asked", System.currentTimeMillis()).apply()
                    runCatching { lists(o.getJSONObject("transit")) }
                    o
                }
            }
            busy = false
            r.onSuccess {
                runCatching { newer(it) }
                if (manual) {
                    if (newRelease == null) msg = "You have the newest version."
                    else later = 0
                }
            }.onFailure { if (manual) msg = "Could not reach the server. Check the internet and try again." }
        }
    }

    /** Newer bus, metro and train lists. They are used from the next time the app starts. */
    private fun lists(o: JSONObject) {
        val v = o.getInt("version")
        if (o.getInt("format") != Atlas.FORMAT || v <= Atlas.listVersion()) return
        var gz = ByteArray(0)
        Net.stream(BuildConfig.UPDATES + o.getString("file")) { gz = it.readBytes() }
        if (sha(gz) != o.getString("sha256")) return
        val text = GZIPInputStream(gz.inputStream()).use { it.readBytes().toString(Charsets.UTF_8) }
        if (Transit(text).version == v) Atlas.keepLists(v, text)
    }

    private fun sha(b: ByteArray) = hex(MessageDigest.getInstance("SHA-256").digest(b))
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    private fun good(f: File, r: AppRelease): Boolean {
        if (f.length() != r.size) return false
        val d = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s ->
            val b = ByteArray(1 shl 16)
            while (true) { val n = s.read(b); if (n < 0) break; d.update(b, 0, n) }
        }
        return hex(d.digest()) == r.sha
    }

    /** Fetches the new app. What is already here is kept, and a dropped line is taken up again. */
    private fun fetch(r: AppRelease): File {
        val end = File(apks, "bd-map-${r.build}.apk")
        apks.listFiles().orEmpty().filter { !it.name.startsWith(end.name) }.forEach { it.delete() }
        if (end.exists() && good(end, r)) return end
        val part = File(apks, end.name + ".part")
        var tries = 0
        while (true) {
            try {
                if (part.length() < r.size) more(r, part)
                if (good(part, r)) {
                    end.delete()
                    if (!part.renameTo(end)) throw IOException("not kept")
                    return end
                }
                part.delete()
                throw IOException("damaged")
            } catch (e: IOException) {
                if (++tries >= 5) throw e
                Thread.sleep(1500L * tries)
            }
        }
    }

    private fun more(r: AppRelease, part: File) {
        var url = r.url
        var hops = 0
        while (true) {
            val have = part.length()
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = 20000
                c.readTimeout = 40000
                c.setRequestProperty("User-Agent", "BD-Map")
                if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
                val code = c.responseCode
                if (code in 300..399 && hops++ < 6) {
                    url = URL(URL(url), c.getHeaderField("Location")).toString()
                    continue
                }
                if (code != 200 && code != 206) {
                    if (code == 416) part.delete()
                    throw IOException("Server answered $code")
                }
                val add = code == 206
                var done = if (add) have else 0L
                java.io.FileOutputStream(part, add).use { o ->
                    c.inputStream.use { s ->
                        val b = ByteArray(1 shl 16)
                        var last = 0L
                        while (true) {
                            val n = s.read(b)
                            if (n < 0) break
                            o.write(b, 0, n)
                            done += n
                            val now = System.currentTimeMillis()
                            if (now - last > 100) {
                                last = now
                                val p = (done.toFloat() / r.size).coerceIn(0f, 1f)
                                scope.launch { if (progress >= 0f) progress = p }
                            }
                        }
                    }
                }
                return
            } finally {
                c.disconnect()
            }
        }
    }

    private fun canInstall() = app.packageManager.canRequestPackageInstalls()

    fun install(ctx: Context) {
        val r = newRelease ?: return
        if (progress >= 0f) return
        if (!canInstall()) {
            waiting = true
            msg = "Turn on \"Allow from this source\" for BD Map and come back. The update then goes on by itself."
            runCatching {
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            return
        }
        progress = 0f
        msg = ""
        scope.launch {
            val f = withContext(Dispatchers.IO) { runCatching { fetch(r) } }
            progress = -1f
            f.onSuccess { apk ->
                msg = "Press Update in the window of the phone. Your saved places and the map stay."
                runCatching {
                    val uri = FileProvider.getUriForFile(app, app.packageName + ".files", apk)
                    ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
                }.onFailure { msg = "The phone could not open the installer." }
            }.onFailure { msg = "The download stopped. Press again, and it goes on from where it was." }
        }
    }

    /** "Update now" was pressed in the settings of Steps */
    fun fromSteps(ctx: Context) { Newer.read(app)?.let { newRelease = it }; later = 0; install(ctx) }

    fun notNow() {
        later = newRelease?.build ?: 0
        prefs.edit().putInt("later", later).apply()
    }
}
