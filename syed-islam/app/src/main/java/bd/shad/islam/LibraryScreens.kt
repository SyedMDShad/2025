package bd.shad.islam

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** Shown wherever something needs the offline library and it is not on the phone yet. */
@Composable
fun LibraryCard(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    if (Library.ready(ctx)) return
    GlassCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(Icons.Filled.LocalLibrary, size = 44.dp, filled = true)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("Islamic library"), style = MaterialTheme.typography.titleMedium)
                SmallNote("All hadith books in Bangla, Arabic and English, more Quran translations, tafsir and explained hadith. Downloaded once, then works without internet.")
            }
        }
        Spacer(Modifier.height(14.dp))
        if (Library.busy) {
            Text(tr(Library.status), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            val p = Library.progress
            if (p >= 0f) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
            else LinearProgressIndicator(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
            if (p > 0f) SmallNote(num((p * 100).toInt()) + "%", Modifier.padding(top = 6.dp))
        } else {
            val mb = Library.sizeMb
            PrimaryButton(tr("Download library") + if (mb > 0) " · " + num(mb) + " MB" else "", { Library.start(ctx) }, icon = Icons.Filled.Download)
            if (Library.error.isNotBlank()) SmallNote(Library.error, Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.error)
            else SmallNote("Starts by itself on Wi-Fi. On mobile data it waits for your tap.", Modifier.padding(top = 10.dp))
        }
    }
}

// ---------------- Reading the library

data class Edition(val id: String, val lang: String, val name: String, val author: String, val source: String)

object Lib {
    fun quranEditions(ctx: Context): List<Edition> {
        val db = Library.db(ctx) ?: return emptyList()
        return db.rawQuery("SELECT ed, lang, name, author, source FROM qtr_eds ORDER BY lang, ed", null).use { c ->
            buildList { while (c.moveToNext()) add(Edition(c.getString(0), c.getString(1), c.getString(2) ?: "", c.getString(3) ?: "", c.getString(4) ?: "")) }
        }
    }

    /** One translation for a whole surah: ayah number to text. */
    fun quranSurah(ctx: Context, ed: String, surah: Int): Map<Int, String> {
        val db = Library.db(ctx) ?: return emptyMap()
        val su = Quran.surah(surah)
        val from = Quran.index(surah, 1)
        return db.rawQuery("SELECT i, t FROM qtr WHERE ed=? AND i BETWEEN ? AND ?", arrayOf(ed, from.toString(), (from + su.count - 1).toString())).use { c ->
            buildMap { while (c.moveToNext()) put(c.getInt(0) - from + 1, c.getString(1)) }
        }
    }

    fun quranOne(ctx: Context, ed: String, surah: Int, ayah: Int): String {
        val db = Library.db(ctx) ?: return ""
        return db.rawQuery("SELECT t FROM qtr WHERE ed=? AND i=?", arrayOf(ed, Quran.index(surah, ayah).toString())).use { if (it.moveToFirst()) it.getString(0) else "" }
    }

    fun tafsirEditions(ctx: Context): List<Edition> {
        val db = Library.db(ctx) ?: return emptyList()
        return db.rawQuery("SELECT ed, lang, name, author, source FROM tafsir_eds ORDER BY lang, ed", null).use { c ->
            buildList { while (c.moveToNext()) add(Edition(c.getString(0), c.getString(1), c.getString(2) ?: "", c.getString(3) ?: "", c.getString(4) ?: "")) }
        }
    }

    /** Tafsir often explains several ayahs together; then the text sits on the first of them. */
    fun tafsir(ctx: Context, ed: String, surah: Int, ayah: Int): Pair<Int, String>? {
        val db = Library.db(ctx) ?: return null
        return db.rawQuery("SELECT a, t FROM tafsir WHERE ed=? AND s=? AND a<=? ORDER BY a DESC LIMIT 1", arrayOf(ed, surah.toString(), ayah.toString())).use {
            if (it.moveToFirst()) it.getInt(0) to it.getString(1) else null
        }
    }
}

