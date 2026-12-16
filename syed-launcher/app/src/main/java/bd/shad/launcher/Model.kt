package bd.shad.launcher

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Where an item sits on a page grid: top-left cell and size in cells. */
data class Cell(val x: Int, val y: Int, val w: Int = 1, val h: Int = 1) {
    fun overlaps(o: Cell) = x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h
    fun contains(cx: Int, cy: Int) = cx >= x && cx < x + w && cy >= y && cy < y + h
}

sealed interface Item { val id: String }
/** An app on the Home Screen or dock. [app] is the app key: "package/class#userSerial". */
data class AppItem(override val id: String, val app: String) : Item
data class FolderItem(override val id: String, val name: String, val apps: List<String>) : Item
/** An Android widget. widgetId = -1 means it came from a backup and must be added again with one tap. */
data class WidgetItem(override val id: String, val widgetId: Int, val provider: String, val userSerial: Long) : Item
/** The built-in SYED clock: time, date and Hijri date. */
data class ClockItem(override val id: String) : Item

data class Placed(val item: Item, val cell: Cell)
data class Page(val id: String, val items: List<Placed>)
data class HomeLayout(val pages: List<Page>, val dock: List<Item>) {
    fun allItems(): List<Item> = pages.flatMap { p -> p.items.map { it.item } } + dock
    fun appsOnHome(): Set<String> = allItems().flatMap {
        when (it) { is AppItem -> listOf(it.app); is FolderItem -> it.apps; else -> emptyList() }
    }.toSet()
}

fun newId(): String = UUID.randomUUID().toString().take(12)

object LayoutJson {
    private fun itemToJson(i: Item): JSONObject = JSONObject().apply {
        put("id", i.id)
        when (i) {
            is AppItem -> { put("t", "app"); put("app", i.app) }
            is FolderItem -> { put("t", "folder"); put("name", i.name); put("apps", JSONArray(i.apps)) }
            is WidgetItem -> { put("t", "widget"); put("wid", i.widgetId); put("provider", i.provider); put("user", i.userSerial) }
            is ClockItem -> put("t", "clock")
        }
    }

    private fun itemFrom(o: JSONObject): Item? {
        val id = o.optString("id").ifBlank { newId() }
        return when (o.optString("t")) {
            "app" -> AppItem(id, o.optString("app")).takeIf { it.app.isNotBlank() }
            "folder" -> {
                val a = o.optJSONArray("apps") ?: JSONArray()
                FolderItem(id, o.optString("name", "Folder"), (0 until a.length()).map { a.getString(it) })
            }
            "widget" -> WidgetItem(id, o.optInt("wid", -1), o.optString("provider"), o.optLong("user", 0))
            "clock" -> ClockItem(id)
            else -> null
        }
    }

    fun toJson(l: HomeLayout): JSONObject = JSONObject().apply {
        put("v", 1)
        put("pages", JSONArray().apply {
            l.pages.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id)
                    put("items", JSONArray().apply {
                        p.items.forEach { pl ->
                            put(itemToJson(pl.item).apply {
                                put("x", pl.cell.x); put("y", pl.cell.y); put("w", pl.cell.w); put("h", pl.cell.h)
                            })
                        }
                    })
                })
            }
        })
        put("dock", JSONArray().apply { l.dock.forEach { put(itemToJson(it)) } })
    }

    fun fromJson(o: JSONObject): HomeLayout {
        val pages = mutableListOf<Page>()
        val pa = o.optJSONArray("pages") ?: JSONArray()
        for (i in 0 until pa.length()) {
            val po = pa.getJSONObject(i)
            val items = mutableListOf<Placed>()
            val ia = po.optJSONArray("items") ?: JSONArray()
            for (j in 0 until ia.length()) {
                val io = ia.getJSONObject(j)
                val item = itemFrom(io) ?: continue
                items += Placed(item, Cell(io.optInt("x"), io.optInt("y"), io.optInt("w", 1).coerceAtLeast(1), io.optInt("h", 1).coerceAtLeast(1)))
            }
            pages += Page(po.optString("id").ifBlank { newId() }, items)
        }
        val dock = mutableListOf<Item>()
        val da = o.optJSONArray("dock") ?: JSONArray()
        for (i in 0 until da.length()) itemFrom(da.getJSONObject(i))?.let { dock += it }
        if (pages.isEmpty()) pages += Page(newId(), emptyList())
        return HomeLayout(pages, dock)
    }
}

