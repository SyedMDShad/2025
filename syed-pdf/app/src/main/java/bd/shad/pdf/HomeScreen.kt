package bd.shad.pdf

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

fun Tool.icon(): ImageVector = when (this) {
    Tool.MERGE -> Icons.Filled.MergeType
    Tool.SPLIT -> Icons.Filled.CallSplit
    Tool.COMPRESS -> Icons.Filled.Compress
    Tool.LOCK -> Icons.Filled.Lock
    Tool.ORGANIZE -> Icons.Filled.GridView
    Tool.SIGN -> Icons.Filled.Draw
    Tool.TEXT -> Icons.Filled.TextFields
    Tool.SHARE -> Icons.Filled.Share
}

fun toolScreen(t: Tool, id: String): Screen = when (t) {
    Tool.SPLIT -> Screen.Split(id)
    Tool.COMPRESS -> Screen.Compress(id)
    Tool.LOCK -> Screen.Lock(id)
    Tool.ORGANIZE -> Screen.Organize(id)
    Tool.SIGN -> Screen.Sign(id)
    Tool.TEXT -> Screen.Text(id)
    else -> Screen.Viewer(id)
}

/** Matches a search to a document's name or the words read from its pages. */
fun matches(d: Doc, q: String): Boolean {
    if (q.isBlank()) return true
    val words = q.trim().lowercase().split(Regex("\\s+"))
    val hay = (d.name + " " + d.text).lowercase()
    return words.all { hay.contains(it) }
}

fun sorted(list: List<Doc>, sort: String) = when (sort) {
    "name" -> list.sortedBy { it.name.lowercase() }
    "size" -> list.sortedByDescending { it.size }
    else -> list.sortedByDescending { it.modified }
}

@Composable
fun HomeScreen(s: AppState, a: Actions) {
    val all by s.store.docs.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var sort by remember { mutableStateOf(s.store.sort) }
    val docs = remember(all, query, sort) { sorted(all.filter { it.deletedAt == 0L && matches(it, query) }, sort) }
    val count = all.count { it.deletedAt == 0L }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 40.dp)) {
        item {
            LargeTitle("SYED PDF", if (count == 1) "1 document" else "$count documents") {
                GlassCircleButton(Icons.Filled.Settings, "Settings", { s.go(Screen.Settings) })
            }
        }
        item { ScanHero(a) }
        item { SectionLabel("Tools") }
        item { ToolGrid { t -> s.go(Screen.Pick(t)) } }
        item {
            SectionLabel("Documents")
            SearchField(query, { query = it }, "Search names and text")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("new" to "Newest", "name" to "Name", "size" to "Size").forEach { (k, label) ->
                    GlassChip(label, sort == k, { sort = k; s.store.sort = k }, compact = false)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (docs.isEmpty()) item {
            if (query.isNotBlank()) EmptyNote(Icons.Filled.SearchOff, "Nothing found", "No document name or text has \"$query\".")
            else EmptyNote(Icons.Filled.DocumentScanner, "No documents yet", "Scan a paper, turn photos into a PDF, or add a PDF from your phone.")
        }
        itemsIndexed(docs, key = { _, d -> d.id }) { i, d ->
            DocRow(s, d, i == 0, i == docs.lastIndex) { s.go(Screen.Viewer(d.id)) }
        }
        if (query.isNotBlank() && docs.any { !it.name.lowercase().contains(query.trim().lowercase()) }) item {
            SmallNote("Some results were found in the text read from the pages.", Modifier.padding(top = 10.dp, start = 6.dp))
        }
    }
}

@Composable
fun ScanHero(a: Actions) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier.fillMaxWidth().shadow(if (isDark()) 0.dp else 18.dp, shape, ambientColor = Scarlet, spotColor = Scarlet)
            .clip(shape).background(AccentBrush).clickable(onClick = a.scan).padding(22.dp)
            .semantics { contentDescription = "Scan document" }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(OnAccent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.DocumentScanner, null, tint = OnAccent, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Scan document", style = MaterialTheme.typography.titleLarge, color = OnAccent)
                Text("Edges found for you, shadows cleaned", style = MaterialTheme.typography.bodyMedium, color = OnAccent.copy(alpha = 0.85f))
            }
            Icon(Icons.Filled.CameraAlt, null, tint = OnAccent, modifier = Modifier.size(26.dp))
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GhostButton("Photos to PDF", { a.photos(false) }, Modifier.weight(1f), icon = Icons.Filled.PhotoLibrary)
        GhostButton("Add PDF", a.importPdf, Modifier.weight(1f), icon = Icons.Filled.FileOpen)
    }
}

