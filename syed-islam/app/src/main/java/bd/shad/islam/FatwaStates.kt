package bd.shad.islam

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the Search tab shows. Kept while you switch tabs. */
class SearchState {
    var text by mutableStateOf("")
    var searched by mutableStateOf("")
    var running by mutableStateOf(false)
    var hits by mutableStateOf<List<FHit>>(emptyList())
    var offline by mutableStateOf<List<FEntry>>(emptyList())
    var notes by mutableStateOf<List<String>>(emptyList())
    var filter by mutableStateOf("all")
    private var job: Job? = null

    fun run(scope: CoroutineScope, q: String) {
        val query = q.trim()
        if (query.isEmpty()) return
        text = query; searched = query; filter = "all"
        hits = emptyList(); notes = emptyList(); offline = emptyList()
        running = true
        FatwaStore.searched(query)
        job?.cancel()
        job = scope.launch {
            offline = withContext(Dispatchers.IO) { runCatching { FatwaStore.searchOffline(query) }.getOrDefault(emptyList()) }
            val results = ArrayList<Finder.SourceResult>()
            val srcs = FatwaStore.activeSources()
            pending = srcs.size
            // Each website shows its answers as soon as it is done, so one slow site never holds up the rest.
            kotlinx.coroutines.coroutineScope {
                srcs.forEach { src ->
                    launch {
                        val r = Finder.safeSearch(query, src)
                        results.add(r)
                        hits = Finder.mix(results)
                        notes = results.mapNotNull { noteFor(it) }
                        pending--
                    }
                }
            }
            running = false
            Net.log("search done: ${hits.size} results for '$query'")
        }
    }

    var pending by mutableIntStateOf(0)

    private fun noteFor(r: Finder.SourceResult): String? = when {
        r.timedOut -> tr("%s took too long to answer.").format(r.source.name)
        r.failed -> tr("%s could not be reached. Check the internet and try again.").format(r.source.name)
        r.hits.isEmpty() -> tr("%s: nothing found for these words.").format(r.source.name)
        else -> null
    }

    fun clear() { job?.cancel(); text = ""; searched = ""; hits = emptyList(); offline = emptyList(); notes = emptyList(); running = false }
}

/** Newest masail list on the Browse tab. */
class LatestState {
    var hits by mutableStateOf<List<FHit>>(emptyList())
    var page by mutableIntStateOf(0)
    var loading by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var end by mutableStateOf(false)

    fun more(scope: CoroutineScope) {
        if (loading || end) return
        loading = true; failed = false
        scope.launch {
            val next = page + 1
            val got = Finder.latest(next)
            if (got.isEmpty()) { if (page == 0) failed = true else end = true }
            else {
                val seen = hits.map { Parse.answerKey(it.url) }.toHashSet()
                val add = got.filter { seen.add(Parse.answerKey(it.url)) }
                if (add.isEmpty()) end = true
                hits = hits + add; page = next
            }
            loading = false
        }
    }

    fun reload(scope: CoroutineScope) { hits = emptyList(); page = 0; end = false; failed = false; more(scope) }
}
