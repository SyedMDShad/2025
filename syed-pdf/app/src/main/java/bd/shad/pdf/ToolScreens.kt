package bd.shad.pdf

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// ====================================================================== shared bits

/** A new file was made: show it and say so. */
suspend fun AppState.openNew(doc: Doc, message: String) = withContext(Dispatchers.Main) {
    replace(Screen.Viewer(doc.id))
    toast = message
}

/** Replaces the document's file with [tmp] (already finished) and updates the library. */
fun AppState.replaceFile(d: Doc, tmp: File) {
    val f = store.fileOf(d)
    if (!tmp.exists() || tmp.length() == 0L) fail("The new file could not be made")
    if (!tmp.renameTo(f)) { tmp.copyTo(f, overwrite = true); tmp.delete() }
    store.touched(d.id)
}

fun AppState.tempIn(d: Doc): File = File(store.docsDir, "${d.id}.new.pdf").apply { delete() }

@Composable
fun ToolPage(title: String, subtitle: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        PageHeader(title, subtitle, onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp), content = content)
    }
}

@Composable
fun DocSummary(s: AppState, d: Doc) {
    GlassCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DocThumb(s, d)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(d.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                SmallNote(listOfNotNull(if (d.pages > 0) pagesText(d.pages) else null, sizeText(d.size)).joinToString("  ·  "))
            }
        }
    }
}

@Composable
fun ChoiceRow(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (key, label) -> GlassChip(label, selected == key, { onSelect(key) }) }
    }
}

