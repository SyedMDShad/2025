package bd.shad.fatwa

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
    var hits by mutableStateOf<List<Hit>>(emptyList())
    var offline by mutableStateOf<List<Entry>>(emptyList())
    var notes by mutableStateOf<List<String>>(emptyList())
    var filter by mutableStateOf("all")
    private var job: Job? = null

    fun run(scope: CoroutineScope, q: String) {
        val query = q.trim()
        if (query.isEmpty()) return
        text = query; searched = query; filter = "all"
        hits = emptyList(); notes = emptyList(); offline = emptyList()
        running = true
        Store.searched(query)
        job?.cancel()
        job = scope.launch {
            offline = withContext(Dispatchers.IO) { runCatching { Store.searchOffline(query) }.getOrDefault(emptyList()) }
            val res = Finder.search(query, Store.activeSources())
            hits = Finder.mix(res)
            notes = res.mapNotNull { r ->
                when {
                    r.failed -> "${r.source.name}: could not be reached. Check the internet and try again."
                    r.hits.isEmpty() -> "${r.source.name}: nothing found for these words."
                    else -> null
                }
            }
            running = false
            Net.log("search done: ${hits.size} results for '$query'")
        }
    }

    fun clear() { job?.cancel(); text = ""; searched = ""; hits = emptyList(); offline = emptyList(); notes = emptyList(); running = false }
}

/** Newest masail list on the Browse tab. */
class LatestState {
    var hits by mutableStateOf<List<Hit>>(emptyList())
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
