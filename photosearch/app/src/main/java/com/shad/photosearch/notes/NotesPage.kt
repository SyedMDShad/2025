package com.shad.photosearch

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** a round tick, the same in the list, on the card and in the picture */
class Tick(c: Context, private var on: Boolean, private val col: Int = Ui.accent) : View(c) { private val p = Paint(Paint.ANTI_ALIAS_FLAG); private var k = if (on) 1f else 0f
    fun set(v: Boolean) { on = v; android.animation.ValueAnimator.ofFloat(k, if (v) 1f else 0f).apply { duration = 200; interpolator = android.view.animation.OvershootInterpolator(1.4f); addUpdateListener { k = it.animatedValue as Float; invalidate() } }.start() }
    override fun onDraw(cv: Canvas) { val w = minOf(width, height).toFloat(); val x = width / 2f; val y = height / 2f; val r = w / 2 - w * 0.06f; p.style = Paint.Style.STROKE; p.strokeWidth = w * 0.075f; p.color = if (k > 0.5f) col else (Ui.muted and 0xFFFFFF) or 0x99000000.toInt(); cv.drawCircle(x, y, r, p); if (k > 0) { p.style = Paint.Style.FILL; p.color = col; cv.drawCircle(x, y, r * k.coerceAtMost(1.08f), p); p.style = Paint.Style.STROKE; p.color = Ui.onFill; p.strokeWidth = w * 0.1f; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND; p.alpha = (k * 255).toInt().coerceIn(0, 255); val q = android.graphics.Path(); q.moveTo(x - w * 0.2f, y + w * 0.01f); q.lineTo(x - w * 0.05f, y + w * 0.16f); q.lineTo(x + w * 0.21f, y - w * 0.14f); cv.drawPath(q, p) } } }

/** how much of a list is done */
fun bar(c: Context, part: Float): View = FrameLayout(c).apply { background = Ui.roundBg(c, if (Ui.dark) 0x26FFFFFF else 0x17000000, 99, 0); val f = View(c).apply { background = Ui.fillBg(c, 99) }; addView(f, FrameLayout.LayoutParams(0, -1)); addOnLayoutChangeListener { _, l, _, r, _, _, _, _, _ -> val w = ((r - l) * part.coerceIn(0f, 1f)).toInt(); if (f.layoutParams.width != w) post { f.layoutParams = FrameLayout.LayoutParams(w, -1) } } }

fun said(t: Long): String { val now = System.currentTimeMillis(); val k = java.util.Calendar.getInstance(); k.timeInMillis = now; k.set(java.util.Calendar.HOUR_OF_DAY, 0); k.set(java.util.Calendar.MINUTE, 0); k.set(java.util.Calendar.SECOND, 0); val m = k.timeInMillis; return if (t >= m) "Today, " + SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date(t)) else if (t >= m - 86_400_000L) "Yesterday" else SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date(t)) }

