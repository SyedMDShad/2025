package com.shad.photosearch

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** All pages small, to turn, move and take out. */
class SignPage(private val a: FileActivity, private val f: File, private val pw: String?, private val r: PageRenderer, private var at: Int, private val count: Int) : Screen {
    override val title = "Sign"; private val file = File(a.filesDir, "signature.png"); private var sign: Bitmap? = null; private var pic: Bitmap? = null; private val foot = hbox(a); private val paper = Paper(); override val view: View = vbox(a).apply { addView(paper, LinearLayout.LayoutParams(-1, 0, 1f)); addView(foot) }
    private inner class Paper : View(a) { val box = RectF(); val s = RectF(0.55f, 0.75f, 0.9f, 0.85f); private var lx = 0f; private var ly = 0f; private var size = false; private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        fun fit() { val g = sign ?: return; val b = pic ?: return; val w = 0.35f; val h = w * b.width / b.height * g.height / g.width; s.set(0.55f, 0.78f - h, 0.55f + w, 0.78f); invalidate() }
        override fun onDraw(c: Canvas) { val b = pic ?: return; val m = Ui.dp(a, 12).toFloat(); val k = min((width - 2 * m) / b.width, (height - 2 * m) / b.height); box.set((width - b.width * k) / 2, (height - b.height * k) / 2, (width + b.width * k) / 2, (height + b.height * k) / 2); p.style = Paint.Style.FILL; c.drawBitmap(b, null, box, p); val g = sign ?: return; val q = on(); c.drawBitmap(g, null, q, p); p.style = Paint.Style.STROKE; p.strokeWidth = Ui.dp(a, 1) + 1f; p.color = Ui.accent; c.drawRect(q, p); p.style = Paint.Style.FILL; c.drawCircle(q.right, q.bottom, Ui.dp(a, 9).toFloat(), p); p.color = Color.BLACK }
        private fun on() = RectF(box.left + s.left * box.width(), box.top + s.top * box.height(), box.left + s.right * box.width(), box.top + s.bottom * box.height())
        override fun onTouchEvent(e: MotionEvent): Boolean { if (sign == null || box.isEmpty) return true; val q = on(); when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { lx = e.x; ly = e.y; val t = Ui.dp(a, 30); size = abs(e.x - q.right) < t && abs(e.y - q.bottom) < t }
            MotionEvent.ACTION_MOVE -> { val dx = (e.x - lx) / box.width(); val dy = (e.y - ly) / box.height(); if (size) { val r = s.height() / s.width(); val w = (s.width() + dx).coerceIn(0.06f, min(1f - s.left, (1f - s.top) / r)); s.right = s.left + w; s.bottom = s.top + w * r } else s.offset(dx.coerceIn(-s.left, 1 - s.right), dy.coerceIn(-s.top, 1 - s.bottom)); lx = e.x; ly = e.y; invalidate() } }; return true } }
    private fun load() { val i = at; bg { val b = r.render(i, 1400); ui { if (i == at) { pic = b; paper.invalidate() } } }; foot.removeAllViews(); val q = Ui.dp(a, 14); foot.setPadding(q, Ui.dp(a, 6), q, a.bottomInset + Ui.dp(a, 10)); fun c(s: String, on: Boolean = false, f: () -> Unit) = foot.addView(Ui.chip(a, s, on) { f() })
        if (at > 0) c("‹") { at--; load() }; foot.addView(Ui.label(a, "Page ${at + 1} of $count", 13.5f, Ui.text).apply { setPadding(0, 0, Ui.dp(a, 8), 0) }); if (at < count - 1) c("›") { at++; load() }; foot.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f)); c(if (sign == null) "Draw a signature" else "Draw a new one", sign == null) { pad() } }
    override fun start() { if (sign == null && file.isFile) { sign = android.graphics.BitmapFactory.decodeFile(file.path); } ; load(); if (sign == null) pad() else paper.post { paper.fit() } }
    private fun pad() { val s = Sheet(a, "Draw your signature"); val lines = ArrayList<ArrayList<PointF>>(); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; strokeWidth = Ui.dp(a, 3).toFloat(); color = 0xFF16244F.toInt() }
        fun path() = Path().apply { for (l in lines) { moveTo(l[0].x, l[0].y); for (i in 1 until l.size) quadTo(l[i - 1].x, l[i - 1].y, (l[i - 1].x + l[i].x) / 2, (l[i - 1].y + l[i].y) / 2); lineTo(l.last().x + 0.1f, l.last().y) } }
        val v = object : View(a) { override fun onDraw(c: Canvas) = c.drawPath(path(), p); override fun onTouchEvent(e: MotionEvent): Boolean { parent.requestDisallowInterceptTouchEvent(true); if (e.actionMasked == MotionEvent.ACTION_DOWN) lines += arrayListOf(PointF(e.x, e.y)) else if (e.actionMasked == MotionEvent.ACTION_MOVE) { for (i in 0 until e.historySize) lines.last() += PointF(e.getHistoricalX(i), e.getHistoricalY(i)); lines.last() += PointF(e.x, e.y) }; invalidate(); return true } }; v.background = Ui.roundBg(a, Color.WHITE, 18); s.box.addView(v, LinearLayout.LayoutParams(-1, Ui.dp(a, 190)).apply { bottomMargin = Ui.dp(a, 8) })
        s.box.addView(Ui.chip(a, "Clear", false) { lines.clear(); v.invalidate() }); s.buttons("Use it") { if (lines.isEmpty()) false else { val b = RectF(); path().computeBounds(b, true); val m = p.strokeWidth * 2; b.inset(-m, -m); val k = 3f; val o = Bitmap.createBitmap(max(1, (b.width() * k).toInt()), max(1, (b.height() * k).toInt()), Bitmap.Config.ARGB_8888); Canvas(o).apply { scale(k, k); translate(-b.left, -b.top); drawPath(path(), p) }; sign = o; bg { FileOutputStream(file).use { o.compress(Bitmap.CompressFormat.PNG, 100, it) } }; load(); paper.fit(); true } }; s.show() }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "check", "Save", Ui.accent) { val g = sign; if (g == null) { pad(); return@NamedBtn }; val q = RectF(paper.s); val i = at; val app = a.applicationContext; busy(a, "Saving", { _ -> Docs.make(app, f.nameWithoutExtension + " signed") { Pdf.stamp(f, pw, i, g, Place(q.left, q.top, q.width(), q.height()), it) } }) { a.toast("Saved as a new PDF"); FileActivity.open(a, it); if (a.page === this) a.pop() } }) }
}
