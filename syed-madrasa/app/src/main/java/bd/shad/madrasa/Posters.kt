package bd.shad.madrasa

import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Mahfil posters drawn by the app, in Bangla or English. */
object Posters {
    data class Theme(val name: String, val top: Int, val bottom: Int, val accent: Int, val text: Int, val soft: Int)

    val themes = listOf(
        Theme("Ruby", 0xFF5A0B26.toInt(), 0xFF1F0610.toInt(), 0xFFF2C46D.toInt(), 0xFFFFFFFF.toInt(), 0xFFF7D7DF.toInt()),
        Theme("Night", 0xFF0E2350.toInt(), 0xFF050B1E.toInt(), 0xFFF2C46D.toInt(), 0xFFFFFFFF.toInt(), 0xFFD6E2FF.toInt()),
        Theme("Green", 0xFF0B4A33.toInt(), 0xFF03201A.toInt(), 0xFFF2D27A.toInt(), 0xFFFFFFFF.toInt(), 0xFFD7F2E6.toInt()),
        Theme("Cream", 0xFFFFF6E6.toInt(), 0xFFF5E2C4.toInt(), 0xFF8E1238.toInt(), 0xFF2A1A12.toInt(), 0xFF6B4A3A.toInt()),
        Theme("Purple", 0xFF3B1366.toInt(), 0xFF150626.toInt(), 0xFFF2C46D.toInt(), 0xFFFFFFFF.toInt(), 0xFFE6D6FF.toInt())
    )
    val sizes = listOf("A4", "Square", "Wide")

    fun theme(r: Rec) = themes.firstOrNull { it.name == r["theme"] } ?: themes[0]
    fun dims(r: Rec): Pair<Int, Int> = when (r["size"]) { "Square" -> 1200 to 1200; "Wide" -> 1600 to 900; else -> 1240 to 1754 }

    private fun bn(r: Rec) = r["lang"] != "en"
    fun label(r: Rec, en: String, b: String) = if (bn(r)) b else en

    fun blank(): Rec {
        val p = Db.profile()
        return Rec(0, mapOf("theme" to "Ruby", "size" to "A4", "lang" to "bn", "bismillah" to "1",
            "title" to "", "organizer" to (p["nameBn"].ifBlank { p["nameEn"] }), "venue" to (p["address"])))
    }

    /** Fills a poster from an event and its speakers. */
    fun fromEvent(e: Rec, base: Rec): Rec {
        val b = base["lang"] != "en"
        val sp = Modules.speakers.sort(Db.where("speakers", "event", e.id.toString()).filter { it["status"] != "Declined" })
        fun person(s: Rec): String {
            val name = if (b && s["nameBn"].isNotBlank()) s["nameBn"] else s["name"]
            val honor = if (b) honorBn(s["honor"]) else s["honor"]
            return listOf(honor, name).filter { it.isNotBlank() }.joinToString(" ") + if (s["from"].isNotBlank()) "\n" + s["from"] else ""
        }
        val talks = sp.filter { it["role"] !in listOf("Sabhapati", "Chief guest", "Special guest") }
        val pres = sp.firstOrNull { it["role"] == "Sabhapati" }?.let { person(it).replace("\n", ", ") } ?: e["president"]
        val chief = sp.firstOrNull { it["role"] == "Chief guest" }?.let { person(it).replace("\n", ", ") } ?: e["chief"]
        val guests = sp.filter { it["role"] == "Special guest" }.joinToString("\n") { person(it).replace("\n", ", ") }
        val date = if (b) Fmt.dateBn(e["date"]) + (if (e["endDate"].isNotBlank()) " – " + Fmt.dateBn(e["endDate"]) else "") +
            Fmt.daysBn.getOrNull(Fmt.weekday(e["date"]))?.let { " ($it)" }.orEmpty()
        else Fmt.date(e["date"]) + (if (e["endDate"].isNotBlank()) " – " + Fmt.date(e["endDate"]) else "") +
            Fmt.daysEn.getOrNull(Fmt.weekday(e["date"]))?.let { " ($it)" }.orEmpty()
        val time = if (e["start"].isBlank()) "" else if (b) Fmt.timeBn(e["start"]) + " থেকে" + (if (e["end"].isNotBlank()) " " + Fmt.timeBn(e["end"]) + " পর্যন্ত" else "")
            else "From " + Fmt.time(e["start"]) + (if (e["end"].isNotBlank()) " to " + Fmt.time(e["end"]) else "")
        return base.with(
            "event" to e.id.toString(),
            "title" to (if (b && e["titleBn"].isNotBlank()) e["titleBn"] else e["title"]),
            "date" to date, "time" to time, "venue" to e["venue"].ifBlank { base["venue"] },
            "speakers" to talks.joinToString("\n\n") { person(it) },
            "president" to pres, "chief" to chief, "guests" to guests,
            "organizer" to e["organizer"].ifBlank { base["organizer"] }, "contact" to e["contact"]
        )
    }

