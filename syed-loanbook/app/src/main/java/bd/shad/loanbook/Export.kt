package bd.shad.loanbook

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import java.io.OutputStream

/** Writes the book out as a spreadsheet (CSV), a printable PDF, or a full backup file. */
object Export {
    fun write(ctx: Context, uri: Uri, block: (OutputStream) -> Unit) {
        ctx.contentResolver.openOutputStream(uri, "wt")?.use(block) ?: error("Could not open the file")
    }

    fun csv(ctx: Context, uri: Uri) = write(ctx, uri) { it.write(Ledger.csv(Repo.people.toList(), Repo.loans.toList()).toByteArray()) }

    fun backup(ctx: Context, uri: Uri) = write(ctx, uri) { it.write(Repo.toJson().toString(2).toByteArray()) }

    fun readText(ctx: Context, uri: Uri): String =
        ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("Could not open the file")

    /** A simple A4 page writer that starts a new page when the current one is full. */
    private class Pages(val doc: PdfDocument) {
        val w = 595; val h = 842; val margin = 40f
        var page: PdfDocument.Page? = null
        var y = 0f
        var n = 0
        val title = Paint().apply { isAntiAlias = true; textSize = 20f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); color = Color.rgb(142, 66, 32) }
        val head = Paint().apply { isAntiAlias = true; textSize = 13f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); color = Color.rgb(30, 26, 23) }
        val body = Paint().apply { isAntiAlias = true; textSize = 10f; typeface = Typeface.SANS_SERIF; color = Color.rgb(30, 26, 23) }
        val bold = Paint(body).apply { typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
        val grey = Paint(body).apply { color = Color.rgb(110, 100, 92); textSize = 8.5f }
        val line = Paint().apply { color = Color.rgb(221, 211, 203); strokeWidth = 0.8f }

        fun newPage() {
            page?.let { finish(it) }
            n++
            page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, n).create())
            y = margin + 10f
        }
        private fun finish(p: PdfDocument.Page) {
            p.canvas.drawText("SYED Loan Book  ·  page $n", margin, h - 22f, grey)
            doc.finishPage(p)
        }
        fun need(space: Float) { if (page == null || y + space > h - 50f) newPage() }
        fun text(s: String, x: Float, p: Paint) { page!!.canvas.drawText(fit(s, p, w - margin - x), x, y, p) }
        fun right(s: String, xRight: Float, p: Paint) { page!!.canvas.drawText(s, xRight - p.measureText(s), y, p) }
        fun rule() { page!!.canvas.drawLine(margin, y, w - margin, y, line) }
        fun close() { page?.let { finish(it) }; page = null }
        fun fit(s: String, p: Paint, max: Float): String {
            if (p.measureText(s) <= max) return s
            var t = s
            while (t.isNotEmpty() && p.measureText("$t…") > max) t = t.dropLast(1)
            return "$t…"
        }
    }

    /** The whole book: totals, then each person with their loans. personId limits it to one person (their statement). */
    fun pdf(ctx: Context, uri: Uri, personId: String? = null) {
        val doc = PdfDocument()
        try {
            val pg = Pages(doc)
            val today = LedgerClock.today()
            val people = if (personId != null) listOfNotNull(Repo.person(personId)) else Repo.people.sortedBy { it.name.lowercase() }
            val all = if (personId != null) Repo.loansOf(personId) else Repo.loans.toList()
            val t = Ledger.totals(all, today)
            pg.need(120f)
            pg.text(if (personId != null) "Statement: ${people.firstOrNull()?.name ?: ""}" else "Loan Book report", pg.margin, pg.title)
            pg.y += 16f
            pg.text("Made on ${Fmt.date(today)}", pg.margin, pg.grey); pg.y += 20f
            pg.text("They owe you: ${Fmt.tk(t.owedToMe)}", pg.margin, pg.bold)
            pg.text("You owe: ${Fmt.tk(t.iOwe)}", 230f, pg.bold)
            pg.text("Open loans: ${t.openLoans}", 410f, pg.bold); pg.y += 16f
            val netText = when { t.net > 0 -> "Overall, you will get back ${Fmt.tk(t.net)}"; t.net < 0 -> "Overall, you have to pay ${Fmt.tk(-t.net)}"; else -> "Overall, all square" }
            pg.text(netText, pg.margin, pg.body); pg.y += 22f

            for (p in people) {
                val ls = all.filter { it.personId == p.id }.sortedBy { it.day }
                if (ls.isEmpty()) continue
                pg.need(70f)
                pg.rule(); pg.y += 18f
                val net = Ledger.net(ls)
                pg.text(p.name + if (p.phone.isNotBlank()) "   ${p.phone}" else "", pg.margin, pg.head)
                pg.right(when { net > 0 -> "Owes you ${Fmt.tk(net)}"; net < 0 -> "You owe ${Fmt.tk(-net)}"; else -> "Settled" }, pg.w - pg.margin, pg.head)
                pg.y += 16f
                pg.text("Date", pg.margin, pg.grey); pg.text("What", 110f, pg.grey); pg.right("Amount", 380f, pg.grey)
                pg.right("Balance", pg.w - pg.margin, pg.grey); pg.y += 13f
                for (line in Ledger.statement(ls)) {
                    pg.need(14f)
                    pg.text(Fmt.date(line.day), pg.margin, pg.body)
                    pg.text(line.text, 110f, pg.body)
                    pg.right((if (line.change >= 0) "+" else "-") + Fmt.amount(kotlin.math.abs(line.change)), 380f, pg.body)
                    pg.right(Fmt.amount(line.balance), pg.w - pg.margin, pg.body)
                    pg.y += 13f
                }
                val due = ls.filter { !it.settled && it.due != null }
                for (l in due) {
                    pg.need(14f)
                    pg.text("${Fmt.tk(l.left)} left, due ${Fmt.date(l.due!!)} (${Fmt.dueText(l.due, today).lowercase()})", 110f, pg.grey)
                    pg.y += 12f
                }
                pg.y += 8f
            }
            pg.need(40f); pg.y += 10f
            pg.text("Balance: plus means they owe you, minus means you owe them.", pg.margin, pg.grey)
            pg.close()
            write(ctx, uri) { doc.writeTo(it) }
        } finally { doc.close() }
    }
}
