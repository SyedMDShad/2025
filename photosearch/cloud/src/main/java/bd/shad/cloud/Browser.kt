package bd.shad.cloud

import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import bd.shad.skin.Skin
import bd.shad.skin.press
import bd.shad.skin.raised
import bd.shad.skin.sunk
import kotlinx.coroutines.launch

private val sorts = listOf("Name", "Newest", "Largest", "Type")

fun sortNodes(list: List<Node>, sort: Int): List<Node> {
    val files = list.filter { !it.folder }; val folders = list.filter { it.folder }.sortedBy { it.name.lowercase() }
    val f = when (sort) {
        1 -> files.sortedByDescending { it.modified }
        2 -> files.sortedByDescending { it.size }
        3 -> files.sortedWith(compareBy<Node> { it.kind.ordinal }.thenBy { it.name.lowercase() })
        else -> files.sortedBy { it.name.lowercase() }
    }
    return folders + f
}

/**
 * The file manager, shared by both sections. [top] is shown above the files (account cards and notes).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Browser(act: MainActivity, space: Space, brush: Brush, sub: String, onOpen: (String, String) -> Unit, top: @Composable () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    @Suppress("UNUSED_VARIABLE") val rev = space.rev   // redraw when the list changes
    val idx = space.snap
    var folder by rememberSaveable(space.key) { mutableStateOf("") }
    if (folder.isNotEmpty() && idx[folder] == null) folder = ""
    var query by rememberSaveable(space.key) { mutableStateOf("") }
    var searching by rememberSaveable(space.key) { mutableStateOf(false) }
    var grid by remember { mutableStateOf(Prefs.grid) }
    var sort by remember { mutableIntStateOf(Prefs.sort) }
    var sel by remember(space.key) { mutableStateOf(setOf<String>()) }
    var menuFor by remember { mutableStateOf<Node?>(null) }
    var addMenu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var newFolder by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Node?>(null) }
    var moving by remember { mutableStateOf<List<String>>(emptyList()) }
    var deleting by remember { mutableStateOf<List<String>>(emptyList()) }
    var info by remember { mutableStateOf<Node?>(null) }
    var toast by remember { mutableStateOf("") }
    var sharing by remember { mutableStateOf(false) }

    BackHandlerCompat(enabled = sel.isNotEmpty() || searching || folder.isNotEmpty()) {
        when {
            sel.isNotEmpty() -> sel = emptySet()
            searching -> { searching = false; query = "" }
            else -> folder = idx[folder]?.parent ?: ""
        }
    }

    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) { act.askNotify(); Transfers.upload(space, folder, uris); toast = "${uris.size} file(s) added to Transfers" }
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) {
            act.askNotify()
            val target = folder
            scope.launch {
                val n = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { uploadTree(ctx, space, target, tree) }
                toast = "$n file(s) added to Transfers"
            }
        }
    }

    val list = remember(rev, folder, query, searching, sort) {
        if (searching && query.isNotBlank()) sortNodes(idx.search(query), sort) else sortNodes(idx.children(folder), sort)
    }
    val path = remember(rev, folder) { idx.path(folder) }

    Column(Modifier.fillMaxSize()) {
        if (sel.isNotEmpty()) {
            SelectionBar(sel.size, onClose = { sel = emptySet() }, onAll = { sel = list.map { it.id }.toSet() },
                onSave = { act.askNotify(); Transfers.save(space, sel.toList()); toast = "Saving to Download/SYED Cloud"; sel = emptySet() },
                onMove = { moving = sel.toList() }, onDelete = { deleting = sel.toList() },
                onRename = if (sel.size == 1) ({ renaming = idx[sel.first()] }) else null)
        } else if (searching) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIcon(Icons.Filled.ArrowBack, "Close search", { searching = false; query = "" })
                Spacer(Modifier.width(8.dp))
                Field(query, { query = it }, "Search all files", Modifier.weight(1f))
            }
        } else {
            Title(space.title, sub) {
                RoundIcon(Icons.Filled.Search, "Search", { searching = true })
                Spacer(Modifier.width(6.dp))
                Box {
                    RoundIcon(Icons.Filled.Sort, "Sort", { sortMenu = true })
                    DropdownMenu(sortMenu, { sortMenu = false }) {
                        sorts.forEachIndexed { i, s ->
                            DropdownMenuItem({ Text(s) }, { sort = i; Prefs.sort = i; sortMenu = false },
                                trailingIcon = { if (i == sort) Icon(Icons.Filled.Check, null) })
                        }
                    }
                }
                Spacer(Modifier.width(6.dp))
                RoundIcon(if (grid) Icons.Filled.ViewList else Icons.Filled.GridView, if (grid) "List view" else "Grid view", { grid = !grid; Prefs.grid = grid })
            }
        }
        if (!searching && sel.isEmpty()) Crumbs(path) { folder = it }
        if (space.syncNote.isNotBlank()) Note(space.syncNote, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), color = Amber)

        Box(Modifier.weight(1f)) {
            val onClick: (Node) -> Unit = { n ->
                if (sel.isNotEmpty()) sel = if (n.id in sel) sel - n.id else sel + n.id
                else if (n.folder) { folder = n.id; searching = false; query = "" }
                else onOpen(space.key, n.id)
            }
            val onLong: (Node) -> Unit = { n -> sel = if (n.id in sel) sel - n.id else sel + n.id }
            if (grid) {
                LazyVerticalGrid(GridCells.Adaptive(108.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (folder.isEmpty() && !searching) item(span = { GridItemSpan(maxLineSpan) }) { top() }
                    items(list, key = { it.id }) { n ->
                        GridCell(idx, n, n.id in sel, Modifier.combinedClickable(onClick = { onClick(n) }, onLongClick = { onLong(n) }))
                    }
                    if (list.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Empty(searching) }
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                    if (folder.isEmpty() && !searching) item { top() }
                    items(list, key = { it.id }) { n ->
                        ListRow(idx, n, n.id in sel, searching, Modifier.combinedClickable(onClick = { onClick(n) }, onLongClick = { onLong(n) })) { menuFor = n }
                    }
                    if (list.isEmpty()) item { Empty(searching) }
                }
            }
            if (sel.isEmpty() && !searching) {
                Box(Modifier.align(Alignment.BottomEnd).padding(18.dp)) {
                    val s = Skin.now
                    Box((if (s != null) Modifier.size(60.dp).raised(s, 30.dp, 5.dp, s.fill).clip(CircleShape) else Modifier.size(60.dp).clip(RoundedCornerShape(20.dp)).background(brush)).clickable { addMenu = true }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Add, "Add", tint = OnBrush, modifier = Modifier.size(30.dp))
                    }
                    DropdownMenu(addMenu, { addMenu = false }) {
                        DropdownMenuItem({ Text("Upload files") }, { addMenu = false; AutoLock.hold = true; pickFiles.launch(arrayOf("*/*")) }, leadingIcon = { Icon(Icons.Filled.UploadFile, null) })
                        DropdownMenuItem({ Text("Upload a folder") }, { addMenu = false; AutoLock.hold = true; pickFolder.launch(null) }, leadingIcon = { Icon(Icons.Filled.DriveFolderUpload, null) })
                        DropdownMenuItem({ Text("New folder") }, { addMenu = false; newFolder = true }, leadingIcon = { Icon(Icons.Filled.CreateNewFolder, null) })
                    }
                }
            }
            if (toast.isNotEmpty()) {
                LaunchedEffect(toast) { kotlinx.coroutines.delay(2600); toast = "" }
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 90.dp).clip(RoundedCornerShape(14.dp)).background(cs.inverseSurface).padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(toast, color = cs.inverseOnSurface)
                }
            }
        }
    }

    menuFor?.let { n ->
        ItemSheet(n, onDismiss = { menuFor = null }, onOpen = { menuFor = null; if (n.folder) folder = n.id else onOpen(space.key, n.id) },
            onSave = { menuFor = null; act.askNotify(); Transfers.save(space, listOf(n.id)); toast = "Saving to Download/SYED Cloud" },
            onShare = if (!n.folder) ({ menuFor = null; sharing = true; scope.launch { toast = shareNode(ctx, space, n) ?: ""; sharing = false } }) else null,
            onRename = { menuFor = null; renaming = n }, onMove = { menuFor = null; moving = listOf(n.id) },
            onDelete = { menuFor = null; deleting = listOf(n.id) }, onInfo = { menuFor = null; info = n })
    }
    if (sharing) Dialog("Getting the file ready", {}, "", {}, dismiss = "") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
    if (newFolder) NameDialog("New folder", "", "Create", { newFolder = false }) { space.newFolder(folder, it); newFolder = false }
    renaming?.let { n -> NameDialog("Rename", n.name, "Rename", { renaming = null }) { space.rename(n.id, it); renaming = null; sel = emptySet() } }
    if (moving.isNotEmpty()) MoveDialog(space, moving, { moving = emptyList() }) { to ->
        val c = space.move(moving, to); toast = if (c == moving.size) "Moved" else "Moved $c of ${moving.size}"; moving = emptyList(); sel = emptySet()
    }
    if (deleting.isNotEmpty()) {
        val n = deleting.size
        Dialog("Delete ${if (n == 1) "\"" + (idx[deleting.first()]?.name ?: "") + "\"" else "$n items"}?", { deleting = emptyList() }, "Delete", {
            space.delete(deleting); deleting = emptyList(); sel = emptySet(); toast = "Deleted"
        }, danger = true) {
            Text("This removes it from ${space.title} for good. Folders are deleted with everything inside.", color = cs.onSurfaceVariant)
        }
    }
    info?.let { n -> InfoDialog(space, n) { info = null } }
}

