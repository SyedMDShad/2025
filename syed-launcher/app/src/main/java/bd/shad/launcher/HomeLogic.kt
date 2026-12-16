package bd.shad.launcher

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

sealed interface Src {
    data class Page(val index: Int) : Src
    data object Dock : Src
    data class Folder(val folderId: String, val app: String) : Src
}

data class DragInfo(val item: Item, val from: Src, val w: Int, val h: Int, val touch: Offset, val size: IntSize)

sealed interface DropTarget {
    data class ToCell(val page: Int, val x: Int, val y: Int) : DropTarget
    data class OnItem(val page: Int, val id: String) : DropTarget
    data class ToDock(val index: Int, val onId: String?) : DropTarget
}

sealed interface MenuTarget {
    data class HomeApp(val id: String, val app: String) : MenuTarget
    data class FolderApp(val folderId: String, val app: String) : MenuTarget
    data class LibraryApp(val app: String) : MenuTarget
    data class Folder(val id: String) : MenuTarget
    data class Widget(val id: String) : MenuTarget
    data class Clock(val id: String) : MenuTarget
}

data class MenuInfo(val target: MenuTarget, val anchor: Rect)

/** Everything the Home Screen shows besides the layout itself. */
class HomeUi {
    var edit by mutableStateOf(false)
    var drag by mutableStateOf<DragInfo?>(null)
    var dragPos by mutableStateOf(Offset.Zero)
    var hover by mutableStateOf<DropTarget?>(null)
    var menu by mutableStateOf<MenuInfo?>(null)
    var openFolder by mutableStateOf<String?>(null)
    var folderRename by mutableStateOf(false)
    var openCategory by mutableStateOf<String?>(null)
    var search by mutableStateOf(false)
    var widgetPicker by mutableStateOf(false)
    var resizeWidget by mutableStateOf<String?>(null)
    var removeAsk by mutableStateOf<MenuTarget?>(null)
    var librarySearch by mutableStateOf(false)
    var homePress by mutableIntStateOf(0)

    // Geometry, filled in by the layout (pixels, root coordinates).
    var gridRect by mutableStateOf(Rect.Zero)
    var dockRect by mutableStateOf(Rect.Zero)
    var cellW by mutableFloatStateOf(1f)
    var cellH by mutableFloatStateOf(1f)
    var cellWdp by mutableFloatStateOf(90f)
    var cellHdp by mutableFloatStateOf(110f)
    var screenW by mutableFloatStateOf(1f)

    val overlayOpen get() = menu != null || openFolder != null || openCategory != null || search || widgetPicker

    fun closeAll() {
        menu = null; openFolder = null; folderRename = false; openCategory = null; search = false; widgetPicker = false
        resizeWidget = null; removeAsk = null; librarySearch = false
    }

    fun target(pos: Offset, page: Int): DropTarget? {
        val d = drag ?: return null
        val l = L.layout ?: return null
        val cols = L.prefs.cols; val rows = L.prefs.rows
        val small = d.item is AppItem || d.item is FolderItem
        if (small && dockRect.height > 0 && pos.y >= dockRect.top - 10 && pos.x in dockRect.left..dockRect.right) {
            val list = l.dock.filter { it.id != d.item.id }
            val n = list.size
            val slotW = dockRect.width / L.prefs.dockSize.coerceAtLeast(1)
            // Over the middle of an existing dock icon (dragging an app): make a folder.
            val totalW = slotW * n
            val left = dockRect.left + (dockRect.width - totalW) / 2
            val idx = floor((pos.x - left) / slotW).toInt()
            if (d.item is AppItem && idx in 0 until n) {
                val centre = left + slotW * idx + slotW / 2
                if (abs(pos.x - centre) < slotW * 0.28f) return DropTarget.ToDock(idx, list[idx].id)
            }
            val ins = ((pos.x - left) / slotW).roundToInt().coerceIn(0, n)
            return DropTarget.ToDock(ins, null)
        }
        if (page !in l.pages.indices) return null
        val g = gridRect
        if (g.width <= 0 || pos.y < g.top - cellH / 2 || pos.y > g.bottom + cellH / 3) return null
        val pg = l.pages[page]
        // Pointer cell (for "drop on top of an app").
        val pcx = floor((pos.x - g.left) / cellW).toInt().coerceIn(0, cols - 1)
        val pcy = floor((pos.y - g.top) / cellH).toInt().coerceIn(0, rows - 1)
        if (d.item is AppItem) {
            val at = Ops.itemAt(pg, pcx, pcy)
            if (at != null && at.item.id != d.item.id && (at.item is AppItem || at.item is FolderItem)) {
                val cx = g.left + (at.cell.x + 0.5f) * cellW
                val cy = g.top + (at.cell.y + 0.42f) * cellH
                if (abs(pos.x - cx) < cellW * 0.32f && abs(pos.y - cy) < cellH * 0.32f) return DropTarget.OnItem(page, at.item.id)
            }
        }
        // Top-left cell for the item's whole size, from where its corner is.
        val tlx = pos.x - d.touch.x + cellW / 2; val tly = pos.y - d.touch.y + cellH / 2
        val x = floor((tlx - g.left) / cellW).toInt().coerceIn(0, cols - d.w)
        val y = floor((tly - g.top) / cellH).toInt().coerceIn(0, rows - d.h)
        return if (d.w == 1 && d.h == 1) DropTarget.ToCell(page, pcx, pcy) else DropTarget.ToCell(page, x, y)
    }

