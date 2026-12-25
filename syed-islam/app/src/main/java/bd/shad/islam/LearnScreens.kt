package bd.shad.islam

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

data class Dua(val title: String, val ar: String, val q: List<String>, val bn: String, val en: String, val ref: String, val note: String, val bnp: String = "", val tbn: String = "")
data class DuaCat(val name: String, val bn: String, val icon: String, val items: List<Dua>)
data class AllahName(val n: Int, val ar: String, val tr: String, val en: String, val bn: String, val bnp: String = "")
data class GuideItem(val h: String, val en: String, val bn: String, val ar: String, val bnp: String = "", val hbn: String = "")
data class GuideSection(val title: String, val items: List<GuideItem>, val titleBn: String = "")
data class Guide(val title: String, val sub: String, val intro: String, val introBn: String, val sections: List<GuideSection>, val titleBn: String = "", val subBn: String = "")
data class TimeItem(val y: String, val t: String, val en: String, val bn: String, val tbn: String = "")
data class Timeline(val title: String, val sub: String, val intro: String, val items: List<TimeItem>, val titleBn: String = "", val subBn: String = "", val introBn: String = "")
private data class Entry(val title: String, val sub: String, val icon: ImageVector, val go: Route)
data class Word(val ar: String, val en: String, val bn: String, val cat: String, val bnp: String = "", val catBn: String = "")

/** Learning content shipped inside the app; read once and kept in memory. */
object Learn {
    private fun text(ctx: Context, f: String) = ctx.assets.open("learn/$f").bufferedReader().use { it.readText() }
    private fun JSONArray.objs() = (0 until length()).map { getJSONObject(it) }

    private val duaFiles = HashMap<String, List<DuaCat>>()
    fun duas(ctx: Context): List<DuaCat> = cards(ctx, "duas")
    /** From the old namaz lessons app (57): only what stands word for word in the Quran or a hadith book (prep/learn/lessons_check.py). */
    fun lessons(ctx: Context): List<DuaCat> = cards(ctx, "lessons")
    fun cards(ctx: Context, file: String): List<DuaCat> = duaFiles.getOrPut(file) { JSONObject(text(ctx, "$file.json")).getJSONArray("cats").objs().map { c ->
        DuaCat(c.getString("name"), c.optString("bn"), c.optString("icon"), c.getJSONArray("items").objs().map { d ->
            Dua(d.getString("title"), d.optString("ar"), d.optJSONArray("q")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
                d.optString("bn"), d.optString("en"), d.optString("ref"), d.optString("note"), d.optString("bnp"), d.optString("tbn"))
        })
    } }

    private var names: List<AllahName>? = null
    fun names(ctx: Context): List<AllahName> = names ?: JSONArray(text(ctx, "names.json")).objs().map {
        AllahName(it.getInt("n"), it.getString("ar"), it.getString("tr"), it.getString("en"), it.getString("bn"), it.optString("bnp"))
    }.also { names = it }

    private val guides = HashMap<String, Guide>()
    fun guide(ctx: Context, f: String): Guide = guides.getOrPut(f) {
        val o = JSONObject(text(ctx, "$f.json"))
        Guide(o.getString("title"), o.optString("sub"), o.optString("intro"), o.optString("introBn"), o.getJSONArray("sections").objs().map { s ->
            GuideSection(s.getString("title"), s.getJSONArray("items").objs().map { GuideItem(it.optString("h"), it.optString("en"), it.optString("bn"), it.optString("ar"), it.optString("bnp"), it.optString("hbn")) },
                s.optString("titleBn"))
        }, o.optString("titleBn"), o.optString("subBn"))
    }

    private val timelines = HashMap<String, Timeline>()
    fun timeline(ctx: Context, f: String): Timeline = timelines.getOrPut(f) {
        val o = JSONObject(text(ctx, "$f.json"))
        Timeline(o.getString("title"), o.optString("sub"), o.optString("intro"), o.getJSONArray("items").objs().map {
            TimeItem(it.getString("y"), it.getString("t"), it.optString("en"), it.optString("bn"), it.optString("tbn"))
        }, o.optString("titleBn"), o.optString("subBn"), o.optString("introBn"))
    }

    private var words: List<Word>? = null
    fun words(ctx: Context): List<Word> = words ?: JSONArray(text(ctx, "words.json")).objs().map {
        Word(it.getString("ar"), it.getString("en"), it.getString("bn"), it.getString("cat"), it.optString("bnp"), it.optString("catbn"))
    }.also { words = it }
}

