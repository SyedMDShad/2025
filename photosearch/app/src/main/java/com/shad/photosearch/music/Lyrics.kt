package com.shad.photosearch

import android.app.Activity
import android.content.Context
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.*

/** The words of a song: from a file beside it, or from LRCLIB, which gives them freely to everybody. */
object Lyrics { class Row(val at: Long, val text: String)
    fun read(s: String): List<Row> { val out = ArrayList<Row>(); val t = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?\\]"); var shift = 0L; Regex("(?i)\\[offset:\\s*([+-]?\\d+)\\s*\\]").find(s)?.let { shift = it.groupValues[1].toLongOrNull() ?: 0 }; for (l in s.replace("\r", "").split('\n')) { val m = t.findAll(l).toList(); if (m.isEmpty()) continue; val w = l.substring(m.last().range.last + 1).replace(Regex("<\\d+:\\d+[.:]\\d+>"), "").trim(); for (x in m) { val (a, b, c) = x.destructured; out += Row((a.toLong() * 60 + b.toLong()) * 1000 + (if (c.isEmpty()) 0 else c.padEnd(3, '0').toLong()) - shift, w) } }
        return if (out.isEmpty()) s.split('\n').map { Row(-1, it.trim()) }.dropWhile { it.text.isEmpty() }.dropLastWhile { it.text.isEmpty() } else out.sortedBy { it.at } }
    private fun mine(c: Context, s: Song) = File(File(c.filesDir, "lyrics").apply { mkdirs() }, s.key + ".lrc")
    fun of(c: Context, s: Song): List<Row> = try { val f = listOf(mine(c, s), File(s.path.substringBeforeLast('.') + ".lrc"), File(s.path.substringBeforeLast('.') + ".txt")).firstOrNull { it.isFile && it.length() in 1..500_000 }; if (f == null) emptyList() else read(Subs.decode(f.readBytes())) } catch (_: Exception) { emptyList() }
    fun keep(c: Context, s: Song, t: String) = mine(c, s).writeText(t)
    class Hit(val name: String, val by: String, val dur: Int, val text: String, val timed: Boolean)
    fun hits(json: String): List<Hit> { val a = JSONArray(json); return (0 until a.length()).mapNotNull { i -> val o = a.getJSONObject(i); fun g(k: String) = if (o.isNull(k)) "" else o.optString(k)
            val y = g("syncedLyrics"); val t = y.ifBlank { g("plainLyrics") }; if (t.isBlank()) null else Hit(g("trackName"), g("artistName"), o.optDouble("duration", 0.0).toInt(), t, y.isNotBlank()) } }
    fun find(q: String): List<Hit> { val c = URL("https://lrclib.net/api/search?q=" + java.net.URLEncoder.encode(q, "UTF-8")).openConnection() as HttpURLConnection; c.connectTimeout = 15_000; c.readTimeout = 30_000; c.setRequestProperty("User-Agent", "Gallery/1"); try { if (c.responseCode != 200) error("answer ${c.responseCode}"); return hits(c.inputStream.bufferedReader().use { it.readText() }) } finally { c.disconnect() } }
    fun ask(a: Activity, s: Song, then: () -> Unit) { val sh = Sheet(a, "Find the words online"); val f = edit(a, "Song and singer", (s.name + " " + s.by).trim()); val out = vbox(a); fun say(t: String) { out.removeAllViews(); out.addView(Ui.label(a, t, 14f, Ui.muted).apply { setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 10)) }) }
        fun go() { val q = f.text.toString().trim(); if (q.isEmpty()) return; a.getSystemService(android.view.inputmethod.InputMethodManager::class.java).hideSoftInputFromWindow(f.windowToken, 0); say("Looking…"); bg { val l = try { find(q) } catch (e: Throwable) { android.util.Log.w("SyedGallery", "lyrics", e); null }; ui { if (l == null) say("The site did not answer. Check the internet and try again.") else if (l.isEmpty()) say("Nobody has written them down yet. Try fewer words.") else { out.removeAllViews(); for (h in l.sortedWith(compareBy<Hit> { abs(it.dur - s.dur / 1000) }.thenBy { if (it.timed) 0 else 1 }).take(25)) out.addView(linkRow(a, "words", h.name, listOf(h.by, Media.clock(h.dur * 1000L), if (h.timed) "moves with the song" else "").filter { it.isNotEmpty() }.joinToString("  ·  ")) { keep(a, s, h.text); sh.close(); then() }) } } } }
        sh.box.addView(f); sh.box.addView(Ui.button(a, "Search") { go() }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2) }); sh.box.addView(out); sh.show(); go() }
}
