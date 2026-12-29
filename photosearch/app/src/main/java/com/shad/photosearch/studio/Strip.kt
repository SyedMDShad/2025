package com.shad.photosearch

import android.annotation.SuppressLint
import android.graphics.*
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.*
import com.shad.syed.core.*
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** The film as a strip: pull it to move through time, pinch for more detail, touch a piece to choose it, pull its ends to cut it. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class Strip(private val a: StudioActivity) : View(a) {
    private val d = resources.displayMetrics.density; private var per = 0.056f * d; private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11.5f * d; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }
    private val top get() = 8 * d; private val tall = 56 * d; private val low = 24 * d; private val small = android.util.LruCache<String, Bitmap>(160); private val asked = HashSet<String>(); private val line = Executors.newSingleThreadExecutor()
    private var lx = 0f; private var ly = 0f; private var downX = 0f; private var moved = false; private var grab = 0; private var vel: VelocityTracker? = null; private val fling = android.widget.OverScroller(context)
    private fun x(t: Long) = width / 2f + (t - a.at) * per
    private val pinch = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { override fun onScale(g: ScaleGestureDetector): Boolean { per = (per * g.scaleFactor).coerceIn(0.006f * d, 0.4f * d); invalidate(); return true } })
    fun close() = line.shutdown()
    private fun shot(c: Cut, t: Long): Bitmap? { val k = "${c.uri}#$t"; small.get(k)?.let { return it }; if (asked.size < 40 && asked.add(k)) line.execute { val b = try { val z = (tall * 1.2f).toInt(); if (c.photo) Tools.load(context, Uri.parse(c.uri), z * 2) else { val r = MediaMetadataRetriever(); try { r.setDataSource(context, Uri.parse(c.uri)); r.getScaledFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, z * 2, z * 2) } finally { r.release() } } } catch (_: Throwable) { null }; post { asked -= k; if (b != null) { small.put(k, b); invalidate() } } }; return null }
    override fun onDraw(c: Canvas) { val f = a.f; var s = 0L; val side = tall
        for ((i, k) in f.cuts.withIndex()) { val l = x(s) + d; val r = x(s + k.len) - d; s += k.len; if (r < 0 || l > width) continue; val box = RectF(l, top, max(l + 2, r), top + tall); c.save(); val path = Path().apply { addRoundRect(box, 8 * d, 8 * d, Path.Direction.CW) }; c.clipPath(path); c.drawColor(0xFF2B2E33.toInt())
            // one small picture for each square of the strip
            val stepMs = max(500L, (side / per).toLong()); val gap = if (k.photo) Long.MAX_VALUE else Math.round(stepMs * k.speed / 1000.0).coerceAtLeast(1) * 1000; var q = 0; var px = l; while (px < r && q < 400) { if (px + side > 0 && px < width) { val at = if (k.photo) 0L else ((k.start + ((px - l) / per * k.speed).toLong()) / gap * gap).coerceIn(0, k.dur); val b = shot(k, at); if (b != null) { val z = min(b.width, b.height); c.drawBitmap(b, Rect((b.width - z) / 2, (b.height - z) / 2, (b.width + z) / 2, (b.height + z) / 2), RectF(px, top, px + side, top + side), p) } }; px += side; q++ }
            c.restore(); val on = a.cut == i; if (on) { p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f * d; p.color = Dark.ACC; c.drawRoundRect(box, 8 * d, 8 * d, p); p.style = Paint.Style.FILL; for (h in listOf(box.left, box.right)) { c.drawRoundRect(RectF(h - 6 * d, top + 12 * d, h + 6 * d, top + tall - 12 * d), 6 * d, 6 * d, p) } }
            val t = (if (k.speed != 1f) "${"%.2f".format(java.util.Locale.ENGLISH, k.speed).trimEnd('0').trimEnd('.')}x  " else "") + "%.1f s".format(java.util.Locale.ENGLISH, k.len / 1000f); if (r - l > 60 * d) { tp.color = 0xB3000000.toInt(); c.drawRoundRect(RectF(l + 9 * d, top + 5 * d, l + 17 * d + tp.measureText(t), top + 21 * d), 5 * d, 5 * d, tp); tp.color = Color.WHITE; c.drawText(t, l + 13 * d, top + 17 * d, tp) }
            if (i > 0 && k.enter > 0) { p.style = Paint.Style.FILL; p.color = Dark.ACC; c.drawCircle(l - d, top + tall / 2, 7 * d, p) } }
        val y = top + tall + 7 * d; f.words.forEachIndexed { i, w -> val row = i % 2; val box = RectF(x(w.from), y + row * (low + 3 * d), x(w.to), y + row * (low + 3 * d) + low); if (box.right > 0 && box.left < width) { p.style = Paint.Style.FILL; p.color = if (a.word == i) Dark.ACC else 0xFF5A49A8.toInt(); c.drawRoundRect(box, 6 * d, 6 * d, p); c.save(); c.clipRect(box); tp.color = if (a.word == i) Dark.INK else Color.WHITE; c.drawText(w.text.replace('\n', ' '), max(box.left, 0f) + 10 * d, box.centerY() + 4 * d, tp); c.restore(); if (a.word == i) { p.color = Color.WHITE; for (h in listOf(box.left, box.right)) c.drawRoundRect(RectF(h - 5 * d, box.top + 3 * d, h + 5 * d, box.bottom - 3 * d), 5 * d, 5 * d, p) } } }
        f.tune?.let { m -> val yy = y + 2 * (low + 3 * d); val box = RectF(x(0), yy, x(f.len), yy + low); p.style = Paint.Style.FILL; p.color = 0xFF1F6F5C.toInt(); c.drawRoundRect(box, 6 * d, 6 * d, p); c.save(); c.clipRect(box); tp.color = Color.WHITE; c.drawText("♪ " + m.name, max(box.left, 0f) + 10 * d, box.centerY() + 4 * d, tp); c.restore() }
        p.style = Paint.Style.FILL; p.color = Color.WHITE; c.drawRoundRect(RectF(width / 2f - d, 0f, width / 2f + d, height.toFloat()), d, d, p) }
    /** 1 start of the piece, 2 its end, 3 and 4 the same for words, 5 moves the words */
    private fun handle(e: MotionEvent): Int { val near = 16 * d; val f = a.f; if (a.cut in f.cuts.indices && e.y < top + tall + 4 * d) { val s = f.from(a.cut); if (abs(e.x - x(s)) < near) return 1; if (abs(e.x - x(s + f.cuts[a.cut].len)) < near) return 2 }
        f.words.getOrNull(a.word)?.let { w -> val y = top + tall + 7 * d + (a.word % 2) * (low + 3 * d); if (e.y in y - 6 * d..y + low + 6 * d) { if (abs(e.x - x(w.from)) < near) return 3; if (abs(e.x - x(w.to)) < near) return 4; if (e.x > x(w.from) && e.x < x(w.to)) return 5 } }; return 0 }
    override fun onTouchEvent(e: MotionEvent): Boolean { pinch.onTouchEvent(e); if (e.pointerCount > 1) { moved = true; lx = e.x; return true }
        when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { fling.forceFinished(true); parent.requestDisallowInterceptTouchEvent(true); lx = e.x; ly = e.y; downX = e.x; moved = false; grab = handle(e); vel = VelocityTracker.obtain(); a.pause(); if (grab > 0) a.mark() }
            MotionEvent.ACTION_MOVE -> { vel?.addMovement(e); val dx = e.x - lx; if (!moved && abs(e.x - downX) < 6 * d) return true; if (!moved) { moved = true; lx = e.x; return true }; lx = e.x; val ms = (dx / per).toLong(); if (grab > 0) pull(ms) else a.seek(a.at - ms) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { if (grab > 0) { a.kept(); a.changedCuts() } else if (!moved) tap(e) else vel?.let { v -> v.computeCurrentVelocity(1000); if (abs(v.xVelocity) > 300 * d) { fling.fling((a.at * per).toInt(), 0, (-v.xVelocity).toInt(), 0, 0, (a.f.len * per).toInt(), 0, 0); postInvalidateOnAnimation() } }; vel?.recycle(); vel = null; grab = 0 } }
        invalidate(); return true }
    override fun computeScroll() { if (fling.computeScrollOffset()) { a.seek((fling.currX / per).toLong()); postInvalidateOnAnimation() } }
    private fun pull(ms: Long) { val f = a.f; if (grab <= 2) { val c = f.cuts[a.cut]; val s = (ms * c.speed).toLong(); val least = (200 * c.speed).toLong(); if (grab == 1) { if (c.photo) c.end = (c.end - s).coerceIn(300, Cut.PHOTO) else c.start = (c.start + s).coerceIn(0, c.end - least) } else c.end = (c.end + s).coerceIn(c.start + least, c.dur); a.seek(if (grab == 1) f.from(a.cut) else f.from(a.cut) + c.len - 1) }
        else { val w = f.words[a.word]; when (grab) { 3 -> w.from = (w.from + ms).coerceIn(0, w.to - 300); 4 -> w.to = (w.to + ms).coerceIn(w.from + 300, max(f.len, w.from + 300)); else -> { val l = w.to - w.from; w.from = (w.from + ms).coerceIn(0, max(0, f.len - l)); w.to = w.from + l } }; a.redraw() } }
    private fun tap(e: MotionEvent) { val f = a.f; val t = a.at + ((e.x - width / 2f) / per).toLong(); if (e.y < top + tall + 4 * d) { val i = if (t < 0 || t >= f.len) -1 else f.at(t).first; a.choose(if (a.cut == i) -1 else i, -1) } else { val y = top + tall + 7 * d; val i = f.words.indices.firstOrNull { k -> val r = y + (k % 2) * (low + 3 * d); e.y in r..r + low && t >= f.words[k].from && t < f.words[k].to } ?: -1; if (i < 0 && f.tune != null && e.y > y + 2 * (low + 3 * d)) a.panel("music") else a.choose(-1, if (a.word == i) -1 else i) } }
}

