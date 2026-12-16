package bd.shad.health

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** One .zip file with everything: the data and every photo. */
object Backup {
    fun export(ctx: Context, uri: Uri) {
        val st = Store.get(ctx)
        ctx.contentResolver.openOutputStream(uri)!!.use { os ->
            ZipOutputStream(os.buffered()).use { z ->
                z.putNextEntry(ZipEntry("health.json"))
                z.write(Json.write(st.d).toString().toByteArray())
                z.closeEntry()
                st.photoDir.listFiles()?.forEach { f ->
                    z.putNextEntry(ZipEntry("photos/" + f.name))
                    f.inputStream().use { it.copyTo(z) }
                    z.closeEntry()
                }
            }
        }
        st.prefs.edit().putLong("lastBackup", System.currentTimeMillis()).apply()
    }

    /** Reads a backup file; returns how many people and medicines it had. */
    fun import(ctx: Context, uri: Uri): Pair<Int, Int> {
        val st = Store.get(ctx)
        var data: HealthData? = null
        val tmpDir = File(ctx.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        ctx.contentResolver.openInputStream(uri)!!.use { ins ->
            ZipInputStream(ins.buffered()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val name = e.name
                    when {
                        name == "health.json" -> data = Json.read(JSONObject(z.readBytes().decodeToString()))
                        name.startsWith("photos/") && !e.isDirectory -> {
                            val n = File(name).name
                            if (n.isNotBlank() && !n.contains("..")) File(tmpDir, n).outputStream().use { z.copyTo(it) }
                        }
                    }
                    z.closeEntry()
                }
            }
        }
        val d = data ?: error("This file is not a SYED Health backup.")
        tmpDir.listFiles()?.forEach { f -> val dest = File(st.photoDir, f.name); if (!dest.exists()) f.copyTo(dest) }
        tmpDir.deleteRecursively()
        st.replaceAll(d)
        return d.people.size to d.meds.size
    }

    fun restoreDaily(ctx: Context, f: File) {
        val d = Json.read(JSONObject(f.readText()))
        Store.get(ctx).replaceAll(d)
    }
}

@Composable
fun BackupScreen(s: AppState, act: MainActivity, data: HealthData) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var askRestore by remember { mutableStateOf<Uri?>(null) }
    var askDaily by remember { mutableStateOf<File?>(null) }
    val last = s.store.prefs.getLong("lastBackup", 0L)
    val dailies = remember(data) {
        s.store.backupDir.listFiles { f -> f.name.startsWith("health-") }?.sortedByDescending { it.name }.orEmpty().take(10)
    }
    PageColumn {
        PageHeader("Backup and restore", onBack = { s.back() })
        GlassCard(strong = true) {
            Text("Save everything to one file", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            SmallNote("${data.people.size} people, ${data.meds.size} medicines, ${data.readings.size} readings and ${data.allPhotos().size} photos (${Fmt.bytes(s.store.photosBytes())}). " +
                "Keep the file in Google Drive or on your computer.")
            if (last > 0) SmallNote("Last saved ${Fmt.dayTime(last)}")
            Spacer(Modifier.height(12.dp))
            PrimaryButton(if (busy) "Working..." else "Save backup file", {
                if (busy) return@PrimaryButton
                act.saveBackup("SYED-Health-${LocalDate.now()}.zip") { uri ->
                    if (uri != null) scope.launch {
                        busy = true
                        msg = withContext(Dispatchers.IO) {
                            runCatching { Backup.export(s.ctx, uri); "Backup saved." }.getOrElse { Log.e(TAG, "backup failed", it); "Could not save the backup." }
                        }
                        busy = false
                    }
                }
            }, icon = Icons.Filled.Save)
            Spacer(Modifier.height(10.dp))
            GhostButton("Restore from a backup file", { act.openBackup { uri -> if (uri != null) askRestore = uri } }, icon = Icons.Filled.Restore)
            if (msg.isNotBlank()) { Spacer(Modifier.height(10.dp)); SmallNote(msg) }
        }
        Spacer(Modifier.height(18.dp))
        SectionLabel("Daily copies on this phone")
        SmallNote("The app keeps a copy of your data for each of the last 30 days that had changes. Photos are not part of these copies.",
            Modifier.padding(start = 4.dp, bottom = 10.dp))
        dailies.forEachIndexed { i, f ->
            ListRow(i == 0, i == dailies.lastIndex, Icons.Filled.History, f.name.removePrefix("health-").removeSuffix(".json"), Fmt.bytes(f.length()),
                onClick = { askDaily = f })
        }
        BottomSpace()
    }
    askRestore?.let { uri ->
        ConfirmDialog("Restore this backup?", "Everything now in the app is replaced by the backup. A copy of today's data is kept first.", "Restore", {
            scope.launch {
                busy = true
                msg = withContext(Dispatchers.IO) {
                    runCatching { val (p, m) = Backup.import(s.ctx, uri); "Restored $p people and $m medicines." }
                        .getOrElse { Log.e(TAG, "restore failed", it); it.message?.takeIf { m -> m.startsWith("This file") } ?: "Could not read that file." }
                }
                busy = false
            }
        }, { askRestore = null })
    }
    askDaily?.let { f ->
        ConfirmDialog("Go back to ${f.name.removePrefix("health-").removeSuffix(".json")}?",
            "Your data goes back to how it was at the end of that day. A copy of today's data is kept first.", "Go back", {
                runCatching { Backup.restoreDaily(s.ctx, f); s.toast = "Restored." }.onFailure { s.toast = "That copy could not be read." }
            }, { askDaily = null })
    }
}
