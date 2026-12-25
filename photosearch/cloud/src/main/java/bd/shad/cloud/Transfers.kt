package bd.shad.cloud

import android.app.Notification
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream

enum class TState { WAITING, RUNNING, PAUSED, DONE, FAILED }

data class TJob(
    val id: String,
    val up: Boolean,
    val space: String,
    val name: String,
    val size: Long,
    val state: TState = TState.WAITING,
    val error: String = "",
    val src: String = "",          // upload: content uri, or file path when [temp]
    val temp: Boolean = false,     // the source is our own copy, deleted when done
    val parent: String = "",       // upload: target folder id
    val plan: String = "",         // upload: the plan with pieces already sent
    val origin: String = "",       // auto backup key
    val node: String = "",         // download: file id
    val sub: String = "",          // download: sub folder inside Download/SYED Cloud
    val tries: Int = 0,
    val created: Long = System.currentTimeMillis(),
    val finished: Long = 0,
) {
    fun json(): JSONObject = JSONObject().put("id", id).put("up", up).put("sp", space).put("n", name).put("z", size)
        .put("st", state.name).put("er", error).put("src", src).put("tmp", temp).put("p", parent).put("pl", plan)
        .put("o", origin).put("nd", node).put("sub", sub).put("tr", tries).put("c", created).put("f", finished)
    companion object {
        fun from(o: JSONObject) = TJob(o.getString("id"), o.getBoolean("up"), o.getString("sp"), o.getString("n"), o.optLong("z"),
            runCatching { TState.valueOf(o.getString("st")) }.getOrDefault(TState.WAITING), o.optString("er"), o.optString("src"),
            o.optBoolean("tmp"), o.optString("p"), o.optString("pl"), o.optString("o"), o.optString("nd"), o.optString("sub"),
            o.optInt("tr"), o.optLong("c"), o.optLong("f"))
    }
}

object Plans {
    fun json(p: UpPlan): String = JSONObject().put("id", p.nodeId).put("n", p.name).put("z", p.size).put("m", p.mime).put("e", p.enc)
        .put("k", Crypto.b64(p.key)).put("nc", Crypto.b64(p.nonce)).put("pp", p.partPlain)
        .put("d", JSONArray().apply { p.done.forEach { put(it.json()) } }).toString()

    fun from(s: String): UpPlan {
        val o = JSONObject(s); val d = o.optJSONArray("d") ?: JSONArray()
        return UpPlan(o.getString("id"), o.getString("n"), o.getLong("z"), o.optString("m"), o.getBoolean("e"),
            Crypto.unb64(o.getString("k")), Crypto.unb64(o.getString("nc")), o.getLong("pp"), List(d.length()) { Part.from(d.getJSONObject(it)) })
    }
}

/** The upload and download list. Kept (encrypted) on the phone, so it carries on after a restart. */
object Transfers {
    const val CHANNEL = "transfers"
    private const val WORK = "transfers"
    private lateinit var ctx: Context
    private val file get() = File(ctx.partFiles, "transfers.bin")

    var jobs by mutableStateOf<List<TJob>>(emptyList())
        private set
    val progress = mutableStateMapOf<String, Long>()
    @Volatile var current: String = ""

    fun init(c: Context) {
        ctx = c.applicationContext
        jobs = runCatching { Secure.read(file)?.let { t -> JSONArray(t).let { a -> List(a.length()) { TJob.from(a.getJSONObject(it)) } } } }.getOrNull()
            ?.map { if (it.state == TState.RUNNING) it.copy(state = TState.WAITING) else it } ?: emptyList()
    }

    @Synchronized private fun save() {
        Secure.write(file, JSONArray().apply { jobs.forEach { put(it.json()) } }.toString())
    }

    @Synchronized fun update(id: String, f: (TJob) -> TJob) {
        val l = jobs.map { if (it.id == id) f(it) else it }
        Bus.main { jobs = l }; jobs = l
        save()
    }

    @Synchronized private fun add(list: List<TJob>) { jobs = jobs + list; save() }

    fun get(id: String) = jobs.firstOrNull { it.id == id }
    val active get() = jobs.count { it.state == TState.WAITING || it.state == TState.RUNNING }

    fun kick() {
        if (jobs.none { it.state == TState.WAITING }) return
        val c = Constraints.Builder().setRequiredNetworkType(if (Prefs.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).build()
        val req = OneTimeWorkRequestBuilder<TransferWorker>().setConstraints(c).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, req)
    }