class NotesPage(private val a: MainActivity, private val private: Boolean = false, private val bin: Boolean = false, private var kind: Int = 0) : Screen, Hidden {
    override val secret get() = private; override val title = if (bin) "Deleted notes" else if (private) "Private notes" else "Notes"; override val tag = if (private || bin) "" else "notes"
    private val outer = FrameLayout(a); private val box = vbox(a); override val view: View = outer; private val find = edit(a, "Search notes"); private val chips = hbox(a); private val book get() = Notes.book(private)
    init { val col = vbox(a).apply { val q = Ui.dp(a, 16); if (!bin) { addView(find, LinearLayout.LayoutParams(-1, -2).apply { setMargins(q, 0, q, Ui.dp(a, 6)) }); addView(chips, LinearLayout.LayoutParams(-1, -2).apply { setMargins(q, 0, q, Ui.dp(a, 4)) }) }; addView(scroll(a, box).apply { setPadding(Ui.dp(a, 11), paddingTop, Ui.dp(a, 11), a.bottomInset + Ui.dp(a, 120)) }, LinearLayout.LayoutParams(-1, 0, 1f)) }; outer.addView(col, FrameLayout.LayoutParams(-1, -1))
        // one button; it opens into the two kinds
        if (!bin) outer.addView(FrameLayout(a).apply { background = Ui.fillBg(a, 99); elevation = Ui.dp(a, 8).toFloat(); contentDescription = "New"; isFocusable = true; Ui.pressable(this); addView(IconView(a, "plus", Ui.onFill, 28), FrameLayout.LayoutParams(Ui.dp(a, 28), Ui.dp(a, 28), Gravity.CENTER)); setOnClickListener { val s = Sheet(a, "New"); s.box.addView(tiles(a, tile(a, "select", "List", true, "Lines to tick, for shopping") { s.close(); make(true) }, tile(a, "doc", "Note", false, "Free text") { s.close(); make(false) })); s.show() } }, FrameLayout.LayoutParams(Ui.dp(a, 66), Ui.dp(a, 66), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, Ui.dp(a, 22), a.bottomInset + Ui.dp(a, 22)) })
        find.addTextChangedListener(object : TextWatcher { override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun afterTextChanged(s: Editable?) = draw() }) }
    private fun make(list: Boolean) { val n = Note(System.currentTimeMillis(), list = list, col = 0); book.all().add(n); a.open("", NotePage(a, n, private)) }
    override fun start() { if (private && !Lock.openPrivate) { mainHandler.post { a.popTo(1) }; return }; draw() }
    override fun head(box: LinearLayout) { if (!bin) box.addView(NamedBtn(a, "trash", "Deleted") { a.open("Deleted notes", NotesPage(a, private, true)) }) }
    private fun draw() { box.removeAllViews(); val q = find.text.toString().trim(); val all = if (bin) book.bin else book.live; val l = all.filter { (kind == 0 || it.list == (kind == 1)) && (q.isEmpty() || it.words(false).contains(q, true)) }
        chips.removeAllViews(); if (all.any { it.list } && all.any { !it.list }) for ((i, n) in listOf("All", "Lists", "Notes").withIndex()) chips.addView(Ui.chip(a, "$n  ${if (i == 0) all.size else all.count { it.list == (i == 1) }}", i == kind) { kind = i; draw() }) else kind = 0
        if (l.isEmpty()) { box.addView(vbox(a).apply { gravity = Gravity.CENTER_HORIZONTAL; setPadding(Ui.dp(a, 30), Ui.dp(a, 90), Ui.dp(a, 30), 0); addView(IconView(a, if (q.isNotEmpty()) "search" else "edit", Ui.muted, 42), LinearLayout.LayoutParams(Ui.dp(a, 42), Ui.dp(a, 42))); addView(Ui.label(a, if (bin) "No deleted notes" else if (q.isNotEmpty()) "Nothing found" else "Your notes and lists", 18f, Ui.text, true).apply { typeface = Ui.head; setPadding(0, Ui.dp(a, 16), 0, Ui.dp(a, 7)) }); if (!bin && q.isEmpty()) addView(Ui.label(a, "Touch + to write the first one.", 14f, Ui.muted)) }, LinearLayout.LayoutParams(-1, -2)); return }
        val pins = l.filter { it.pin }; if (pins.isNotEmpty() && !bin) { box.addView(head("On top")); wall(pins); val rest = l.filter { !it.pin }; if (rest.isNotEmpty()) { box.addView(head("All others")); wall(rest) } } else wall(l) }
    private fun head(t: String) = Ui.label(a, t, 13f, Ui.muted, true).apply { setPadding(Ui.dp(a, 8), Ui.dp(a, 12), 0, Ui.dp(a, 5)) }
    /** two columns, each card as tall as its note */
    private fun wall(l: List<Note>) { val c = listOf(vbox(a), vbox(a)); val tall = intArrayOf(0, 0); box.addView(LinearLayout(a).apply { for (x in c) addView(x, LinearLayout.LayoutParams(0, -2, 1f)) }, LinearLayout.LayoutParams(-1, -2)); for (n in l) { val k = if (tall[1] < tall[0]) 1 else 0; tall[k] += 5 + n.lines.filter { it.text.isNotBlank() }.take(6).sumOf { 1 + it.text.length.coerceAtMost(120) / 24 }.coerceAtMost(9) + n.title.length / 18; c[k].addView(card(n)) } }
    private fun card(n: Note): View = vbox(a).apply { val p = Ui.dp(a, 17); setPadding(p, p, p, Ui.dp(a, 14)); background = paper(a, n.col, 26); val g = Ui.dp(a, 5); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(g, g, g, g) }; isFocusable = true; Ui.pressable(this); val full = n.lines.filter { it.text.isNotBlank() }
        if (n.title.isNotBlank()) addView(Ui.label(a, n.title.trim(), 16.5f, Ui.text, true).apply { typeface = Ui.head; maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; setLineSpacing(0f, 1.08f); setPadding(0, 0, 0, Ui.dp(a, 10)) })
        if (n.list) { val s = full.sortedBy { it.done }; for (x in s.take(6)) addView(hbox(a).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 4)); addView(Tick(a, x.done), LinearLayout.LayoutParams(Ui.dp(a, 16), Ui.dp(a, 16)).apply { marginEnd = Ui.dp(a, 9) }); addView(Ui.label(a, x.text, 13.5f, if (x.done) Ui.muted else Ui.text).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; if (x.done) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG }, LinearLayout.LayoutParams(0, -2, 1f)) }); if (s.size > 6) addView(Ui.label(a, "and ${s.size - 6} more", 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 5), 0, 0) })
            if (full.isNotEmpty()) addView(bar(a, full.count { it.done }.toFloat() / full.size), LinearLayout.LayoutParams(-1, Ui.dp(a, 4)).apply { topMargin = Ui.dp(a, 13) }) }
        else addView(Ui.label(a, full.joinToString("\n") { it.text }, 13.5f, if (n.title.isBlank()) Ui.text else Ui.muted).apply { maxLines = 8; ellipsize = android.text.TextUtils.TruncateAt.END; setLineSpacing(0f, 1.22f) })
        addView(Ui.label(a, said(n.changed) + if (n.list && full.isNotEmpty()) "  ·  ${full.count { it.done }} of ${full.size}" else "", 11.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 11), 0, 0) })
        setOnClickListener { if (bin) Sheet(a, n.name).apply { row("restore", "Bring back") { n.binned = 0; keep(); draw() }; row("trash", "Delete for good", "", Ui.bad) { Sheet(a, "Delete this note for good?").apply { buttons("Delete", true) { book.all().remove(n); keep(); draw(); true } }.show() } }.show() else a.open("", NotePage(a, n, private)) }
        if (!bin) setOnLongClickListener { noteMenu(a, n, private) { draw() }; true } }
    private fun keep() = book.later { if (!it) a.toast("The note could not be saved") }
}