@Composable
fun PasswordDialog(name: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var pw by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Password for $name") },
        text = { GlassField(pw, { pw = it }, "Password", password = true, onDone = { if (pw.isNotEmpty()) onOk(pw) }) },
        confirmButton = { TextButton(onClick = { onOk(pw) }, enabled = pw.isNotEmpty()) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

// ====================================================================== merge

@Composable
fun MergeScreen(s: AppState, startIds: List<String>) {
    val all by s.store.docs.collectAsState()
    val order = remember { mutableStateListOf<String>().apply { addAll(startIds) } }
    var adding by remember { mutableStateOf(order.size < 2) }
    var askPw by remember { mutableStateOf<Doc?>(null) }
    var name by remember { mutableStateOf("Merged ${Store.stamp()}") }
    val docs = order.mapNotNull { id -> all.firstOrNull { it.id == id && it.deletedAt == 0L } }
    val others = all.filter { it.deletedAt == 0L && it.id !in order }
    val missingPw = docs.filter { it.locked && s.passwords[it.id] == null }

    ToolPage("Join PDFs", "Pages are joined in this order", { s.back() }) {
        docs.forEachIndexed { i, d ->
            DocRow(s, d, i == 0, i == docs.lastIndex, trailing = {
                if (d.locked && s.passwords[d.id] == null) {
                    TextButton({ askPw = d }) { Text("Password") }
                }
                SmallIcon(Icons.Filled.KeyboardArrowUp, "Move up", i > 0) { order.removeAt(i); order.add(i - 1, d.id) }
                SmallIcon(Icons.Filled.KeyboardArrowDown, "Move down", i < docs.lastIndex) { order.removeAt(i); order.add(i + 1, d.id) }
                SmallIcon(Icons.Filled.Close, "Remove", true) { order.removeAt(i) }
            }) {}
        }
        Spacer(Modifier.height(12.dp))
        if (!adding) GhostButton("Add another PDF", { adding = true }, icon = Icons.Filled.Add)
        else {
            SectionLabel("Tap to add")
            if (others.isEmpty()) SmallNote("No other PDFs. Add one from Home first.", Modifier.padding(start = 6.dp))
            others.forEachIndexed { i, d ->
                DocRow(s, d, i == 0, i == others.lastIndex, trailing = { Icon(Icons.Filled.AddCircle, null, tint = Scarlet) }) {
                    order.add(d.id)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        GlassField(name, { name = it }, "New file name")
        Spacer(Modifier.height(18.dp))
        if (missingPw.isNotEmpty()) SmallNote("Type the password of each locked PDF first.", Modifier.padding(bottom = 10.dp, start = 6.dp))
        PrimaryButton(if (docs.size < 2) "Choose at least 2" else "Join ${docs.size} PDFs", {
            val list = docs.toList()
            val n = name.ifBlank { "Merged ${Store.stamp()}" }
            s.work("Joining ${list.size} PDFs") {
                val (id, out) = s.store.newFile()
                Pdf.merge(list.map { s.store.fileOf(it) to s.passwords[it.id] }, out)
                val doc = s.store.add(id, n)
                s.openNew(doc, "Joined into one PDF")
            }
        }, enabled = docs.size >= 2 && missingPw.isEmpty(), icon = Icons.Filled.MergeType)
    }
    askPw?.let { d ->
        PasswordDialog(d.name, { askPw = null }) { pw ->
            askPw = null
            s.work("Checking password") {
                val ok = Pdf.checkPassword(s.store.fileOf(d), pw)
                withContext(Dispatchers.Main) { if (ok) s.passwords[d.id] = pw else s.error = "That password is not right." }
            }
        }
    }
}

@Composable
fun SmallIcon(icon: ImageVector, desc: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
            modifier = Modifier.size(20.dp))
    }
}

// ====================================================================== split

@Composable
fun SplitScreen(s: AppState, id: String) {
    WithDoc(s, id) { d ->
        ToolPage("Split", d.name, { s.back() }) {
            PasswordGate(s, d) { pw ->
                var mode by remember { mutableStateOf("ranges") }
                var text by remember { mutableStateOf("") }
                val count by produceState(d.pages, d.id, d.modified) {
                    if (value <= 0) value = withContext(Dispatchers.IO) { runCatching { Pdf.pageCount(s.store.fileOf(d), pw) }.getOrDefault(0) }
                }
                DocSummary(s, d)
                SectionLabel("How to split")
                ChoiceRow(listOf("ranges" to "By page ranges", "extract" to "Take out pages", "every" to "Every page"), mode) { mode = it }
                Spacer(Modifier.height(12.dp))
                SmallNote(when (mode) {
                    "ranges" -> "Each range becomes its own file. Example: 1-3, 4-6, 7"
                    "extract" -> "The pages you type go into one new file. Example: 2, 5-7"
                    else -> "Each of the $count pages becomes its own file."
                }, Modifier.padding(start = 6.dp, bottom = 12.dp))
                if (mode != "every") GlassField(text, { text = it }, "Pages (1 to $count)")
                Spacer(Modifier.height(20.dp))
                PrimaryButton("Split", {
                    val m = mode; val t = text; val total = count
                    s.work("Splitting") {
                        val groups = when (m) {
                            "every" -> (0 until total).map { listOf(it) }
                            "extract" -> listOf(Pdf.parseRanges(t, total).flatten().distinct())
                            else -> Pdf.parseRanges(t, total)
                        }
                        if (groups.isEmpty()) fail("This PDF has no pages")
                        val made = groups.map { s.store.newFile() }
                        Pdf.split(s.store.fileOf(d), pw, groups, made.map { it.second })
                        val docs = made.mapIndexed { i, (nid, _) ->
                            val g = groups[i]
                            val label = when {
                                m == "extract" -> "pages"
                                g.size == 1 -> "page ${g[0] + 1}"
                                else -> "pages ${g.first() + 1}-${g.last() + 1}"
                            }
                            s.store.add(nid, "${d.name} $label")
                        }
                        if (docs.size == 1) s.openNew(docs[0], "New PDF made")
                        else withContext(Dispatchers.Main) { s.home(); s.toast = "${docs.size} new PDFs made" }
                    }
                }, enabled = count > 0 && (mode == "every" || text.isNotBlank()), icon = Icons.Filled.CallSplit)
            }
        }
    }
}

// ====================================================================== compress

@Composable
fun CompressScreen(s: AppState, id: String) {
    WithDoc(s, id) { d ->
        ToolPage("Compress", "Make the file smaller", { s.back() }) {
            PasswordGate(s, d) { pw ->
                var level by remember { mutableStateOf("Balanced") }
                DocSummary(s, d)
                SectionLabel("How small")
                ChoiceRow(listOf("Light" to "Light", "Balanced" to "Balanced", "Strong" to "Strong"), level) { level = it }
                SmallNote(when (level) {
                    "Light" -> "Pictures stay sharp. Saves a little."
                    "Balanced" -> "Good for sending on WhatsApp and email."
                    else -> "Smallest file. Pictures get softer."
                }, Modifier.padding(start = 6.dp, top = 10.dp))
                SmallNote("A new copy is made. The original stays as it is.", Modifier.padding(start = 6.dp, top = 6.dp))
                Spacer(Modifier.height(20.dp))
                PrimaryButton("Make smaller", {
                    val lv = level
                    s.work("Making it smaller") {
                        val (nid, out) = s.store.newFile()
                        val changed = Pdf.compress(s.store.fileOf(d), pw, lv, out)
                        val before = d.size; val after = out.length()
                        if (changed == 0 || after >= before * 0.97) {
                            out.delete()
                            withContext(Dispatchers.Main) { s.toast = "This PDF is already small. Nothing more to save." }
                            return@work
                        }
                        val doc = s.store.add(nid, "${d.name} small")
                        s.openNew(doc, "${sizeText(before)} → ${sizeText(after)}")
                    }
                }, icon = Icons.Filled.Compress)
            }
        }
    }
}

// ====================================================================== password

@Composable
fun LockScreen(s: AppState, id: String) {
    WithDoc(s, id) { d ->
        ToolPage(if (d.locked) "Password" else "Add a password", d.name, { s.back() }) {
            if (!d.locked) {
                var a by remember { mutableStateOf("") }
                var b by remember { mutableStateOf("") }
                DocSummary(s, d)
                Spacer(Modifier.height(16.dp))
                GlassField(a, { a = it }, "New password", password = true)
                Spacer(Modifier.height(12.dp))
                GlassField(b, { b = it }, "Type it again", password = true)
                if (b.isNotEmpty() && a != b) SmallNote("The two passwords are not the same.", Modifier.padding(start = 6.dp, top = 8.dp), MaterialTheme.colorScheme.error)
                SmallNote("Anyone who opens this PDF will need this password. If you forget it, nobody can open the file.",
                    Modifier.padding(start = 6.dp, top = 12.dp))
                Spacer(Modifier.height(20.dp))
                PrimaryButton("Add password", {
                    val pw = a
                    s.work("Adding password") {
                        val tmp = s.tempIn(d)
                        Pdf.protect(s.store.fileOf(d), null, pw, tmp)
                        s.replaceFile(d, tmp)
                        withContext(Dispatchers.Main) { s.passwords[d.id] = pw; s.back(); s.toast = "Password added" }
                    }
                }, enabled = a.length >= 1 && a == b, icon = Icons.Filled.Lock)
            } else {
                PasswordGate(s, d) { pw ->
                    var a by remember { mutableStateOf("") }
                    var b by remember { mutableStateOf("") }
                    DocSummary(s, d)
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton("Remove password", {
                        s.work("Removing password") {
                            val tmp = s.tempIn(d)
                            Pdf.unlock(s.store.fileOf(d), pw!!, tmp)
                            s.replaceFile(d, tmp)
                            withContext(Dispatchers.Main) { s.passwords.remove(d.id); s.back(); s.toast = "Password removed" }
                        }
                    }, icon = Icons.Filled.LockOpen)
                    SectionLabel("Or change it")
                    GlassField(a, { a = it }, "New password", password = true)
                    Spacer(Modifier.height(12.dp))
                    GlassField(b, { b = it }, "Type it again", password = true)
                    if (b.isNotEmpty() && a != b) SmallNote("The two passwords are not the same.", Modifier.padding(start = 6.dp, top = 8.dp), MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(16.dp))
                    GhostButton("Change password", {
                        if (a.isNotEmpty() && a == b) {
                            val np = a
                            s.work("Changing password") {
                                val tmp = s.tempIn(d)
                                Pdf.protect(s.store.fileOf(d), pw, np, tmp)
                                s.replaceFile(d, tmp)
                                withContext(Dispatchers.Main) { s.passwords[d.id] = np; s.back(); s.toast = "Password changed" }
                            }
                        } else s.toast = "Type the new password twice"
                    }, icon = Icons.Filled.Key)
                }
            }
        }
    }
}

// ====================================================================== organize pages

@Composable
fun OrganizeScreen(s: AppState, id: String) {
    WithDoc(s, id) { d ->
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
            PageHeader("Pages", d.name) { s.back() }
            Box(Modifier.weight(1f)) {
                PasswordGate(s, d) { pw -> Organizer(s, d, pw) }
            }
        }
    }
}

@Composable
private fun Organizer(s: AppState, d: Doc, pw: String?) {
    val key = d.id + "_" + d.modified
    val view by produceState<Viewable?>(null, key) {
        value = withContext(Dispatchers.IO) { runCatching { openViewable(s.store.fileOf(d), pw) }.getOrNull() }
    }
    val opened = view
    DisposableEffect(opened) { onDispose { opened?.close?.invoke() } }
    val v = view ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Scarlet) }; return
    }
    val ops = remember(key) { mutableStateListOf<PageOp>().apply { addAll((0 until v.count).map { PageOp(it) }) } }
    val picked = remember(key) { mutableStateListOf<Int>() } // positions in ops
    var saveAsk by remember { mutableStateOf(false) }
    val changed = ops.size != v.count || ops.withIndex().any { (i, o) -> o.index != i || o.turn % 360 != 0 }

    Column(Modifier.fillMaxSize()) {
        SmallNote(if (picked.isEmpty()) "Tap pages to choose them" else "${picked.size} chosen", Modifier.padding(start = 6.dp, bottom = 8.dp))
        LazyVerticalGrid(GridCells.Adaptive(104.dp), Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
            itemsIndexed(ops, key = { _, o -> o.index }) { pos, o ->
                val bmp by produceState<Bitmap?>(null, o.index, key) {
                    value = withContext(Dispatchers.IO) { runCatching { v.render(o.index, 260) }.getOrNull() }
                }
                val sel = pos in picked
                val shape = RoundedCornerShape(10.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(0.75f).clip(shape).background(Glass.fill())
                            .border(if (sel) 3.dp else 1.dp, if (sel) Scarlet else MaterialTheme.colorScheme.outline, shape)
                            .clickable { if (sel) picked.remove(pos) else picked.add(pos) }
                            .semantics { contentDescription = "Page ${pos + 1}" },
                        contentAlignment = Alignment.Center
                    ) {
                        bmp?.let {
                            Image(it.asImageBitmap(), null, Modifier.padding(6.dp).fillMaxSize().rotate(o.turn.toFloat()), contentScale = ContentScale.Fit)
                        }
                        if (sel) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(CircleShape).background(AccentBrush),
                            contentAlignment = Alignment.Center) { Icon(Icons.Filled.Check, null, tint = OnAccent, modifier = Modifier.size(14.dp)) }
                    }
                    Text("${pos + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        val shape = RoundedCornerShape(26.dp)
        Row(
            Modifier.fillMaxWidth().clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape)
                .horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            val any = picked.isNotEmpty()
            BarAction(Icons.Filled.Rotate90DegreesCw, "Rotate", any) {
                picked.forEach { p -> ops[p] = ops[p].copy(turn = (ops[p].turn + 90) % 360) }
            }
            BarAction(Icons.Filled.ChevronLeft, "Earlier", any && picked.min() > 0) {
                val sorted = picked.sorted(); picked.clear()
                sorted.forEach { p -> val o = ops.removeAt(p); ops.add(p - 1, o); picked.add(p - 1) }
            }
            BarAction(Icons.Filled.ChevronRight, "Later", any && picked.max() < ops.lastIndex) {
                val sorted = picked.sortedDescending(); picked.clear()
                sorted.forEach { p -> val o = ops.removeAt(p); ops.add(p + 1, o); picked.add(p + 1) }
            }
            BarAction(Icons.Filled.Delete, "Remove", any && picked.size < ops.size) {
                picked.sortedDescending().forEach { ops.removeAt(it) }; picked.clear()
            }
            BarAction(Icons.Filled.SelectAll, if (picked.size == ops.size) "None" else "All", true) {
                if (picked.size == ops.size) picked.clear() else { picked.clear(); picked.addAll(ops.indices) }
            }
        }
        Spacer(Modifier.height(10.dp))
        PrimaryButton("Save", { saveAsk = true }, enabled = changed, icon = Icons.Filled.Check, modifier = Modifier.padding(bottom = 14.dp))
    }
    if (saveAsk) SaveChoiceDialog({ saveAsk = false }) { copy ->
        saveAsk = false
        val list = ops.toList()
        s.work("Saving pages") {
            if (copy) {
                val (nid, out) = s.store.newFile()
                Pdf.organize(s.store.fileOf(d), pw, list, out)
                s.openNew(s.store.add(nid, "${d.name} edited"), "Saved as a new PDF")
            } else {
                val tmp = s.tempIn(d)
                Pdf.organize(s.store.fileOf(d), pw, list, tmp)
                s.replaceFile(d, tmp)
                withContext(Dispatchers.Main) { s.back(); s.toast = "Pages saved" }
            }
        }
    }
}

