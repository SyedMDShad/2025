package bd.shad.build

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SettingsScreen(update: UpdateState, onTheme: (Int) -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var theme by remember { mutableIntStateOf(Prefs.theme) }
    var backupMsg by remember { mutableStateOf("") }
    var copies by remember { mutableStateOf(false) }
    var pendingCopy by remember { mutableStateOf<File?>(null) }
    BackHandler { onBack() }

    fun restored(ok: Boolean) {
        backupMsg = if (ok) "Backup restored: ${Repo.projects.size} projects, ${Repo.logs.size} log entries, ${Repo.workers.size} workers."
        else "This file is not a Home Build backup."
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { Export.writeBackup(it) } }.isSuccess }
            backupMsg = if (ok) "Backup saved, with all photos." else "Could not save the backup."
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) { runCatching { Export.readBackup(ctx, uri) }.getOrNull() }
            restored(text != null && Repo.restore(text))
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        PageHeader("Settings", onBack = onBack)

        SectionLabel("Look")
        GlassCard {
            FieldLabel("Theme")
            Segmented(listOf("Phone", "Light", "Dark"), theme, { theme = it; onTheme(it) })
        }

        SectionLabel("Material rates")
        GlassCard {
            SmallNote("Prices in Taka used by every calculator. Change them to your local market price.")
            Gap()
            val keys = Rates.labels.keys.toList()
            keys.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { k -> RateField(k, Modifier.weight(1f)) }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
                Gap(10)
            }
            GhostButton("Reset to starting prices", { Repo.updateRates(Rates()); rateReset++ }, icon = Icons.Filled.RestartAlt)
        }

        SectionLabel("Backup")
        GlassCard {
            SmallNote("Everything stays on this phone and is kept when the app updates. The app also keeps a copy of your data each day for the last 14 days. A backup file has all projects and photos, for a new phone.")
            Gap()
            GhostButton("Save a backup file", { exporter.launch("Build-backup-${Day.today()}.zip") }, icon = Icons.Filled.Upload)
            Gap(10)
            GhostButton("Restore from a backup file", { importer.launch(arrayOf("application/zip", "application/json", "application/octet-stream", "*/*")) }, icon = Icons.Filled.Download)
            Gap(10)
            GhostButton("Daily copies", { copies = true }, icon = Icons.Filled.History)
            if (backupMsg.isNotBlank()) SmallNote(backupMsg, Modifier.padding(top = 10.dp))
        }

        SectionLabel("Floor Plan and Moving")
        OldAppsCard()

        SectionLabel("App update")
        GlassCard {
            SettingRow(Icons.Filled.SystemUpdate, "Home Build", "Version ${BuildConfig.VERSION_NAME}")
            Spacer(Modifier.height(6.dp))
            val nr = update.newRelease
            when {
                update.progress >= 0f -> {
                    LinearProgressIndicator(progress = { update.progress }, modifier = Modifier.fillMaxWidth(), color = Safety)
                    SmallNote("Downloading… ${(update.progress * 100).toInt()}%", Modifier.padding(top = 6.dp))
                }
                nr != null -> PrimaryButton("Install version ${nr.name}", { update.install(ctx, scope) }, icon = Icons.Filled.Download)
                else -> GhostButton(if (update.busy) "Checking…" else "Check for update", { update.check(scope, manual = true) }, icon = Icons.Filled.Refresh)
            }
            if (update.msg.isNotBlank()) SmallNote(update.msg, Modifier.padding(top = 8.dp))
            SmallNote("Updates install over this version. Your data stays.", Modifier.padding(top = 8.dp))
        }

        Spacer(Modifier.height(26.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Developed by Syed MD Shad", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
            Text("Shad.Linux@Gmail.Com", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("+8801756684429", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(40.dp))
    }

    if (copies) GlassDialog({ copies = false }) {
        Text("Daily copies", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Gap(6)
        SmallNote("Go back to how your data was on one of these days.")
        Gap()
        val list = remember { Repo.dailyCopies() }
        if (list.isEmpty()) SmallNote("No copies yet. One is made each day you open the app.")
        list.forEach { f ->
            SettingRow(Icons.Filled.History, Day.nice(f.name.removePrefix("build-").removeSuffix(".json")), "", onClick = { copies = false; pendingCopy = f })
        }
    }
    pendingCopy?.let { f ->
        ConfirmDialog("Go back to ${Day.nice(f.name.removePrefix("build-").removeSuffix(".json"))}?",
            "Changes made after that day will be replaced. Photos stay.", "Restore",
            onYes = { pendingCopy = null; restored(runCatching { Repo.restore(f.readText()) }.getOrDefault(false)) },
            onNo = { pendingCopy = null })
    }
}

private var rateReset by mutableIntStateOf(0)

@Composable
private fun RateField(key: String, modifier: Modifier) {
    val (label, unit) = Rates.labels[key] ?: (key to "")
    var text by remember(rateReset) { mutableStateOf(Fmt.num(Repo.rates.toMap()[key] ?: 0.0).replace(",", "")) }
    GlassField(text, { v ->
        text = v
        Fmt.parse(v)?.takeIf { it >= 0 }?.let { x ->
            val m = Repo.rates.toMap().toMutableMap(); m[key] = x
            Repo.updateRates(Rates.fromMap(m))
        }
    }, label, modifier, number = true, suffix = "Tk " + unit)
}
