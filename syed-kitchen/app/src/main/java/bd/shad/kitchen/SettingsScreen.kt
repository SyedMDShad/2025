package bd.shad.kitchen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(update: UpdateState, onTheme: (Int) -> Unit, onENumbers: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var theme by remember { mutableIntStateOf(Prefs.theme) }
    var online by remember { mutableStateOf(Prefs.onlineLookup) }
    var backupMsg by remember { mutableStateOf("") }
    val deleted = Repo.deletedStarters()

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = Repo.backupText()
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess
            }
            backupMsg = if (ok) "Backup saved." else "Could not save the backup."
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull() }
            backupMsg = if (text != null && Repo.restore(text)) "Backup restored: ${Repo.mine.size} of your recipes, ${Repo.shopping.size} shopping items."
            else "This file is not a SYED Kitchen backup."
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

        SectionLabel("Halal Check")
        GlassCard(padding = 14.dp) {
            SettingRow(Icons.Filled.Language, "Look up barcodes online", "Uses Open Food Facts, a free food database. Works with a VPN on.",
                trailing = { KSwitch(online) { online = it; Prefs.onlineLookup = it } })
            SoftDivider()
            SettingRow(Icons.AutoMirrored.Filled.MenuBook, "E-number list", "${HalalDb.eNumbers.size} additives, works offline", onClick = onENumbers)
            Spacer(Modifier.height(4.dp))
            SmallNote("The offline list follows common halal certifier guidance. Scholars differ on some items, so those are marked doubtful. Results are guidance only; the halal logo or a scholar has the final word.")
        }

        SectionLabel("Recipes")
        GlassCard(padding = 14.dp) {
            SettingRow(Icons.Filled.Restaurant, "Recipes", "${Starters.all.size} come with the app, ${Repo.mine.size} of your own")
            if (deleted.isNotEmpty()) {
                SoftDivider()
                SettingRow(Icons.Filled.Restore, "Bring back deleted recipes", "${deleted.size} recipes that came with the app",
                    onClick = { Repo.restoreStarters(); backupMsg = "" })
            }
        }

        SectionLabel("Backup")
        GlassCard {
            SmallNote("Your recipes, favourites, shopping list and past checks stay on this phone and are kept when the app updates. A backup file lets you move them to a new phone. Photos are not in the backup file.")
            Spacer(Modifier.height(12.dp))
            GhostButton("Save a backup file", {
                exporter.launch("SYED-Kitchen-backup-" + SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date()) + ".json")
            }, icon = Icons.Filled.Upload)
            Spacer(Modifier.height(10.dp))
            GhostButton("Restore from a backup file", { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }, icon = Icons.Filled.Download)
            if (backupMsg.isNotBlank()) SmallNote(backupMsg, Modifier.padding(top = 10.dp))
        }

        SectionLabel("App update")
        GlassCard {
            SettingRow(Icons.Filled.SystemUpdate, "SYED Kitchen", "Version ${BuildConfig.VERSION_NAME}")
            Spacer(Modifier.height(6.dp))
            val nr = update.newRelease
            when {
                update.progress >= 0f -> {
                    LinearProgressIndicator(progress = { update.progress }, modifier = Modifier.fillMaxWidth(), color = Terracotta)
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
