package bd.shad.build

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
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

data class AppRelease(val build: Int, val apkUrl: String, val size: Long, val name: String = "")

/** Finds a newer Home Build and installs it from inside the app. The records stay, because it is the same app with the same key. */
object Updater {
    private const val TAG = "build-build-"
    private const val API = "https://api.github.com/repos/SyedMDShad/2025/releases?per_page=100&page="
    private const val LIST = "https://raw.githubusercontent.com/SyedMDShad/2025/store-index/index.json"
    var visible = false

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 30000; c.setRequestProperty("Accept", "application/vnd.github+json")
        try { if (c.responseCode != 200) error("Server answered ${c.responseCode}"); return c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }
    private fun best(arr: JSONArray): AppRelease? {
        var best: AppRelease? = null
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i); val tag = r.optString("tag_name")
            if (r.optBoolean("draft") || r.optBoolean("prerelease") || !tag.startsWith(TAG)) continue
            val n = tag.removePrefix(TAG).toIntOrNull() ?: continue; val files = r.optJSONArray("assets") ?: continue
            for (j in 0 until files.length()) { val a = files.getJSONObject(j); if (a.optString("name").endsWith(".apk") && (best == null || n > best.build)) best = AppRelease(n, a.optString("browser_download_url"), a.optLong("size"),
                Regex("(?<![\\d.])\\d+(\\.\\d+)+").find(r.optString("name"))?.value ?: "1.0.$n") }
        }
        return best
    }
    /** First the Store's own list, one small file. When that cannot be read, GitHub itself (60 looks an hour per network). */
    fun latest(byHand: Boolean): AppRelease? {
        val a = runCatching { best(JSONArray(get(LIST))) }
        if (a.isSuccess && (!byHand || (a.getOrNull()?.build ?: 0) > BuildConfig.VERSION_CODE)) return a.getOrNull()
        val b = runCatching { var r: AppRelease? = null; for (p in 1..3) { val arr = JSONArray(get(API + p)); r = best(arr); if (r != null || arr.length() < 100) break }; r }
        if (a.isFailure && b.isFailure) throw b.exceptionOrNull()!!
        return listOfNotNull(a.getOrNull(), b.getOrNull()).maxByOrNull { it.build }
    }
    private fun file(ctx: Context) = File(File(ctx.cacheDir, "apk").apply { mkdirs() }, "build.apk")
    fun download(ctx: Context, rel: AppRelease, progress: (Float) -> Unit): File {
        val out = file(ctx); var url = rel.apkUrl; var c: HttpURLConnection; var hops = 0
        while (true) {
            c = URL(url).openConnection() as HttpURLConnection; c.instanceFollowRedirects = false; c.connectTimeout = 15000; c.readTimeout = 60000
            val code = c.responseCode
            if (code in 300..399 && hops < 5) { url = c.getHeaderField("Location"); c.disconnect(); hops++; continue }
            if (code != 200) { c.disconnect(); error("Download failed ($code)") }
            break
        }
        val total = c.contentLengthLong.takeIf { it > 0 } ?: rel.size
        try { c.inputStream.use { i -> out.outputStream().use { o -> val b = ByteArray(65536); var done = 0L; while (true) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); done += n; if (total > 0) progress(done.toFloat() / total) } } } } finally { c.disconnect() }
        // a line that broke half way must never reach the installer
        if (rel.size > 0 && out.length() != rel.size) { out.delete(); error("The file did not arrive whole") }
        return out
    }
    fun allowed(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()
    fun askLeave(ctx: Context) = ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    /** Xiaomi, Redmi and POCO phones stop an app's own install, so there the phone's normal installer does it. */
    private val phoneOnly by lazy { listOf(Build.MANUFACTURER, Build.BRAND).any { it.lowercase() in setOf("xiaomi", "redmi", "poco") } }
    fun install(ctx: Context, apk: File) { if (!phoneOnly && runCatching { session(ctx, apk) }.isSuccess) return; byPhone(ctx, apk) }
    fun byPhone(ctx: Context, apk: File = file(ctx)) = ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(FileProvider.getUriForFile(ctx, ctx.packageName + ".files", apk), "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    private fun session(ctx: Context, apk: File) {
        val pi = ctx.packageManager.packageInstaller
        val p = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(ctx.packageName); if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED) }
        pi.openSession(pi.createSession(p)).use { s ->
            s.openWrite("base.apk", 0, apk.length()).use { o -> apk.inputStream().use { it.copyTo(o, 262144) }; s.fsync(o) }
            s.commit(PendingIntent.getBroadcast(ctx, 77, Intent(ctx, UpdateResult::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT).intentSender)
        }
    }
}

/** What the phone's installer says about an update. */
class UpdateResult : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val st = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION") val ask = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else intent.getParcelableExtra(Intent.EXTRA_INTENT)) ?: return
            runCatching { ctx.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        } else if (st != PackageInstaller.STATUS_SUCCESS && Updater.visible) {
            // the phone stopped the app's own install, not the person: its normal installer gets the same file
            if (!intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty().contains("rejected", true)) runCatching { Updater.byPhone(ctx) }
        }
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
            val r = withContext(Dispatchers.IO) { runCatching { Updater.latest(manual) } }
            busy = false
            r.onSuccess { rel ->
                if (rel != null && rel.build > BuildConfig.VERSION_CODE) newRelease = rel
                else if (manual) msg = "You have the newest version."
            }.onFailure { if (manual) msg = "Could not check right now. Try again later." }
        }
    }

    fun install(ctx: Context, scope: CoroutineScope) {
        val rel = newRelease ?: return
        if (!Updater.allowed(ctx)) {
            msg = "Allow Home Build to install updates, then come back and press the button again."
            Updater.askLeave(ctx); return
        }
        progress = 0f; msg = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Updater.download(ctx, rel) { p -> progress = p } } }
            progress = -1f
            r.onSuccess { apk -> Updater.visible = true; withContext(Dispatchers.IO) { Updater.install(ctx, apk) } }
                .onFailure { msg = "Download failed. Check the internet and try again." }
        }
    }
}
