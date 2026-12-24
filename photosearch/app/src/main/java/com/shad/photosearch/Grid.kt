package com.shad.photosearch

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy
import com.bumptech.glide.signature.ObjectKey
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

fun Media.key(): Any = ObjectKey("$modified-$size")
/** a picture that fills its box */
fun ImageView.show(m: Media?, big: Boolean = false) { if (m == null) { Glide.with(this).clear(this); setImageDrawable(null); return }
    val full = Glide.with(this).load(m.uri).signature(m.key() as ObjectKey).downsample(DownsampleStrategy.CENTER_OUTSIDE).centerCrop()
    val small = Glide.with(this).load(m.thumb()).signature(m.key() as ObjectKey).centerCrop()
    (if (big) full.thumbnail(small) else small.error(full)).placeholder(android.graphics.drawable.ColorDrawable(Ui.track)).into(this) }

private class Square(c: Context) : FrameLayout(c) { override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, w) }

/**
 * Pictures in squares with a headline for each day or month. Pinch for more or fewer columns, hold and drag to choose many, pull the handle at the right to run through the years.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class Grid(private val a: Host, var heads: Boolean, private val topView: View? = null, private val open: (List<Media>, Int, View?) -> Unit) : FrameLayout(a) {
    val chosen = LinkedHashSet<Media>(); var choosing = false; private set
    /** at most this many can be chosen; 0 = no limit */
    var limit = 0; var onChoose: () -> Unit = {}; var canChoose = true
    /** extra words on a picture, for example the days left in the bin */
    var label: ((Media) -> String)? = null
    /** another time than the one it was taken, for the headlines, with a word before the day */
    var stamp: ((Media) -> Pair<Long, String>)? = null
    /** sets of its own instead of days: the number of the set and its headline */
    var part: ((Media) -> Pair<Long, String>)? = null
    private var cells: List<Any> = emptyList(); var media: List<Media> = emptyList(); private set
    private var cols = Opt.columns; private val ad = Ad(); private val lm = GridLayoutManager(a, cols); val list = RecyclerView(a)
    private val none = Ui.label(a, "", 15f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(Ui.dp(a, 40), 0, Ui.dp(a, 40), Ui.dp(a, 90)) }
    private val slider = Slider(a)

    init {
        lm.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() { override fun getSpanSize(i: Int) = if (cells.getOrNull(i) is Media) 1 else cols }
        list.layoutManager = lm; list.adapter = ad; list.itemAnimator = null; list.setHasFixedSize(true); list.clipToPadding = false; list.isVerticalScrollBarEnabled = false; list.setItemViewCacheSize(24); list.recycledViewPool.setMaxRecycledViews(0, 60)
        list.setPadding(0, 0, 0, Ui.dp(a, 110) + a.bottomInset); list.overScrollMode = OVER_SCROLL_NEVER
        addView(none, LayoutParams(-1, -1)); addView(list, LayoutParams(-1, -1)); addView(slider, LayoutParams(Ui.dp(a, 150), -1, Gravity.END)); none.visibility = GONE
        val pinch = ScaleGestureDetector(a, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { var z = 1f
            override fun onScaleBegin(d: ScaleGestureDetector): Boolean { z = 1f; return true }
            override fun onScale(d: ScaleGestureDetector): Boolean { z *= d.scaleFactor; if (z > 1.28f) { columns(cols - 1); z = 1f } else if (z < 0.78f) { columns(cols + 1); z = 1f }; return true } })
        pinch.isQuickScaleEnabled = false; val slop = android.view.ViewConfiguration.get(a).scaledTouchSlop; var dx0 = 0f; var dy0 = 0f; var free = false
        list.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean { if (peek != null) { peeking(e); return true }; if (e.pointerCount > 1) { drag = false; pinch.onTouchEvent(e); return true }; pinch.onTouchEvent(e)
                when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { dx0 = e.x; dy0 = e.y; free = true }; MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> drag = false
                    // while choosing, a finger that goes sideways chooses all it touches
                    MotionEvent.ACTION_MOVE -> if (!drag && free && choosing && limit != 1) { val x = kotlin.math.abs(e.x - dx0); val y = kotlin.math.abs(e.y - dy0); if (y > slop && y > x) free = false else if (x > slop) { val v = list.findChildViewUnder(dx0, dy0); val i = if (v == null) -1 else list.getChildAdapterPosition(v); val m = cells.getOrNull(i) as? Media; if (m != null) { before = LinkedHashSet(chosen); adding = m !in chosen; from = i; last = -1; drag = true; px = e.x; py = e.y; reach(); list.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) } } } }
                return drag && e.actionMasked == MotionEvent.ACTION_MOVE }
            override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) { if (peek != null) { peeking(e); return }; pinch.onTouchEvent(e); if (!drag) return; when (e.actionMasked) { MotionEvent.ACTION_MOVE -> { px = e.x; py = e.y; reach(); val z = Ui.dp(a, 90); speed = if (py < z) -((z - py) / 7).toInt() else if (py > height - z) ((py - height + z) / 7).toInt() else 0; if (speed != 0 && !rolling) { rolling = true; post(roll) } }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { drag = false; speed = 0 } } } })
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() { override fun onScrolled(r: RecyclerView, x: Int, y: Int) { slider.moved(y != 0) } })
    }
    fun columnsNow() { if (Opt.columns != cols) columns(Opt.columns) }
    private fun columns(n: Int) { val k = n.coerceIn(2, 8); if (k == cols) return; val at = lm.findFirstCompletelyVisibleItemPosition(); cols = k; Opt.columns = k; lm.spanCount = k; list.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); ad.notifyDataSetChanged(); if (at > 0) lm.scrollToPositionWithOffset(at, 0) }

    // ── choose by holding and dragging ──
    private var adding = true; private var drag = false; private var px = 0f; private var py = 0f; private var from = -1; private var last = -1; private var before: Set<Media> = emptySet(); private var speed = 0; private var rolling = false
    private val roll: Runnable = object : Runnable { override fun run() { if (!drag || speed == 0) { rolling = false; return }; list.scrollBy(0, speed); reach(); postOnAnimation(this) } }
    private fun reach() { val v = list.findChildViewUnder(px, py) ?: return; val i = list.getChildAdapterPosition(v); if (i < 0 || i == last) return; last = i; val r = minOf(from, i)..maxOf(from, i); chosen.clear(); chosen += before; for (k in r) (cells.getOrNull(k) as? Media)?.let { if (!adding) chosen -= it else if (limit == 0 || chosen.size < limit) chosen += it }; marks(); onChoose() }
    /** begins to choose at a picture; the finger goes on and takes what it touches */
    private fun pull(i: Int, m: Media, x: Float, y: Float) { choosing = true; before = LinkedHashSet(chosen); adding = true; from = i; last = -1; drag = true; px = x; py = y; chosen += m; marks(); onChoose() }

    // ── hold a picture to see it big; a second finger makes it bigger; pull instead of lifting to choose ──
    private var peek: Peek? = null; private var holdX = 0f; private var holdY = 0f; private val wide = android.view.ViewConfiguration.get(a).scaledTouchSlop * 2.2f
    private fun peeking(e: MotionEvent) { val p = peek ?: return; when (e.actionMasked) { MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { peek = null; p.close(); return }
        MotionEvent.ACTION_MOVE -> if (e.pointerCount == 1 && !p.used) { if (holdX < 0) { holdX = e.x; holdY = e.y } else if (kotlin.math.hypot(e.x - holdX, e.y - holdY) > wide) { peek = null; p.close(); if (canChoose && limit != 1) { val i = cells.indexOfFirst { it is Media && it.id == p.m.id }; if (i >= 0) { performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); pull(i, p.m, e.x, e.y); reach() } }; return } } }
        p.touch(e) }
    private inner class Peek(val m: Media) : FrameLayout(a) { var used = false; private var k = 1f; private var tx = 0f; private var ty = 0f; private var fx = 0f; private var fy = 0f; private var n = 0; private val pic = ImageView(a); private val at = IntArray(2); private val base = a.window.decorView as ViewGroup
        private val pinch = ScaleGestureDetector(a, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { override fun onScale(d: ScaleGestureDetector): Boolean { val z = (k * d.scaleFactor).coerceIn(1f, 8f); val r = z / k; val cx = d.focusX + at[0] - width / 2f; val cy = d.focusY + at[1] - height / 2f; tx = cx - (cx - tx) * r; ty = cy - (cy - ty) * r; k = z; put(); return true } }).apply { isQuickScaleEnabled = false }
        init { setBackgroundColor(0xE6000000.toInt()); list.getLocationInWindow(at); val s = Ui.dp(a, 8); addView(pic, LayoutParams(-1, -1).apply { setMargins(s, Ui.dp(a, 70), s, Ui.dp(a, 70)) }); pic.scaleType = ImageView.ScaleType.FIT_CENTER
            addView(Ui.label(a, if (canChoose && limit != 1) "Second finger to zoom  ·  slide to choose" else "Second finger to zoom", 12.5f, 0xCCFFFFFF.toInt()).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, a.bottomInset + Ui.dp(a, 26)) }, LayoutParams(-1, -2, Gravity.BOTTOM))
            Glide.with(a).load(m.full()).signature(m.key() as ObjectKey).override(2800, 2800).fitCenter().thumbnail(Glide.with(a).load(m.thumb()).signature(m.key() as ObjectKey).fitCenter()).into(pic)
            base.addView(this, LayoutParams(-1, -1)); alpha = 0f; pic.scaleX = 0.86f; pic.scaleY = 0.86f; animate().alpha(1f).setDuration(120).start(); pic.animate().scaleX(1f).scaleY(1f).setDuration(190).setInterpolator(android.view.animation.DecelerateInterpolator(1.8f)).start() }
        private fun put() { val mx = width * (k - 1) / 2; val my = height * (k - 1) / 2; tx = tx.coerceIn(-mx, mx); ty = ty.coerceIn(-my, my); pic.animate().cancel(); pic.scaleX = k; pic.scaleY = k; pic.translationX = tx; pic.translationY = ty }
        fun touch(e: MotionEvent) { if (e.pointerCount > 1) used = true; if (!used) return; pinch.onTouchEvent(e); var x = 0f; var y = 0f; val up = if (e.actionMasked == MotionEvent.ACTION_POINTER_UP) e.actionIndex else -1; var c = 0; for (i in 0 until e.pointerCount) if (i != up) { x += e.getX(i); y += e.getY(i); c++ }; if (c == 0) return; x /= c; y /= c
            if (c == n && e.actionMasked == MotionEvent.ACTION_MOVE) { tx += x - fx; ty += y - fy; put() }; n = c; fx = x; fy = y }
        fun close() { animate().alpha(0f).setDuration(130).withEndAction { base.removeView(this); if (!a.isDestroyed) Glide.with(a).clear(pic) }.start() } }
    override fun onDetachedFromWindow() { peek?.close(); peek = null; super.onDetachedFromWindow() }
    private fun marks() = ad.notifyItemRangeChanged(0, cells.size, 1)
    fun choose(on: Boolean) { if (choosing == on && !on) return; choosing = on; chosen.clear(); marks(); onChoose() }
    /** starts choosing with these already chosen */
    fun preset(l: Collection<Media>) { chosen.clear(); chosen += l; choosing = true; marks(); onChoose() }
    fun chooseAll() { if (chosen.size == media.size) chosen.clear() else { chosen.clear(); chosen += media }; choosing = true; marks(); onChoose() }
    private fun tap(m: Media, v: View) { if (!choosing) { open(media, media.indexOf(m), v); return }
        if (limit == 1) { chosen.clear(); chosen += m } else if (!chosen.remove(m)) { if (limit > 0 && chosen.size >= limit) { a.toast("You can choose up to $limit"); return }; chosen += m }; marks(); onChoose() }

    /** where the page stands: the first picture on the screen and how far down it is; 0 = at the top */
    fun place(cells: List<Any> = this.cells): Pair<Long, Int> { val i = lm.findFirstVisibleItemPosition(); if (i <= 0 && (lm.findViewByPosition(0)?.top ?: 0) >= list.paddingTop - Ui.dp(a, 40) || cells.isEmpty()) return 0L to 0
        for (k in maxOf(0, i) until minOf(cells.size, i + cols * 2 + 2)) { val m = cells[k] as? Media ?: continue; return m.id to (lm.findViewByPosition(k)?.top ?: 0) }; return 0L to 0 }
    fun goTo(id: Long, top: Int): Boolean { val i = cells.indexOfFirst { it is Media && it.id == id }; if (i < 0) return false; lm.scrollToPositionWithOffset(i, top - list.paddingTop - Ui.dp(a, 1) - 1); return true }

    /** [redraw]: also the pictures that stay are drawn again, because their words change */
    fun set(l: List<Media>, empty: String, redraw: Boolean = false) { none.text = empty; none.visibility = if (l.isEmpty()) VISIBLE else GONE; val out = ArrayList<Any>(l.size + 40); if (topView != null) out.add(topView)
        if (heads || part != null) { val cal = Calendar.getInstance(); val year = cal.get(Calendar.YEAR); val today = cal.get(Calendar.DAY_OF_YEAR); val month = Opt.group == 1; var key = -1L; var head: Head? = null
            val pt = part; val st = stamp; for (m in l) { if (pt != null) { val (k, t) = pt(m); if (k != key) { key = k; head = Head(k, t); out.add(head) }; head!!.items += m; out.add(m); continue }; val s = st?.invoke(m); val at = s?.first ?: m.taken; cal.timeInMillis = at; val y = cal.get(Calendar.YEAR); val k = (y * 1000L + if (month) cal.get(Calendar.MONTH) else cal.get(Calendar.DAY_OF_YEAR)) * 100 + (s?.second?.length ?: 0)
                if (k != key) { key = k; val d = Date(at); val ago = if (y == year) today - cal.get(Calendar.DAY_OF_YEAR) else 99
                    val w = s?.second ?: ""; fun put(t: String) = if (w.isEmpty()) t else w + if (t == "Today" || t == "Yesterday") t.lowercase() else t
                    head = Head(k, put(if (month) SimpleDateFormat(if (y == year) "MMMM" else "MMMM yyyy", Locale.ENGLISH).format(d) else if (ago == 0) "Today" else if (ago == 1) "Yesterday" else SimpleDateFormat(if (y == year) "EEE, d MMMM" else "d MMMM yyyy", Locale.ENGLISH).format(d))); out.add(head) }
                head!!.items += m; out.add(m) } } else out.addAll(l)
        val old = cells; val was = if (old.isEmpty()) 0L to 0 else place(old); val ids = l.associateBy { it.id }; if (chosen.isNotEmpty()) { val keep = chosen.mapNotNull { ids[it.id] }; chosen.clear(); chosen += keep }
        cells = out; media = l
        fun same(p: Any, q: Any) = p === q || p is Media && q is Media && p.id == q.id || p is Head && q is Head && p.key == q.key
        fun equal(p: Any, q: Any) = p === q || p is Media && q is Media && p.modified == q.modified && p.favorite == q.favorite && p.name == q.name || p is Head && q is Head && p.items.size == q.items.size && p.text == q.text
        // only the part that really changed is touched, so nothing blinks when a new picture comes in
        val most = minOf(old.size, out.size); var head = 0; while (head < most && same(old[head], out[head])) head++; var tail = 0; while (tail < most - head && same(old[old.size - 1 - tail], out[out.size - 1 - tail])) tail++
        val gone = old.size - head - tail; val fresh = out.size - head - tail
        if (redraw || old.isEmpty() || gone + fresh > 900) { ad.notifyDataSetChanged(); if (was.first != 0L) goTo(was.first, was.second) }
        else { if (gone + fresh > 0) { val x = old.subList(head, head + gone); val y = out.subList(head, head + fresh)
                DiffUtil.calculateDiff(object : DiffUtil.Callback() { override fun getOldListSize() = gone; override fun getNewListSize() = fresh; override fun areItemsTheSame(i: Int, j: Int) = same(x[i], y[j]); override fun areContentsTheSame(i: Int, j: Int) = equal(x[i], y[j]) }, false).dispatchUpdatesTo(object : androidx.recyclerview.widget.ListUpdateCallback {
                    override fun onInserted(p: Int, n: Int) = ad.notifyItemRangeInserted(p + head, n); override fun onRemoved(p: Int, n: Int) = ad.notifyItemRangeRemoved(p + head, n); override fun onMoved(p: Int, q: Int) = ad.notifyItemMoved(p + head, q + head); override fun onChanged(p: Int, n: Int, o: Any?) = ad.notifyItemRangeChanged(p + head, n) }) }
            for (i in 0 until head) if (!equal(old[i], out[i])) ad.notifyItemChanged(i); for (i in 1..tail) if (!equal(old[old.size - i], out[out.size - i])) ad.notifyItemChanged(out.size - i) }
        if (choosing) onChoose() }
    /** to the first picture between two moments, or to the nearest one after them */
    fun jump(from: Long, to: Long) { val a0 = media.firstOrNull() ?: return; val newest = a0.taken >= media.last().taken; var i = cells.indexOfFirst { it is Media && if (newest) it.taken < to else it.taken >= from }; if (i < 0) i = cells.size - 1; if (i > 0 && cells[i - 1] is Head) i--; list.stopScroll(); lm.scrollToPositionWithOffset(i, 0); slider.moved(true) }
    fun top() { if (lm.findFirstVisibleItemPosition() > 60) list.scrollToPosition(40); list.smoothScrollToPosition(0) }
    fun showItem(m: Media) { val i = cells.indexOfFirst { it is Media && it.id == m.id }; if (i >= 0 && (i < lm.findFirstCompletelyVisibleItemPosition() || i > lm.findLastCompletelyVisibleItemPosition())) lm.scrollToPositionWithOffset(i, height / 3) }

    private class Head(val key: Long, val text: String) { val items = ArrayList<Media>() }
    private class Cell(v: View, val pic: ImageView, val time: TextView, val heart: IconView, val mark: Mark) : RecyclerView.ViewHolder(v)
    private class Line(v: View, val text: TextView, val count: TextView) : RecyclerView.ViewHolder(v)
    private inner class Ad : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = cells.size
        override fun getItemViewType(i: Int) = when (cells[i]) { is Media -> 0; is Head -> 1; else -> 2 }
        override fun onCreateViewHolder(p: ViewGroup, t: Int): RecyclerView.ViewHolder { val c = a
            if (t == 2) return object : RecyclerView.ViewHolder(FrameLayout(c).apply { layoutParams = RecyclerView.LayoutParams(-1, -2); val q = Ui.dp(c, 10); setPadding(q, 0, q, 0) }) {}
            if (t == 1) { val x = Ui.label(c, "", 17f, Ui.text, true).apply { typeface = Ui.head }; val n = Ui.label(c, "", 12.5f, Ui.muted); return Line(hbox(c).apply { layoutParams = RecyclerView.LayoutParams(-1, -2); setPadding(Ui.dp(c, 14), Ui.dp(c, 16), Ui.dp(c, 14), Ui.dp(c, 9)); addView(x, android.widget.LinearLayout.LayoutParams(0, -2, 1f)); addView(n) }, x, n) }
            val pic = ImageView(c); 
            val time = Ui.label(c, "", 11f, Color.WHITE, true).apply { setShadowLayer(5f, 0f, 1f, 0xCC000000.toInt()) }; val heart = IconView(c, "hearton", Color.WHITE, 13); val mark = Mark(c); val g = maxOf(1, Ui.dp(c, 1) / 3); val q = Ui.dp(c, 6)
            val box = Square(c).apply { layoutParams = RecyclerView.LayoutParams(-1, -2).apply { setMargins(g, g, g, g) }; addView(pic, LayoutParams(-1, -1)); addView(time, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply { setMargins(q, q, q, q) }); addView(heart, LayoutParams(Ui.dp(c, 13), Ui.dp(c, 13), Gravity.BOTTOM or Gravity.START).apply { setMargins(q, q, q, q) }); addView(mark, LayoutParams(-1, -1)) }
            val h = Cell(box, pic, time, heart, mark)
            box.setOnClickListener { (cells.getOrNull(h.bindingAdapterPosition) as? Media)?.let { tap(it, box) } }
            box.setOnLongClickListener { val i = h.bindingAdapterPosition; val m = cells.getOrNull(i) as? Media; if (m == null) return@setOnLongClickListener false; box.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); holdX = -1f; peek?.close(); peek = Peek(m); true }
            return h }
        override fun onBindViewHolder(h: RecyclerView.ViewHolder, i: Int, l: MutableList<Any>) { if (l.isEmpty() || h !is Cell) onBindViewHolder(h, i) else mark(h, cells[i] as Media, true) }
        private fun mark(h: Cell, m: Media, move: Boolean) { val on = m in chosen; h.mark.set(choosing, on); val z = if (on) 0.86f else 1f; if (h.pic.scaleX != z) { h.pic.animate().cancel(); if (move) h.pic.animate().scaleX(z).scaleY(z).setDuration(130).start() else { h.pic.scaleX = z; h.pic.scaleY = z } } }
        override fun onBindViewHolder(h: RecyclerView.ViewHolder, i: Int) { when (val x = cells[i]) {
            is Media -> { h as Cell; h.pic.show(x, cols <= 2); h.time.text = label?.invoke(x) ?: if (x.video) Media.clock(x.duration) else ""; h.heart.visibility = if (x.favorite) VISIBLE else GONE; h.itemView.contentDescription = (if (x.video) "Video " else "Photo ") + x.name; mark(h, x, false) }
            is Head -> { h as Line; h.text.text = x.text; h.count.text = x.items.size.toString(); h.itemView.setOnClickListener { if (choosing && limit == 0) { if (chosen.containsAll(x.items)) chosen.removeAll(x.items.toSet()) else chosen += x.items; marks(); onChoose() } } }
            is View -> { val f = h.itemView as FrameLayout; if (x.parent !== f) { (x.parent as? ViewGroup)?.removeView(x); f.removeAllViews(); f.addView(x) } } } }
        override fun onViewRecycled(h: RecyclerView.ViewHolder) { if (h is Cell && !a.isDestroyed) Glide.with(h.pic).clear(h.pic) }
    }

    /** the handle at the right edge, with the month it stands on */
    private inner class Slider(c: Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val d = resources.displayMetrics.density; private var held = false; private var show = 0f; private val hide = Runnable { fade(0f) }
        private fun fade(t: Float) { animate().cancel(); android.animation.ValueAnimator.ofFloat(show, t).apply { duration = 220; addUpdateListener { show = it.animatedValue as Float; invalidate() }; start() } }
        fun moved(real: Boolean) { if (cells.size < cols * 14) return; if (real && show < 1f) { show = 1f }; invalidate(); removeCallbacks(hide); if (!held) postDelayed(hide, 1100) }
        private fun part(): Float { val r = list.computeVerticalScrollRange() - list.computeVerticalScrollExtent(); return if (r <= 0) 0f else (list.computeVerticalScrollOffset().toFloat() / r).coerceIn(0f, 1f) }
        private val top get() = 24 * d; private val bottom get() = height - 120 * d - a.bottomInset
        override fun onTouchEvent(e: MotionEvent): Boolean { val y = top + (bottom - top) * part(); when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { if (show < 0.5f || e.x < width - 44 * d || kotlin.math.abs(e.y - y) > 36 * d) return false; held = true; parent.requestDisallowInterceptTouchEvent(true); performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
            MotionEvent.ACTION_MOVE -> if (held) { val t = ((e.y - top) / (bottom - top)).coerceIn(0f, 1f); lm.scrollToPositionWithOffset(((cells.size - 1) * t).toInt(), 0) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { held = false; moved(false) } }; invalidate(); return held || e.actionMasked == MotionEvent.ACTION_UP }
        override fun onDraw(cv: Canvas) { if (show <= 0.02f) return; val y = top + (bottom - top) * part(); val al = (255 * show).toInt(); val w = width.toFloat(); val l = AppTheme.look
            p.color = l?.solid ?: Ui.bg1; p.alpha = al; p.setShadowLayer(4 * d, 0f, d, 0x40000000); cv.drawRoundRect(RectF(w - 30 * d, y - 22 * d, w - 4 * d, y + 22 * d), 13 * d, 13 * d, p); p.clearShadowLayer(); p.color = Ui.accent; p.alpha = al; for (k in -1..1) cv.drawRoundRect(RectF(w - 22 * d, y + k * 6 * d - d, w - 12 * d, y + k * 6 * d + d), d, d, p)
            if (held) { val m = (lm.findFirstVisibleItemPosition().coerceAtLeast(0) until cells.size).asSequence().map { cells[it] }.firstOrNull { it is Media } as? Media ?: return; val s = SimpleDateFormat("MMM yyyy", Locale.ENGLISH).format(Date(m.taken)); p.textSize = 14 * d; p.typeface = Ui.head; val tw = p.measureText(s); p.color = Ui.fill1; cv.drawRoundRect(RectF(w - 46 * d - tw - 24 * d, y - 17 * d, w - 40 * d, y + 17 * d), 17 * d, 17 * d, p); p.color = Ui.onFill; cv.drawText(s, w - 43 * d - tw - 12 * d + 0f, y + 5 * d, p) } }
    }
}

/** the ring on a picture while choosing, filled when it is chosen */
class Mark(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private var show = false; private var on = false; private val d = resources.displayMetrics.density
    fun set(s: Boolean, o: Boolean) { if (s == show && o == on) return; show = s; on = o; invalidate() }
    override fun onDraw(cv: Canvas) { if (!show) return; val x = width - 14 * d; val y = 14 * d; val r = 9.5f * d
        p.style = Paint.Style.FILL; p.color = if (on) Ui.fill1 else 0x55000000; cv.drawCircle(x, y, r, p); p.style = Paint.Style.STROKE; p.strokeWidth = 1.8f * d; p.color = if (on) Ui.onFill else Color.WHITE; cv.drawCircle(x, y, r, p)
        if (on) { p.strokeCap = Paint.Cap.ROUND; cv.drawLine(x - 4 * d, y + 0.3f * d, x - 1.2f * d, y + 3.2f * d, p); cv.drawLine(x - 1.2f * d, y + 3.2f * d, x + 4.2f * d, y - 3 * d, p) } }
}