@Composable
fun ToolGrid(onTool: (Tool) -> Unit) {
    val tools = Tool.entries
    GlassCard(padding = 10.dp) {
        tools.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { t ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable { onTool(t) }.padding(vertical = 12.dp)
                            .semantics { contentDescription = t.label },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Bubble(t.icon(), size = 46.dp)
                        Spacer(Modifier.height(8.dp))
                        Text(t.label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun PickScreen(s: AppState, tool: Tool, a: Actions) {
    val all by s.store.docs.collectAsState()
    var query by remember { mutableStateOf("") }
    val docs = remember(all, query) { sorted(all.filter { it.deletedAt == 0L && matches(it, query) }, "new") }
    val chosen = remember { mutableStateListOf<String>() }
    val title = when (tool) {
        Tool.MERGE -> "Choose PDFs to join"
        Tool.SHARE -> "Choose PDFs to share"
        else -> "Choose a PDF"
    }
    val sub = when (tool) {
        Tool.MERGE -> "They join in the order you tap them"
        Tool.SPLIT -> "To cut into parts"
        Tool.COMPRESS -> "To make smaller"
        Tool.LOCK -> "To add or remove a password"
        Tool.ORGANIZE -> "To move, turn or remove pages"
        Tool.SIGN -> "To put your signature on"
        Tool.TEXT -> "To read the text from its pages"
        Tool.SHARE -> "Send them to any app"
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        PageHeader(title, sub) { s.back() }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
            item {
                SearchField(query, { query = it }, "Search")
                Spacer(Modifier.height(12.dp))
                GhostButton("Add PDF from phone", a.importPdf, icon = Icons.Filled.FileOpen)
                Spacer(Modifier.height(14.dp))
            }
            if (docs.isEmpty()) item { EmptyNote(Icons.Filled.PictureAsPdf, "No PDFs here yet", "Scan something or add a PDF from your phone.") }
            itemsIndexed(docs, key = { _, d -> d.id }) { i, d ->
                DocRow(s, d, i == 0, i == docs.lastIndex, trailing = {
                    if (tool.multi) {
                        val n = chosen.indexOf(d.id)
                        Box(
                            Modifier.size(28.dp).clip(CircleShape)
                                .background(if (n >= 0) AccentBrush else androidx.compose.ui.graphics.SolidColor(Glass.strongFill())),
                            contentAlignment = Alignment.Center
                        ) { if (n >= 0) Text("${n + 1}", color = OnAccent, style = MaterialTheme.typography.labelMedium) }
                    } else Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }) {
                    if (tool.multi) { if (d.id in chosen) chosen.remove(d.id) else chosen.add(d.id) }
                    else s.replace(toolScreen(tool, d.id))
                }
            }
        }
        if (tool.multi) {
            val need = if (tool == Tool.MERGE) 2 else 1
            PrimaryButton(
                when {
                    chosen.size < need && tool == Tool.MERGE -> "Choose at least 2"
                    tool == Tool.MERGE -> "Join ${chosen.size} PDFs"
                    else -> "Share ${chosen.size}"
                },
                {
                    if (tool == Tool.MERGE) s.replace(Screen.Merge(chosen.toList()))
                    else s.share(chosen.mapNotNull { s.store.get(it) })
                },
                enabled = chosen.size >= need, icon = tool.icon(),
                modifier = Modifier.padding(bottom = 16.dp)
            )
        }
    }
}
