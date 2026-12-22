package bd.shad.bazar

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/** Draws a bazar list as a picture, with or without prices, to send to someone who will do the shopping. */
object Export {
    private const val W = 1080

    fun bitmap(s: ShopList, withPrices: Boolean): Bitmap {
        val lines = s.items.sortedBy { Catalog.categories.indexOfFirst { c -> c.id == it.cat } }
        val rowH = 86; val top = 300; val bottomH = if (withPrices) 230 else 130
        val h = top + lines.size * rowH + bottomH
        val bm = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bm)
        c.drawColor(0xFFF6F2EA.toInt())
        val green = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0E5A39.toInt() }
        c.drawRect(0f, 0f, W.toFloat(), 230f, green)
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = 58f; typeface = Typeface.DEFAULT_BOLD }
        val mint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFCFE9D9.toInt(); textSize = 34f }
        c.drawText(listTitle(s), 48f, 100f, white)
        c.drawText(Fmt.dayName(s.date) + ", " + Fmt.date(s.date) + "  ·  " + (Repo.area(s.areaId)?.name ?: ""), 48f, 160f, mint)
        c.drawText((Repo.profile(s.profileId)?.let { it.icon + " " + it.name } ?: "") + "  ·  " + digits("${lines.size}") + t("টা জিনিস", " items"), 48f, 205f, mint)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF17211B.toInt(); textSize = 40f }
        val soft = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF59625B.toInt(); textSize = 34f }
        val strong = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0E5A39.toInt(); textSize = 38f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.RIGHT }
        val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0E5A39.toInt(); style = Paint.Style.STROKE; strokeWidth = 4f }
        val line = Paint().apply { color = 0x22064E3B }
        var y = top.toFloat()
        lines.forEachIndexed { i, l ->
            c.drawRoundRect(RectF(48f, y + 18f, 98f, y + 68f), 10f, 10f, box)
            if (l.bought) c.drawText("✓", 56f, y + 62f, strong.apply { textAlign = Paint.Align.LEFT })
            strong.textAlign = Paint.Align.RIGHT
            val name = digits("${i + 1}. ") + itemEmoji(l.item) + " " + l.name
            c.drawText(ellipsize(name, ink, if (withPrices) 560f else 700f), 120f, y + 56f, ink)
            c.drawText(qtyText(l.qty, l.unit), if (withPrices) 820f else W - 48f, y + 56f, soft.apply { textAlign = Paint.Align.RIGHT })
            if (withPrices) {
                val v = l.paid ?: lineEstimate(l, s.areaId)
                c.drawText(if (v != null) (if (l.paid == null) "≈ " else "") + Fmt.money(v) else "—", W - 48f, y + 56f, strong)
            }
            c.drawRect(48f, y + rowH - 2f, W - 48f, y + rowH.toFloat(), line)
            y += rowH
        }
        if (withPrices) {
            val tot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0E5A39.toInt(); textSize = 48f; typeface = Typeface.DEFAULT_BOLD }
            c.drawText(if (s.spent > 0) t("মোট খরচ", "Total spent") else t("আনুমানিক মোট", "Estimated total"), 48f, y + 80f, tot)
            c.drawText(Fmt.money(if (s.spent > 0) s.spent else listEstimate(s)), W - 48f, y + 80f, tot.apply { textAlign = Paint.Align.RIGHT })
            y += 110f
        }
        c.drawText("SYED Bazar", 48f, y + 70f, soft.apply { textAlign = Paint.Align.LEFT; textSize = 28f })
        return bm
    }

    private fun ellipsize(s: String, p: Paint, max: Float): String {
        if (p.measureText(s) <= max) return s
        var e = s
        while (e.length > 2 && p.measureText("$e…") > max) e = e.dropLast(1)
        return "$e…"
    }

    private fun fileName(s: ShopList, withPrices: Boolean, ext: String) =
        "bazar-" + s.date + (if (withPrices) "-with-prices" else "") + "." + ext

    fun png(ctx: Context, s: ShopList, withPrices: Boolean): File {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, fileName(s, withPrices, "png"))
        f.outputStream().use { bitmap(s, withPrices).compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f
    }

    fun pdf(ctx: Context, s: ShopList, withPrices: Boolean): File {
        val bm = bitmap(s, withPrices)
        val doc = PdfDocument()
        val pageW = 595; val pageH = 842
        val scale = pageW.toFloat() / bm.width
        val perPage = (pageH / scale).toInt()
        var off = 0; var n = 1
        while (off < bm.height) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, n++).create())
            page.canvas.drawColor(0xFFFFFFFF.toInt())
            page.canvas.scale(scale, scale)
            page.canvas.drawBitmap(bm, 0f, -off.toFloat(), null)
            doc.finishPage(page)
            off += perPage
        }
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, fileName(s, withPrices, "pdf"))
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return f
    }

    fun share(ctx: Context, f: File, mime: String) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), t("লিস্ট পাঠান", "Send list")))
    }

    /** Saves the picture in the phone's gallery (Pictures/SYED Bazar). */
    fun saveToGallery(ctx: Context, s: ShopList, withPrices: Boolean): Boolean = runCatching {
        val v = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName(s, withPrices, "png"))
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SYED Bazar")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: return false
        ctx.contentResolver.openOutputStream(uri)?.use { bitmap(s, withPrices).compress(Bitmap.CompressFormat.PNG, 100, it) }
        true
    }.getOrDefault(false)
}
