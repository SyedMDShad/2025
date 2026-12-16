package bd.shad.islam

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/** A hadith book. The big ones are downloaded once inside the app and then work offline for good. */
data class HadithBook(
    val id: String, val name: String, val bangla: String, val langs: List<String>, val bundled: Boolean,
    val count: Int, val sizeMb: Int
)

val HadithBooks = listOf(
    HadithBook("bukhari", "Sahih al-Bukhari", "সহীহ বুখারী", listOf("ara", "ben", "eng"), false, 7589, 29),
    HadithBook("muslim", "Sahih Muslim", "সহীহ মুসলিম", listOf("ara", "ben", "eng"), false, 7563, 23),
    HadithBook("abudawud", "Sunan Abu Dawud", "সুনানে আবু দাউদ", listOf("ara", "ben", "eng"), false, 5274, 18),
    HadithBook("tirmidhi", "Jami at-Tirmidhi", "জামে আত-তিরমিযী", listOf("ara", "ben", "eng"), false, 3998, 17),
    HadithBook("nasai", "Sunan an-Nasai", "সুনানে নাসায়ী", listOf("ara", "ben", "eng"), false, 5765, 17),
    HadithBook("ibnmajah", "Sunan Ibn Majah", "সুনানে ইবনে মাজাহ", listOf("ara", "ben", "eng"), false, 4343, 13),
    HadithBook("malik", "Muwatta Malik", "মুয়াত্তা মালিক", listOf("ara", "ben", "eng"), false, 1858, 7),
    HadithBook("nawawi", "Forty Hadith of an-Nawawi", "চল্লিশ হাদীস (ইমাম নববী)", listOf("ara", "ben", "eng"), true, 42, 0),
    HadithBook("qudsi", "Forty Hadith Qudsi", "হাদীসে কুদসী (৪০টি)", listOf("ara", "eng"), true, 40, 0),
)

fun hadithBook(id: String) = HadithBooks.first { it.id == id }

data class HadithSection(val n: Int, val name: String, val count: Int)

data class HadithItem(
    val book: String, val number: String, val section: Int,
    val arabic: String, val bangla: String, val english: String, val grades: String
)

object HadithStore {
    private const val CDN = "https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/"
    private const val RAW = "https://raw.githubusercontent.com/fawazahmed0/hadith-api/1/editions/"

    private fun dir(ctx: Context, book: String) = File(ctx.filesDir, "hadith/$book")
    fun isReady(ctx: Context, book: String) = File(dir(ctx, book), "done").exists()

    /** Bundled books are turned into the offline format the first time they are opened. */
    fun prepareBundled(ctx: Context, book: HadithBook) {
        if (isReady(ctx, book.id)) return
        val d = dir(ctx, book.id).apply { deleteRecursively(); mkdirs() }
        for (lang in book.langs) ctx.assets.open("hadith/$lang-${book.id}.json").use { convert(it, d, lang, lang == "eng") }
        File(d, "done").writeText("1")
    }

    /** Downloads Arabic, Bangla and English, then stores them per chapter. Old files are only replaced when all worked. */
    fun download(ctx: Context, book: HadithBook, progress: (String) -> Unit) {
        val tmp = File(ctx.filesDir, "hadith/${book.id}.new").apply { deleteRecursively(); mkdirs() }
        val raw = File(ctx.cacheDir, "hadith-dl").apply { mkdirs() }
        book.langs.forEachIndexed { i, lang ->
            val name = "$lang-${book.id}"
            val label = when (lang) { "ara" -> "Arabic"; "ben" -> "Bangla"; else -> "English" }
            val f = File(raw, "$name.json")
            progress("Downloading $label (${i + 1} of ${book.langs.size})")
            var ok = false
            for (base in listOf(CDN, RAW)) {
                ok = runCatching { fetch(base + "$name.min.json", f) { mb -> progress("Downloading $label (${i + 1} of ${book.langs.size}) · %.1f MB".format(mb)) } }
                    .onFailure { Log.w(TAG, "hadith download failed from $base", it) }.isSuccess
                if (ok) break
            }
            if (!ok) { tmp.deleteRecursively(); error("download failed") }
            progress("Saving $label for offline use")
            f.inputStream().use { convert(it, tmp, lang, lang == "eng") }
            f.delete()
        }
        File(tmp, "done").writeText("1")
        val d = dir(ctx, book.id)
        d.deleteRecursively()
        if (!tmp.renameTo(d)) { tmp.copyRecursively(d, true); tmp.deleteRecursively() }
    }

