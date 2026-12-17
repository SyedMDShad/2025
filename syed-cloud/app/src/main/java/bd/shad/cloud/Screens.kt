package bd.shad.cloud

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------- Transfers ----------------

@Composable
fun TransfersTab() {
    val jobs = Transfers.jobs
    val active = jobs.filter { it.state == TState.RUNNING || it.state == TState.WAITING || it.state == TState.PAUSED }
        .sortedBy { if (it.state == TState.RUNNING) 0 else if (it.state == TState.WAITING) 1 else 2 }
    val failed = jobs.filter { it.state == TState.FAILED }
    val done = jobs.filter { it.state == TState.DONE }.sortedByDescending { it.finished }.take(100)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
        item {
            Title("Transfers", if (Prefs.wifiOnly) "Only on Wi-Fi (change in Settings)" else "On any internet") {
                if (active.any { it.state != TState.PAUSED }) RoundIcon(Icons.Filled.Pause, "Pause all", { Transfers.pauseAll() })
                else if (active.isNotEmpty() || failed.isNotEmpty()) RoundIcon(Icons.Filled.PlayArrow, "Resume all", { Transfers.resumeAll() })
                if (done.isNotEmpty()) { Spacer(Modifier.width(6.dp)); RoundIcon(Icons.Filled.ClearAll, "Clear finished", { Transfers.clearFinished() }) }
            }
        }
        if (jobs.isEmpty()) item { EmptyState(Icons.Filled.SwapVert, "No uploads or downloads", "Files you upload or save show here with their progress.") }
        if (active.isNotEmpty()) { item { Section("In progress (${active.size})") }; items(active, key = { it.id }) { JobRow(it) } }
        if (failed.isNotEmpty()) { item { Section("Didn't finish (${failed.size})") }; items(failed, key = { it.id }) { JobRow(it) } }
        if (done.isNotEmpty()) { item { Section("Finished") }; items(done, key = { it.id }) { JobRow(it) } }
    }
}

@Composable
private fun JobRow(j: TJob) {
    val now = Transfers.progress[j.id] ?: 0L
    Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), pad = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background((if (j.space.endsWith("gd")) GdBrush else TgBrush)), contentAlignment = Alignment.Center) {
                Icon(if (j.up) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward, null, tint = androidx.compose.ui.graphics.Color(0xFF0B1030))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(j.name, style = MaterialTheme.typography.bodyMedium, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val where = Spaces.byKey(j.space).title
                val line = when (j.state) {
                    TState.RUNNING -> "${Fmt.size(now)} of ${Fmt.size(j.size)}"
                    TState.WAITING -> if (j.error.isNotBlank()) "Will try again: ${j.error}" else "Waiting · ${Fmt.size(j.size)}"
                    TState.PAUSED -> "Paused · ${Fmt.size(j.size)}"
                    TState.FAILED -> j.error
                    TState.DONE -> (if (j.up) "Uploaded to $where" else "Saved in Download/SYED Cloud") + " · " + When.short(j.finished)
                }
                Text(line, style = MaterialTheme.typography.bodySmall, color = if (j.state == TState.FAILED) Danger else cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            when (j.state) {
                TState.RUNNING, TState.WAITING -> IconButton({ Transfers.pause(j.id) }) { Icon(Icons.Filled.Pause, "Pause") }
                TState.PAUSED, TState.FAILED -> IconButton({ Transfers.resume(j.id) }) { Icon(Icons.Filled.PlayArrow, "Resume") }
                TState.DONE -> {}
            }
            if (j.state != TState.DONE) IconButton({ Transfers.cancel(j.id) }) { Icon(Icons.Filled.Close, "Cancel") }
        }
        if (j.state == TState.RUNNING) { Spacer(Modifier.height(8.dp)); Bar(if (j.size > 0) now.toFloat() / j.size else 0f, brush = if (j.space.endsWith("gd")) GdBrush else TgBrush, height = 6.dp) }
    }
}

