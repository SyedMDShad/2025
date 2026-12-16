package bd.shad.gold

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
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

@Composable
fun SettingsScreen(update: UpdateState, onTheme: (Int) -> Unit, onAlerts: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var theme by remember { mutableIntStateOf(Prefs.theme) }
    var gram by remember { mutableStateOf(Prefs.unitGram) }
    var making by remember { mutableStateOf(Fmt.num(Prefs.making)) }
    var vat by remember { mutableStateOf(Fmt.num(Prefs.vat)) }
    var backupMsg by remember { mutableStateOf("") }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Repo.toJson().toString(2).toByteArray()) } }.isSuccess
            }
            backupMsg = if (ok) "Backup saved." else "Could not save the backup."
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull() }
            backupMsg = if (text != null && Repo.restore(text)) "Backup restored: ${Repo.jewels.size} jewellery pieces, ${Repo.history.size} saved prices."
            else "This file is not a SYED Gold backup."
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle("Settings")

        SectionLabel("Look")
        GlassCard {
            Text("Theme", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Segmented(listOf("Phone", "Light", "Dark"), theme, { theme = it; onTheme(it) })
            Spacer(Modifier.height(14.dp))
            Text("Show prices", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Segmented(listOf("Per vori", "Per gram"), if (gram) 1 else 0, { gram = it == 1; Prefs.unitGram = gram })
        }

        SectionLabel("Alerts")
        GlassCard(padding = 12.dp) {
            val parts = buildList {
                if (Prefs.alertChange) add("price changes")
                if (Prefs.alertBelow > 0) add("below ${Fmt.tk(Prefs.alertBelow)}")
                if (Prefs.alertAbove > 0) add("above ${Fmt.tk(Prefs.alertAbove)}")
            }
            SettingRow(Icons.Filled.NotificationsActive, "Price alerts",
                if (parts.isEmpty()) "Off" else "On: " + parts.joinToString(", "), onClick = onAlerts)
        }

        SectionLabel("Calculator")
        GlassCard {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassField(making, { making = it; Fmt.parse(it)?.let { v -> Prefs.making = v } }, "Making charge", Modifier.weight(1f), "0", number = true, suffix = "%")
                GlassField(vat, { vat = it; Fmt.parse(it)?.let { v -> Prefs.vat = v } }, "VAT", Modifier.weight(1f), "0", number = true, suffix = "%")
            }
            Spacer(Modifier.height(6.dp))
            SmallNote("These are filled in for you each time you open the calculator.")
        }

        SectionLabel("Backup")
        GlassCard {
            SmallNote("Your jewellery list and saved prices stay on this phone and are kept when the app updates. A backup file lets you move them to a new phone.")
            Spacer(Modifier.height(12.dp))
            GhostButton("Save a backup file", { exporter.launch("SYED-Gold-backup-${Day.today()}.json") }, icon = Icons.Filled.Upload)
            Spacer(Modifier.height(10.dp))
            GhostButton("Restore from a backup file", { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }, icon = Icons.Filled.Download)
            if (backupMsg.isNotBlank()) SmallNote(backupMsg, Modifier.padding(top = 10.dp))
        }

        SectionLabel("App update")
        GlassCard {
            SettingRow(Icons.Filled.SystemUpdate, "SYED Gold", "Version ${BuildConfig.VERSION_NAME}")
            Spacer(Modifier.height(6.dp))
            val nr = update.newRelease
            when {
                update.progress >= 0f -> {
                    LinearProgressIndicator(progress = { update.progress }, modifier = Modifier.fillMaxWidth(), color = GoldMid)
                    SmallNote("Downloading… ${(update.progress * 100).toInt()}%", Modifier.padding(top = 6.dp))
                }
                nr != null -> PrimaryButton("Install version 1.0.${nr.build}", { update.install(ctx, scope) }, icon = Icons.Filled.Download)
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
        TabBarSpace()
    }
}

@Composable
fun AlertsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var change by remember { mutableStateOf(Prefs.alertChange) }
    var grade by remember { mutableStateOf(Grade.of(Prefs.alertGrade)) }
    var below by remember { mutableStateOf(if (Prefs.alertBelow > 0) Fmt.num(Prefs.alertBelow, 0) else "") }
    var above by remember { mutableStateOf(if (Prefs.alertAbove > 0) Fmt.num(Prefs.alertAbove, 0) else "") }
    val hoursList = listOf(1, 3, 6, 12)
    var hoursIdx by remember { mutableIntStateOf(hoursList.indexOf(Prefs.checkHours).coerceAtLeast(0)) }
    var allowed by remember { mutableStateOf(Alerts.canNotify(ctx)) }
    var msg by remember { mutableStateOf("") }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it || Alerts.canNotify(ctx) }

    fun saveAll() {
        Prefs.alertChange = change
        Prefs.alertGrade = grade.key
        Prefs.alertBelow = Fmt.parse(below) ?: 0.0
        Prefs.alertAbove = Fmt.parse(above) ?: 0.0
        Prefs.belowSent = false; Prefs.aboveSent = false
        Prefs.checkHours = hoursList[hoursIdx]
        Alerts.schedule(ctx, replace = true)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        PageHeader("Price alerts", "A notification when the price moves", onBack = { saveAll(); onBack() })
        if (!allowed) {
            GlassCard {
                Text("Notifications are off", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                SmallNote("SYED Gold needs to be allowed to show notifications for alerts to reach you.")
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Allow notifications", {
                    if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                })
            }
            Spacer(Modifier.height(10.dp))
        }
        GlassCard(padding = 14.dp) {
            SettingRow(Icons.Filled.NotificationsActive, "When BAJUS changes the price", "Gold or silver, up or down",
                trailing = { GoldSwitch(change) { change = it; saveAll() } })
        }
        SectionLabel("Target price")
        GlassCard {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Grade.entries.forEach { g -> GlassChip(g.label, g == grade, { grade = g; saveAll() }) }
            }
            Spacer(Modifier.height(12.dp))
            GlassField(below, { below = it; saveAll() }, "Tell me when gold falls to", placeholder = "Off", number = true, suffix = "Tk / vori")
            Spacer(Modifier.height(10.dp))
            GlassField(above, { above = it; saveAll() }, "Tell me when gold rises to", placeholder = "Off", number = true, suffix = "Tk / vori")
            val now = Repo.bajus?.price(Metal.GOLD, grade)
            if (now != null) SmallNote("${grade.label} now: ${Fmt.tk(now)} per vori (BAJUS)", Modifier.padding(top = 8.dp))
        }
        SectionLabel("How often to check")
        GlassCard {
            Segmented(hoursList.map { if (it == 1) "1 hour" else "$it hours" }, hoursIdx, { hoursIdx = it; saveAll() })
            Spacer(Modifier.height(8.dp))
            SmallNote("Checks run in the background when there is internet, also with a VPN on. Android may delay a check a little to save battery.")
        }
        Spacer(Modifier.height(16.dp))
        GhostButton(if (Repo.refreshing) "Checking…" else "Check now", {
            saveAll()
            scope.launch {
                val out = Repo.refresh { WebGrab.bajusText(ctx) }
                Alerts.afterRefresh(ctx, out)
                msg = if (out.local != null) "BAJUS price read: 22K ${Fmt.tk(out.local.price(Metal.GOLD, Grade.K22))} per vori." else Repo.status
            }
        }, icon = Icons.Filled.Refresh)
        if (msg.isNotBlank()) SmallNote(msg, Modifier.padding(top = 10.dp, start = 6.dp))
        Spacer(Modifier.height(40.dp))
    }
}
