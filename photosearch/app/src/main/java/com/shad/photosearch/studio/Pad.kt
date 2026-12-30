package com.shad.photosearch

import android.annotation.SuppressLint
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import org.json.JSONArray
import kotlin.math.max

/** Drawing with a finger over the film. When it is done the lines become one thing on the film, which can be moved, made bigger and given its own time like words. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class Pad(a: StudioActivity) : View(a) { private class Line(val col: Int, val wide: Float, val pts: ArrayList<PointF>)
    var col = 0xFFFFD60A.toInt(); var wide = 0.014f; var marker = false; private val all = ArrayList<Line>(); private var now: Line? = null
    init { contentDescription = "Draw here with a finger" }
    fun clear() { all.clear(); now = null; invalidate() }
    fun back() { if (all.isNotEmpty()) all.removeAt(all.size - 1); invalidate() }
    override fun onTouchEvent(e: MotionEvent): Boolean { when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { parent.requestDisallowInterceptTouchEvent(true); now = Line(if (marker) (col and 0xFFFFFF) or 0x70000000 else col, if (marker) wide * 2.4f else wide, arrayListOf(PointF(e.x / width, e.y / width))).also { all += it } }
            MotionEvent.ACTION_MOVE -> now?.let { for (i in 0 until e.historySize) it.pts += PointF(e.getHistoricalX(i) / width, e.getHistoricalY(i) / width); it.pts += PointF(e.x / width, e.y / width) }; MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> now = null }; invalidate(); return true }
    override fun onDraw(c: Canvas) { for (l in all) line(c, l.col, l.wide * width, l.pts.size) { i, p -> p.set(l.pts[i].x * width, l.pts[i].y * width) } }
    /** null when nothing was drawn; all measures become parts of the drawing's own width */
    fun words(): Words? { if (all.isEmpty() || width == 0) return null; val b = RectF(9f, 9f, -9f, -9f); for (l in all) for (q in l.pts) { b.left = minOf(b.left, q.x - l.wide); b.top = minOf(b.top, q.y - l.wide); b.right = maxOf(b.right, q.x + l.wide); b.bottom = maxOf(b.bottom, q.y + l.wide) }; val w = max(0.01f, b.width()); fun r(v: Float) = Math.round(v * 10000) / 10000.0
        val o = JSONArray().put(r(b.height() / w)); for (l in all) { val x = JSONArray().put(l.col).put(r(l.wide / w)); var last: PointF? = null; for ((i, q) in l.pts.withIndex()) { val z = last; if (z != null && i < l.pts.size - 1 && kotlin.math.hypot(q.x - z.x, q.y - z.y) < 0.003f) continue; last = q; x.put(r((q.x - b.left) / w)).put(r((q.y - b.top) / w)) }; o.put(x) }
        return Words("Drawing", 0, 0).also { it.art = ART; it.ink = o.toString(); it.size = w; it.x = b.centerX().coerceIn(0f, 1f); it.y = (b.centerY() * width / max(1, height)).coerceIn(0f, 1f) } }
    companion object { const val ART = "pad"
        private fun line(c: Canvas, col: Int, wide: Float, n: Int, at: (Int, PointF) -> Unit) { if (n == 0) return; val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; style = Paint.Style.STROKE; strokeWidth = wide; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }; val q = PointF(); val r = PointF(); at(0, q); val k = Path(); k.moveTo(q.x, q.y); for (i in 1 until n) { at(i, r); k.quadTo(q.x, q.y, (q.x + r.x) / 2, (q.y + r.y) / 2); q.set(r) }; k.lineTo(q.x + 0.1f, q.y); c.drawPath(k, p) }
        fun picture(ink: String, side: Float): Bitmap { val w = side.coerceIn(2f, 4096f); try { val o = JSONArray(ink); val h = (w * o.getDouble(0)).toFloat().coerceIn(2f, 6000f); val b = Bitmap.createBitmap(w.toInt() + 1, h.toInt() + 1, Bitmap.Config.ARGB_8888); val c = Canvas(b); for (i in 1 until o.length()) { val x = o.getJSONArray(i); line(c, x.getInt(0), (x.getDouble(1) * w).toFloat(), (x.length() - 2) / 2) { k, p -> p.set((x.getDouble(2 + k * 2) * w).toFloat(), (x.getDouble(3 + k * 2) * w).toFloat()) } }; return b } catch (_: Exception) { return Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888) } }
    }
}