fun duaIcon(k: String): ImageVector = when (k) {
    "sleep" -> Icons.Filled.Bedtime; "home" -> Icons.Filled.Home; "mosque" -> Icons.Filled.Mosque; "sun" -> Icons.Filled.WbSunny
    "travel" -> Icons.Filled.DirectionsCar; "moon" -> Icons.Filled.NightsStay; "heart" -> Icons.Filled.Favorite
    "book" -> Icons.AutoMirrored.Filled.MenuBook; else -> Icons.Filled.People
}

@Composable
fun LearnHome() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val duaCount = remember { Learn.duas(ctx).sumOf { it.items.size } }
    val list = listOf(
        Entry("Duas", "$duaCount daily duas from the Quran and hadith", Icons.Filled.FrontHand, Route.Duas()),
        Entry("99 Names of Allah", "Al-Asma al-Husna", Icons.Filled.AutoAwesome, Route.Names),
        Entry("Hadith explained", "Bangla translation, explanation and lessons", Icons.Filled.Lightbulb, Route.Enc()),
        Entry("Wudu", "Step by step, Hanafi", Icons.Filled.WaterDrop, Route.Guide("wudu")),
        Entry("Salah", "How to pray, Hanafi", Icons.Filled.Mosque, Route.Guide("salah")),
        Entry("Namaz and khutba lessons", "Salah words, topics with ayahs and hadith, the prophets in the Quran", Icons.Filled.School, Route.Lessons()),
        Entry("Sirah", "Life of Prophet Muhammad", Icons.Filled.Timeline, Route.Timeline("sirah")),
        Entry("Islamic history", "From the Khulafa to Bengal", Icons.Filled.HistoryEdu, Route.Timeline("history")),
        Entry("Arabic words", "Common words of the Quran", Icons.Filled.Translate, Route.Words),
    )
    Page {
        item { LargeTitle("Learn", "Knowledge") }
        items(list, key = { it.title }) { e ->
            GlassCard(Modifier.padding(bottom = 12.dp), onClick = { app.nav.go(e.go) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bubble(e.icon, size = 46.dp, filled = true)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tr(e.title), style = MaterialTheme.typography.titleMedium)
                        SmallNote(if (e.go is Route.Duas) (if (Lang.bn) num(duaCount) + "টি দৈনন্দিন দোয়া, কুরআন ও হাদীস থেকে" else e.sub) else tr(e.sub))
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { TabBarSpace() }
    }
}

@Composable
fun DuaCategories() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val cats = remember { Learn.duas(ctx) }
    val encCats = remember(Library.version) { Enc.findCats(ctx, listOf("যিকির", "যিকর", "দো‘আ", "দোয়া", "দু‘আ", "দুআ")) }
    Page {
        item { PageHeader("Duas", "From the Quran and authentic hadith", app.nav::back) }
        if (encCats.isNotEmpty()) {
            item { SectionLabel("More duas and dhikr with explanation") }
            items(encCats.size) { i ->
                val c = encCats[i]
                GroupRow(first = i == 0, last = i == encCats.lastIndex, onClick = { app.nav.go(Route.Enc(c.id)) }) {
                    Bubble(Icons.Filled.Lightbulb, size = 40.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.title, style = MaterialTheme.typography.titleMedium)
                        SmallNote(num(c.count) + " " + tr("hadith") + " · HadeethEnc.com")
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item { SectionLabel("Daily duas") }
        }
        items(cats.size) { i ->
            val c = cats[i]
            GroupRow(first = i == 0, last = i == cats.lastIndex, onClick = { app.nav.go(Route.Duas(i)) }) {
                Bubble(duaIcon(c.icon), size = 40.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (Lang.bn) c.bn else c.name, style = MaterialTheme.typography.titleMedium)
                    SmallNote((if (Lang.bn) c.name else c.bn) + " · " + num(c.items.size) + " " + tr("duas"))
                }
                Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { PageSpace() }
    }
}

/** The lessons that came from the namaz app: list of parts; one part opens with DuaList. */
@Composable
fun LessonCategories() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val cats = remember { Learn.lessons(ctx) }
    Page {
        item { PageHeader("Namaz and khutba lessons", "Only what was found word for word in the Quran or a hadith book", app.nav::back) }
        items(cats.size) { i ->
            val c = cats[i]
            GroupRow(first = i == 0, last = i == cats.lastIndex, onClick = { app.nav.go(Route.Lessons(i)) }) {
                Bubble(duaIcon(c.icon), size = 40.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (Lang.bn) c.bn else c.name, style = MaterialTheme.typography.titleMedium)
                    SmallNote(num(c.items.size) + " " + tr("parts"))
                }
                Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            SmallNote("The short Bangla meanings under the hadith are simple renderings. Read the full hadith in the Hadith tab.", Modifier.padding(start = 6.dp, top = 10.dp))
            PageSpace()
        }
    }
}

@Composable
fun DuaList(cat: Int, file: String = "duas") {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val s = app.settings
    val c = remember { Learn.cards(ctx, file)[cat] }
    Page {
        item { PageHeader(if (Lang.bn) c.bn else c.name, if (Lang.bn) c.name else c.bn, app.nav::back) }
        items(c.items, key = { it.title }) { d ->
            val arabic = if (d.q.isNotEmpty() && Quran.ready) d.q.joinToString(" ") { r ->
                val (su, a) = r.split(":").map { it.toInt() }; Quran.arabic(su, a)
            } else d.ar
            GlassCard(Modifier.padding(bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (Lang.bn) d.tbn.ifBlank { d.title } else d.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    val all = listOf(arabic, "(${refText(d.ref)})").filter { it.isNotBlank() }.joinToString("\n\n")
                    SmallIcon(Icons.Filled.ContentCopy, "Copy ${d.title}") { copyText(ctx, all) }
                    SmallIcon(Icons.Filled.Share, "Share ${d.title}") { shareText(ctx, all) }
                }
                if (arabic.isNotBlank()) { Spacer(Modifier.height(10.dp)); ArabicText(arabic, s.arabicSize - 2, quran = d.q.isNotEmpty()) }
                if (s.showPron) {
                    val p = if (d.q.isNotEmpty() && Quran.ready) d.q.joinToString(" ") { r -> val (su, a) = r.split(":").map { it.toInt() }; Quran.pron(su, a) } else d.bnp
                    PronText(p, s.textSize + 2)
                }
                DuaMeaning(d)
                if (d.note.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    if (d.note.any { it in '؀'..'ۿ' } && d.note.none { it in 'a'..'z' }) ArabicText(d.note, 20) else SmallNote(d.note)
                }
                Spacer(Modifier.height(10.dp))
                Pill(refText(d.ref))
            }
        }
        item { PageSpace() }
    }
}

@Composable
fun NamesScreen() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val all = remember { Learn.names(ctx) }
    var q by rememberSaveable { mutableStateOf("") }
    val list = if (q.isBlank()) all else all.filter {
        it.tr.contains(q, true) || it.en.contains(q, true) || it.bn.contains(q) || plainArabic(it.ar).contains(plainArabic(q)) || it.n.toString() == q.trim()
    }
    Page {
        item { PageHeader("99 Names of Allah", "Al-Asma al-Husna", app.nav::back) }
        item {
            GlassCard(Modifier.padding(bottom = 12.dp), padding = 16.dp, onClick = {
                if (Library.ready(ctx)) HadithStore.sectionOf(ctx, "bukhari", "2736")?.let { app.nav.go(Route.Chapter("bukhari", it, "2736")) }
            }) {
                ArabicText("إِنَّ لِلَّهِ تِسْعَةً وَتِسْعِينَ اسْمًا مِائَةً إِلَّا وَاحِدًا مَنْ أَحْصَاهَا دَخَلَ الْجَنَّةَ", 22)
                Spacer(Modifier.height(8.dp))
                Pill(refText("Sahih al-Bukhari 2736"))
                if (Library.ready(ctx)) SmallNote("Tap to read this hadith in Bangla.", Modifier.padding(top = 6.dp))
            }
            SearchBox(q, { q = it }, "Find a name or meaning"); Spacer(Modifier.height(12.dp))
        }
        items(list, key = { it.n }) { n ->
            GroupRow(first = n == list.first(), last = n == list.last()) {
                StarNumber(n.n)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (Lang.bn && n.bnp.isNotBlank()) n.bnp else n.tr, style = MaterialTheme.typography.titleMedium)
                    Text(if (Lang.bn) n.bn else n.en, style = MaterialTheme.typography.bodyMedium)
                }
                Text(n.ar, fontFamily = ArabicFont, fontSize = 24.sp, color = MaterialTheme.colorScheme.primary)
            }
        }
        item { PageSpace() }
    }
}

