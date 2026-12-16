package bd.shad.floorplan

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class ExportOpts(val dims: Boolean = true, val furniture: Boolean = true, val elec: Boolean = true)

/** Turns a plan into a PNG picture or a PDF, drawn with the same code as the screen, on white paper. */
object Export {
    private const val EMPTY = 360.0

    private fun paint(color: Int, size: Float, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; textSize = size; textAlign = align
            typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }

    private fun boundsOf(f: Floor): Bounds = Geo.bounds(f) ?: Bounds(0.0, 0.0, EMPTY, EMPTY * 0.66)

    private fun opts(plan: Plan, d: Float, o: ExportOpts) = RenderOpts(
        Palette.print(), plan.units, plan.wallThick, d, o.dims, o.furniture, o.elec, false, false, null, null
    )

    /** A neat length for the scale bar: 1, 2, 5, 10, 20 ft (or m) and so on. */
    private fun niceBar(maxInches: Double, u: Units): Double {
        val unit = if (u == Units.FEET) 12.0 else IN_PER_M
        val target = maxInches / unit
        if (target <= 0) return unit
        val p = 10.0.pow(kotlin.math.floor(kotlin.math.log10(target)))
        val step = listOf(1.0, 2.0, 5.0, 10.0).last { it * p <= target }
        return step * p * unit
    }

