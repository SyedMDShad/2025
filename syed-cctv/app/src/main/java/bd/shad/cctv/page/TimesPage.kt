package bd.shad.cctv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun NotesScreen() {
    val ctx = LocalContext.current
    var edit by remember { mutableStateOf<TimeNote?>(null) }
    var adding by remember { mutableStateOf(false) }
    val all = Notes.list.toList()
    PageColumn {
        TopBar("Saved times", sub = if (all.isEmpty()) "Times to download later" else "${Notes.pending().size} waiting to download",
            onBack = { Nav.back() }) {
            RoundIcon(Icons.Rounded.Add, "Add a time", { adding = true }, tint = Lime)
        }
        val waiting = Notes.pending()
        var dest by remember { mutableStateOf(Drive.defaultDest(ctx)) }
        if (waiting.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 16.dp)) { DestPick(dest) { dest = it; Drive.setDefaultDest(ctx, it) } }
            Gap(10)
            SignalButton("Download all ${waiting.size}", Modifier.fillMaxWidth().padding(horizontal = 16.dp), icon = Icons.Rounded.CloudDownload) {
                waiting.forEach { Notes.download(ctx, it) }
            }
            Gap(12)
        }
        if (all.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    InfoLine("Add the times you want: pick the recorder, camera, day and minutes. They wait here until you tap Download.")
                    Gap(16)
                    SignalButton("Add a time", icon = Icons.Rounded.Add) { adding = true }
                }
            }
            return@PageColumn
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(all, key = { it.id }) { n -> NoteCard(n, { edit = n }) }
        }
    }
    if (adding) NoteEditor(null) { adding = false }
    edit?.let { n -> NoteEditor(n) { edit = null } }
}

@Composable
private fun NoteCard(n: TimeNote, onEdit: () -> Unit) {
    val ctx = LocalContext.current
    val site = Store.site(n.serial)
    val st = Notes.status(n)
    if (st == "Done" && !n.done) SideEffect { Notes.put(n.copy(done = true)) }
    Glass(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${site?.name ?: "Recorder"} · ${site?.camName(n.ch) ?: "Camera ${n.ch}"}", color = Ink, fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${DAY.format(n.fromT)} · ${HM.format(n.fromT)} to ${HM.format(n.toT)}", color = InkSoft, fontSize = 13.sp)
                if (n.word.isNotBlank()) Text(n.word, color = Cyan, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Chip(st, when (st) { "Done" -> Lime; "Failed" -> LiveRed; "Downloading" -> Cyan; "Pending" -> Amber; else -> InkDim })
        }
        Gap(10)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (st) {
                "Pending", "Failed" -> GhostButton(if (st == "Failed") "Try again" else "Download", Modifier.weight(1f), Icons.Rounded.CloudDownload, color = Lime) {
                    Notes.download(ctx, n)
                }
                "Done" -> GhostButton("Open downloads", Modifier.weight(1f), Icons.Rounded.CloudDownload) { Nav.go(Page.Downloads) }
                else -> GhostButton("See progress", Modifier.weight(1f), Icons.Rounded.CloudDownload) { Nav.go(Page.Downloads) }
            }
            GhostButton("Edit", Modifier.weight(0.7f), Icons.Rounded.Edit, color = InkSoft) { onEdit() }
            RoundIcon(Icons.Rounded.Delete, "Delete", { Notes.remove(n.id) }, tint = InkSoft, size = 46)
        }
    }
}
