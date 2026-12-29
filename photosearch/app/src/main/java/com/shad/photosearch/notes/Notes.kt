package com.shad.photosearch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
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
