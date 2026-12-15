package bd.shad.seba

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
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
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsScreen(app: AppState, pad: PaddingValues, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val data = app.data
    var auto by remember { mutableStateOf(app.store.autoUpdate) }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = pad) {
        item {
            PageHeader("Settings", "Updates and data", onBack)

            SectionLabel("App update")
            GlassCard(strong = true, padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bubble(Icons.Filled.SystemUpdate)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("SYED Seba ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(if (app.newRelease != null) "Build ${app.newRelease!!.build} is ready" else "Build ${BuildConfig.VERSION_CODE}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (app.newRelease != null) Coral else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(14.dp))
                when {
                    app.apkProgress >= 0f -> {
                        Text("Downloading update…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        LinearProgressIndicator(progress = { app.apkProgress }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                    }
                    app.newRelease != null -> PrimaryButton("Download and install", { app.installUpdate(ctx, scope) }, icon = Icons.Filled.Download)
                    else -> PrimaryButton(if (app.appBusy) "Checking…" else "Check for app update", { app.checkApp(scope, manual = true) },
                        enabled = !app.appBusy, icon = Icons.Filled.Refresh)
                }
                if (app.appMsg.isNotBlank()) SmallNote(app.appMsg, Modifier.padding(top = 8.dp))
                SmallNote("The update downloads inside the app. Android then shows one Update button for you to press. Your settings stay.",
                    Modifier.padding(top = 8.dp))
            }

            SectionLabel("Bus, metro and services data")
            GlassCard(padding = 18.dp) {
                SettingRow("Data version", data.version.toString())
                SettingRow("Facts checked on", data.checked)
                SettingRow("Last online check", if (app.store.lastCheck == 0L) "Not yet"
                    else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(app.store.lastCheck)))
                SoftDivider(Modifier.padding(vertical = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Update data automatically", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    Switch(checked = auto, onCheckedChange = { auto = it; app.store.autoUpdate = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = Green500))
                }
                Spacer(Modifier.height(10.dp))
                PrimaryButton(if (app.dataBusy) "Checking…" else "Update data now", { app.refreshData(scope, manual = true) },
                    enabled = !app.dataBusy, icon = Icons.Filled.CloudDownload)
                if (app.dataMsg.isNotBlank()) SmallNote(app.dataMsg, Modifier.padding(top = 8.dp))
                SmallNote("Stops, fares and services come as a small data file. When it changes online, the app downloads it by itself, so you do not need a new APK for that. Everything works offline.",
                    Modifier.padding(top = 8.dp))
            }

            SectionLabel("Sources")
            GlassCard(padding = 18.dp) {
                SmallNote("Bus fares: ${data.bus.chartSource}")
                SmallNote("Bus names: ${data.bus.routesSource}", Modifier.padding(top = 6.dp))
                SmallNote("Metro: ${data.metro.fareRule}", Modifier.padding(top = 6.dp))
                SmallNote("There is no live government feed for bus fares or routes. The data is checked by hand and published again when something changes.",
                    Modifier.padding(top = 6.dp))
            }

            Spacer(Modifier.height(36.dp))
            Text("Developed by Syed MD Shad", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text("Shad.Linux@Gmail.Com", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text("+8801756684429", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(k, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(v, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
    }
}

class AppState(val store: DataStore) {
    var data by mutableStateOf(store.load())
    var dataBusy by mutableStateOf(false)
    var dataMsg by mutableStateOf("")
    var appBusy by mutableStateOf(false)
    var appMsg by mutableStateOf("")
    var newRelease by mutableStateOf<AppRelease?>(null)
    var apkProgress by mutableFloatStateOf(-1f)

    fun refreshData(scope: kotlinx.coroutines.CoroutineScope, manual: Boolean) {
        if (dataBusy) return
        dataBusy = true; if (manual) dataMsg = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { store.fetchNewer(data.version) } }
            dataBusy = false
            r.onSuccess { d ->
                if (d != null) { data = d; dataMsg = "Updated to data version ${d.version}." }
                else if (manual) dataMsg = "You already have the newest data."
            }.onFailure { if (manual) dataMsg = "Could not reach the internet. The saved data still works." }
        }
    }

    fun checkApp(scope: kotlinx.coroutines.CoroutineScope, manual: Boolean) {
        if (appBusy) return
        appBusy = true; if (manual) appMsg = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Updater.latest() } }
            appBusy = false
            r.onSuccess { rel ->
                if (rel != null && rel.build > BuildConfig.VERSION_CODE) newRelease = rel
                else if (manual) appMsg = "You have the newest version."
            }.onFailure { if (manual) appMsg = "Could not check right now. Try again later." }
        }
    }

    fun installUpdate(ctx: android.content.Context, scope: kotlinx.coroutines.CoroutineScope) {
        val rel = newRelease ?: return
        if (!Updater.canInstall(ctx)) {
            appMsg = "Allow SYED Seba to install updates, then come back and press the button again."
            Updater.askInstallPermission(ctx); return
        }
        apkProgress = 0f; appMsg = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Updater.download(ctx, rel) { p -> apkProgress = p } } }
            apkProgress = -1f
            r.onSuccess { Updater.install(ctx, it) }.onFailure { appMsg = "Download failed. Check the internet and try again." }
        }
    }
}