/** The words over the picture. A finger moves them, two fingers make them bigger; without words it moves the chosen piece in its frame. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class Letters(private val a: StudioActivity) : View(a) {
    private val made = HashMap<Words, Pair<String, Bitmap>>(); private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val d = resources.displayMetrics.density; private var lx = 0f; private var ly = 0f; private var on = false; private var moved = false
    private fun pic(w: Words): Bitmap { val k = "${w.text}|${w.size}|${w.col}|${w.style}|${w.font}|$width"; made[w]?.let { if (it.first == k) return it.second }; if (made.size > 40) made.clear(); return w.picture(max(1, width)).also { made[w] = k to it } }
    override fun onDraw(c: Canvas) { for ((i, w) in a.f.words.withIndex()) { val k = if (i == a.word && !a.playing) 1f else Maker.soft(w, a.at); if (k <= 0f || w.text.isBlank()) continue; val b = pic(w); val x = w.x * width - b.width / 2f; val y = w.y * height - b.height / 2f; p.style = Paint.Style.FILL; p.alpha = (k * 255).toInt(); c.drawBitmap(b, x, y, p); if (i == a.word && !a.playing) { p.alpha = 255; p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f * d; p.color = Dark.ACC; c.drawRoundRect(RectF(x - 4 * d, y - 4 * d, x + b.width + 4 * d, y + b.height + 4 * d), 6 * d, 6 * d, p) } } }
    private val pinch = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { override fun onScale(g: ScaleGestureDetector): Boolean { a.f.words.getOrNull(a.word)?.let { it.size = (it.size * g.scaleFactor).coerceIn(0.02f, 0.4f) } ?: a.f.cuts.getOrNull(a.cut)?.let { it.zoom = (it.zoom * g.scaleFactor).coerceIn(0.4f, 5f) }; a.redraw(); return true } })
    override fun onTouchEvent(e: MotionEvent): Boolean { pinch.onTouchEvent(e); when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { lx = e.x; ly = e.y; moved = false; val hit = a.f.words.indices.lastOrNull { i -> val w = a.f.words[i]; Maker.soft(w, a.at) > 0 && pic(w).let { b -> abs(e.x - w.x * width) < b.width / 2f + 12 * d && abs(e.y - w.y * height) < b.height / 2f + 12 * d } } ?: -1; if (hit >= 0 && hit != a.word) a.choose(-1, hit); on = a.word >= 0 || a.cut >= 0; if (on) a.mark() }
            MotionEvent.ACTION_POINTER_UP -> { val k = if (e.actionIndex == 0) 1 else 0; lx = e.getX(k); ly = e.getY(k); return true }
            MotionEvent.ACTION_MOVE -> { val dx = e.x - lx; val dy = e.y - ly; if (!moved && hypot(dx, dy) < 7 * d) return true; moved = true; lx = e.x; ly = e.y; if (on && e.pointerCount == 1 && !pinch.isInProgress) { a.pause(); val w = a.f.words.getOrNull(a.word); if (w != null) { w.x = (w.x + dx / width).coerceIn(0f, 1f); w.y = (w.y + dy / height).coerceIn(0f, 1f); if (abs(w.x - 0.5f) < 0.012f && abs(dx) < 3 * d) w.x = 0.5f } else a.f.cuts.getOrNull(a.cut)?.let { it.dx = (it.dx + dx / width).coerceIn(-1.5f, 1.5f); it.dy = (it.dy + dy / height).coerceIn(-1.5f, 1.5f) }; a.redraw() } }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { if (on) a.kept(); if (!moved) a.toggle() } }; return true }
}