/** Pure layout operations. Nothing here touches Android, so it is easy to reason about. */
object Ops {
    fun grid(page: Page, cols: Int, rows: Int, exceptId: String? = null): Array<BooleanArray> {
        val g = Array(rows) { BooleanArray(cols) }
        page.items.forEach { p ->
            if (p.item.id == exceptId) return@forEach
            for (yy in p.cell.y until p.cell.y + p.cell.h) for (xx in p.cell.x until p.cell.x + p.cell.w)
                if (yy in 0 until rows && xx in 0 until cols) g[yy][xx] = true
        }
        return g
    }

    fun fits(page: Page, cell: Cell, cols: Int, rows: Int, exceptId: String? = null): Boolean {
        if (cell.x < 0 || cell.y < 0 || cell.x + cell.w > cols || cell.y + cell.h > rows) return false
        val g = grid(page, cols, rows, exceptId)
        for (yy in cell.y until cell.y + cell.h) for (xx in cell.x until cell.x + cell.w) if (g[yy][xx]) return false
        return true
    }

    /** First free spot (reading order), or the free spot closest to [nearX],[nearY]. */
    fun findFree(page: Page, w: Int, h: Int, cols: Int, rows: Int, exceptId: String? = null, nearX: Int = -1, nearY: Int = -1): Cell? {
        val cands = mutableListOf<Cell>()
        for (y in 0..rows - h) for (x in 0..cols - w) {
            val c = Cell(x, y, w, h)
            if (fits(page, c, cols, rows, exceptId)) { if (nearX < 0) return c; cands += c }
        }
        return cands.minByOrNull { (it.x - nearX) * (it.x - nearX) + (it.y - nearY) * (it.y - nearY) }
    }

    fun itemAt(page: Page, x: Int, y: Int): Placed? = page.items.firstOrNull { it.cell.contains(x, y) }

    /** Takes an item out of wherever it is (page or dock). */
    fun remove(l: HomeLayout, id: String): HomeLayout = l.copy(
        pages = l.pages.map { p -> p.copy(items = p.items.filterNot { it.item.id == id }) },
        dock = l.dock.filterNot { it.id == id }
    )

    fun replaceItem(l: HomeLayout, item: Item): HomeLayout = l.copy(
        pages = l.pages.map { p -> p.copy(items = p.items.map { if (it.item.id == item.id) it.copy(item = item) else it }) },
        dock = l.dock.map { if (it.id == item.id) item else it }
    )

    fun find(l: HomeLayout, id: String): Item? = l.allItems().firstOrNull { it.id == id }

    fun pageOf(l: HomeLayout, id: String): Int = l.pages.indexOfFirst { p -> p.items.any { it.item.id == id } }

    /** Removes an app from every folder; a folder left with one app becomes that app, an empty one goes away. */
    fun removeAppFromFolders(l: HomeLayout, app: String, folderId: String? = null): HomeLayout {
        fun fix(i: Item): Item? {
            if (i !is FolderItem || (folderId != null && i.id != folderId) || app !in i.apps) return i
            val left = i.apps.filter { it != app }
            return when (left.size) { 0 -> null; 1 -> AppItem(i.id, left[0]); else -> i.copy(apps = left) }
        }
        return l.copy(
            pages = l.pages.map { p -> p.copy(items = p.items.mapNotNull { pl -> fix(pl.item)?.let { pl.copy(item = it) } }) },
            dock = l.dock.mapNotNull { fix(it) }
        )
    }

