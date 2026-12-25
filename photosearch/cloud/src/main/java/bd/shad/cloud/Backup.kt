package bd.shad.cloud

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.util.concurrent.TimeUnit

/** Auto backup: new files in the chosen phone folders are uploaded by themselves. */
object Backup {
    private val seenFile get() = File(Bus.app.partFiles, "backup_seen.txt")
    private var seen: MutableSet<String>? = null
    var status by mutableStateOf("")

    @Synchronized private fun set(): MutableSet<String> =
        seen ?: (runCatching { seenFile.readLines().toHashSet() }.getOrDefault(HashSet())).also { seen = it }

    @Synchronized fun markDone(key: String) { if (set().add(key)) seenFile.appendText(key + "\n") }

    fun schedule(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        if (!Prefs.backupOn || Prefs.backupFolders.isEmpty()) { wm.cancelUniqueWork("backup"); return }
        val c = Constraints.Builder().setRequiredNetworkType(if (Prefs.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).build()
        wm.enqueueUniquePeriodicWork("backup", ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<BackupWorker>(6, TimeUnit.HOURS).setConstraints(c).build())
    }

    fun runNow(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniqueWork("backup-now", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<BackupWorker>().build())
    }

    fun folderName(ctx: Context, tree: Uri): String = runCatching {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        ctx.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull() ?: tree.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/') ?: "Folder"

    /** Looks through every chosen folder and queues files not backed up yet. Returns how many were added. */
    fun scan(ctx: Context): Int {
        val space = Spaces.byKey(if (Prefs.demo) "demo_" + Prefs.backupTarget else Prefs.backupTarget)
        if (!space.ready || Vault.master == null) { status = "${space.title} is not connected, so nothing was backed up."; return 0 }
        val queued = Transfers.jobs.filter { it.origin.isNotBlank() }.map { it.origin }.toHashSet()
        var added = 0
        for (t in Prefs.backupFolders) {
            val tree = Uri.parse(t)
            val top = folderName(ctx, tree)
            val stack = ArrayDeque<Pair<String, List<String>>>().apply { add(DocumentsContract.getTreeDocumentId(tree) to emptyList()) }
            while (stack.isNotEmpty()) {
                val (docId, path) = stack.removeLast()
                val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
                val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                runCatching {
                    ctx.contentResolver.query(kids, cols, null, null, null)?.use { c ->
                        while (c.moveToNext()) {
                            val id = c.getString(0); val name = c.getString(1) ?: ""
                            if (name.isEmpty() || name.startsWith(".")) {
                                // hidden or nameless: skip
                            } else if (c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) {
                                stack.add(id to path + name)
                            } else {
                                val key = "${t.hashCode()}|$id|${c.getLong(3)}|${c.getLong(4)}"
                                if (key !in set() && key !in queued) {
                                    val parent = space.ensurePath(listOf("Auto backup", top) + path)
                                    Transfers.upload(space, parent, listOf(DocumentsContract.buildDocumentUriUsingTree(tree, id)), key)
                                    added++
                                }
                            }
                        }
                    }
                }.onFailure { Log.w("SyedCloud", "backup scan", it) }
            }
        }
        space.schedulePush(2000)
        status = if (added == 0) "Everything is backed up." else "$added new file(s) added to Transfers."
        return added
    }
}

class BackupWorker(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    init { CloudPart.start(c) }
    override suspend fun doWork(): Result { CloudPart.busy.incrementAndGet(); try { return work() } finally { CloudPart.busy.decrementAndGet() } }
    private suspend fun work(): Result {
        if (Prefs.backupTarget == "tg" && !Prefs.demo && !Tg.ready) { Tg.start(); Tg.awaitReady(60_000) }
        Backup.scan(applicationContext)
        return Result.success()
    }
}
