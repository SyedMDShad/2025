package com.shad.photosearch

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale
import java.util.zip.ZipInputStream

/** The words of a film from a file of their own: SRT, VTT, ASS and SSA, in any writing, also packed in a ZIP. */
object Subs {
    class Line(val from: Long, val to: Long, val text: String)
    val ENDS = listOf("srt", "vtt", "ass", "ssa")
    fun isOne(n: String) = n.substringAfterLast('.', "").lowercase() in ENDS

    fun decode(b: ByteArray): String { fun has(vararg x: Int) = b.size >= x.size && x.indices.all { b[it].toInt() and 255 == x[it] }
        if (has(0xEF, 0xBB, 0xBF)) return String(b, 3, b.size - 3, Charsets.UTF_8); if (has(0xFF, 0xFE)) return String(b, 2, b.size - 2, Charsets.UTF_16LE); if (has(0xFE, 0xFF)) return String(b, 2, b.size - 2, Charsets.UTF_16BE)
        val m = minOf(b.size, 400); if (m > 8) { var even = 0; var odd = 0; for (i in 0 until m) if (b[i] == 0.toByte()) { if (i % 2 == 0) even++ else odd++ }; if (odd > m / 5) return String(b, Charsets.UTF_16LE); if (even > m / 5) return String(b, Charsets.UTF_16BE) }
        return try { Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString() } catch (_: Exception) { String(b, old(b)) } }
    /** an old file without a mark: Arabic letters lie close together in their own table */
    private fun old(b: ByteArray): Charset { val high = b.count { it < 0 }; val arab = b.count { val x = it.toInt() and 255; x in 0xC0..0xED && x != 0xD7 }; return try { Charset.forName(if (high > b.size / 4 && arab > high * 7 / 10) "windows-1256" else "windows-1252") } catch (_: Exception) { Charsets.ISO_8859_1 } }

    private val TIME = Regex("(?:(\\d{1,3}):)?(\\d{1,2}):(\\d{1,2})[.,](\\d{1,3})\\s*-->\\s*(?:(\\d{1,3}):)?(\\d{1,2}):(\\d{1,2})[.,](\\d{1,3})")
    private fun ms(h: String, m: String, s: String, f: String) = ((h.toLongOrNull() ?: 0) * 3600 + m.toLong() * 60 + s.toLong()) * 1000 + f.padEnd(3, '0').toLong()
    fun read(s: String): List<Line> { val t = s.replace("\r\n", "\n").replace('\r', '\n'); val l = if (Regex("(?m)^Dialogue:").containsMatchIn(t)) ass(t) else srt(t); return l.filter { it.to > it.from && it.text.isNotBlank() }.sortedBy { it.from } }
    private fun srt(t: String): List<Line> { val rows = t.split('\n'); val marks = rows.indices.filter { rows[it].contains("-->") && TIME.containsMatchIn(rows[it]) }; val out = ArrayList<Line>(); for ((k, i) in marks.withIndex()) { val g = TIME.find(rows[i])!!.groupValues; var end = if (k + 1 < marks.size) marks[k + 1] else rows.size
            // the number of the next one belongs to the next one
            if (k + 1 < marks.size && end - 1 > i && rows[end - 1].trim().toIntOrNull() != null && (end - 2 <= i || rows[end - 2].isBlank())) end--
            val w = rows.subList(i + 1, end).dropLastWhile { it.isBlank() }; val stop = w.indexOfFirst { it.isBlank() }; val a = ms(g[1], g[2], g[3], g[4]); val b = ms(g[5], g[6], g[7], g[8]); out += Line(a, b, clean((if (stop > 0 && w.drop(stop).any { it.startsWith("NOTE") || it.startsWith("STYLE") }) w.take(stop) else w.filter { it.isNotBlank() }).joinToString("\n"))) }; return out }
    private fun ass(t: String): List<Line> { var order = listOf("layer", "start", "end", "style", "name", "marginl", "marginr", "marginv", "effect", "text"); var events = false; val out = ArrayList<Line>()
        for (r in t.split('\n')) { val x = r.trim(); if (x.startsWith("[")) { events = x.equals("[Events]", true); continue }; if (events && x.startsWith("Format:")) { order = x.substring(7).split(',').map { it.trim().lowercase() }; continue }; if (!x.startsWith("Dialogue:")) continue
            val p = x.substring(9).split(",", limit = order.size); if (p.size < order.size) continue; fun at(n: String) = p.getOrNull(order.indexOf(n))?.trim() ?: ""
            val a = clock(at("start")) ?: continue; val b = clock(at("end")) ?: continue; val w = at("text"); if (Regex("\\{[^}]*\\\\p[1-9]").containsMatchIn(w)) continue; out += Line(a, b, clean(w.replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " "))) }
        return out.distinctBy { Triple(it.from, it.to, it.text) } }
    private fun clock(s: String): Long? { val g = Regex("(\\d+):(\\d{1,2}):(\\d{1,2})[.:](\\d{1,3})").matchEntire(s)?.groupValues ?: return null; return ms(g[1], g[2], g[3], g[4]) }
    private fun clean(s: String) = s.replace(Regex("\\{\\\\?[^}]*\\}"), "").replace(Regex("<(?!/?[ibuIBU]>)[^>]*>"), "").replace("&nbsp;", " ").trim()
    /** what is said at this moment, one under the other */
    fun at(l: List<Line>, t: Long): String { var a = 0; var b = l.size; while (a < b) { val m = (a + b) / 2; if (l[m].from <= t) a = m + 1 else b = m }; var out = ""; for (i in maxOf(0, a - 12) until a) if (l[i].to > t) out = if (out.isEmpty()) l[i].text else if (l[i].text == out) out else out + "\n" + l[i].text; return out }

    /** out of a ZIP the biggest file with words */
    fun unpack(b: ByteArray): Pair<String, ByteArray>? { if (b.size > 2 && b[0] == 0x1f.toByte() && b[1] == 0x8b.toByte()) return "words.srt" to java.util.zip.GZIPInputStream(ByteArrayInputStream(b)).use { limited(it) }
        if (b.size < 4 || b[0] != 'P'.code.toByte() || b[1] != 'K'.code.toByte()) return "" to b; var best: Pair<String, ByteArray>? = null; ZipInputStream(ByteArrayInputStream(b)).use { z -> var n = 0; while (n++ < 400) { val e = z.nextEntry ?: break; if (e.isDirectory || !isOne(e.name)) continue; val x = limited(z); if (x.size > (best?.second?.size ?: 0)) best = e.name.substringAfterLast('/') to x } }; return best }
    private fun limited(i: java.io.InputStream): ByteArray { val o = ByteArrayOutputStream(); val b = ByteArray(16384); while (o.size() < 12_000_000) { val k = i.read(b); if (k < 0) break; o.write(b, 0, k) }; return o.toByteArray() }

    /** files with words that lie beside the film, the one with its name first */
    fun beside(film: File): List<File> { val d = film.parentFile ?: return emptyList(); val base = film.nameWithoutExtension.lowercase(); val l = ArrayList<File>(); for (x in listOf(d) + (d.listFiles { f -> f.isDirectory && f.name.lowercase() in setOf("subs", "sub", "subtitles", "subtitle") } ?: emptyArray())) x.listFiles { f -> f.isFile && isOne(f.name) && f.length() < 12_000_000 }?.let { l += it }
        return l.sortedWith(compareBy<File> { if (it.name.lowercase().startsWith(base)) 0 else 1 }.thenBy { it.name.lowercase() }).take(60) }
    fun fits(film: File, f: File) = f.name.lowercase().startsWith(film.nameWithoutExtension.lowercase()) || (film.parentFile?.listFiles { x -> x.isFile && Docs.mime(x).startsWith("video") }?.size == 1 && f.parentFile == film.parentFile)
    fun open(c: Context, u: Uri): Pair<String, List<Line>>? { val b = c.contentResolver.openInputStream(u)?.use { limited(it) } ?: return null; val (_, x) = unpack(b) ?: return null; val s = decode(x); val l = read(s); return if (l.isEmpty()) null else s to l }
    fun open(f: File): List<Line> = read(decode(unpack(f.readBytes())?.second ?: ByteArray(0)))
    /** a place of the app's own for words that were chosen or fetched */
    fun keep(c: Context, key: String, name: String, s: String): File { val d = File(c.filesDir, "subs").apply { mkdirs() }; val f = File(d, key + "-" + name.replace(Regex("[^\\p{L}\\p{N}._ -]"), "").takeLast(60).ifBlank { "words" }.let { if (isOne(it)) it else "$it.srt" }); f.writeText(s); d.listFiles()?.sortedByDescending { it.lastModified() }?.drop(300)?.forEach { it.delete() }; return f }
}

