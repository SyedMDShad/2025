package bd.shad.sports

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Gets the last version of the old app that is a part of this one now. Only that version can hand its data over, and the old
 * app is no longer in the Store list. The phone's own installer asks before it installs; the old app keeps its data.
 */
object OldApp {
    private const val INDEX = "https://raw.githubusercontent.com/SyedMDShad/2025/store-index/index.json"
    /** What happens now, for the note above the button; empty = nothing. */
    var state by mutableStateOf(""); private set
    @Volatile private var busy = false

    /** [then] runs off the main thread once the last version is installed. */
    fun get(c: Context, pkg: String, tag: String, then: (Context) -> Unit) {
        val ctx = c.applicationContext
        if (busy) return
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            state = "Allow installing here, then come back and press the button again."
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        busy = true; state = "Downloading…"
        Thread {
            try {
                val apk = load(ctx, pkg, tag)
                val want = ctx.packageManager.getPackageArchiveInfo(apk.path, 0)!!.longVersionCode
                fun there() = runCatching { ctx.packageManager.getPackageInfo(pkg, 0).longVersionCode >= want }.getOrDefault(false)
                if (!there()) {
                    state = "Press Update in the window that opens, then come back here."
                    ctx.startActivity(Intent(Intent.ACTION_VIEW)
                        .setDataAndType(FileProvider.getUriForFile(ctx, ctx.packageName + ".files", apk), "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
                    busy = false // the window can be closed; the button may then be pressed again
                    var n = 0
                    while (!there() && n++ < 150) Thread.sleep(2000)
                }
                if (there()) { state = ""; Thread.sleep(1000); then(ctx) }
            } catch (e: Throwable) {
                Log.w("OldApp", "last version of $pkg", e)
                state = "Download failed. Check the internet and try again."
            } finally { busy = false }
        }.start()
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 15000; readTimeout = 60000 }

    private fun load(ctx: Context, pkg: String, tag: String): File {
        val list = JSONArray(open(INDEX).inputStream.bufferedReader().use { it.readText() })
        var best = -1L; var url = ""; var size = 0L
        for (i in 0 until list.length()) {
            val r = list.getJSONObject(i)
            val v = r.optString("tag_name").takeIf { it.startsWith(tag) }?.removePrefix(tag)?.toLongOrNull() ?: continue
            val a = r.optJSONArray("assets") ?: continue
            for (j in 0 until a.length()) a.getJSONObject(j).let { if (v > best && it.optString("name").endsWith(".apk")) { best = v; url = it.getString("browser_download_url"); size = it.optLong("size") } }
        }
        check(url.startsWith("https://github.com/SyedMDShad/2025/")) { "no version in the list" }
        val out = File(File(ctx.cacheDir, "apk").apply { mkdirs() }, "$pkg-last.apk")
        open(url).inputStream.use { a -> out.outputStream().use { a.copyTo(it, 64 * 1024) } }
        if ((size > 0 && out.length() != size) || ctx.packageManager.getPackageArchiveInfo(out.path, 0)?.packageName != pkg) { out.delete(); error("The file did not arrive whole") }
        return out
    }
}
