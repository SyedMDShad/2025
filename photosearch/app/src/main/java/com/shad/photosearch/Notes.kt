package com.shad.photosearch

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Editable
import android.text.InputType
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Line(var text: String, var done: Boolean = false)
/** One note: either running text or a list whose lines can be ticked. */
class Note(val id: Long, var title: String = "", var list: Boolean = false, val lines: ArrayList<Line> = arrayListOf(Line("")), var col: Int = 0, var pin: Boolean = false, var made: Long = System.currentTimeMillis(), var changed: Long = made, var binned: Long = 0) {
    val empty get() = title.isBlank() && lines.all { it.text.isBlank() }
    val name get() = title.ifBlank { lines.firstOrNull { it.text.isNotBlank() }?.text?.lineSequence()?.firstOrNull { it.isNotBlank() }?.take(60) ?: "Note" }
    fun words(marks: Boolean = true) = (if (title.isBlank()) "" else title.trim() + "\n") + lines.filter { it.text.isNotBlank() }.joinToString("\n") { (if (list && marks) (if (it.done) "☑ " else "☐ ") else "") + it.text }
    fun json(): JSONObject = JSONObject().put("id", id).put("title", title).put("list", list).put("col", col).put("pin", pin).put("made", made).put("changed", changed).put("binned", binned).put("lines", JSONArray().apply { for (l in lines) put(JSONObject().put("t", l.text).put("d", l.done)) })
    companion object { fun of(o: JSONObject) = Note(o.getLong("id"), o.optString("title"), o.optBoolean("list"), ArrayList<Line>().apply { val a = o.optJSONArray("lines") ?: JSONArray(); for (i in 0 until a.length()) a.getJSONObject(i).let { add(Line(it.optString("t"), it.optBoolean("d"))) }; if (isEmpty()) add(Line("")) }, o.optInt("col"), o.optBoolean("pin"), o.optLong("made"), o.optLong("changed"), o.optLong("binned")) }
}

/**
 * The notes, in one small file that is written new and then put in the place of the old one. A second copy lies in Documents,
 * so the notes are still there when the app was removed and comes back. Private notes lie only in the private folder.
 */
class NoteBook(private val file: () -> File, private val copy: () -> File?) {
    private var l: ArrayList<Note>? = null
    private fun read(f: File?): ArrayList<Note>? = try { if (f == null || !f.isFile) null else { val a = JSONArray(f.readText()); ArrayList<Note>().apply { for (i in 0 until a.length()) add(Note.of(a.getJSONObject(i))) } } } catch (_: Exception) { null }
    private var first = false; private var asked = false
    /** what is there; notes that cannot be read are put aside, never written over. After a new installation the copy is taken in as soon as it may be read. */
    @Synchronized fun all(): ArrayList<Note> { val x = l ?: run { val f = file(); val r = read(f); if (r == null) { first = true; if (f.isFile && f.length() > 0) f.copyTo(File(f.parentFile, f.name + ".unread-" + System.currentTimeMillis())) }; (r ?: ArrayList()).also { l = it } }
        if (first && !asked) { val c = try { copy() } catch (_: Exception) { null }; if (c != null) { asked = true; read(c)?.let { old -> x += old.filter { o -> x.none { it.id == o.id } } } } }; return x }
    private fun text(): String = JSONArray().apply { for (n in all()) if (!n.empty) put(n.json()) }.toString()
    @Synchronized private fun write(s: String): Boolean = try { put(file(), s); try { copy()?.let { put(it, s) } } catch (_: Exception) { }; true } catch (_: Exception) { false }
    fun save() = write(text())
    /** the words are taken now, the file is written a moment later, in order */
    fun later(end: (Boolean) -> Unit = {}) { val s = text(); Notes.line.execute { val ok = write(s); ui { end(ok) } } }
    private fun put(f: File, s: String) { f.parentFile?.mkdirs(); val t = File(f.parentFile, f.name + ".new"); FileOutputStream(t).use { it.write(s.toByteArray()); it.fd.sync() }; if (!t.renameTo(f)) error("not written") }
    val live get() = all().filter { it.binned == 0L && !it.empty }.sortedWith(compareByDescending<Note> { it.pin }.thenByDescending { it.changed })
    val bin get() = all().filter { it.binned > 0 && !it.empty }.sortedByDescending { it.binned }
}
object Notes {
    val line = java.util.concurrent.Executors.newSingleThreadExecutor()
    private lateinit var app: Context
    val open = NoteBook({ File(app.filesDir, "notes.json") }, { if (Safe.allowed()) File(Safe.storage, "Documents/Gallery/notes-copy.json") else null })
    val secret = NoteBook({ File(Safe.privateDir, "notes.json") }, { File(Safe.privateDir, "notes-copy.json") })
    fun init(c: Context) { app = c.applicationContext }
    fun book(private: Boolean) = if (private) secret else open
    private val L = intArrayOf(0xFFFFFDF7.toInt(), 0xFFFFF1B8.toInt(), 0xFFD9F2C4.toInt(), 0xFFD3E6FC.toInt(), 0xFFFFDACB.toInt(), 0xFFE6DBFB.toInt(), 0xFFF9D6E6.toInt()); private val D = intArrayOf(0xFF26241F.toInt(), 0xFF453A12.toInt(), 0xFF26401F.toInt(), 0xFF1B3553.toInt(), 0xFF552C1E.toInt(), 0xFF39295C.toInt(), 0xFF4F2239.toInt())
    val COLS = L.size
    fun fill(i: Int, dark: Boolean = Ui.dark) = (if (dark) D else L)[i.coerceIn(0, COLS - 1)]