    fun honorBn(h: String) = when (h) {
        "Mufti" -> "মুফতি"; "Maulana" -> "মাওলানা"; "Hafez" -> "হাফেজ"; "Allama" -> "আল্লামা"; "Qari" -> "ক্বারী"; "Sheikh" -> "শায়খ"
        "Pir Saheb" -> "পীর সাহেব"; "Dr." -> "ড."; "Hujur" -> "হুজুর"; "Mr." -> "জনাব"; else -> h
    }

    private class Block(val layout: StaticLayout, val gapBefore: Float, val pill: Boolean = false, val rule: Boolean = false)

    private fun tp(size: Float, color: Int, bold: Boolean, serif: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color
        typeface = Typeface.create(if (serif) Typeface.SERIF else Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun lay(text: String, p: TextPaint, w: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, p, w).setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.12f).setIncludePad(true).build()

    /** Draws the poster. scale < 1 makes a smaller preview. */
    fun render(r: Rec, scale: Float = 1f): Bitmap {
        val (fw, fh) = dims(r)
        val w = (fw * scale).toInt().coerceAtLeast(50); val h = (fh * scale).toInt().coerceAtLeast(50)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val t = theme(r)
        val u = w / 1000f
        val wide = r["size"] == "Wide"

        // background
        val bg = Paint().apply { shader = LinearGradient(0f, 0f, 0f, h.toFloat(), t.top, t.bottom, Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(w / 2f, h * 0.18f, w * 0.7f, (t.accent and 0x00FFFFFF) or 0x33000000, 0, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), glow)
        // pattern of faint stars
        val faint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (t.accent and 0x00FFFFFF) or 0x18000000; style = Paint.Style.STROKE; strokeWidth = 2f * u }
        val step = 120f * u
        var yy = step / 2; var row = 0
        while (yy < h) {
            var xx = if (row % 2 == 0) step / 2 else step
            while (xx < w) { star(c, xx, yy, 18f * u, faint); xx += step * 1.5f }
            yy += step; row++
        }
        // frame
        val m = 26f * u
        val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.accent; style = Paint.Style.STROKE; strokeWidth = 4f * u }
        c.drawRoundRect(RectF(m, m, w - m, h - m), 30f * u, 30f * u, frame)
        frame.strokeWidth = 1.5f * u
        c.drawRoundRect(RectF(m + 12 * u, m + 12 * u, w - m - 12 * u, h - m - 12 * u), 22f * u, 22f * u, frame)
        // crescent at top
        val cres = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.accent }
        val cy = m + 70f * u
        c.drawCircle(w / 2f, cy, 34f * u, cres)
        cres.color = t.top
        c.drawCircle(w / 2f + 14f * u, cy - 8f * u, 30f * u, cres)
        cres.color = t.accent; cres.style = Paint.Style.FILL
        starFill(c, w / 2f + 22f * u, cy - 2f * u, 10f * u, cres)

        // footer band
        val org = r["organizer"]; val contact = r["contact"]
        val footLines = listOf(if (org.isNotBlank()) label(r, "Organised by: ", "আয়োজনে: ") + org else "",
            if (contact.isNotBlank()) label(r, "Contact: ", "যোগাযোগ: ") + (if (bn(r)) Fmt.bnDigits(contact) else contact) else "")
            .filter { it.isNotBlank() }.joinToString("\n")

