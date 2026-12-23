package bd.shad.store

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

sealed class JobState {
    data object Queued : JobState()
    data class Downloading(val done: Long, val total: Long, val perSecond: Long) : JobState() {
        val part: Float get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    }
    data object Checking : JobState()
    data object Installing : JobState()
    data object WaitingYou : JobState()
    data class Failed(val msg: String, val conflict: Boolean = false) : JobState()
}

/** Downloads builds, checks them and hands them to Android's installer, one app at a time. */
object Installer {
    val jobs = mutableStateMapOf<String, JobState>()
    private val queue = mutableStateListOf<StoreApp>()
    var message by mutableStateOf("")
    /** The phone's confirm box, kept in case it could not be shown while the store was in the background. */
    var pendingConfirm by mutableStateOf<Intent?>(null)
    /** Apps with a download that stopped half way: app id to the bytes that are already here. */
    val halfway = mutableStateMapOf<String, Long>()

    /** Goes up each time the store's screen comes back, for what may have been changed in the phone's settings. */
    var seen by mutableIntStateOf(0); private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var worker: Job? = null
    /** One install at a time in the whole app: the list you started, the quiet updates and the background check share it. */
    private val turn = Mutex()
    private val stop: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val waits = ConcurrentHashMap<Int, CompletableDeferred<Pair<Int, String>>>()
    private val quiet: MutableSet<Int> = ConcurrentHashMap.newKeySet()
    /** Sessions where the phone's confirm box was handed out, so an abort there can be a real cancel. */
    private val asked: MutableSet<Int> = ConcurrentHashMap.newKeySet()
    /** The session that waits for an answer, by app. */
    private val sessions = ConcurrentHashMap<String, Int>()
    /** Done when the store comes back on screen after the phone's own installer was opened. */
    private var backHere: CompletableDeferred<Unit>? = null
    private var installerOpened = false
    /** Waiting for the "install apps" permission. */
    private var afterPermission: List<StoreApp> = emptyList()
    private var ready = false
    private lateinit var app: Context

    fun init(ctx: Context) {
        app = ctx.applicationContext
        if (ready) return
        ready = true
        // Sessions left over from a store that was closed in the middle hold space and can never finish.
        runCatching { app.packageManager.packageInstaller.let { pi -> pi.mySessions.forEach { s -> runCatching { pi.abandonSession(s.sessionId) } } } }
        val was = Prefs.lastBuild
        if (was in 1 until BuildConfig.VERSION_CODE)
            History.add(app, HistoryItem(System.currentTimeMillis(), "SYED Store", BuildConfig.VERSION_NAME, true, "Updated"))
        if (was != BuildConfig.VERSION_CODE) Prefs.lastBuild = BuildConfig.VERSION_CODE
    }