    /** The whole note as one picture, however long it is. A very long list gets more columns, so the picture never becomes a thread. */
    fun picture(n: Note): Bitmap { val w = 1080; val m = 112f; val lines = n.lines.filter { it.text.isNotBlank() }; val ink = 0xFF1B1B18.toInt(); val soft = 0xFF77766E.toInt()
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 66f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD) }; val bp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 44f }; val dp = TextPaint(bp).apply { color = soft; isStrikeThruText = true }
        fun lay(s: String, p: TextPaint, wide: Float) = StaticLayout.Builder.obtain(s, 0, s.length, p, wide.toInt()).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.18f).setIncludePad(true).build()
        val left = if (n.list) 78f else 0f; val gap = if (n.list) 22f else 14f; val rows = lines.map { it to lay(it.text, if (n.list && it.done) dp else bp, w - 2 * m - left) }; val total = rows.sumOf { (it.second.height + gap).toDouble() }.toFloat()
        val cols = (total / 9000f).toInt() + 1; val tall = if (cols == 1) total else total / cols + rows.maxOf { it.second.height } + gap; val W = w * cols; val title = if (n.title.isBlank()) null else lay(n.title.trim(), tp, W - 2 * m); val top = m + (title?.let { it.height + 34f } ?: 0f)
        var x = 0; var y = 0f; val at = rows.map { (_, l) -> if (y + l.height > tall && x < cols - 1) { x++; y = 0f }; val p = x to y; y += l.height + gap; p }; val deep = at.indices.maxOfOrNull { at[it].second + rows[it].second.height } ?: 0f
        val b = Bitmap.createBitmap(W, maxOf(420, (top + deep + m + 56).toInt()), Bitmap.Config.ARGB_8888); val c = Canvas(b); val tint = if (n.col == 0) 0xFFE3E9F4.toInt() else fill(n.col, false); val sheet = Paint(Paint.ANTI_ALIAS_FLAG); sheet.shader = android.graphics.LinearGradient(0f, 0f, W.toFloat(), b.height.toFloat(), androidx.core.graphics.ColorUtils.blendARGB(tint, 0xFF000000.toInt(), 0.05f), tint, android.graphics.Shader.TileMode.CLAMP); c.drawPaint(sheet); sheet.shader = null; sheet.color = -1; sheet.setShadowLayer(36f, 0f, 12f, 0x22000000); c.drawRoundRect(RectF(48f, 48f, W - 48f, b.height - 48f), 52f, 52f, sheet); title?.let { c.save(); c.translate(m, m); it.draw(c); c.restore() }
        val q = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 4.5f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        for ((i, r) in rows.withIndex()) { val px = m + at[i].first * w; val py = top + at[i].second; if (n.list) { val s = 42f; val t = py + (r.second.getLineBottom(0) - s) / 2; val box = RectF(px, t, px + s, t + s); if (r.first.done) { q.style = Paint.Style.FILL; q.color = 0xFF2F7D46.toInt(); c.drawOval(box, q); q.style = Paint.Style.STROKE; q.color = -1; c.drawLine(px + 10, t + 21, px + 17, t + 29, q); c.drawLine(px + 17, t + 29, px + 31, t + 12, q) } else { q.style = Paint.Style.STROKE; q.color = 0xFFB4B7BE.toInt(); c.drawOval(box, q) } }
            c.save(); c.translate(px + left, py); r.second.draw(c); c.restore() }
        q.style = Paint.Style.FILL; q.color = soft; q.textSize = 28f; c.drawText(SimpleDateFormat("d MMMM yyyy", Locale.ENGLISH).format(Date(n.changed)), m, b.height - 92f, q); return b }
}

