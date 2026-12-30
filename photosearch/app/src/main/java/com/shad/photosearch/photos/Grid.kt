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
import androidx.core.view.doOnNextLayout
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
class Grid(private val a: Host, var heads: Boolean, private val topView: View? = null, private val lowView: View? = null, private val open: (List<Media>, Int, View?) -> Unit) : FrameLayout(a) {
    val chosen = LinkedHashSet<Media>(); var choosing = false; private set
    /** at most this many can be chosen; 0 = no limit */
    var limit = 0; var onChoose: () -> Unit = {}; var canChoose = true
    /** pictures are blurred; holding one marks it like everywhere else, and while marking a finger that lies on one shows it as long as it lies there */
    var fog = false
    /** extra words on a picture, for example the days left in the bin */
    var label: ((Media) -> String)? = null
    /** another time than the one it was taken, for the headlines, with a word before the day */
    var stamp: ((Media) -> Pair<Long, String>)? = null
    /** sets of its own instead of days: the number of the set and its headline */
    var part: ((Media) -> Pair<Long, String>)? = null
    private var cells: List<Any> = emptyList(); var media: List<Media> = emptyList(); private set
    private var cols = Opt.columns; private val ad = Ad(); private val lm = GridLayoutManager(a, cols); val list = LowList(a, Ui.dp(a, 110))
    private val none = Ui.label(a, "", 15f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(Ui.dp(a, 40), 0, Ui.dp(a, 40), Ui.dp(a, 90)) }
    private val slider = Slider(a)

