package bd.shad.islam

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SUGGEST_BN = listOf("নামাযে ভুল", "রোযা ভঙ্গের কারণ", "তারাবীহ", "যাকাতের নিসাব", "ইতিকাফ", "সদকাতুল ফিতর")

/** Quran and hadith matches for a question, found on the phone (works without internet). */
private suspend fun localMatches(ctx: Context, q: String): Pair<List<Quran.Hit>, List<HadithItem>> = withContext(Dispatchers.IO) {
    val words = q.split(Regex("\\s+")).map { it.trim('?', '।', ',', '.', '!', '؟') }.filter { it.length >= 3 }.sortedByDescending { it.length }
    val tries = listOf(q.trim()) + words
    val quran = tries.firstNotNullOfOrNull { t -> runCatching { Quran.search(t, 20) }.getOrNull()?.takeIf { it.isNotEmpty() } } ?: emptyList()
    HadithBooks.filter { it.bundled }.forEach { runCatching { HadithStore.prepareBundled(ctx, it) } }
    val hadith = tries.firstNotNullOfOrNull { t -> runCatching { HadithStore.search(ctx, t, 20) }.getOrNull()?.takeIf { it.isNotEmpty() } } ?: emptyList()
    quran to hadith
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskScreen(q0: String, cat: String) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val focus = LocalFocusManager.current
    val s = app.ask
    var quran by remember { mutableStateOf<List<Quran.Hit>>(emptyList()) }
    var hadith by remember { mutableStateOf<List<HadithItem>>(emptyList()) }
    var localFor by remember { mutableStateOf("") }

    fun go(q: String) {
        val t = q.trim(); if (t.isEmpty()) return
        focus.clearFocus(); s.run(app.bg, t)
    }
    LaunchedEffect(Unit) {
        if (Net.webUa == null) Net.webUa = runCatching { android.webkit.WebSettings.getDefaultUserAgent(ctx) }.getOrNull()
        MbIndex.start()
        val first = q0.ifBlank { cat }
        if (first.isNotBlank() && first != s.searched) go(first)
    }
    LaunchedEffect(s.searched) {
        val q = s.searched
        if (q.isBlank()) { quran = emptyList(); hadith = emptyList(); localFor = ""; return@LaunchedEffect }
        val (a, b) = localMatches(ctx, q)
        quran = a; hadith = b; localFor = q
    }

    Page {
        item {
            PageHeader("Ask a question", "Quran, hadith and fatwa answers", app.nav::back)
        }
        item {
            SearchBox(s.text, { s.text = it }, "Type your question", onDone = { go(s.text) })
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Search", { go(s.text) }, Modifier.weight(1f), icon = Icons.Filled.Search)
                if (s.searched.isNotEmpty()) GhostButton("Clear", { s.clear() }, Modifier.weight(1f), icon = Icons.Filled.Close)
                else GhostButton("Saved", { app.nav.go(Route.AskSaved) }, Modifier.weight(1f), icon = Icons.Filled.Bookmark)
            }
            Spacer(Modifier.height(6.dp))
        }
        if (s.searched.isEmpty()) {
            item { SectionLabel("Try") }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SUGGEST_BN.forEach { GlassChip(it, false, { go(it) }) }
                }
            }
            if (FatwaStore.searches.isNotEmpty()) {
                item { SectionLabel("Recent searches") }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FatwaStore.searches.take(10).forEach { GlassChip(it, false, { go(it) }) }
                    }
                }
            }
            item { SectionLabel("Topics") }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FCategories.ALL.forEach { c -> GlassChip(if (Lang.bn) c.bangla else c.label, false, { go(c.query) }) }
                }
            }
            item { SectionLabel("Fatwa websites") }
            item { FatwaSourcesCard() }
            item { Spacer(Modifier.height(12.dp)); MuftiNote() }
        } else {
            // Quran and hadith first: they come from the phone, so they show at once and work offline.
            if (localFor == s.searched && quran.isNotEmpty()) {
                item { SectionLabel(tr("From the Quran") + " · " + num(quran.size.toString())) }
                items(quran.take(3), key = { "q${it.surah}:${it.ayah}" }) { hit ->
                    val su = Quran.surah(hit.surah)
                    GlassCard(Modifier.padding(bottom = 10.dp), padding = 14.dp, onClick = { app.nav.go(Route.Reader(hit.surah, hit.ayah)) }) {
                        Pill(surahName(su) + " " + num("${hit.surah}:${hit.ayah}"))
                        Spacer(Modifier.height(8.dp))
                        ArabicText(Quran.arabic(hit.surah, hit.ayah), 20, quran = true)
                        Text(if (Lang.bn || hit.lang == "bn") Quran.bangla(hit.surah, hit.ayah) else Quran.english(hit.surah, hit.ayah),
                            style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (localFor == s.searched && hadith.isNotEmpty()) {
                item { SectionLabel(tr("From hadith") + " · " + num(hadith.size.toString())) }
                items(hadith.take(3), key = { "h" + it.book + it.number }) { h ->
                    HadithCard(h, short = true) { app.nav.go(Route.Chapter(h.book, h.section, h.number)) }
                }
            }
            item { SectionLabel("Fatwa answers") }
            if (s.running) item {
                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(tr("Searching the fatwa websites…"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(s.hits, key = { "f" + it.url }) { h ->
                FatwaHitRow(h) { app.nav.go(Route.Answer(h.url)) }
                Spacer(Modifier.height(10.dp))
            }
            if (s.offline.isNotEmpty()) {
                item { SectionLabel("On this phone") }
                items(s.offline, key = { "o" + it.url }) { e ->
                    FatwaEntryRow(e, offlineMark = true) { app.nav.go(Route.Answer(e.url)) }
                    Spacer(Modifier.height(10.dp))
                }
            }
            if (!s.running && s.hits.isEmpty()) item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Bubble(Icons.Filled.CloudOff, size = 34.dp); Spacer(Modifier.width(12.dp))
                        Text(tr("No fatwa answers found"), style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    SmallNote("Try other Bangla words, a shorter search, or another spelling (for example নামায / নামাজ).")
                    Spacer(Modifier.height(12.dp))
                    GhostButton("Search again", { go(s.searched) }, icon = Icons.Filled.Refresh)
                }
            }
            s.notes.forEach { n -> item { SmallNote(n, Modifier.padding(start = 6.dp, top = 6.dp)) } }
            item { Spacer(Modifier.height(12.dp)); MuftiNote() }
        }
        item { PageSpace() }
    }
}

@Composable
fun FatwaSourcesCard() {
    GlassCard(padding = 16.dp) {
        FSources.ALL.forEachIndexed { i, src ->
            if (i > 0) SoftDivider(Modifier.padding(vertical = 10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Bubble(Icons.Filled.Verified, size = 32.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(src.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                    SmallNote(if (src.hanafi) "Hanafi" else "Not Hanafi: may differ from Hanafi rulings")
                }
                AccentSwitch(src.id in FatwaStore.enabled, { FatwaStore.setSource(src.id, it) }, src.name)
            }
        }
        Spacer(Modifier.height(10.dp))
        SmallNote("Answers are read live from these websites and always shown with a link to the original.")
    }
}

@Composable
fun MuftiNote(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f))
            .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f), shape).padding(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(Icons.Filled.Info, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(tr("These answers are general guidance from their scholars. For a ruling about your own situation, ask a trusted local mufti."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun SourceTag(sourceId: String) {
    val src = FSources.byId(sourceId)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Pill(src?.name ?: tr("Web page"), color = if (src?.hanafi == false) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary)
        if (src != null) {
            Spacer(Modifier.width(6.dp))
            Text(tr(if (src.hanafi) "Hanafi" else "Not Hanafi"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun FatwaHitRow(h: FHit, onClick: () -> Unit) {
    GlassCard(onClick = onClick, padding = 16.dp) {
        SourceTag(h.sourceId)
        Spacer(Modifier.height(8.dp))
        Text(h.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (h.snippet.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(h.snippet, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (FatwaStore.hasOffline(h.url)) { Spacer(Modifier.height(6.dp)); SmallNote("Saved on this phone", color = MaterialTheme.colorScheme.primary) }
    }
}

private val askDate = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH)
fun fatwaTime(t: Long): String = if (t <= 0) "" else num(askDate.format(Date(t)))

@Composable
fun FatwaEntryRow(e: FEntry, offlineMark: Boolean = false, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    GlassCard(onClick = onClick, padding = 16.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                SourceTag(e.sourceId)
                Spacer(Modifier.height(8.dp))
                Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                SmallNote(if (offlineMark) tr("Saved on this phone · opens without internet") else fatwaTime(e.time))
            }
            if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
        }
    }
}

@Composable
fun FatwaAnswerScreen(url: String) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    var answer by remember(url) { mutableStateOf(FatwaStore.answer(url)) }
    var loading by remember(url) { mutableStateOf(true) }
    var offlineOnly by remember(url) { mutableStateOf(false) }
    var attempt by remember(url) { mutableIntStateOf(0) }
    var saved by remember(url) { mutableStateOf(FatwaStore.isSaved(url)) }
    val hint = remember(url) { app.ask.hits.firstOrNull { it.url == url }?.title ?: (FatwaStore.saved + FatwaStore.history).firstOrNull { it.url == url }?.title ?: "" }

    LaunchedEffect(url, attempt) {
        loading = true; offlineOnly = false
        // Never wait forever: the page gets 30 seconds, then the copy on the phone (if any) is shown.
        val fresh = kotlinx.coroutines.withTimeoutOrNull(30_000) { runCatching { Finder.read(url) }.getOrNull() }
        if (fresh != null) { answer = fresh; FatwaStore.opened(fresh) }
        else if (answer != null) { offlineOnly = true; FatwaStore.opened(answer!!) }
        loading = false
    }
    val scale = FatwaStore.fontScale
    val src = FSources.byId(answer?.sourceId ?: FSources.forUrl(url)?.id ?: "")

    Page {
        item { PageHeader("Answer", src?.name ?: "", app.nav::back) }
        item {
            Text(answer?.title ?: hint, style = MaterialTheme.typography.titleLarge.copy(fontSize = (21 * scale).sp, lineHeight = (29 * scale).sp))
            Spacer(Modifier.height(10.dp))
            SourceTag(src?.id ?: "")
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassCircleButton(if (saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, if (saved) "Remove from saved" else "Save", {
                    answer?.let { saved = FatwaStore.toggleSaved(it) }
                    Toast.makeText(ctx, tr(if (saved) "Saved. It opens without internet too." else "Removed from saved."), Toast.LENGTH_SHORT).show()
                }, size = 40.dp)
                GlassCircleButton(Icons.Filled.Share, "Share", { answer?.let { shareText(ctx, it.shareText()) } }, size = 40.dp)
                GlassCircleButton(Icons.Filled.ContentCopy, "Copy text", { answer?.let { copyText(ctx, it.shareText()) } }, size = 40.dp)
                GlassCircleButton(Icons.Filled.TextDecrease, "Smaller text", { FatwaStore.changeFont(FatwaStore.fontScale - 0.1f) }, size = 40.dp)
                GlassCircleButton(Icons.Filled.TextIncrease, "Bigger text", { FatwaStore.changeFont(FatwaStore.fontScale + 0.1f) }, size = 40.dp)
                Spacer(Modifier.weight(1f))
                if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
            }
            if (offlineOnly) { Spacer(Modifier.height(10.dp)); SmallNote(tr("Could not reach the website: showing the copy kept on this phone."), color = MaterialTheme.colorScheme.secondary) }
            Spacer(Modifier.height(14.dp))
        }
        val a = answer
        if (a == null && loading) item { LoadingNote() }
        if (a == null && !loading) item {
            GlassCard {
                Text(tr("Could not open this answer"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                SmallNote("Check the internet and try again, or open the original page in your browser.")
                Spacer(Modifier.height(12.dp))
                GhostButton("Try again", { attempt++ }, icon = Icons.Filled.Refresh)
                Spacer(Modifier.height(8.dp))
                GhostButton("Open original page", { openWebPage(ctx, url) }, icon = Icons.Filled.Language)
            }
        }
        if (a != null) {
            item {
                GlassCard(padding = 18.dp) {
                    SelectionContainer {
                        Column {
                            a.paras.forEachIndexed { i, p ->
                                val head = p.length < 40 && (p.startsWith("প্রশ্ন") || p.startsWith("উত্তর") || p.startsWith("জবাব") ||
                                    p.startsWith("সমাধান") || p.endsWith(":") || p.endsWith("ঃ"))
                                Text(p, style = MaterialTheme.typography.bodyLarge.copy(fontSize = (16.5 * scale).sp, lineHeight = (27 * scale).sp,
                                    fontWeight = if (head) FontWeight.Bold else FontWeight.Normal),
                                    color = if (head) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                if (i < a.paras.lastIndex) Spacer(Modifier.height(10.dp))
                            }
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
                GhostButton("Open original page", { openWebPage(ctx, a.url) }, icon = Icons.Filled.Language)
                Spacer(Modifier.height(12.dp))
                MuftiNote()
                Spacer(Modifier.height(8.dp))
                SmallNote(tr("Text read from %s. SYED Islam does not write or change answers.").format(src?.name ?: tr("the original website")), Modifier.padding(horizontal = 6.dp))
            }
        }
        item { PageSpace() }
    }
}

fun openWebPage(ctx: Context, url: String) {
    runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { Toast.makeText(ctx, tr("No browser found to open the page."), Toast.LENGTH_SHORT).show() }
}

@Composable
fun AskSavedScreen() {
    val app = LocalApp.current
    var tab by remember { mutableIntStateOf(0) }
    Page {
        item { PageHeader("Saved answers", "Open without internet", app.nav::back) }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassChip("Saved", tab == 0, { tab = 0 })
                GlassChip("History", tab == 1, { tab = 1 })
            }
        }
        val list = if (tab == 0) FatwaStore.saved.toList() else FatwaStore.history.toList()
        if (list.isEmpty()) item {
            EmptyNote(if (tab == 0) "Nothing saved yet" else "No history yet",
                if (tab == 0) "Tap the bookmark on an answer to keep it here." else "Answers you open show here.")
        }
        items(list, key = { "s$tab" + it.url }) { e ->
            FatwaEntryRow(e, trailing = {
                SmallIcon(if (tab == 0) Icons.Filled.Close else Icons.Filled.History, if (tab == 0) "Remove from saved" else "Remove from history") {
                    if (tab == 0) FatwaStore.unsave(e.url) else FatwaStore.removeHistory(e.url)
                }
            }) { app.nav.go(Route.Answer(e.url)) }
            Spacer(Modifier.height(10.dp))
        }
        if (tab == 1 && list.isNotEmpty()) item { GhostButton("Clear history", { FatwaStore.clearHistory() }) }
        item { PageSpace() }
    }
}
