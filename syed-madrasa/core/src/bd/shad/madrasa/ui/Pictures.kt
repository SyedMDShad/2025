package bd.shad.madrasa.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import bd.shad.madrasa.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject

val honorBn = mapOf("Mufti" to "মুফতি", "Maulana" to "মাওলানা", "Hafez" to "হাফেজ", "Allama" to "আল্লামা", "Qari" to "ক্বারী", "Sheikh" to "শায়খ", "Pir Saheb" to "পীর সাহেব", "Dr." to "ড.", "Hujur" to "হুজুর", "Mr." to "জনাব")
val posterThemes = listOf("Ruby", "Night", "Green", "Cream", "Purple", "Lapis")

/** The words of a poster from an event and its speakers. */
fun posterWords(db: Sql, event: Long, base: Map<String, String>): Map<String, String> {
    val e = db.byId("event", event) ?: return base; val b = base["lang"] != "en"
    val sp = db.recs("SELECT * FROM (${Kinds["speaker"].sql}) WHERE event_id=? AND status<>'Declined' ORDER BY ${Kinds["speaker"].order}", event)
    fun who(s: Rec) = ((if (b) honorBn[s["honor"]] ?: s["honor"] else s["honor"]) + " " + if (b && s.has("name_bn")) s["name_bn"] else s["name"]).trim()
    fun line(s: Rec) = who(s) + if (s.has("origin")) ", " + s["origin"] else ""
    fun day(d: String) = if (b) Fmt.dateBn(d) else Fmt.date(d)
    val w = Fmt.weekday(e["date"])
    val date = day(e["date"]) + (if (e.has("end_date")) " – " + day(e["end_date"]) else "") + (if (w >= 0) " (" + (if (b) Fmt.daysBn else Fmt.daysEn)[w] + ")" else "")
    val time = if (!e.has("start")) "" else if (b) Fmt.timeBn(e["start"]) + " থেকে" + (if (e.has("finish")) " " + Fmt.timeBn(e["finish"]) + " পর্যন্ত" else "") else "From " + Fmt.time(e["start"]) + if (e.has("finish")) " to " + Fmt.time(e["finish"]) else ""
    return base + mapOf("title" to if (b && e.has("title_bn")) e["title_bn"] else e["title"], "date" to date, "time" to time, "venue" to e["venue"].ifBlank { base["venue"].orEmpty() }, "speakers" to sp.filter { it["role"] !in setOf("Sabhapati", "Chief guest", "Special guest") }.joinToString("\n\n") { who(it) + if (it.has("origin")) "\n" + it["origin"] else "" },
        "president" to (sp.firstOrNull { it["role"] == "Sabhapati" }?.let { line(it) } ?: e["president"]), "chief" to (sp.firstOrNull { it["role"] == "Chief guest" }?.let { line(it) } ?: e["chief"]), "guests" to sp.filter { it["role"] == "Special guest" }.joinToString("\n") { line(it) },
        "organizer" to e["organizer"].ifBlank { base["organizer"].orEmpty() }, "contact" to e["contact"])
}
private fun blank(db: Sql) = mapOf("theme" to "Lapis", "size" to "A4", "lang" to "bn", "bismillah" to "1", "organizer" to Meta.get(db, "p_nameBn").ifBlank { Meta.get(db, "p_nameEn") }, "venue" to Meta.get(db, "p_address"))
/** The event's poster: the one that is there, or a new one filled in from the event. */
fun posterFor(event: Long) = save({ id: Long -> Nav.go("poster", "id" to id) }) { long("SELECT id FROM poster WHERE event_id=? ORDER BY id DESC LIMIT 1", event).takeIf { it != 0L } ?: posterWords(this, event, blank(this)).let { w -> insert("INSERT INTO poster(event_id,title,data) VALUES(?,?,?)", event, w["title"].orEmpty(), JSONObject(w as Map<*, *>).toString()) } }

