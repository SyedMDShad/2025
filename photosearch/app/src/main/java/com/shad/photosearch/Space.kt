package com.shad.photosearch

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.util.Calendar
import java.util.Locale

/** Which folder takes how much room. A touch shows its biggest files first. */
class SpacePage(private val a: MainActivity) : Screen {
    override val title = "Space map"; override val tag = "space"; private val box = vbox(a); override val view: View = scroll(a, box); private var all = false; private val ear: () -> Unit = { draw() }
    override fun start() { Lib.listen(ear); draw() }
    override fun stop() = Lib.unlisten(ear)
    private fun draw() { box.removeAllViews(); if (!Lib.ready) { box.addView(waiting(a, "Looking for your pictures…")); return }
        val l = Lib.albums.map { it to it.items.sumOf { m -> m.size } }.filter { it.second > 0 }.sortedByDescending { it.second }; val sum = l.sumOf { it.second }; if (l.isEmpty()) { box.addView(small(a, "No pictures or videos yet")); return }
        val k = AppTheme.look; val cols = listOf(k?.accent ?: Ui.accent, k?.c3 ?: 0xFF1D7F62.toInt(), k?.c2 ?: 0xFF2B5FC9.toInt(), k?.c4 ?: 0xFF8A5A00.toInt()); val grey = k?.muted ?: Ui.muted; val top = l.take(if (l.size == 5) 5 else 4); val rest = l.drop(top.size); val parts = top.mapIndexed { i, x -> x.second to (cols.getOrNull(i) ?: grey) } + if (rest.isEmpty()) emptyList() else listOf(rest.sumOf { it.second } to grey)
        box.addView(Ring(a, parts, words(sum), "photos and videos"), LinearLayout.LayoutParams(Ui.dp(a, 236), Ui.dp(a, 236)).apply { gravity = Gravity.CENTER_HORIZONTAL; setMargins(0, Ui.dp(a, 6), 0, Ui.dp(a, 24)) })
        fun line(name: String, size: Long, col: Int, end: String, f: () -> Unit) = box.addView(hbox(a).apply { background = Ui.glass(a, 20); minimumHeight = Ui.dp(a, 54); val q = Ui.dp(a, 18); setPadding(q, 0, Ui.dp(a, 14), 0); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 12) }; isFocusable = true; Ui.pressable(this); setOnClickListener { f() }; contentDescription = "$name, ${words(size)}"
            addView(View(a).apply { background = Ui.roundBg(a, col, 99, 0) }, LinearLayout.LayoutParams(Ui.dp(a, 12), Ui.dp(a, 12)).apply { marginEnd = Ui.dp(a, 12) }); addView(Ui.label(a, name, 15f, Ui.text).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f)); addView(Ui.label(a, words(size), 14.5f, Ui.text, true).apply { setPadding(Ui.dp(a, 8), 0, Ui.dp(a, 10), 0) }); addView(IconView(a, end, Ui.muted, 17)) })
        fun folder(x: Pair<Album, Long>, col: Int) = line(x.first.name, x.second, col, if (x.first.locked) "lock" else "chevron") { open(x.first) }
        top.forEachIndexed { i, x -> folder(x, cols.getOrNull(i) ?: grey) }; if (rest.isNotEmpty()) { if (!all) line("Others", rest.sumOf { it.second }, grey, "chevron") { all = true; draw() } else for (x in rest.take(300)) folder(x, grey) }
        box.addView(small(a, "Touch a folder to see its biggest files")) }
    private fun open(x: Album) { fun go() { a.open(x.name, AlbumPage(a, x.key, x.name).apply { bySize = true }) }; if (x.locked) Lock.guard(a, !Opt.byFinger(x.key)) { go() } else go() }
    companion object { fun words(b: Long): String = if (b >= 10_000_000_000L) "%,d GB".format(Locale.ENGLISH, Math.round(b / 1e9)) else if (b >= 1_000_000_000L) "%.1f GB".format(Locale.ENGLISH, b / 1e9) else if (b >= 1_000_000L) "${Math.round(b / 1e6)} MB" else "${maxOf(1, b / 1000)} KB" }
}
@SuppressLint("ViewConstructor")
private class Ring(c: Context, private val l: List<Pair<Long, Int>>, private val big: String, private val low: String) : View(c) { private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val d = resources.displayMetrics.density
    init { background = if (Soft.on) Soft.raised(999 * d) else Ui.glass(c, 999); contentDescription = "$big, $low" }
    override fun onDraw(cv: Canvas) { val sum = l.sumOf { it.first }.toFloat(); val w = 20 * d; val g = 28 * d; val r = RectF(g, g, width - g, height - g); val gap = if (l.size > 1) Math.toDegrees((w * 1.25f / (r.width() / 2)).toDouble()).toFloat() else 0f; p.style = Paint.Style.STROKE; p.strokeWidth = w; p.strokeCap = Paint.Cap.ROUND
        // every part gets a dot at least, so a small folder is not lost
        val room = 360f - gap * l.size; var at = -90f + gap / 2; for ((v, col) in l) { val t = maxOf(0.5f, room * v / sum); p.color = col; cv.drawArc(r, at, t, false, p); at += t + gap }
        p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER; p.color = Ui.text; p.typeface = Ui.head; p.textSize = 28 * d; cv.drawText(big, width / 2f, height / 2f + 4 * d, p); p.color = Ui.muted; p.typeface = Soft.face("Regular"); p.textSize = 13 * d; cv.drawText(low, width / 2f, height / 2f + 26 * d, p) }
}