    /** Puts an app on the first free cell, starting at [fromPage]; adds a page if every page is full. */
    fun addApp(l: HomeLayout, app: String, cols: Int, rows: Int, fromPage: Int = 0): HomeLayout {
        val start = fromPage.coerceIn(0, (l.pages.size - 1).coerceAtLeast(0))
        val order = (start until l.pages.size) + (0 until start)
        for (pi in order) {
            val c = findFree(l.pages[pi], 1, 1, cols, rows) ?: continue
            return l.copy(pages = l.pages.mapIndexed { i, p -> if (i == pi) p.copy(items = p.items + Placed(AppItem(newId(), app), c)) else p })
        }
        return l.copy(pages = l.pages + Page(newId(), listOf(Placed(AppItem(newId(), app), Cell(0, 0)))))
    }

    fun addToPage(l: HomeLayout, pageIndex: Int, item: Item, w: Int, h: Int, cols: Int, rows: Int): HomeLayout {
        val ww = w.coerceIn(1, cols); val hh = h.coerceIn(1, rows)
        val order = (pageIndex.coerceIn(0, l.pages.size - 1) until l.pages.size)
        for (pi in order) {
            val c = findFree(l.pages[pi], ww, hh, cols, rows) ?: continue
            return l.copy(pages = l.pages.mapIndexed { i, p -> if (i == pi) p.copy(items = p.items + Placed(item, c)) else p })
        }
        return l.copy(pages = l.pages + Page(newId(), listOf(Placed(item, Cell(0, 0, ww, hh)))))
    }

    /** After the grid size changes: keep what still fits, move the rest to free cells or new pages. */
    fun reflow(l: HomeLayout, cols: Int, rows: Int): HomeLayout {
        val pages = mutableListOf<Page>()
        val overflow = mutableListOf<Placed>()
        l.pages.forEach { p ->
            var page = Page(p.id, emptyList())
            p.items.forEach { pl ->
                val c = pl.cell.copy(w = pl.cell.w.coerceAtMost(cols), h = pl.cell.h.coerceAtMost(rows))
                if (fits(page, c, cols, rows)) page = page.copy(items = page.items + pl.copy(cell = c))
                else overflow += pl.copy(cell = c)
            }
            pages += page
        }
        var out = HomeLayout(pages, l.dock)
        overflow.forEach { pl ->
            var placed = false
            for (pi in out.pages.indices) {
                val c = findFree(out.pages[pi], pl.cell.w, pl.cell.h, cols, rows) ?: continue
                out = out.copy(pages = out.pages.mapIndexed { i, p -> if (i == pi) p.copy(items = p.items + pl.copy(cell = c)) else p })
                placed = true; break
            }
            if (!placed) out = out.copy(pages = out.pages + Page(newId(), listOf(pl.copy(cell = Cell(0, 0, pl.cell.w, pl.cell.h)))))
        }
        return out
    }

    fun dropEmptyPages(l: HomeLayout): HomeLayout {
        val kept = l.pages.filter { it.items.isNotEmpty() }
        return l.copy(pages = kept.ifEmpty { listOf(l.pages.firstOrNull()?.copy(items = emptyList()) ?: Page(newId(), emptyList())) })
    }

    /** Removes every trace of the given apps (uninstalled). */
    fun purgeApps(l: HomeLayout, gone: Set<String>): HomeLayout {
        if (gone.isEmpty()) return l
        var out = l.copy(
            pages = l.pages.map { p -> p.copy(items = p.items.filterNot { val i = it.item; i is AppItem && i.app in gone }) },
            dock = l.dock.filterNot { it is AppItem && it.app in gone }
        )
        gone.forEach { out = removeAppFromFolders(out, it) }
        return out
    }
}