// ---------------- Settings ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTab(act: MainActivity, update: UpdateState, onTheme: (Int) -> Unit, onStats: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    fun refresh() { tick++ }
    key(tick) {
    var dialog by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree: Uri? ->
        if (tree != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            Prefs.backupFolders = (Prefs.backupFolders + tree.toString()).distinct()
            Backup.schedule(ctx); refresh()
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Title("Settings")

        Section("Storage")
        Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp), pad = 0.dp) {
            SettingRow("Storage summary", "Files, sizes and free space", Icons.Filled.PieChart, onStats) { Icon(Icons.Filled.ChevronRight, null) }
            Line()
            SettingRow("Bring back files from the cloud", "Reads the saved file lists again (new phone or reinstall)", Icons.Filled.CloudSync, {
                msg = "Checking…"
                scope.launch {
                    withContext(Dispatchers.IO) { listOf(Spaces.tg, Spaces.gd).forEach { runCatching { it.restore() } } }
                    msg = "Done. Your file lists are up to date."
                }
            })
            if (msg.isNotEmpty()) Note(msg, Modifier.padding(start = 62.dp, bottom = 10.dp))
        }
        listOf(Spaces.tg, Spaces.gd).forEach { AdoptDialog(it) }

        Section("Telegram")
        Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp), pad = 0.dp) {
            SettingRow("Account", if (Tg.ready) Tg.me.ifBlank { "Signed in" } else "Not signed in", Icons.Filled.Send)
            Line()
            SettingRow("API ID and hash", if (Tg.hasApi()) "Saved (ID ${Prefs.tgApiId})" else "Not set", Icons.Filled.Key, { dialog = "api" })
            if (Tg.ready) { Line(); SettingRow("Sign out of Telegram", "Your files stay in the channel", Icons.Filled.Logout, { dialog = "tgout" }) }
        }
        SeparateAccountNote()

        Section("Google Drive")
        Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp), pad = 0.dp) {
            SettingRow("Google sign-in key", if (Drive.hasClient()) "Saved" else "Not set", Icons.Filled.Key, { dialog = "client" })
            Line()
            ToggleRow("Lock files on Google Drive", if (Prefs.driveEncrypt) "Files are encrypted; only SYED Cloud can open them" else "Files are plain copies you can also open in the Drive app",
                Prefs.driveEncrypt, Icons.Filled.EnhancedEncryption) { Prefs.driveEncrypt = it; refresh() }
        }

        Section("Transfers")
        Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp), pad = 0.dp) {
            ToggleRow("Wi-Fi only", "Upload and download only on Wi-Fi", Prefs.wifiOnly, Icons.Filled.Wifi) { Prefs.wifiOnly = it; Transfers.kick(); Backup.schedule(ctx); refresh() }
            Line()
            SettingRow("Piece size", "Big files are split into pieces of this size", Icons.Filled.ViewModule)
            FlowRow(Modifier.padding(start = 62.dp, end = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(128, 512, 1024, 1900).forEach { m -> Pill(if (m >= 1024) "%.1f GB".format(m / 1024f).replace(".0", "") else "$m MB", Prefs.pieceMiB == m) { Prefs.pieceMiB = m; refresh() } }
            }
        }

        Section("Auto backup")
        Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp), pad = 0.dp) {
            ToggleRow("Back up folders by themselves", "New files in the folders below are uploaded every few hours", Prefs.backupOn, Icons.Filled.Backup) {
                Prefs.backupOn = it; Backup.schedule(ctx); if (it) Backup.runNow(ctx); refresh()
            }
            Prefs.backupFolders.forEach { t ->
                Line()
                SettingRow(Backup.folderName(ctx, Uri.parse(t)), "Folder", Icons.Filled.Folder) {
                    IconButton({ Prefs.backupFolders = Prefs.backupFolders - t; Backup.schedule(ctx); refresh() }) { Icon(Icons.Filled.Close, "Remove folder") }
                }
            }
            Line()
            SettingRow("Add a folder", "For example DCIM/Camera or WhatsApp media", Icons.Filled.CreateNewFolder, { AutoLock.hold = true; pickBackup.launch(null) })
            Line()
            SettingRow("Keep backups on", "", Icons.Filled.CloudUpload)
            FlowRow(Modifier.padding(start = 62.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Telegram", Prefs.backupTarget == "tg") { Prefs.backupTarget = "tg"; refresh() }
                Pill("Google Drive", Prefs.backupTarget == "gd") { Prefs.backupTarget = "gd"; refresh() }
            }
            Line()
            SettingRow("Back up now", Backup.status, Icons.Filled.Sync, { act.askNotify(); Backup.runNow(ctx) })
        }

        Section("Security")
        Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp), pad = 0.dp) {
            if (act.canBio()) {
                ToggleRow("Unlock with fingerprint", "Instead of typing the lock code", Prefs.bio, Icons.Filled.Fingerprint) { on ->
                    if (on) act.bio { Prefs.bio = true; refresh() } else { Prefs.bio = false; refresh() }
                }
                Line()
            }
            SettingRow("Lock the app", "After leaving it for this long", Icons.Filled.Timer)
            FlowRow(Modifier.padding(start = 62.dp, end = 8.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "At once", 1 to "1 min", 5 to "5 min", 30 to "30 min").forEach { (m, t) -> Pill(t, Prefs.autoLockMin == m) { Prefs.autoLockMin = m; refresh() } }
            }
            Line()
            SettingRow("Change lock code", "", Icons.Filled.Password, { dialog = "code" })
        }

        Section("Look")
        Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp), pad = 0.dp) {
            FlowRow(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Phone setting", 1 to "Dark", 2 to "Light").forEach { (m, t) -> Pill(t, Prefs.theme == m) { onTheme(m) } }
            }
        }

        Section("Try it out")
        Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp), pad = 0.dp) {
            ToggleRow("Demo mode", "Use both sections with storage on this phone, no sign-in", Prefs.demo, Icons.Filled.Science) {
                Prefs.demo = it; if (!it && Tg.hasApi()) Tg.start(); refresh()
            }
        }

        Section("Phone storage")
        Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp), pad = 0.dp) {
            SettingRow("Clear cache", "Removes opened copies and Telegram's temporary files", Icons.Filled.CleaningServices, {
                scope.launch {
                    withContext(Dispatchers.IO) { listOf("preview", "share").forEach { java.io.File(ctx.cacheDir, it).deleteRecursively() }; if (Tg.ready) Tg.clearCache() }
                    msg = "Cache cleared."
                }
            })
        }

        Section("App update")
        Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text("SYED Cloud ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
            Spacer(Modifier.height(8.dp))
            val nr = update.newRelease
            if (nr != null) {
                Note("Version 1.0.${nr.build} is ready (${Fmt.size(nr.size)}). Your files and settings stay as they are.")
                Spacer(Modifier.height(10.dp))
                if (update.progress >= 0f) Bar(update.progress)
                else BigButton("Update now", { AutoLock.hold = true; update.install(ctx, scope) }, Modifier.fillMaxWidth(), icon = Icons.Filled.SystemUpdate)
            } else SoftButton(if (update.busy) "Checking…" else "Check for update", { update.check(scope, manual = true) }, icon = Icons.Filled.Refresh)
            if (update.msg.isNotEmpty()) { Spacer(Modifier.height(6.dp)); Note(update.msg) }
        }
        Credit()
        Spacer(Modifier.height(110.dp))
    }

    when (dialog) {
        "api" -> {
            var id by remember { mutableStateOf(Prefs.tgApiId) }; var hash by remember { mutableStateOf(Prefs.tgApiHash) }
            Dialog("Telegram API", { dialog = "" }, "Save", { Prefs.tgApiId = id; Prefs.tgApiHash = hash; dialog = ""; Tg.start(); refresh() }, confirmEnabled = id.isNotEmpty() && hash.length >= 16) {
                Note("From my.telegram.org > API development tools.")
                Field(id, { id = it.filter(Char::isDigit) }, "API ID", number = true)
                Field(hash, { hash = it.trim() }, "API hash", secret = true)
                Note("A change takes effect after the app is closed and opened again.")
            }
        }
        "client" -> Dialog("Google sign-in key", { dialog = "" }, "Close", { dialog = ""; refresh() }, dismiss = "") { ClientSetup { dialog = ""; refresh() } }
        "tgout" -> Dialog("Sign out of Telegram?", { dialog = "" }, "Sign out", {
            dialog = ""; scope.launch { Tg.logOut(); Prefs.tgChatId = 0; Prefs.tgIndexMsg = 0; refresh() }
        }, danger = true) { Text("Your files stay safe in your Telegram channel. Sign in again with the same number to see them.", color = cs.onSurfaceVariant) }
        "code" -> {
            var old by remember { mutableStateOf("") }; var new by remember { mutableStateOf("") }; var again by remember { mutableStateOf("") }
            var busy by remember { mutableStateOf(false) }; var err by remember { mutableStateOf("") }
            Dialog("Change lock code", { dialog = "" }, if (busy) "Saving…" else "Change", {
                busy = true
                scope.launch {
                    val ok = withContext(Dispatchers.Default) { Vault.changeCode(old, new) }
                    busy = false
                    if (ok) { dialog = ""; listOf(Spaces.tg, Spaces.gd).forEach { s -> s.edit { } }; msg = "Lock code changed." } else err = "The current code is not right."
                }
            }, confirmEnabled = !busy && old.isNotEmpty() && new.length >= 6 && new == again) {
                Field(old, { old = it }, "Current code", secret = true)
                Field(new, { new = it }, "New code (6 or more)", secret = true)
                Field(again, { again = it }, "New code again", secret = true)
                if (err.isNotEmpty()) Note(err, color = Danger)
                Note("Your files don't need to be uploaded again.")
            }
        }
    }
    }
}

