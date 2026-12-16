package bd.shad.floorplan

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
    var units by remember { mutableIntStateOf(if (Prefs.units == Units.FEET) 0 else 1) }
    var snap by remember { mutableIntStateOf(Prefs.snap) }
    var wall by remember { mutableDoubleStateOf(Prefs.wall) }
    var backupMsg by remember { mutableStateOf("") }
    var copies by remember { mutableStateOf(false) }
    var pendingCopy by remember { mutableStateOf<File?>(null) }
    BackHandler { onBack() }

    fun restored(n: Int) {
        backupMsg = when {
            n < 0 -> "This file is not a SYED Floor Plan backup."
            else -> "Backup restored: $n plan${if (n == 1) "" else "s"}. You now have ${Repo.plans.size}."
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = Repo.backupText()
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess
            }
            backupMsg = if (ok) "Backup saved with ${Repo.plans.size} plans." else "Could not save the backup."
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
            }
            restored(if (text == null) -1 else Repo.restore(text))
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        PageHeader("Settings", onBack = onBack)

        SectionLabel("Look")
        GlassCard {
            FieldLabel("Theme")
            Segmented(listOf("Phone", "Light", "Dark"), theme, { theme = it; onTheme(it) })
        }

        SectionLabel("New plans")
        GlassCard {
            FieldLabel("Units")
            Segmented(listOf("Feet & inches", "Metres"), units, { units = it; Prefs.units = if (it == 0) Units.FEET else Units.METRES })
            Gap()
            LengthField("Wall thickness", wall, if (units == 0) Units.FEET else Units.METRES, { wall = it; Prefs.wall = it }, min = 2.0)
            Gap(6)
            SmallNote("A 5 inch wall is a common brick wall with plaster. Use 10 inches for outside walls if you want.")
            Gap()
            FieldLabel("Snap to grid")
            Segmented(listOf("Off", "Fine", "Normal", "Coarse"), snap, { snap = it; Prefs.snap = it })
        }

        SectionLabel("Backup")
        GlassCard {
            SmallNote("Plans stay on this phone and are kept when the app updates. The app also keeps a copy of all plans each day for the last 14 days. A backup file holds every plan, for a new phone.")
            Gap()
            GhostButton("Save a backup file", { exporter.launch("SYED-Floor-Plan-backup-${Day.today()}.json") }, icon = Icons.Filled.Upload)
            Gap(10)
            GhostButton("Restore from a backup file", { importer.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")) }, icon = Icons.Filled.Download)
            Gap(10)
            GhostButton("Daily copies", { copies = true }, icon = Icons.Filled.History)
            if (backupMsg.isNotBlank()) SmallNote(backupMsg, Modifier.padding(top = 10.dp))
        }

        SectionLabel("App update")
        GlassCard {
            SettingRow(Icons.Filled.SystemUpdate, "SYED Floor Plan", "Version ${BuildConfig.VERSION_NAME}")
            Spacer(Modifier.height(6.dp))
            val nr = update.newRelease
            when {
                update.progress >= 0f -> {
                    LinearProgressIndicator(progress = { update.progress }, modifier = Modifier.fillMaxWidth(), color = Azure)
                    SmallNote("Downloading… ${(update.progress * 100).toInt()}%", Modifier.padding(top = 6.dp))
                }
                nr != null -> PrimaryButton("Install version 1.0.${nr.build}", { update.install(ctx, scope) }, icon = Icons.Filled.Download)
                else -> GhostButton(if (update.busy) "Checking…" else "Check for update", { update.check(scope, manual = true) }, icon = Icons.Filled.Refresh)
            }
            if (update.msg.isNotBlank()) SmallNote(update.msg, Modifier.padding(top = 8.dp))
            SmallNote("Updates install over this version. Your plans stay.", Modifier.padding(top = 8.dp))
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

    fun dayOf(f: File) = Day.nice(f.name.removePrefix("floorplan-").removeSuffix(".json"))

    if (copies) GlassDialog({ copies = false }) {
        Text("Daily copies", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Gap(6)
        SmallNote("Bring plans back as they were on one of these days.")
        Gap()
        val list = remember { Repo.dailyCopies() }
        if (list.isEmpty()) SmallNote("No copies yet. One is made each day you open the app.")
        list.forEach { f -> SettingRow(Icons.Filled.History, dayOf(f), "", onClick = { copies = false; pendingCopy = f }) }
    }
    pendingCopy?.let { f ->
        ConfirmDialog("Go back to ${dayOf(f)}?",
            "Plans saved in that copy go back to how they were that day. Plans you made later stay.", "Restore",
            onYes = { pendingCopy = null; restored(runCatching { Repo.restore(f.readText()) }.getOrDefault(-1)) },
            onNo = { pendingCopy = null })
    }
}