    init {
        lm.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() { override fun getSpanSize(i: Int) = if (cells.getOrNull(i) is Media) 1 else cols }
        list.layoutManager = lm; list.adapter = ad; list.itemAnimator = null; list.setHasFixedSize(true); list.clipToPadding = false; list.isVerticalScrollBarEnabled = false; list.setItemViewCacheSize(24); list.recycledViewPool.setMaxRecycledViews(0, 60)
        list.overScrollMode = OVER_SCROLL_NEVER; if (topView?.tag == "wide") list.clipChildren = false // the shadows of the top reach a little over its end
        addView(none, LayoutParams(-1, -1)); addView(list, LayoutParams(-1, -1)); addView(slider, LayoutParams(Ui.dp(a, 150), -1, Gravity.END)); none.visibility = GONE
        val pinch = ScaleGestureDetector(a, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { var z = 1f
            override fun onScaleBegin(d: ScaleGestureDetector): Boolean { z = 1f; return true }
            override fun onScale(d: ScaleGestureDetector): Boolean { z *= d.scaleFactor; if (z > 1.28f) { columns(cols - 1); z = 1f } else if (z < 0.78f) { columns(cols + 1); z = 1f }; return true } })
        pinch.isQuickScaleEnabled = false; val slop = android.view.ViewConfiguration.get(a).scaledTouchSlop; var dx0 = 0f; var dy0 = 0f; var free = false
        list.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean { if (e.pointerCount > 1) { drag = false; pinch.onTouchEvent(e); return true }; pinch.onTouchEvent(e)
                when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { dx0 = e.x; dy0 = e.y; px = e.x; py = e.y; free = true }; MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> drag = false
                    // while choosing, a finger that goes sideways chooses all it touches
                    MotionEvent.ACTION_MOVE -> if (!drag && free && choosing && limit != 1) { val x = kotlin.math.abs(e.x - dx0); val y = kotlin.math.abs(e.y - dy0); if (y > slop && y > x) free = false else if (x > slop) { val v = list.findChildViewUnder(dx0, dy0); val i = if (v == null) -1 else list.getChildAdapterPosition(v); val m = cells.getOrNull(i) as? Media; if (m != null) { before = LinkedHashSet(chosen); adding = m !in chosen; from = i; last = -1; drag = true; px = e.x; py = e.y; reach(); list.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) } } } }
                return drag && e.actionMasked == MotionEvent.ACTION_MOVE }
            override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) { pinch.onTouchEvent(e); if (!drag) return; when (e.actionMasked) { MotionEvent.ACTION_MOVE -> { px = e.x; py = e.y; reach(); val z = Ui.dp(a, 90); speed = if (py < z) -((z - py) / 7).toInt() else if (py > height - z) ((py - height + z) / 7).toInt() else 0; if (speed != 0 && !rolling) { rolling = true; post(roll) } }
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

    // ── a look at a picture while choosing, only as long as the finger lies on it ──
    private var seen: FrameLayout? = null
    private fun peek(m: Media) { unpeek(); val room = a.window.decorView as ViewGroup; val pic = ImageView(a).apply { scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = m.name }; val g = Ui.dp(a, 18)
        val f = FrameLayout(a).apply { setBackgroundColor(0xD9000000.toInt()); addView(pic, LayoutParams(-1, -1).apply { setMargins(g, g * 3, g, g * 3) }); alpha = 0f }; seen = f; room.addView(f, ViewGroup.LayoutParams(-1, -1)); f.animate().alpha(1f).setDuration(110).start()
        Glide.with(pic).load(m.full()).thumbnail(Glide.with(pic).load(m.thumb()).signature(m.key() as ObjectKey)).fitCenter().into(pic) }
    private fun unpeek() { val f = seen ?: return; seen = null; if (!a.isDestroyed) Glide.with(f.getChildAt(0)).clear(f.getChildAt(0)); (f.parent as? ViewGroup)?.removeView(f) }
    override fun dispatchTouchEvent(e: MotionEvent): Boolean { if (seen != null) { if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) unpeek() else return true }; return super.dispatchTouchEvent(e) }
    override fun onDetachedFromWindow() { unpeek(); super.onDetachedFromWindow() }

    fun marks() = ad.notifyItemRangeChanged(0, cells.size, 1)
    fun choose(on: Boolean) { if (choosing == on && !on) return; choosing = on; chosen.clear(); marks(); onChoose() }
    /** starts choosing with these already chosen */
    fun preset(l: Collection<Media>) { chosen.clear(); chosen += l; choosing = true; marks(); onChoose() }
    fun chooseAll() { if (chosen.size == media.size) chosen.clear() else { chosen.clear(); chosen += media }; choosing = true; marks(); onChoose() }
    private fun tap(m: Media, v: View) { if (!choosing) { open(media, media.indexOf(m), v); return }
        if (limit == 1) { chosen.clear(); chosen += m } else if (!chosen.remove(m)) { if (limit > 0 && chosen.size >= limit) { a.toast("You can choose up to $limit"); return }; chosen += m }; marks(); onChoose() }

    /** where the page stands: the first picture on the screen and how far down it is; 0 = at the top */
    fun place(cells: List<Any> = this.cells): Pair<Long, Int> { if (rising) return 0L to 0; val i = lm.findFirstVisibleItemPosition(); if (i <= 0 && (lm.findViewByPosition(0)?.top ?: 0) >= list.paddingTop - Ui.dp(a, 40) || cells.isEmpty()) return 0L to 0
        for (k in maxOf(0, i) until minOf(cells.size, i + cols * 2 + 2)) { val m = cells[k] as? Media ?: continue; return m.id to (lm.findViewByPosition(k)?.top ?: 0) }; return 0L to 0 }
    private var rising = false
    /** to the very top at once; what the page finds on the way there does not count as its place */
    fun home() { rising = true; list.stopScroll(); lm.scrollToPositionWithOffset(0, 0); list.doOnNextLayout { rising = false } }
    fun goTo(id: Long, top: Int): Boolean { val i = cells.indexOfFirst { it is Media && it.id == id }; if (i < 0) return false; lm.scrollToPositionWithOffset(i, top - list.paddingTop - Ui.dp(a, 1) - 1); return true }

    /** [redraw]: also the pictures that stay are drawn again, because their words change */
    fun set(l: List<Media>, empty: String, redraw: Boolean = false) { none.text = empty; none.visibility = if (l.isEmpty()) VISIBLE else GONE; val out = ArrayList<Any>(l.size + 40); if (topView != null) out.add(topView)
        if (heads || part != null) { val cal = Calendar.getInstance(); val year = cal.get(Calendar.YEAR); val today = cal.get(Calendar.DAY_OF_YEAR); val month = Opt.group == 1; var key = -1L; var head: Head? = null
            val pt = part; val st = stamp; for (m in l) { if (pt != null) { val (k, t) = pt(m); if (k != key) { key = k; head = Head(k, t); out.add(head) }; head!!.items += m; out.add(m); continue }; val s = st?.invoke(m); val at = s?.first ?: m.taken; cal.timeInMillis = at; val y = cal.get(Calendar.YEAR); val k = (y * 1000L + if (month) cal.get(Calendar.MONTH) else cal.get(Calendar.DAY_OF_YEAR)) * 100 + (s?.second?.length ?: 0)
                if (k != key) { key = k; val d = Date(at); val ago = if (y == year) today - cal.get(Calendar.DAY_OF_YEAR) else 99
                    val w = s?.second ?: ""; fun put(t: String) = if (w.isEmpty()) t else w + if (t == "Today" || t == "Yesterday") t.lowercase() else t
                    head = Head(k, put(if (month) SimpleDateFormat(if (y == year) "MMMM" else "MMMM yyyy", Locale.ENGLISH).format(d) else if (ago == 0) "Today" else if (ago == 1) "Yesterday" else SimpleDateFormat(if (y == year) "EEE, d MMMM" else "d MMMM yyyy", Locale.ENGLISH).format(d))); out.add(head) }
                head!!.items += m; out.add(m) } } else out.addAll(l)
        if (lowView != null) out.add(lowView)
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
    /** to the first picture, from however far: near the top at once, the last part softly. A jump that is still to be laid out would stop a soft one, so that waits for it. */
    fun top() { list.stopScroll(); if (lm.findFirstVisibleItemPosition() > 60) { lm.scrollToPositionWithOffset(30, 0); list.doOnNextLayout { list.post { list.smoothScrollToPosition(0) } } } else list.smoothScrollToPosition(0) }
    fun showItem(m: Media) { val i = cells.indexOfFirst { it is Media && it.id == m.id }; if (i >= 0 && (i < lm.findFirstCompletelyVisibleItemPosition() || i > lm.findLastCompletelyVisibleItemPosition())) lm.scrollToPositionWithOffset(i, height / 3) }

    private class Head(val key: Long, val text: String) { val items = ArrayList<Media>() }
    private class Cell(v: View, val pic: ImageView, val time: TextView, val heart: IconView, val mark: Mark) : RecyclerView.ViewHolder(v)
    private class Line(v: View, val text: TextView, val count: TextView) : RecyclerView.ViewHolder(v)
    private inner class Ad : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = cells.size
        override fun getItemViewType(i: Int) = when (cells[i]) { is Media -> 0; is Head -> 1; else -> 2 }
        override fun onCreateViewHolder(p: ViewGroup, t: Int): RecyclerView.ViewHolder { val c = a
            if (t == 2) return object : RecyclerView.ViewHolder(FrameLayout(c).apply { layoutParams = RecyclerView.LayoutParams(-1, -2); clipChildren = false; if (topView?.tag != "wide") { val q = Ui.dp(c, 10); setPadding(q, 0, q, 0) } }) {}
            if (t == 1) { val x = Ui.label(c, "", 17f, Ui.text, true).apply { typeface = Ui.head }; val n = Ui.label(c, "", 12.5f, Ui.muted); return Line(hbox(c).apply { layoutParams = RecyclerView.LayoutParams(-1, -2); setPadding(Ui.dp(c, 14), Ui.dp(c, 16), Ui.dp(c, 14), Ui.dp(c, 9)); addView(x, android.widget.LinearLayout.LayoutParams(0, -2, 1f)); addView(n) }, x, n) }
            val pic = ImageView(c); 
            val time = Ui.label(c, "", 11f, Color.WHITE, true).apply { setShadowLayer(5f, 0f, 1f, 0xCC000000.toInt()) }; val heart = IconView(c, "hearton", Color.WHITE, 13); val mark = Mark(c); val g = maxOf(1, Ui.dp(c, 1) / 3); val q = Ui.dp(c, 6)
            val box = Square(c).apply { layoutParams = RecyclerView.LayoutParams(-1, -2).apply { setMargins(g, g, g, g) }; addView(pic, LayoutParams(-1, -1)); addView(time, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply { setMargins(q, q, q, q) }); addView(heart, LayoutParams(Ui.dp(c, 13), Ui.dp(c, 13), Gravity.BOTTOM or Gravity.START).apply { setMargins(q, q, q, q) }); addView(mark, LayoutParams(-1, -1)) }
            val h = Cell(box, pic, time, heart, mark)
            box.setOnClickListener { (cells.getOrNull(h.bindingAdapterPosition) as? Media)?.let { tap(it, box) } }
            box.setOnLongClickListener { val i = h.bindingAdapterPosition; val m = cells.getOrNull(i) as? Media; if (m == null) return@setOnLongClickListener false; if (choosing) { box.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); peek(m); return@setOnLongClickListener true }; if (!canChoose || limit == 1) return@setOnLongClickListener false; box.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); if (limit == 0 || chosen.size < limit || m in chosen) pull(i, m, px, py); true }
            return h }
        override fun onBindViewHolder(h: RecyclerView.ViewHolder, i: Int, l: MutableList<Any>) { if (l.isEmpty() || h !is Cell) onBindViewHolder(h, i) else mark(h, cells[i] as Media, true) }
        private fun mark(h: Cell, m: Media, move: Boolean) { val on = m in chosen; h.mark.set(choosing, on); if (m.video) { val w = Watch.of(m); h.mark.seen(w?.part ?: 0f, w?.done == true) } else h.mark.seen(0f, false); val z = if (on) 0.86f else 1f; if (h.pic.scaleX != z) { h.pic.animate().cancel(); if (move) h.pic.animate().scaleX(z).scaleY(z).setDuration(130).start() else { h.pic.scaleX = z; h.pic.scaleY = z } } }
        override fun onBindViewHolder(h: RecyclerView.ViewHolder, i: Int) { when (val x = cells[i]) {
            is Media -> { h as Cell; if (fog) h.pic.showFog(x) else h.pic.show(x, cols <= 2); h.time.text = label?.invoke(x) ?: if (x.video) Media.clock(x.duration) else ""; h.heart.visibility = if (x.favorite) VISIBLE else GONE; h.itemView.contentDescription = (if (x.video) "Video " else "Photo ") + x.name; mark(h, x, false) }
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
    private var part = 0f; private var done = false
    /** how far a film was watched: a line below, or a tick when it was seen to the end */
    fun seen(t: Float, all: Boolean) { val k = if (t in 0.001f..0.02f) 0.02f else t; if (k == part && all == done) return; part = k; done = all; invalidate() }
    private fun film(cv: Canvas) { p.style = Paint.Style.FILL; if (part > 0f) { p.color = 0x80000000.toInt(); cv.drawRect(0f, height - 4 * d, width.toFloat(), height.toFloat(), p); p.color = 0xFFFF4B4B.toInt(); cv.drawRect(0f, height - 4 * d, width * part, height.toFloat(), p) } else if (done) { val x = 14 * d; val y = 14 * d; p.color = 0x99000000.toInt(); cv.drawCircle(x, y, 8.5f * d, p); p.style = Paint.Style.STROKE; p.strokeWidth = 1.8f * d; p.strokeCap = Paint.Cap.ROUND; p.color = Color.WHITE; cv.drawLine(x - 3.6f * d, y + 0.3f * d, x - 1f * d, y + 2.9f * d, p); cv.drawLine(x - 1f * d, y + 2.9f * d, x + 3.8f * d, y - 2.7f * d, p) } }
    override fun onDraw(cv: Canvas) { film(cv); if (!show) return; val x = width - 14 * d; val y = 14 * d; val r = 9.5f * d
        p.style = Paint.Style.FILL; p.color = if (on) Ui.fill1 else 0x55000000; cv.drawCircle(x, y, r, p); p.style = Paint.Style.STROKE; p.strokeWidth = 1.8f * d; p.color = if (on) Ui.onFill else Color.WHITE; cv.drawCircle(x, y, r, p)
        if (on) { p.strokeCap = Paint.Cap.ROUND; cv.drawLine(x - 4 * d, y + 0.3f * d, x - 1.2f * d, y + 3.2f * d, p); cv.drawLine(x - 1.2f * d, y + 3.2f * d, x + 4.2f * d, y - 3 * d, p) } }
}