// ---------------- Stats ----------------

@Composable
fun StatsScreen(onBack: () -> Unit) {
    BackHandlerCompat(true, onBack)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.Filled.ArrowBack, "Back", onBack); Spacer(Modifier.width(10.dp))
            Text("Storage summary", style = MaterialTheme.typography.titleLarge, color = cs.onBackground)
        }
        listOf(Spaces.tg to TgBrush, Spaces.gd to GdBrush).forEach { (s, b) -> SpaceStats(s, b) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SpaceStats(s: Space, b: Brush) {
    @Suppress("UNUSED_VARIABLE") val r = s.rev
    val t = s.snap.totals()
    Section(s.title)
    Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(Fmt.size(t.bytes), style = MaterialTheme.typography.headlineMedium, color = cs.onSurface)
        Note("${t.files} files · ${t.folders} folders · ${t.parts} pieces")
        if (s.key.endsWith("gd")) {
            val stores = s.stores()
            val lim = if (Prefs.demo) stores.filterIsInstance<DemoStore>().sumOf { it.limit } else Drive.totalLimit
            val used = if (Prefs.demo) stores.filterIsInstance<DemoStore>().sumOf { it.usedBytes() } else Drive.totalUsage
            if (lim > 0) { Spacer(Modifier.height(8.dp)); Bar(used.toFloat() / lim, brush = b); Note("${Fmt.size(maxOf(0, lim - used))} free of ${Fmt.size(lim)} across ${stores.size} account(s). Google counts Gmail and Photos in the same 15 GB.") }
        } else Note("Telegram has no total limit.")
        Spacer(Modifier.height(10.dp))
        t.byKind.entries.sortedByDescending { it.value.second }.forEach { (k, v) ->
            Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                KindTile(k, 30); Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("${k.label} · ${v.first}", style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
                    Bar(if (t.bytes > 0) v.second.toFloat() / t.bytes else 0f, brush = b, height = 5.dp)
                }
                Spacer(Modifier.width(10.dp)); Text(Fmt.size(v.second), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
    }
}
