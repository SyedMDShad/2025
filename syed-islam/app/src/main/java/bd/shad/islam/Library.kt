package bd.shad.islam

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * The big offline library: every hadith book in Arabic, Bangla and English, more Quran translations,
 * tafsir and the HadeethEnc.com encyclopedia. It is one database file that is downloaded once
 * (so app updates stay small) and then works without internet for good.
 */
object Library {
    /** The library version this app needs. A newer one is fetched once when the app asks for it. */
    const val VERSION = 1
    private const val BASE = "https://github.com/SyedMDShad/2025/releases/download/islam-library-$VERSION/"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** "" when idle, otherwise what is happening now. */
    var status by mutableStateOf("")
    var progress by mutableFloatStateOf(-1f)
    var error by mutableStateOf("")
    /** Bumped when the library becomes ready, so pages read it again. */
    var version by mutableIntStateOf(0)
    var sizeMb by mutableIntStateOf(0)

    private var db: SQLiteDatabase? = null

    private fun dir(ctx: Context) = File(ctx.filesDir, "library").apply { mkdirs() }
    private fun file(ctx: Context) = File(dir(ctx), "islam-v$VERSION.db")

    fun ready(ctx: Context): Boolean = file(ctx).exists()
    val busy get() = status.isNotEmpty()

    @Synchronized
    fun db(ctx: Context): SQLiteDatabase? {
        db?.let { if (it.isOpen) return it }
        val f = file(ctx)
        if (!f.exists()) return null
        return runCatching { SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS) }
            .onFailure { Log.e(TAG, "library open", it) }.getOrNull().also { db = it }
    }

    fun onWifi(ctx: Context): Boolean = runCatching {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }.getOrDefault(false)

    /** Starts by itself only on Wi-Fi, so mobile data is never used without a tap. */
    fun autoStart(ctx: Context) = runCatching { autoStart0(ctx) }.onFailure { Log.w(TAG, "library auto start", it) }

    private fun autoStart0(ctx: Context) {
        if (!ready(ctx) && !busy && onWifi(ctx)) start(ctx)
        if (sizeMb == 0 && !ready(ctx)) scope.launch { runCatching { sizeMb = (JSONObject(text(BASE + "library.json")).getLong("gz") / 1048576).toInt() } }
    }

    fun start(ctx0: Context) {
        if (busy) return
        val ctx = ctx0.applicationContext
        error = ""; status = "Starting…"; progress = 0f
        scope.launch {
            try {
                fetch(ctx)
                version++
            } catch (e: Throwable) {
                Log.w(TAG, "library", e)
                error = "The download stopped. Check the internet and press the button again; it goes on from where it stopped."
            } finally {
                status = ""; progress = -1f
            }
        }
    }

    private fun text(url: String): String {
        val c = open(url, 0)
        try { return c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }

    /** Follows GitHub's redirect by hand so a resume (Range) reaches the file server too. */
    private fun open(url0: String, from: Long): HttpURLConnection {
        var url = url0
        repeat(6) {
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 20000; c.readTimeout = 60000
            c.setRequestProperty("User-Agent", "Islam-app")
            if (from > 0) c.setRequestProperty("Range", "bytes=$from-")
            val code = c.responseCode
            if (code in 300..399) { url = c.getHeaderField("Location") ?: error("No redirect"); c.disconnect(); return@repeat }
            if (code != 200 && code != 206) { c.disconnect(); error("Server answered $code") }
            return c
        }
        error("Too many redirects")
    }

    private fun fetch(ctx: Context) {
        val info = JSONObject(text(BASE + "library.json"))
        val gzSize = info.getLong("gz")
        val dbSize = info.getLong("size")
        sizeMb = (gzSize / 1048576).toInt()
        val part = File(dir(ctx), "islam-v$VERSION.db.gz.part")
        if (part.length() > gzSize) part.delete()
        if (part.length() < gzSize) {
            val c = open(BASE + "islam-library.db.gz", part.length())
            val append = c.responseCode == 206
            var done = if (append) part.length() else 0L
            try {
                c.inputStream.use { input ->
                    java.io.FileOutputStream(part, append).use { o ->
                        val buf = ByteArray(128 * 1024)
                        while (true) {
                            val n = input.read(buf); if (n < 0) break
                            o.write(buf, 0, n); done += n
                            progress = done.toFloat() / gzSize
                            status = "Downloading the library"
                        }
                    }
                }
            } finally { c.disconnect() }
            if (part.length() != gzSize) error("Download incomplete")
        }
        status = "Getting the library ready"; progress = 0f
        val tmp = File(dir(ctx), "islam-v$VERSION.db.tmp")
        GZIPInputStream(part.inputStream().buffered(1 shl 17), 1 shl 17).use { input ->
            tmp.outputStream().use { o ->
                val buf = ByteArray(256 * 1024); var done = 0L
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    o.write(buf, 0, n); done += n
                    progress = (done.toFloat() / dbSize).coerceAtMost(1f)
                }
            }
        }
        if (tmp.length() != dbSize) { tmp.delete(); part.delete(); error("Library file is damaged") }
        SQLiteDatabase.openDatabase(tmp.path, null, SQLiteDatabase.OPEN_READONLY).use { d ->
            d.rawQuery("SELECT v FROM meta WHERE k='version'", null).use { if (!it.moveToFirst()) error("Library file is damaged") }
        }
        if (!tmp.renameTo(file(ctx))) error("Could not save the library")
        part.delete()
        dir(ctx).listFiles()?.forEach { if (it.name != file(ctx).name) it.delete() }
        // Old per-book hadith downloads are no longer needed.
        File(ctx.filesDir, "hadith").listFiles()?.forEach { if (it.name !in setOf("nawawi", "qudsi")) it.deleteRecursively() }
    }

    fun sizeOnPhone(ctx: Context): Long = file(ctx).length()
}
