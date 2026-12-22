package bd.shad.bazar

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
private const val TAG_PREFIX = "bazar-build-"
private const val INDEX_URL = "https://raw.githubusercontent.com/SyedMDShad/2025/store-index/index.json"

data class AppRelease(val build: Int, val apkUrl: String, val size: Long)

/** Finds new SYED Bazar builds on GitHub and installs them from inside the app. Your lists and history stay. */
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

    /** SYED Store's copy of the release list (no GitHub limit), then GitHub itself. */
    fun latest(): AppRelease? = runCatching { fromIndex() }.getOrNull() ?: fromApi()

    private fun pick(arr: JSONArray, start: AppRelease?): AppRelease? {
        var best = start
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            if (r.optBoolean("draft") || r.optBoolean("prerelease")) continue
            val tag = r.optString("tag_name")
            if (!tag.startsWith(TAG_PREFIX)) continue
            val n = tag.removePrefix(TAG_PREFIX).toIntOrNull() ?: continue
            val assets = r.optJSONArray("assets") ?: continue
            for (j in 0 until assets.length()) {
                val a = assets.getJSONObject(j)
                if (a.optString("name").endsWith(".apk") && (best == null || n > best.build)) best = AppRelease(n, a.optString("browser_download_url"), a.optLong("size"))
            }
        }
        return best
    }

    private fun fromIndex(): AppRelease? = pick(JSONArray(get(INDEX_URL)), null)

    private fun fromApi(): AppRelease? {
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
                        best = AppRelease(n, a.optString("browser_download_url"), a.optLong("size"))
                    }
                }
            }
            if (best != null || arr.length() < 100) break
        }
        return best
    }

    fun download(ctx: Context, rel: AppRelease, progress: (Float) -> Unit): File {
        val dir = File(ctx.cacheDir, "apk").apply { mkdirs() }
        val out = File(dir, "syed-bazar.apk")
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
                else if (manual) msg = t("আপনার কাছে সবচেয়ে নতুন সংস্করণ আছে।", "You have the newest version.")
            }.onFailure { if (manual) msg = t("এখন দেখা গেল না। পরে আবার চেষ্টা করুন।", "Could not check right now. Try again later.") }
        }
    }

    fun install(ctx: Context, scope: CoroutineScope) {
        val rel = newRelease ?: return
        if (!Updater.canInstall(ctx)) {
            msg = t("আপডেট বসানোর অনুমতি দিন, তারপর ফিরে এসে আবার বোতাম চাপুন।", "Allow SYED Bazar to install updates, then come back and press the button again.")
            Updater.askInstallPermission(ctx); return
        }
        progress = 0f; msg = ""
        scope.launch {
            val r = try { withContext(Dispatchers.IO) { runCatching { Updater.download(ctx, rel) { p -> progress = p } } } } finally { progress = -1f }
            r.onSuccess { Updater.install(ctx, it) }.onFailure { msg = t("নামানো গেল না। ইন্টারনেট দেখে আবার চেষ্টা করুন।", "Download failed. Check the internet and try again.") }
        }
    }
}
