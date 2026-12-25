package bd.shad.islam

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val RELEASES_API = "https://api.github.com/repos/SyedMDShad/2025/releases?per_page=100&page="
private const val TAG_PREFIX = "islam-build-"

data class AppRelease(val build: Int, val apkUrl: String, val size: Long, val name: String)

/** "1.1" out of a release title such as "Islam 1.1 · 25 Dec 2026". */
private fun shortName(title: String, build: Int) = Regex("""\d+\.\d+(\.\d+)?""").find(title)?.value ?: "$build"

/** Finds new Islam builds on GitHub and installs them from inside the app. Your data stays. */
object Updater {
    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 30000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            if (c.responseCode != 200) error("Server answered ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    /** GitHub allows 60 checks an hour per network; when that is used up, the small public list of all versions is read. */
    fun latest(): AppRelease? = try { latestApi() } catch (e: Exception) { latestIndex() ?: throw e }

    private fun latestIndex(): AppRelease? {
        val arr = JSONArray(get("https://raw.githubusercontent.com/SyedMDShad/2025/store-index/index.json"))
        var best: AppRelease? = null
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            val tag = r.optString("tag_name")
            if (!tag.startsWith(TAG_PREFIX)) continue
            val n = tag.removePrefix(TAG_PREFIX).toIntOrNull() ?: continue
            val assets = r.optJSONArray("assets") ?: continue
            for (j in 0 until assets.length()) {
                val a = assets.getJSONObject(j)
                if (a.optString("name").endsWith(".apk") && (best == null || n > best.build))
                    best = AppRelease(n, a.optString("browser_download_url"), a.optLong("size"), shortName(r.optString("name"), n))
            }
        }
        return best
    }

    private fun latestApi(): AppRelease? {
        var best: AppRelease? = null
        for (page in 1..3) {
            val arr = JSONArray(get(RELEASES_API + page))
            for (i in 0 until arr.length()) {
                val r = arr.getJSONObject(i)
                if (r.optBoolean("draft") || r.optBoolean("prerelease")) continue
                val tag = r.optString("tag_name")
                if (!tag.startsWith(TAG_PREFIX)) continue
                val n = tag.removePrefix(TAG_PREFIX).toIntOrNull() ?: continue
                val assets = r.optJSONArray("assets") ?: continue
                for (j in 0 until assets.length()) {
                    val a = assets.getJSONObject(j)
                    if (a.optString("name").endsWith(".apk") && (best == null || n > best.build)) {
                        best = AppRelease(n, a.optString("browser_download_url"), a.optLong("size"), shortName(r.optString("name"), n))
                    }
                }
            }
            if (best != null || arr.length() < 100) break
        }
        return best
    }

    fun download(ctx: Context, rel: AppRelease, progress: (Float) -> Unit): File {
        val dir = File(ctx.cacheDir, "apk").apply { mkdirs() }
        val out = File(dir, "syed-islam.apk")
        var url = rel.apkUrl
        var c: HttpURLConnection
        var hops = 0
        while (true) {
            c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15000; c.readTimeout = 60000
            val code = c.responseCode
            if (code in 300..399 && hops < 5) { url = c.getHeaderField("Location"); c.disconnect(); hops++; continue }
            if (code != 200) { c.disconnect(); error("Download failed ($code)") }
            break
        }
        val total = c.contentLengthLong.takeIf { it > 0 } ?: rel.size
        try {
            c.inputStream.use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024); var done = 0L
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        o.write(buf, 0, n); done += n
                        if (total > 0) progress(done.toFloat() / total)
                    }
                }
            }
        } finally { c.disconnect() }
        // a line that broke half way must never reach the installer
        if (rel.size > 0 && out.length() != rel.size) { out.delete(); error("The file did not arrive whole") }
        return out
    }

    fun canInstall(ctx: Context): Boolean = ctx.packageManager.canRequestPackageInstalls()

    fun askInstallPermission(ctx: Context) {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun install(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", apk)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

class UpdateState {
    var busy by mutableStateOf(false)
    var msg by mutableStateOf("")
    var newRelease by mutableStateOf<AppRelease?>(null)
    var progress by mutableFloatStateOf(-1f)

    fun check(scope: CoroutineScope, manual: Boolean) {
        if (busy) return
        busy = true; if (manual) msg = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Updater.latest() } }
            busy = false
            r.onSuccess { rel ->
                if (rel != null && rel.build > BuildConfig.VERSION_CODE) newRelease = rel
                else if (manual) msg = "You have the newest version."
            }.onFailure { if (manual) msg = "Could not check right now. Try again later." }
        }
    }

    fun install(ctx: Context, scope: CoroutineScope) {
        val rel = newRelease ?: return
        if (!Updater.canInstall(ctx)) {
            msg = "Allow Islam to install updates, then come back and press the button again."
            Updater.askInstallPermission(ctx); return
        }
        progress = 0f; msg = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Updater.download(ctx, rel) { p -> progress = p } } }
            progress = -1f
            r.onSuccess { Updater.install(ctx, it) }.onFailure { msg = "Download failed. Check the internet and try again." }
        }
    }
}
