package bd.shad.fatwa

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * Searches each chosen website through public search engines (kept inside that website), then reads the
 * answer page itself. Nothing is copied in bulk: only what you open is kept on your phone.
 */
object Finder {

    data class SourceResult(val source: Source, val hits: List<Hit>, val failed: Boolean)

    private fun engines(q: String): List<Pair<String, String>> = listOf(
        "bing" to "https://www.bing.com/search?format=rss&count=30&setlang=bn&cc=BD&q=${Net.enc(q)}",
        "ddg" to "https://html.duckduckgo.com/html/?kl=bd-bn&q=${Net.enc(q)}",
        "mojeek" to "https://www.mojeek.com/search?q=${Net.enc(q)}"
    )

    private fun parse(engine: String, body: String): List<Parse.Raw> = when (engine) {
        "bing" -> Parse.bingRss(body)
        "ddg" -> Parse.ddgHtml(body)
        "mojeek" -> Parse.mojeekHtml(body)
        else -> Parse.bingHtml(body)
    }

    suspend fun searchSource(query: String, src: Source): SourceResult = withContext(Dispatchers.IO) {
        val q = "$query site:${src.siteFilter}"
        var anyAnswered = false
        for ((name, url) in engines(q)) {
            val body = runCatching { Net.get(url) }.onFailure { Net.log("search $name ${src.id} failed: ${it.message}") }.getOrNull() ?: continue
            if (Parse.isWall(body)) { Net.log("search $name ${src.id} wall"); continue }
            anyAnswered = true
            val hits = Parse.forSource(runCatching { parse(name, body) }.getOrDefault(emptyList()), src)
            Net.log("search $name ${src.id} ok: ${hits.size} hits")
            if (hits.isNotEmpty()) return@withContext SourceResult(src, hits, false)
        }
        // Last way: Bing's normal page in the hidden browser.
        val html = WebGrab.html("https://www.bing.com/search?setlang=bn&cc=BD&q=${Net.enc(q)}")
        if (html != null) {
            anyAnswered = true
            val hits = Parse.forSource(runCatching { Parse.bingHtml(html) }.getOrDefault(emptyList()), src)
            Net.log("search webview-bing ${src.id} ok: ${hits.size} hits")
            if (hits.isNotEmpty()) return@withContext SourceResult(src, hits, false)
        }
        SourceResult(src, emptyList(), failed = !anyAnswered)
    }

    /** Searches every chosen website at the same time and mixes the results, Hanafi sources first. */
    suspend fun search(query: String, sources: List<Source>): List<SourceResult> = coroutineScope {
        sources.map { s -> async { searchSource(query, s) } }.awaitAll()
    }

    fun mix(results: List<SourceResult>): List<Hit> {
        val lists = results.sortedByDescending { it.source.hanafi }.map { it.hits }
        val out = ArrayList<Hit>()
        val seen = HashSet<String>()
        var i = 0
        while (lists.any { i < it.size }) {
            for (l in lists) if (i < l.size && seen.add(Parse.answerKey(l[i].url))) out.add(l[i])
            i++
        }
        return out
    }

    /** Newest masail from Muslim Bangla (page 1, 2, ...). */
    suspend fun latest(page: Int): List<Hit> = withContext(Dispatchers.IO) {
        val url = if (page <= 1) "https://muslimbangla.com/masails" else "https://muslimbangla.com/masails?page=$page"
        val body = runCatching { Net.get(url) }.onFailure { Net.log("latest failed: ${it.message}") }.getOrNull()
        var hits = if (body != null && !Parse.isWall(body)) Parse.muslimBanglaList(body, url) else emptyList()
        if (hits.isEmpty()) {
            val html = WebGrab.html(url)
            if (html != null) hits = Parse.muslimBanglaList(html, url)
        }
        Net.log("latest page $page: ${hits.size}")
        hits
    }

    /** Reads one answer page. Tries a plain download first, then the hidden browser. */
    suspend fun read(url: String): Answer? = withContext(Dispatchers.IO) {
        val src = Sources.forUrl(url)
        var offline = false
        var html = runCatching { Net.get(url) }.onFailure {
            Net.log("read failed: ${it.message}")
            offline = it is java.net.UnknownHostException
        }.getOrNull()
        var art = if (html != null && !Parse.isWall(html)) runCatching { Parse.article(html, url) }.getOrNull() else null
        if (!offline && (art == null || art.paras.sumOf { it.length } < 80)) {
            html = WebGrab.html(url)
            if (html != null) art = runCatching { Parse.article(html, url) }.getOrNull() ?: art
        }
        if (art == null || art.paras.isEmpty()) return@withContext null
        Net.log("read ok: ${art.paras.size} paragraphs from ${src?.id}")
        Answer(Parse.normalUrl(url), art.title.ifBlank { "Answer" }, art.paras, src?.id ?: "", System.currentTimeMillis())
    }
}
