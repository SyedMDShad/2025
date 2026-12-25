package bd.shad.tax

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/** Makes a one or two page A4 summary of a calculation. */
object Pdf {
    private const val W = 595
    private const val H = 842
    private const val M = 40f

    fun fileName(i: TaxInput): String {
        val t = i.title.ifBlank { "Tax" }.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().replace(' ', '-').take(40).ifBlank { "Tax" }
        return "Tax-AY${i.ay}-$t.pdf"
    }

    fun build(ctx: Context, i: TaxInput): File {
        val t = Repo.table(i.ay)
        val res = TaxCalc.calc(i, t)
        val steps = TaxCalc.steps(i, t, res)
        val doc = PdfDocument()
        val lime = Color.rgb(127, 168, 21)
        val dark = Color.rgb(23, 28, 16)
        val grey = Color.rgb(95, 106, 82)
        val pTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dark; textSize = 22f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
        val pHead = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = lime; textSize = 10.5f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); letterSpacing = 0.08f }
        val pText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dark; textSize = 11f }
        val pBold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dark; textSize = 11.5f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
        val pSmall = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = grey; textSize = 8.8f }
        val pRight = Paint(pText).apply { textAlign = Paint.Align.RIGHT }
        val pRightBold = Paint(pBold).apply { textAlign = Paint.Align.RIGHT }
        val pLine = Paint().apply { color = Color.rgb(222, 230, 205); strokeWidth = 0.8f }
        val pBand = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(236, 246, 205) }

        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        fun footer() {
            val c = page!!.canvas
            c.drawText("Developed by Syed MD Shad / Shad.Linux@Gmail.Com / +8801756684429", M, H - 26f, pSmall)
            c.drawText("Page $pageNo", W - M - 30f, H - 26f, pSmall)
        }
        fun newPage() {
            page?.let { footer(); doc.finishPage(it) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            y = M + 10f
        }
        fun need(h: Float) { if (y + h > H - 60f) newPage() }
        fun wrap(text: String, paint: Paint, width: Float): List<String> {
            val out = ArrayList<String>(); var line = ""
            for (w in text.split(" ")) {
                val tryLine = if (line.isEmpty()) w else "$line $w"
                if (paint.measureText(tryLine) > width && line.isNotEmpty()) { out.add(line); line = w } else line = tryLine
            }
            if (line.isNotEmpty()) out.add(line)
            return out
        }
        fun head(text: String) { need(34f); y += 14f; page!!.canvas.drawText(text.uppercase(), M, y, pHead); y += 10f }
        fun row(label: String, value: String, detail: String = "", strong: Boolean = false) {
            val lines = if (detail.isBlank()) emptyList() else wrap(detail, pSmall, W - 2 * M - 150f)
            val h = 18f + lines.size * 11f
            need(h)
            val c = page!!.canvas
            if (strong) c.drawRect(RectF(M - 6f, y + 2f, W - M + 6f, y + h + 2f), pBand)
            y += 14f
            c.drawText(label, M, y, if (strong) pBold else pText)
            c.drawText(value, W - M, y, if (strong) pRightBold else pRight)
            lines.forEach { y += 11f; c.drawText(it, M, y, pSmall) }
            y += 6f
            c.drawLine(M, y, W - M, y, pLine)
        }

        newPage()
        val c0 = page!!.canvas
        c0.drawRect(RectF(0f, 0f, W.toFloat(), 6f), Paint().apply { color = lime })
        c0.drawText("Tax", M, y + 6f, pHead); y += 30f
        c0.drawText(i.title.ifBlank { "Income tax summary" }, M, y, pTitle); y += 18f
        c0.drawText("Bangladesh personal income tax, assessment year ${t.ay} (income ${t.incomeYear})", M, y, pText); y += 14f
        c0.drawText("Made on " + Fmt.date(System.currentTimeMillis()), M, y, pSmall); y += 8f

        // Result box.
        need(70f)
        val c1 = page!!.canvas
        val box = RectF(M, y + 8f, W - M, y + 70f)
        c1.drawRoundRect(box, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(28, 37, 12) })
        c1.drawText(if (res.net >= 0) "TAX TO PAY" else "REFUND DUE", M + 16f, y + 30f, Paint(pHead).apply { color = Color.rgb(215, 245, 106) })
        c1.drawText(Fmt.tk(kotlin.math.abs(res.net)), M + 16f, y + 58f, Paint(pTitle).apply { color = Color.WHITE; textSize = 24f })
        val pW = Paint(pText).apply { color = Color.rgb(220, 230, 200); textAlign = Paint.Align.RIGHT }
        c1.drawText("Total tax " + Fmt.tk(res.total), W - M - 16f, y + 32f, pW)
        c1.drawText("Effective rate " + Fmt.pct(res.effectiveRate), W - M - 16f, y + 50f, pW)
        y += 78f

        head("About the taxpayer")
        row("Category", i.category.label)
        if (i.disabledChildren > 0) row("Children or dependants with a disability", i.disabledChildren.toString())
        if (t.minTaxByArea) row("Area", AREAS[i.area.coerceIn(0, 2)])
        if (i.firstTime) row("First-time return", "Yes")
        if (t.filingRule) row("Return filed", FILING[i.filing.coerceIn(0, 3)])

        head("Income for the year")
        row("Salary (gross)", Fmt.tk(i.salary))
        row("Business or profession", Fmt.tk(i.business))
        row("Rent (house property)", Fmt.tk(i.rent))
        row("Other income", Fmt.tk(i.other))

        if (i.investTotal > 0) {
            head("Investments for the rebate")
            if (i.savingsCert > 0) row("Savings certificates and bonds", Fmt.tk(i.savingsCert))
            if (i.dps > 0) row("DPS", Fmt.tk(i.dpsCounted), if (i.dps > DPS_CAP) "Entered ${Fmt.tk(i.dps)}; only ${Fmt.tk(DPS_CAP)} counts" else "")
            if (i.insurance > 0) row("Life insurance premium", Fmt.tk(i.insurance))
            if (i.providentFund > 0) row("Provident fund", Fmt.tk(i.providentFund))
            if (i.shares > 0) row("Listed shares and mutual funds", Fmt.tk(i.shares))
            if (i.donation > 0) row("Zakat and approved donations", Fmt.tk(i.donation))
            if (i.otherInvest > 0) row("Other allowed investment", Fmt.tk(i.otherInvest))
            row("Total counted", Fmt.tk(i.investTotal), strong = true)
        }
        if (i.netWealth > 0 || i.carsOrBigHouse || i.taxPaid > 0) {
            head("Wealth and tax paid")
            if (i.netWealth > 0) row("Net wealth", Fmt.tk(i.netWealth))
            if (i.carsOrBigHouse) row("More than one car, or a house over 8,000 sq ft", "Yes")
            if (i.taxPaid > 0) row("Tax already paid (TDS, advance tax)", Fmt.tk(i.taxPaid))
        }

        head("Step by step")
        steps.forEach { row(it.label, it.value, it.detail, it.strong) }

        head("Notes")
        val notes = "This is an estimate made with Tax & Money using the rates for assessment year ${t.ay}" +
            (if (t.edited || t.custom) " (rates edited in the app)" else "") + ". It only calculates and does not file anything. " +
            "Check your return with the NBR e-return system or a tax adviser. Rates source: " + t.source
        wrap(notes, pSmall, W - 2 * M).forEach { need(12f); y += 11f; page!!.canvas.drawText(it, M, y, pSmall) }

        footer()
        doc.finishPage(page!!)
        val dir = File(ctx.cacheDir, "pdf").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, fileName(i))
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return f
    }

    fun share(ctx: Context, f: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Share tax summary").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun open(ctx: Context, f: File): Boolean {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        return runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
    }

    /** Copies the PDF into Downloads/Tax & Money. Returns the folder text to show, or null if it failed. */
    fun saveToDownloads(ctx: Context, f: File): String? = runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, f.name)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Tax & Money")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("no uri")
        ctx.contentResolver.openOutputStream(uri)!!.use { out -> f.inputStream().use { it.copyTo(out) } }
        "Downloads/Tax & Money/" + f.name
    }.getOrNull()
}
