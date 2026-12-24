package bd.shad.islam

import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HadithHome() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val v = Library.version
    val ready = remember(v) { HadithBooks.associate { it.id to HadithStore.isReady(ctx, it.id) } }
    Page {
        item {
            LargeTitle("Hadith", "Sayings of the Prophet") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassCircleButton(Icons.Filled.Bookmarks, "Saved hadith", { app.nav.go(Route.HadithMarks) })
                    GlassCircleButton(Icons.Filled.Search, "Search hadith", { app.nav.go(Route.HadithSearch) })
                }
            }
        }
        item {
            AskBar("Search all hadith", Icons.Filled.Search) { app.nav.go(Route.HadithSearch) }
            Spacer(Modifier.height(12.dp))
        }
        if (!Library.ready(ctx)) item { LibraryCard(Modifier.padding(bottom = 12.dp)) }
        item {
            GlassCard(Modifier.padding(bottom = 12.dp), strong = true, onClick = { app.nav.go(Route.Enc()) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bubble(Icons.Filled.Lightbulb, filled = true)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tr("Hadith explained"), style = MaterialTheme.typography.titleMedium)
                        SmallNote("Bangla translation, explanation and lessons")
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(HadithBooks, key = { it.id }) { b ->
            GroupRow(first = b == HadithBooks.first(), last = b == HadithBooks.last(), onClick = { app.nav.go(Route.Book(b.id)) }) {
                Bubble(Icons.Filled.AutoStories, size = 40.dp, filled = ready[b.id] == true || b.bundled)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (Lang.bn) b.bangla else b.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (Lang.bn) b.name else b.bangla, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    SmallNote(num(b.count) + " " + tr(if (ready[b.id] == true) "hadith" else "hadith · comes with the library"),
                        color = if (ready[b.id] == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { TabBarSpace() }
    }
}

@Composable
fun HadithBookScreen(bookId: String) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val b = hadithBook(bookId)
    val v = Library.version
    var bundledReady by remember { mutableStateOf(!b.bundled || HadithStore.isReady(ctx, b.id)) }
    var bundledError by remember { mutableStateOf("") }
    if (b.bundled && !bundledReady) LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            runCatching { HadithStore.prepareBundled(ctx, b) }.onFailure { Log.e(TAG, "bundled ${b.id}", it); bundledError = "Could not open this book." }
        }
        bundledReady = true
    }
    val ready = bundledReady && remember(v, bundledReady) { HadithStore.isReady(ctx, b.id) }
    var sections by remember { mutableStateOf<List<HadithSection>?>(null) }
    LaunchedEffect(ready, v, Lang.bn) {
        if (ready) withContext(Dispatchers.IO) { sections = HadithStore.sections(ctx, b.id) }
        else sections = null
    }
    var q by rememberSaveable { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<HadithItem>?>(null) }
    LaunchedEffect(q, ready) {
        if (q.isBlank() || !ready) { hits = null; return@LaunchedEffect }
        delay(400)
        hits = withContext(Dispatchers.IO) { HadithStore.search(ctx, q, 100, b.id) }
    }
    Page {
        item { PageHeader(if (Lang.bn) b.bangla else b.name, if (Lang.bn) b.name else b.bangla, app.nav::back) }
        if (bundledError.isNotBlank()) item { EmptyNote("Sorry", bundledError) }
        if (!ready) {
            item { LibraryCard() }
        } else {
            item { SearchBox(q, { q = it }, tr("Search in this book")); Spacer(Modifier.height(12.dp)) }
            val h = hits
            if (h != null) {
                item { SmallNote(if (h.isEmpty()) tr("Nothing found.") else num(h.size) + " " + tr("hadith") + if (h.size >= 100) " " + tr("(first 100)") else "", Modifier.padding(start = 6.dp, bottom = 8.dp)) }
                items(h, key = { "s" + it.number }) { HadithCard(it, short = true) { app.nav.go(Route.Chapter(b.id, it.section, it.number)) } }
            } else {
                val secs = sections
                if (secs == null) item { LoadingNote() } else items(secs, key = { it.n }) { sec ->
                    GroupRow(first = sec == secs.first(), last = sec == secs.last(), onClick = { app.nav.go(Route.Chapter(b.id, sec.n)) }) {
                        StarNumber(sec.n, size = 38.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(sec.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            SmallNote(num(sec.count) + " " + tr("hadith"))
                        }
                    }
                }
            }
        }
        item { PageSpace() }
    }
}

@Composable
fun HadithCard(h: HadithItem, short: Boolean = false, onOpen: (() -> Unit)? = null) {
    val app = LocalApp.current
    val s = app.settings
    val ctx = LocalContext.current
    val b = hadithBook(h.book)
    val marked = app.marks.hasHadith(h.book, h.number)
    GlassCard(Modifier.padding(bottom = 12.dp), padding = 16.dp, onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pill(bookShort(b) + " " + num(h.number))
            Spacer(Modifier.weight(1f))
            SmallIcon(if (marked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder, if (marked) "Remove from saved" else "Save hadith ${h.number}") {
                app.marks.toggleHadith(h.book, h.number)
            }
            SmallIcon(Icons.Filled.ContentCopy, "Copy hadith ${h.number}") { copyText(ctx, hadithText(h, s)) }
            SmallIcon(Icons.Filled.Share, "Share hadith ${h.number}") { shareText(ctx, hadithText(h, s)) }
        }
        if (h.grades.isNotBlank()) SmallNote(tr("Grade") + ": " + gradeText(h.grades), Modifier.padding(top = 4.dp))
        val max = if (short) 6 else Int.MAX_VALUE
        if (s.hadithArabic && h.arabic.isNotBlank() && !short) { Spacer(Modifier.height(10.dp)); ArabicText(h.arabic, (s.arabicSize - 6).coerceAtLeast(18)) }
        if (s.hadithBangla && h.bangla.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(h.bangla, style = MaterialTheme.typography.bodyLarge.copy(fontSize = s.textSize.sp),
                maxLines = max, overflow = TextOverflow.Ellipsis)
        }
        if (s.hadithEnglish && h.english.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(h.english, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = max, overflow = TextOverflow.Ellipsis)
        }
        if (!s.hadithBangla && !s.hadithEnglish && short) {
            Spacer(Modifier.height(8.dp)); ArabicText(h.arabic.take(300), 18)
        }
    }
}

fun hadithText(h: HadithItem, s: Settings): String = buildString {
    if (s.hadithArabic && h.arabic.isNotBlank()) append(h.arabic).append("\n\n")
    if (s.hadithBangla && h.bangla.isNotBlank()) append(h.bangla).append("\n\n")
    if (s.hadithEnglish && h.english.isNotBlank()) append(h.english).append("\n\n")
    append("(" + (if (Lang.bn) hadithBook(h.book).bangla else hadithBook(h.book).name) + " " + num(h.number) + ")")
}

@Composable
fun HadithChapterScreen(bookId: String, section: Int, focus: String) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val b = hadithBook(bookId)
    var list by remember { mutableStateOf<List<HadithItem>?>(null) }
    var name by remember { mutableStateOf("") }
    val state = rememberLazyListState()
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            if (b.bundled) runCatching { HadithStore.prepareBundled(ctx, b) }
            name = HadithStore.sections(ctx, b.id).firstOrNull { it.n == section }?.name ?: (tr("Chapter") + " " + num(section))
            list = HadithStore.load(ctx, b.id, section)
        }
        val i = list?.indexOfFirst { it.number == focus } ?: -1
        if (i >= 0) state.scrollToItem(i + 1)
    }
    Page(state) {
        item { PageHeader(name.ifBlank { b.name }, if (Lang.bn) b.bangla else b.name, app.nav::back) }
        val l = list
        if (l == null) item { LoadingNote() }
        else if (l.isEmpty()) item { LibraryCard() }
        else items(l, key = { it.number }) { HadithCard(it) }
        item { PageSpace() }
    }
}