    fun remove(ctx: Context, book: String) { dir(ctx, book).deleteRecursively() }

    fun sizeOnPhone(ctx: Context, book: String): Long = dir(ctx, book).walkBottomUp().filter { it.isFile }.sumOf { it.length() }

    private fun fetch(url: String, out: File, progress: (Double) -> Unit) {
        var u = url
        var c: HttpURLConnection
        var hops = 0
        while (true) {
            c = URL(u).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 20000; c.readTimeout = 60000
            c.setRequestProperty("User-Agent", "SYED-Islam")
            val code = c.responseCode
            if (code in 300..399 && hops < 5) { u = c.getHeaderField("Location"); c.disconnect(); hops++; continue }
            if (code != 200) { c.disconnect(); error("HTTP $code") }
            break
        }
        try {
            c.inputStream.use { input ->
                out.outputStream().buffered().use { o ->
                    val buf = ByteArray(64 * 1024); var done = 0L; var last = 0L
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        o.write(buf, 0, n); done += n
                        if (done - last > 512 * 1024) { last = done; progress(done / 1048576.0) }
                    }
                }
            }
        } finally { c.disconnect() }
        // A complete file ends with the closing brace; a cut-off download does not.
        val tail = out.inputStream().use { s -> s.skip(maxOf(0, out.length() - 64)); s.readBytes() }.toString(Charsets.UTF_8).trim()
        if (!tail.endsWith("}")) error("incomplete download")
    }

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\t", " ").replace("\r", "").replace("\n", "\\n")
    private fun unesc(s: String): String {
        if (!s.contains('\\')) return s
        val sb = StringBuilder(s.length); var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) { sb.append(if (s[i + 1] == 'n') '\n' else s[i + 1]); i += 2 } else { sb.append(c); i++ }
        }
        return sb.toString()
    }

    private fun numText(d: Double): String = if (d == Math.floor(d)) d.toLong().toString() else d.toString()

    /** Reads one edition file as a stream (some are 15 MB) and writes one small file per chapter. */
    private fun convert(input: InputStream, d: File, lang: String, writeIndex: Boolean) {
        val ld = File(d, lang).apply { mkdirs() }
        val writers = HashMap<Int, BufferedWriter>()
        val sectionNames = LinkedHashMap<Int, String>()
        val counts = HashMap<Int, Int>()
        val index = StringBuilder()
        JsonReader(InputStreamReader(input, Charsets.UTF_8)).use { r ->
            r.beginObject()
            while (r.hasNext()) {
                when (r.nextName()) {
                    "metadata" -> {
                        r.beginObject()
                        while (r.hasNext()) {
                            if (r.nextName() == "sections") {
                                r.beginObject()
                                while (r.hasNext()) {
                                    val k = r.nextName().toIntOrNull()
                                    val v = if (r.peek() == JsonToken.NULL) { r.nextNull(); "" } else r.nextString()
                                    if (k != null) sectionNames[k] = v
                                }
                                r.endObject()
                            } else r.skipValue()
                        }
                        r.endObject()
                    }
                    "hadiths" -> {
                        r.beginArray()
                        while (r.hasNext()) {
                            var num = 0.0; var text = ""; var sec = 0; val grades = ArrayList<String>()
                            r.beginObject()
                            while (r.hasNext()) {
                                when (r.nextName()) {
                                    "hadithnumber" -> num = r.nextDouble()
                                    "text" -> text = r.nextString()
                                    "grades" -> {
                                        r.beginArray()
                                        while (r.hasNext()) {
                                            var gn = ""; var gg = ""
                                            r.beginObject()
                                            while (r.hasNext()) when (r.nextName()) {
                                                "name" -> gn = r.nextString(); "grade" -> gg = r.nextString(); else -> r.skipValue()
                                            }
                                            r.endObject()
                                            if (gg.isNotBlank()) grades.add(if (gn.isBlank()) gg else "$gg ($gn)")
                                        }
                                        r.endArray()
                                    }
                                    "reference" -> {
                                        r.beginObject()
                                        while (r.hasNext()) if (r.nextName() == "book") sec = r.nextInt() else r.skipValue()
                                        r.endObject()
                                    }
                                    else -> r.skipValue()
                                }
                            }
                            r.endObject()
                            if (text.isBlank()) continue
                            val n = numText(num)
                            val w = writers.getOrPut(sec) { File(ld, "$sec.tsv").bufferedWriter() }
                            w.write(n); w.write("\t"); w.write(esc(grades.joinToString("; "))); w.write("\t"); w.write(esc(text.trim())); w.write("\n")
                            counts[sec] = (counts[sec] ?: 0) + 1
                            if (writeIndex) index.append(n).append('\t').append(sec).append('\n')
                        }
                        r.endArray()
                    }
                    else -> r.skipValue()
                }
            }
            r.endObject()
        }
        writers.values.forEach { it.close() }
        if (writeIndex) {
            File(d, "index.tsv").writeText(index.toString())
            val arr = JSONArray()
            counts.keys.sorted().forEach { k ->
                arr.put(JSONObject().put("n", k).put("name", sectionNames[k] ?: "").put("count", counts[k]))
            }
            File(d, "sections.json").writeText(arr.toString())
        }
    }

    fun sections(ctx: Context, book: String): List<HadithSection> {
        val f = File(dir(ctx, book), "sections.json")
        if (!f.exists()) return emptyList()
        val a = JSONArray(f.readText())
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            HadithSection(it.getInt("n"), it.getString("name").ifBlank { if (it.getInt("n") == 0) "Introduction" else "Chapter ${it.getInt("n")}" }, it.getInt("count"))
        }
    }

    private data class Row(val grades: String, val text: String)

    private fun readSection(ctx: Context, book: String, lang: String, sec: Int): Map<String, Row> {
        val f = File(dir(ctx, book), "$lang/$sec.tsv")
        if (!f.exists()) return emptyMap()
        val m = LinkedHashMap<String, Row>()
        f.forEachLine { line ->
            val p = line.split('\t', limit = 3)
            if (p.size == 3) m[p[0]] = Row(unesc(p[1]), unesc(p[2]))
        }
        return m
    }

    fun load(ctx: Context, book: String, sec: Int): List<HadithItem> {
        val ara = readSection(ctx, book, "ara", sec)
        val ben = readSection(ctx, book, "ben", sec)
        val eng = readSection(ctx, book, "eng", sec)
        val keys = LinkedHashSet<String>().apply { addAll(eng.keys); addAll(ben.keys); addAll(ara.keys) }
        return keys.sortedWith(compareBy({ it.toDoubleOrNull() ?: 0.0 })).map { k ->
            HadithItem(book, k, sec, ara[k]?.text ?: "", ben[k]?.text ?: "", eng[k]?.text ?: "",
                (eng[k]?.grades ?: "").ifBlank { ara[k]?.grades ?: "" })
        }
    }

    fun sectionOf(ctx: Context, book: String, number: String): Int? {
        val f = File(dir(ctx, book), "index.tsv")
        if (!f.exists()) return null
        f.useLines { lines -> lines.forEach { val p = it.split('\t'); if (p.size == 2 && p[0] == number) return p[1].toIntOrNull() } }
        return null
    }

    fun one(ctx: Context, book: String, number: String): HadithItem? {
        val sec = sectionOf(ctx, book, number) ?: return null
        return load(ctx, book, sec).firstOrNull { it.number == number }
    }

    /** Searches every downloaded book in Bangla and English (and Arabic without marks). */
    fun search(ctx: Context, q0: String, limit: Int = 200, onlyBook: String? = null): List<HadithItem> {
        val q = q0.trim()
        if (q.length < 2) return emptyList()
        val isArabic = q.any { it in '؀'..'ۿ' }
        val qa = if (isArabic) plainArabic(q) else ""
        val ql = q.lowercase()
        val out = ArrayList<HadithItem>()
        for (b in HadithBooks) {
            if (onlyBook != null && b.id != onlyBook) continue
            if (!isReady(ctx, b.id)) continue
            for (s in sections(ctx, b.id)) {
                val langs = if (isArabic) listOf("ara") else listOf("ben", "eng")
                val hitKeys = LinkedHashSet<String>()
                for (lang in langs) {
                    val f = File(dir(ctx, b.id), "$lang/${s.n}.tsv")
                    if (!f.exists()) continue
                    f.forEachLine { line ->
                        val p = line.split('\t', limit = 3)
                        if (p.size == 3) {
                            val t = p[2]
                            val hit = if (isArabic) plainArabic(t).contains(qa) else if (lang == "ben") t.contains(q) else t.lowercase().contains(ql)
                            if (hit) hitKeys.add(p[0])
                        }
                    }
                }
                if (hitKeys.isNotEmpty()) {
                    load(ctx, b.id, s.n).filter { it.number in hitKeys }.forEach { out.add(it); if (out.size >= limit) return out }
                }
            }
        }
        return out
    }
}
