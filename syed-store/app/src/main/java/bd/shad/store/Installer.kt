package bd.shad.store

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

sealed class JobState {
    data object Queued : JobState()
    data class Downloading(val progress: Float) : JobState()
    data object Installing : JobState()
    data object WaitingYou : JobState()
    data class Failed(val msg: String, val conflict: Boolean = false) : JobState()
}

/** Downloads builds and hands them to Android's installer one by one. You confirm each install on the phone's own box. */
object Installer {
    val jobs = mutableStateMapOf<String, JobState>()
    private val queue = mutableStateListOf<StoreApp>()
    var message by mutableStateOf("")
    /** The phone's confirm box, kept in case it could not be shown while the store was in the background. */
    var pendingConfirm by mutableStateOf<Intent?>(null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var worker: Job? = null
    private val waits = HashMap<Int, CompletableDeferred<Pair<Int, String>>>()
    private val quiet = HashSet<Int>()
    /** Sessions where the phone's confirm box was handed out, so an abort there can be a real cancel. */
    private val asked = HashSet<Int>()
    /** Done when the store comes back on screen after the phone's own installer was opened. */
    private var backHere: CompletableDeferred<Unit>? = null
    private var installerOpened = false
    private lateinit var app: Context

    fun init(ctx: Context) { app = ctx.applicationContext }

    /** MIUI / HyperOS phones block the store's own install, so builds are handed to the phone's installer there. */
    private val phoneInstallerOnly: Boolean by lazy {
        listOf(Build.MANUFACTURER, Build.BRAND).any { it.lowercase() in setOf("xiaomi", "redmi", "poco") }
    }

    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    fun askPermission(ctx: Context) {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    val busy: Boolean get() = worker?.isActive == true

    /** Adds apps to the line. SYED Store itself always goes last, because Android closes it while it updates itself. */
    fun enqueue(ctx: Context, items: List<StoreApp>) {
        if (!canInstall(ctx)) {
            message = "Allow SYED Store to install apps, then come back and press the button again."
            askPermission(ctx); return
        }
        message = ""
        items.filter { it.latest != null && jobs[it.app.id].let { j -> j == null || j is JobState.Failed } }.forEach {
            jobs[it.app.id] = JobState.Queued; queue += it
        }
        val ordered = queue.sortedBy { if (it.app.id == SELF_ID) 1 else 0 }
        queue.clear(); queue.addAll(ordered)
        if (worker?.isActive != true) worker = scope.launch { runQueue() }
    }

    fun cancelAll() {
        queue.forEach { jobs.remove(it.app.id) }
        queue.clear()
    }

    private suspend fun runQueue() {
        while (queue.isNotEmpty()) {
            val item = queue.removeAt(0)
            val rel = item.latest ?: continue
            val id = item.app.id
            val r = runCatching {
                jobs[id] = JobState.Downloading(0f)
                val file = withContext(Dispatchers.IO) { download(rel, id) { p -> scope.launch { if (jobs[id] is JobState.Downloading) jobs[id] = JobState.Downloading(p) } } }
                jobs[id] = JobState.Installing
                if (phoneInstallerOnly) {
                    // Xiaomi, Redmi and POCO phones (MIUI / HyperOS) stop the store's own install and report it as a
                    // cancel, so on these phones the build goes straight to the phone's normal installer.
                    jobs[id] = JobState.WaitingYou
                    val ok = systemInstall(file, item.app.pkg, rel.build)
                    file.delete()
                    return@runCatching if (ok) PackageInstaller.STATUS_SUCCESS to VIA_PHONE else -201 to ""
                }
                var (status, msg, wasAsked) = install(file, item.app)
                val realCancel = status == PackageInstaller.STATUS_FAILURE_ABORTED && wasAsked && msg.contains("rejected", true)
                if (!realCancel && status in FALLBACK) {
                    // Some phones (Xiaomi HyperOS China ROM and others) stop the store's own install. Hand the file
                    // to the phone's normal installer instead, so you only tap Install there.
                    Log.w(LOG, "session install ${item.app.id} stopped: $status $msg, opening the phone's installer")
                    val first = "${statusName(status)}, code $status" + (if (msg.isNotBlank()) ": $msg" else "")
                    jobs[id] = JobState.WaitingYou
                    val ok = systemInstall(file, item.app.pkg, rel.build)
                    if (ok) { status = PackageInstaller.STATUS_SUCCESS; msg = VIA_PHONE }
                    else { status = -200; msg = first }
                }
                file.delete()
                status to msg
            }
            val (status, msg) = r.getOrElse { -100 to (it.message ?: "Download failed") }
            Repo.scanInstalled()
            val ver = "1.0.${rel.build}"
            when (status) {
                PackageInstaller.STATUS_SUCCESS -> { jobs.remove(id); History.add(app, HistoryItem(System.currentTimeMillis(), item.app.name, ver, true, if (msg == VIA_PHONE) VIA_PHONE else "Installed")) }
                PackageInstaller.STATUS_FAILURE_ABORTED -> { jobs.remove(id); History.add(app, HistoryItem(System.currentTimeMillis(), item.app.name, ver, false, "You cancelled it" + (if (msg.isNotBlank()) " ($msg)" else ""))) }
                else -> {
                    val conflict = status == PackageInstaller.STATUS_FAILURE_CONFLICT || status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ||
                        msg.contains("signatures", true) || msg.contains("UPDATE_INCOMPATIBLE", true)
                    val text = when {
                        conflict -> "The copy on this phone was made with a different key, so it can't be updated over. Uninstall the old copy first, then install. Its saved data will be lost."
                        status == PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough free space on the phone."
                        status == PackageInstaller.STATUS_FAILURE_BLOCKED -> "The phone blocked this install."
                        status == -100 -> "Download failed. Check the internet and try again."
                        status == -201 -> "The phone's installer was opened, but the app was not installed. If the phone showed a warning or a scan, allow it, then press Retry."
                        status == -200 -> "The phone stopped the store's install ($msg). The phone's own installer was opened instead, but the app was not installed. Press Retry to try again."
                        else -> "Install failed (${statusName(status)}, code $status" + (if (msg.isNotBlank()) ": $msg" else "") + "). Try again."
                    }
                    jobs[id] = JobState.Failed(text, conflict)
                    History.add(app, HistoryItem(System.currentTimeMillis(), item.app.name, ver, false, text))
                    Log.w(LOG, "install ${item.app.id} failed: $status $msg")
                }
            }
        }
        pendingConfirm = null
    }

    private fun download(rel: Release, id: String, progress: (Float) -> Unit): File {
        val dir = File(app.cacheDir, "apk").apply { mkdirs() }
        val out = File(dir, "$id-${rel.build}.apk")
        var url = rel.apkUrl
        var c: HttpURLConnection
        var hops = 0
        while (true) {
            c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15000; c.readTimeout = 60000
            c.setRequestProperty("User-Agent", "SYED-Store-Android")
            val code = c.responseCode
            if (code in 300..399 && hops < 6) { url = URL(URL(url), c.getHeaderField("Location")).toString(); c.disconnect(); hops++; continue }
            if (code != 200) { c.disconnect(); error("Download failed ($code)") }
            break
        }
        val total = c.contentLengthLong.takeIf { it > 0 } ?: rel.size
        var done = 0L
        try {
            c.inputStream.use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024); var last = 0L
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        o.write(buf, 0, n); done += n
                        if (total > 0 && done - last > 128 * 1024) { last = done; progress(done.toFloat() / total) }
                    }
                }
            }
        } finally { c.disconnect() }
        if (rel.size > 0 && done != rel.size) { out.delete(); error("Download was cut short") }
        return out
    }

    /** True when Android lets the store update this app with no box on screen: Android 12 or newer, and the store
     *  is the app's installer (it was installed or updated once through SYED Store). */
    fun canUpdateQuietly(ctx: Context, pkg: String): Boolean {
        if (Build.VERSION.SDK_INT < 31) return false
        return runCatching {
            val s = ctx.packageManager.getInstallSourceInfo(pkg)
            s.installingPackageName == ctx.packageName ||
                (Build.VERSION.SDK_INT >= 34 && s.updateOwnerPackageName == ctx.packageName)
        }.getOrDefault(false)
    }

    /** Background updates with no box on screen. Returns the apps that still need a tap. Store itself goes last. */
    suspend fun updateQuietly(ctx: Context, items: List<StoreApp>): List<StoreApp> {
        init(ctx)
        val left = ArrayList<StoreApp>()
        for (item in items.sortedBy { if (it.app.id == SELF_ID) 1 else 0 }) {
            val rel = item.latest ?: continue
            if (!canUpdateQuietly(ctx, item.app.pkg) || !ctx.packageManager.canRequestPackageInstalls()) { left += item; continue }
            val r = runCatching {
                val file = withContext(Dispatchers.IO) { download(rel, item.app.id) { } }
                val res = install(file, item.app, background = true)
                file.delete(); res
            }.getOrElse { Triple(-100, it.message ?: "", false) }
            if (r.first == PackageInstaller.STATUS_SUCCESS)
                History.add(app, HistoryItem(System.currentTimeMillis(), item.app.name, "1.0.${rel.build}", true, "Updated by itself"))
            else { left += item; Log.i(LOG, "quiet update ${item.app.id}: ${r.first} ${r.second}") }
        }
        return left
    }

    /** Returns the status, the phone's message, and whether the phone's confirm box was handed out. */
    private suspend fun install(file: File, a: CatalogApp, background: Boolean = false): Triple<Int, String, Boolean> {
        val pi = app.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(a.pkg)
        params.setSize(file.length())
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        if (Build.VERSION.SDK_INT >= 34) params.setPackageSource(PackageInstaller.PACKAGE_SOURCE_STORE)
        val sid = withContext(Dispatchers.IO) {
            val sid = pi.createSession(params)
            pi.openSession(sid).use { s ->
                s.openWrite("app.apk", 0, file.length()).use { o -> file.inputStream().use { it.copyTo(o) }; s.fsync(o) }
            }
            sid
        }
        val wait = CompletableDeferred<Pair<Int, String>>()
        waits[sid] = wait
        if (background) quiet += sid
        val intent = Intent(app, InstallReceiver::class.java).setAction("bd.shad.store.INSTALL").putExtra("sid", sid)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        val sender = PendingIntent.getBroadcast(app, sid, intent, flags).intentSender
        withContext(Dispatchers.IO) { pi.openSession(sid).use { it.commit(sender) } }
        val res = wait.await()
        if (quiet.remove(sid) && res.first == PackageInstaller.STATUS_PENDING_USER_ACTION) runCatching { pi.abandonSession(sid) }
        val wasAsked = asked.remove(sid)
        return Triple(res.first, res.second, wasAsked)
    }

    /** Opens the phone's normal installer with the downloaded file and waits until the new build is on the phone,
     *  or until you come back to the store without it. */
    private suspend fun systemInstall(file: File, pkg: String, build: Int): Boolean {
        val i = runCatching {
            val uri = FileProvider.getUriForFile(app, app.packageName + ".files", file)
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }.getOrElse { Log.w(LOG, "no file link for installer", it); return false }
        var back = CompletableDeferred<Unit>()
        backHere = back
        pendingConfirm = i
        installerOpened = runCatching { app.startActivity(i) }.onFailure { Log.w(LOG, "phone installer not opened now", it) }.isSuccess
        val end = System.currentTimeMillis() + 20 * 60_000L
        try {
            while (System.currentTimeMillis() < end) {
                if (installedCode(pkg) >= build) return true
                if (back.isCompleted) {
                    // Back in the store. If the installer was never shown (store was in the background), keep waiting
                    // for a tap on Confirm; otherwise give the phone a moment to finish, then decide.
                    if (!installerOpened) { back = CompletableDeferred(); backHere = back }
                    else { delay(3000); return installedCode(pkg) >= build }
                }
                delay(1000)
            }
            return installedCode(pkg) >= build
        } finally { backHere = null; if (pendingConfirm === i) pendingConfirm = null }
    }

    private fun installedCode(pkg: String): Long = runCatching {
        app.packageManager.getPackageInfo(pkg, 0).longVersionCode
    }.getOrDefault(-1L)

    /** Called when the store's screen comes back. */
    fun onResumed() { backHere?.complete(Unit) }

    fun onResult(ctx: Context, intent: Intent) {
        val sid = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, intent.getIntExtra("sid", -1))
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION && sid in quiet) {
            // Android wants a tap for this one; the update notification will ask for it instead.
            waits.remove(sid)?.complete(status to msg); return
        }
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else intent.getParcelableExtra(Intent.EXTRA_INTENT)) ?: return
            confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            asked += sid
            pendingConfirm = confirm
            jobs.entries.firstOrNull { it.value is JobState.Installing }?.let { jobs[it.key] = JobState.WaitingYou }
            runCatching { ctx.startActivity(confirm) }.onFailure { Log.w(LOG, "confirm box not shown now", it) }
            return
        }
        waits.remove(sid)?.complete(status to msg) ?: Log.i(LOG, "late result for session $sid: $status")
    }

    /** Shows the phone's confirm box again, for when it was closed or never came up. */
    fun showConfirm(ctx: Context) { pendingConfirm?.let { runCatching { ctx.startActivity(it) }.onSuccess { if (backHere != null) installerOpened = true } } }

    fun open(ctx: Context, pkg: String) {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (i != null) ctx.startActivity(i) else message = "This app has no screen to open."
    }

    fun uninstall(ctx: Context, pkg: String) {
        Repo.apps.filter { it.app.pkg == pkg }.forEach { a -> if (jobs[a.app.id] is JobState.Failed) jobs.remove(a.app.id) }
        @Suppress("DEPRECATION")
        ctx.startActivity(Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun clearDownloads(ctx: Context): Long {
        val dir = File(ctx.cacheDir, "apk")
        val size = dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
        if (!busy) dir.listFiles()?.forEach { it.delete() }
        return size
    }
}

/** Session results that mean the phone stopped the store's own install; the phone's normal installer is tried next. */
private val FALLBACK = setOf(PackageInstaller.STATUS_FAILURE_ABORTED, PackageInstaller.STATUS_FAILURE_BLOCKED, PackageInstaller.STATUS_FAILURE)
private const val VIA_PHONE = "Installed with the phone's installer"

private fun statusName(s: Int) = when (s) {
    PackageInstaller.STATUS_FAILURE -> "FAILURE"
    PackageInstaller.STATUS_FAILURE_ABORTED -> "ABORTED"
    PackageInstaller.STATUS_FAILURE_BLOCKED -> "BLOCKED"
    PackageInstaller.STATUS_FAILURE_CONFLICT -> "CONFLICT"
    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "INCOMPATIBLE"
    PackageInstaller.STATUS_FAILURE_INVALID -> "INVALID"
    PackageInstaller.STATUS_FAILURE_STORAGE -> "STORAGE"
    PackageInstaller.STATUS_PENDING_USER_ACTION -> "PENDING_USER_ACTION"
    else -> "STATUS"
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Installer.onResult(context, intent)
}
