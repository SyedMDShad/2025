package bd.shad.tax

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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(update: UpdateState, onTheme: (Int) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var theme by remember { mutableIntStateOf(Repo.theme) }
    var backupMsg by remember { mutableStateOf("") }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Repo.exportJson().toByteArray()) } }.isSuccess
            }
            backupMsg = if (ok) "Backup saved." else "Could not save the backup."
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull() }
            val added = text?.let { Repo.restore(it) }
            backupMsg = when {
                added == null -> "This file is not a Tax & Money backup."
                added == 0 -> "Backup read. Nothing new to add; edited rates were restored."
                else -> "Backup restored: $added calculation${if (added == 1) "" else "s"} added."
            }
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

        SectionLabel("Your data")
        GlassCard {
            SettingRow(Icons.Filled.Folder, "Saved calculations", "${Repo.saved.size}")
            SettingRow(Icons.Filled.Percent, "Tax years you changed or added", "${Repo.overrides.size}")
            Spacer(Modifier.height(6.dp))
            SmallNote("Everything stays on this phone and is kept when the app updates. A backup file lets you move it to a new phone.")
            Spacer(Modifier.height(12.dp))
            GhostButton("Save a backup file", {
                exporter.launch("Tax-backup-" + SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date()) + ".json")
            }, icon = Icons.Filled.Upload)
            Spacer(Modifier.height(10.dp))
            GhostButton("Restore from a backup file", { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }, icon = Icons.Filled.Download)
            if (backupMsg.isNotBlank()) SmallNote(backupMsg, Modifier.padding(top = 10.dp))
        }

        SectionLabel("Loan Book, Gold and Bazar")
        OldAppsCard()

        SectionLabel("App update")
        GlassCard {
            SettingRow(Icons.Filled.SystemUpdate, "Tax & Money", "Version ${BuildConfig.VERSION_NAME}")
            Spacer(Modifier.height(6.dp))
            val nr = update.newRelease
            when {
                update.progress >= 0f -> {
                    LinearProgressIndicator(progress = { update.progress }, modifier = Modifier.fillMaxWidth(), color = Olive)
                    SmallNote("Downloading… ${(update.progress * 100).toInt()}%", Modifier.padding(top = 6.dp))
                }
                nr != null -> PrimaryButton("Install version ${nr.name}", { update.install(ctx, scope) }, icon = Icons.Filled.Download)
                else -> GhostButton(if (update.busy) "Checking…" else "Check for update", { update.check(scope, manual = true) }, icon = Icons.Filled.Refresh)
            }
            if (update.msg.isNotBlank()) SmallNote(update.msg, Modifier.padding(top = 8.dp))
            SmallNote("Updates install over this version. Your data stays.", Modifier.padding(top = 8.dp))
        }

        SectionLabel("About")
        GlassCard {
            Text("Tax calculator", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            SmallNote("Works out Bangladesh personal income tax step by step. It only calculates. It never files a return or sends anything to NBR.",
                Modifier.padding(top = 4.dp))
            SmallNote("Built-in rates: AY ${BuiltIn.DEFAULT_AY} from the Finance Act 2026. Check with NBR or a tax adviser before you file.",
                Modifier.padding(top = 6.dp))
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
