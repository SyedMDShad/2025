package bd.shad.store

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.item
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Notices() {
    val ctx = LocalContext.current
    if (Repo.error.isNotBlank()) {
        GlassCard(Modifier.padding(bottom = 12.dp), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CloudOff, null, tint = Amber, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(Repo.error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
    if (Installer.message.isNotBlank()) {
        GlassCard(Modifier.padding(bottom = 12.dp), padding = 14.dp, onClick = { Installer.message = "" }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Info, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(Installer.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
    if (Installer.pendingConfirm != null && Installer.jobs.values.any { it == JobState.WaitingYou }) {
        GhostButton("Show the install box again", onClick = { Installer.showConfirm(ctx) }, modifier = Modifier.padding(bottom = 12.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(onOpen: (String) -> Unit, onRefresh: () -> Unit, onUpdates: () -> Unit) {
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableIntStateOf(Prefs.sort) }
    val all = Repo.visible().filter { it.app.id != SELF_ID }.let { l ->
        if (sort == 0) l.sortedByDescending { it.latest?.publishedAt ?: "" } else l.sortedBy { it.app.name.lowercase() }
    }
    val q = query.trim()
    val shown = if (q.isEmpty()) all else all.filter { it.app.name.contains(q, true) || it.app.about.contains(q, true) }
    val main = shown.filter { it.app.group != GROUP_OLDER }
    val older = shown.filter { it.app.group == GROUP_OLDER }
    val ups = Repo.updates()
    val installedCount = all.count { Repo.installed[it.app.pkg] != null }

    PullToRefreshBox(isRefreshing = Repo.refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp)) {
            item {
                LargeTitle("All apps", "SYED Store") {
                    GlassCircleButton(Icons.Filled.Refresh, "Refresh", onRefresh)
                }
            }
            item {
                val shape = RoundedCornerShape(26.dp)
                Column(Modifier.fillMaxWidth().clip(shape).background(HeroBrush).border(1.dp, Color.White.copy(alpha = 0.16f), shape).padding(20.dp)) {
                    Row {
                        Stat("${all.size}", "Apps", Modifier.weight(1f))
                        Stat("$installedCount", "On phone", Modifier.weight(1f))
                        Stat("${ups.size}", "Updates", Modifier.weight(1f), highlight = ups.isNotEmpty())
                    }
                    Spacer(Modifier.height(14.dp))
                    if (ups.isNotEmpty()) {
                        Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(16.dp)).background(MintBrush)
                            .clickable { Installer.enqueue(ctx, ups); onUpdates() }, contentAlignment = Alignment.Center) {
                            Text("Update all (${ups.size})", color = Color.White, style = MaterialTheme.typography.labelLarge)
                        }
                    } else {
                        Text(if (Repo.refreshing) "Checking GitHub for new builds…" else Fmt.ago(Repo.checkedAt) + " · everything is up to date",
                            color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(14.dp))
                GlassField(query, { query = it }, "", placeholder = "Search apps")
                Spacer(Modifier.height(12.dp))
                Segmented(listOf("Newest first", "A to Z"), sort, { sort = it; Prefs.sort = it })
                Spacer(Modifier.height(12.dp))
                Notices()
            }
            if (main.isNotEmpty()) {
                item { SectionLabel("SYED apps · ${main.size}") }
                item {
                    GlassCard(padding = 14.dp) {
                        main.forEachIndexed { i, s -> if (i > 0) SoftDivider(Modifier.padding(start = 68.dp)); AppRow(s, onOpen) }
                    }
                }
            }
            if (older.isNotEmpty() && (Prefs.showOlder || q.isNotEmpty())) {
                item { SectionLabel("Older apps · ${older.size}") }
                item {
                    GlassCard(padding = 14.dp) {
                        older.forEachIndexed { i, s -> if (i > 0) SoftDivider(Modifier.padding(start = 68.dp)); AppRow(s, onOpen) }
                    }
                }
            }
            if (shown.isEmpty()) item {
                GlassCard(Modifier.padding(top = 10.dp)) {
                    Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Text(if (q.isNotEmpty()) "No app matches \"$q\"." else if (Repo.refreshing) "Loading the app list…" else "No apps yet. Pull down to check again.",
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            item { TabBarSpace() }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier, highlight: Boolean = false) {
    Column(modifier) {
        Text(value, color = if (highlight) Color(0xFF7CF5D0) else Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(label.uppercase(), color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelMedium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdatesScreen(onOpen: (String) -> Unit, onRefresh: () -> Unit) {
    val ctx = LocalContext.current
    val ups = Repo.updates().sortedByDescending { it.latest?.publishedAt ?: "" }
    val working = Repo.visible().filter { Installer.jobs[it.app.id] != null && it !in ups }
    val recent = Repo.visible().filter { it.latest != null && it.app.id != SELF_ID }
        .filter { it !in ups && it !in working }.sortedByDescending { it.latest!!.publishedAt }
    PullToRefreshBox(isRefreshing = Repo.refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp)) {
            item {
                LargeTitle("Updates", if (Repo.refreshing) "Checking…" else Fmt.ago(Repo.checkedAt)) {
                    GlassCircleButton(Icons.Filled.Refresh, "Check now", onRefresh)
                }
                Notices()
            }
            if (ups.isNotEmpty()) {
                item {
                    PrimaryButton("Update all (${ups.size})", onClick = { Installer.enqueue(ctx, ups) }, icon = Icons.Filled.SystemUpdate)
                    if (Installer.busy) { Spacer(Modifier.height(8.dp)); GhostButton("Stop after this one", onClick = { Installer.cancelAll() }) }
                    SmallNote("Each app opens the phone's own install box. Press Update there. Your data in every app stays.",
                        Modifier.padding(top = 8.dp, start = 6.dp, end = 6.dp))
                }
                item { SectionLabel("Ready to update · ${ups.size}") }
                item { GlassCard(padding = 14.dp) { ups.forEachIndexed { i, s -> if (i > 0) SoftDivider(Modifier.padding(start = 68.dp)); AppRow(s, onOpen) } } }
            } else {
                item {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Bubble(Icons.Filled.CheckCircle, mint = true)
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text("All up to date", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                SmallNote("New builds show up here as soon as they are on GitHub.")
                            }
                        }
                    }
                }
            }
            if (working.isNotEmpty()) {
                item { SectionLabel("Installing") }
                item { GlassCard(padding = 14.dp) { working.forEachIndexed { i, s -> if (i > 0) SoftDivider(Modifier.padding(start = 68.dp)); AppRow(s, onOpen) } } }
            }
            if (recent.isNotEmpty()) {
                item { SectionLabel("Latest builds, newest first") }
                item { GlassCard(padding = 14.dp) { recent.forEachIndexed { i, s -> if (i > 0) SoftDivider(Modifier.padding(start = 68.dp)); AppRow(s, onOpen) } } }
            }
            item { TabBarSpace() }
        }
    }
}

@Composable
fun DetailScreen(id: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val s = Repo.apps.firstOrNull { it.app.id == id }
    if (s == null) { LaunchedEffect(Unit) { onBack() }; return }
    val rel = s.latest
    val inst = Repo.installed[s.app.pkg]
    var whatsNew by remember(rel?.tag) { mutableStateOf<String?>(null) }
    LaunchedEffect(rel?.tag) { whatsNew = if (rel == null) "" else Repo.whatsNew(rel) }
    val job = Installer.jobs[id]

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp)) {
        item { PageHeader("", onBack = onBack) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(s.app, 84.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.app.name, style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp), color = MaterialTheme.colorScheme.onBackground)
                    Text(if (s.app.group == GROUP_OLDER) "Older app" else "Developed by Syed MD Shad",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(18.dp))
            ActionPill(s, wide = true)
            if (inst != null && Repo.action(s) == Action.UPDATE && job == null) {
                Spacer(Modifier.height(10.dp))
                if (s.app.id != SELF_ID) GhostButton("Open", onClick = { Installer.open(ctx, s.app.pkg) })
            }
            if (job is JobState.Failed) {
                Spacer(Modifier.height(10.dp))
                SmallNote(job.msg, color = Coral)
            }
            if (inst != null && s.app.id != SELF_ID && (job == null || job is JobState.Failed)) {
                Spacer(Modifier.height(10.dp))
                GhostButton("Uninstall", onClick = { Installer.uninstall(ctx, s.app.pkg) }, icon = Icons.Filled.Delete, color = Coral)
            }
            if (s.app.note.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                GlassCard(padding = 14.dp) {
                    Text(s.app.note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            if (s.app.about.isNotBlank()) {
                SectionLabel("About")
                GlassCard { Text(s.app.about, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface) }
            }
            if (rel != null) {
                SectionLabel("What's new in ${Fmt.ver(rel.build)}")
                GlassCard {
                    val t = whatsNew
                    Text(when { t == null -> "Loading…"; t.isBlank() -> "A new build of ${s.app.name}."; else -> t },
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            SectionLabel("Information")
            GlassCard(padding = 16.dp) {
                InfoRow("Newest version", rel?.let { Fmt.ver(it.build) } ?: "Not built yet")
                if (rel != null) { InfoRow("Size", Fmt.size(rel.size)); InfoRow("Released", Fmt.date(rel.publishedAt)) }
                InfoRow("On this phone", inst?.let { it.name.ifBlank { "${it.code}" } } ?: "Not installed")
                InfoRow("Package", s.app.pkg, last = true)
            }
            TabBarSpace()
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, last: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
    if (!last) SoftDivider()
}

@Composable
fun HistoryScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val list = remember { History.load(ctx) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp)) {
        item { PageHeader("Install history", "Kept on this phone", onBack = onBack) }
        if (list.isEmpty()) item { GlassCard { Text("Nothing installed with SYED Store yet.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface) } }
        else item {
            GlassCard(padding = 16.dp) {
                list.forEachIndexed { i, h ->
                    if (i > 0) SoftDivider()
                    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(if (h.ok) Mint else Coral))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${h.name} ${h.version}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                            Text("${Fmt.day(h.at)} · ${h.note}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item { TabBarSpace() }
    }
}