@Composable
fun HadithSearchScreen() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    var q by rememberSaveable { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<HadithItem>?>(null) }
    var searching by remember { mutableStateOf(false) }
    val readyBooks = remember(Library.version) {
        HadithBooks.filter { it.bundled || HadithStore.isReady(ctx, it.id) }
    }
    LaunchedEffect(q) {
        if (q.isBlank()) { hits = null; return@LaunchedEffect }
        delay(450)
        searching = true
        hits = withContext(Dispatchers.IO) {
            HadithBooks.filter { it.bundled }.forEach { runCatching { HadithStore.prepareBundled(ctx, it) } }
            HadithStore.search(ctx, q)
        }
        searching = false
    }
    Page {
        item { PageHeader("Search hadith", "Bangla, English or Arabic", app.nav::back) }
        item {
            SearchBox(q, { q = it }, "Word to find")
            SmallNote(tr("Searching:") + " " + readyBooks.joinToString(", ") { if (Lang.bn) it.bangla else it.name }, Modifier.padding(start = 6.dp, top = 8.dp, bottom = 10.dp))
        }
        if (searching) item { LoadingNote() }
        val h = hits
        if (h != null && !searching) {
            item { SmallNote(if (h.isEmpty()) tr("Nothing found.") else num(h.size) + " " + tr("hadith") + if (h.size >= 200) " " + tr("(first 200)") else "", Modifier.padding(start = 6.dp, bottom = 8.dp)) }
            items(h, key = { it.book + it.number }) { HadithCard(it, short = true) { app.nav.go(Route.Chapter(it.book, it.section, it.number)) } }
        }
        item { PageSpace() }
    }
}

