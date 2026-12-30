package com.shad.photosearch

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import androidx.annotation.RequiresApi
import com.shad.syed.core.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** The picture on the page: pinch and move, hold to see the original, the frame for the cut, and the finger that draws. */
@RequiresApi(33) @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class Stage(c: Context, var room: Darkroom, private val a: PhotoEditor) : View(c) {
    /** the finger paints over what shall go */
    var healing = false; private var wipe: ArrayList<PointF>? = null; private val rub = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = 0x8CFF3B30.toInt() }
    var cropping = false; set(v) { if (v || v != field) { zoom = 1f; mx = 0f; my = 0f }; field = v; invalidate() }
    var drawing = -1; var ratio = 0f; private val d = resources.displayMetrics.density; private var plain = false; private var zoom = 1f; private var mx = 0f; private var my = 0f; private val p = Paint(Paint.ANTI_ALIAS_FLAG); private var now: Ink? = null
    private val pinch = ScaleGestureDetector(c, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { override fun onScale(g: ScaleGestureDetector): Boolean { if (cropping) return true; a.art?.let { it.size = (it.size * g.scaleFactor).coerceIn(0.03f, 1.6f); invalidate(); return true }; val z = (zoom * g.scaleFactor).coerceIn(1f, 8f); val k = z / zoom; mx = (mx - (g.focusX - width / 2f)) * k + (g.focusX - width / 2f); my = (my - (g.focusY - height / 2f)) * k + (g.focusY - height / 2f); zoom = z; if (z == 1f) { mx = 0f; my = 0f }; invalidate(); return true } })
    /** the part that shows: all of it while cutting, else only the cut */
    private fun place(): Triple<Float, Float, Float> { val (w, h) = room.turned(a.e); val r = if (cropping) RectF(0f, 0f, 1f, 1f) else a.e.cut; val m = 22 * d; val s = min((width - 2 * m) / (w * r.width()), (height - 2 * m) / (h * r.height())) * zoom; return Triple(s, width / 2f + mx - w * r.centerX() * s, height / 2f + my - h * r.centerY() * s) }
    override fun onDraw(cv: Canvas) { val (s, x, y) = place(); val (w, h) = room.turned(a.e); val r = a.e.cut; cv.save(); cv.translate(x, y); cv.scale(s, s); if (!cropping) cv.clipRect(w * r.left, h * r.top, w * r.right, h * r.bottom); room.draw(cv, a.e, plain); wipe?.let { l -> rub.strokeWidth = a.healSize * 2 / zoom * w; val q = Path(); l.forEachIndexed { i, o -> if (i == 0) { q.moveTo(o.x * w, o.y * h); q.lineTo(o.x * w + 0.1f, o.y * h) } else q.lineTo(o.x * w, o.y * h) }; cv.drawPath(q, rub) }; cv.restore()
        if (cropping) { val q = RectF(x + w * s * r.left, y + h * s * r.top, x + w * s * r.right, y + h * s * r.bottom); p.style = Paint.Style.FILL; p.color = 0xA6000000.toInt(); cv.save(); cv.clipOutRect(q); cv.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p); cv.restore(); p.style = Paint.Style.STROKE; p.color = 0x88FFFFFF.toInt(); p.strokeWidth = d
            for (k in 1..2) { cv.drawLine(q.left + q.width() * k / 3, q.top, q.left + q.width() * k / 3, q.bottom, p); cv.drawLine(q.left, q.top + q.height() * k / 3, q.right, q.top + q.height() * k / 3, p) }; p.color = Color.WHITE; p.strokeWidth = 1.5f * d; cv.drawRect(q, p); p.strokeWidth = 4 * d; p.strokeCap = Paint.Cap.ROUND; val g = 20 * d
            for ((cx, sx) in listOf(q.left to 1, q.right to -1)) for ((cy, sy) in listOf(q.top to 1, q.bottom to -1)) { cv.drawLine(cx, cy, cx + g * sx, cy, p); cv.drawLine(cx, cy, cx, cy + g * sy, p) } } }
    private var grab = 0; private var lx = 0f; private var ly = 0f; private var many = false; private val hold = Runnable { plain = true; invalidate() }; private var moveText: Ink? = null
    override fun onTouchEvent(e: MotionEvent): Boolean { pinch.onTouchEvent(e); val (s, x, y) = place(); val (w, h) = room.turned(a.e); val u = (e.x - x) / (w * s); val v = (e.y - y) / (h * s); val r = a.e.cut
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { many = false; lx = e.x; ly = e.y; if (cropping) { a.mark(); val t = 34 * d; fun near(p: Float, q: Float) = abs(p - q) < t
                    val L = x + w * s * r.left; val R = x + w * s * r.right; val T = y + h * s * r.top; val B = y + h * s * r.bottom; grab = (if (near(e.x, L)) 1 else if (near(e.x, R)) 2 else 0) or (if (near(e.y, T)) 4 else if (near(e.y, B)) 8 else 0); if (grab == 0 && e.x in L..R && e.y in T..B) grab = 16 }
                else if (healing) { if (!a.busy) wipe = arrayListOf(PointF(u, v)) }
                else if (a.arts) { a.mark(); val k = a.e.marks.lastOrNull { it.kind == Ink.ART && abs(it.x - u) < max(0.05f, it.size * 0.55f) && abs(it.y - v) * h < max(0.05f, it.size * 0.55f) * w }; a.touched(k); moveText = k }
                else if (drawing >= 0) { if (drawing == Ink.TEXT) { moveText = a.e.marks.lastOrNull { it.kind == Ink.TEXT && abs(it.y * h - v * h - it.size * w * 0.35f) < it.size * w * 1.1f && abs(it.x - u) < max(0.12f, it.size * it.text.length * 0.32f) }; if (moveText == null) a.askText(u, v) else a.mark() } else { a.mark(); now = Ink(drawing, a.inkCol, a.inkSize / zoom * if (drawing == Ink.BLUR) 3.2f else if (drawing == Ink.MARKER) 2.4f else 1f).apply { pts += PointF(u, v) }; a.e.marks += now!! } }
                else postDelayed(hold, 260) }
            MotionEvent.ACTION_POINTER_DOWN -> { many = true; removeCallbacks(hold); plain = false; now?.let { a.e.marks -= it }; now = null; wipe = null; grab = 0 }
            MotionEvent.ACTION_POINTER_UP -> { val k = if (e.actionIndex == 0) 1 else 0; lx = e.getX(k); ly = e.getY(k); return true }
            MotionEvent.ACTION_MOVE -> { val dx = e.x - lx; val dy = e.y - ly; if (many && a.art != null) { } else if (many) { if (!cropping && zoom > 1f && !pinch.isInProgress) { mx += dx; my += dy } } else if (cropping) cut(dx / (w * s), dy / (h * s), w / h) else if (moveText != null) { moveText!!.x += dx / (w * s); moveText!!.y += dy / (h * s) } else if (wipe != null) { val z = wipe!!.last(); if (abs(z.x - u) * w + abs(z.y - v) * h > a.healSize / zoom * w * 0.25f) wipe!! += PointF(u, v) } else if (now != null) now!!.pts += PointF(u, v) else if (healing) { } else if (drawing < 0) { if (abs(dx) + abs(dy) > 8 * d) removeCallbacks(hold); if (zoom > 1f && !plain) { mx += dx; my += dy } }; lx = e.x; ly = e.y }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { removeCallbacks(hold); plain = false; wipe?.let { l -> if (e.actionMasked == MotionEvent.ACTION_UP) { val m = room.matrix(a.e); val i = Matrix(); m.invert(i); val pw = room.pic.width.toFloat(); val f = FloatArray(2); val one = FloatArray(9).also { q -> i.getValues(q) }; val k = kotlin.math.hypot(one[Matrix.MSCALE_X], one[Matrix.MSKEW_Y]); a.heal(l.map { q -> f[0] = q.x * w; f[1] = q.y * h; i.mapPoints(f); PointF(f[0] / pw, f[1] / pw) }, a.healSize / zoom * w * k / pw) } }; wipe = null
                if (now != null || moveText != null || a.arts || cropping && grab != 0) a.kept(); now = null; moveText = null; grab = 0 } }
        invalidate(); return true }
    private fun cut(dx: Float, dy: Float, shape: Float) { val r = a.e.cut; if (grab == 0) return; val m = 0.06f; if (grab == 16) { val x = dx.coerceIn(-r.left, 1 - r.right); val y = dy.coerceIn(-r.top, 1 - r.bottom); r.offset(x, y); return }
        if (grab and 1 != 0) r.left = (r.left + dx).coerceIn(0f, r.right - m); if (grab and 2 != 0) r.right = (r.right + dx).coerceIn(r.left + m, 1f); if (grab and 4 != 0) r.top = (r.top + dy).coerceIn(0f, r.bottom - m); if (grab and 8 != 0) r.bottom = (r.bottom + dy).coerceIn(r.top + m, 1f)
        if (ratio > 0f) { val k = ratio / shape; if (grab and 3 != 0) { var hh = r.width() / k; val up = grab and 4 != 0; val most = if (up) r.bottom else 1 - r.top; if (hh > most) { hh = most; val ww = hh * k; if (grab and 1 != 0) r.left = r.right - ww else r.right = r.left + ww }; if (up) r.top = r.bottom - hh else r.bottom = r.top + hh } else { var ww = r.height() * k; val most = 1 - r.left; if (ww > most) { ww = most; val hh = ww / k; if (grab and 4 != 0) r.top = r.bottom - hh else r.bottom = r.top + hh }; r.right = r.left + ww } } }
    /** the largest cut of this shape in the middle; 0 = free */
    fun shape(k: Float) { ratio = k; if (k <= 0f) return; val (w, h) = room.turned(a.e); val q = k / (w / h); val r = a.e.cut; if (q >= 1) r.set(0f, 0.5f - 0.5f / q, 1f, 0.5f + 0.5f / q) else r.set(0.5f - q / 2, 0f, 0.5f + q / 2, 1f); invalidate() }
}