@Composable
fun BackHandlerCompat(enabled: Boolean, onBack: () -> Unit) = androidx.activity.compose.BackHandler(enabled, onBack)

@Composable
private fun Empty(searching: Boolean) {
    if (searching) EmptyState(Icons.Filled.SearchOff, "Nothing found", "Try another word.")
    else EmptyState(Icons.Filled.CloudUpload, "Nothing here yet", "Press + to upload files or make a folder.")
}

@Composable
private fun Crumbs(path: List<Node>, go: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        val all = listOf<Pair<String, String>>("" to "Home") + path.map { it.id to it.name }
        all.forEachIndexed { i, (id, name) ->
            val last = i == all.lastIndex
            Text(name, Modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = !last) { go(id) }.padding(horizontal = 8.dp, vertical = 6.dp),
                color = if (last) cs.onBackground else cs.primary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            if (!last) Icon(Icons.Filled.ChevronRight, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
fun KindTile(k: Kind, size: Int = 44, box: Boolean = false) {
    Skin.now?.let { s -> Box(Modifier.size(size.dp).then(if (box) Modifier.raised(s, 20.dp, 4.dp) else Modifier.sunk(s, (size * 0.32).dp, 3.dp)), contentAlignment = Alignment.Center) { Icon(kindIcon(k), null, tint = kindColor(k), modifier = Modifier.size((size * 0.5).dp)) }; return }
    val c = kindColor(k)
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.32).dp)).background(c.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Icon(kindIcon(k), null, tint = c, modifier = Modifier.size((size * 0.52).dp))
    }
}

