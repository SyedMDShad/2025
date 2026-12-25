package bd.shad.build

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object Export {
    private const val W = 595; private const val H = 842; private const val M = 40f

    /** Writes a page-by-page PDF report of one project. */
    fun reportPdf(p: Project, out: OutputStream) {
        val d = Repo.snapshot()
        val t = Sums.totals(p, d)
        val doc = PdfDocument()
        val pg = Pager(doc)
        pg.title("Home Build")
        pg.big(p.name)
        pg.note(listOfNotNull(p.place.ifBlank { null }, "Report made " + Day.nice(Day.today())).joinToString(" · "))
        pg.space(10)

        pg.head("Summary")
        if (p.budget > 0) pg.row("Budget", Fmt.tk(p.budget))
        pg.row("Expenses in the log", Fmt.tk(t.logSpent))
        pg.row("Wages paid", Fmt.tk(t.labourPaid))
        pg.row("Total spent", Fmt.tk(t.spent), true)
        pg.row("Wages still due", Fmt.tk(t.labourDue))
        if (p.budget > 0) pg.row("Budget left", Fmt.tk(p.budget - t.spent - t.labourDue), true)
        pg.row("Saved estimates", Fmt.tk(t.estimated))
        if (p.notes.isNotBlank()) { pg.space(4); pg.wrap(p.notes) }

        val est = d.estimates.filter { it.projectId == p.id }
        if (est.isNotEmpty()) {
            pg.head("Estimates")
            est.forEach { e ->
                pg.need(40)
                pg.row(e.title, Fmt.tk(e.cost), true)
                if (e.summary.isNotBlank()) pg.note(e.summary)
                e.lines.forEach { l -> pg.row("   " + l.label, l.value) }
                pg.space(6)
            }
        }

        val logs = d.logs.filter { it.projectId == p.id }.sortedBy { it.day }
        if (logs.isNotEmpty()) {
            pg.head("Expenses and work log")
            logs.forEach { l ->
                pg.row("${Day.short(l.day)} ${l.day.take(4)}   ${l.title}  (${l.category})", if (l.amount > 0) Fmt.tk(l.amount) else "")
                if (l.note.isNotBlank()) pg.note("      " + l.note)
            }
            pg.space(4)
            logs.groupBy { it.category }.forEach { (c, list) -> pg.row("Total $c", Fmt.tk(list.sumOf { it.amount })) }
            pg.row("Total", Fmt.tk(t.logSpent), true)
        }

        val ws = d.workers.filter { it.projectId == p.id }
        if (ws.isNotEmpty()) {
            pg.head("Labour")
            ws.forEach { w ->
                val earned = Sums.workerEarned(w.id, d.attends); val paid = Sums.workerPaid(w.id, d.payments)
                pg.need(36)
                pg.row("${w.name} · ${shortRole(w.role)} · ${Fmt.tk(w.wage)}/day", "Due " + Fmt.tk(earned - paid), true)
                pg.note("${Fmt.count(Sums.workerDays(w.id, d.attends), "day")} worked · earned ${Fmt.tk(earned)} · paid ${Fmt.tk(paid)}")
                pg.space(4)
            }
            pg.row("Total earned", Fmt.tk(t.labourEarned)); pg.row("Total paid", Fmt.tk(t.labourPaid)); pg.row("Total due", Fmt.tk(t.labourDue), true)
        }

        d.plans.filter { it.projectId == p.id }.forEach { plan ->
            pg.newPage()
            pg.head("Plan: ${plan.name}")
            val box = RectF(M, pg.y, W - M, pg.y + 420f)
            val v = PlanDraw.fit(plan.items, box.width(), box.height(), 1.5)
            pg.canvas.save(); pg.canvas.translate(box.left, box.top); pg.canvas.clipRect(0f, 0f, box.width(), box.height())
            PlanDraw.draw(pg.canvas, plan.items, v, box.width(), box.height(), dark = false)
            pg.canvas.restore()
            pg.y += 430f
            plan.rooms.forEach { r -> pg.row(r.label.ifBlank { "Room" }, "${Fmt.feet(r.w)} x ${Fmt.feet(r.h)} = ${Fmt.num(r.area, 0)} sqft") }
            pg.row("Total room area", "${Fmt.num(plan.roomArea, 0)} sqft", true)
        }
        pg.finish()
        doc.writeTo(out)
        doc.close()
    }

    private class Pager(val doc: PdfDocument) {
        var page: PdfDocument.Page? = null
        lateinit var canvas: Canvas
        var y = 0f
        var n = 0
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.5f; color = 0xFF1B2733.toInt() }
        val bold = Paint(text).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val soft = Paint(text).apply { color = 0xFF5B6B7C.toInt(); textSize = 9.5f }
        val accent = Paint(bold).apply { color = 0xFFD9480F.toInt(); textSize = 13f }
        init { newPage() }
        fun newPage() {
            page?.let { footer(); doc.finishPage(it) }
            n++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, n).create())
            canvas = page!!.canvas
            canvas.drawRect(0f, 0f, W.toFloat(), 6f, Paint().apply { color = 0xFFFF6B1A.toInt() })
            y = M + 6
        }
        private fun footer() {
            canvas.drawText("Home Build · page $n", M, H - 20f, soft)
        }
        fun finish() { page?.let { footer(); doc.finishPage(it) }; page = null }
        fun need(h: Int) { if (y + h > H - 50) newPage() }
        fun space(h: Int) { y += h }
        fun title(s: String) { need(20); canvas.drawText(s.uppercase(), M, y + 10, accent.apply { textSize = 10f }); accent.textSize = 13f; y += 18 }
        fun big(s: String) { need(30); canvas.drawText(s, M, y + 20, Paint(bold).apply { textSize = 22f }); y += 30 }
        fun head(s: String) {
            need(50); y += 12
            canvas.drawText(s, M, y + 12, accent); y += 18
            canvas.drawLine(M, y, W - M, y, Paint().apply { color = 0x33000000; strokeWidth = 0.7f }); y += 8
        }
        fun note(s: String) { lines(s, soft, W - 2 * M).forEach { need(13); canvas.drawText(it, M, y + 10, soft); y += 13 } }
        fun wrap(s: String) { lines(s, text, W - 2 * M).forEach { need(14); canvas.drawText(it, M, y + 10, text); y += 14 } }
        fun row(label: String, value: String, strong: Boolean = false) {
            val p = if (strong) bold else text
            val vw = p.measureText(value)
            val ls = lines(label, p, W - 2 * M - vw - 16)
            need(14 * ls.size)
            canvas.drawText(value, W - M - vw, y + 10, p)
            ls.forEach { canvas.drawText(it, M, y + 10, p); y += 14 }
        }
        fun lines(s: String, p: Paint, max: Float): List<String> {
            val out = ArrayList<String>()
            s.split("\n").forEach { para ->
                var cur = ""
                para.split(" ").forEach { w ->
                    val tryS = if (cur.isEmpty()) w else "$cur $w"
                    if (p.measureText(tryS) <= max || cur.isEmpty()) cur = tryS else { out.add(cur); cur = w }
                }
                out.add(cur)
            }
            return out
        }
    }

    fun reportFile(ctx: Context, p: Project): File {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, "${safeName(p.name)}-report.pdf")
        f.outputStream().use { reportPdf(p, it) }
        return f
    }

    private fun q(s: String): String = if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    private fun n(d: Double): String = if (d == Math.floor(d)) d.toLong().toString() else String.format(java.util.Locale.US, "%.2f", d)

    /** CSV for a spreadsheet. kind 0 = expenses, 1 = labour, 2 = estimates. */
    fun csv(kind: Int, p: Project): String {
        val d = Repo.snapshot()
        val sb = StringBuilder("\uFEFF")
        fun line(vararg c: String) { sb.append(c.joinToString(",") { q(it) }).append("\r\n") }
        when (kind) {
            0 -> {
                line("Date", "What", "Type", "Amount (Tk)", "Notes", "Photos")
                d.logs.filter { it.projectId == p.id }.sortedBy { it.day }.forEach { line(it.day, it.title, it.category, n(it.amount), it.note, it.photos.size.toString()) }
            }
            1 -> {
                line("Worker", "Work", "Phone", "Date", "Attendance", "Wage (Tk)", "Earned (Tk)", "Paid (Tk)", "Note")
                d.workers.filter { it.projectId == p.id }.forEach { w ->
                    d.attends.filter { it.workerId == w.id }.sortedBy { it.day }.forEach { a ->
                        line(w.name, shortRole(w.role), w.phone, a.day, if (a.value >= 1) "Full" else "Half", n(a.wage), n(a.value * a.wage), "", "")
                    }
                    d.payments.filter { it.workerId == w.id }.sortedBy { it.day }.forEach { pay ->
                        line(w.name, shortRole(w.role), w.phone, pay.day, "Payment", "", "", n(pay.amount), pay.note)
                    }
                }
            }
            else -> {
                line("Date", "Estimate", "Type", "Item", "Value", "Total cost (Tk)")
                d.estimates.filter { it.projectId == p.id }.forEach { e ->
                    if (e.lines.isEmpty()) line(e.day, e.title, e.kind, "", "", n(e.cost))
                    e.lines.forEachIndexed { i, l -> line(e.day, e.title, e.kind, l.label, l.value, if (i == 0) n(e.cost) else "") }
                }
            }
        }
        return sb.toString()
    }

    fun share(ctx: Context, f: File, mime: String) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val i = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // ---------- Backup ----------
    /** A ZIP with all data and all photos. */
    fun writeBackup(out: OutputStream) {
        val json = Repo.snapshot().toJson().toString(1)
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("build.json")); z.write(json.toByteArray(Charsets.UTF_8)); z.closeEntry()
            Repo.photoDir.listFiles()?.filter { it.isFile }?.forEach { f ->
                z.putNextEntry(ZipEntry("photos/" + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
            }
        }
    }

    private val safePhoto = Regex("^[A-Za-z0-9._-]{1,80}\\.jpg$")

    /** Reads a backup (ZIP or plain JSON). Photos are copied in; the JSON text is returned for Repo.restore. */
    fun readBackup(ctx: Context, uri: Uri): String? {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        if (bytes.size > 1 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
            var json: String? = null
            ZipInputStream(bytes.inputStream()).use { z ->
                var e = z.nextEntry
                while (e != null) {
                    val name = e.name
                    if (!e.isDirectory) {
                        if (name == "build.json") json = z.readBytes().toString(Charsets.UTF_8)
                        else if (name.startsWith("photos/")) {
                            val fn = name.removePrefix("photos/")
                            if (safePhoto.matches(fn)) {
                                val f = File(Repo.photoDir, fn)
                                if (!f.exists()) f.outputStream().use { z.copyTo(it) }
                            }
                        }
                    }
                    e = z.nextEntry
                }
            }
            return json
        }
        return bytes.toString(Charsets.UTF_8).trimStart('\uFEFF')
    }
}
