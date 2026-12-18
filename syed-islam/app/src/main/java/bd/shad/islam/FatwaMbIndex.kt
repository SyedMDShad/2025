package bd.shad.islam

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * A list of Muslim Bangla masail titles and links only (never the answers), read slowly from the site's own
 * public list pages while the app is open, so search can look through older masail too. Kept in the app's
 * storage, so it stays after updates and keeps growing.
 */
object MbIndex {
    private class Item(val key: String, val title: String, val url: String)

    private lateinit var file: File
    private lateinit var metaFile: File
    private val items = LinkedHashMap<String, Item>()   // newest first
    private val lock = Mutex()
    private var nextPage = 1
    private var done = false
    private var started = false

    /** How many masail titles are on this phone now (shown in the app). */
    var count by mutableIntStateOf(0)
        private set

    private const val BATCH = 4
    private const val MAX_PAGES = 300

    fun init(ctx: Context) {
        if (::file.isInitialized) return
        val dir = File(ctx.filesDir, "fatwa").apply { mkdirs() }
        file = File(dir, "mb-index.tsv"); metaFile = File(dir, "mb-index.meta")
        runCatching {
            file.forEachLine { l ->
                val p = l.split('\t'); if (p.size >= 3) items[p[0]] = Item(p[0], p[1], p[2])
            }
            val m = metaFile.readText().split(' ')
            nextPage = m.getOrNull(0)?.toIntOrNull() ?: 1
            done = m.getOrNull(1) == "done"
        }
        count = items.size
    }

    /** Starts filling the list in the background (once per app start): first new masail, then older pages. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun start() {
        if (started) return
        started = true
        scope.launch {
            runCatching { topUp() }.onFailure { Net.log("index top-up failed: ${it.message}") }
            var fails = 0
            while (!done && nextPage <= MAX_PAGES && fails < 5) {
                val pages = (nextPage until nextPage + BATCH).toList()
                val got = coroutineScope { pages.map { p -> async { page(p) } }.awaitAll() }
                if (got.any { it == null }) { fails++; delay(5000); continue }
                fails = 0
                lock.withLock {
                    got.forEach { list -> list!!.forEach { h -> val k = Parse.answerKey(h.url); if (k !in items) items[k] = Item(k, h.title, h.url) } }
                    if (got.any { it!!.isEmpty() }) done = true
                    nextPage += BATCH
                    count = items.size
                    save()
                }
                if (nextPage % 40 == 1) Net.log("index: ${items.size} masail, next page $nextPage")
                delay(400)
            }
            Net.log("index stopped: ${items.size} masail, next page $nextPage, done=$done")
        }
    }

    /** Puts masail added since last time at the top. */
    private suspend fun topUp() {
        if (items.isEmpty()) return
        val fresh = ArrayList<FHit>()
        for (p in 1..20) {
            val list = page(p) ?: return
            val new = list.filter { Parse.answerKey(it.url) !in items }
            fresh += new
            if (new.size < list.size || list.isEmpty()) break
        }
        if (fresh.isEmpty()) return
        lock.withLock {
            val old = LinkedHashMap(items); items.clear()
            fresh.forEach { h -> val k = Parse.answerKey(h.url); items[k] = Item(k, h.title, h.url) }
            items.putAll(old)
            count = items.size; save()
        }
        Net.log("index: ${fresh.size} new masail at the top")
    }

    private fun page(p: Int): List<FHit>? {
        val url = if (p <= 1) "https://muslimbangla.com/masails" else "https://muslimbangla.com/masails?page=$p"
        val body = runCatching { Net.get(url) }.getOrNull() ?: return null
        if (Parse.isWall(body)) return null
        return Parse.muslimBanglaList(body, url)
    }

    private fun save() {
        val tmp = File(file.path + ".tmp")
        tmp.bufferedWriter().use { w -> items.values.forEach { w.write("${it.key}\t${it.title.replace('\t', ' ')}\t${it.url}\n") } }
        tmp.renameTo(file)
        metaFile.writeText("$nextPage ${if (done) "done" else "more"}")
    }

    /** Titles on this phone that hold every word asked, newest first. */
    suspend fun search(query: String, limit: Int = 80): List<FHit> = lock.withLock {
        val words = Parse.words(query)
        if (words.isEmpty()) return@withLock emptyList()
        items.values.asSequence()
            .filter { Parse.words(it.title).let { t -> words.all { w -> t.any { x -> x.contains(w) } } } }
            .take(limit).map { FHit(it.title, it.url, "", "mb") }.toList()
    }
}
