package bd.shad.islam

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import org.jsoup.select.NodeTraversor
import org.jsoup.select.NodeVisitor
import java.net.URLDecoder

/** Reads search engine pages and answer pages. Pure text work, so it is unit tested. */
object Parse {

    data class Raw(val title: String, val url: String, val snippet: String)

    private fun clean(s: String): String = s.replace('\u00A0', ' ').replace(Regex("\\s+"), " ").trim()

    /** Bing's RSS answer (format=rss). */
    fun bingRss(xml: String): List<Raw> {
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        return doc.select("item").mapNotNull { it ->
            val link = it.selectFirst("link")?.text()?.trim().orEmpty()
            if (!link.startsWith("http")) return@mapNotNull null
            Raw(clean(Jsoup.parse(it.selectFirst("title")?.text().orEmpty()).text()), link,
                clean(Jsoup.parse(it.selectFirst("description")?.text().orEmpty()).text()))
        }
    }

    /** Bing's normal results page (used through the hidden browser when nothing else works). */
    fun bingHtml(html: String): List<Raw> {
        val doc = Jsoup.parse(html, "https://www.bing.com/")
        return doc.select("li.b_algo").mapNotNull { li ->
            val a = li.selectFirst("h2 a[href]") ?: return@mapNotNull null
            val url = bingTarget(a.absUrl("href").ifBlank { a.attr("href") }) ?: return@mapNotNull null
            Raw(clean(a.text()), url, clean(li.selectFirst(".b_caption p, p")?.text().orEmpty()))
        }
    }

    /** Bing may wrap links as bing.com/ck/a?...&u=a1<base64>; this gives the real page. */
    fun bingTarget(href: String): String? {
        if (!href.startsWith("http")) return null
        if (!href.contains("bing.com/ck/")) return href
        val u = Regex("[?&]u=([^&]+)").find(href)?.groupValues?.get(1) ?: return null
        val b = URLDecoder.decode(u, "UTF-8").removePrefix("a1")
        return runCatching {
            val pad = b + "=".repeat((4 - b.length % 4) % 4)
            String(java.util.Base64.getUrlDecoder().decode(pad), Charsets.UTF_8)
        }.getOrNull()?.takeIf { it.startsWith("http") }
    }

    /** DuckDuckGo's plain HTML results page. */
    fun ddgHtml(html: String): List<Raw> {
        val doc = Jsoup.parse(html, "https://html.duckduckgo.com/")
        return doc.select("a.result__a").mapNotNull { a ->
            val url = ddgTarget(a.attr("href")) ?: return@mapNotNull null
            if (url.contains("duckduckgo.com/y.js")) return@mapNotNull null // ads
            val box = a.parents().firstOrNull { it.hasClass("result") || it.hasClass("results_links") }
            Raw(clean(a.text()), url, clean(box?.selectFirst(".result__snippet")?.text().orEmpty()))
        }
    }

    fun ddgTarget(href: String): String? {
        val h = if (href.startsWith("//")) "https:$href" else href
        if (h.contains("uddg=")) {
            val enc = Regex("[?&]uddg=([^&]+)").find(h)?.groupValues?.get(1) ?: return null
            return URLDecoder.decode(enc, "UTF-8").takeIf { it.startsWith("http") }
        }
        return h.takeIf { it.startsWith("http") }
    }

    /** Mojeek results page. */
    fun mojeekHtml(html: String): List<Raw> {
        val doc = Jsoup.parse(html, "https://www.mojeek.com/")
        return doc.select("ul.results-standard > li, .results li").mapNotNull { li ->
            val a = li.selectFirst("a.title[href], h2 a[href]") ?: return@mapNotNull null
            val url = a.absUrl("href").ifBlank { return@mapNotNull null }
            Raw(clean(a.text()), url, clean(li.selectFirst("p.s, p")?.text().orEmpty()))
        }.distinctBy { it.url }
    }