/** Tafsir texts are copied from quran.com as HTML; this turns them into plain paragraphs. */
fun plainHtml(s: String): String {
    var t = s.replace(Regex("(?i)<br\\s*/?>"), "\n").replace(Regex("(?i)</p>|</h\\d>|</div>|</li>"), "\n\n")
    t = t.replace(Regex("<[^>]+>"), "")
    t = t.replace("&nbsp;", " ").replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
    return t.replace(Regex("[ \\t]+\\n"), "\n").replace(Regex("\\n{3,}"), "\n\n").trim()
}

@Composable
fun TafsirScreen(surah: Int, ayah: Int) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val s = app.settings
    val v = Library.version
    val eds = remember(v) { Lib.tafsirEditions(ctx) }
    var pick by rememberSaveable { mutableStateOf(s.tafsir) }
    val ed = eds.firstOrNull { it.id == pick } ?: eds.firstOrNull { it.lang == (if (Lang.bn) "bn" else "en") } ?: eds.firstOrNull()
    var text by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(ed?.id, v) {
        loading = true
        text = if (ed == null) null else withContext(Dispatchers.IO) { Lib.tafsir(ctx, ed.id, surah, ayah)?.let { it.first to plainHtml(it.second) } }
        loading = false
    }
    val su = Quran.surah(surah)
    Page {
        item { PageHeader("Tafsir", surahName(su) + " " + num("$surah:$ayah"), app.nav::back) }
        if (!Library.ready(ctx)) { item { LibraryCard() }; item { PageSpace() }; return@Page }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                eds.forEach { e -> GlassChip(editionLabel(e), e.id == ed?.id, { pick = e.id; s.tafsir = e.id }, compact = true) }
            }
        }
        item {
            GlassCard(Modifier.padding(bottom = 12.dp)) {
                ArabicText(Quran.arabic(surah, ayah), s.arabicSize, quran = true)
                Spacer(Modifier.height(8.dp))
                BodyText(Quran.bangla(surah, ayah), s.textSize)
            }
        }
        item {
            GlassCard {
                val t = text
                when {
                    loading -> LoadingNote()
                    t == null -> SmallNote("This tafsir has no note for this ayah.")
                    else -> {
                        if (t.first != ayah) SmallNote(tr("This explanation starts at ayah") + " " + num(t.first) + ".", Modifier.padding(bottom = 8.dp))
                        BodyText(t.second, s.textSize)
                        Spacer(Modifier.height(10.dp))
                        SmallNote(tr("Source") + ": " + (ed?.let { editionLabel(it) + (if (it.author.isNotBlank()) ", " + it.author else "") } ?: ""))
                    }
                }
            }
        }
        item { PageSpace() }
    }
}

/** Names of editions, in Bangla when the app is. */
fun editionLabel(e: Edition): String {
    val bn = Lang.bn
    val k = e.id.lowercase()
    return when {
        "ibn-e-kaseer" in k || ("kathir" in k && e.lang == "bn") -> if (bn) "তাফসীর ইবনে কাসীর" else "Tafsir Ibn Kathir (Bangla)"
        "kathir" in k -> if (bn) "তাফসীর ইবনে কাসীর (ইংরেজি)" else "Tafsir Ibn Kathir"
        "zakaria" in k && "tafsir" in k -> if (bn) "তাফসীর আবু বকর যাকারিয়া" else "Tafsir Abu Bakr Zakaria"
        "mokhtasar" in k -> if (bn) "সংক্ষিপ্ত তাফসীর (মুখতাসার)" else "Mukhtasar (short tafsir)"
        "ahsanul" in k -> if (bn) "তাফসীর আহসানুল বায়ান" else "Tafsir Ahsanul Bayaan"
        "fathul" in k -> if (bn) "তাফসীর ফাতহুল মাজীদ" else "Tafsir Fathul Majid"
        "maarif" in k -> if (bn) "মাআরিফুল কুরআন (ইংরেজি)" else "Maarif-ul-Quran (Mufti Muhammad Shafi)"
        "jalalayn" in k -> if (bn) "তাফসীরে জালালাইন (ইংরেজি)" else "Tafsir al-Jalalayn"
        else -> e.name.ifBlank { e.author.ifBlank { e.id } }
    }
}