/** the paper of a note: its colour, softly fading; the plain one is a card of the app */
fun paper(c: Context, col: Int, radius: Int): android.graphics.drawable.GradientDrawable = if (col == 0) Ui.cardBg(c).apply { cornerRadius = Ui.dp(c, radius).toFloat() } else android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, intArrayOf(Notes.fill(col), androidx.core.graphics.ColorUtils.blendARGB(Notes.fill(col), if (Ui.dark) 0xFF16181D.toInt() else -1, 0.42f))).apply { cornerRadius = Ui.dp(c, radius).toFloat() }
/** a round tick, the same in the list, on the card and in the picture */
class Tick(c: Context, private var on: Boolean, private val col: Int = Ui.accent) : View(c) { private val p = Paint(Paint.ANTI_ALIAS_FLAG); private var k = if (on) 1f else 0f
    fun set(v: Boolean) { on = v; android.animation.ValueAnimator.ofFloat(k, if (v) 1f else 0f).apply { duration = 200; interpolator = android.view.animation.OvershootInterpolator(1.4f); addUpdateListener { k = it.animatedValue as Float; invalidate() } }.start() }
    override fun onDraw(cv: Canvas) { val w = minOf(width, height).toFloat(); val x = width / 2f; val y = height / 2f; val r = w / 2 - w * 0.06f; p.style = Paint.Style.STROKE; p.strokeWidth = w * 0.075f; p.color = if (k > 0.5f) col else (Ui.muted and 0xFFFFFF) or 0x99000000.toInt(); cv.drawCircle(x, y, r, p); if (k > 0) { p.style = Paint.Style.FILL; p.color = col; cv.drawCircle(x, y, r * k.coerceAtMost(1.08f), p); p.style = Paint.Style.STROKE; p.color = Ui.onFill; p.strokeWidth = w * 0.1f; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND; p.alpha = (k * 255).toInt().coerceIn(0, 255); val q = android.graphics.Path(); q.moveTo(x - w * 0.2f, y + w * 0.01f); q.lineTo(x - w * 0.05f, y + w * 0.16f); q.lineTo(x + w * 0.21f, y - w * 0.14f); cv.drawPath(q, p) } } }