    private fun scaleBar(c: Canvas, x: Float, y: Float, s: Float, u: Units, maxPx: Float, d: Float) {
        val len = niceBar((maxPx / s).toDouble(), u)
        val px = (len * s).toFloat()
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF111111.toInt(); strokeWidth = 1.6f * d }
        c.drawLine(x, y, x + px, y, line)
        c.drawLine(x, y - 5 * d, x, y + 5 * d, line)
        c.drawLine(x + px, y - 5 * d, x + px, y + 5 * d, line)
        c.drawLine(x + px / 2, y - 3 * d, x + px / 2, y + 3 * d, line)
        val t = paint(0xFF333333.toInt(), 10f * d, align = Paint.Align.CENTER)
        c.drawText("0", x, y + 16 * d, t)
        c.drawText(Fmt.len(len, u), x + px, y + 16 * d, t)
    }

    fun png(plan: Plan, floorIx: Int, o: ExportOpts): ByteArray {
        val f = plan.floors[floorIx.coerceIn(0, plan.floors.lastIndex)]
        val b = boundsOf(f)
        val d = 3f
        val maxSide = 2200f
        val margin = 70f * d
        val head = 70f * d; val foot = 50f * d
        val s = min(maxSide / max(b.w, 24.0), maxSide / max(b.h, 24.0)).toFloat().coerceIn(0.4f, 12f)
        val dw = (b.w * s).toFloat(); val dh = (b.h * s).toFloat()
        val w = max(dw + 2 * margin, 1400f).toInt()
        val h = (dh + 2 * margin + head + foot).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFFFFFFF.toInt())
        val v = ViewT(s, ((w - dw) / 2 - b.minX * s).toFloat(), (head + margin - b.minY * s).toFloat())
        c.save()
        c.clipRect(0f, head, w.toFloat(), h - foot)
        Renderer.draw(c, f, v, opts(plan, d, o), w.toFloat(), h.toFloat())
        c.restore()
        // title
        c.drawText(plan.name, 24f * d, 30f * d, paint(0xFF0D1A33.toInt(), 22f * d, true))
        c.drawText("${f.name}  ·  ${Fmt.area(f.area, plan.units)}  ·  ${f.rooms.size} rooms", 24f * d, 52f * d, paint(0xFF4B5D7C.toInt(), 13f * d))
        val accent = Paint().apply { color = 0xFF2F7BFF.toInt() }
        c.drawRect(0f, 0f, w.toFloat(), 4f * d, accent)
        scaleBar(c, 24f * d, h - foot + 14f * d, s, plan.units, min(w * 0.3f, 600f), d)
        c.drawText("SYED Floor Plan  ·  ${Fmt.date(System.currentTimeMillis())}", w - 24f * d, h - 18f * d,
            paint(0xFF8090A8.toInt(), 10f * d, align = Paint.Align.RIGHT))
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    /** One A4 landscape page per floor: the drawing on the left, rooms and electric points on the right. */
    fun pdf(plan: Plan, o: ExportOpts): ByteArray {
        val doc = PdfDocument()
        val pw = 842; val ph = 595
        val side = 230f; val m = 24f
        try {
            plan.floors.forEachIndexed { i, f ->
                val page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, i + 1).create())
                val c = page.canvas
                val d = 0.85f
                // title band
                c.drawRect(0f, 0f, pw.toFloat(), 3f, Paint().apply { color = 0xFF2F7BFF.toInt() })
                c.drawText(plan.name, m, 32f, paint(0xFF0D1A33.toInt(), 17f, true))
                c.drawText("${f.name}  ·  ${Fmt.area(f.area, plan.units)}", m, 50f, paint(0xFF4B5D7C.toInt(), 10.5f))
                c.drawText("Page ${i + 1} of ${plan.floors.size}", pw - m, 32f, paint(0xFF8090A8.toInt(), 9f, align = Paint.Align.RIGHT))
                // drawing box
                val bx = m; val by = 64f; val bw = pw - side - 2 * m - 12f; val bh = ph - by - 46f
                val b = boundsOf(f)
                val pad = 18f
                val s = min((bw - 2 * pad) / max(b.w, 24.0), (bh - 2 * pad) / max(b.h, 24.0)).toFloat()
                val v = ViewT(s, (bw / 2 - (b.minX + b.w / 2) * s).toFloat(), (bh / 2 - (b.minY + b.h / 2) * s).toFloat())
                c.save()
                c.translate(bx, by)
                c.clipRect(0f, 0f, bw, bh)
                Renderer.draw(c, f, v, opts(plan, d, o), bw, bh)
                c.restore()
                c.drawRect(bx, by, bx + bw, by + bh, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFC9D5E6.toInt(); strokeWidth = 0.8f })
                scaleBar(c, bx, ph - 26f, s, plan.units, bw * 0.3f, 0.8f)
                c.drawText("SYED Floor Plan  ·  ${Fmt.date(System.currentTimeMillis())}", bx + bw, ph - 14f,
                    paint(0xFF8090A8.toInt(), 8f, align = Paint.Align.RIGHT))
                // schedule column
                schedule(c, plan, f, pw - side - m, by, side, ph - by - 20f)
                doc.finishPage(page)
            }
            val out = ByteArrayOutputStream()
            doc.writeTo(out)
            return out.toByteArray()
        } finally {
            doc.close()
        }
    }

    private fun schedule(c: Canvas, plan: Plan, f: Floor, x: Float, y0: Float, w: Float, maxH: Float) {
        val u = plan.units
        val head = paint(0xFF2F7BFF.toInt(), 10f, true)
        val name = paint(0xFF111111.toInt(), 9f, true)
        val body = paint(0xFF333333.toInt(), 8.5f)
        val right = paint(0xFF111111.toInt(), 9f, align = Paint.Align.RIGHT)
        val line = Paint().apply { color = 0xFFDDE5F0.toInt(); strokeWidth = 0.6f }
        var y = y0 + 10f
        val bottom = y0 + maxH
        fun fits(extra: Float) = y + extra < bottom
        c.drawText("ROOMS", x, y, head); y += 14f
        for (r in f.rooms.sortedBy { it.name.lowercase(Locale.US) }) {
            if (!fits(24f)) { c.drawText("…", x, y, body); y += 12f; break }
            c.drawText(clip(r.name, name, w * 0.55f), x, y, name)
            c.drawText(Fmt.area(r.area, u), x + w, y, right)
            y += 11f
            c.drawText(Fmt.size(r.w, r.h, u), x, y, body)
            y += 6f; c.drawLine(x, y, x + w, y, line); y += 10f
        }
        if (f.rooms.isNotEmpty() && fits(16f)) {
            c.drawText("Floor total", x, y, name); c.drawText(Fmt.area(f.area, u), x + w, y, right); y += 12f
            if (u == Units.FEET) { c.drawText(String.format(Locale.US, "%,.1f m²", f.area / (IN_PER_M * IN_PER_M)), x + w, y, paint(0xFF555555.toInt(), 8.5f, align = Paint.Align.RIGHT)); y += 12f }
        }
        val doors = f.openings.count { OpenKind.isDoor(it.kind) }
        if (fits(14f)) { c.drawText("Doors $doors  ·  Windows ${f.openings.size - doors}", x, y, body); y += 18f }
        val byRoom = Summary.elecByRoom(f, plan.wallThick)
        if (byRoom.isNotEmpty() && fits(30f)) {
            c.drawText("ELECTRIC POINTS", x, y, head); y += 14f
            for (re in byRoom) {
                if (!fits(24f)) { c.drawText("…", x, y, body); y += 12f; break }
                c.drawText(clip(re.room, name, w), x, y, name); y += 11f
                for (ln in wrap(Summary.countsText(re.counts), body, w)) {
                    if (!fits(12f)) break
                    c.drawText(ln, x, y, body); y += 10.5f
                }
                y += 4f
            }
            if (fits(14f)) {
                c.drawLine(x, y, x + w, y, line); y += 11f
                for (ln in wrap("Total: " + Summary.countsText(Summary.elecTotals(f)), name, w)) {
                    if (!fits(12f)) break
                    c.drawText(ln, x, y, name); y += 11f
                }
            }
            if (f.wires.isNotEmpty() && fits(14f)) { c.drawText("Wire drawn (rough): " + Fmt.wire(Summary.wireTotal(f), u), x, y, body) }
        }
    }

    private fun clip(s: String, p: Paint, maxW: Float): String {
        if (p.measureText(s) <= maxW) return s
        var t = s
        while (t.isNotEmpty() && p.measureText("$t…") > maxW) t = t.dropLast(1)
        return "$t…"
    }

    private fun wrap(s: String, p: Paint, maxW: Float): List<String> {
        val out = mutableListOf<String>(); var cur = ""
        for (word in s.split(" ")) {
            val next = if (cur.isEmpty()) word else "$cur $word"
            if (p.measureText(next) <= maxW || cur.isEmpty()) cur = next else { out.add(cur); cur = word }
        }
        if (cur.isNotEmpty()) out.add(cur)
        return out
    }

    fun share(ctx: Context, bytes: ByteArray, name: String, mime: String) {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, name.replace("/", "-"))
        f.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, "Share plan").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        android.util.Log.i(TAG, "shared $mime ${bytes.size} bytes")
    }
}