        val innerW = (w - 2 * m - 70 * u).toInt()
        var f = 1f
        var blocks: List<Block>
        var footLayout: StaticLayout?
        var total: Float
        val top = cy + 50f * u
        while (true) {
            val b = ArrayList<Block>()
            fun add(text: String, size: Float, color: Int, bold: Boolean, gap: Float, serif: Boolean = false, pill: Boolean = false, rule: Boolean = false) {
                if (text.isBlank()) return
                b.add(Block(lay(text.trim(), tp(size * u * f, color, bold, serif), innerW), gap * u * f, pill, rule))
            }
            if (r["bismillah"] != "0") add("بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ", 40f, t.accent, false, 0f)
            add(r["kicker"], 34f, t.soft, false, 18f)
            add(r["title"].ifBlank { label(r, "Annual Waz Mahfil", "বার্ষিক ওয়াজ মাহফিল") }, if (wide) 78f else 92f, t.accent, true, 14f, serif = true)
            add(r["subtitle"], 34f, t.text, false, 10f)
            val dt = listOf(r["date"], r["time"]).filter { it.isNotBlank() }.joinToString("\n")
            add(dt, 36f, t.text, true, 30f, pill = true)
            if (r["venue"].isNotBlank()) add(label(r, "Place: ", "স্থান: ") + r["venue"], 32f, t.soft, false, 22f)
            if (r["president"].isNotBlank()) add(label(r, "Presided by", "সভাপতিত্ব করবেন") + "\n" + r["president"], 30f, t.text, false, 26f)
            if (r["chief"].isNotBlank()) add(label(r, "Chief guest", "প্রধান অতিথি") + "\n" + r["chief"], 30f, t.text, false, 18f)
            if (r["speakers"].isNotBlank()) {
                add(label(r, "Speakers", "আলোচকবৃন্দ"), 36f, t.accent, true, 30f, rule = true)
                add(r["speakers"], 33f, t.text, true, 10f)
            }
            if (r["guests"].isNotBlank()) {
                add(label(r, "Special guests", "বিশেষ অতিথি"), 30f, t.accent, true, 24f)
                add(r["guests"], 28f, t.text, false, 6f)
            }
            add(r["note"], 28f, t.soft, false, 24f)
            blocks = b
            footLayout = if (footLines.isNotBlank()) lay(footLines, tp(28f * u * f, t.top, true), innerW) else null
            total = blocks.sumOf { (it.gapBefore + it.layout.height + if (it.pill) 36f * u * f else 0f).toDouble() }.toFloat()
            val footH = (footLayout?.height ?: 0) + 50f * u
            if (top + total + footH < h - m - 20 * u || f < 0.45f) break
            f *= 0.92f
        }
        // footer
        var footTop = h - m - 12 * u
        footLayout?.let { fl ->
            val bandH = fl.height + 36f * u
            footTop = h - m - 12 * u - bandH
            val band = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.accent }
            c.drawRoundRect(RectF(m + 12 * u, footTop, w - m - 12 * u, h - m - 12 * u), 22f * u, 22f * u, band)
            c.save(); c.translate((w - innerW) / 2f, footTop + 18f * u); fl.draw(c); c.restore()
        }
        // centre the content in the free space
        val free = footTop - top
        var y = top + ((free - total) / 2f).coerceAtLeast(0f) * 0.5f
        for (bl in blocks) {
            y += bl.gapBefore
            val x = (w - innerW) / 2f
            if (bl.rule) {
                val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.accent; strokeWidth = 2f * u }
                val lw = (0..<bl.layout.lineCount).maxOf { bl.layout.getLineWidth(it) }
                val mid = y + bl.layout.height / 2f
                c.drawLine(w / 2f - lw / 2 - 140 * u, mid, w / 2f - lw / 2 - 20 * u, mid, rp)
                c.drawLine(w / 2f + lw / 2 + 20 * u, mid, w / 2f + lw / 2 + 140 * u, mid, rp)
            }
            if (bl.pill) {
                val lw = (0..<bl.layout.lineCount).maxOf { bl.layout.getLineWidth(it) }
                val pp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (t.accent and 0x00FFFFFF) or 0x2E000000 }
                val pr = RectF(w / 2f - lw / 2 - 40 * u, y, w / 2f + lw / 2 + 40 * u, y + bl.layout.height + 36 * u)
                c.drawRoundRect(pr, 40 * u, 40 * u, pp)
                pp.color = t.accent; pp.style = Paint.Style.STROKE; pp.strokeWidth = 2.5f * u
                c.drawRoundRect(pr, 40 * u, 40 * u, pp)
                c.save(); c.translate(x, y + 18 * u); bl.layout.draw(c); c.restore()
                y += bl.layout.height + 36 * u
            } else {
                c.save(); c.translate(x, y); bl.layout.draw(c); c.restore()
                y += bl.layout.height
            }
        }
        return bmp
    }

    private fun starPath(cx: Float, cy: Float, r: Float): Path {
        val p = Path()
        for (i in 0 until 10) {
            val rad = if (i % 2 == 0) r else r * 0.45f
            val a = Math.toRadians((i * 36 - 90).toDouble())
            val x = cx + (rad * Math.cos(a)).toFloat(); val y = cy + (rad * Math.sin(a)).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close(); return p
    }
    private fun star(c: Canvas, x: Float, y: Float, r: Float, p: Paint) {
        // eight-point star made of two squares, an old Islamic pattern
        c.save(); c.translate(x, y)
        c.drawRect(-r, -r, r, r, p); c.rotate(45f); c.drawRect(-r, -r, r, r, p)
        c.restore()
    }
    private fun starFill(c: Canvas, x: Float, y: Float, r: Float, p: Paint) = c.drawPath(starPath(x, y, r), p)
}