@Composable
fun GuideScreen(file: String) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val s = app.settings
    val g = remember { Learn.guide(ctx, file) }
    Page {
        item { PageHeader(if (Lang.bn) g.titleBn.ifBlank { g.title } else g.title, if (Lang.bn) g.subBn.ifBlank { g.sub } else g.sub, app.nav::back) }
        item { SummaryNote(file) }
        item {
            GlassCard(strong = true) {
                BodyText(if (Lang.bn) g.introBn.ifBlank { g.intro } else g.intro, s.textSize - 1)
            }
        }
        g.sections.forEach { sec ->
            item { SectionLabel(if (Lang.bn) sec.titleBn.ifBlank { sec.title } else sec.title) }
            items(sec.items.size) { i ->
                val it = sec.items[i]
                GlassCard(Modifier.padding(bottom = 10.dp), padding = 16.dp) {
                    Row(verticalAlignment = Alignment.Top) {
                        if (it.h.isNotBlank()) {
                            if (it.h.all { c -> c.isDigit() }) StarNumber(it.h.toInt(), size = 34.dp) else Pill(if (Lang.bn) it.hbn.ifBlank { it.h } else it.h)
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            BodyText(if (Lang.bn) it.bn.ifBlank { it.en } else it.en, s.textSize - 1)
                        }
                    }
                    if (it.ar.isNotBlank()) { Spacer(Modifier.height(10.dp)); ArabicText(it.ar, s.arabicSize - 4) }
                    if (s.showPron) PronText(it.bnp, s.textSize + 1)
                }
            }
        }
        item { PageSpace() }
    }
}