    /** Keeps only answer pages of [src], cleans titles, removes repeats. */
    /** Words for matching Bangla text the same way whatever the spelling (নামায / নামাজ, য় written two ways). */
    fun words(s: String): List<String> = s.lowercase()
        .replace("\u09DF", "\u09AF\u09BC").replace("\u09DC", "\u09A1\u09BC").replace("\u09DD", "\u09A2\u09BC")
        .replace('\u09AF', '\u099C').replace("\u200C", "").replace("\u200D", "")
        .split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.length >= 2 }

    fun forSource(raw: List<Raw>, src: FSource): List<FHit> =
        raw.asSequence().filter { src.owns(it.url) }
            .map { FHit(cleanTitle(it.title), normalUrl(it.url), it.snippet, src.id) }
            .filter { it.title.isNotBlank() }
            .distinctBy { answerKey(it.url) }
            .toList()

    /** Same answer can come with or without www, or with an extra slash. */
    fun answerKey(url: String): String {
        val u = runCatching { java.net.URI(url) }.getOrNull() ?: return url
        val host = (u.host ?: "").lowercase().removePrefix("www.").removePrefix("m.")
        val path = (u.rawPath ?: "").trimEnd('/')
        // Muslim Bangla: /masail/<id>/<slug> - the number alone names the answer.
        Regex("/masail/(\\d+)").find(path)?.let { return "$host/masail/${it.groupValues[1]}" }
        Regex("/article/(\\d+)").find(path)?.let { return "$host/article/${it.groupValues[1]}" }
        return host + path
    }

    fun normalUrl(url: String): String = url.substringBefore('#')

    private val SUFFIXES = listOf("muslim bangla", "মুসলিম বাংলা", "islamqa", "ইসলাম জিজ্ঞাসা", "আল কাউসার", "আলকাউসার", "al-kawsar", "alkawsar", "monthly al")

    fun cleanTitle(t: String): String {
        var s = clean(t)
        for (sep in listOf(" | ", " - ", " – ", " — ", " :: ")) {
            val i = s.lastIndexOf(sep)
            if (i > 0) {
                val tail = s.substring(i + sep.length).lowercase()
                if (SUFFIXES.any { tail.contains(it) }) s = s.substring(0, i).trim()
            }
        }
        return s.removeSuffix("...").trim()
    }

    /** Muslim Bangla's list of newest masail (muslimbangla.com/masails?page=N). */
    fun muslimBanglaList(html: String, base: String = "https://muslimbangla.com/masails"): List<FHit> {
        val doc = Jsoup.parse(html, base)
        val src = FSources.byId("mb")!!
        return doc.select("a[href]").mapNotNull { a ->
            val url = a.absUrl("href")
            if (!Regex("/masail/\\d+").containsMatchIn(url)) return@mapNotNull null
            val title = clean(a.text())
            if (title.length < 4) return@mapNotNull null
            FHit(cleanTitle(title), normalUrl(url), "", src.id)
        }.distinctBy { answerKey(it.url) }
    }

    /** True when a page is a "checking your browser" wall instead of the real page. */
    fun isWall(html: String): Boolean {
        val low = html.take(20000).lowercase()
        return low.contains("just a moment") || low.contains("checking your browser") ||
            low.contains("cf-browser-verification") || low.contains("challenge-platform") && low.length < 15000 ||
            low.contains("performing security verification")
    }

    // ---------- Reading an answer page ----------

    private val BLOCK = setOf(
        "p", "div", "section", "article", "main", "li", "ul", "ol", "h1", "h2", "h3", "h4", "h5", "h6",
        "blockquote", "tr", "table", "pre", "dd", "dt", "figure", "header", "footer", "hr"
    )

    private const val JUNK = "script, style, noscript, nav, header, footer, aside, form, iframe, svg, button, select, " +
        "input, textarea, [role=navigation], [aria-hidden=true], .comments, #comments, [class*=comment], [id*=comment], " +
        "[class*=share], [class*=social], [class*=related], [class*=breadcrumb], [class*=sidebar], [id*=sidebar], " +
        "[class*=menu], [class*=navbar], [class*=advert], [class*=footer], [class*=modal], [class*=popup], " +
        "[class*=newsletter], [class*=cookie], [class*=pagination]"

    /** Places where known sites keep the answer text; tried before guessing. */
    private val KNOWN = listOf(
        ".masail-details", ".masail-content", ".masail_details", ".masail-body", "[class*=masail-detail]",
        ".single-answer", ".answer-content", "section.single_fatwa", ".single_fatwa__body",
        ".article-details", ".article-content", ".article_content", ".article-body",
        ".entry-content", ".post-content", ".post-body", ".content-body",
        "article", "main"
    )

    data class Article(val title: String, val paras: List<String>)

    fun article(html: String, url: String): Article {
        val doc = Jsoup.parse(html, url)
        val title = pageTitle(doc)
        doc.select(JUNK).forEach { el -> if (el.tagName() != "body" && el.tagName() != "html") el.remove() }
        val body = doc.body() ?: return Article(title, emptyList())

        var best: Element? = null
        for (sel in KNOWN) {
            val el = body.select(sel).maxByOrNull { it.text().length } ?: continue
            if (el.text().length >= 150) { best = el; break }
        }
        if (best == null) best = guess(body)
        var paras = toParas(best ?: body)
        if (paras.sumOf { it.length } < 120) paras = toParas(body)
        // Drop a first line that only repeats the title.
        if (paras.isNotEmpty() && clean(paras[0]).equals(clean(title), ignoreCase = true)) paras = paras.drop(1)
        return Article(title, paras.filterNot { isNoise(it) })
    }

    private fun pageTitle(doc: Document): String {
        val og = doc.selectFirst("meta[property=og:title]")?.attr("content").orEmpty()
        val h1 = doc.selectFirst("h1")?.text().orEmpty()
        val t = listOf(og, h1, doc.title()).map { cleanTitle(it) }.firstOrNull { it.length >= 3 }.orEmpty()
        return t
    }

    /** Finds the block with the most real text (paragraph text, few links). */
    private fun guess(body: Element): Element? {
        val score = HashMap<Element, Double>()
        for (p in body.select("p, div:not(:has(div)):not(:has(p)):not(:has(table))")) {
            val len = p.text().length
            if (len < 25) continue
            val ld = linkDensity(p)
            if (ld > 0.5) continue
            val add = len * (1 - ld)
            p.parent()?.let { score[it] = (score[it] ?: 0.0) + add }
            p.parent()?.parent()?.let { score[it] = (score[it] ?: 0.0) + add / 2 }
        }
        val top = score.maxByOrNull { it.value } ?: return null
        return top.key
    }

    private fun linkDensity(e: Element): Double {
        val all = e.text().length.coerceAtLeast(1)
        val links = e.select("a").sumOf { it.text().length }
        return links.toDouble() / all
    }

    fun toParas(root: Element): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        fun flush() {
            val s = clean(cur.toString())
            if (s.isNotEmpty()) out.add(s)
            cur.setLength(0)
        }
        NodeTraversor.traverse(object : NodeVisitor {
            override fun head(node: Node, depth: Int) {
                when (node) {
                    is TextNode -> cur.append(node.text())
                    is Element -> when {
                        node.tagName() == "br" -> flush()
                        node.tagName() in BLOCK -> flush()
                        node.tagName() == "img" -> {}
                    }
                }
            }
            override fun tail(node: Node, depth: Int) {
                if (node is Element && node.tagName() in BLOCK) flush()
            }
        }, root)
        flush()
        // Merge very short pieces (like a lone "উত্তর:") into the next paragraph.
        val merged = ArrayList<String>()
        var carry = ""
        for (p in out) {
            if (carry.isNotEmpty()) { merged.add(carry); carry = "" }
            merged.add(p)
        }
        return merged.distinctConsecutive()
    }

    private fun List<String>.distinctConsecutive(): List<String> {
        val r = ArrayList<String>()
        for (s in this) if (r.isEmpty() || r.last() != s) r.add(s)
        return r
    }

    private val NOISE = listOf(
        "শেয়ার করুন", "শেয়ার", "share", "print", "প্রিন্ট", "copy link", "লিংক কপি", "facebook", "twitter",
        "whatsapp", "telegram", "আরও পড়ুন", "related", "সম্পর্কিত", "previous", "next", "পূর্ববর্তী", "পরবর্তী"
    )

    private fun isNoise(p: String): Boolean {
        val l = p.lowercase().trim()
        if (l.length <= 2) return true
        return l.length < 25 && NOISE.any { l == it || l.startsWith("$it ") && l.length < 18 }
    }
}
