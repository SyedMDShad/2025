package bd.shad.islam

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Searches each chosen website through public search engines (kept inside that website), then reads the
 * answer page itself. Nothing is copied in bulk: only what you open is kept on your phone.
 */
object Finder {

    data class SourceResult(val source: FSource, val hits: List<FHit>, val failed: Boolean, val timedOut: Boolean = false)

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

    suspend fun searchSource(query: String, src: FSource): SourceResult = withContext(Dispatchers.IO) {
        val q = "$query site:${src.siteFilter}"
        var anyAnswered = false
        for ((name, url) in engines(q)) {
            val body = runCatching { Net.get(url) }.onFailure { Net.log("search $name ${src.id} failed: ${it.message}") }.getOrNull() ?: continue
            if (Parse.isWall(body)) { Net.log("search $name ${src.id} wall"); continue }
            anyAnswered = true
            val raw = runCatching { parse(name, body) }.getOrDefault(emptyList())
            val hits = Parse.forSource(raw, src)
            Net.log("search $name ${src.id} ok: ${hits.size} hits (raw ${raw.size}, page ${body.length} chars, first ${raw.take(2).joinToString { it.url }})")
            if (raw.isEmpty()) Net.log("search $name ${src.id} page starts: ${body.take(300).replace('\n', ' ')}")
            if (hits.isNotEmpty()) return@withContext SourceResult(src, withKept(src, query, hits), false)
        }
        // Last way: Bing's normal page in the hidden browser.
        val html = WebGrab.html("https://www.bing.com/search?setlang=bn&cc=BD&q=${Net.enc(q)}")
        if (html != null) {
            anyAnswered = true
            val raw = runCatching { Parse.bingHtml(html) }.getOrDefault(emptyList())
            val hits = Parse.forSource(raw, src)
            Net.log("search webview-bing ${src.id} ok: ${hits.size} hits (raw ${raw.size}, first ${raw.take(2).joinToString { it.url }})")
            if (hits.isNotEmpty()) return@withContext SourceResult(src, hits, false)
        }
        // Muslim Bangla: look through its newest lists by title when the search engines bring nothing.
        if (src.id == "mb") {
            val kept = MbIndex.search(query)
            val hits = (kept + if (MbIndex.count < 2000) scanMuslimBangla(query) else emptyList()).distinctBy { Parse.answerKey(it.url) }
            Net.log("search mb-lists ok: ${hits.size} hits (list on phone ${MbIndex.count})")
            if (hits.isNotEmpty()) return@withContext SourceResult(src, hits, false)
        }
        SourceResult(src, emptyList(), failed = !anyAnswered)
    }

    private suspend fun withKept(src: FSource, query: String, hits: List<FHit>): List<FHit> =
        if (src.id != "mb") hits else (hits + MbIndex.search(query)).distinctBy { Parse.answerKey(it.url) }

    private const val SCAN_PAGES = 5

    /** Reads Muslim Bangla's newest list pages (20 masail each) and keeps those whose title has every word asked. */
    private suspend fun scanMuslimBangla(query: String): List<FHit> = coroutineScope {
        val words = Parse.words(query)
        if (words.isEmpty()) return@coroutineScope emptyList()
        (1..SCAN_PAGES).chunked(5).flatMap { group ->
            group.map { p ->
                async(Dispatchers.IO) {
                    val url = if (p == 1) "https://muslimbangla.com/masails" else "https://muslimbangla.com/masails?page=$p"
                    runCatching { Net.get(url) }.getOrNull()
                        ?.takeIf { !Parse.isWall(it) }
                        ?.let { Parse.muslimBanglaList(it, url) }.orEmpty()
                }
            }.awaitAll().flatten()
        }.filter { h -> Parse.words(h.title + " " + h.snippet).let { t -> words.all { w -> t.any { it.contains(w) } } } }
            .distinctBy { Parse.answerKey(it.url) }
    }

    /** Searches every chosen website at the same time and mixes the results, Hanafi sources first. */
    suspend fun search(query: String, sources: List<FSource>): List<SourceResult> = coroutineScope {
        sources.map { s -> async { safeSearch(query, s) } }.awaitAll()
    }

    /** One website, never longer than [PER_SOURCE_MS]. A site that takes longer counts as not reached. */
    suspend fun safeSearch(query: String, src: FSource): SourceResult =
        withTimeoutOrNull(PER_SOURCE_MS) { runCatching { searchSource(query, src) }.getOrNull() }
            ?: SourceResult(src, emptyList(), failed = true, timedOut = true)

    const val PER_SOURCE_MS = 25_000L

    fun mix(results: List<SourceResult>): List<FHit> {
        val lists = results.sortedByDescending { it.source.hanafi }.map { it.hits }
        val out = ArrayList<FHit>()
        val seen = HashSet<String>()
        var i = 0
        while (lists.any { i < it.size }) {
            for (l in lists) if (i < l.size && seen.add(Parse.answerKey(l[i].url))) out.add(l[i])
            i++
        }
        return out
    }

    /** Newest masail from Muslim Bangla (page 1, 2, ...). */
    suspend fun latest(page: Int): List<FHit> = withContext(Dispatchers.IO) {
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
    suspend fun read(url: String): FAnswer? = withContext(Dispatchers.IO) {
        val src = FSources.forUrl(url)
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
        FAnswer(Parse.normalUrl(url), art.title.ifBlank { "Answer" }, art.paras, src?.id ?: "", System.currentTimeMillis())
    }
}