/** What a file is probably called in the cinema: "The.Matrix.1999.1080p.mkv" is The Matrix, 1999. */
class FilmName(val name: String, val year: Int, val season: Int, val part: Int) { companion object {
    private val JUNK = Regex("(?i)\\b(2160p|1440p|1080p|1080i|720p|576p|480p|360p|4k|uhd|hdr10?|10bit|8bit|blu-?ray|bdrip|brrip|web-?dl|web-?rip|webrip|web|hdrip|dvdrip|dvdscr|hdtv|hdcam|hdts|camrip|x264|x265|h ?264|h ?265|hevc|avc|xvid|divx|aac\\d?|ac3|dts|ddp?5? ?1|dual audio|multi audio|hindi|bengali|bangla|english|tamil|telugu|dubbed|esubs?|msubs?|subbed|extended|unrated|remastered|proper|repack|amzn|nf|dsnp|hmax|yify|yts|rarbg|psa)\\b.*")
    fun of(file: String): FilmName { var s = file.substringBeforeLast('.', file).takeIf { file.substringAfterLast('.', "").length in 2..4 } ?: file; s = s.replace(Regex("(?i)^\\s*(www\\.)?[\\w-]+\\.(com|net|org|me|to|in|mx|lt|bd|info|cc)\\s*[-_ ]+"), "").replace(Regex("^\\s*\\[[^\\]]*\\]"), "").replace(Regex("[._]+"), " ")
        val e = Regex("(?i)\\bs(\\d{1,2}) ?e(\\d{1,3})\\b|\\b(\\d{1,2})x(\\d{2,3})\\b|\\bseason ?(\\d{1,2}).{0,4}episode ?(\\d{1,3})\\b").find(s); var se = 0; var ep = 0; if (e != null) { val g = e.groupValues.drop(1).filter { it.isNotEmpty() }; se = g[0].toInt(); ep = g[1].toInt() }
        val y = Regex("[(\\[]?\\b(19[2-9]\\d|20[0-4]\\d)\\b[)\\]]?").findAll(s).lastOrNull { it.range.first > 0 }; var n = s; if (e != null) n = n.substring(0, e.range.first); if (y != null && y.range.first < n.length) n = n.substring(0, y.range.first); n = n.replace(JUNK, "").replace(Regex("[\\[({].*$"), "").replace(Regex("\\s+"), " ").trim(' ', '-', '~')
        return FilmName(n.ifBlank { s.trim() }, y?.groupValues?.get(1)?.toInt() ?: 0, se, ep) } } }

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