fun noteMenu(a: MainActivity, n: Note, private: Boolean, again: () -> Unit) { val b = Notes.book(private); fun keep() = b.later { if (!it) a.toast("The note could not be saved") }
    Sheet(a, n.name).apply { row(if (n.pin) "heart" else "hearton", if (n.pin) "Take off the top" else "Keep on top") { n.pin = !n.pin; keep(); again() }; row("clone", "Copy the text") { copyText(a, n.words()) }; row("send", "Share as text") { if (private) shareText(a, n.words()) else { val f = try { File(a.cacheDir, "note").apply { mkdirs() }.let { File(it, Safe.cleanName(n.name).ifEmpty { "Note" }.take(60) + ".txt") }.apply { writeText(n.words()) } } catch (_: Exception) { null }; Near.choose(a, listOfNotNull(f)) { shareText(a, n.words()) } } }
        row("plus", "Make a copy of it") { b.all().add(Note.of(n.json().put("id", System.currentTimeMillis()).put("changed", System.currentTimeMillis()))); keep(); again() }
        row("lock", if (private) "Take out of Private" else "Move to Private") { Act.ready(a) { Lock.guard(a) { Notes.line.execute { val to = Notes.book(!private); val ok = try { Safe.openPrivate(); true } catch (_: Exception) { false } && run { to.all().add(n); to.save().also { if (!it) to.all().remove(n) } }; if (ok) { b.all().remove(n); b.save() }; ui { a.toast(if (ok) (if (private) "Back in Notes" else "Only in Private now") else "It could not be moved"); again() } } } } }
        row("trash", "Delete", "It stays in Deleted notes", Ui.bad) { askDelete(a, "Delete ${n.name}?", "It goes to Deleted notes, and can come back from there.") { n.binned = System.currentTimeMillis(); keep(); again() } } }.show() }
