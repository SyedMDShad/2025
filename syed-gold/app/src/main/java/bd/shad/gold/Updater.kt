package bd.shad.gold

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
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val REPO_API = "https://api.github.com/repos/SyedMDShad/2025"
private const val TAG_PREFIX = "gold-build-"

data class AppRelease(val build: Int, val apkUrl: String, val size: Long)

/** Finds new Gold Update builds on GitHub and installs them from inside the app. Your data stays. */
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

    /** Asks only for this app's own releases, so a check costs a few kilobytes. */
    fun latest(): AppRelease? {
        val refs = JSONArray(get("$REPO_API/git/matching-refs/tags/$TAG_PREFIX"))
        val builds = (0 until refs.length()).mapNotNull { refs.getJSONObject(it).optString("ref").substringAfterLast(TAG_PREFIX).toIntOrNull() }.sortedDescending()
        for (n in builds.take(3)) {
            if (n <= BuildConfig.VERSION_CODE) return AppRelease(n, "", 0)
            val r = runCatching { JSONObject(get("$REPO_API/releases/tags/$TAG_PREFIX$n")) }.getOrNull() ?: continue
            if (r.optBoolean("draft") || r.optBoolean("prerelease")) continue
            val a = r.optJSONArray("assets")?.objects()?.firstOrNull { it.optString("name").endsWith(".apk") } ?: continue
            return AppRelease(n, a.optString("browser_download_url"), a.optLong("size"))
        }
        return null
    }

    fun download(ctx: Context, rel: AppRelease, progress: (Float) -> Unit): File {
        val dir = File(ctx.cacheDir, "apk").apply { mkdirs() }
        val out = File(dir, "syed-gold.apk")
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
        // By itself it asks once a day; SYED Store looks for updates too.
        if (busy || (!manual && System.currentTimeMillis() - Prefs.updateAt < 24 * 3600_000L)) return
        busy = true; if (manual) msg = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Updater.latest() } }
            busy = false
            r.onSuccess { rel ->
                Prefs.updateAt = System.currentTimeMillis()
                if (rel != null && rel.build > BuildConfig.VERSION_CODE) newRelease = rel
                else if (manual) msg = "You have the newest version."
            }.onFailure { if (manual) msg = "Could not check right now. Try again later." }
        }
    }

    fun install(ctx: Context, scope: CoroutineScope) {
        val rel = newRelease ?: return
        if (!Updater.canInstall(ctx)) {
            msg = "Allow Gold Update to install updates, then come back and press the button again."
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
