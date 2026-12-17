package bd.shad.browser

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun back() { Browser.screen = Screen.BROWSER }

@Composable
private fun ScreenColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), content = content)
}

@Composable
private fun EmptyNote(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String) {
    Column(Modifier.fillMaxWidth().padding(top = 60.dp, start = 30.dp, end = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Bubble(icon, size = 64.dp)
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        SmallNote(sub, Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Confirm(title: String, text: String, ok: String, onOk: () -> Unit, onClose: () -> Unit) {
    AlertDialog(onDismissRequest = onClose, title = { Text(title) }, text = { Text(text) },
        confirmButton = { TextButton(onClick = { onClose(); onOk() }) { Text(ok, color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } })
}

// ================================================================== tabs
@Composable
fun TabsScreen() {
    val incog = Browser.tabsIncognito
    val list = Browser.tabs.filter { it.incognito == incog }
    var confirmAll by remember { mutableStateOf(false) }
    ScreenColumn {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassChip("Tabs (${Browser.tabs.count { !it.incognito }})", !incog, { Browser.tabsIncognito = false })
            Spacer(Modifier.width(8.dp))
            GlassChip("Incognito (${Browser.tabs.count { it.incognito }})", incog, { Browser.tabsIncognito = true })
            Spacer(Modifier.weight(1f))
            if (list.isNotEmpty()) TextButton(onClick = { confirmAll = true }) { Text("Close all") }
        }
        Box(Modifier.weight(1f)) {
            if (list.isEmpty()) EmptyNote(if (incog) Icons.Filled.VisibilityOff else Icons.Filled.Tab,
                if (incog) "No incognito tabs" else "No tabs", "Press + to open one")
            LazyVerticalGrid(GridCells.Fixed(2), contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
                items(list, key = { it.id }) { t -> TabCard(t) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            GhostButton("Done", { back() }, Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            PrimaryButton("New tab", { Browser.newTab(incognito = incog); back() }, Modifier.weight(1f), icon = Icons.Filled.Add)
        }
    }
    if (confirmAll) Confirm("Close all ${if (incog) "incognito " else ""}tabs?", "${list.size} tabs will close.", "Close all",
        { Browser.closeAll(incog) }, { confirmAll = false })
}

@Composable
private fun TabCard(t: Tab) {
    val sel = Browser.current === t
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Glass.strongFill())
        .border(if (sel) 2.5.dp else 1.dp, if (sel) AccentBrush else Glass.edge(), shape)
        .clickable { Browser.select(t); back() }.semantics { contentDescription = "Tab ${t.label}" }) {
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            val fav = t.favicon
            if (fav != null && !t.home) Image(fav, null, Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)), contentScale = ContentScale.Crop)
            else Icon(if (t.incognito) Icons.Filled.VisibilityOff else Icons.Filled.Public, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(t.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.Close, "Close tab", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(34.dp).clip(CircleShape).clickable { Browser.close(t) }.padding(8.dp))
        }
        Box(Modifier.fillMaxWidth().height(170.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)), contentAlignment = Alignment.Center) {
            val th = t.thumb
            if (th != null && !t.home) Image(th, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
            else if (t.home) Text(if (t.incognito) "Incognito" else "Start page", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else LetterTile(t.url, 54)
        }
    }
}

// ================================================================== bookmarks
@Composable
fun BookmarksScreen() {
    var q by remember { mutableStateOf("") }
    val ver = Browser.dataVersion
    val list = remember(q, ver) { Browser.db.bookmarks(q) }
    var edit by remember { mutableStateOf<Bookmark?>(null) }
    ScreenColumn {
        PageHeader("Bookmarks", "${list.size} saved", onBack = { back() })
        GlassField(q, { q = it }, "Search bookmarks", Modifier.fillMaxWidth().padding(horizontal = 16.dp), leading = Icons.Filled.Search)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp)) {
            if (list.isEmpty()) item { EmptyNote(Icons.Filled.Bookmarks, if (q.isEmpty()) "No bookmarks yet" else "Nothing found", "Open the menu on a page and press Add bookmark") }
            items(list, key = { it.id }) { b ->
                GroupRow(first = b == list.first(), last = b == list.last(), onClick = { Browser.open(b.url, Browser.current ?: Browser.newTab()); back() }) {
                    LetterTile(b.url, 36)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(b.title.ifBlank { b.url }, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                        Text(b.url, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Filled.Edit, "Edit bookmark", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp).clip(CircleShape).clickable { edit = b }.padding(10.dp))
                }
            }
        }
    }
    edit?.let { b ->
        var title by remember(b) { mutableStateOf(b.title) }
        var url by remember(b) { mutableStateOf(b.url) }
        AlertDialog(onDismissRequest = { edit = null }, title = { Text("Edit bookmark") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(url, { url = it }, label = { Text("Address") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                }
            },
            confirmButton = { TextButton(onClick = { Browser.db.updateBookmark(b.id, Browser.toUrl(url), title); Browser.dataVersion++; edit = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { Browser.db.deleteBookmark(b.id); Browser.dataVersion++; edit = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) } })
    }
}

// ================================================================== history
private fun dayLabel(t: Long): String {
    val c = Calendar.getInstance(); val today = c.get(Calendar.DAY_OF_YEAR) to c.get(Calendar.YEAR)
    c.add(Calendar.DAY_OF_YEAR, -1); val yday = c.get(Calendar.DAY_OF_YEAR) to c.get(Calendar.YEAR)
    c.timeInMillis = t; val d = c.get(Calendar.DAY_OF_YEAR) to c.get(Calendar.YEAR)
    return when (d) { today -> "Today"; yday -> "Yesterday"; else -> SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).format(Date(t)) }
}

@Composable
fun HistoryScreen() {
    var q by remember { mutableStateOf("") }
    val ver = Browser.dataVersion
    val list = remember(q, ver) { Browser.db.history(q) }
    val groups = remember(list) { list.groupBy { dayLabel(it.time) } }
    var clear by remember { mutableStateOf(false) }
    val time = remember { SimpleDateFormat("h:mm a", Locale.ENGLISH) }
    ScreenColumn {
        PageHeader("History", "", onBack = { back() })
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassField(q, { q = it }, "Search history", Modifier.weight(1f), leading = Icons.Filled.Search)
            if (list.isNotEmpty()) TextButton(onClick = { clear = true }) { Text("Clear all") }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp)) {
            if (list.isEmpty()) item { EmptyNote(Icons.Filled.History, if (q.isEmpty()) "No history" else "Nothing found", "Pages you visit show here. Incognito tabs are never saved.") }
            groups.forEach { (day, visits) ->
                item(key = "h_$day") { SectionLabel(day) }
                items(visits, key = { it.id }) { v ->
                    GroupRow(first = v == visits.first(), last = v == visits.last(), onClick = { Browser.open(v.url, Browser.current ?: Browser.newTab()); back() }) {
                        LetterTile(v.url, 32)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(v.title.ifBlank { v.url }, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                            Text("${time.format(Date(v.time))} · ${Browser.host(v.url)}", style = MaterialTheme.typography.bodySmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Filled.Close, "Remove from history", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(38.dp).clip(CircleShape).clickable { Browser.db.deleteVisit(v.id); Browser.dataVersion++ }.padding(10.dp))
                    }
                }
            }
        }
    }
    if (clear) Confirm("Clear all history?", "Every visited page will be removed. Bookmarks and saved logins stay.", "Clear",
        { Browser.db.clearHistory(); Browser.dataVersion++ }, { clear = false })
}

// ================================================================== downloader
private fun startLink(url: String, name: String, mime: String, size: Long): Boolean {
    Downloads.askNotify()
    val cookie = Incognito.cookies(false).getCookie(url)
    val ua = Browser.current?.webView?.settings?.userAgentString ?: ""
    return Fetcher.add(url, name, mime, size, cookie, ua, "")
}

@Composable
fun DownloadsScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ver = Browser.dataVersion
    val list = remember(ver) { Browser.db.downloads() }
    var tick by remember { mutableIntStateOf(0) }
    var statuses by remember { mutableStateOf<Map<Long, DlStatus>>(emptyMap()) }
    LaunchedEffect(list, tick) {
        statuses = withContext(Dispatchers.IO) { list.associate { it.id to Downloads.status(ctx, it) } }
        delay(700); tick++
    }
    var del by remember { mutableStateOf<Dl?>(null) }
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Grabber.Found>>(emptyList()) }

    fun go() {
        val l = link.trim()
        if (l.isEmpty() || busy) return
        busy = true; note = ""; found = emptyList()
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                try { Grabber.resolve(l) } catch (e: Exception) { Grabber.Result(false, "", "", -1, emptyList(), "Couldn't open this link. Check it and try again.") }
            }
            busy = false
            when {
                r.direct -> {
                    if (startLink(r.files[0].url, r.name, r.mime, r.size)) { link = ""; Browser.toast("Downloading ${r.name}") }
                    else note = "This file can't be downloaded"
                }
                r.files.any { !it.stream } -> { found = r.files; note = "" }
                else -> { note = r.message; found = r.files }
            }
        }
    }

    ScreenColumn {
        PageHeader("Downloader", "Saved in Downloads/${Downloads.FOLDER}", onBack = { back() })
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp)) {
            item {
                GlassCard {
                    Text("Paste a link", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    SmallNote("A file link downloads right away. For a web page, I look for its video and offer the best quality.", Modifier.padding(top = 2.dp, bottom = 10.dp))
                    GlassField(link, { link = it; note = ""; found = emptyList() }, "https://…", Modifier.fillMaxWidth(), leading = Icons.Filled.Link,
                        keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = androidx.compose.ui.text.input.ImeAction.Go), onDone = { go() })
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GhostButton("Paste", {
                            val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            val txt = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim() ?: ""
                            if (txt.isEmpty()) Browser.toast("Nothing copied yet") else { link = txt; note = ""; found = emptyList() }
                        }, Modifier.weight(1f), icon = Icons.Filled.ContentPaste)
                        PrimaryButton(if (busy) "Checking…" else "Download", { go() }, Modifier.weight(1f), enabled = !busy && link.isNotBlank(), icon = Icons.Filled.Download)
                    }
                    if (note.isNotEmpty()) SmallNote(note, Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.error)
                    if (found.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text("Found on this page", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val best = found.firstOrNull { !it.stream }?.url
                        found.forEach { f ->
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(qualityText(f.height).ifEmpty { f.label.ifEmpty { if (f.stream) "Stream" else "Video" } },
                                            style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                        if (f.url == best) {
                                            Spacer(Modifier.width(6.dp))
                                            Box(Modifier.clip(RoundedCornerShape(50)).background(AccentBrushH).padding(horizontal = 7.dp, vertical = 1.dp)) {
                                                Text("Best", color = OnAccent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    SmallNote(if (f.stream) "Stream, can't be saved as one file" else android.webkit.URLUtil.guessFileName(f.url, null, null))
                                }
                                if (!f.stream) TextButton(onClick = {
                                    val name = Downloads.cleanName(android.webkit.URLUtil.guessFileName(f.url, null, null))
                                    if (startLink(f.url, name, Downloads.guessMime(name), -1)) { Browser.toast("Downloading $name"); found = emptyList(); link = "" }
                                }) { Text("Download") }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                if (list.isNotEmpty()) Text("Files", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
            }
            if (list.isEmpty()) item { EmptyNote(Icons.Filled.Download, "No downloads yet", "Files and videos you save show here") }
            items(list, key = { it.id }) { d ->
                val s = statuses[d.id]
                val engine = d.dmId == Fetcher.ENGINE
                GroupRow(first = d == list.first(), last = d == list.last(), onClick = { if (s?.state == Downloads.DONE) Downloads.open(ctx, d) }) {
                    val icon = when {
                        d.mime.startsWith("video") -> Icons.Filled.Movie
                        d.mime.startsWith("audio") -> Icons.Filled.MusicNote
                        d.mime.startsWith("image") -> Icons.Filled.Image
                        d.mime.contains("pdf") -> Icons.Filled.PictureAsPdf
                        d.mime.contains("android.package") -> Icons.Filled.Android
                        d.mime.contains("zip") || d.mime.contains("compressed") -> Icons.Filled.FolderZip
                        else -> Icons.Filled.InsertDriveFile
                    }
                    Bubble(icon, size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(d.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                        val speed = if (engine) (Fetcher.jobs[d.id]?.speed ?: 0L) else 0L
                        val line = when (s?.state) {
                            null -> ""
                            Downloads.DONE -> sizeText(if (s.total > 0) s.total else d.size).ifEmpty { "Done" }
                            Downloads.FAILED -> if (s.total > 0) "Stopped at ${sizeText(s.done)} of ${sizeText(s.total)}. Tap resume to try again." else "Failed"
                            Downloads.PAUSED -> if (engine) (if (s.total > 0) "Paused · ${sizeText(s.done)} of ${sizeText(s.total)}" else "Paused · ${sizeText(s.done)}") else "Waiting for network"
                            else -> (if (s.total > 0) "${sizeText(s.done)} of ${sizeText(s.total)}" else "Downloading ${sizeText(s.done)}") +
                                (if (speed > 0) " · ${sizeText(speed)}/s" else "")
                        }
                        Text(line, style = MaterialTheme.typography.bodySmall, color = if (s?.state == Downloads.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        if (s != null && s.state != Downloads.DONE) {
                            Spacer(Modifier.height(5.dp))
                            if (s.total > 0) LinearProgressIndicator(progress = { (s.done.toFloat() / s.total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                            else if (s.state == Downloads.RUNNING) LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                    }
                    if (engine && s != null && s.state != Downloads.DONE) {
                        val running = s.state == Downloads.RUNNING
                        Icon(if (running) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (running) "Pause download" else "Resume download",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(38.dp).clip(CircleShape).clickable {
                                if (running) Fetcher.pause(d.id) else Fetcher.resume(Browser.db.download(d.id) ?: d)
                                tick++
                            }.padding(8.dp))
                    }
                    if (s?.state == Downloads.DONE) Icon(Icons.Filled.Share, "Share file", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(38.dp).clip(CircleShape).clickable { Downloads.share(ctx, d) }.padding(9.dp))
                    Icon(if (s?.state == Downloads.DONE) Icons.Filled.Delete else Icons.Filled.Close, if (s?.state == Downloads.DONE) "Delete file" else "Cancel download",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(38.dp).clip(CircleShape).clickable { del = d }.padding(9.dp))
                }
            }
        }
    }
    del?.let { d ->
        val done = statuses[d.id]?.state == Downloads.DONE
        Confirm(if (done) "Delete ${d.name}?" else "Cancel ${d.name}?",
            if (done) "The file will be removed from the phone." else "The download stops and the part saved so far is removed.",
            if (done) "Delete" else "Cancel download", { Downloads.delete(ctx, d) }, { del = null })
    }
}

// ================================================================== saved logins
@Composable
fun LoginsScreen(a: MainActivity) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(Vault.unlocked()) }
    var tries by remember { mutableIntStateOf(0) }
    LaunchedEffect(tries) { if (!open) Vault.unlock(a, "See your saved passwords") { open = true } }
    val ver = Browser.dataVersion
    var q by remember { mutableStateOf("") }
    val list = remember(ver, q) { Browser.db.logins().filter { q.isEmpty() || it.host.contains(q, true) || it.user.contains(q, true) } }
    val never = remember(ver) { Browser.db.neverSaveList() }
    var detail by remember { mutableStateOf<Login?>(null) }
    ScreenColumn {
        PageHeader("Saved logins", "Locked with your fingerprint", onBack = { back() })
        if (!open) {
            EmptyNote(Icons.Filled.Fingerprint, "Locked", "Unlock with your fingerprint or screen lock to see saved passwords")
            Spacer(Modifier.height(20.dp))
            PrimaryButton("Unlock", { tries++ }, Modifier.padding(horizontal = 40.dp).fillMaxWidth(), icon = Icons.Filled.LockOpen)
            return@ScreenColumn
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp)) {
            if (!Vault.phoneLocked(a)) item {
                GlassCard(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(10.dp))
                        SmallNote("This phone has no screen lock, so anyone holding it can see these passwords. Set a fingerprint or PIN in the phone's settings.")
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            item {
                GroupRow(first = true, last = true) {
                    Text("Offer to save passwords", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    AccentSwitch(Browser.prefs.savePasswords, { Browser.prefs.saveSavePasswords(it) }, "Offer to save passwords")
                }
                Spacer(Modifier.height(12.dp))
                GlassField(q, { q = it }, "Search logins", Modifier.fillMaxWidth(), leading = Icons.Filled.Search)
            }
            if (list.isEmpty()) item { EmptyNote(Icons.Filled.Key, "No saved logins", "When you sign in on a site, SYED Browser offers to save it here") }
            else item { SectionLabel("${list.size} saved") }
            items(list, key = { it.id }) { l ->
                GroupRow(first = l == list.first(), last = l == list.last(), onClick = { detail = l }) {
                    LetterTile("https://" + l.host, 36)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(l.host, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                        Text(l.user.ifEmpty { "(no username)" }, style = MaterialTheme.typography.bodySmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (never.isNotEmpty()) {
                item { SectionLabel("Never save on these sites") }
                items(never, key = { "n_$it" }) { h ->
                    GroupRow(first = h == never.first(), last = h == never.last()) {
                        Text(h, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        TextButton(onClick = { Browser.db.removeNeverSave(h); Browser.dataVersion++ }) { Text("Remove") }
                    }
                }
            }
        }
    }
    detail?.let { l -> LoginDetail(l, ctx) { detail = null } }
}

@Composable
private fun LoginDetail(l: Login, ctx: android.content.Context, onClose: () -> Unit) {
    val pass = remember(l) { Vault.decrypt(l.secret) }
    var show by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var user by remember(l) { mutableStateOf(l.user) }
    var newPass by remember(l) { mutableStateOf(pass ?: "") }
    var del by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onClose, title = { Text(l.host) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (editing) {
                    OutlinedTextField(user, { user = it }, label = { Text("Username") }, singleLine = true)
                    OutlinedTextField(newPass, { newPass = it }, label = { Text("Password") }, singleLine = true,
                        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = { IconButton(onClick = { show = !show }) { Icon(if (show) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, "Show password") } })
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { SmallNote("Username"); Text(l.user.ifEmpty { "(none)" }, style = MaterialTheme.typography.bodyLarge) }
                        if (l.user.isNotEmpty()) IconButton(onClick = { copyText(ctx, l.user, "Username") }) { Icon(Icons.Filled.ContentCopy, "Copy username") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            SmallNote("Password")
                            Text(when { pass == null -> "Can't be read on this phone"; show -> pass; else -> "••••••••••" }, style = MaterialTheme.typography.bodyLarge)
                        }
                        if (pass != null) {
                            IconButton(onClick = { show = !show }) { Icon(if (show) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, "Show password") }
                            IconButton(onClick = { copyText(ctx, pass, "Password") }) { Icon(Icons.Filled.ContentCopy, "Copy password") }
                        }
                    }
                    TextButton(onClick = { del = true }) { Text("Delete this login", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            if (editing) TextButton(onClick = {
                Browser.db.updateLogin(l.id, user.trim(), Vault.encrypt(newPass)); Browser.dataVersion++; Browser.toast("Login updated"); onClose()
            }) { Text("Save") }
            else TextButton(onClick = onClose) { Text("Done") }
        },
        dismissButton = {
            if (editing) TextButton(onClick = { editing = false }) { Text("Cancel") }
            else TextButton(onClick = { editing = true }) { Text("Edit") }
        })
    if (del) Confirm("Delete this login?", "${l.user.ifEmpty { "This login" }} on ${l.host} will be removed.", "Delete",
        { Browser.db.deleteLogin(l.id); Browser.dataVersion++; onClose() }, { del = false })
}

// ================================================================== settings
@Composable
fun SettingsScreen(a: MainActivity) {
    val p = Browser.prefs
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var clearWhat by remember { mutableStateOf<String?>(null) }
    var updatingLists by remember { mutableStateOf(false) }
    val u = a.update
    ScreenColumn {
        PageHeader("Settings", "SYED Browser ${BuildConfig.VERSION_NAME}", onBack = { back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            // ---- update
            GlassCard(padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bubble(Icons.Filled.SystemUpdate, size = 40.dp, filled = true)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("App update", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
                        val rel = u.newRelease
                        SmallNote(when {
                            u.progress >= 0f -> "Downloading ${(u.progress * 100).toInt()}%"
                            rel != null -> "Version ${rel.build} is ready. Your tabs, bookmarks and logins stay."
                            u.busy -> "Checking..."
                            u.msg.isNotEmpty() -> u.msg
                            else -> "You are on version ${BuildConfig.VERSION_CODE}"
                        })
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (u.newRelease != null) PrimaryButton("Update now", { u.install(ctx, scope) }, Modifier.fillMaxWidth(), enabled = u.progress < 0f, icon = Icons.Filled.Download)
                else GhostButton("Check for update", { u.check(scope, true) }, Modifier.fillMaxWidth(), icon = Icons.Filled.Refresh)
                if (u.newRelease != null && u.msg.isNotEmpty()) SmallNote(u.msg, Modifier.padding(top = 8.dp))
            }

            SectionLabel("General")
            GroupRow(first = true, last = false) {
                Column(Modifier.weight(1f)) {
                    Text("Search engine", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Prefs.ENGINES.forEachIndexed { i, e -> GlassChip(e, p.engine == i, { p.saveEngine(i) }, Modifier.weight(1f), compact = true) }
                    }
                }
            }
            GroupRow(first = false, last = false, onClick = { if (!a.isDefault.value) a.askDefault() }) {
                Column(Modifier.weight(1f)) {
                    Text("Default browser", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    SmallNote(if (a.isDefault.value) "Links from other apps open here" else "Press to open links from other apps here")
                }
                if (a.isDefault.value) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                else Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ToggleRow("Search suggestions", "Ideas from the search engine while you type", p.suggest, false) { p.saveSuggest(it) }
            ToggleRow("Ask where to save downloads", "Show the file name before saving", p.askDownload, true) { p.saveAskDownload(it) }

            SectionLabel("Look")
            GroupRow(first = true, last = false) {
                Text("Theme", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                listOf("Auto", "Light", "Dark").forEachIndexed { i, s ->
                    GlassChip(s, p.themeMode == i, { if (p.themeMode != i) a.changeTheme(i) }, Modifier.padding(start = 6.dp), compact = true)
                }
            }
            ToggleRow("Dark web pages", "Make websites dark when the app is dark", p.darkPages, false) { p.saveDarkPages(it); Browser.applyPageSettings() }
            GroupRow(first = false, last = true) {
                Column(Modifier.weight(1f)) {
                    Text("Text size ${p.textZoom}%", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    Slider(value = p.textZoom.toFloat(), onValueChange = { p.saveTextZoom(((it / 10).toInt() * 10).coerceIn(70, 200)) },
                        onValueChangeFinished = { Browser.applyPageSettings() }, valueRange = 70f..200f)
                }
            }

            SectionLabel("Ad block and privacy")
            ToggleRow("Block ads and trackers", "Uses the AdGuard DNS and StevenBlack lists", p.adblock, false, first = true) { p.saveAdblock(it) }
            GroupRow(first = false, last = false) {
                Column(Modifier.weight(1f)) {
                    Text("Block lists", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    val date = if (p.filtersUpdated > 0) SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date(p.filtersUpdated)) else "built in"
                    SmallNote("%,d sites blocked · updated %s".format(AdBlock.rules, date))
                }
                if (updatingLists) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                else TextButton(onClick = {
                    updatingLists = true
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { runCatching { AdBlock.update(Browser.app) }.getOrDefault(false) }
                        updatingLists = false
                        Browser.toast(if (ok) "Block lists updated" else "Could not update now")
                    }
                }) { Text("Update") }
            }
            ToggleRow("Background play", "Videos and music keep playing when you leave the app or lock the phone", p.bgPlay, false) { p.saveBgPlay(it) }
            ToggleRow("Picture in picture", "A playing video shrinks to a small window when you go to the home screen", p.autoPip, false) { p.saveAutoPip(it) }
            ToggleRow("Block pop-ups", "Stop pages opening new windows by themselves", p.popups, false) { p.savePopups(it) }
            ToggleRow("Allow third-party cookies", "Some sign-ins need this. Turn off for more privacy.", p.thirdParty, true) { p.saveThirdParty(it); Browser.applyCookieSetting() }

            SectionLabel("Passwords")
            GroupRow(first = true, last = true, onClick = { Browser.screen = Screen.LOGINS }) {
                Icon(Icons.Filled.Key, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(14.dp))
                Text("Saved logins", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            SectionLabel("Clear data")
            GroupRow(first = true, last = false, onClick = { clearWhat = "cache" }) {
                Text("Clear cache", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            }
            GroupRow(first = false, last = false, onClick = { clearWhat = "cookies" }) {
                Column(Modifier.weight(1f)) {
                    Text("Clear cookies and site data", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    SmallNote("Signs you out of websites")
                }
            }
            GroupRow(first = false, last = true, onClick = { clearWhat = "history" }) {
                Text("Clear history", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            }
            SmallNote("Bookmarks and saved logins are kept forever, also through app updates.", Modifier.padding(top = 8.dp, start = 6.dp))

            Spacer(Modifier.height(28.dp))
            DevCredit()
            Spacer(Modifier.height(30.dp))
        }
    }
    clearWhat?.let { w ->
        val (title, text) = when (w) {
            "cache" -> "Clear cache?" to "Pages may load a little slower the first time."
            "cookies" -> "Clear cookies and site data?" to "You will be signed out of websites. Saved logins in SYED Browser stay."
            else -> "Clear history?" to "Every visited page will be removed."
        }
        Confirm(title, text, "Clear", {
            when (w) {
                "cache" -> { Browser.tabs.firstNotNullOfOrNull { it.webView }?.clearCache(true) ?: android.webkit.WebView(Browser.wrapper).apply { clearCache(true); destroy() }; Browser.toast("Cache cleared") }
                "cookies" -> {
                    android.webkit.CookieManager.getInstance().removeAllCookies(null)
                    android.webkit.CookieManager.getInstance().flush()
                    try { android.webkit.WebStorage.getInstance().deleteAllData() } catch (_: Exception) {}
                    Browser.toast("Cookies cleared")
                }
                else -> { Browser.db.clearHistory(); Browser.dataVersion++; Browser.toast("History cleared") }
            }
        }, { clearWhat = null })
    }
}

@Composable
private fun ToggleRow(title: String, sub: String, on: Boolean, last: Boolean, first: Boolean = false, onChange: (Boolean) -> Unit) {
    GroupRow(first = first, last = last, onClick = { onChange(!on) }) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (sub.isNotEmpty()) SmallNote(sub)
        }
        Spacer(Modifier.width(10.dp))
        AccentSwitch(on, onChange, title)
    }
}