    /** Applies a drop. Returns the new layout, or null if it can't go there (the item stays where it was). */
    fun applyDrop(l: HomeLayout, d: DragInfo, t: DropTarget?): HomeLayout? {
        t ?: return null
        val cols = L.prefs.cols; val rows = L.prefs.rows
        var out = when (val s = d.from) {
            is Src.Folder -> Ops.removeAppFromFolders(l, s.app, s.folderId)
            else -> Ops.remove(l, d.item.id)
        }
        fun merge(target: Item, app: String): Item? = when (target) {
            is AppItem -> if (target.app == app) null else FolderItem(target.id, L.apps.byKey[target.app]?.category?.let { c -> if (c == "Other") "Folder" else c } ?: "Folder", listOf(target.app, app))
            is FolderItem -> if (app in target.apps) target else target.copy(apps = target.apps + app)
            else -> null
        }
        when (t) {
            is DropTarget.ToCell -> {
                if (t.page !in out.pages.indices) return null
                val pg = out.pages[t.page]
                var cell = Cell(t.x, t.y, d.w, d.h)
                if (!Ops.fits(pg, cell, cols, rows)) cell = Ops.findFree(pg, d.w, d.h, cols, rows, nearX = t.x, nearY = t.y) ?: return null
                out = out.copy(pages = out.pages.mapIndexed { i, p -> if (i == t.page) p.copy(items = p.items + Placed(d.item, cell)) else p })
            }
            is DropTarget.OnItem -> {
                val app = (d.item as? AppItem)?.app ?: return null
                val tgt = Ops.find(out, t.id) ?: return null
                val merged = merge(tgt, app) ?: return null
                out = Ops.replaceItem(out, merged)
            }
            is DropTarget.ToDock -> {
                if (t.onId != null) {
                    val app = (d.item as? AppItem)?.app ?: return null
                    val tgt = out.dock.firstOrNull { it.id == t.onId } ?: return null
                    out = Ops.replaceItem(out, merge(tgt, app) ?: return null)
                } else {
                    if (d.item !is AppItem && d.item !is FolderItem) return null
                    if (out.dock.size >= L.prefs.dockSize) return null
                    val list = out.dock.toMutableList(); list.add(t.index.coerceIn(0, list.size), d.item)
                    out = out.copy(dock = list)
                }
            }
        }
        return out
    }

    fun endDrag(currentPage: Int) {
        val d = drag ?: return
        val l = L.layout
        val t = target(dragPos, currentPage)
        drag = null; hover = null
        if (l != null) applyDrop(l, d, t)?.let { L.replaceLayout(it) }
        if (d.from is Src.Folder) openFolder = null
    }

    fun cancelDrag() { drag = null; hover = null }
}

/**
 * Touch handling for anything on the Home Screen:
 * tap; long press (menu, then drag if the finger moves); in edit mode drag right away.
 * [pager] is given for widgets so a sideways swipe over a widget still turns the page.
 */
