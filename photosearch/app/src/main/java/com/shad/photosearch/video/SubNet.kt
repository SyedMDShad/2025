package com.shad.photosearch

import android.app.Activity
import android.net.Uri
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** Looks for the words of a film on the internet: Cinemeta knows the films, OpenSubtitles has the words. Both open to everybody, without an account. */
object SubNet {
    class Hit(val id: String, val name: String, val year: String, val series: Boolean); class Words(val lang: String, val url: String, val count: Int)
    private const val FILMS = "https://v3-cinemeta.strem.io/catalog/"; private const val WORDS = "https://opensubtitles-v3.strem.io/subtitles/"
    private fun get(u: String, most: Int = 4_000_000): ByteArray { var at = u; for (hop in 0..4) { val c = URL(at).openConnection() as HttpURLConnection; c.connectTimeout = 15_000; c.readTimeout = 30_000; c.instanceFollowRedirects = false; c.setRequestProperty("User-Agent", "Gallery/1"); val k = c.responseCode; if (k in 300..399) { at = URL(URL(at), c.getHeaderField("Location") ?: error("no address")).toString(); c.disconnect(); if (!at.startsWith("https://")) error("not safe"); continue }; if (k != 200) { c.disconnect(); error("answer $k") }
            return c.inputStream.use { i -> val o = ByteArrayOutputStream(); val b = ByteArray(16384); while (o.size() < most) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n) }; o.toByteArray() } }; error("too many turns") }
    fun hits(json: String, series: Boolean): List<Hit> { val a = JSONObject(json).optJSONArray("metas") ?: JSONArray(); return (0 until a.length()).mapNotNull { i -> val o = a.getJSONObject(i); val id = o.optString("imdb_id").ifEmpty { o.optString("id") }; if (!id.startsWith("tt")) null else Hit(id, o.optString("name"), o.optString("releaseInfo").ifEmpty { o.optString("year") }, series) } }
    fun find(n: String, series: Boolean?): List<Hit> { val q = java.net.URLEncoder.encode(n, "UTF-8").replace("+", "%20"); val out = ArrayList<Hit>(); var wrong: Exception? = null; for (s in if (series == null) listOf(false, true) else listOf(series)) try { out += hits(String(get("$FILMS${if (s) "series" else "movie"}/top/search=$q.json")), s).take(12) } catch (e: Exception) { wrong = e }; if (out.isEmpty() && wrong != null) throw wrong; return out }
    /** the best one of each language */
    fun words(json: String): List<Words> { val a = JSONObject(json).optJSONArray("subtitles") ?: JSONArray(); val by = LinkedHashMap<String, ArrayList<String>>(); for (i in 0 until a.length()) { val o = a.getJSONObject(i); val u = o.optString("url"); if (u.startsWith("https://")) by.getOrPut(o.optString("lang")) { ArrayList() } += u }; val first = listOf("ben", "eng", "hin", "ara", "urd"); return by.flatMap { (l, u) -> u.take(6).mapIndexed { i, x -> Words(l, x, i + 1) } }.sortedWith(compareBy<Words> { w -> first.indexOf(w.lang).let { if (it < 0) 99 else it } }.thenBy { lang(it.lang) }.thenBy { it.count }) }
    fun words(h: Hit, season: Int, part: Int) = words(String(get(WORDS + (if (h.series) "series/${h.id}:$season:$part" else "movie/${h.id}") + ".json")))
    fun fetch(w: Words): String { val (_, b) = Subs.unpack(get(w.url)) ?: error("nothing in it"); val s = Subs.decode(b); if (Subs.read(s).isEmpty()) error("no words in it"); return s }
    fun lang(k: String): String = when (k) { "pob" -> "Portuguese (Brazil)"; "zht" -> "Chinese (traditional)"; "zhe", "zhc" -> "Chinese"; "scc" -> "Serbian"; "" -> "Other"; else -> Locale(k).getDisplayLanguage(Locale.ENGLISH).ifEmpty { k }.replaceFirstChar { it.uppercase() } }

    /** the page for it: name, film, language; [then] gets the words and a name for them */
    fun open(a: Activity, file: String, then: (String, String) -> Unit) { val g = FilmName.of(file); val s = Sheet(a, "Find subtitles online", "Write the name of the film if it is not right."); val f = edit(a, "Name of the film", g.name); val se = small(a, "Season", g.season); val ep = small(a, "Part", g.part); val out = vbox(a); var turn = 0
        fun say(t: String) { out.removeAllViews(); out.addView(Ui.label(a, t, 14f, Ui.muted).apply { setLineSpacing(0f, 1.2f); setPadding(0, Ui.dp(a, 12), 0, Ui.dp(a, 12)) }) }
        fun web() = out.addView(linkRow(a, "search", "Search in the browser", "Download the file there, then Choose a file here") { val q = f.text.toString().trim(); try { a.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode("$q ${if (g.year > 0) g.year else ""} subtitles")))) } catch (_: Exception) { } })
        fun <T> run(work: () -> T, done: (T) -> Unit) { val t = ++turn; bg { val r = try { Result.success(work()) } catch (e: Throwable) { android.util.Log.w("SyedGallery", "subtitles", e); Result.failure(e) }; ui { if (t == turn && s.d.isShowing) r.fold({ done(it) }, { say("The site did not answer. Check the internet and try again."); web() }) } } }
        fun pick(h: Hit) { val p = ep.text.toString().toIntOrNull() ?: 0; val k = se.text.toString().toIntOrNull() ?: 1; if (h.series && p < 1) { a.runOnUiThread { android.widget.Toast.makeText(a, "Write the season and the part first", android.widget.Toast.LENGTH_SHORT).show() }; return }; say("Looking for subtitles of ${h.name}…"); run({ words(h, maxOf(1, k), p) }) { l -> if (l.isEmpty()) { say("Nobody has made subtitles for this one yet."); web(); return@run }; out.removeAllViews(); out.addView(Ui.label(a, h.name + if (h.series) ", season $k, part $p" else if (h.year.isEmpty()) "" else ", ${h.year}", 14f, Ui.muted).apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 4)) }); val best = l.groupBy { it.lang }
                for ((n, x) in best.entries.take(60)) { out.addView(linkRow(a, "words", lang(n), if (x.size == 1) "1 file" else "${x.size} files, the best first") { if (x.size == 1) take(a, s, x[0], h, then) else { val q = Sheet(a, lang(n), "If the words come too early or too late, try the next one."); for (w in x) q.row("words", "File ${w.count}") { take(a, s, w, h, then) }; q.show() } }) } } }
        fun go() { val q = f.text.toString().trim(); if (q.isEmpty()) return; say("Looking for the film…"); val series = if (ep.text.isNotBlank() && ep.text.toString() != "0") true else null; run({ find(q, series) }) { l -> if (l.isEmpty()) { say("No film with this name. Try fewer words."); web(); return@run }; out.removeAllViews(); val sure = l.filter { it.name.equals(q, true) && (g.year == 0 || it.year.startsWith(g.year.toString())) }; if (sure.size == 1 && g.year > 0 || sure.size == 1 && l.size == 1) { pick(sure[0]); return@run }
                for (h in (sure + l).distinctBy { it.id }) out.addView(linkRow(a, "video", h.name, listOf(h.year, if (h.series) "Series" else "Film").filter { it.isNotEmpty() }.joinToString("  ·  ")) { pick(h) }); web() } }
        s.box.addView(f); s.box.addView(hbox(a).apply { addView(se); addView(ep); addView(Ui.button(a, "Search") { hide(a, f); go() }.apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1.3f) }) }); s.box.addView(out); f.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH; f.setOnEditorActionListener { _, _, _ -> hide(a, f); go(); true }; s.show(); go() }
    private fun hide(a: Activity, v: View) = a.getSystemService(android.view.inputmethod.InputMethodManager::class.java).hideSoftInputFromWindow(v.windowToken, 0)
    private fun small(a: Activity, hint: String, v: Int) = edit(a, hint, if (v > 0) v.toString() else "").apply { inputType = android.text.InputType.TYPE_CLASS_NUMBER; layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(a, 8) } }
    private fun take(a: Activity, s: Sheet, w: Words, h: Hit, then: (String, String) -> Unit) { android.widget.Toast.makeText(a, "Getting the subtitles…", android.widget.Toast.LENGTH_SHORT).show(); bg { val t = try { fetch(w) } catch (e: Throwable) { android.util.Log.w("SyedGallery", "subtitle file", e); null }; ui { if (t == null) android.widget.Toast.makeText(a, "This file could not be loaded. Try another one.", android.widget.Toast.LENGTH_LONG).show() else { s.close(); then(t, "${h.name} ${lang(w.lang)}.srt") } } } }
}