/** how much of a list is done */
private fun bar(c: Context, part: Float): View = FrameLayout(c).apply { background = Ui.roundBg(c, if (Ui.dark) 0x26FFFFFF else 0x17000000, 99, 0); val f = View(c).apply { background = Ui.fillBg(c, 99) }; addView(f, FrameLayout.LayoutParams(0, -1)); addOnLayoutChangeListener { _, l, _, r, _, _, _, _, _ -> val w = ((r - l) * part.coerceIn(0f, 1f)).toInt(); if (f.layoutParams.width != w) post { f.layoutParams = FrameLayout.LayoutParams(w, -1) } } }
private fun said(t: Long): String { val now = System.currentTimeMillis(); val k = java.util.Calendar.getInstance(); k.timeInMillis = now; k.set(java.util.Calendar.HOUR_OF_DAY, 0); k.set(java.util.Calendar.MINUTE, 0); k.set(java.util.Calendar.SECOND, 0); val m = k.timeInMillis; return if (t >= m) "Today, " + SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date(t)) else if (t >= m - 86_400_000L) "Yesterday" else SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date(t)) }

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
/** the shopping list, two touches from the first page */
fun quickList(a: MainActivity) { fun go(n: Note) { a.open("", NotePage(a, n, false)) }
    val l = Notes.open.live.filter { it.list }; Sheet(a, "Shopping lists").apply {
        row("plus", "New list") { val n = Note(System.currentTimeMillis(), list = true); Notes.open.all().add(n); go(n) }
    for (n in l.take(6)) { val f = n.lines.filter { it.text.isNotBlank() }; row("select", n.name, "${f.count { it.done }} of ${f.size} done") { go(n) } }
    row("doc", "All notes and lists") { a.open("Notes", NotesPage(a)) } }.show() }
fun noteMenu(a: MainActivity, n: Note, private: Boolean, again: () -> Unit) { val b = Notes.book(private); fun keep() = b.later { if (!it) a.toast("The note could not be saved") }
    Sheet(a, n.name).apply { row(if (n.pin) "heart" else "hearton", if (n.pin) "Take off the top" else "Keep on top") { n.pin = !n.pin; keep(); again() }; row("clone", "Copy the text") { copyText(a, n.words()) }; row("send", "Share as text") { if (private) shareText(a, n.words()) else { val f = try { File(a.cacheDir, "note").apply { mkdirs() }.let { File(it, Safe.cleanName(n.name).ifEmpty { "Note" }.take(60) + ".txt") }.apply { writeText(n.words()) } } catch (_: Exception) { null }; Near.choose(a, listOfNotNull(f)) { shareText(a, n.words()) } } }
        row("plus", "Make a copy of it") { b.all().add(Note.of(n.json().put("id", System.currentTimeMillis()).put("changed", System.currentTimeMillis()))); keep(); again() }
        row("lock", if (private) "Take out of Private" else "Move to Private") { Act.ready(a) { Lock.guard(a) { Notes.line.execute { val to = Notes.book(!private); val ok = try { Safe.openPrivate(); true } catch (_: Exception) { false } && run { to.all().add(n); to.save().also { if (!it) to.all().remove(n) } }; if (ok) { b.all().remove(n); b.save() }; ui { a.toast(if (ok) (if (private) "Back in Notes" else "Only in Private now") else "It could not be moved"); again() } } } } }
        row("trash", "Delete", "It stays in Deleted notes", Ui.bad) { askDelete(a, "Delete ${n.name}?", "It goes to Deleted notes, and can come back from there.") { n.binned = System.currentTimeMillis(); keep(); again() } } }.show() }

