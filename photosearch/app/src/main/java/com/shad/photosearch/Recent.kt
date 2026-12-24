package com.shad.photosearch

import android.content.Context
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar

/** What came into the gallery last, whatever month it was taken in: new pictures, and all that came back from Private or from the bin. */
object Recent {
    const val NEW = 0; const val UNHIDDEN = 1; const val BACK = 2; private const val KEEP = 30L * 24 * 3600 * 1000
    private var app: Context? = null; private var book: HashMap<String, Pair<Long, Int>>? = null
    private fun file(c: Context) = File(c.filesDir, "recent.json")
    fun init(c: Context) { app = c.applicationContext }
    @Synchronized private fun read(): HashMap<String, Pair<Long, Int>> { book?.let { return it }; val o = HashMap<String, Pair<Long, Int>>(); try { val c = app; if (c != null && file(c).isFile) { val j = JSONObject(file(c).readText()); val old = System.currentTimeMillis() - KEEP; for (k in j.keys()) { val a = j.getJSONArray(k); if (a.getLong(0) > old) o[k] = a.getLong(0) to a.getInt(1) } } } catch (_: Exception) { }; book = o; return o }
    /** [keys]: paths of files, or "id:7" for a picture that keeps its number */
    @Synchronized fun note(c: Context, keys: List<String>, kind: Int, at: Long = System.currentTimeMillis()) { if (keys.isEmpty()) return; init(c); val b = read(); for (k in keys) b[k] = at to kind; try { val j = JSONObject(); for ((k, v) in b) j.put(k, JSONArray().put(v.first).put(v.second)); val t = File(c.filesDir, "recent.tmp"); t.writeText(j.toString()); t.renameTo(file(c)) } catch (_: Exception) { } }
    /** when it came in, and how */
    @Synchronized fun of(m: Media): Pair<Long, Int> { val b = read(); val n = m.added * 1000; val x = b[m.path] ?: b["id:${m.id}"] ?: return n to NEW; return if (n > x.first + 120_000 && x.second != UNHIDDEN) n to NEW else x }
    private fun day(t: Long, c: Calendar): Long { c.timeInMillis = t; return c.get(Calendar.YEAR) * 1000L + c.get(Calendar.DAY_OF_YEAR) }
    fun list(all: List<Media>): List<Media> { val old = System.currentTimeMillis() - KEEP; val c = Calendar.getInstance(); class R(val m: Media, val t: Long, val k: Int, val d: Long)
        return all.mapNotNull { m -> val (t, k) = of(m); if (t < old) null else R(m, t, k, day(t, c)) }.sortedWith(compareByDescending<R> { it.d }.thenBy { if (it.k == NEW) 1 else 0 }.thenByDescending { it.t }.thenByDescending { it.m.taken }).map { it.m } }
    /** other files that came back from Private: newest first */
    @Synchronized fun files(): List<File> = read().filter { it.value.second == UNHIDDEN && Docs.kind(File(it.key)) != 0 }.entries.sortedByDescending { it.value.first }.map { File(it.key) }.filter { it.isFile }
    fun word(k: Int) = when (k) { UNHIDDEN -> "Unhidden "; BACK -> "Brought back "; else -> "" }
}

class RecentPage private constructor(a: MainActivity, private val top: LinearLayout) : GridPage(a, "Recent", true, top) {
    constructor(a: MainActivity) : this(a, vbox(a))
    override val tag = "recent"; override val spot = "recent"; override val ordered = false; override val nothing = "Nothing came in during the last 30 days"
    init { grid.stamp = { m -> val (t, k) = Recent.of(m); t to Recent.word(k) } }
    override fun list() = Lib.album("recent")?.items ?: emptyList()
    override fun todos() = normal(a) { grid.choose(false) }
    override fun more(box: LinearLayout) { box.addView(NamedBtn(a, "select", "Select") { grid.choose(true) }) }
    override fun start() { files(); super.start() }
    private fun files() { bg { val f = Recent.files(); ui { top.removeAllViews(); if (f.isNotEmpty()) top.addView(Ui.card(a).apply { val q = Ui.dp(a, 16); setPadding(q, Ui.dp(a, 8), q, Ui.dp(a, 8)); addView(linkRow(a, "doc", n(f.size, "file") + " came back from Private", f.take(3).joinToString(", ") { it.name }) { Sheet(a, "Files from Private").apply { if (f.size > 1) row("send", "Share all of them") { shareFiles(a, f) }; for (x in f.take(200)) row(if (Docs.kind(x) == Docs.PDF) "print" else "doc", x.name, Tools.size(x.length())) { FileActivity.open(a, x) } }.show() }) }) } } }
}
fun shareFiles(a: android.app.Activity, l: List<File>) = Near.choose(a, l) { shareOther(a, l) }
private fun shareOther(a: android.app.Activity, l: List<File>) { try { val u = ArrayList(l.take(500).map { Docs.uri(a, it) }); a.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, u).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) } catch (_: Exception) { android.widget.Toast.makeText(a, "No app can take them", android.widget.Toast.LENGTH_SHORT).show() } }