    // ---- Adding ----
    private fun meta(uri: Uri): Triple<String, Long, String> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"; var size = -1L
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { name = it }
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
        }
        val mime = ctx.contentResolver.getType(uri) ?: mimeOf(name)
        return Triple(name, size, mime)
    }

    fun mimeOf(name: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

    /** Files picked with the system file picker: read straight from where they are. */
    fun upload(space: Space, parent: String, uris: List<Uri>, origin: String = "") {
        val list = uris.mapNotNull { u ->
            runCatching { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val (n, s, _) = meta(u)
            val size = if (s >= 0) s else sizeByReading(u) ?: return@mapNotNull null
            TJob(Node.newId(), true, space.key, n, size, src = u.toString(), parent = parent, origin = origin)
        }
        if (list.isEmpty()) return
        add(list); kick()
    }

    /** Files shared from another app: copied first, because that app's permission ends soon. */
    fun uploadCopies(space: Space, parent: String, uris: List<Uri>, done: (Int) -> Unit) {
        bg.launch {
            val list = ArrayList<TJob>()
            for (u in uris) {
                runCatching {
                    val (n, _, _) = meta(u)
                    val id = Node.newId()
                    val f = File(ctx.partFiles, "inbox/$id").apply { parentFile?.mkdirs() }
                    ctx.contentResolver.openInputStream(u)!!.use { i -> f.outputStream().use { i.copyTo(it, 256 * 1024) } }
                    list.add(TJob(id, true, space.key, n, f.length(), src = f.absolutePath, temp = true, parent = parent))
                }.onFailure { Log.w("SyedCloud", "copy", it) }
            }
            if (list.isNotEmpty()) { add(list); kick() }
            Bus.main { done(list.size) }
        }
    }

    private fun sizeByReading(u: Uri): Long? = runCatching {
        ctx.contentResolver.openInputStream(u)!!.use { i -> var t = 0L; val b = ByteArray(1 shl 16); while (true) { val n = i.read(b); if (n < 0) break; t += n }; t }
    }.getOrNull()

    /** Saves files (folders with everything inside) to Download/SYED Cloud. */
    fun save(space: Space, ids: List<String>) {
        val idx = space.snap
        val list = ArrayList<TJob>()
        for (id in ids) {
            val n = idx[id] ?: continue
            if (!n.folder) { list.add(TJob(Node.newId(), false, space.key, n.name, n.size, node = n.id)); continue }
            val base = idx.path(n.parent).size
            for (c in idx.subtree(id).filter { !it.folder }) {
                val sub = idx.path(c.parent).drop(base).joinToString("/") { it.name.replace('/', '_') }
                list.add(TJob(Node.newId(), false, space.key, c.name, c.size, node = c.id, sub = sub))
            }
        }
        if (list.isEmpty()) return
        add(list); kick()
    }

    fun pause(id: String) = update(id) { if (it.state == TState.WAITING || it.state == TState.RUNNING) it.copy(state = TState.PAUSED) else it }
    fun resume(id: String) { update(id) { if (it.state == TState.PAUSED || it.state == TState.FAILED) it.copy(state = TState.WAITING, error = "", tries = 0) else it }; kick() }
    fun pauseAll() = jobs.filter { it.state == TState.WAITING || it.state == TState.RUNNING }.forEach { pause(it.id) }
    fun resumeAll() { jobs.filter { it.state == TState.PAUSED || it.state == TState.FAILED }.forEach { resume(it.id) } }

    /** Stops and removes a job. An unfinished upload's pieces are deleted from the cloud. */
    @Synchronized fun cancel(id: String) {
        val j = get(id) ?: return
        jobs = jobs.filter { it.id != id }; save()
        if (j.up && j.state != TState.DONE) {
            if (j.temp) File(j.src).delete()
            if (j.plan.isNotBlank()) bg.launch {
                runCatching { val p = Plans.from(j.plan); Engine.deleteParts(listOf(Node(p.nodeId, "", p.name, false, parts = p.done))) { Spaces.byKey(j.space).store(it) } }
            }
        }
    }

    @Synchronized fun clearFinished() { jobs = jobs.filter { it.state != TState.DONE }; save() }

    // ---- Running ----
    private fun stopped(id: String) = get(id)?.state != TState.RUNNING

    suspend fun run(j: TJob) {
        val space = Spaces.byKey(j.space)
        if (space.key == "tg" && !Tg.ready) {
            Tg.start()
            if (!Tg.awaitReady(60_000)) throw IOException("Telegram is not connected")
        }
        if (!space.ready) throw IOException("${space.title} is not connected")
        if (Vault.master == null) throw IllegalStateException("Open Cloud and enter the lock code once")
        if (j.up) runUp(j, space) else runDown(j, space)
    }

    private suspend fun runUp(j: TJob, space: Space) {
        var plan = if (j.plan.isNotBlank()) Plans.from(j.plan) else {
            val maxMiB = if (space.encryptAlways) minOf(Prefs.pieceMiB, 1900) else Prefs.pieceMiB
            UpPlan.new(j.name, j.size, mimeOf(j.name), space.encrypt, maxMiB).also { p -> update(j.id) { it.copy(plan = Plans.json(p)) } }
        }
        val open: () -> InputStream = {
            if (j.temp) File(j.src).inputStream() else ctx.contentResolver.openInputStream(Uri.parse(j.src))
                ?: throw IOException("The file can't be opened any more")
        }
        val parts = Engine.upload(plan, open, { space.pick(it) }, space.tmp,
            onPart = { p -> plan = plan.copy(done = plan.done + p); update(j.id) { it.copy(plan = Plans.json(plan)) } },
            progress = { progress[j.id] = it; Notes.progress(j, it) },
            stopped = { stopped(j.id) })
        val parent = if (j.parent.isEmpty() || space.snap[j.parent]?.folder == true) j.parent else ""
        space.addFile(Engine.nodeFor(plan, parent, parts, System.currentTimeMillis(), j.origin))
        if (j.temp) File(j.src).delete()
        if (j.origin.isNotBlank()) Backup.markDone(j.origin)
    }

    private suspend fun runDown(j: TJob, space: Space) {
        val node = space.snap[j.node] ?: throw IllegalStateException("This file was deleted")
        val rel = "Download/SYED Cloud" + if (j.sub.isNotBlank()) "/" + j.sub else ""
        val cv = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, node.name)
            put(MediaStore.Downloads.MIME_TYPE, node.mime.ifBlank { mimeOf(node.name) })
            put(MediaStore.Downloads.RELATIVE_PATH, rel)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val cr = ctx.contentResolver
        val uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: throw IOException("Can't make the file in Downloads")
        try {
            cr.openOutputStream(uri)!!.buffered(256 * 1024).use { out ->
                Engine.download(node, { space.store(it) }, out, space.tmp, { progress[j.id] = it; Notes.progress(j, it) }, { stopped(j.id) })
            }
            cr.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Throwable) {
            runCatching { cr.delete(uri, null, null) }
            throw e
        }
    }
}

