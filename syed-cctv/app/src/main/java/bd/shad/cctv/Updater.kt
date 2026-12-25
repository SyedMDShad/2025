package bd.shad.cctv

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
private const val TAG_PREFIX = "cctv-build-"

data class AppRelease(val build: Int, val apkUrl: String, val size: Long, val name: String)

/** "1.1" out of a release title such as "CCTV 1.1 · 25 Dec 2026". */
private fun shortName(title: String, build: Int) = Regex("""\d+\.\d+(\.\d+)?""").find(title)?.value ?: "$build"

/** Finds new CCTV builds on GitHub and installs them from inside the app. Your data stays. */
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

    /** GitHub allows 60 checks an hour per network; when that is used up, read the SYED Store's own release list. */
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
        val out = File(dir, "syed-cctv.apk")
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

    /** An update closes the app, so never while something is downloading or this phone is working as a camera or listening to one. */
    fun busy() = Downloads.busy() || bd.shad.cam.Live.running.value || bd.shad.cam.Watch.listening.value.isNotEmpty()

    fun canInstall(ctx: Context): Boolean = ctx.packageManager.canRequestPackageInstalls()

    fun askInstallPermission(ctx: Context) {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun install(ctx: Context, apk: File) {
        // The package installer session lets Android 12+ update without a tap once this app installed itself before.
        if (!phoneInstallerOnly && runCatching { installSession(ctx, apk) }.isSuccess) return
        phoneInstall(ctx, apk)
    }

    /** Xiaomi, Redmi and POCO phones stop an app's own install, so there the phone's normal installer does it. */
    val phoneInstallerOnly: Boolean by lazy {
        listOf(android.os.Build.MANUFACTURER, android.os.Build.BRAND).any { it.lowercase() in setOf("xiaomi", "redmi", "poco") }
    }

    fun phoneInstall(ctx: Context, apk: File = File(File(ctx.cacheDir, "apk"), "syed-cctv.apk")) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", apk)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun installSession(ctx: Context, apk: File) {
        val pi = ctx.packageManager.packageInstaller
        val params = android.content.pm.PackageInstaller.SessionParams(android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(ctx.packageName)
        if (android.os.Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(android.content.pm.PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("base.apk", 0, apk.length()).use { o -> apk.inputStream().use { it.copyTo(o, 256 * 1024) }; s.fsync(o) }
            val cb = android.app.PendingIntent.getBroadcast(ctx, 77, Intent(ctx, UpdateResult::class.java),
                android.app.PendingIntent.FLAG_MUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
            s.commit(cb.intentSender)
        }
    }

    /** Downloads [rel] and installs it, unless the app came back on screen meanwhile. */
    fun installQuietly(ctx: Context, rel: AppRelease) {
        if (phoneInstallerOnly) return
        val apk = download(ctx, rel) {}
        if (Nav.visible || busy()) return
        installSession(ctx, apk)
    }

    /** Background check: if auto update is on and a newer build exists, download and install it. */
    fun autoRun(ctx: Context) {
        Store.init(ctx); Downloads.init(ctx)
        if (!Store.autoUpdate.value || Nav.visible || busy()) return
        val rel = runCatching { latest() }.getOrNull() ?: return
        if (rel.build <= BuildConfig.VERSION_CODE) return
        if (!canInstall(ctx)) { notifyTap(ctx, null, "Allow CCTV to install updates, then it updates by itself."); return }
        if (phoneInstallerOnly) {
            // Told once for each version; the update itself is one tap in Settings.
            val p = ctx.getSharedPreferences("upd", Context.MODE_PRIVATE)
            if (p.getInt("told", 0) == rel.build) return
            p.edit().putInt("told", rel.build).apply()
            ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.let { notifyTap(ctx, it, "A new version is ready. Open the app, then Settings, Update now.") }
            return
        }
        val apk = runCatching { download(ctx, rel) {} }.getOrNull() ?: return
        if (Nav.visible || busy()) return
        runCatching { installSession(ctx, apk) }
    }

    fun notifyTap(ctx: Context, confirm: Intent?, text: String) {
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        nm.createNotificationChannel(android.app.NotificationChannel("upd", "App updates", android.app.NotificationManager.IMPORTANCE_DEFAULT))
        val target = confirm ?: Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
        val pi = android.app.PendingIntent.getActivity(ctx, 78, target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(77, android.app.Notification.Builder(ctx, "upd").setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("CCTV update").setContentText(text).setAutoCancel(true).setContentIntent(pi).build())
    }

    private fun pi(ctx: Context) = android.app.PendingIntent.getBroadcast(ctx, 79, Intent(ctx, UpdateWatch::class.java),
        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)

    /** Checks every 6 hours while auto update is on. */
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(android.app.AlarmManager::class.java)
        if (Store.autoUpdate.value) am.setInexactRepeating(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP,
            android.os.SystemClock.elapsedRealtime() + 30 * 60_000L, 6 * 3600_000L, pi(ctx))
        else am.cancel(pi(ctx))
    }
}

/** Alarm: background update check. */
class UpdateWatch : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val r = goAsync()
        Thread { try { Updater.autoRun(ctx) } finally { r.finish() } }.start()
    }
}

/** What the package installer says about an update. */
class UpdateResult : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val st = intent.getIntExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, -999)
        if (st == android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = (if (android.os.Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                           else intent.getParcelableExtra(Intent.EXTRA_INTENT)) ?: return
            if (Nav.visible) runCatching { ctx.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { Updater.notifyTap(ctx, confirm, "A new version is ready. Tap to install it.") }
            else Updater.notifyTap(ctx, confirm, "A new version is ready. Tap to install it.")
        } else if (st != android.content.pm.PackageInstaller.STATUS_SUCCESS && Nav.visible) {
            // The phone stopped the app's own install (not you): its normal installer gets the same file.
            val why = intent.getStringExtra(android.content.pm.PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""
            if (!why.contains("rejected", true)) runCatching { Updater.phoneInstall(ctx) }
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
            msg = "Allow CCTV to install updates, then come back and press the button again."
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