@Composable
fun TimelineScreen(file: String) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val s = app.settings
    val t = remember { Learn.timeline(ctx, file) }
    Page {
        item { PageHeader(if (Lang.bn) t.titleBn.ifBlank { t.title } else t.title, if (Lang.bn) t.subBn.ifBlank { t.sub } else t.sub, app.nav::back) }
        item { SmallNote(if (Lang.bn) t.introBn.ifBlank { t.intro } else t.intro, Modifier.padding(start = 6.dp, bottom = 12.dp)) }
        item { SummaryNote(file) }
        items(t.items.size) { i ->
            val it = t.items[i]
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Column(Modifier.width(22.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.padding(top = 22.dp).size(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                    if (i != t.items.lastIndex) Box(Modifier.width(2.dp).weight(1f).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)))
                }
                Spacer(Modifier.width(8.dp))
                GlassCard(Modifier.weight(1f).padding(bottom = 12.dp), padding = 16.dp) {
                    Pill(num(it.y) + if (Lang.bn) " খ্রি." else "")
                    Spacer(Modifier.height(8.dp))
                    Text(if (Lang.bn) it.tbn.ifBlank { it.t } else it.t, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    BodyText(if (Lang.bn) it.bn.ifBlank { it.en } else it.en, s.textSize - 1)
                }
            }
        }
        item { PageSpace() }
    }
}