// ---------------- HadeethEnc.com: hadith with Bangla translation, explanation and lessons

data class EncCat(val id: Int, val parent: Int, val title: String, val count: Int)
data class EncItem(val id: Int, val title: String, val bn: String, val ar: String, val attribution: String, val grade: String,
                   val expl: String, val hints: List<String>, val words: List<Pair<String, String>>)

object Enc {
    fun cats(ctx: Context, parent: Int): List<EncCat> {
        val db = Library.db(ctx) ?: return emptyList()
        return db.rawQuery("SELECT c.id, c.parent, c.title, (SELECT count(*) FROM enc_in i WHERE i.cat=c.id) FROM enc_cats c WHERE c.parent=? ORDER BY c.id", arrayOf(parent.toString())).use { c ->
            buildList { while (c.moveToNext()) add(EncCat(c.getInt(0), c.getInt(1), c.getString(2) ?: "", c.getInt(3))) }
        }
    }
    fun cat(ctx: Context, id: Int): EncCat? {
        val db = Library.db(ctx) ?: return null
        return db.rawQuery("SELECT id, parent, title, count FROM enc_cats WHERE id=?", arrayOf(id.toString())).use { c ->
            if (c.moveToFirst()) EncCat(c.getInt(0), c.getInt(1), c.getString(2) ?: "", c.getInt(3)) else null
        }
    }
    /** Categories whose names contain any of these words, such as the remembrance and supplication ones. */
    fun findCats(ctx: Context, words: List<String>): List<EncCat> {
        val db = Library.db(ctx) ?: return emptyList()
        val where = words.joinToString(" OR ") { "c.title LIKE ?" }
        return db.rawQuery("SELECT c.id, c.parent, c.title, (SELECT count(*) FROM enc_in i WHERE i.cat=c.id) FROM enc_cats c WHERE $where ORDER BY c.id",
            words.map { "%$it%" }.toTypedArray()).use { c ->
            buildList { while (c.moveToNext()) add(EncCat(c.getInt(0), c.getInt(1), c.getString(2) ?: "", c.getInt(3))) }
        }.filter { it.count > 0 }
    }

