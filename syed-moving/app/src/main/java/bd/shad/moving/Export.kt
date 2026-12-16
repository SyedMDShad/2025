package bd.shad.moving

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Box list and box labels as PDF, and a full backup file (a .zip with the data and the box photos). */
object Export {
    fun write(ctx: Context, uri: Uri, block: (OutputStream) -> Unit) {
        ctx.contentResolver.openOutputStream(uri, "wt")?.use(block) ?: error("Could not open the file")
    }

    /** Backup: moving.json plus every box photo, in one zip. */
    fun backup(ctx: Context, uri: Uri) = write(ctx, uri) { out ->
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("moving.json")); z.write(Repo.toJson().toString(2).toByteArray()); z.closeEntry()
            val used = Repo.boxes.flatMap { it.photos }.toSet()
            used.forEach { name ->
                val f = File(Repo.photoDir, name)
                if (f.exists()) { z.putNextEntry(ZipEntry("photos/$name")); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
            }
        }
    }

    /**
     * Reads a backup the person picked: a .zip made by this app, or a plain .json. Photos are copied in
     * first. Returns the JSON text, or null if the file is not a SYED Moving backup.
     */
    fun readBackup(ctx: Context, uri: Uri): String? {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        if (bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
            var json: String? = null
            ZipInputStream(bytes.inputStream()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val name = e.name
                    when {
                        name == "moving.json" -> json = z.readBytes().toString(Charsets.UTF_8)
                        name.startsWith("photos/") && !e.isDirectory -> {
                            val clean = name.removePrefix("photos/")
                            // Only plain file names, never a path that leaves the photos folder.
                            if (clean.matches(Regex("[A-Za-z0-9_.-]+")) && !clean.startsWith(".")) {
                                File(Repo.photoDir, clean).outputStream().use { z.copyTo(it) }
                            }
                        }
                    }
                    z.closeEntry()
                }
            }
            return json?.takeIf { Repo.isBackup(it) }
        }
        val text = bytes.toString(Charsets.UTF_8)
        return text.takeIf { Repo.isBackup(it) }
    }

    /** A simple A4 page writer that starts a new page when the current one is full. */
    private class Pages(val doc: PdfDocument, val footer: String) {
        val w = 595; val h = 842; val margin = 36f
        var page: PdfDocument.Page? = null
        var y = 0f
        var n = 0
        val title = Paint().apply { isAntiAlias = true; textSize = 20f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); color = Color.rgb(30, 34, 87) }
        val head = Paint().apply { isAntiAlias = true; textSize = 12f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); color = Color.rgb(26, 27, 44) }
        val body = Paint().apply { isAntiAlias = true; textSize = 9.5f; typeface = Typeface.SANS_SERIF; color = Color.rgb(26, 27, 44) }
        val bold = Paint(body).apply { typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
        val red = Paint(bold).apply { color = Color.rgb(214, 90, 30) }
        val grey = Paint(body).apply { color = Color.rgb(100, 100, 115); textSize = 8.5f }
        val line = Paint().apply { color = Color.rgb(220, 214, 191); strokeWidth = 0.8f }
        val band = Paint().apply { color = Color.rgb(255, 244, 168) }

        fun newPage() {
            page?.let { finish(it) }
            n++
            page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, n).create())
            y = margin + 10f
        }
        private fun finish(p: PdfDocument.Page) {
            p.canvas.drawText("$footer  ·  page $n", margin, h - 20f, grey)
            doc.finishPage(p)
        }
        fun need(space: Float) { if (page == null || y + space > h - 46f) newPage() }
        fun text(s: String, x: Float, p: Paint, max: Float = w - margin - x) { page!!.canvas.drawText(fit(s, p, max), x, y, p) }
        fun rule() { page!!.canvas.drawLine(margin, y, w - margin, y, line) }
        fun close() { page?.let { finish(it) }; page = null }
        fun fit(s: String, p: Paint, max: Float): String {
            if (p.measureText(s) <= max) return s
            var t = s
            while (t.isNotEmpty() && p.measureText("$t…") > max) t = t.dropLast(1)
            return "$t…"
        }
        /** Splits text into lines that fit the width. */
        fun wrap(s: String, p: Paint, max: Float): List<String> {
            val out = ArrayList<String>()
            for (para in s.split("\n")) {
                var cur = ""
                for (word in para.split(" ")) {
                    val next = if (cur.isEmpty()) word else "$cur $word"
                    if (p.measureText(next) <= max) cur = next else { if (cur.isNotEmpty()) out.add(cur); cur = word }
                }
                if (cur.isNotEmpty()) out.add(cur)
            }
            return out.ifEmpty { listOf("") }
        }
    }

    /** The box list of a move: number, room, contents, which home, status, fragile. homeFilter limits it to one home. */
    fun boxListPdf(ctx: Context, uri: Uri, moveId: String, homeFilter: String = "", withPhotos: Boolean = true) {
        val move = Repo.move(moveId) ?: error("No move")
        val list = Repo.boxesOf(moveId).filter { homeFilter.isBlank() || it.destination == homeFilter }
        val doc = PdfDocument()
        try {
            val pg = Pages(doc, "SYED Moving · ${move.name}")
            val today = Clock.today()
            pg.need(110f)
            pg.text("Box list: ${move.name}", pg.margin, pg.title); pg.y += 18f
            val route = listOf(move.from, move.to).filter { it.isNotBlank() }.joinToString("  →  ")
            if (route.isNotBlank()) { pg.text(route, pg.margin, pg.body); pg.y += 14f }
            pg.text((move.day?.let { "Moving day: ${Fmt.longDate(it)}   ·   " } ?: "") + "Made on ${Fmt.date(today)}" +
                if (homeFilter.isNotBlank()) "   ·   Going to: $homeFilter" else "", pg.margin, pg.grey); pg.y += 16f
            pg.text("${list.size} boxes   ·   ${list.count { it.fragile }} fragile   ·   ${list.count { it.status != BoxStatus.PACKING }} packed   ·   " +
                "${list.count { it.status == BoxStatus.LOADED || it.status == BoxStatus.UNPACKED }} loaded   ·   ${list.count { it.status == BoxStatus.UNPACKED }} unpacked",
                pg.margin, pg.bold); pg.y += 20f

            val cNo = pg.margin; val cRoom = 80f; val cWhat = 180f; val cTo = 390f; val cSt = 480f
            fun header() {
                pg.page!!.canvas.drawRect(pg.margin, pg.y - 11f, pg.w - pg.margin, pg.y + 5f, pg.band)
                pg.text("Box", cNo + 4f, pg.bold); pg.text("Room", cRoom, pg.bold); pg.text("Contents", cWhat, pg.bold)
                pg.text("Goes to", cTo, pg.bold); pg.text("Status", cSt, pg.bold)
                pg.y += 16f
            }
            pg.need(40f); header()
            for (b in list) {
                val lines = pg.wrap(b.contents.ifBlank { "-" } + if (b.note.isNotBlank()) "  (${b.note})" else "", pg.body, cTo - cWhat - 10f).take(6)
                val photo = if (withPhotos) b.photos.firstOrNull()?.let { Photos.load(it, 160) } else null
                val rowH = maxOf(lines.size * 12f, if (photo != null) 48f else 0f, if (b.fragile) 24f else 12f) + 8f
                if (pg.page == null || pg.y + rowH > pg.h - 46f) { pg.newPage(); header() }
                val top = pg.y
                pg.text("#${b.number}", cNo + 4f, pg.head)
                if (b.fragile) { pg.y = top + 12f; pg.text("FRAGILE", cNo + 4f, pg.red, cRoom - cNo - 6f); pg.y = top }
                pg.text(b.room.ifBlank { "-" }, cRoom, pg.body, cWhat - cRoom - 8f)
                lines.forEachIndexed { i, l -> pg.y = top + i * 12f; pg.text(l, cWhat, pg.body, cTo - cWhat - 10f) }
                pg.y = top
                pg.text(b.destination.ifBlank { "-" }, cTo, pg.body, cSt - cTo - 6f)
                pg.text(b.status.label, cSt, pg.body, pg.w - pg.margin - cSt - (if (photo != null) 50f else 0f))
                if (photo != null) drawPhoto(pg, photo, RectF(pg.w - pg.margin - 44f, top - 9f, pg.w - pg.margin, top + 35f))
                pg.y = top + rowH
                pg.rule(); pg.y += 12f
            }
            if (list.isEmpty()) { pg.text("No boxes yet.", pg.margin, pg.body); pg.y += 14f }
            pg.close()
            write(ctx, uri) { doc.writeTo(it) }
        } finally { doc.close() }
    }

    private fun drawPhoto(pg: Pages, bmp: Bitmap, r: RectF) {
        val s = minOf(bmp.width, bmp.height)
        val src = android.graphics.Rect((bmp.width - s) / 2, (bmp.height - s) / 2, (bmp.width + s) / 2, (bmp.height + s) / 2)
        pg.page!!.canvas.drawBitmap(bmp, src, r, Paint(Paint.FILTER_BITMAP_FLAG))
    }

    /** Big labels to tape on boxes: 4 to a page, with number, room, home and FRAGILE. */
    fun labelsPdf(ctx: Context, uri: Uri, moveId: String) {
        val move = Repo.move(moveId) ?: error("No move")
        val list = Repo.boxesOf(moveId)
        val doc = PdfDocument()
        try {
            val w = 595; val h = 842; val m = 24f
            val cw = (w - m * 3) / 2f; val ch = (h - m * 3) / 2f
            val big = Paint().apply { isAntiAlias = true; textSize = 120f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); color = Color.rgb(30, 34, 87) }
            val mid = Paint().apply { isAntiAlias = true; textSize = 26f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); color = Color.rgb(26, 27, 44) }
            val small = Paint().apply { isAntiAlias = true; textSize = 13f; typeface = Typeface.SANS_SERIF; color = Color.rgb(80, 80, 95) }
            val frag = Paint().apply { isAntiAlias = true; textSize = 30f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); color = Color.WHITE }
            val fragBg = Paint().apply { color = Color.rgb(230, 90, 30) }
            val border = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.rgb(30, 34, 87); pathEffect = android.graphics.DashPathEffect(floatArrayOf(8f, 6f), 0f) }
            val band = Paint().apply { color = Color.rgb(255, 217, 61) }
            fun fit(s: String, p: Paint, max: Float): String {
                if (p.measureText(s) <= max) return s
                var t = s; while (t.isNotEmpty() && p.measureText("$t…") > max) t = t.dropLast(1); return "$t…"
            }
            list.chunked(4).forEachIndexed { pi, chunk ->
                val page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pi + 1).create())
                val c = page.canvas
                chunk.forEachIndexed { i, b ->
                    val x = m + (i % 2) * (cw + m); val y = m + (i / 2) * (ch + m)
                    c.drawRoundRect(RectF(x, y, x + cw, y + ch), 14f, 14f, border)
                    c.drawRect(x + 2f, y + 2f, x + cw - 2f, y + 40f, band)
                    c.drawText(fit("SYED Moving · ${move.name}", small, cw - 24f), x + 12f, y + 26f, small)
                    val num = b.number.toString()
                    c.drawText(num, x + (cw - big.measureText(num)) / 2f, y + 170f, big)
                    var ty = y + 215f
                    c.drawText(fit(b.room.ifBlank { "Room not set" }, mid, cw - 24f), x + 12f, ty, mid); ty += 26f
                    if (b.destination.isNotBlank()) { c.drawText(fit("To: ${b.destination}", small.apply { textSize = 15f }, cw - 24f), x + 12f, ty, small); ty += 22f }
                    small.textSize = 13f
                    val words = b.contents.split(Regex("\\s+")).filter { it.isNotEmpty() }
                    var line = ""; var lines = 0
                    for (wd in words) {
                        val next = if (line.isEmpty()) wd else "$line $wd"
                        if (small.measureText(next) > cw - 24f) { c.drawText(line, x + 12f, ty, small); ty += 17f; lines++; line = wd; if (lines >= 4) break } else line = next
                    }
                    if (line.isNotEmpty() && lines < 4) c.drawText(fit(line, small, cw - 24f), x + 12f, ty, small)
                    if (b.fragile) {
                        val fy = y + ch - 58f
                        c.drawRoundRect(RectF(x + 12f, fy, x + cw - 12f, fy + 44f), 10f, 10f, fragBg)
                        val t = "FRAGILE · THIS SIDE UP"
                        val sz = frag.apply { textSize = 22f }
                        c.drawText(t, x + (cw - sz.measureText(t)) / 2f, fy + 30f, sz)
                    }
                }
                doc.finishPage(page)
            }
            if (list.isEmpty()) {
                val page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, 1).create())
                page.canvas.drawText("No boxes yet.", m, m + 30f, mid)
                doc.finishPage(page)
            }
            write(ctx, uri) { doc.writeTo(it) }
        } finally { doc.close() }
    }
}
