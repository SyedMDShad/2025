package bd.shad.madrasa.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import bd.shad.madrasa.data.Data
import bd.shad.madrasa.data.Sql
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One open page: its name and what it is about. Kept as plain text, so Android can put the pages back after it closed the app. */
data class Route(val name: String, val args: Map<String, String> = emptyMap(), val key: Long = Nav.fresh()) {
    operator fun get(k: String) = args[k] ?: ""
    fun id(k: String = "id") = args[k]?.toLongOrNull() ?: 0L
}
enum class Tab(val label: String, val page: String) { HOME("Home", "home"), STUDENTS("Students", "students"), MONEY("Money", "money"), TOOLS("Tools", "tools"), SETTINGS("Settings", "settings") }

object Nav {
    private var last = System.currentTimeMillis()
    fun fresh(): Long = ++last
    var tab by mutableStateOf(Tab.HOME)
    val stack = mutableStateListOf<Route>()
    /** Set by a page with typing in it. Gives back true when it is fine to leave. */
    var guard: (() -> Boolean)? = null
    /** Pages that were closed, so what they remembered can be dropped. */
    val closed = mutableStateListOf<Long>()
    private val roots = Tab.entries.associateWith { Route(it.page, key = it.ordinal + 1L) }

    init { stack.add(roots.getValue(Tab.HOME)) }
    val top get() = stack.last()
    val deep get() = stack.size > 1

    fun go(name: String, vararg a: Pair<String, Any?>) { stack.add(Route(name, a.mapNotNull { (k, v) -> v?.toString()?.takeIf { it.isNotEmpty() }?.let { k to it } }.toMap())) }
    fun pick(t: Tab) { if (guard?.invoke() == false) { Over.leave { force { pick(t) } }; return }; stack.forEach { if (it.key > 100) closed.add(it.key) }; tab = t; stack.clear(); stack.add(roots.getValue(t)) }
    /** False when there is nothing left to go back to. */
    fun back(): Boolean {
        if (Over.pop()) return true
        if (guard?.invoke() == false) { Over.leave { force { back() } }; return true }
        if (stack.size > 1) { closed.add(stack.removeAt(stack.lastIndex).key); return true }
        if (tab != Tab.HOME) { pick(Tab.HOME); return true }
        return false
    }
    private fun force(f: () -> Unit) { guard = null; f() }
    /** After saving: leave the form without asking. */
    fun done() { guard = null; back() }
    fun swap(name: String, vararg a: Pair<String, Any?>) { guard = null; closed.add(stack.removeAt(stack.lastIndex).key); go(name, *a) }

    fun save(): ArrayList<String> = ArrayList(listOf(tab.name) + stack.drop(1).map { r -> (listOf(r.name, r.key.toString()) + r.args.flatMap { listOf(it.key, it.value) }).joinToString("\u0001") })
    fun load(s: List<String>) {
        tab = runCatching { Tab.valueOf(s[0]) }.getOrDefault(Tab.HOME); stack.clear(); stack.add(roots.getValue(tab))
        s.drop(1).forEach { x -> val p = x.split("\u0001"); if (p.size >= 2) stack.add(Route(p[0], p.drop(2).chunked(2).filter { it.size == 2 }.associate { it[0] to it[1] }, p[1].toLongOrNull() ?: fresh())) }
    }
    fun reset() { guard = null; tab = Tab.HOME; stack.clear(); stack.add(roots.getValue(Tab.HOME)); Over.clear() }
}

/** Sheets and questions that lie over the page. */
object Over {
    class Item(val key: Long, val sheet: Boolean, val body: @Composable ColumnScope.(close: () -> Unit) -> Unit)
    val items = mutableStateListOf<Item>()
    fun sheet(body: @Composable ColumnScope.(close: () -> Unit) -> Unit) { items.add(Item(Nav.fresh(), true, body)) }
    fun dialog(body: @Composable ColumnScope.(close: () -> Unit) -> Unit) { items.add(Item(Nav.fresh(), false, body)) }
    fun close(i: Item) { items.remove(i) }
    fun pop(): Boolean = if (items.isEmpty()) false else { items.removeAt(items.lastIndex); true }
    fun clear() = items.clear()
    fun ask(title: String, text: String, yes: String, danger: Boolean = false, no: String = "Cancel", other: Pair<String, () -> Unit>? = null, onYes: () -> Unit) = dialog { close -> Question(title, text, yes, danger, no, other, onYes, close) }
    fun leave(go: () -> Unit) = ask("Leave without saving?", "What you typed here is not saved yet.", "Leave", danger = true, no = "Keep writing") { go() }
}

/** The photo that was picked, by who asked for it. */
object Picked { val photo = mutableStateMapOf<String, String>() }

val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
/** Where reading and writing happen; the test bench does both at once. */
var io: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO
var scope: CoroutineScope? = null

/** Changes the records in the background, then does [then] on the page. A failed change is undone and said plainly. */
fun <T> save(then: (T) -> Unit = {}, always: () -> Unit = {}, block: Sql.() -> T) {
    (scope ?: appScope).launch {
        val r = withContext(io) { runCatching { Data.write(block) } }
        always()
        r.onSuccess(then).onFailure { P.toast(it.message?.takeIf { m -> m.length < 120 && !m.contains("SQL", true) && !m.contains("constraint", true) } ?: "That could not be saved. Nothing was changed.") }
    }
}
/** Something slow that is not a change, like making a paper. */
fun <T> work(then: (T) -> Unit = {}, block: Sql.() -> T) {
    (scope ?: appScope).launch { withContext(io) { runCatching { Data.read(block) } }.onSuccess(then).onFailure { P.toast(it.message ?: "That did not work") } }
}

/** Reads from the records and reads again after every change. Null only until the first answer is there. */
@Composable
fun <T : Any> live(vararg keys: Any?, load: Sql.() -> T): T? {
    val v = Data.version
    val box = remember { mutableStateOf<T?>(null) }
    LaunchedEffect(v, *keys) { withContext(io) { runCatching { Data.read(load) } }.onSuccess { box.value = it }.onFailure { if (it !is kotlinx.coroutines.CancellationException) { it.printStackTrace(); P.toast("These records could not be read") } } }
    return box.value
}

private val photoCache = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, ImageBitmap>) = size > 120 }
@Composable
fun rememberPhoto(name: String, px: Int): ImageBitmap? {
    val k = "$name@$px"
    val s = remember(k) { mutableStateOf(synchronized(photoCache) { photoCache[k] }) }
    if (name.isNotBlank() && s.value == null) LaunchedEffect(k) { s.value = withContext(io) { P.photo(name, px)?.also { b -> synchronized(photoCache) { photoCache[k] = b } } } }
    return s.value
}