fun subtitle(idx: CloudIndex, n: Node, withPath: Boolean = false): String {
    val main = if (n.folder) { val c = idx.children(n.id).size; if (c == 1) "1 item" else "$c items" } else Fmt.size(n.size) + " · " + When.short(n.modified)
    if (!withPath) return main
    val p = idx.path(n.parent).joinToString(" / ") { it.name }.ifEmpty { "Home" }
    return "$main · $p"
}

@Composable
private fun ListRow(idx: CloudIndex, n: Node, selected: Boolean, withPath: Boolean, modifier: Modifier, onMore: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp).clip(RoundedCornerShape(16.dp))
            .background(if (selected) cs.primary.copy(alpha = 0.16f) else Color.Transparent).then(modifier).padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(cs.primary), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Check, null, tint = cs.onPrimary)
        } else KindTile(n.kind)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(n.name, style = MaterialTheme.typography.bodyLarge, color = cs.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle(idx, n, withPath), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onMore) { Icon(Icons.Filled.MoreVert, "More for ${n.name}", tint = cs.onSurfaceVariant) }
    }
}

@Composable
private fun GridCell(idx: CloudIndex, n: Node, selected: Boolean, modifier: Modifier) {
    // the box style: a raised box, the name under it
    Skin.now?.let { s ->
        Column(Modifier.clip(RoundedCornerShape(20.dp)).then(if (selected) Modifier.sunk(s, 20.dp, 4.dp) else Modifier).then(modifier).padding(vertical = 14.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            KindTile(n.kind, 64, true)
            Spacer(Modifier.height(8.dp))
            Text(n.name, style = MaterialTheme.typography.bodySmall, color = if (selected) s.accent else s.text, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text(if (n.folder) subtitle(idx, n) else Fmt.size(n.size), style = MaterialTheme.typography.labelMedium, color = s.muted, maxLines = 1)
        }
        return
    }
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.clip(shape).background(if (selected) cs.primary.copy(alpha = 0.18f) else cs.onBackground.copy(alpha = 0.05f))
            .border(1.dp, if (selected) cs.primary else Color.Transparent, shape).then(modifier).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        KindTile(n.kind, 52)
        Spacer(Modifier.height(8.dp))
        Text(n.name, style = MaterialTheme.typography.bodySmall, color = cs.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
        Text(if (n.folder) subtitle(idx, n) else Fmt.size(n.size), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun SelectionBar(count: Int, onClose: () -> Unit, onAll: () -> Unit, onSave: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit, onRename: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIcon(Icons.Filled.Close, "Cancel selection", onClose)
        Spacer(Modifier.width(10.dp))
        Text("$count selected", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = cs.onBackground)
        IconButton(onAll) { Icon(Icons.Filled.SelectAll, "Select all") }
        if (onRename != null) IconButton(onRename) { Icon(Icons.Filled.Edit, "Rename") }
        IconButton(onSave) { Icon(Icons.Filled.Download, "Save to phone") }
        IconButton(onMove) { Icon(Icons.Filled.DriveFileMove, "Move") }
        IconButton(onDelete) { Icon(Icons.Filled.Delete, "Delete", tint = Danger) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ItemSheet(n: Node, onDismiss: () -> Unit, onOpen: () -> Unit, onSave: () -> Unit, onShare: (() -> Unit)?, onRename: () -> Unit,
                      onMove: () -> Unit, onDelete: () -> Unit, onInfo: () -> Unit) {
    ModalBottomSheet(onDismiss, containerColor = cs.surface) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            KindTile(n.kind); Spacer(Modifier.width(12.dp))
            Text(n.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(6.dp))
        if (Skin.now != null) {
            val l = listOfNotNull(Act(Icons.Filled.OpenInNew, "Open", cs.primary, onOpen), Act(Icons.Filled.Download, "Save to phone", Skin.now!!.c2, onSave), onShare?.let { Act(Icons.Filled.Share, "Share", Skin.now!!.c2, it) }, Act(Icons.Filled.Edit, "Rename", cs.primary, onRename),
                Act(Icons.Filled.DriveFileMove, "Move", Skin.now!!.c4, onMove), Act(Icons.Filled.Info, "Details", Skin.now!!.muted, onInfo), Act(Icons.Filled.Delete, "Delete", Danger, onDelete))
            Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 20.dp)) { l.chunked(3).forEach { r -> Row(Modifier.fillMaxWidth()) { r.forEach { ActBox(it, Modifier.weight(1f)) }; repeat(3 - r.size) { Spacer(Modifier.weight(1f)) } } } }
            return@ModalBottomSheet
        }
        SheetRow(Icons.Filled.OpenInNew, "Open", onOpen)
        SheetRow(Icons.Filled.Download, "Save to phone", onSave)
        if (onShare != null) SheetRow(Icons.Filled.Share, "Share", onShare)
        SheetRow(Icons.Filled.Edit, "Rename", onRename)
        SheetRow(Icons.Filled.DriveFileMove, "Move", onMove)
        SheetRow(Icons.Filled.Info, "Details", onInfo)
        SheetRow(Icons.Filled.Delete, "Delete", onDelete, Danger)
        Spacer(Modifier.height(24.dp))
    }
}

private class Act(val icon: androidx.compose.ui.graphics.vector.ImageVector, val name: String, val col: Color, val go: () -> Unit)
/** a box of a sheet, the same as everywhere in Gallery */
@Composable
private fun ActBox(x: Act, modifier: Modifier) { val s = Skin.now ?: return
    Column(modifier.press(act = x.go).padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).raised(s, 20.dp, 4.dp), contentAlignment = Alignment.Center) { Icon(x.icon, null, tint = x.col, modifier = Modifier.size(28.dp)) }
        Spacer(Modifier.height(7.dp)); Text(x.name, style = MaterialTheme.typography.labelMedium, color = s.text)
    }
}

@Composable
private fun SheetRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit, tint: Color = cs.onSurface) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint); Spacer(Modifier.width(16.dp)); Text(text, color = tint, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun NameDialog(title: String, start: String, ok: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var t by remember { mutableStateOf(start) }
    val bad = t.isBlank() || t.contains('/')
    Dialog(title, onDismiss, ok, { onOk(t.trim()) }, confirmEnabled = !bad) {
        Field(t, { t = it }, "Name")
        if (t.contains('/')) Note("A name can't have /", color = Danger)
    }
}

@Composable
private fun MoveDialog(space: Space, ids: List<String>, onDismiss: () -> Unit, onMove: (String) -> Unit) {
    val idx = space.snap
    var at by remember { mutableStateOf("") }
    val folders = idx.children(at).filter { it.folder && it.id !in ids }.sortedBy { it.name.lowercase() }
    Dialog("Move to", onDismiss, "Move here", { onMove(at) }) {
        Text(listOf("Home").plus(idx.path(at).map { it.name }).joinToString(" / "), style = MaterialTheme.typography.labelLarge, color = cs.primary)
        Column(Modifier.heightIn(max = 320.dp).verticalScrollCompat()) {
            if (at.isNotEmpty()) Row(Modifier.fillMaxWidth().clickable { at = idx[at]?.parent ?: "" }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.ArrowUpward, null); Spacer(Modifier.width(12.dp)); Text("Up one level")
            }
            folders.forEach { f ->
                Row(Modifier.fillMaxWidth().clickable { at = f.id }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    KindTile(Kind.FOLDER, 32); Spacer(Modifier.width(12.dp)); Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (folders.isEmpty()) Note("No folders here.")
        }
    }
}

@Composable
fun Modifier.verticalScrollCompat(): Modifier = this.then(Modifier.verticalScroll(rememberScrollState()))

@Composable
private fun InfoDialog(space: Space, n: Node, onDismiss: () -> Unit) {
    val idx = space.snap
    Dialog(n.name, onDismiss, "Close", onDismiss, dismiss = "") {
        @Composable fun line(k: String, v: String) = Row { Text(k, Modifier.width(96.dp), color = cs.onSurfaceVariant); Text(v, color = cs.onSurface) }
        line("Type", if (n.folder) "Folder" else n.kind.label.removeSuffix("s"))
        if (n.folder) line("Inside", subtitle(idx, n))
        else {
            line("Size", Fmt.size(n.size) + " (${"%,d".format(n.size)} bytes)")
            line("Pieces", n.parts.size.toString())
            line("Locked", if (n.enc) "Yes, AES-256" else "No (plain copy)")
            if (space.key.endsWith("gd")) line("Kept on", n.parts.map { p -> space.store(p.store)?.label ?: p.store }.distinct().joinToString(", "))
        }
        line("Where", idx.path(n.parent).joinToString(" / ") { it.name }.ifEmpty { "Home" })
        line("Added", When.full(n.created))
        if (n.origin.isNotBlank()) line("From", "Auto backup")
    }
}

/** Uploads a phone folder with its sub folders. Returns how many files were added. */
fun uploadTree(ctx: android.content.Context, space: Space, parent: String, tree: Uri): Int {
    val top = Backup.folderName(ctx, tree)
    var n = 0
    val stack = ArrayDeque<Pair<String, List<String>>>().apply { add(DocumentsContract.getTreeDocumentId(tree) to listOf(top)) }
    val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE)
    while (stack.isNotEmpty()) {
        val (doc, path) = stack.removeLast()
        val files = ArrayList<Uri>()
        runCatching {
            ctx.contentResolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, doc), cols, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0); val name = c.getString(1) ?: ""
                    if (c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) stack.add(id to path + name)
                    else if (name.isNotEmpty()) files.add(DocumentsContract.buildDocumentUriUsingTree(tree, id))
                }
            }
        }
        if (files.isNotEmpty()) {
            var target = ""
            space.edit(false) { target = it.ensurePath(parent, path) }
            Transfers.upload(space, target, files); n += files.size
        } else if (path.size == 1) space.edit(false) { it.ensurePath(parent, path) }
    }
    space.schedulePush()
    return n
}