fun Modifier.homeGestures(
    key: Any,
    ui: HomeUi,
    coords: () -> LayoutCoordinates?,
    edit: () -> Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    startDrag: (local: Offset) -> Boolean,
    currentPage: () -> Int,
    pass: PointerEventPass = PointerEventPass.Main,
    pager: PagerState? = null,
    scope: CoroutineScope? = null,
    onHaptic: () -> Unit = {},
    onVertical: ((Float) -> Unit)? = null
): Modifier = pointerInput(key) {
    val slop = viewConfiguration.touchSlop
    val lpTime = viewConfiguration.longPressTimeoutMillis
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = pass)
        if (ui.drag != null) return@awaitEachGesture
        // Widgets keep the touch too (they get it from the Initial pass); everything else claims it.
        if (pass != PointerEventPass.Initial) down.consume()
        val start = down.position
        var outcome = 0 // 0 long press, 1 lifted, 2 moved sideways, 3 moved up/down
        var last = down.position
        val vt = VelocityTracker()
        vt.addPosition(down.uptimeMillis, down.position)
        withTimeoutOrNull(lpTime) {
            while (true) {
                val ev = awaitPointerEvent(pass)
                val ch = ev.changes.firstOrNull { it.id == down.id }
                if (ch == null || !ch.pressed) { outcome = 1; break }
                vt.addPosition(ch.uptimeMillis, ch.position)
                last = ch.position
                val dl = ch.position - start
                if (dl.getDistance() > slop) {
                    outcome = if (abs(dl.x) > abs(dl.y)) 2 else 3
                    if (edit()) ch.consume()
                    break
                }
            }
        }

        suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.trackDrag() {
            try {
                while (true) {
                    val ev = awaitPointerEvent(pass)
                    val ch = ev.changes.firstOrNull { it.id == down.id }
                    if (ch == null) { ui.cancelDrag(); return }
                    coords()?.takeIf { it.isAttached }?.let { ui.dragPos = it.localToRoot(ch.position) }
                    ch.consume()
                    if (!ch.pressed) { ui.endDrag(currentPage()); return }
                }
            } catch (e: CancellationException) {
                if (ui.drag != null) ui.cancelDrag()
                throw e
            }
        }

        fun begin(local: Offset): Boolean {
            if (!startDrag(local)) return false
            coords()?.takeIf { it.isAttached }?.let { ui.dragPos = it.localToRoot(local) }
            return true
        }

        when (outcome) {
            1 -> { onTap() }
            2, 3 -> {
                if (outcome == 3 && !edit() && onVertical != null) {
                    var dy = last.y - start.y
                    while (true) {
                        val ev = awaitPointerEvent(pass)
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        dy = ch.position.y - start.y
                        if (!ch.pressed) break
                    }
                    onVertical(dy)
                } else if (edit()) {
                    if (begin(last)) trackDrag()
                } else if (outcome == 2 && pager != null && scope != null) {
                    // Turn the page by hand (the widget underneath would otherwise keep the swipe).
                    while (true) {
                        val ev = awaitPointerEvent(pass)
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        val dx = ch.position.x - ch.previousPosition.x
                        vt.addPosition(ch.uptimeMillis, ch.position)
                        ch.consume()
                        pager.dispatchRawDelta(-dx)
                        if (!ch.pressed) break
                    }
                    val v = vt.calculateVelocity().x
                    val pos = pager.currentPage + pager.currentPageOffsetFraction
                    val target = when {
                        v < -600f -> floor(pos).toInt() + 1
                        v > 600f -> floor(pos).toInt()
                        else -> pos.roundToInt()
                    }.coerceIn(0, pager.pageCount - 1)
                    scope.launch { pager.animateScrollToPage(target) }
                }
            }
            else -> {
                // Long press.
                onHaptic()
                if (!edit()) onLongPress()
                while (true) {
                    val ev = awaitPointerEvent(pass)
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    ch.consume()
                    if (!ch.pressed) break
                    if ((ch.position - start).getDistance() > slop * 1.5f) {
                        ui.menu = null
                        ui.edit = true
                        if (begin(ch.position)) trackDrag()
                        break
                    }
                }
            }
        }
    }
}