    /** MIUI / HyperOS phones block the store's own install, so builds are handed to the phone's installer there. */
    private val phoneInstallerOnly: Boolean by lazy {
        listOf(Build.MANUFACTURER, Build.BRAND).any { it.lowercase() in setOf("xiaomi", "redmi", "poco") }
    }

    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    fun askPermission(ctx: Context) {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    val busy: Boolean get() = worker?.isActive == true || turn.isLocked

    /** Adds apps to the line. SYED Store itself always goes last, because Android closes it while it updates itself. */
    fun enqueue(ctx: Context, items: List<StoreApp>) {
        if (!canInstall(ctx)) {
            message = "Allow SYED Store to install apps and come back. It goes on by itself."
            afterPermission = items
            runCatching { askPermission(ctx) }; return
        }
        message = ""
        items.filter { it.latest != null && jobs[it.app.id].let { j -> j == null || j is JobState.Failed } }.forEach {
            stop -= it.app.id
            jobs[it.app.id] = JobState.Queued; queue += it
        }
        val ordered = queue.sortedBy { if (it.app.id == SELF_ID) 1 else 0 }
        queue.clear(); queue.addAll(ordered)
        if (worker?.isActive != true) worker = scope.launch { while (queue.isNotEmpty()) one(queue.removeAt(0)) }
    }

    /** Stops one app: takes it out of the line, ends its download (what is here stays) or gives up the wait for your tap. */
    fun cancel(id: String) {
        if (queue.removeAll { it.app.id == id }) { jobs.remove(id); return }
        when (jobs[id]) {
            null, is JobState.Installing -> return   // Android is writing the app now; that is left to finish
            is JobState.Failed -> { jobs.remove(id); return }
            else -> stop += id
        }
        sessions[id]?.let { sid ->
            waits.remove(sid)?.complete(CANCELLED to "")
            runCatching { app.packageManager.packageInstaller.abandonSession(sid) }
        }
    }

    /** "Stop after this one": the app being worked on is finished, the line behind it is dropped. */
    fun cancelAll() { queue.forEach { jobs.remove(it.app.id) }; queue.clear() }

    private suspend fun one(item: StoreApp) {
        val rel = item.latest ?: return
        val id = item.app.id
        turn.withLock {
            // The background check may have done it while this one waited for its turn.
            if (installedCode(item.app.pkg) >= rel.build || id in stop) { stop -= id; jobs.remove(id); Repo.scanInstalled(); return }
            val (status, msg) = try { work(item, rel) } catch (e: CancellationException) { throw e }
                catch (e: DownloadError) { (if (e.fault == Fault.CANCEL) CANCELLED else NO_FILE) to (e.message ?: "") }
                catch (e: Exception) { Log.w(LOG, "install $id", e); PackageInstaller.STATUS_FAILURE to (e.message ?: "") }
            stop -= id; sessions -= id
            pendingConfirm = null
            Repo.scanInstalled(); countHalf()
            fun note(ok: Boolean, text: String) = History.add(app, HistoryItem(System.currentTimeMillis(), item.app.name, rel.version, ok, text))
            when (status) {
                PackageInstaller.STATUS_SUCCESS -> { jobs.remove(id); file(id, rel).delete(); note(true, if (msg == VIA_PHONE) VIA_PHONE else "Installed") }
                CANCELLED -> jobs.remove(id)
                PackageInstaller.STATUS_FAILURE_ABORTED -> { jobs.remove(id); note(false, "You cancelled it" + (if (msg.isNotBlank()) " ($msg)" else "")) }
                else -> {
                    val conflict = status == OTHER_KEY || status == PackageInstaller.STATUS_FAILURE_CONFLICT || msg.contains("signatures", true) || msg.contains("UPDATE_INCOMPATIBLE", true)
                    val text = when {
                        status == NO_FILE || status == BAD_FILE || status == OTHER_KEY -> msg
                        conflict -> "The copy on this phone was made with a different key, so it can't be updated over. Uninstall it first, then install this one. Its saved data will be lost."
                        status == PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough free space on the phone."
                        status == PackageInstaller.STATUS_FAILURE_BLOCKED -> "The phone blocked this install."
                        status == NOT_DONE -> "The phone's installer was opened, but the app was not installed. If the phone showed a warning or a scan, allow it, then press Retry."
                        status == STOPPED -> "The phone stopped the Store's install ($msg). The phone's own installer was opened instead, but the app was not installed. Press Retry."
                        else -> "The install did not work (${statusName(status)}, code $status" + (if (msg.isNotBlank()) ": $msg" else "") + "). Press Retry."
                    }
                    // A file that Android calls broken is not worth keeping for the next try.
                    if (status == BAD_FILE || status == PackageInstaller.STATUS_FAILURE_INVALID) file(id, rel).delete()
                    jobs[id] = JobState.Failed(text, conflict)
                    note(false, text)
                    Log.w(LOG, "install $id failed: $status $msg")
                }
            }
        }
    }

    /** Download, check, install. Returns a status of Android's installer or one of our own. */
    private suspend fun work(item: StoreApp, rel: Release): Pair<Int, String> {
        val id = item.app.id
        val file = download(id, rel)
        jobs[id] = JobState.Checking
        when (val v = withContext(Dispatchers.IO) { ApkCheck.check(app, file, item.app.pkg, rel.build) }) {
            is Verdict.Bad -> return BAD_FILE to v.msg
            is Verdict.OtherKey -> return OTHER_KEY to v.msg
            Verdict.Ok -> {}
        }
        if (id in stop) return CANCELLED to ""
        if (phoneInstallerOnly) {
            // Xiaomi, Redmi and POCO phones (MIUI / HyperOS) stop the store's own install and report it as a
            // cancel, so on these phones the build goes straight to the phone's normal installer.
            jobs[id] = JobState.WaitingYou
            return if (systemInstall(id, file, item.app.pkg, rel.build)) PackageInstaller.STATUS_SUCCESS to VIA_PHONE
                else (if (id in stop) CANCELLED else NOT_DONE) to ""
        }
        jobs[id] = JobState.Installing
        val (status, msg, wasAsked) = install(file, item.app)
        val realCancel = status == PackageInstaller.STATUS_FAILURE_ABORTED && wasAsked && msg.contains("rejected", true)
        if (realCancel || status !in FALLBACK) return status to msg
        // Some phones (Xiaomi HyperOS China ROM and others) stop the store's own install. Hand the file
        // to the phone's normal installer instead, so you only tap Install there.
        Log.w(LOG, "session install $id stopped: $status $msg, opening the phone's installer")
        jobs[id] = JobState.WaitingYou
        if (systemInstall(id, file, item.app.pkg, rel.build)) return PackageInstaller.STATUS_SUCCESS to VIA_PHONE
        if (id in stop) return CANCELLED to ""
        return STOPPED to "${statusName(status)}, code $status" + (if (msg.isNotBlank()) ": $msg" else "")
    }

    private fun folder() = File(app.cacheDir, "apk").apply { mkdirs() }
    private fun file(id: String, rel: Release) = File(folder(), "$id-${rel.build}.apk")

    private suspend fun download(id: String, rel: Release): File = withContext(Dispatchers.IO) {
        jobs[id] = JobState.Downloading(0, rel.size, 0)
        val me = this
        var t0 = SystemClock.elapsedRealtime(); var d0 = -1L; var rate = 0L
        Download.fetch(Source(rel.apkUrl, rel.size, rel.exact && rel.size > 0, rel.sha256), file(id, rel), { id in stop || !me.isActive }) { done, total ->
            val now = SystemClock.elapsedRealtime()
            if (d0 < 0 || done < d0) { d0 = done; t0 = now }
            else if (now - t0 >= 900) { val r = (done - d0) * 1000 / (now - t0); rate = if (rate == 0L) r else (rate + r) / 2; d0 = done; t0 = now }
            jobs[id] = JobState.Downloading(done, total, rate)
        }
    }

    /** Throws away files that no app needs any more and counts the downloads that can go on. */
    fun tidy() { scope.launch { if (!turn.isLocked) withContext(Dispatchers.IO) { runCatching {
        val want = Repo.apps.mapNotNull { a -> a.latest?.takeIf { it.build > installedCode(a.app.pkg) }?.let { file(a.app.id, it).name } }.toSet()
        if (Repo.apps.any { it.latest != null }) folder().listFiles()?.forEach { if (it.name.removeSuffix(".part") !in want) it.delete() }
    } }; countHalf() } }

    private fun countHalf() {
        val now = Repo.apps.mapNotNull { a -> a.latest?.let { r -> Download.part(file(a.app.id, r)).length().takeIf { it > 0 }?.let { a.app.id to it } } }.toMap()
        halfway.keys.filter { it !in now }.forEach { halfway.remove(it) }; halfway.putAll(now)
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

    /** Quiet updates while the store is open. They go on when you leave its screen. */
    fun quietNow() {
        if (!Prefs.autoUpdate || busy) return
        // SYED Store itself waits for the background check, so it does not close while you use it.
        val ups = Repo.updates().filter { it.app.id != SELF_ID && jobs[it.app.id] == null }
        if (ups.any { quietly(it) }) scope.launch { updateQuietly(app, ups); Repo.scanInstalled() }
    }

    private fun quietly(a: StoreApp) = a.latest != null && canUpdateQuietly(app, a.app.pkg) && app.packageManager.canRequestPackageInstalls() &&
        Prefs.needsTap(a.app.id) != a.latest.build && !phoneInstallerOnly

    /** Background updates with no box on screen. Returns the apps that still need a tap. Store itself goes last. */
    suspend fun updateQuietly(ctx: Context, items: List<StoreApp>): List<StoreApp> {
        init(ctx)
        val left = ArrayList<StoreApp>()
        for (item in items.sortedBy { if (it.app.id == SELF_ID) 1 else 0 }) {
            val rel = item.latest ?: continue
            val id = item.app.id
            if (!quietly(item)) { left += item; continue }
            turn.withLock {
                if (installedCode(item.app.pkg) >= rel.build) return@withLock
                stop -= id
                try {
                    val file = download(id, rel)
                    jobs[id] = JobState.Checking
                    if (withContext(Dispatchers.IO) { ApkCheck.check(app, file, item.app.pkg, rel.build) } != Verdict.Ok) { file.delete(); left += item; return@withLock }
                    jobs[id] = JobState.Installing
                    val r = install(file, item.app, background = true)
                    if (r.first == PackageInstaller.STATUS_SUCCESS) {
                        file.delete()
                        History.add(app, HistoryItem(System.currentTimeMillis(), item.app.name, rel.version, true, "Updated by itself"))
                    } else {
                        left += item
                        // The file stays, so your tap installs it with no second download.
                        Prefs.setNeedsTap(id, rel.build)
                        Log.i(LOG, "quiet update $id: ${r.first} ${r.second}")
                    }
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { left += item; Log.i(LOG, "quiet update $id: ${e.message}") }
                finally { stop -= id; jobs.remove(id) }
            }
        }
        countHalf()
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
        val sid = withContext(Dispatchers.IO) { pi.createSession(params) }
        val wait = CompletableDeferred<Pair<Int, String>>()
        try {
            withContext(Dispatchers.IO) {
                pi.openSession(sid).use { s ->
                    s.openWrite("app.apk", 0, file.length()).use { o -> file.inputStream().use { it.copyTo(o) }; s.fsync(o) }
                }
            }
            waits[sid] = wait
            sessions[a.id] = sid
            if (background) quiet += sid
            val intent = Intent(app, InstallReceiver::class.java).setAction("bd.shad.store.INSTALL").putExtra("sid", sid)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val sender = PendingIntent.getBroadcast(app, sid, intent, flags).intentSender
            withContext(Dispatchers.IO) { pi.openSession(sid).use { it.commit(sender) } }
        } catch (e: Exception) {
            waits.remove(sid); quiet -= sid; sessions -= a.id
            runCatching { pi.abandonSession(sid) }
            throw e
        }
        val res = wait.await()
        if (quiet.remove(sid) && res.first == PackageInstaller.STATUS_PENDING_USER_ACTION) runCatching { pi.abandonSession(sid) }
        val wasAsked = asked.remove(sid)
        return Triple(res.first, res.second, wasAsked)
    }

    /** Opens the phone's normal installer with the downloaded file and waits until the new build is on the phone,
     *  or until you come back to the store without it. */
    private suspend fun systemInstall(id: String, file: File, pkg: String, build: Int): Boolean {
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
                if (id in stop) return false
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
    fun onResumed() {
        seen++
        backHere?.complete(Unit)
        val items = afterPermission
        if (items.isNotEmpty() && canInstall(app)) { afterPermission = emptyList(); enqueue(app, items) }
    }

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
        if (i != null) runCatching { ctx.startActivity(i) } else message = "This app has no screen to open."
    }

    fun uninstall(ctx: Context, pkg: String) {
        Repo.apps.filter { it.app.pkg == pkg }.forEach { a -> if (jobs[a.app.id] is JobState.Failed) jobs.remove(a.app.id) }
        @Suppress("DEPRECATION")
        ctx.startActivity(Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun clearDownloads(ctx: Context): Long {
        val dir = File(ctx.cacheDir, "apk")
        if (busy) return 0
        val size = dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
        dir.listFiles()?.forEach { it.delete() }
        halfway.clear()
        return size
    }
}

/** Session results that mean the phone stopped the store's own install; the phone's normal installer is tried next. */
private val FALLBACK = setOf(PackageInstaller.STATUS_FAILURE_ABORTED, PackageInstaller.STATUS_FAILURE_BLOCKED, PackageInstaller.STATUS_FAILURE)
/** Our own results, beside those of Android's installer. */
private const val CANCELLED = -300
private const val NO_FILE = -100
private const val BAD_FILE = -101
private const val OTHER_KEY = -102
private const val STOPPED = -200
private const val NOT_DONE = -201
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
