package bd.shad.store

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(onTheme: (Int) -> Unit, onHistory: () -> Unit, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    var theme by remember { mutableIntStateOf(Prefs.theme) }
    var auto by remember { mutableStateOf(Prefs.autoCheck) }
    var autoUp by remember { mutableStateOf(Prefs.autoUpdate) }
    var older by remember { mutableStateOf(Prefs.showOlder) }
    var note by remember { mutableStateOf("") }
    val canInstall = Installer.canInstall(ctx)
    val self = Repo.apps.firstOrNull { it.app.id == SELF_ID }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp)) {
        item {
            LargeTitle("Settings", "SYED Store")
            SectionLabel("Look")
            Segmented(listOf("Phone", "Light", "Dark"), theme, { theme = it; onTheme(it) })

            SectionLabel("Updates")
            GlassCard(padding = 16.dp) {
                SettingRow(Icons.Filled.NotificationsActive, "Check for updates by itself",
                    "Every 6 hours. Tells you about new versions and new apps.") {
                    StoreSwitch(auto) { auto = it; Prefs.autoCheck = it; Checker.schedule(ctx) }
                }
                SoftDivider()
                SettingRow(Icons.Filled.Autorenew, "Update apps automatically",
                    if (android.os.Build.VERSION.SDK_INT >= 31)
                        "Apps installed through SYED Store update by themselves, with no box to tap. An app installed another way asks once; after that it updates by itself too."
                    else "This phone's Android asks for a tap on each update, so you get a notification instead.") {
                    StoreSwitch(autoUp) { autoUp = it; Prefs.autoUpdate = it }
                }
                SoftDivider()
                SettingRow(Icons.Filled.InstallMobile, "Allowed to install apps",
                    if (canInstall) "Yes" else "Not yet. Tap to allow it in phone settings.",
                    onClick = if (canInstall) null else ({ Installer.askPermission(ctx) }))
                SoftDivider()
                SettingRow(Icons.Filled.Inventory2, "Show older apps", "Gallery, Hotspot, NetPulse and other early apps") {
                    StoreSwitch(older) { older = it; Prefs.showOlder = it }
                }
            }

            SectionLabel("Storage")
            GlassCard(padding = 16.dp) {
                SettingRow(Icons.Filled.History, "Install history", "Every install and update done here", onClick = onHistory)
                SoftDivider()
                SettingRow(Icons.Filled.CleaningServices, "Delete downloaded files", note.ifBlank { "Frees space used by unfinished downloads" }, onClick = {
                    val b = Installer.clearDownloads(ctx)
                    note = if (b > 0) "Freed ${Fmt.size(b)}" else "Nothing to delete"
                })
            }

            SectionLabel("App update")
            GlassCard(padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bubble(Icons.Filled.SystemUpdate, mint = true)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("SYED Store ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        val newest = self?.latest
                        SmallNote(when {
                            newest == null -> Fmt.ago(Repo.checkedAt)
                            newest.build > BuildConfig.VERSION_CODE -> "Version ${Fmt.ver(newest.build)} is ready (${Fmt.size(newest.size)})"
                            else -> "You have the newest version"
                        })
                    }
                }
                if (self != null) { Spacer(Modifier.height(12.dp)); ActionPill(self, wide = true) }
            }

            SectionLabel("About")
            GlassCard {
                Text("SYED Store installs and updates all your SYED apps from GitHub in one place. Your data in each app stays when it updates.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Spacer(Modifier.height(26.dp))
            Text("Developed by Syed MD Shad\nShad.Linux@Gmail.Com\n+8801756684429",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            TabBarSpace()
        }
    }
}
