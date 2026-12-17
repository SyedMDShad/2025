package bd.shad.fatwa

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SUGGEST = listOf("নামাযে ভুল", "যাকাতের নিসাব", "রোযা ভঙ্গের কারণ", "মোবাইল ব্যাংকিং", "তালাক", "কুরবানীর গোশত")

@Composable
fun SearchScreen(s: SearchState, onOpen: (String, String) -> Unit, onUpdate: () -> Unit, update: UpdateState) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    fun go(q: String) { focus.clearFocus(); s.run(scope, q) }

    val shown = remember(s.hits, s.filter) { if (s.filter == "all") s.hits else s.hits.filter { it.sourceId == s.filter } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp)) {
        item { LargeTitle("SYED Fatwa", "Bangla fatwa search") }
        item {
            SearchBox(s.text, { s.text = it }, onGo = { go(s.text) }, onClear = { s.clear() })
            Spacer(Modifier.height(10.dp))
        }
        if (update.newRelease != null) item {
            GlassCard(onClick = onUpdate, padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bubble(Icons.Filled.SystemUpdate, size = 34.dp); Spacer(Modifier.width(12.dp))
                    Text("A new version of SYED Fatwa is ready. Tap to update.", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        if (s.searched.isEmpty()) {
            item { SectionLabel("Try") }
            item { ChipFlow(SUGGEST) { go(it) } }
            if (Store.searches.isNotEmpty()) {
                item { SectionLabel("Recent searches") }
                item { ChipFlow(Store.searches.take(12)) { go(it) } }
            }
            item { SectionLabel("Searching in") }
            item { SourcesCard() }
            if ("mb" in Store.enabled) item {
                SmallNote("Muslim Bangla: ${MbIndex.count} masail titles on this phone for search. More are added while the app is open.",
                    Modifier.padding(horizontal = 6.dp, vertical = 8.dp))
            }
            item { Spacer(Modifier.height(12.dp)); MuftiNote() }
        } else {
            if (s.hits.isNotEmpty() && Store.activeSources().size > 1) item {
                val opts = listOf("all") + Store.activeSources().map { it.id }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    opts.forEach { id ->
                        val label = if (id == "all") "All" else Sources.byId(id)?.name?.substringBefore(' ') ?: id
                        GlassChip(label, s.filter == id, { s.filter = id })
                    }
                }
            }
            if (s.running) item {
                Row(Modifier.fillMaxWidth().padding(vertical = 26.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text("Searching the fatwa websites…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (!s.running && s.hits.isNotEmpty()) item { SectionLabel("${shown.size} answers for “${s.searched}”") }
            items(shown, key = { "h" + it.url }) { h ->
                HitRow(h) { onOpen(h.url, h.title) }
                Spacer(Modifier.height(10.dp))
            }
            if (s.offline.isNotEmpty()) {
                item { SectionLabel("On this phone") }
                items(s.offline, key = { "o" + it.url }) { e ->
                    EntryRow(e, offlineMark = true) { onOpen(e.url, e.title) }
                    Spacer(Modifier.height(10.dp))
                }
            }
            if (!s.running && s.hits.isEmpty()) item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Bubble(Icons.Filled.CloudOff, size = 34.dp, sand = true); Spacer(Modifier.width(12.dp))
                        Text("No answers found", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    SmallNote("Try other Bangla words, a shorter search, or another spelling (for example নামায / নামাজ).")
                    Spacer(Modifier.height(12.dp))
                    GhostButton("Search again", { go(s.searched) }, icon = Icons.Filled.Refresh)
                }
            }
            if (!s.running) s.notes.forEach { n -> item { SmallNote(n, Modifier.padding(start = 6.dp, top = 6.dp)) } }
        }
        item { TabBarSpace() }
    }
}

@Composable
fun SearchBox(value: String, onChange: (String) -> Unit, onGo: () -> Unit, onClear: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape)
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
            if (value.isEmpty()) Text("Search a question in Bangla", style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), maxLines = 1)
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onGo() }),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Search box" }
            )
        }
        if (value.isNotEmpty()) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(50)).clickable(onClick = onClear).semantics { contentDescription = "Clear" },
                contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
        Box(
            Modifier.clip(RoundedCornerShape(15.dp)).background(AccentBrushH).clickable(onClick = onGo)
                .padding(horizontal = 16.dp, vertical = 11.dp).semantics { contentDescription = "Search" }
        ) { Text("Search", color = OnAccent, style = MaterialTheme.typography.labelLarge) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipFlow(items: List<String>, onClick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { GlassChip(it, false, { onClick(it) }) }
    }
}

