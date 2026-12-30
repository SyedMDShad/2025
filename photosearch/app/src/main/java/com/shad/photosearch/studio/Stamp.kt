package com.shad.photosearch

import android.content.Context
import android.graphics.*
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.*

/**
 * Stickers and shapes for the photo and the video editor. All shapes are drawn here by our own lines; "e:" is a letter of the phone's own emoji font, "d:" writes the day as words.
 */
object Stamp {
    private val FACES = "😀 😂 😍 🥰 😎 🤩 🥳 😇 🤔 😢 😮 😴 👍 👏 🙏 💪 👉 👇 ✌️ 🤝"; private val THINGS = "❤️ 💛 💚 💙 🔥 ✨ ⭐ 🌙 🕌 🕋 📿 🌹 🌸 🌿 🌴 🌈 ☀️ 🌧️ 🎉 🎁 🎂 ☕ 🍔 🚗 ✈️ 🏠 📍 📷 ⚽ 🐄 🐓 🐈"
    val GROUPS: List<Pair<String, List<String>>> = listOf(
        "Shapes" to listOf("heart", "star", "disc", "ring", "square", "frame", "round", "triangle", "diamond", "hexagon", "drop", "moon", "bolt", "burst", "ribbon", "cloud"),
        "Arrows" to listOf("right", "left", "up", "down", "bend", "loop", "both", "pointer"),
        "Bubbles" to listOf("say", "think", "shout", "note", "banner"),
        "Marks" to listOf("tick", "cross", "question", "exclaim", "circled", "underline", "wave", "focus", "sparks", "line"),
        "Faces" to FACES.split(" ").map { "e:$it" }, "Things" to THINGS.split(" ").map { "e:$it" },
        "Date" to listOf("d:d MMMM yyyy", "d:EEEE", "d:dd.MM.yyyy", "d:time", "d:d MMM, time"))
    /** an emoji keeps its own colours */
    fun tinted(s: String) = !s.startsWith("e:") && s != Pad.ART
    fun label(s: String) = if (s.startsWith("e:")) s.substring(2) else s.replaceFirstChar { it.uppercase() }
    fun day(s: String, c: Context): String { val f = s.substring(2).replace("time", if (DateFormat.is24HourFormat(c)) "HH:mm" else "h:mm a"); return SimpleDateFormat(f, Locale.ENGLISH).format(Date()) }
    fun picture(s: String, col: Int, side: Float): Bitmap { val n = side.coerceIn(8f, 4096f).toInt(); return Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).also { draw(Canvas(it), s, col, RectF(0f, 0f, n.toFloat(), n.toFloat())) } }
    fun button(c: Context, s: String, f: () -> Unit): View = FrameLayout(c).apply { val z = Ui.dp(c, 54); background = Ui.roundBg(c, Dark.BOX, 16, 0); isFocusable = true; contentDescription = if (s.startsWith("d:")) "Date ${day(s, c)}" else label(s); Ui.pressable(this); setOnClickListener { f() }
        if (s.startsWith("d:")) { layoutParams = LinearLayout.LayoutParams(-2, z).apply { marginEnd = Ui.dp(c, 8) }; val q = Ui.dp(c, 14); setPadding(q, 0, q, 0); addView(Ui.label(c, day(s, c), 13.5f, Color.WHITE, true), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)) }
        else { layoutParams = LinearLayout.LayoutParams(z, z).apply { marginEnd = Ui.dp(c, 8) }; addView(object : View(c) { override fun onDraw(k: Canvas) = draw(k, s, 0xFFFFD60A.toInt(), RectF(0f, 0f, width.toFloat(), height.toFloat())) }, FrameLayout.LayoutParams(Ui.dp(c, 36), Ui.dp(c, 36), Gravity.CENTER)) } }

    /** everything is measured on a square of 100 by 100 */
    fun draw(c: Canvas, s: String, col: Int, box: RectF) { val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND; strokeWidth = 8f }
        c.save(); c.translate(box.left, box.top); c.scale(box.width() / 100f, box.height() / 100f)
        if (s.startsWith("e:")) { val t = s.substring(2); p.color = Color.BLACK; p.textAlign = Paint.Align.CENTER; p.textSize = 78f; val m = p.fontMetrics; c.drawText(t, 50f, 50f - (m.ascent + m.descent) / 2, p); c.restore(); return }
        fun fill(q: Path) { p.style = Paint.Style.FILL; c.drawPath(q, p) }
        fun line(q: Path, w: Float = 8f) { p.style = Paint.Style.STROKE; p.strokeWidth = w; c.drawPath(q, p) }
        fun ring(r: RectF, w: Float) { p.style = Paint.Style.STROKE; p.strokeWidth = w; c.drawOval(r, p) }
        fun poly(vararg v: Float) = Path().apply { moveTo(v[0], v[1]); for (i in 2 until v.size step 2) lineTo(v[i], v[i + 1]); close() }
        fun open(vararg v: Float) = Path().apply { moveTo(v[0], v[1]); for (i in 2 until v.size step 2) lineTo(v[i], v[i + 1]) }
        fun spikes(n: Int, out: Float, inn: Float) = Path().apply { for (i in 0 until n * 2) { val r = if (i % 2 == 0) out else inn; val a = PI * i / n - PI / 2; val x = 50 + (r * cos(a)).toFloat(); val y = 50 + (r * sin(a)).toFloat(); if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() }
        fun turned(deg: Float, f: () -> Unit) { c.save(); c.rotate(deg, 50f, 50f); f(); c.restore() }
        fun arrow() { line(open(10f, 50f, 84f, 50f), 11f); line(open(58f, 22f, 87f, 50f, 58f, 78f), 11f) }
        when (s) {
            "heart" -> fill(Path().apply { moveTo(50f, 90f); cubicTo(12f, 62f, 4f, 46f, 6f, 32f); cubicTo(9f, 8f, 40f, 4f, 50f, 28f); cubicTo(60f, 4f, 91f, 8f, 94f, 32f); cubicTo(96f, 46f, 88f, 62f, 50f, 90f); close() })
            "star" -> fill(spikes(5, 48f, 21f)); "burst" -> fill(spikes(12, 48f, 36f)); "sparks" -> { for ((x, y, r) in listOf(Triple(40f, 56f, 36f), Triple(80f, 22f, 17f), Triple(80f, 82f, 13f))) fill(Path().apply { moveTo(x, y - r); quadTo(x + r * 0.14f, y - r * 0.14f, x + r, y); quadTo(x + r * 0.14f, y + r * 0.14f, x, y + r); quadTo(x - r * 0.14f, y + r * 0.14f, x - r, y); quadTo(x - r * 0.14f, y - r * 0.14f, x, y - r); close() }) }
            "disc" -> { p.style = Paint.Style.FILL; c.drawCircle(50f, 50f, 46f, p) }
            "ring" -> ring(RectF(8f, 8f, 92f, 92f), 8f)
            "square" -> { p.style = Paint.Style.FILL; c.drawRect(8f, 8f, 92f, 92f, p) }
            "round" -> { p.style = Paint.Style.FILL; c.drawRoundRect(5f, 26f, 95f, 74f, 24f, 24f, p) }
            "frame" -> { p.style = Paint.Style.STROKE; c.drawRoundRect(8f, 8f, 92f, 92f, 10f, 10f, p) }
            "triangle" -> fill(poly(50f, 8f, 95f, 88f, 5f, 88f)); "diamond" -> fill(poly(50f, 4f, 90f, 50f, 50f, 96f, 10f, 50f))
            "hexagon" -> fill(poly(27f, 9f, 73f, 9f, 97f, 50f, 73f, 91f, 27f, 91f, 3f, 50f))
            "drop" -> fill(Path().apply { moveTo(50f, 4f); cubicTo(62f, 28f, 82f, 44f, 82f, 64f); cubicTo(82f, 84f, 67f, 96f, 50f, 96f); cubicTo(33f, 96f, 18f, 84f, 18f, 64f); cubicTo(18f, 44f, 38f, 28f, 50f, 4f); close() })
            "moon" -> fill(Path().apply { addCircle(46f, 50f, 44f, Path.Direction.CW); op(Path().apply { addCircle(66f, 40f, 38f, Path.Direction.CW) }, Path.Op.DIFFERENCE) })
            "bolt" -> fill(poly(60f, 2f, 16f, 56f, 46f, 56f, 36f, 98f, 84f, 38f, 53f, 38f))
            "ribbon" -> { fill(poly(4f, 34f, 20f, 34f, 20f, 76f, 4f, 76f, 13f, 55f)); fill(poly(96f, 34f, 80f, 34f, 80f, 76f, 96f, 76f, 87f, 55f)); p.style = Paint.Style.FILL; c.drawRoundRect(14f, 26f, 86f, 68f, 5f, 5f, p) }
            "cloud" -> fill(Path().apply { for ((x, y, r) in listOf(Triple(28f, 60f, 20f), Triple(50f, 44f, 26f), Triple(73f, 58f, 21f))) op(Path().apply { addCircle(x, y, r, Path.Direction.CW) }, Path.Op.UNION); op(Path().apply { addRoundRect(12f, 56f, 90f, 80f, 12f, 12f, Path.Direction.CW) }, Path.Op.UNION) })
            "right" -> arrow(); "left" -> turned(180f) { arrow() }; "up" -> turned(270f) { arrow() }; "down" -> turned(90f) { arrow() }
            "both" -> { line(open(14f, 50f, 86f, 50f), 10f); line(open(34f, 26f, 11f, 50f, 34f, 74f), 10f); line(open(66f, 26f, 89f, 50f, 66f, 74f), 10f) }
            "bend" -> { line(Path().apply { moveTo(12f, 86f); cubicTo(12f, 40f, 40f, 28f, 84f, 30f) }, 10f); line(open(62f, 8f, 88f, 30f, 64f, 54f), 10f) }
            "loop" -> { line(Path().apply { moveTo(6f, 70f); cubicTo(40f, 96f, 74f, 62f, 56f, 38f); cubicTo(42f, 20f, 22f, 40f, 40f, 56f); cubicTo(54f, 68f, 74f, 60f, 90f, 42f) }, 8f); line(open(68f, 36f, 92f, 38f, 92f, 64f), 8f) }
            "pointer" -> fill(poly(8f, 34f, 56f, 34f, 56f, 12f, 96f, 50f, 56f, 88f, 56f, 66f, 8f, 66f))
            "say" -> fill(Path().apply { addRoundRect(4f, 10f, 96f, 72f, 20f, 20f, Path.Direction.CW); op(poly(22f, 62f, 52f, 68f, 20f, 94f), Path.Op.UNION) })
            "think" -> { p.style = Paint.Style.FILL; c.drawOval(4f, 8f, 96f, 66f, p); c.drawCircle(30f, 76f, 8f, p); c.drawCircle(18f, 91f, 5f, p) }
            "shout" -> { c.save(); c.scale(1f, 0.82f, 50f, 40f); fill(spikes(11, 49f, 33f)); c.restore(); fill(poly(26f, 62f, 46f, 72f, 18f, 97f)) }
            "note" -> fill(poly(8f, 8f, 92f, 8f, 92f, 66f, 66f, 92f, 8f, 92f)).also { p.color = Look.alpha(0, 0x40); fill(poly(92f, 66f, 66f, 66f, 66f, 92f)) }
            "banner" -> fill(poly(2f, 30f, 98f, 30f, 88f, 50f, 98f, 70f, 2f, 70f, 12f, 50f))
            "tick" -> line(open(10f, 54f, 38f, 82f, 90f, 20f), 13f); "cross" -> { line(open(16f, 16f, 84f, 84f), 13f); line(open(84f, 16f, 16f, 84f), 13f) }
            "question", "exclaim" -> { p.style = Paint.Style.FILL; p.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); p.textSize = 104f; p.textAlign = Paint.Align.CENTER; c.drawText(if (s == "question") "?" else "!", 50f, 88f, p) }
            "circled" -> line(Path().apply { moveTo(66f, 14f); cubicTo(20f, 2f, 0f, 34f, 8f, 58f); cubicTo(18f, 94f, 84f, 98f, 92f, 56f); cubicTo(98f, 20f, 60f, 4f, 30f, 16f) }, 6f)
            "underline" -> line(Path().apply { moveTo(4f, 44f); quadTo(50f, 34f, 96f, 42f); quadTo(50f, 46f, 22f, 60f); quadTo(52f, 54f, 80f, 58f) }, 6f)
            "wave" -> line(Path().apply { moveTo(4f, 50f); for (i in 0..3) { val x = 4f + i * 23f; cubicTo(x + 6f, 30f, x + 10f, 30f, x + 11.5f, 50f); cubicTo(x + 13f, 70f, x + 17f, 70f, x + 23f, 50f) } }, 7f)
            "focus" -> { for (k in 0..3) turned(k * 90f) { line(open(8f, 32f, 8f, 8f, 32f, 8f), 8f) } }
            else -> line(open(6f, 50f, 94f, 50f), 9f)
        }; c.restore() }
}
