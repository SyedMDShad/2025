package bd.shad.seba

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
fun SettingsScreen(app: AppState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val data = app.data
    var auto by remember { mutableStateOf(app.store.autoUpdate) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        SectionTitle("Data")
        InfoCard {
            KeyValue("Data version", data.version.toString())
            KeyValue("Facts checked on", data.checked)
            KeyValue("Last online check", if (app.store.lastCheck == 0L) "Not yet" else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(app.store.lastCheck)))
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Update data automatically", Modifier.weight(1f))
                Switch(checked = auto, onCheckedChange = { auto = it; app.store.autoUpdate = it })
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { app.refreshData(scope, manual = true) }, enabled = !app.dataBusy) {
                Text(if (app.dataBusy) "Checking..." else "Update data now")
            }
            if (app.dataMsg.isNotBlank()) SmallNote(app.dataMsg, Modifier.padding(top = 6.dp))
            SmallNote("Bus stops, fares, SIM packs and services come as a small data file. When it changes online, the app downloads it by itself. You do not need a new APK for that. Everything works offline once downloaded.", Modifier.padding(top = 8.dp))
        }

        SectionTitle("App")
        InfoCard {
            KeyValue("Version", "${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})")
            Spacer(Modifier.height(8.dp))
            when {
                app.apkProgress >= 0f -> {
                    Text("Downloading update...")
                    LinearProgressIndicator(progress = { app.apkProgress }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                }
                app.newRelease != null -> {
                    Text("New version available: build ${app.newRelease!!.build}", fontWeight = FontWeight.SemiBold)
                    Button(onClick = { app.installUpdate(ctx, scope) }, modifier = Modifier.padding(top = 6.dp)) { Text("Download and install") }
                }
                else -> Button(onClick = { app.checkApp(scope, manual = true) }, enabled = !app.appBusy) {
                    Text(if (app.appBusy) "Checking..." else "Check for app update")
                }
            }
            if (app.appMsg.isNotBlank()) SmallNote(app.appMsg, Modifier.padding(top = 6.dp))
            SmallNote("The update downloads inside the app. Android then shows one Update button for you to press. Your saved settings stay.", Modifier.padding(top = 8.dp))
        }

        SectionTitle("Sources")
        InfoCard {
            SmallNote("Bus fares: ${data.bus.chartSource}")
            SmallNote("Bus companies: ${data.bus.routesSource}", Modifier.padding(top = 4.dp))
            SmallNote("Metro: ${data.metro.fareRule}", Modifier.padding(top = 4.dp))
            SmallNote("There is no live government feed for bus fares or routes. The data is checked by hand and published again when something changes.", Modifier.padding(top = 4.dp))
        }

        Spacer(Modifier.height(32.dp))
        Text("Developed by Syed MD Shad", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text("Shad.Linux@Gmail.Com", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text("+8801756684429", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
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