@Composable
fun PostersPage() {
    val d = live { recs("SELECT * FROM poster ORDER BY id DESC") } ?: return Loading("Posters")
    Page("Posters", "For the mahfil, in Bangla or English", bottom = { AddBtn("New poster") { work({ l: List<Pair<String, String>> -> fun fresh() = save({ id: Long -> Nav.go("poster", "id" to id) }) { insert("INSERT INTO poster(title,data) VALUES('',?)", JSONObject(blank(this) as Map<*, *>).toString()) }
        if (l.isEmpty()) fresh() else pickFrom("For which event?", l, none = "Start with an empty one") { if (it.isBlank()) fresh() else posterFor(it.toLong()) } }) { Refs.list(this, "event") } } }) {
        if (d.isEmpty()) item { Empty("Choose an event and its poster is filled in with the date, place and speakers.", Icons.Rounded.Palette) }
        lines(d, { it.id }) { x, f, l -> val o = remember(x["data"]) { runCatching { JSONObject(x["data"]) }.getOrDefault(JSONObject()) }; Line(x["title"].ifBlank { "Poster without a title" }, join(o.optString("date"), o.optString("size"), o.optString("theme")), f, l, lead = { ArchIcon(Icons.Rounded.Image) }) { Nav.go("poster", "id" to x.id) } }
    }
}
/** A picture that is drawn again shortly after the words change. */
@Composable
private fun drawn(f: Map<String, String>, make: (Map<String, String>) -> ImageBitmap?): ImageBitmap? { val s = remember { mutableStateOf<ImageBitmap?>(null) }; LaunchedEffect(f) { if (s.value != null) delay(250); s.value = withContext(io) { runCatching { make(f) }.getOrNull() } ?: s.value }; return s.value }

@Composable
fun PosterPage(r: Route) {
    val id = r.id(); val v = rememberForm(); var ready by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val d = live(id) { byId("poster", id) ?: Rec() } ?: return Loading("Poster")
    LaunchedEffect(d.id) { if (!ready) { val o = runCatching { JSONObject(d["data"]) }.getOrDefault(JSONObject()); o.keys().forEach { v[it] = o.optString(it) }; ready = true } }
    if (!ready) return Loading("Poster"); val f = v.toMap()
    LaunchedEffect(f) { delay(500); withContext(io) { Data.write { exec("UPDATE poster SET title=?, data=? WHERE id=?", f["title"].orEmpty(), JSONObject(f as Map<*, *>).toString(), id) } } }
    val pic = drawn(f) { P.poster(it, 520) }
    Page("Poster", "Changes save by themselves", big = false, actions = { IconBtn(Icons.Rounded.DeleteOutline, "Delete poster") { Over.ask("Delete this poster?", "Pictures you saved on the phone stay.", "Delete", danger = true) { save({ _: Unit -> Nav.done() }) { Trash.remove(this, "poster", id, "Poster", f["title"].orEmpty().ifBlank { "Poster" }) } } } }) {
        item(key = "pic") { Gap(8); Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { if (pic != null) Image(pic, "The poster", Modifier.heightIn(max = 470.dp).clip(R14).border(1.dp, C.line, R14), contentScale = ContentScale.Fit) else Gap(400) }; Gap(14)
            Acts(listOf(Act("Save picture", Icons.Rounded.Image) { P.picture("poster", f, "png") }, Act("Save PDF", Icons.Rounded.PictureAsPdf) { P.picture("poster", f, "pdf") }, Act("Share", Icons.Rounded.Share) { P.picture("poster", f, "share") }, Act("Print", Icons.Rounded.Print) { P.picture("poster", f, "print") })) }
        item(key = "look") { Section("Look"); Wrap(posterThemes.map { it to it }, f["theme"] ?: "Lapis") { v["theme"] = it }; Gap(10); Wrap(listOf("A4" to "A4 to print", "Square" to "Square to post", "Wide" to "Wide banner"), f["size"] ?: "A4") { v["size"] = it }; Gap(10); Wrap(listOf("bn" to "বাংলা", "en" to "English"), if (f["lang"] == "en") "en" else "bn") { v["lang"] = it }
            OnOff("Bismillah on top", f["bismillah"] != "0") { v["bismillah"] = if (it) "1" else "0" }
            SoftBtn("Fill in again from the event", Icons.Rounded.Event, Modifier.fillMaxWidth()) { work({ l: List<Pair<String, String>> -> if (l.isEmpty()) P.toast("There is no event yet") else pickFrom("Which event?", l, d["event_id"]) { e -> work({ w: Map<String, String> -> v.putAll(w) }) { posterWords(this, e.toLong(), f) } } }) { Refs.list(this, "event") } } }
        item(key = "words") { Section("Words"); listOf(Triple("kicker", "Small line above the title", 1), Triple("title", "Title", 2), Triple("subtitle", "Line under the title", 1), Triple("date", "Date", 1), Triple("time", "Time", 1), Triple("venue", "Place", 2), Triple("president", "Presided by", 1), Triple("chief", "Chief guest", 1), Triple("speakers", "Speakers, with an empty line between two", 5), Triple("guests", "Special guests", 2), Triple("note", "Note", 2), Triple("organizer", "Organised by", 1), Triple("contact", "Contact", 1)).forEach { (k, l, n) -> Input(l, v[k].orEmpty(), { v[k] = it }, lines = n) } }
    }
}