@Composable
fun SourceTag(sourceId: String) {
    val src = Sources.byId(sourceId)
    val name = src?.name ?: "Web page"
    val shape = RoundedCornerShape(50)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.clip(shape).background(if (src?.hanafi == true) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
            else MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)).padding(horizontal = 9.dp, vertical = 3.dp)) {
            Text(name, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (src?.hanafi == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary, maxLines = 1)
        }
        if (src != null) {
            Spacer(Modifier.width(6.dp))
            Text(if (src.hanafi) "Hanafi" else "Not Hanafi", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun HitRow(h: Hit, onClick: () -> Unit) {
    GlassCard(onClick = onClick, padding = 16.dp) {
        SourceTag(h.sourceId)
        Spacer(Modifier.height(8.dp))
        Text(h.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
            maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (h.snippet.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(h.snippet, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (Store.hasOffline(h.url)) {
            Spacer(Modifier.height(6.dp))
            SmallNote("Saved on this phone", color = MaterialTheme.colorScheme.primary)
        }
    }
}

private val dateFmt = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH)
fun fmtTime(t: Long): String = if (t <= 0) "" else dateFmt.format(Date(t))

@Composable
fun EntryRow(e: Entry, offlineMark: Boolean = false, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    GlassCard(onClick = onClick, padding = 16.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                SourceTag(e.sourceId)
                Spacer(Modifier.height(8.dp))
                Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                SmallNote(if (offlineMark) "Saved on this phone · opens without internet" else fmtTime(e.time))
            }
            if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
        }
    }
}

@Composable
fun SourcesCard() {
    GlassCard(padding = 16.dp) {
        Store.activeSources().forEachIndexed { i, src ->
            if (i > 0) { SoftDivider(Modifier.padding(vertical = 10.dp)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Bubble(Icons.Filled.Verified, size = 32.dp, sand = !src.hanafi)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(src.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                    SmallNote(src.by)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        SmallNote("Answers are read live from these websites and always shown with a link to the original. Change the list in Settings.")
    }
}

@Composable
fun MuftiNote(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.secondary.copy(alpha = if (isDark()) 0.14f else 0.12f))
            .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f), shape).padding(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(Icons.Filled.Info, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text("These answers are general guidance from their scholars. For a ruling about your own situation, ask a trusted local mufti.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun BrowseScreen(latest: LatestState, onOpen: (String, String) -> Unit, onCategory: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    LaunchedEffect(Unit) { if (latest.hits.isEmpty() && !latest.loading) latest.more(scope) }
    val nearEnd by remember { derivedStateOf { val i = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0; i >= list.layoutInfo.totalItemsCount - 3 } }
    LaunchedEffect(nearEnd) { if (nearEnd && latest.hits.isNotEmpty()) latest.more(scope) }

    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(horizontal = 18.dp)) {
        item { LargeTitle("Browse", "Topics and newest answers") }
        item { SectionLabel("Topics") }
        item { CategoryGrid(onCategory) }
        item {
            SectionLabel("Newest from Muslim Bangla") {
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(50)).clickable { latest.reload(scope) }.semantics { contentDescription = "Reload newest" },
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Refresh, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
            }
        }
        items(latest.hits, key = { "l" + it.url }) { h ->
            HitRow(h) { onOpen(h.url, h.title) }
            Spacer(Modifier.height(10.dp))
        }
        if (latest.loading) item {
            Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = MaterialTheme.colorScheme.primary)
            }
        }
        if (latest.failed && !latest.loading) item {
            GlassCard {
                Text("Could not load the newest answers", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                SmallNote("Check the internet, then try again. Topics and search still work.")
                Spacer(Modifier.height(12.dp))
                GhostButton("Try again", { latest.reload(scope) }, icon = Icons.Filled.Refresh)
            }
        }
        item { TabBarSpace() }
    }
}

@Composable
fun CategoryGrid(onCategory: (String) -> Unit) {
    val rows = Categories.ALL.chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                r.forEach { c ->
                    GlassCard(Modifier.weight(1f), padding = 14.dp, onClick = { onCategory(c.query) }) {
                        Text(c.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        Text(c.bangla, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
                if (r.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
