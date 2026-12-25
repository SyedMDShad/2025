package com.shad.photosearch

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * The app updates itself. It reads the small list of all versions on GitHub, takes the file from there, checks it twice
 * (its fingerprint and who signed it) and puts it over the old version. All data stays.
 */
object Fresh {
    const val LIST = "https://raw.githubusercontent.com/SyedMDShad/2025/store-index/index.json"; private const val TAG = "photosearch-v1.0."; private const val HOME = "https://github.com/SyedMDShad/2025/releases/download/"
    class New(val build: Long, val name: String, val news: String, val url: String, val size: Long, val sum: String)
    fun mine(c: Context) = c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode
    /** the newest version of this app in the list, or null */
    fun pick(json: String): New? { val a = JSONArray(json); var best: New? = null; for (i in 0 until a.length()) { val r = a.getJSONObject(i); val t = r.optString("tag_name"); if (!t.startsWith(TAG) || r.optBoolean("draft") || r.optBoolean("prerelease")) continue; val n = t.removePrefix(TAG).toLongOrNull() ?: continue; if (best != null && best.build >= n) continue; val l = r.optJSONArray("assets") ?: continue
        for (k in 0 until l.length()) { val f = l.getJSONObject(k); val u = f.optString("browser_download_url"); if (u.startsWith(HOME) && u.endsWith(".apk")) best = New(n, Regex("\\d+(\\.\\d+)+").find(r.optString("name"))?.value ?: "1.0.$n", r.optString("body").trim(), u, f.optLong("size"), f.optString("digest").removePrefix("sha256:")) } }; return best }
    private fun open(u: String): HttpURLConnection { var at = u; for (hop in 0..5) { val c = URL(at).openConnection() as HttpURLConnection; c.connectTimeout = 15_000; c.readTimeout = 40_000; c.instanceFollowRedirects = false; c.useCaches = false; val k = c.responseCode; if (k in 300..399) { at = c.getHeaderField("Location") ?: error("no address"); c.disconnect(); if (!at.startsWith("https://")) error("not safe"); continue }; if (k != 200) { c.disconnect(); error("answer $k") }; return c }; error("too many turns") }
    fun look(): New? { val c = open(LIST + "?t=" + System.currentTimeMillis() / 60_000); return try { pick(c.inputStream.bufferedReader().use { it.readText() }) } finally { c.disconnect() } }
    /** when the app opens, at most twice a day */
    fun quietly(a: Host) { if (!Opt.bool("fresh", true) || System.currentTimeMillis() - Api.sp.getLong("fresh_at", 0) < 12 * 3_600_000L) return
        bg { try { val n = look(); Api.sp.edit().putLong("fresh_at", System.currentTimeMillis()).apply(); if (n != null && n.build > mine(a) && Api.sp.getLong("fresh_no", 0) != n.build) ui { if (!a.isDestroyed && !a.isFinishing) offer(a, n) } } catch (_: Throwable) { } } }
    /** asked for in Settings */
    fun ask(a: Host) { val s = Sheet(a, "Looking for a new version…"); s.box.addView(ProgressBar(a), LinearLayout.LayoutParams(Ui.dp(a, 34), Ui.dp(a, 34))); s.show(); bg { val r = try { look() to "" } catch (e: Throwable) { android.util.Log.w("SyedGallery", "fresh", e); null to "GitHub could not be reached. Check the internet and try again." }; ui { s.close(); if (a.isDestroyed) return@ui; val n = r.first; if (n != null && n.build > mine(a)) offer(a, n) else Sheet(a, if (r.second.isEmpty()) "Nothing to update" else "No answer", r.second.ifEmpty { "This phone has Gallery ${a.packageManager.getPackageInfo(a.packageName, 0).versionName}, and that is the newest one. When a new one comes out, it is offered here." }).apply { buttons("OK", no = "Close") { true } }.show() } } }
    fun offer(a: Host, n: New) { Sheet(a, "Gallery ${n.name} is ready", "${Tools.size(n.size)}. All your data stays.").apply { if (n.news.isNotEmpty()) box.addView(Ui.label(a, n.news, 14f, Ui.text).apply { setLineSpacing(0f, 1.25f); setPadding(0, 0, 0, Ui.dp(a, 10)) }); buttons("Update", no = "Later") { go(a, n); true }; d.setOnDismissListener { Api.sp.edit().putLong("fresh_no", n.build).apply() } }.show() }
    private fun go(a: Host, n: New) { if (!a.packageManager.canRequestPackageInstalls()) { Sheet(a, "Allow it once", "Turn on \"Allow from this source\" for Gallery on the next page and come back. Then the update goes on.").apply { buttons("Open settings") { waiting = n; try { a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.packageName))) } catch (_: Exception) { a.toast("Open the settings of Gallery and allow installing apps") }; true } }.show(); return }; fetch(a, n) }
    private var waiting: New? = null
    /** back from the settings page */
    fun back(a: Host) { val n = waiting ?: return; if (a.packageManager.canRequestPackageInstalls()) { waiting = null; fetch(a, n) } }
    private var busy = false
    private fun fetch(a: Host, n: New) { if (busy) return; busy = true; val app = a.applicationContext; var off = false; val s = Sheet(a, "Updating to ${n.name}", "Keep the app open."); val bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000; progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent) }; val t = Ui.label(a, "", 13f, Ui.muted).apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 10)) }
        s.box.addView(bar, LinearLayout.LayoutParams(-1, Ui.dp(a, 10))); s.box.addView(t); s.box.addView(Ui.button(a, "Stop", false) { off = true; s.close() }); s.d.setCancelable(false); s.show()
        bg { val f = File(app.cacheDir, "update.apk"); val why = try { val c = open(n.url); val sum = MessageDigest.getInstance("SHA-256"); var got = 0L; val all = c.contentLengthLong.takeIf { it > 0 } ?: n.size; var told = 0L
                c.inputStream.use { i -> f.outputStream().use { o -> val b = ByteArray(128 * 1024); while (!off) { val k = i.read(b); if (k < 0) break; o.write(b, 0, k); sum.update(b, 0, k); got += k; if (got - told > 400_000) { told = got; val g = got; ui { bar.progress = (g * 1000 / maxOf(1, all)).toInt(); t.text = "${Tools.size(g)} of ${Tools.size(all)}" } } } } }; c.disconnect()
                if (off) "" else if (n.sum.length == 64 && sum.digest().joinToString("") { "%02x".format(it) } != n.sum) "The file did not arrive whole. Try again." else if (!same(app, f, n.build)) "This file is not from the maker of Gallery, so it was not used." else null } catch (e: Throwable) { android.util.Log.w("SyedGallery", "fetch", e); "The download stopped. Check the internet and try again." }
            if (why == null) { ui { bar.progress = 1000; t.text = "Putting it in. The app closes, open it again after a moment." }; Thread.sleep(700); try { if (xiaomi) { byPhone(app, f); ui { s.close() } } else put(app, f) } catch (e: Throwable) { android.util.Log.e("SyedGallery", "put", e); ui { s.close(); app.let { android.widget.Toast.makeText(it, "The phone did not take the update", android.widget.Toast.LENGTH_LONG).show() } } } } else { f.delete(); ui { s.close(); if (why.isNotEmpty() && !a.isDestroyed) Sheet(a, "No update", why).apply { buttons("Try again", no = "Close") { fetch(a, n); true } }.show() } }
            busy = false } }
    private fun same(c: Context, f: File, build: Long): Boolean { val m = c.packageManager; val x = m.getPackageArchiveInfo(f.path, PackageManager.GET_SIGNING_CERTIFICATES) ?: return false; if (x.packageName != c.packageName || x.longVersionCode != build) return false; fun keys(i: android.content.pm.PackageInfo): Set<String> { return i.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet() ?: emptySet() }; val k = keys(x); return k.isNotEmpty() && k == keys(m.getPackageInfo(c.packageName, PackageManager.GET_SIGNING_CERTIFICATES)) }
    /** Xiaomi, Redmi and POCO phones stop an app's own install, so there the phone's normal installer does it */
    val xiaomi: Boolean by lazy { listOf(Build.MANUFACTURER, Build.BRAND).any { it.lowercase() in setOf("xiaomi", "redmi", "poco") } }
    fun byPhone(c: Context, f: File = File(c.cacheDir, "update.apk")) { c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(androidx.core.content.FileProvider.getUriForFile(c, c.packageName + ".files", f), "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)) }
    /** an app may put its own update in without another question */
    private fun put(c: Context, f: File) { val i = c.packageManager.packageInstaller; val p = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(c.packageName); setSize(f.length()); setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED) }
        val id = i.createSession(p); i.openSession(id).use { s -> s.openWrite("gallery", 0, f.length()).use { o -> f.inputStream().use { it.copyTo(o, 256 * 1024) }; s.fsync(o) }
            s.commit(PendingIntent.getBroadcast(c, id, Intent(c, FreshEnd::class.java), PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0).intentSender) } }
}

/** what the phone says about the installation */
class FreshEnd : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
        PackageInstaller.STATUS_PENDING_USER_ACTION -> { @Suppress("DEPRECATION") val x = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT); if (x != null) try { c.startActivity(x.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { } }
        PackageInstaller.STATUS_SUCCESS -> {}
        else -> if (i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)?.contains("rejected", true) == true || try { Fresh.byPhone(c); false } catch (_: Exception) { true }) android.widget.Toast.makeText(c, "The update did not go in: " + (i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "the phone said no"), android.widget.Toast.LENGTH_LONG).show() } }
}