@Composable
fun PostersScreen() {
    val list = Db.all("posters").sortedByDescending { it.id }
    Box(Modifier.fillMaxSize()) {
        Page("Poster Maker", "Mahfil posters in Bangla or English") {
            if (list.isEmpty()) item { EmptyCard("Make a poster for the waz mahfil. Pick an event to fill in the speakers, or type everything yourself.", Icons.Filled.Palette) }
            item { if (list.isNotEmpty()) SectionLabel("Your posters") }
            itemsIndexed(list) { i, p ->
                RecordRow(p["title"].ifBlank { "Untitled poster" }, listOf(p["date"], p["size"], p["theme"]).filter { it.isNotBlank() }.joinToString(" · "), "",
                    i == 0, i == list.lastIndex, { Bubble(Icons.Filled.Image, size = 40.dp) }) { Nav.go(Screen.PosterEdit(p.id)) }
            }
        }
        FloatingAdd("New poster", Modifier.align(Alignment.BottomEnd)) {
            val r = Db.put("posters", Posters.blank())
            Nav.go(Screen.PosterEdit(r.id))
        }
    }
}

@Composable
fun PosterEditScreen(id: Long) {
    val start = remember(id) { Db.get("posters", id) }
    if (start == null) { Spacer(Modifier.fillMaxSize()); return }
    var f by remember(id) { mutableStateOf(start.f) }
    var pickEvent by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val rec = Rec(id, f)
    val preview = remember(f) { runCatching { Posters.render(rec, 0.42f) }.getOrNull() }
    LaunchedEffect(f) { delay(500); Db.put("posters", Rec(id, f)) }
    fun set(k: String, v: String) { f = f + (k to v) }
    fun full() = Posters.render(Rec(id, f), 1f)
    val name = f["title"].orEmpty().ifBlank { "Poster" }

    Page("Poster", "Changes save by themselves", trailing = {
        SmallIconButton(Icons.Filled.Delete, "Delete poster") { confirmDelete = true }
    }) {
        item {
            if (preview != null) {
                Image(preview.asImageBitmap(), "Poster preview", contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).clip(RoundedCornerShape(16.dp))
                        .border(1.dp, Glass.edge(), RoundedCornerShape(16.dp)))
            }
            Spacer(Modifier.height(14.dp))
            ActionGrid(listOf(
                ("Save picture" to Icons.Filled.Image) to { Ui.toast(if (Images.savePng(full(), name)) "Saved in Pictures › SYED Madrasa" else "Could not save") },
                ("Save PDF" to Icons.Filled.PictureAsPdf) to { Ui.toast(if (Images.savePdf(full(), name, f["size"] == "A4" || f["size"].isNullOrBlank())) "Saved in Downloads › SYED Madrasa" else "Could not save") },
                ("Share" to Icons.Filled.Share) to { Images.share(full(), name) },
                ("Print" to Icons.Filled.Print) to { Images.print(full(), name) }
            ))
            SectionLabel("Look")
            ChoiceChips(listOf("বাংলা", "English"), if (f["lang"] == "en") "English" else "বাংলা") { set("lang", if (it == "English") "en" else "bn") }
            Spacer(Modifier.height(8.dp))
            ChoiceChips(Posters.themes.map { it.name }, f["theme"] ?: "Ruby") { set("theme", it) }
            Spacer(Modifier.height(8.dp))
            ChoiceChips(listOf("A4", "Square", "Wide"), f["size"] ?: "A4") { set("size", it) }
            SmallNote("A4 for printing, Square for Facebook and WhatsApp, Wide for a banner.", Modifier.padding(top = 6.dp))
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Bismillah at the top", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                AccentSwitch(f["bismillah"] != "0", { set("bismillah", if (it) "1" else "0") }, "Bismillah at the top")
            }
            if (Db.all("events").isNotEmpty()) GhostButton("Fill in from an event", { pickEvent = true }, icon = Icons.Filled.Event)
            SectionLabel("Words on the poster")
            Input("Small line above the title", f["kicker"].orEmpty(), { set("kicker", it) }, hint = "e.g. ঐতিহাসিক")
            Input("Title", f["title"].orEmpty(), { set("title", it) }, hint = "e.g. বার্ষিক ওয়াজ মাহফিল ২০২৭", singleLine = false)
            Input("Line under the title", f["subtitle"].orEmpty(), { set("subtitle", it) }, singleLine = false)
            Input("Date", f["date"].orEmpty(), { set("date", it) }, hint = "e.g. ২০ জানুয়ারি ২০২৭ (বুধবার)")
            Input("Time", f["time"].orEmpty(), { set("time", it) }, hint = "e.g. বাদ আসর থেকে")
            Input("Place", f["venue"].orEmpty(), { set("venue", it) }, singleLine = false)
            Input("Presided by", f["president"].orEmpty(), { set("president", it) }, singleLine = false)
            Input("Chief guest", f["chief"].orEmpty(), { set("chief", it) }, singleLine = false)
            Input("Speakers (one per line, empty line between people)", f["speakers"].orEmpty(), { set("speakers", it) }, singleLine = false, minLines = 4)
            Input("Special guests", f["guests"].orEmpty(), { set("guests", it) }, singleLine = false, minLines = 2)
            Input("Note at the bottom", f["note"].orEmpty(), { set("note", it) }, singleLine = false, hint = "e.g. মহিলাদের জন্য পর্দার ব্যবস্থা আছে")
            Input("Organised by", f["organizer"].orEmpty(), { set("organizer", it) }, singleLine = false)
            Input("Contact", f["contact"].orEmpty(), { set("contact", it) }, type = FType.PHONE)
        }
    }
    if (pickEvent) RefPickerDialog(Field("event", "Event", FType.REF, ref = "events"), { eid ->
        pickEvent = false
        Db.get("events", eid.toLongOrNull() ?: 0L)?.let { e -> f = Posters.fromEvent(e, Rec(id, f)).f }
    }, { pickEvent = false })
    if (confirmDelete) ConfirmDialog("Delete this poster?", "The saved pictures and PDFs on the phone stay.", "Delete",
        { Db.delete("posters", id); Nav.back() }, { confirmDelete = false })
}