@Composable
fun SealPage() {
    val v = rememberForm(); var ready by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val d = live { Meta.all(this) } ?: return Loading("Seal maker")
    LaunchedEffect(Unit) { if (!ready) { val n = d["p_nameBn"].orEmpty().ifBlank { d["p_nameEn"].orEmpty() }; v.putAll(mapOf("kind" to "Round", "ink" to "Blue", "top" to n, "bottom" to d["p_address"].orEmpty(), "center" to if (!d["p_est"].isNullOrBlank()) "স্থাপিত\n" + Fmt.bnDigits(d["p_est"]!!) else "★", "line1" to n, "line2" to d["p_address"].orEmpty(), "line3" to "", "signName" to d["p_principal"].orEmpty(), "signRole" to "মুহতামিম"))
        d.filterKeys { it.startsWith("seal_") }.forEach { (k, x) -> v[k.removePrefix("seal_")] = x }; ready = true } }
    if (!ready) return Loading("Seal maker"); val f = v.toMap()
    LaunchedEffect(f) { delay(600); withContext(io) { Data.write { f.forEach { (k, x) -> Meta.set(this, "seal_$k", x) } } } }
    val pic = drawn(f) { P.seal(it, 600) }; val kind = f["kind"] ?: "Round"
    Page("Seal maker", "Clear background, to put on papers or take to a seal shop") {
        item(key = "pic") { Box(Modifier.fillMaxWidth().clip(R20).background(Color.White).border(1.dp, C.line, R20).padding(20.dp).heightIn(min = 160.dp), contentAlignment = Alignment.Center) { if (pic != null) Image(pic, "The seal", Modifier.fillMaxWidth(if (kind == "Round") 0.72f else 1f)) }; Gap(12)
            Acts(listOf(Act("Save picture", Icons.Rounded.Image) { P.picture("seal", f, "png") }, Act("Share", Icons.Rounded.Share) { P.picture("seal", f, "share") }, Act("Save PDF", Icons.Rounded.PictureAsPdf) { P.picture("seal", f, "pdf") }, Act("Print", Icons.Rounded.Print) { P.picture("seal", f, "print") })) }
        item(key = "words") { Section("Shape and ink"); Wrap(listOf("Round", "Box", "Signature").map { it to it }, kind) { v["kind"] = it }; Gap(10); Wrap(listOf("Blue", "Violet", "Red", "Black", "Green").map { it to it }, f["ink"] ?: "Blue") { v["ink"] = it }; Section("Words")
            (when (kind) { "Round" -> listOf("top" to "Around the top", "bottom" to "Around the bottom", "center" to "In the middle"); "Box" -> listOf("line1" to "First line", "line2" to "Second line", "line3" to "Third line"); else -> listOf("signName" to "Name", "signRole" to "Post", "line1" to "Madrasa", "line2" to "Address") }).forEach { (k, l) -> Input(l, v[k].orEmpty(), { v[k] = it }, lines = if (k == "center") 2 else 1) } }
    }
}
