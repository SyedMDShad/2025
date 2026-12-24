package bd.shad.islam

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

const val BISMILLAH = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"

@Composable
fun LoadingNote() {
    Row(Modifier.fillMaxWidth().padding(30.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        SmallNote("Loading…")
    }
}

@Composable
fun QuranHome() {
    val app = LocalApp.current
    val s = app.settings
    var mode by rememberSaveable { mutableIntStateOf(0) }
    Page {
        item {
            LargeTitle("Quran", "Al-Quran al-Karim") {
                GlassCircleButton(Icons.Filled.Search, "Search the Quran", { app.nav.go(Route.QuranSearch) })
            }
        }
        if (!Quran.ready) { item { LoadingNote() }; return@Page }
        if (s.lastSurah > 0) item {
            val su = Quran.surah(s.lastSurah)
            GlassCard(Modifier.padding(bottom = 14.dp), strong = true, onClick = { app.nav.go(Route.Reader(s.lastSurah, s.lastAyah.coerceAtLeast(1))) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bubble(Icons.Filled.Bookmark, filled = true)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        SmallNote("Continue where you stopped")
                        Text(surahName(su) + ", " + tr("ayah") + " " + num(s.lastAyah.coerceAtLeast(1)), style = MaterialTheme.typography.titleMedium)
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { KhatmCard() }
        item { WholeQuranCard() }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                listOf("Surah", "Juz", "Bookmarks").forEachIndexed { i, t ->
                    GlassChip(t, mode == i, { mode = i }, Modifier.weight(1f), compact = true)
                }
            }
        }
        when (mode) {
            0 -> items(Quran.surahs, key = { it.n }) { su ->
                GroupRow(first = su.n == 1, last = su.n == 114, onClick = { app.nav.go(Route.Reader(su.n, 1)) }) {
                    StarNumber(su.n)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(surahName(su), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        SmallNote(surahMeaning(su) + " · " + tr(su.type) + " · " + num(su.count) + " " + tr("ayahs"), Modifier, MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(su.ar, fontFamily = ArabicFont, fontSize = 20.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
            1 -> items(30) { j ->
                val (js, ja) = Quran.juzStarts[j]
                GroupRow(first = j == 0, last = j == 29, onClick = { app.nav.go(Route.Reader(js, ja)) }) {
                    StarNumber(j + 1)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tr("Juz") + " " + num(j + 1), style = MaterialTheme.typography.titleMedium)
                        SmallNote(tr("Starts at") + " " + surahName(Quran.surah(js)) + " " + num("$js:$ja"))
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            else -> {
                val marks = app.marks.quran.sortedByDescending { it.time }
                if (marks.isEmpty()) item { EmptyNote("No bookmarks yet", "Tap the bookmark sign on any ayah to keep it here.") }
                items(marks, key = { "${it.surah}:${it.ayah}" }) { m ->
                    GroupRow(first = m == marks.first(), last = m == marks.last(), onClick = { app.nav.go(Route.Reader(m.surah, m.ayah)) }) {
                        Bubble(Icons.Filled.Bookmark, size = 38.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(surahName(Quran.surah(m.surah)) + " " + num("${m.surah}:${m.ayah}"), style = MaterialTheme.typography.titleMedium)
                            SmallNote(if (s.showBangla) Quran.bangla(m.surah, m.ayah) else Quran.english(m.surah, m.ayah),
                                Modifier, MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item { TabBarSpace() }
    }
}

@Composable
fun QuranReader(surahN: Int, startAyah: Int) {
    val app = LocalApp.current
    val s = app.settings
    val ctx = LocalContext.current
    if (!Quran.ready) { Page { item { PageHeader("Quran", "", app.nav::back) }; item { LoadingNote() } }; return }
    val su = Quran.surah(surahN)
    // Item 0 is the page header, item 1 the surah card, then one item per ayah.
    val state = rememberLazyListState(initialFirstVisibleItemIndex = if (startAyah > 1) startAyah + 1 else 0)
    LaunchedEffect(surahN) {
        snapshotFlow { state.firstVisibleItemIndex }.collectLatest { i ->
            delay(600)
            s.lastSurah = surahN
            s.lastAyah = (i - 1).coerceIn(1, su.count)
        }
    }
    LaunchedEffect(QuranPlayer.ayah) {
        if (QuranPlayer.surah == surahN && QuranPlayer.ayah > 0) {
            val target = QuranPlayer.ayah + 1
            val visible = state.layoutInfo.visibleItemsInfo.map { it.index }
            if (target !in visible.dropLast(1)) state.animateScrollToItem(target)
        }
    }
    // Translations picked in Settings that come from the library, read once per surah.
    var trBn by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var trEn by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    LaunchedEffect(surahN, s.bnEdition, s.enEdition, Library.version) {
        withContext(Dispatchers.IO) {
            trBn = if (s.bnEdition.isBlank()) emptyMap() else runCatching { Lib.quranSurah(ctx, s.bnEdition, surahN) }.getOrDefault(emptyMap())
            trEn = if (s.enEdition.isBlank()) emptyMap() else runCatching { Lib.quranSurah(ctx, s.enEdition, surahN) }.getOrDefault(emptyMap())
        }
    }
    SideEffect {
        QuranPlayer.meaning = { s0, a0 ->
            if (s0 != surahN) (if (Lang.bn) Quran.bangla(s0, a0) else Quran.english(s0, a0))
            else if (Lang.bn) trBn[a0] ?: Quran.bangla(s0, a0) else trEn[a0] ?: Quran.english(s0, a0)
        }
    }
    Box(Modifier.fillMaxSize()) {
        Page(state) {
            item { PageHeader(surahName(su), surahMeaning(su) + " · " + num(su.count) + " " + tr("ayahs"), app.nav::back) }
            item {
                val shape = RoundedCornerShape(28.dp)
                Column(Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(shape).background(AccentBrush).padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(su.ar, fontFamily = ArabicFont, fontSize = 34.sp, color = Color.White)
                    Text(tr(su.type) + " · " + tr("Surah") + " " + num(su.n) + " · " + tr("Juz") + " " + num(Quran.juzOf(su.n, 1)),
                        color = Champagne, style = MaterialTheme.typography.labelLarge)
                    if (su.n != 1 && su.n != 9) {
                        Spacer(Modifier.height(14.dp))
                        Text(BISMILLAH, fontFamily = QuranFont, fontSize = 26.sp, color = Color.White, textAlign = TextAlign.Center)
                        if (s.showPron) Text("বিসমিল্লাহির রাহমানির রাহীম", color = Color.White, fontSize = (s.textSize + 2).sp, fontWeight = FontWeight.Medium)
                    }
                    if (s.showPron) {
                        Spacer(Modifier.height(8.dp))
                        Text(tr("Bangla pronunciation is approximate. Learn correct recitation from a teacher."),
                            color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, textAlign = TextAlign.Center)
                    }
                }
            }
            item { ListenCard(su) }
            items(su.count, key = { it }) { i -> AyahCard(su, i + 1, trBn[i + 1], trEn[i + 1]) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                    if (su.n > 1) GhostButton("Previous surah", { app.nav.back(); app.nav.go(Route.Reader(su.n - 1, 1)) }, Modifier.weight(1f))
                    if (su.n < 114) GhostButton("Next surah", { app.nav.back(); app.nav.go(Route.Reader(su.n + 1, 1)) }, Modifier.weight(1f))
                }
            }
            item { Spacer(Modifier.height(if (QuranPlayer.playing) 90.dp else 0.dp)); PageSpace() }
        }
        if (QuranPlayer.playing || QuranPlayer.error.isNotBlank()) {
            MiniPlayer(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp), inReader = true)
        }
    }
}

@Composable
private fun AyahCard(su: Surah, a: Int, bnText: String?, enText: String?) {
    val app = LocalApp.current
    val s = app.settings
    val ctx = LocalContext.current
    val on = QuranPlayer.isOn(su.n, a)
    val marked = app.marks.hasQuran(su.n, a)
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(shape)
            .background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else Glass.fill())
            .border(1.dp, if (on) SolidColor(MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)) else Glass.edge(), shape)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StarNumber(a, size = 36.dp)
            Spacer(Modifier.width(8.dp))
            SmallNote(num("${su.n}:$a") + if (a in su.sajda) " · " + tr("Sajdah") else "", Modifier.weight(1f))
            SmallIcon(Icons.AutoMirrored.Filled.MenuBook, "Tafsir of ayah $a") { app.nav.go(Route.Tafsir(su.n, a)) }
            SmallIcon(if (on) Icons.Filled.Stop else Icons.Filled.PlayArrow, if (on) "Stop" else "Play ayah $a") {
                if (on) QuranPlayer.stop() else QuranPlayer.play(su.n, a, s.reciter)
            }
            SmallIcon(if (marked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder, if (marked) "Remove bookmark" else "Bookmark ayah $a") {
                app.marks.toggleQuran(su.n, a)
            }
            SmallIcon(Icons.Filled.ContentCopy, "Copy ayah $a") { copyText(ctx, ayahText(su, a, s)) }
            SmallIcon(Icons.Filled.Share, "Share ayah $a") { shareText(ctx, ayahText(su, a, s)) }
        }
        Spacer(Modifier.height(10.dp))
        ArabicText(Quran.arabic(su.n, a), s.arabicSize, quran = true)
        if (s.showPron) PronText(Quran.pron(su.n, a), s.textSize + 3)
        if (s.showBangla) { Spacer(Modifier.height(10.dp)); BodyText(bnText ?: Quran.bangla(su.n, a), s.textSize) }
        if (s.showEnglish) { Spacer(Modifier.height(8.dp)); BodyText(enText ?: Quran.english(su.n, a), s.textSize - 1, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

fun ayahText(su: Surah, a: Int, s: Settings): String = buildString {
    append(Quran.arabic(su.n, a)).append("\n\n")
    if (s.showBangla) append(Quran.bangla(su.n, a)).append("\n\n")
    if (s.showEnglish) append(Quran.english(su.n, a)).append("\n\n")
    append("(" + surahName(su) + " " + num("${su.n}:$a") + ")")
}

@Composable
fun SmallIcon(icon: ImageVector, desc: String, size: Dp = 38.dp, tint: Color = MaterialTheme.colorScheme.primary, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size / 2)).clickable(onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
fun MiniPlayer(modifier: Modifier = Modifier, inReader: Boolean = false) {
    val app = LocalApp.current
    val shape = RoundedCornerShape(26.dp)
    Row(
        modifier.padding(horizontal = 16.dp).fillMaxWidth().height(60.dp)
            .shadow(if (isDark()) 0.dp else 16.dp, shape, ambientColor = Wine, spotColor = Wine)
            .clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (QuranPlayer.playing) {
            if (QuranPlayer.loading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
            else Icon(Icons.Filled.GraphicEq, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(surahName(Quran.surah(QuranPlayer.surah)) + " · " + tr("ayah") + " " + num(QuranPlayer.ayah), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                SmallNote(Reciters.firstOrNull { it.id == app.settings.reciter }?.name ?: "")
            }
            if (!inReader) SmallIcon(Icons.AutoMirrored.Filled.OpenInNew, "Open surah") { app.nav.go(Route.Reader(QuranPlayer.surah, QuranPlayer.ayah)) }
            SmallIcon(Icons.Filled.Stop, "Stop recitation") { QuranPlayer.stop() }
        } else {
            Icon(Icons.Filled.WifiOff, null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(12.dp))
            Text(QuranPlayer.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 2)
            SmallIcon(Icons.Filled.Close, "Close") { QuranPlayer.clearError() }
        }
    }
}

@Composable
fun QuranSearchScreen() {
    val app = LocalApp.current
    val s = app.settings
    var q by rememberSaveable { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<Quran.Hit>?>(null) }
    LaunchedEffect(q) {
        if (q.isBlank()) { hits = null; return@LaunchedEffect }
        delay(350)
        hits = withContext(Dispatchers.Default) { Quran.search(q) }
    }
    Page {
        item { PageHeader("Search the Quran", "Arabic, Bangla, English or 2:255", app.nav::back) }
        item { SearchBox(q, { q = it }, "Word or surah:ayah"); Spacer(Modifier.height(14.dp)) }
        val h = hits
        if (h != null) {
            item { SmallNote(if (h.isEmpty()) "Nothing found." else if (h.size >= 300) "First 300 ayahs" else "${h.size} ayahs", Modifier.padding(start = 6.dp, bottom = 8.dp)) }
            items(h, key = { "${it.surah}:${it.ayah}" }) { hit ->
                val su = Quran.surah(hit.surah)
                GlassCard(Modifier.padding(bottom = 10.dp), padding = 14.dp, onClick = { app.nav.go(Route.Reader(hit.surah, hit.ayah)) }) {
                    Pill(surahName(su) + " " + num("${hit.surah}:${hit.ayah}"))
                    Spacer(Modifier.height(8.dp))
                    ArabicText(Quran.arabic(hit.surah, hit.ayah), 20, quran = true)
                    val t = when (hit.lang) { "en" -> Quran.english(hit.surah, hit.ayah); "bn" -> Quran.bangla(hit.surah, hit.ayah)
                        else -> if (s.showBangla) Quran.bangla(hit.surah, hit.ayah) else Quran.english(hit.surah, hit.ayah) }
                    Text(t, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        item { PageSpace() }
    }
}


/** Repeat each ayah (for memorising) and keep this surah's recitation on the phone. */
@Composable
private fun ListenCard(su: Surah) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val s = app.settings
    val dir = ctx.filesDir
    val v = AudioStore.version
    val key = AudioStore.key(s.reciter, su.n)
    val p = AudioStore.progress[key]
    val saved = remember(v, s.reciter, su.n) { AudioStore.saved(dir, s.reciter, su.n) }
    GlassCard(Modifier.padding(bottom = 12.dp), padding = 14.dp) {
        Text(tr("Play each ayah"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 3, 5, 10).forEach { n ->
                GlassChip(num(n) + " " + tr(if (n == 1) "time" else "times"), s.repeat == n, { s.repeat = n; QuranPlayer.repeat = n }, Modifier.weight(1f), compact = true)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Then say the meaning"), style = MaterialTheme.typography.titleSmall)
                SmallNote(if (Lang.bn) "বাংলা অর্থ ফোনের কণ্ঠে পড়া হবে" else "The translation is read by the phone's voice")
            }
            androidx.compose.material3.Switch(s.speakMeaning, { s.speakMeaning = it; QuranPlayer.speakMeaning = it })
        }
        if (s.speakMeaning && Speaker.missing) {
            SmallNote(if (Lang.bn) "ফোনে বাংলা কণ্ঠ নেই। ফোনের টেক্সট টু স্পিচ সেটিংসে বাংলা ভাষা যোগ করুন।" else "The phone has no voice for this language yet. Add it in the phone's text-to-speech settings.",
                Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.error)
            GhostButton("Open voice settings", { Speaker.openVoiceSettings(ctx) }, Modifier.padding(top = 6.dp), icon = Icons.Filled.RecordVoiceOver)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr(if (saved) "Recitation saved on this phone" else "Listen without internet"), style = MaterialTheme.typography.titleSmall)
                SmallNote(Reciters.firstOrNull { it.id == s.reciter }?.name ?: "")
            }
            when {
                p != null -> Text(num((p * 100).toInt()) + "%", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                saved -> SmallIcon(Icons.Filled.DeleteOutline, tr("Remove saved recitation")) { AudioStore.remove(dir, s.reciter, su.n) }
                else -> SmallIcon(Icons.Filled.Download, tr("Save this surah's recitation")) { AudioStore.download(dir, s.reciter, su.n) }
            }
        }
    }
}

/** A plan to finish the Quran in a set number of days, measured by where you stopped reading. */
@Composable
fun KhatmCard() {
    val app = LocalApp.current
    val s = app.settings
    val today = placeNow(s).toLocalDate()
    GlassCard(Modifier.padding(bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(Icons.Filled.Flag, size = 38.dp)
            Spacer(Modifier.width(12.dp))
            Text(tr("Khatm plan"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (s.khatmDays > 0) SmallIcon(Icons.Filled.Close, tr("Stop the plan")) { s.khatmDays = 0 }
        }
        Spacer(Modifier.height(8.dp))
        if (s.khatmDays <= 0) {
            SmallNote("Finish the whole Quran in")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(7, 15, 30, 60).forEach { d ->
                    GlassChip(num(d) + " " + tr("days"), false, { s.khatmDays = d; s.khatmStart = today.toString() }, Modifier.weight(1f), compact = true)
                }
            }
        } else {
            val start = runCatching { java.time.LocalDate.parse(s.khatmStart) }.getOrDefault(today)
            val day = (java.time.temporal.ChronoUnit.DAYS.between(start, today).toInt() + 1).coerceAtLeast(1)
            val doneIdx = if (s.lastSurah > 0) Quran.index(s.lastSurah, s.lastAyah.coerceAtLeast(1)) + 1 else 0
            val targetIdx = (6236L * day.coerceAtMost(s.khatmDays) / s.khatmDays).toInt().coerceIn(1, 6236)
            val (ts, ta) = Quran.ofIndex(targetIdx - 1)
            val done = doneIdx / 6236f
            androidx.compose.material3.LinearProgressIndicator(progress = { done }, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            Text(tr("Day") + " " + num(day) + " / " + num(s.khatmDays) + " · " + num((done * 100).toInt()) + "% " + tr("read"), style = MaterialTheme.typography.bodyMedium)
            SmallNote(if (doneIdx >= targetIdx) tr("You are on plan for today.") else tr("Today, read up to") + " " + surahName(Quran.surah(ts)) + " " + num("$ts:$ta") + " (" + tr("Juz") + " " + num(Quran.juzOf(ts, ta)) + ")")
        }
    }
}