@Composable
fun HadithMarksScreen() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val marks = app.marks.hadith.sortedByDescending { it.time }
    var items by remember { mutableStateOf<List<Pair<HadithMark, HadithItem?>>?>(null) }
    LaunchedEffect(marks.size) {
        items = withContext(Dispatchers.IO) { marks.map { it to runCatching { HadithStore.one(ctx, it.book, it.number) }.getOrNull() } }
    }
    Page {
        item { PageHeader("Saved hadith", num(marks.size) + " " + tr("saved"), app.nav::back) }
        val l = items
        if (marks.isEmpty()) item { EmptyNote("Nothing saved yet", "Tap the bookmark sign on any hadith to keep it here.") }
        else if (l == null) item { LoadingNote() }
        else items(l, key = { it.first.book + it.first.number }) { (m, h) ->
            if (h != null) HadithCard(h, short = true) { app.nav.go(Route.Chapter(h.book, h.section, h.number)) }
            else GlassCard(Modifier.padding(bottom = 12.dp)) {
                Text((if (Lang.bn) hadithBook(m.book).bangla else hadithBook(m.book).name) + " " + num(m.number), style = MaterialTheme.typography.titleMedium)
                SmallNote("Download the library to read it.")
            }
        }
        item { PageSpace() }
    }
}


fun bookShort(b: HadithBook): String = if (Lang.bn) b.bangla.removePrefix("সহীহ ").removePrefix("সুনানে ").removePrefix("জামে ")
    else b.name.removePrefix("Sahih ").removePrefix("Sunan ")

/** Grades come from the book's English edition ("Sahih (Darussalam)"); the words are shown in Bangla when the app is. */
fun gradeText(g: String): String {
    if (!Lang.bn) return g
    var t = g
    listOf(
        "Sahih Isnaad" to "সনদ সহীহ", "Hasan Sahih" to "হাসান সহীহ", "Sahih" to "সহীহ", "Hasan" to "হাসান",
        "Da'eef" to "যঈফ", "Da'if" to "যঈফ", "Daif" to "যঈফ", "Da`if" to "যঈফ", "Mawdu" to "মাওযূ (জাল)", "Maudu" to "মাওযূ (জাল)",
        "Munkar" to "মুনকার", "Shadh" to "শায", "Mauquf" to "মাওকূফ", "Maqtu" to "মাকতূ", "Jayyid" to "জাইয়িদ",
        "Darussalam" to "দারুসসালাম", "Al-Albani" to "আলবানী", "Zubair Ali Zai" to "যুবাইর আলী যাঈ", "Muhammad Muhyi Al-Din Abdul Hamid" to "মুহিউদ্দীন আবদুল হামীদ",
        "Ahmad Muhammad Shakir" to "আহমাদ শাকির", "Shuaib Al Arnaut" to "শুআইব আরনাউত", "Shu'aib Al Arna'ut" to "শুআইব আরনাউত",
        "Very Weak" to "খুবই দুর্বল", "Weak" to "দুর্বল", "Good" to "উত্তম", "Authentic" to "বিশুদ্ধ"
    ).forEach { (e, b) -> t = t.replace(e, b, ignoreCase = true) }
    return t
}
