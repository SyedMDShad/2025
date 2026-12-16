package bd.shad.loanbook

import android.content.Context
import android.os.Build
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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

private fun hourText(h: Int): String = when {
    h == 0 -> "12 AM"; h < 12 -> "$h AM"; h == 12 -> "12 PM"; else -> "${h - 12} PM"
}

@Composable
fun SettingsScreen(update: UpdateState, onTheme: (Int) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var theme by remember { mutableIntStateOf(Prefs.theme) }
    var remind by remember { mutableStateOf(Prefs.remind) }
    var hour by remember { mutableIntStateOf(Prefs.remindHour) }
    var before by remember { mutableIntStateOf(Prefs.remindBefore) }
    var pickHour by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var copies by remember { mutableStateOf(false) }
    var restoreFile by remember { mutableStateOf<File?>(null) }
    var restoreText by remember { mutableStateOf<String?>(null) }
    val today = Fmt.iso(LedgerClock.today())

    fun saveTo(what: String, block: suspend (android.net.Uri) -> Unit): (android.net.Uri?) -> Unit = { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { block(uri) }.isSuccess }
            msg = if (ok) "$what saved." else "Could not save the $what."
        }
    }
    val backupOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json"), saveTo("Backup") { Export.backup(ctx, it) })
    val csvOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv"), saveTo("Spreadsheet") { Export.csv(ctx, it) })
    val pdfOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf"), saveTo("PDF report") { Export.pdf(ctx, it) })
    val backupIn = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val text = withContext(Dispatchers.IO) { runCatching { Export.readText(ctx, uri) }.getOrNull() }
            if (text == null) msg = "Could not open that file." else restoreText = text
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle("Settings")

        SectionLabel("Look")
        GlassCard {
            Text("Theme", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Segmented(listOf("Phone", "Light", "Dark"), theme, { theme = it; onTheme(it) })
        }

        SectionLabel("Due date reminders")
        GlassCard(padding = 14.dp) {
            SettingRow(Icons.Filled.NotificationsActive, "Remind me", if (remind) "Every day at ${hourText(hour)}, for loans due soon or late" else "Off",
                trailing = { CopperSwitch(remind) { remind = it; Prefs.remind = it; Reminders.schedule(ctx) } })
            if (remind) {
                SoftDivider(Modifier.padding(vertical = 4.dp))
                SettingRow(Icons.Filled.Schedule, "Time", hourText(hour), onClick = { pickHour = true })
                SoftDivider(Modifier.padding(vertical = 4.dp))
                Text("Start reminding", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp, bottom = 8.dp))
                val opts = listOf(0, 1, 3, 7)
                Segmented(listOf("Same day", "1 day", "3 days", "1 week"), opts.indexOf(before).coerceAtLeast(0), {
                    before = opts[it]; Prefs.remindBefore = before
                })
                if (!Reminders.canNotify(ctx)) {
                    Spacer(Modifier.height(10.dp))
                    SmallNote("Notifications are turned off for this app, so reminders cannot show.", color = OutColor)
                    Spacer(Modifier.height(8.dp))
                    GhostButton("Turn on notifications", {
                        ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    })
                }
            }
        }

        SectionLabel("Backup and export")
        GlassCard {
            SmallNote("Your book stays on this phone and is kept when the app updates. The app also keeps a copy of each day on the phone (the last 14 days).")
            Spacer(Modifier.height(12.dp))
            GhostButton("Save a backup file", { backupOut.launch("SYED-LoanBook-backup-$today.json") }, icon = Icons.Filled.Upload)
            Spacer(Modifier.height(10.dp))
            GhostButton("Restore from a backup file", { backupIn.launch(arrayOf("application/json", "text/plain", "*/*")) }, icon = Icons.Filled.Download)
            Spacer(Modifier.height(10.dp))
            GhostButton("Daily copies on this phone", { copies = true }, icon = Icons.Filled.History)
            Spacer(Modifier.height(16.dp))
            SoftDivider()
            Spacer(Modifier.height(16.dp))
            GhostButton("Export spreadsheet (CSV)", { csvOut.launch("SYED-LoanBook-$today.csv") }, icon = Icons.Filled.TableChart)
            Spacer(Modifier.height(10.dp))
            GhostButton("Export PDF report", { pdfOut.launch("SYED-LoanBook-report-$today.pdf") }, icon = Icons.Filled.PictureAsPdf)
            if (msg.isNotBlank()) SmallNote(msg, Modifier.padding(top = 10.dp))
        }

        SectionLabel("App update")
        GlassCard {
            SettingRow(Icons.Filled.SystemUpdate, "SYED Loan Book", "Version ${BuildConfig.VERSION_NAME}")
            Spacer(Modifier.height(6.dp))
            val nr = update.newRelease
            when {
                update.progress >= 0f -> {
                    LinearProgressIndicator(progress = { update.progress }, modifier = Modifier.fillMaxWidth(), color = Copper)
                    SmallNote("Downloading… ${(update.progress * 100).toInt()}%", Modifier.padding(top = 6.dp))
                }
                nr != null -> PrimaryButton("Install version 1.0.${nr.build}", { update.install(ctx, scope) }, icon = Icons.Filled.Download)
                else -> GhostButton(if (update.busy) "Checking…" else "Check for update", { update.check(scope, manual = true) }, icon = Icons.Filled.Refresh)
            }
            if (update.msg.isNotBlank()) SmallNote(update.msg, Modifier.padding(top = 8.dp))
            SmallNote("Updates install over this version. Your book stays.", Modifier.padding(top = 8.dp))
        }

        SectionLabel("About")
        GlassCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("SYED Loan Book", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                SmallNote("Money you gave and took, in one place.", Modifier.padding(bottom = 12.dp))
                Text("Developed by Syed MD Shad", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                Text("Shad.Linux@Gmail.Com", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("+8801756684429", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TabBarSpace()
    }

    if (pickHour) GlassDialog({ pickHour = false }) {
        Text("Reminder time", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(12.dp))
        listOf(6, 7, 8, 9, 10, 12, 14, 17, 19, 21).chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { h -> GlassChip(hourText(h), h == hour, { hour = h; Prefs.remindHour = h; Reminders.schedule(ctx); pickHour = false }, Modifier.weight(1f)) }
            }
        }
    }

    if (copies) GlassDialog({ copies = false }) {
        Text("Daily copies", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        SmallNote("Pick a day to bring the book back to how it was at the end of that day.", Modifier.padding(top = 4.dp, bottom = 12.dp))
        val list = remember { Repo.localCopies() }
        if (list.isEmpty()) SmallNote("No copies yet. One is made the first time you change something each day.")
        list.take(14).forEach { f ->
            SettingRow(Icons.Filled.History, f.name.removePrefix("loanbook-").removeSuffix(".json"), onClick = { copies = false; restoreFile = f })
        }
    }

    restoreFile?.let { f ->
        ConfirmDialog("Go back to ${f.name.removePrefix("loanbook-").removeSuffix(".json")}?",
            "Your book will be replaced by that day's copy. What you have now is kept as a spare copy first.", "Restore",
            onDismiss = { restoreFile = null }) {
            restoreFile = null
            val text = runCatching { f.readText() }.getOrNull()
            msg = text?.let { Repo.restore(it) } ?: "That copy could not be read."
        }
    }
    restoreText?.let { text ->
        ConfirmDialog("Restore this backup?", "Your book will be replaced by the backup file. What you have now is kept as a spare copy first.", "Restore",
            onDismiss = { restoreText = null }) {
            restoreText = null
            msg = Repo.restore(text) ?: "This file is not a SYED Loan Book backup."
        }
    }
}
