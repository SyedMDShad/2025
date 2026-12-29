package com.shad.photosearch

import android.content.Context
import android.net.Uri
import com.shad.syed.core.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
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
