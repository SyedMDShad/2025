package bd.shad.live

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FavouritesTab(onTv: (Channel) -> Unit, onRadio: (Station) -> Unit) {
    var part by rememberSaveable { mutableStateOf("tv") }
    val tv = Store.favTv.map { f -> Catalog.channel(f.id) ?: f }
    val radio = Store.favRadio
    val lastTv = Store.recentChannels().take(10)
    val lastRadio = Store.recentStations.take(10)
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 16.dp)) {
        item {
            LargeTitle("Favourites", subtitle = "Yours")
            ChipRow(listOf("tv" to "TV · ${tv.size}", "radio" to "Radio · ${radio.size}"), part) { part = it }
        }
        if (part == "tv") {
            item { SectionLabel("Favourite channels") }
            if (tv.isEmpty()) item { EmptyNote("No favourite channels yet", "Tap the star next to a channel to keep it here.") }
            itemsIndexed(tv, key = { _, c -> "f" + c.id }) { i, c -> ChannelRow(c, i == 0, i == tv.lastIndex) { onTv(c) } }
            if (lastTv.isNotEmpty()) {
                item { SectionLabel("Last watched") }
                itemsIndexed(lastTv, key = { _, c -> "r" + c.id }) { i, c -> ChannelRow(c, i == 0, i == lastTv.lastIndex) { onTv(c) } }
            }
        } else {
            item { SectionLabel("Favourite stations") }
            if (radio.isEmpty()) item { EmptyNote("No favourite stations yet", "Tap the star next to a station to keep it here.") }
            itemsIndexed(radio, key = { _, s -> "f" + s.id }) { i, s -> StationRow(s, i == 0, i == radio.lastIndex) { onRadio(s) } }
            if (lastRadio.isNotEmpty()) {
                item { SectionLabel("Last played") }
                itemsIndexed(lastRadio, key = { _, s -> "r" + s.id }) { i, s -> StationRow(s, i == 0, i == lastRadio.lastIndex) { onRadio(s) } }
            }
        }
    }
}

@Composable
fun SettingsTab(onSports: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val upd = remember { UpdateState() }
    var listMsg by remember { mutableStateOf("") }
    var backupMsg by remember { mutableStateOf("") }
    val st = Store.settings
    LaunchedEffect(Unit) { upd.check(scope, manual = false) }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { it.write(Store.exportText().toByteArray()) } }.isSuccess
            }
            backupMsg = if (ok) "Backup saved." else "Could not save the backup."
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.getOrNull()
            }
            backupMsg = runCatching { Store.importText(text ?: error("unreadable")) }
                .fold({ n -> if (n == 0) "Everything in that backup is already here." else "Added $n favourites." },
                    { "That file isn't a backup of this app." })
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 16.dp)) {
        LargeTitle("Settings", subtitle = "Live Sports & TV")

        SectionLabel("Look")
        GlassCard {
            Text("Theme", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(10.dp))
            ChipRow(listOf("0" to "Phone setting", "1" to "Light", "2" to "Dark"), st.theme.toString()) { v ->
                Store.update { it.copy(theme = v.toInt()) }
            }
        }

        SectionLabel("Watching")
        SwitchRow(Icons.Filled.PictureInPictureAlt, "Small window when leaving", "TV keeps playing in a small floating window when you go to another app.",
            st.autoPip, true, false) { v -> Store.update { it.copy(autoPip = v) } }
        SwitchRow(Icons.Filled.Headphones, "Background TV sound", "Keep hearing a TV channel when the app is closed, like radio.",
            st.tvInBackground, false, false) { v -> Store.update { it.copy(tvInBackground = v) } }
        SwitchRow(Icons.Filled.VisibilityOff, "Show offline channels", "Also list channels that didn't stream at the last check.",
            st.showOffline, false, true) { v -> Store.update { it.copy(showOffline = v) } }

        SectionLabel("Sports")
        GroupRow(true, true, onClick = onSports) {
            Bubble(Icons.Filled.SportsSoccer, size = 38.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Sports alerts", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text("Match start, goals, wickets, result and the live score bar.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        SectionLabel("Channel list")
        GlassCard {
            Text("${Catalog.channels.size} TV channels in ${Catalog.countries.size} countries", style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface)
            val date = if (Catalog.version > 0) SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date(Catalog.version * 1000)) else "—"
            SmallNote("List from $date. It updates by itself once a day.")
            Spacer(Modifier.height(14.dp))
            GhostButton(if (Catalog.refreshing) "Updating…" else "Update channel list now", {
                scope.launch { listMsg = Catalog.refresh(ctx, force = true) }
            }, icon = Icons.Filled.Refresh)
            if (listMsg.isNotEmpty()) { Spacer(Modifier.height(8.dp)); SmallNote(listMsg) }
        }

        SectionLabel("Backup")
        GlassCard {
            Text("Favourites backup", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            SmallNote("Your favourites stay through every update. A backup file also keeps them safe if you change phones.")
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("Save backup", { export.launch("syed-live-backup.json") }, Modifier.weight(1f), icon = Icons.Filled.Save)
                GhostButton("Restore", { import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                    Modifier.weight(1f), icon = Icons.Filled.Restore)
            }
            if (backupMsg.isNotEmpty()) { Spacer(Modifier.height(8.dp)); SmallNote(backupMsg) }
            Spacer(Modifier.height(10.dp))
            GhostButton("Clear last watched", { Store.clearRecents(); backupMsg = "Last watched cleared." }, icon = Icons.Filled.History)
        }

        SectionLabel("App update")
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Bubble(Icons.Filled.SystemUpdate, size = 38.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    val rel = upd.newRelease
                    SmallNote(if (rel != null) "New version ${rel.name} is ready." else "Updates install over this app. Favourites and settings stay.")
                }
            }
            Spacer(Modifier.height(14.dp))
            val rel = upd.newRelease
            when {
                upd.progress >= 0f -> {
                    LinearProgressIndicator(progress = { upd.progress }, modifier = Modifier.fillMaxWidth(), color = Turquoise)
                    Spacer(Modifier.height(6.dp)); SmallNote("Downloading… ${(upd.progress * 100).toInt()}%")
                }
                rel != null -> PrimaryButton("Install update", { upd.install(ctx, scope) }, icon = Icons.Filled.Download)
                else -> GhostButton(if (upd.busy) "Checking…" else "Check for updates", { upd.check(scope, manual = true) }, icon = Icons.Filled.Refresh)
            }
            if (upd.msg.isNotEmpty()) { Spacer(Modifier.height(8.dp)); SmallNote(upd.msg) }
        }

        SectionLabel("About")
        GlassCard {
            SmallNote("TV channels come from iptv-org, a public list of channels that broadcasters offer free on the internet. " +
                "Radio comes from the free Radio Browser directory. Scores, fixtures and tables come from ESPN.")
        }
        DevCredit()
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, note: String, value: Boolean, first: Boolean, last: Boolean, onChange: (Boolean) -> Unit) {
    GroupRow(first, last, onClick = { onChange(!value) }) {
        Bubble(icon, size = 38.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        AccentSwitch(value, onChange, title)
    }
}