@Composable
fun SaveChoiceDialog(onDismiss: () -> Unit, onPick: (copy: Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save changes") },
        text = { Text("Change this PDF, or keep it as it is and save a new copy?") },
        confirmButton = { TextButton({ onPick(false) }) { Text("Change this PDF") } },
        dismissButton = { TextButton({ onPick(true) }) { Text("Save a copy") } },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

@Composable
fun BarAction(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.width(72.dp).clip(RoundedCornerShape(16.dp)).clickable(enabled = enabled, onClick = onClick).padding(vertical = 6.dp)
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Bubble(icon, size = 38.dp, tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
    }
}

// ====================================================================== read text

@Composable
fun TextScreen(s: AppState, id: String) {
    WithDoc(s, id) { d ->
        ToolPage("Read text", d.name, { s.back() }) {
            PasswordGate(s, d) { pw ->
                var lang by remember { mutableStateOf(s.store.ocrLang) }
                val text = d.text
                SectionLabel("Language on the pages")
                ChoiceRow(listOf("ben+eng" to "Bangla + English", "eng" to "English only"), lang) { lang = it; s.store.ocrLang = it }
                SmallNote("Reading happens on this phone. Nothing is sent anywhere.", Modifier.padding(start = 6.dp, top = 10.dp))
                Spacer(Modifier.height(16.dp))
                PrimaryButton(if (text.isBlank()) "Read text" else "Read again", {
                    val lg = lang
                    s.work("Reading the pages") { s.readText(d, pw, lg) }
                }, icon = Icons.Filled.TextFields)
                if (text.isNotBlank()) {
                    SectionLabel("Text")
                    GlassCard(strong = true) {
                        SelectionContainer {
                            Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.semantics { contentDescription = "Text found" })
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GhostButton("Copy", {
                            val cm = s.ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText(d.name, text))
                            s.toast = "Text copied"
                        }, Modifier.weight(1f), icon = Icons.Filled.ContentCopy)
                        GhostButton("Share", { s.shareText(text, d.name) }, Modifier.weight(1f), icon = Icons.Filled.Share)
                    }
                    SmallNote("This text also helps you find the PDF in Search.", Modifier.padding(start = 6.dp, top = 12.dp))
                }
            }
        }
    }
}

/** Reads every page: typed text straight from the file when it has it (English), otherwise from the page picture. */
suspend fun AppState.readText(d: Doc, pw: String?, lang: String) {
    val f = store.fileOf(d)
    val typed: List<String> = if (lang == "eng") runCatching {
        Pdf.open(f, pw).use { doc ->
            if (doc.isEncrypted) doc.isAllSecurityToBeRemoved = true
            (1..doc.numberOfPages).map { p ->
                PDFTextStripper().apply { startPage = p; endPage = p }.getText(doc).trim()
            }
        }
    }.getOrDefault(emptyList()) else emptyList()
    val v = openViewable(f, pw)
    val parts = mutableListOf<String>()
    try {
        for (i in 0 until v.count) {
            progress = i.toFloat() / v.count
            val t = typed.getOrNull(i)
            val pageText = if (t != null && t.count { it.isLetter() } >= 20) t else {
                val bmp = v.render(i, 1800)
                try { Ocr.read(ctx, bmp, lang) } finally { bmp.recycle() }
            }
            if (pageText.isNotBlank()) parts += if (v.count > 1) "— Page ${i + 1} —\n$pageText" else pageText
        }
    } finally { v.close() }
    val all = parts.joinToString("\n\n").trim()
    store.setText(d.id, all)
    withContext(Dispatchers.Main) { toast = if (all.isBlank()) "No text found on the pages" else "Text ready" }
}