// ───────────── On this day ─────────────

object OnThisDay {
    /** what was taken on the same day of earlier years; screenshots and the folders that are off Photos stay out */
    fun list(all: List<Media>, now: Long = System.currentTimeMillis()): List<Media> { val c = Calendar.getInstance().apply { timeInMillis = now }; val y = c.get(Calendar.YEAR); val mo = c.get(Calendar.MONTH); val d = c.get(Calendar.DAY_OF_MONTH); val off = Opt.quietNames()
        return all.filter { m -> c.timeInMillis = m.taken; c.get(Calendar.DAY_OF_MONTH) == d && c.get(Calendar.MONTH) == mo && c.get(Calendar.YEAR) < y && m.taken > DateName.first && m.bucket.toString() !in off && !Lib.shot(m) }.sortedByDescending { it.taken } }
}
class DayPage(private val a: MainActivity) : Screen {
    override val title = "On this day"; override val tag = "day"; private val box = vbox(a); override val view: View = scroll(a, box); private var shown: List<Media>? = null; private val open = HashSet<Int>(); private val ear: () -> Unit = { draw() }
    override fun start() { Lib.listen(ear); draw(); Viewing.last = null }
    override fun stop() = Lib.unlisten(ear)
    private fun draw() { val l = Lib.album("day")?.items ?: emptyList(); if (l === shown && box.childCount > 0) return; shown = l; box.removeAllViews(); val now = Calendar.getInstance()
        box.addView(Ui.label(a, java.text.SimpleDateFormat("d MMMM", Locale.ENGLISH).format(now.time), 15f, Ui.muted).apply { setPadding(Ui.dp(a, 4), 0, 0, Ui.dp(a, 14)) }); if (l.isEmpty()) { box.addView(small(a, if (Lib.ready) "No pictures of this day in earlier years" else "Looking for your pictures…")); return }
        for ((y, x) in l.groupBy { DateName.year(it.taken) }) { val ago = now.get(Calendar.YEAR) - y
            box.addView(hbox(a).apply { setPadding(Ui.dp(a, 2), 0, Ui.dp(a, 2), Ui.dp(a, 10)); addView(Ui.label(a, "$y", 19f, Ui.text, true).apply { typeface = Ui.head }, LinearLayout.LayoutParams(0, -2, 1f)); addView(Ui.label(a, n(ago, "year") + " ago", 13f, Ui.muted)) })
            box.addView(Tiles(a).apply { val few = if (x.size > 3) x.take(3) else x; few.forEachIndexed { i, m -> addView(tile(m, l, if (i == 2 && x.size > 3 && y !in open) x.size - 2 else 0) { open += y; shown = null; draw() }) } })
            if (y in open) for (r in x.drop(3).chunked(3)) box.addView(LinearLayout(a).apply { weightSum = 3f; val g = Ui.dp(a, 4); for (m in r) addView(tile(m, l, 0) { }, LinearLayout.LayoutParams(0, Ui.dp(a, 112), 1f).apply { setMargins(g, g, g, g) }) })
            box.addView(View(a), LinearLayout.LayoutParams(1, Ui.dp(a, 26))) } }
    private fun tile(m: Media, all: List<Media>, more: Int, show: () -> Unit): View = FrameLayout(a).apply { rounded(this, 20); addView(ImageView(a).apply { scaleType = ImageView.ScaleType.CENTER_CROP; show(m, true) }, FrameLayout.LayoutParams(-1, -1)); contentDescription = if (more > 0) "$more more" else m.name
        if (m.video && more == 0) addView(IconView(a, "play", 0xFFFFFFFF.toInt(), 26), FrameLayout.LayoutParams(Ui.dp(a, 26), Ui.dp(a, 26), Gravity.CENTER)); if (more > 0) { addView(View(a).apply { setBackgroundColor(0x80000000.toInt()) }, FrameLayout.LayoutParams(-1, -1)); addView(Ui.label(a, "+$more", 20f, 0xFFFFFFFF.toInt(), true).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1)) }
        isFocusable = true; setOnClickListener { if (more > 0) show() else a.view(all, all.indexOf(m)) } }
}
/** one, two or three pictures as one block: a big one at the left and two small ones beside it */
private class Tiles(c: Context) : ViewGroup(c) { private val g = Ui.dp(c, 8)
    init { layoutParams = LinearLayout.LayoutParams(-1, -2) }
    private fun boxes(w: Int): List<IntArray> { val h = (w * 0.405f).toInt(); return when (childCount) { 1 -> listOf(intArrayOf(0, 0, w, (w * 0.56f).toInt())); 2 -> { val x = (w - g) / 2; listOf(intArrayOf(0, 0, x, h), intArrayOf(x + g, 0, w, h)) }; else -> { val x = ((w - g) * 0.67f).toInt(); val y = (h - g) / 2; listOf(intArrayOf(0, 0, x, h), intArrayOf(x + g, 0, w, y), intArrayOf(x + g, y + g, w, h)) } } }
    override fun onMeasure(wm: Int, hm: Int) { val w = MeasureSpec.getSize(wm); val b = boxes(w); for (i in 0 until childCount) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(b[i][2] - b[i][0], MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(b[i][3] - b[i][1], MeasureSpec.EXACTLY)); setMeasuredDimension(w, b.maxOfOrNull { it[3] } ?: 0) }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) { val x = boxes(r - l); for (i in 0 until childCount) getChildAt(i).layout(x[i][0], x[i][1], x[i][2], x[i][3]) }
}