/** The progress notification. */
object Notes {
    const val ID = 7301
    private var last = 0L

    fun build(c: Context, title: String, text: String, max: Long, now: Long): Notification {
        val pi = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).putExtra("tab", 2).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val pct = if (max > 0) (now * 1000 / max).toInt() else 0
        return NotificationCompat.Builder(c, Transfers.CHANNEL).setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(title).setContentText(text).setOnlyAlertOnce(true).setOngoing(true).setContentIntent(pi)
            .setProgress(1000, pct, max <= 0).setSilent(true).build()
    }

    var sink: ((Notification) -> Unit)? = null

    fun progress(j: TJob, now: Long) {
        val t = System.currentTimeMillis(); if (t - last < 700) return; last = t
        val waiting = Transfers.jobs.count { it.state == TState.WAITING }
        val title = (if (j.up) "Uploading " else "Downloading ") + j.name
        val text = Fmt.size(now) + " of " + Fmt.size(j.size) + if (waiting > 0) " · $waiting waiting" else ""
        sink?.invoke(build(Bus.app, title, text, j.size, now))
    }
}

class TransferWorker(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    init { CloudPart.start(c) }
    private fun info(n: Notification) = if (Build.VERSION.SDK_INT >= 29)
        ForegroundInfo(Notes.ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else ForegroundInfo(Notes.ID, n)

    override suspend fun getForegroundInfo() = info(Notes.build(applicationContext, "Cloud", "Getting ready…", 0, 0))

    override suspend fun doWork(): Result { CloudPart.busy.incrementAndGet(); try { return work() } finally { CloudPart.busy.decrementAndGet() } }
    private suspend fun work(): Result {
        runCatching { setForeground(getForegroundInfo()) }
        Notes.sink = { n -> runCatching { setForegroundAsync(info(n)) } }
        var retry = false
        try {
            while (true) {
                val j = Transfers.jobs.firstOrNull { it.state == TState.WAITING } ?: break
                Transfers.update(j.id) { it.copy(state = TState.RUNNING, error = "") }
                Transfers.current = j.id
                try {
                    Transfers.run(j)
                    Transfers.update(j.id) { it.copy(state = TState.DONE, finished = System.currentTimeMillis()) }
                } catch (e: StopException) {
                    // paused or cancelled: nothing to do
                } catch (e: kotlinx.coroutines.CancellationException) {
                    Transfers.update(j.id) { if (it.state == TState.RUNNING) it.copy(state = TState.WAITING) else it }
                    throw e
                } catch (e: Throwable) {
                    Log.w("SyedCloud", "transfer ${j.name}", e)
                    val net = e is IOException || e is TgError
                    val bad = e is BadKeyException
                    Transfers.update(j.id) {
                        if (it.state != TState.RUNNING) it
                        else if (net && !bad && it.tries < 5) { retry = true; it.copy(state = TState.WAITING, tries = it.tries + 1, error = e.message ?: "Network problem") }
                        else it.copy(state = TState.FAILED, error = e.message ?: e.javaClass.simpleName)
                    }
                    if (retry) break
                } finally {
                    Transfers.current = ""; Transfers.progress.remove(j.id)
                }
            }
        } finally { Notes.sink = null }
        return if (retry) Result.retry() else Result.success()
    }
}