@Composable
fun WordsScreen() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val all = remember { Learn.words(ctx) }
    val s = app.settings
    val cats = remember { listOf("All") + all.map { it.cat }.distinct() }
    val catName = remember { all.associate { it.cat to it.catBn } }
    var cat by rememberSaveable { mutableStateOf("All") }
    var q by rememberSaveable { mutableStateOf("") }
    var card by rememberSaveable { mutableIntStateOf((System.currentTimeMillis() / 86_400_000L % all.size).toInt()) }
    var shown by rememberSaveable { mutableStateOf(false) }
    val list = all.filter { (cat == "All" || it.cat == cat) && (q.isBlank() || it.en.contains(q, true) || it.bn.contains(q) || plainArabic(it.ar).contains(plainArabic(q))) }
    Page {
        item { PageHeader("Arabic words", num(all.size) + " " + tr("words that come often in the Quran"), app.nav::back) }
        item {
            val w = all[card % all.size]
            GlassCard(strong = true, modifier = Modifier.padding(bottom = 14.dp)) {
                SmallNote("Practice")
                Text(w.ar, fontFamily = ArabicFont, fontSize = 40.sp, color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                if (s.showPron && w.bnp.isNotBlank()) Text(w.bnp, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                if (shown) {
                    Text(if (Lang.bn) w.bn else w.en, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton("Next word", { card = (card + 1 + (0..7).random()) % all.size; shown = false })
                } else {
                    Spacer(Modifier.height(8.dp))
                    GhostButton("Show meaning", { shown = true })
                }
            }
        }
        item {
            SearchBox(q, { q = it }, "Find a word")
            Row(Modifier.padding(vertical = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                cats.forEach { c -> GlassChip(if (Lang.bn && c != "All") catName[c] ?: c else c, c == cat, { cat = c }) }
            }
        }
        items(list, key = { it.ar + it.en }) { w ->
            GroupRow(first = w == list.first(), last = w == list.last()) {
                Column(Modifier.weight(1f)) {
                    Text(if (Lang.bn) w.bn else w.en, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (s.showPron && w.bnp.isNotBlank()) SmallNote(w.bnp)
                }
                Text(w.ar, fontFamily = ArabicFont, fontSize = 24.sp, color = MaterialTheme.colorScheme.primary)
            }
        }
        item { PageSpace() }
    }
}


private val QuranRef = Regex("Quran (\\d+):(\\d+)(?:-(\\d+))?")
private val BookRefs = listOf("Sahih al-Bukhari" to "bukhari", "Sahih Muslim" to "muslim", "Sunan Abu Dawud" to "abudawud", "Sunan Abi Dawud" to "abudawud",
    "Jami at-Tirmidhi" to "tirmidhi", "Sunan Ibn Majah" to "ibnmajah", "an-Nasai" to "nasai")

/**
 * The meaning of a dua, never written by us: for a Quran dua, the Quran translation; for a dua from hadith,
 * the published Bangla translation of the hadith it comes from, found in the library by its Arabic words.
 */
@Composable
fun DuaMeaning(d: Dua) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val s = app.settings
    val qm = QuranRef.find(d.ref)
    if (d.q.isNotEmpty() || (qm != null && d.ref.trim().startsWith("Quran"))) {
        val refs = if (d.q.isNotEmpty()) d.q.map { r -> r.split(":").map { it.toInt() } }
            else { val su = qm!!.groupValues[1].toInt(); val a = qm.groupValues[2].toInt(); val b = qm.groupValues[3].toIntOrNull() ?: a; (a..b).map { listOf(su, it) } }
        if (!Quran.ready) return
        Spacer(Modifier.height(8.dp))
        BodyText(refs.joinToString(" ") { (su, a) -> if (Lang.bn || s.showBangla) Quran.bangla(su, a) else Quran.english(su, a) }, s.textSize)
        return
    }
    val v = Library.version
    var hit by remember(d.ar, v) { mutableStateOf<HadithItem?>(null) }
    var looked by remember(d.ar, v) { mutableStateOf(false) }
    LaunchedEffect(d.ar, v) {
        if (!Library.ready(ctx) || d.ar.isBlank()) { looked = true; return@LaunchedEffect }
        hit = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val words = searchNorm(d.ar).split(' ').filter { it.length >= 3 }.distinct().take(5).joinToString(" ")
            val books = BookRefs.filter { d.ref.contains(it.first) }.map { it.second }
            runCatching {
                books.firstNotNullOfOrNull { b -> HadithStore.search(ctx, words, 1, b).firstOrNull() }
                    ?: HadithStore.search(ctx, words, 1).firstOrNull()
            }.getOrNull()
        }
        looked = true
    }
    val h = hit
    Spacer(Modifier.height(8.dp))
    if (h != null) {
        val b = hadithBook(h.book)
        SmallNote(tr("The hadith it comes from") + " · " + (if (Lang.bn) b.bangla else b.name) + " " + num(h.number))
        Spacer(Modifier.height(4.dp))
        var open by remember { mutableStateOf(false) }
        val text = if (Lang.bn) h.bangla.ifBlank { h.english } else h.english.ifBlank { h.bangla }
        androidx.compose.material3.Text(text, style = MaterialTheme.typography.bodyMedium.copy(fontSize = (s.textSize - 1).sp),
            maxLines = if (open) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable { open = !open })
    } else if (looked && !Library.ready(ctx)) {
        SmallNote("Download the Islamic library to see the hadith this dua comes from, in Bangla.")
    }
}