    fun titles(ctx: Context, cat: Int): List<Pair<Int, String>> {
        val db = Library.db(ctx) ?: return emptyList()
        return db.rawQuery("SELECT e.id, e.title FROM enc_in i JOIN enc e ON e.id=i.id WHERE i.cat=? ORDER BY e.id", arrayOf(cat.toString())).use { c ->
            buildList { while (c.moveToNext()) add(c.getInt(0) to (c.getString(1) ?: "")) }
        }
    }
    fun search(ctx: Context, q: String): List<Pair<Int, String>> {
        val db = Library.db(ctx) ?: return emptyList()
        val m = ftsQuery(q) ?: return emptyList()
        return db.rawQuery("SELECT id, title FROM enc WHERE id IN (SELECT docid FROM enc_fts WHERE enc_fts MATCH ?) LIMIT 200", arrayOf(m)).use { c ->
            buildList { while (c.moveToNext()) add(c.getInt(0) to (c.getString(1) ?: "")) }
        }
    }
    private fun list(s: String?): List<String> = runCatching {
        val a = JSONArray(s ?: "[]"); (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }
    }.getOrDefault(emptyList())
    private fun words(s: String?): List<Pair<String, String>> = runCatching {
        val a = JSONArray(s ?: "[]")
        (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { o -> o.optString("word") to o.optString("meaning") } }
    }.getOrDefault(emptyList())
    /** The same hadith all day, a different one each day. */
    fun ofTheDay(ctx: Context, day: Long): EncItem? {
        val db = Library.db(ctx) ?: return null
        val n = db.rawQuery("SELECT count(*) FROM enc", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        if (n == 0) return null
        val id = db.rawQuery("SELECT id FROM enc ORDER BY id LIMIT 1 OFFSET ?", arrayOf((Math.floorMod(day * 7919, n.toLong())).toString())).use {
            if (it.moveToFirst()) it.getInt(0) else null
        } ?: return null
        return one(ctx, id)
    }

    fun one(ctx: Context, id: Int): EncItem? {
        val db = Library.db(ctx) ?: return null
        return db.rawQuery("SELECT id, title, bn, ar, attribution, grade, expl, hints, words FROM enc WHERE id=?", arrayOf(id.toString())).use { c ->
            if (!c.moveToFirst()) null else EncItem(c.getInt(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getString(3) ?: "", c.getString(4) ?: "",
                c.getString(5) ?: "", c.getString(6) ?: "", list(c.getString(7)), words(c.getString(8)))
        }
    }
}

@Composable
fun EncHome(parent: Int = 0) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val v = Library.version
    val cats = remember(v, parent) { Enc.cats(ctx, parent) }
    val me = remember(v, parent) { if (parent == 0) null else Enc.cat(ctx, parent) }
    val direct = remember(v, parent) { if (parent == 0) emptyList() else Enc.titles(ctx, parent) }
    var q by rememberSaveable { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<Pair<Int, String>>?>(null) }
    LaunchedEffect(q, v) {
        if (q.isBlank()) { hits = null; return@LaunchedEffect }
        delay(400); hits = withContext(Dispatchers.IO) { Enc.search(ctx, q) }
    }
    Page {
        item { PageHeader(me?.title ?: "Hadith explained", if (parent == 0) "Bangla translation, explanation and lessons" else "", app.nav::back) }
        if (!Library.ready(ctx)) { item { LibraryCard() }; item { PageSpace() }; return@Page }
        if (parent == 0) item {
            SearchBox(q, { q = it }, "Search explained hadith")
            SmallNote("From HadeethEnc.com, the Encyclopedia of Translated Prophetic Hadiths. Text shown unchanged.", Modifier.padding(start = 6.dp, top = 8.dp, bottom = 12.dp))
        }
        val h = hits
        if (h != null) {
            item { SmallNote(if (h.isEmpty()) tr("Nothing found.") else num(h.size) + " " + tr("hadith"), Modifier.padding(start = 6.dp, bottom = 8.dp)) }
            items(h, key = { "h" + it.first }) { (id, t) -> EncTitleRow(t) { app.nav.go(Route.EncOne(id)) } }
        } else {
            items(cats, key = { "c" + it.id }) { c ->
                GroupRow(first = c == cats.first(), last = c == cats.last(), onClick = { app.nav.go(Route.Enc(c.id)) }) {
                    Bubble(Icons.Filled.FolderOpen, size = 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (c.count > 0) SmallNote(num(c.count) + " " + tr("hadith"))
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (direct.isNotEmpty()) {
                item { Spacer(Modifier.height(12.dp)) }
                items(direct, key = { "d" + it.first }) { (id, t) -> EncTitleRow(t) { app.nav.go(Route.EncOne(id)) } }
            }
        }
        item { PageSpace() }
    }
}

@Composable
private fun EncTitleRow(title: String, onClick: () -> Unit) {
    GlassCard(Modifier.padding(bottom = 10.dp), padding = 14.dp, onClick = onClick) {
        Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun EncScreen(id: Int) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val s = app.settings
    val v = Library.version
    var it by remember { mutableStateOf<EncItem?>(null) }
    LaunchedEffect(id, v) { it = withContext(Dispatchers.IO) { Enc.one(ctx, id) } }
    val e = it
    Page {
        item { PageHeader("Hadith explained", "HadeethEnc.com", app.nav::back) }
        if (!Library.ready(ctx)) { item { LibraryCard() }; item { PageSpace() }; return@Page }
        if (e == null) { item { LoadingNote() }; item { PageSpace() }; return@Page }
        val all = buildString {
            if (e.ar.isNotBlank()) append(e.ar).append("\n\n")
            append(e.bn).append("\n\n")
            if (e.attribution.isNotBlank()) append(e.attribution).append("\n")
            append("(HadeethEnc.com)")
        }
        item {
            GlassCard(Modifier.padding(bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (e.grade.isNotBlank()) Pill(e.grade)
                    Spacer(Modifier.weight(1f))
                    SmallIcon(Icons.Filled.ContentCopy, "Copy") { copyText(ctx, all) }
                    SmallIcon(Icons.Filled.Share, "Share") { shareText(ctx, all) }
                }
                if (e.ar.isNotBlank()) { Spacer(Modifier.height(10.dp)); ArabicText(e.ar, (s.arabicSize - 6).coerceAtLeast(18)) }
                Spacer(Modifier.height(10.dp))
                Text(e.bn, style = MaterialTheme.typography.bodyLarge.copy(fontSize = s.textSize.sp))
                if (e.attribution.isNotBlank()) { Spacer(Modifier.height(10.dp)); SmallNote(e.attribution) }
            }
        }
        if (e.expl.isNotBlank()) item {
            SectionLabel("Explanation")
            GlassCard(Modifier.padding(bottom = 12.dp)) { BodyText(e.expl, s.textSize) }
        }
        if (e.hints.isNotEmpty()) item {
            SectionLabel("Lessons from this hadith")
            GlassCard(Modifier.padding(bottom = 12.dp)) {
                e.hints.forEachIndexed { i, h ->
                    if (i > 0) SoftDivider(Modifier.padding(vertical = 8.dp))
                    BodyText(h, s.textSize - 1)
                }
            }
        }
        if (e.words.isNotEmpty()) item {
            SectionLabel("Word meanings")
            GlassCard(Modifier.padding(bottom = 12.dp)) {
                e.words.forEachIndexed { i, (w, m) ->
                    if (i > 0) SoftDivider(Modifier.padding(vertical = 8.dp))
                    Text(w, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                    BodyText(m, s.textSize - 1)
                }
            }
        }
        item { SmallNote("Source: HadeethEnc.com, Encyclopedia of Translated Prophetic Hadiths. Shown without changes.", Modifier.padding(start = 6.dp)) }
        item { PageSpace() }
    }
}


/** Words that find the HadeethEnc categories behind a guide page. */
val TopicWords = mapOf(
    "wudu" to listOf("পবিত্রতা", "অজু", "ওযু", "ওজু", "গোসল", "তায়াম্মুম"),
    "salah" to listOf("সালাত", "নামাজ", "নামায", "আযান"),
    "ramadan" to listOf("সিয়াম", "সাওম", "রোজা", "রোযা", "রমযান", "রমজান", "ইতিকাফ"),
    "sirah" to listOf("সীরাত", "জীবনী", "নবী ﷺ", "শামায়েল"),
    "history" to listOf("সাহাবী", "ফযীলত", "ফজিলত"),
)

/**
 * Pages we wrote ourselves say so plainly at the top, and point to the hadith on the same topic
 * in the library, which are published text with their sources.
 */
@Composable
fun SummaryNote(topic: String, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val v = Library.version
    val cats = remember(v, topic) { TopicWords[topic]?.let { Enc.findCats(ctx, it) }?.take(6) ?: emptyList() }
    GlassCard(modifier.padding(bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Info, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(tr("Summary, not text from a book"), style = MaterialTheme.typography.titleSmall)
        }
        Spacer(Modifier.height(6.dp))
        SmallNote(if (topic == "sirah" || topic == "history") "Short summary written for this app from well-known history books. Years are approximate."
            else "Short summary written for this app from the Hanafi books of fiqh. For the exact words, read the hadith on this topic below, or ask a trusted alim.")
        if (cats.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(tr("Hadith on this topic"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            cats.forEach { c ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp).clickable { app.nav.go(Route.Enc(c.id)) }, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lightbulb, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(c.title + " · " + num(c.count), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
        } else if (!Library.ready(ctx) && topic in setOf("wudu", "salah", "ramadan")) {
            Spacer(Modifier.height(6.dp))
            SmallNote("Download the Islamic library to see the hadith on this topic.")
        }
    }
}
