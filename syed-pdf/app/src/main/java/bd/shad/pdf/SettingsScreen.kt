package bd.shad.pdf

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(s: AppState) {
    val st = s.store
    var smart by remember { mutableStateOf(st.smartScanner) }
    var size by remember { mutableStateOf(st.pageSize) }
    var quality by remember { mutableStateOf(st.quality) }
    var filter by remember { mutableStateOf(st.defaultFilter) }
    var lang by remember { mutableStateOf(st.ocrLang) }
    val docs by st.docs.collectAsState()
    val trashCount = docs.count { it.deletedAt > 0L }
    val used = remember(docs) { st.usedBytes() }
    val u = s.update
    LaunchedEffect(Unit) { if (u.newRelease == null && !u.busy) u.check(s.scope, false) }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).verticalScroll(rememberScrollState())) {
        PageHeader("Settings", "") { s.back() }

        SectionLabel("Scanning")
        GroupRow(true, false) {
            Bubble(Icons.Filled.DocumentScanner)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                BoldLabel("Smart scanner")
                SmallNote("Finds the paper edges live in the camera. Turn off to use the plain camera.")
            }
            AccentSwitch(smart, { smart = it; st.smartScanner = it }, "Smart scanner")
        }
        GroupRow(false, true) {
            Column(Modifier.fillMaxWidth()) {
                BoldLabel("Cleaning for new scans")
                Spacer(Modifier.height(10.dp))
                ChoiceRow(Filter.entries.map { it.name to it.label }, filter) { filter = it; st.defaultFilter = it }
            }
        }

        SectionLabel("New PDFs")
        GroupRow(true, false) {
            Column(Modifier.fillMaxWidth()) {
                BoldLabel("Page size")
                Spacer(Modifier.height(10.dp))
                ChoiceRow(listOf("A4" to "A4", "Letter" to "Letter", "Fit" to "Same as photo"), size) { size = it; st.pageSize = it }
            }
        }
        GroupRow(false, true) {
            Column(Modifier.fillMaxWidth()) {
                BoldLabel("Picture quality")
                Spacer(Modifier.height(10.dp))
                ChoiceRow(listOf("High" to "High", "Standard" to "Smaller file"), quality) { quality = it; st.quality = it }
            }
        }

        SectionLabel("Reading text")
        GroupRow(true, true) {
            Column(Modifier.fillMaxWidth()) {
                BoldLabel("Language on the pages")
                Spacer(Modifier.height(10.dp))
                ChoiceRow(listOf("ben+eng" to "Bangla + English", "eng" to "English only"), lang) { lang = it; st.ocrLang = it }
                Spacer(Modifier.height(8.dp))
                SmallNote("Works without internet.")
            }
        }

        SectionLabel("Your files")
        GroupRow(true, false) {
            Bubble(Icons.Filled.Folder)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                BoldLabel("${docs.count { it.deletedAt == 0L }} PDFs")
                SmallNote("${sizeText(used)} on this phone. Kept safe through every update.")
            }
        }
        GroupRow(false, true, onClick = { s.go(Screen.Trash) }) {
            Bubble(Icons.Filled.Delete)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                BoldLabel("Recently deleted")
                SmallNote(if (trashCount == 0) "Empty" else "$trashCount PDFs. Bring them back or delete them for good.")
            }
            Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        SectionLabel("App update")
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Bubble(Icons.Filled.SystemUpdate, filled = true)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    BoldLabel("SYED PDF ${BuildConfig.VERSION_NAME}")
                    val rel = u.newRelease
                    SmallNote(when {
                        rel != null -> "New version 1.0.${rel.build} is ready (${sizeText(rel.size)})"
                        u.busy -> "Checking for updates"
                        else -> "Your files stay when you update."
                    })
                }
            }
            if (u.progress in 0f..1f) {
                Spacer(Modifier.height(14.dp))
                LinearProgressIndicator(progress = { u.progress }, color = Scarlet, trackColor = Scarlet.copy(alpha = 0.18f),
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape))
            }
            if (u.msg.isNotBlank()) SmallNote(u.msg, Modifier.padding(top = 10.dp))
            Spacer(Modifier.height(14.dp))
            if (u.newRelease != null) PrimaryButton("Download and install", { u.install(s.ctx, s.scope) }, enabled = u.progress < 0f, icon = Icons.Filled.Download)
            else GhostButton("Check for updates", { u.check(s.scope, true) }, icon = Icons.Filled.Refresh)
        }

        DevCredit(Modifier.padding(bottom = 20.dp))
    }
}

@Composable
fun TrashScreen(s: AppState) {
    val all by s.store.docs.collectAsState()
    val list = remember(all) { s.store.trashed() }
    var forever by remember { mutableStateOf<Doc?>(null) }
    var emptyAll by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        PageHeader("Recently deleted", "Kept until you delete them for good") { s.back() }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
            if (list.isEmpty()) item { EmptyNote(Icons.Filled.DeleteOutline, "Nothing here", "PDFs you delete wait here, so you can bring them back.") }
            itemsIndexed(list, key = { _, d -> d.id }) { i, d ->
                DocRow(s, d, i == 0, i == list.lastIndex, trailing = {
                    TextButton({ s.store.restore(d.id); s.toast = "Brought back" }, Modifier.semantics { contentDescription = "Restore ${d.name}" }) {
                        Text("Restore")
                    }
                    SmallIcon(Icons.Filled.DeleteForever, "Delete for good", true) { forever = d }
                }) {}
            }
        }
        if (list.isNotEmpty()) GhostButton("Delete all for good", { emptyAll = true }, Modifier.padding(bottom = 14.dp), icon = Icons.Filled.DeleteForever)
    }
    forever?.let { d ->
        ConfirmDialog("Delete for good?", "\"${d.name}\" will be gone and cannot come back.", "Delete", true, { forever = null }) {
            s.store.deleteForever(d.id); forever = null
        }
    }
    if (emptyAll) ConfirmDialog("Delete all for good?", "${list.size} PDFs will be gone and cannot come back.", "Delete all", true, { emptyAll = false }) {
        list.forEach { s.store.deleteForever(it.id) }; emptyAll = false
    }
}