class NotePage(private val a: MainActivity, private val n: Note, private val private: Boolean) : Screen, Hidden {
    override val secret get() = private; override val title = if (n.list) "List" else "Note"
    private val box = vbox(a); private val back = vbox(a); override val view: View = back; private val rows = vbox(a); private val book = Notes.book(private); private var gone = false
    private val later = Runnable { store() }
    private val meta = Ui.label(a, "", 12.5f, Ui.muted); private val part = FrameLayout(a)
    private val name = field("Title", n.title, 27f).apply { typeface = Ui.head; letterSpacing = -0.02f; setSingleLine(false); setHorizontallyScrolling(false); maxLines = 4; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; imeOptions = EditorInfo.IME_ACTION_NEXT; watch { n.title = it } }
    init { val s = scroll(a, box).apply { setPadding(Ui.dp(a, 24), Ui.dp(a, 2), Ui.dp(a, 24), Ui.dp(a, 30)); isFillViewport = true }; back.addView(s, LinearLayout.LayoutParams(-1, 0, 1f)); box.addView(name); box.addView(meta.apply { setPadding(0, 0, 0, Ui.dp(a, 14)) }); box.addView(part); box.addView(rows)
        back.addView(hbox(a).apply { background = Ui.roundBg(a, AppTheme.look?.let { Look.over(it.card1, it.bg1) } ?: Ui.bg1, 26, 0); elevation = Ui.dp(a, 6).toFloat(); val q = Ui.dp(a, 6); setPadding(q, q, q, q)
            fun b(icon: String, name: String, f: () -> Unit) = addView(vbox(a).apply { gravity = Gravity.CENTER; contentDescription = name; isFocusable = true; Ui.pressable(this); addView(IconView(a, icon, Ui.text, 21), LinearLayout.LayoutParams(Ui.dp(a, 21), Ui.dp(a, 21))); addView(Ui.label(a, name, 11.5f, Ui.muted, true).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 5), 0, 0) }); setOnClickListener { f() } }, LinearLayout.LayoutParams(0, Ui.dp(a, 54), 1f))
            b("wall", "Colour") { colours() }; b(if (n.list) "doc" else "select", if (n.list) "As text" else "As list") { turn() }; b("image", "To picture") { picture() }; b("dots", "More") { more() } }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(Ui.dp(a, 16), Ui.dp(a, 6), Ui.dp(a, 16), a.bottomInset + Ui.dp(a, 12)) }); draw() }
    private fun colours() { a.hideKeys(); val s = Sheet(a, "Colour"); s.d.window?.setDimAmount(0.1f); val f = LinearLayout(a); fun put() { f.removeAllViews(); for (i in 0 until Notes.COLS) f.addView(FrameLayout(a).apply { background = Ui.roundBg(a, Notes.fill(i), 99, Ui.track); isFocusable = true; contentDescription = "Colour ${i + 1}"; if (i == n.col) addView(IconView(a, "check", Ui.text, 18), FrameLayout.LayoutParams(Ui.dp(a, 18), Ui.dp(a, 18), Gravity.CENTER)); setOnClickListener { n.col = i; tint(); touched(); put() } }, LinearLayout.LayoutParams(0, Ui.dp(a, 42), 1f).apply { val g = Ui.dp(a, 4); setMargins(g, 0, g, 0) }) }
        put(); s.box.addView(f, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 12) }); s.show() }
    private fun tint() { back.background = if (n.col == 0) null else paper(a, n.col, 0) }
    private fun state() { val f = n.lines.filter { it.text.isNotBlank() }; meta.text = said(n.changed) + if (n.list && f.isNotEmpty()) "  ·  ${f.count { it.done }} of ${f.size} done" else ""; part.removeAllViews(); if (n.list && f.isNotEmpty()) part.addView(bar(a, f.count { it.done }.toFloat() / f.size), FrameLayout.LayoutParams(-1, Ui.dp(a, 5)).apply { bottomMargin = Ui.dp(a, 14) }) }
    private fun field(hint: String, t: String, z: Float) = EditText(a).apply { this.hint = hint; setText(t); textSize = z; setTextColor(Ui.text); setHintTextColor(Ui.muted); background = null; setPadding(0, Ui.dp(a, 9), 0, Ui.dp(a, 9)); setSingleLine(true) }
    private fun EditText.watch(f: (String) -> Unit) = addTextChangedListener(object : TextWatcher { override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun afterTextChanged(s: Editable?) { f(s.toString()); touched() } })
    private fun touched() { n.changed = System.currentTimeMillis(); mainHandler.removeCallbacks(later); mainHandler.postDelayed(later, 700) }
    private fun store() = book.later { if (!it) a.toast("The note could not be saved") }
    override fun start() { if (private && !Lock.openPrivate) { mainHandler.post { a.popTo(1) }; return }; if (gone) return; if (n.empty) { val e = if (n.list) (rows.getChildAt(0) as? LinearLayout)?.getChildAt(1) as? EditText else rows.getChildAt(0) as? EditText; e?.postDelayed({ e.requestFocus(); a.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(e, 0) }, 260) } }
    override fun stop() { mainHandler.removeCallbacks(later); store() }
    /** text becomes a list with one line each, and back; no word gets lost */
    private fun turn() { if (n.list) { val t = n.lines.joinToString("\n") { it.text }.trimEnd(); n.lines.clear(); n.lines += Line(t) } else { val t = n.lines.joinToString("\n") { it.text }.split("\n").filter { it.isNotBlank() }; n.lines.clear(); n.lines += t.map { Line(it) }; if (n.lines.isEmpty()) n.lines += Line("") }; n.list = !n.list; touched(); store(); if (a.page === this) { a.pop(); a.open("", NotePage(a, n, private)) } }
    private fun more() = noteMenuPlus()
    private fun noteMenuPlus() { a.hideKeys(); if (n.list) Sheet(a, n.name).apply { row("restore", "Untick everything", "To use the list again") { n.lines.forEach { it.done = false }; touched(); draw() }; row("broom", "Remove what is ticked") { val was = n.lines.toList(); n.lines.removeAll { it.done }; if (n.lines.isEmpty()) n.lines += Line(""); touched(); draw(); undo { n.lines.clear(); n.lines += was; touched(); draw() } }; row("dots", "More") { noteMenu(a, n, private) { left() } } }.show() else noteMenu(a, n, private) { left() } }
    private fun left() { if (n.binned > 0 || n !in book.all()) { gone = true; if (a.page === this) a.pop() } }
    private fun undo(f: () -> Unit) { val s = Ui.button(a, "Undo", false) { f(); (it0?.parent as? android.view.ViewGroup)?.removeView(it0); it0 = null }; it0?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }; it0 = s; back.addView(s, 1, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL }); s.postDelayed({ if (it0 === s) { back.removeView(s); it0 = null } }, 6000) }
    private var it0: View? = null; private var closed = false
    private fun draw() { tint(); state(); rows.removeAllViews()
        if (!n.list) { rows.addView(field("Write here", n.lines.joinToString("\n") { it.text }, 17f).apply { setSingleLine(false); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; gravity = Gravity.TOP; minLines = 14; setLineSpacing(0f, 1.35f); watch { t -> n.lines.clear(); n.lines += Line(t) } }, LinearLayout.LayoutParams(-1, -2)); return }
        for (l in n.lines.filter { !it.done }) rows.addView(row(l)); rows.addView(hbox(a).apply { minimumHeight = Ui.dp(a, 48); isFocusable = true; Ui.pressable(this); addView(IconView(a, "plus", Ui.accent, 22), LinearLayout.LayoutParams(Ui.dp(a, 22), Ui.dp(a, 22)).apply { marginEnd = Ui.dp(a, 14); marginStart = Ui.dp(a, 3) }); addView(Ui.label(a, "Add a line", 15.5f, Ui.accent, true)); setOnClickListener { add(null, "") } })
        val d = n.lines.filter { it.done }; if (d.isNotEmpty()) { rows.addView(hbox(a).apply { minimumHeight = Ui.dp(a, 46); setPadding(0, Ui.dp(a, 12), 0, 0); isFocusable = true; Ui.pressable(this); addView(IconView(a, "chevron", Ui.muted, 15).apply { rotation = if (closed) 0f else 90f }, LinearLayout.LayoutParams(Ui.dp(a, 15), Ui.dp(a, 15)).apply { marginEnd = Ui.dp(a, 10) }); addView(Ui.label(a, "Done  ·  ${d.size}", 13.5f, Ui.muted, true)); setOnClickListener { closed = !closed; draw() } }); if (!closed) for (l in d) rows.addView(row(l)) } }
    /** a new line after [after], or at the end of the open ones */
    private fun add(after: Line?, t: String) { val x = Line(t); val i = if (after != null) n.lines.indexOf(after) + 1 else n.lines.indexOfLast { !it.done } + 1; n.lines.add(i.coerceIn(0, n.lines.size), x); touched(); draw(); focus(x, 0) }
    private fun focus(l: Line, at: Int) { val e = rows.findViewWithTag<EditText>(l) ?: return; e.requestFocus(); e.setSelection(at.coerceIn(0, e.length())); e.post { a.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(e, 0) } }
    private fun row(l: Line): View = hbox(a).apply { val e = field("", l.text, 16.5f); val tick = Tick(a, l.done).apply { val q = Ui.dp(a, 4); setPadding(q, q, q, q); contentDescription = if (l.done) "Done" else "Not done"; isFocusable = true; setOnClickListener { l.done = !l.done; set(l.done); performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); touched(); postDelayed({ if (!gone) draw() }, 240) } }
        minimumHeight = Ui.dp(a, 50); addView(tick, LinearLayout.LayoutParams(Ui.dp(a, 28), Ui.dp(a, 46)).apply { marginEnd = Ui.dp(a, 13) }); addView(e, LinearLayout.LayoutParams(0, -2, 1f)); addView(FrameLayout(a).apply { contentDescription = "Remove this line"; addView(IconView(a, "close", Ui.muted, 13), FrameLayout.LayoutParams(Ui.dp(a, 13), Ui.dp(a, 13), Gravity.CENTER)); setOnClickListener { n.lines.remove(l); if (n.lines.isEmpty()) n.lines += Line(""); touched(); draw() } }, LinearLayout.LayoutParams(Ui.dp(a, 36), Ui.dp(a, 46)))
        e.tag = l; e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; e.maxLines = 6; e.setHorizontallyScrolling(false); e.imeOptions = EditorInfo.IME_ACTION_NEXT; if (l.done) { e.paintFlags = e.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG; e.setTextColor(Ui.muted) }
        // a pasted list becomes several lines at once
        e.watch { t -> if ('\n' in t) { val p = t.split("\n").filter { it.isNotBlank() }; l.text = p.firstOrNull() ?: ""; val i = n.lines.indexOf(l); n.lines.addAll(i + 1, p.drop(1).map { Line(it) }); e.post { draw(); focus(n.lines[(i + maxOf(0, p.size - 1)).coerceAtMost(n.lines.size - 1)], 999) } } else l.text = t }
        e.setOnEditorActionListener { _, _, ev -> if (ev == null || ev.action == KeyEvent.ACTION_DOWN) { val at = e.selectionStart.coerceIn(0, l.text.length); val rest = l.text.substring(at); l.text = l.text.substring(0, at); add(l, rest) }; true }
        e.setOnKeyListener { _, k, ev -> if (k == KeyEvent.KEYCODE_DEL && ev.action == KeyEvent.ACTION_DOWN && e.selectionStart == 0 && e.selectionEnd == 0 && n.lines.indexOf(l) > 0) { val p = n.lines[n.lines.indexOf(l) - 1]; val z = p.text.length; p.text += l.text; n.lines.remove(l); touched(); draw(); focus(p, z); true } else false } }
    private fun picture() { a.hideKeys(); if (n.empty) { a.toast("Write something first"); return }; val app = a.applicationContext; val copy = Note.of(n.json()); a.toast("Saving…")
        bg { val b = try { Notes.picture(copy) } catch (_: Throwable) { null }; if (b == null) { ui { a.toast("The picture could not be made") }; return@bg }
            if (private) { val ok = try { Safe.keepPrivate(b, copy.name) } catch (_: Exception) { false }; ui { a.toast(if (ok) "Saved in Private" else "It could not be saved") }; return@bg }
            val u: Uri? = try { Tools.saveImage(app, b, "Note", true) } catch (_: Throwable) { null }; ui { if (u == null) a.toast("It could not be saved") else { Lib.load(app, true); Sheet(a, "Saved in your gallery").apply { row("image", "Open the picture") { a.startActivity(Intent(a, ViewerActivity::class.java).setData(u)) }; row("send", "Share the picture") { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) } }.show() } } } }
}
