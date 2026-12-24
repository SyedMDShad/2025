package bd.shad.madrasa

import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint

/** Round, box and signature seals, drawn with a clear background so they can go on any paper. */
object Seals {
    val inks = listOf("Blue" to 0xFF1E3FA8.toInt(), "Violet" to 0xFF5B2A9E.toInt(), "Red" to 0xFFC0182F.toInt(), "Black" to 0xFF161616.toInt(), "Green" to 0xFF0E6B3A.toInt())

    private fun tp(size: Float, color: Int, bold: Boolean = true) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color; typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    fun render(f: Map<String, String>, size: Int = 1000): Bitmap {
        val ink = inks.firstOrNull { it.first == f["ink"] }?.second ?: inks[0].second
        return when (f["kind"]) {
            "Box" -> box(f, ink, size)
            "Signature" -> signature(f, ink, size)
            else -> round(f, ink, size)
        }
    }

    private fun round(f: Map<String, String>, ink: Int, s: Int): Bitmap {
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val u = s / 1000f
        val cx = s / 2f; val cy = s / 2f
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; style = Paint.Style.STROKE }
        line.strokeWidth = 14f * u; c.drawCircle(cx, cy, 470f * u, line)
        line.strokeWidth = 5f * u; c.drawCircle(cx, cy, 440f * u, line)
        line.strokeWidth = 6f * u; c.drawCircle(cx, cy, 300f * u, line)

        fun arcText(text: String, top: Boolean) {
            if (text.isBlank()) return
            val p = tp(70f * u, ink); p.textAlign = Paint.Align.CENTER
            val r = if (top) 345f * u else 395f * u
            val maxLen = (Math.PI * r * 0.86).toFloat()
            while (p.measureText(text) > maxLen && p.textSize > 24f * u) p.textSize *= 0.94f
            val oval = RectF(cx - r, cy - r, cx + r, cy + r)
            val path = Path()
            if (top) path.addArc(oval, 180f, 180f) else path.addArc(oval, 180f, -180f)
            c.drawTextOnPath(text, path, 0f, 0f, p)
        }
        arcText(f["top"].orEmpty().replace("\n", " "), true)
        arcText(f["bottom"].orEmpty().replace("\n", " "), false)
        // stars between the two words
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }
        listOf(-1f, 1f).forEach { side ->
            val x = cx + side * 370f * u
            val p = Path()
            for (i in 0 until 10) {
                val rad = if (i % 2 == 0) 26f * u else 11f * u
                val a = Math.toRadians((i * 36 - 90).toDouble())
                val px = x + (rad * Math.cos(a)).toFloat(); val py = cy + (rad * Math.sin(a)).toFloat()
                if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
            }
            p.close(); c.drawPath(p, dot)
        }
        // centre words
        val center = f["center"].orEmpty()
        if (center.isNotBlank()) {
            val p = tp(78f * u, ink)
            var lay = StaticLayout.Builder.obtain(center, 0, center.length, p, (480 * u).toInt()).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
            while (lay.height > 420 * u && p.textSize > 26 * u) {
                p.textSize *= 0.9f
                lay = StaticLayout.Builder.obtain(center, 0, center.length, p, (480 * u).toInt()).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
            }
            c.save(); c.translate(cx - 240 * u, cy - lay.height / 2f); lay.draw(c); c.restore()
        }
        return b
    }

    private fun box(f: Map<String, String>, ink: Int, s: Int): Bitmap {
        val w = s; val h = (s * 0.5f).toInt()
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val u = w / 1000f
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; style = Paint.Style.STROKE; strokeWidth = 12f * u }
        c.drawRoundRect(RectF(10 * u, 10 * u, w - 10 * u, h - 10 * u), 26 * u, 26 * u, line)
        line.strokeWidth = 4f * u
        c.drawRoundRect(RectF(30 * u, 30 * u, w - 30 * u, h - 30 * u), 16 * u, 16 * u, line)
        val lines = listOf(f["line1"].orEmpty() to 82f, f["line2"].orEmpty() to 54f, f["line3"].orEmpty() to 48f).filter { it.first.isNotBlank() }
        val layouts = lines.map { (t, sz) ->
            val p = tp(sz * u, ink, sz > 60)
            var l = StaticLayout.Builder.obtain(t, 0, t.length, p, (880 * u).toInt()).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
            while (l.lineCount > 2 && p.textSize > 22 * u) { p.textSize *= 0.9f; l = StaticLayout.Builder.obtain(t, 0, t.length, p, (880 * u).toInt()).setAlignment(Layout.Alignment.ALIGN_CENTER).build() }
            l
        }
        var total = layouts.sumOf { it.height } + (layouts.size - 1) * 14 * u
        var scale = 1f
        if (total > h - 100 * u) scale = (h - 100 * u) / total
        var y = (h - total * scale) / 2f
        c.save(); c.scale(scale, scale, w / 2f, 0f)
        y /= scale
        layouts.forEach { l -> c.save(); c.translate(60 * u, y); l.draw(c); c.restore(); y += l.height + 14 * u }
        c.restore()
        return b
    }

    private fun signature(f: Map<String, String>, ink: Int, s: Int): Bitmap {
        val w = s; val h = (s * 0.42f).toInt()
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val u = w / 1000f
        val texts = listOf(f["signName"].orEmpty() to 64f, f["signRole"].orEmpty() to 52f, f["line1"].orEmpty() to 46f, f["line2"].orEmpty() to 38f).filter { it.first.isNotBlank() }
        var y = 40f * u
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; strokeWidth = 4f * u }
        c.drawLine(200 * u, y, 800 * u, y, line)
        y += 18 * u
        texts.forEachIndexed { i, (t, sz) ->
            val p = tp(sz * u, ink, i < 2)
            val l = StaticLayout.Builder.obtain(t, 0, t.length, p, (940 * u).toInt()).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
            c.save(); c.translate(30 * u, y); l.draw(c); c.restore(); y += l.height + 4 * u
        }
        return b
    }
}

