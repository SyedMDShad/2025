package bd.shad.build

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Draws a plan on a plain Android canvas. Used by the editor and by the PDF report. */
object PlanDraw {
    class View(val scale: Float, val ox: Double, val oy: Double) {
        fun sx(ft: Double) = ((ft - ox) * scale).toFloat()
        fun sy(ft: Double) = ((ft - oy) * scale).toFloat()
    }

    private fun paint(color: Int, style: Paint.Style = Paint.Style.FILL, width: Float = 0f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; this.style = style; strokeWidth = width
    }

    /** Fits the given items into a w x h area, with [margin] feet of space around. */
    fun fit(items: List<PlanItem>, w: Float, h: Float, margin: Double = 2.0): View {
        if (items.isEmpty()) return View(min(w, h) / 24f, -2.0, -2.0)
        val x0 = items.minOf { it.x } - margin; val y0 = items.minOf { it.y } - margin
        val x1 = items.maxOf { it.x + it.w } + margin; val y1 = items.maxOf { it.y + it.h } + margin
        val s = min(w / (x1 - x0), h / (y1 - y0)).toFloat().coerceIn(2f, 400f)
        val ox = x0 - (w / s - (x1 - x0)) / 2; val oy = y0 - (h / s - (y1 - y0)) / 2
        return View(s, ox, oy)
    }

    /** Draw order: rooms (big first), then doors and windows, then furniture. */
    fun ordered(items: List<PlanItem>): List<PlanItem> =
        items.filter { it.kind == Kind.ROOM }.sortedByDescending { it.area } +
            items.filter { it.kind == Kind.DOOR || it.kind == Kind.WINDOW } +
            items.filter { it.kind.furniture }

    /** The item under a point (in feet), top-most first. */
    fun hit(items: List<PlanItem>, fx: Double, fy: Double, pad: Double): PlanItem? =
        ordered(items).asReversed().firstOrNull { it.contains(fx, fy, if (it.kind == Kind.ROOM) 0.0 else pad) }

    fun draw(c: Canvas, items: List<PlanItem>, v: View, w: Float, h: Float, dark: Boolean, selectedId: String? = null, grid: Boolean = true, dp: Float = 1f) {
        val ink = if (dark) 0xFFE6EDF4.toInt() else 0xFF1B2733.toInt()
        val soft = if (dark) 0xFF8FA3B8.toInt() else 0xFF5B6B7C.toInt()
        val roomFill = if (dark) 0x223F5E7E else 0x335B7A99
        val furnFill = if (dark) 0x33FFB27A else 0x40FFB27A
        val orange = 0xFFFF6B1A.toInt()
        val steel = 0xFF5B7A99.toInt()
        if (grid) {
            val minor = paint(if (dark) 0x14FFFFFF else 0x14000000, Paint.Style.STROKE, 1f)
            val major = paint(if (dark) 0x26FFFFFF else 0x22000000, Paint.Style.STROKE, 1f)
            val step = if (v.scale < 6f) 5 else 1
            var fx = floor(v.ox).toInt()
            val endX = v.ox + w / v.scale
            while (fx <= endX) { if (fx % step == 0) c.drawLine(v.sx(fx.toDouble()), 0f, v.sx(fx.toDouble()), h, if (fx % 5 == 0) major else minor); fx++ }
            var fy = floor(v.oy).toInt()
            val endY = v.oy + h / v.scale
            while (fy <= endY) { if (fy % step == 0) c.drawLine(0f, v.sy(fy.toDouble()), w, v.sy(fy.toDouble()), if (fy % 5 == 0) major else minor); fy++ }
        }
        val wall = max(3f * dp, v.scale * 0.42f).coerceAtMost(12f * dp)
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.CENTER }
        val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = soft; textAlign = Paint.Align.CENTER }
        for (it in ordered(items)) {
            val r = RectF(v.sx(it.x), v.sy(it.y), v.sx(it.x + it.w), v.sy(it.y + it.h))
            when {
                it.kind == Kind.ROOM -> {
                    c.drawRect(r, paint(roomFill))
                    c.drawRect(r, paint(ink, Paint.Style.STROKE, wall))
                    val ts = (min(r.width(), r.height()) / 6f).coerceIn(9f * dp, 15f * dp)
                    label.textSize = ts; sub.textSize = ts * 0.78f
                    if (r.width() > ts * 2.5f && r.height() > ts * 2.2f) {
                        c.drawText(it.label.ifBlank { "Room" }, r.centerX(), r.centerY() - ts * 0.1f, label)
                        c.drawText("${Fmt.feet(it.w)} x ${Fmt.feet(it.h)} · ${Fmt.num(it.area, 0)} sqft", r.centerX(), r.centerY() + ts * 1.05f, sub)
                    }
                }
                it.kind == Kind.DOOR -> {
                    c.drawRect(r, paint(if (dark) 0xFF0D131A.toInt() else 0xFFFFFFFF.toInt()))
                    c.drawRect(r, paint(orange, Paint.Style.STROKE, 2f * dp))
                    // door swing arc on the long side
                    val horiz = r.width() >= r.height()
                    val len = if (horiz) r.width() else r.height()
                    val arc = paint(orange, Paint.Style.STROKE, 1.5f * dp).apply { pathEffect = DashPathEffect(floatArrayOf(5f * dp, 4f * dp), 0f) }
                    if (horiz) c.drawArc(RectF(r.left - len, r.bottom - len, r.left + len, r.bottom + len), 270f, 90f, false, arc)
                    else c.drawArc(RectF(r.right - len, r.top - len, r.right + len, r.top + len), 0f, 90f, false, arc)
                }
                it.kind == Kind.WINDOW -> {
                    c.drawRect(r, paint(if (dark) 0xFF0D131A.toInt() else 0xFFFFFFFF.toInt()))
                    c.drawRect(r, paint(steel, Paint.Style.STROKE, 2f * dp))
                    val horiz = r.width() >= r.height()
                    if (horiz) c.drawLine(r.left, r.centerY(), r.right, r.centerY(), paint(steel, Paint.Style.STROKE, 1.5f))
                    else c.drawLine(r.centerX(), r.top, r.centerX(), r.bottom, paint(steel, Paint.Style.STROKE, 1.5f))
                }
                else -> {
                    val rad = min(r.width(), r.height()) * 0.15f
                    c.drawRoundRect(r, rad, rad, paint(furnFill))
                    c.drawRoundRect(r, rad, rad, paint(0xFFD9480F.toInt(), Paint.Style.STROKE, 1.5f * dp))
                    val ts = (min(r.width() / 5f, r.height() / 2.2f)).coerceIn(7f * dp, 12f * dp)
                    label.textSize = ts
                    if (r.width() > ts * 2f && r.height() > ts * 1.2f) {
                        val t = it.label.ifBlank { it.kind.label }
                        val fitT = if (label.measureText(t) > r.width() - 4) t.take(max(2, (t.length * (r.width() - 4) / label.measureText(t)).toInt())) else t
                        c.drawText(fitT, r.centerX(), r.centerY() + ts * 0.35f, label)
                    }
                }
            }
            if (it.id == selectedId) {
                val sel = paint(orange, Paint.Style.STROKE, 2f * dp).apply { pathEffect = DashPathEffect(floatArrayOf(8f * dp, 5f * dp), 0f) }
                val pad = 4f * dp
                c.drawRect(RectF(r.left - pad, r.top - pad, r.right + pad, r.bottom + pad), sel)
                c.drawCircle(r.right + pad, r.bottom + pad, 7f * dp, paint(orange))
            }
        }
    }
}
