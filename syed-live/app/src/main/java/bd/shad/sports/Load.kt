package bd.shad.sports

import androidx.compose.runtime.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Data loaded from the internet for one screen: what it shows while loading, after an error, and offline. */
class LoadState<T> {
    var data by mutableStateOf<T?>(null)
    var loading by mutableStateOf(true)
    var error by mutableStateOf(false)
    var stale by mutableStateOf(false)
    internal var tick by mutableIntStateOf(0)
    internal var fresh = false

    /** Loads again now, skipping the short cache. */
    fun refresh() { fresh = true; tick++ }
}

/**
 * Loads with [block] when [keys] change, and again every [every] milliseconds while [every] returns more than zero
 * (used while a match is live). The block returns the data and whether it is an old offline copy.
 */
@Composable
fun <T> rememberLoad(vararg keys: Any?, every: (T) -> Long = { 0L }, block: suspend (fresh: Boolean) -> Pair<T, Boolean>): LoadState<T> {
    val st = remember(*keys) { LoadState<T>() }
    LaunchedEffect(st, st.tick) {
        while (true) {
            if (st.data == null) st.loading = true
            val fresh = st.fresh; st.fresh = false
            val r = withContext(Dispatchers.IO) { runCatching { block(fresh) } }
            r.onSuccess { (d, stale) -> st.data = d; st.stale = stale; st.error = false }
                .onFailure { if (st.data == null) st.error = true else st.stale = true }
            st.loading = false
            val wait = st.data?.let(every) ?: 0L
            if (wait <= 0L) break
            delay(wait)
            st.fresh = true
        }
    }
    return st
}
