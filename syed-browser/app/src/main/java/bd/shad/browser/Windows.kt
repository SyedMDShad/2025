package bd.shad.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.SouthEast
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** A tab shown in its own small window on top of the page. Position and size are in pixels. */
class FloatWin(val tab: Tab, x: Float, y: Float, w: Float, h: Float) {
    var x by mutableFloatStateOf(x)
    var y by mutableFloatStateOf(y)
    var w by mutableFloatStateOf(w)
    var h by mutableFloatStateOf(h)
}

/**
 * Which tabs are on screen: 1 to 4 tabs side by side (split screen), plus up to 3 floating windows.
 * Browser.current is the one the address bar and buttons act on.
 */
object Win {
    var split by mutableIntStateOf(1)
        private set
    val panes = mutableStateListOf<Tab>()
    val floats = mutableStateListOf<FloatWin>()
    var areaW = 1080f
    var areaH = 1800f

    fun shows(t: Tab) = t in panes || floats.any { it.tab === t }

    /** Puts a tab on screen: in the pane you are using now, unless it is already showing. */
    fun show(t: Tab) {
        if (shows(t)) return
        if (panes.isEmpty()) { panes.add(t); return }
        val i = panes.indexOf(Browser.current).takeIf { it >= 0 } ?: 0
        panes[i] = t
    }

    private fun spare(incognito: Boolean): Tab =
        Browser.tabs.firstOrNull { !shows(it) && it.incognito == incognito }
            ?: Browser.newTab(incognito = incognito, select = false)

    fun changeSplit(n: Int) {
        val want = n.coerceIn(1, 4)
        val incog = Browser.current?.incognito == true
        while (panes.size < want) {
            val t = spare(incog)
            panes.add(t)
            if (!t.home || t.pendingUrl != null) Browser.ensureWebView(t)
        }
        while (panes.size > want) {
            val drop = panes.lastOrNull { it !== Browser.current } ?: panes.last()
            panes.remove(drop)
        }
        split = want
        val cur = Browser.current
        if (cur == null || !shows(cur)) Browser.current = panes.firstOrNull()
        Browser.bumpView()
        Browser.syncActive()
    }

    /** Returns true when the closed tab was in a split pane or a floating window and focus was handled here. */
    fun remove(t: Tab): Boolean {
        floats.firstOrNull { it.tab === t }?.let { floats.remove(it); return true }
        val i = panes.indexOf(t)
        if (i < 0) return false
        if (panes.size > 1) { panes.removeAt(i); split = panes.size; return true }
        if (Browser.current !== t) { panes[0] = spare(t.incognito); return false }
        return false
    }

    fun float(t: Tab) {
        if (floats.any { it.tab === t }) return
        if (floats.size >= 3) { Browser.toast("Up to 3 floating windows at once"); return }
        val i = panes.indexOf(t)
        if (i >= 0) {
            if (panes.size > 1) { panes.removeAt(i); split = panes.size }
            else {
                val other = spare(t.incognito)
                panes[0] = other
                if (!other.home || other.pendingUrl != null) Browser.ensureWebView(other)
            }
        }
        val n = floats.size
        val w = areaW * 0.72f
        val h = minOf(areaH * 0.42f, w * 1.2f)
        floats.add(FloatWin(t, areaW * 0.06f + n * 40f, areaH * 0.12f + n * 60f, w, h))
        Browser.current = t
        if (!t.home || t.pendingUrl != null) Browser.ensureWebView(t)
        Browser.bumpView()
        Browser.syncActive()
    }

    /** Back from floating into the pane you are using. */
    fun dock(f: FloatWin) {
        floats.remove(f)
        val i = panes.indexOf(Browser.current).takeIf { it >= 0 } ?: 0
        if (panes.isEmpty()) panes.add(f.tab) else panes[i] = f.tab
        Browser.current = f.tab
        Browser.bumpView()
        Browser.syncActive()
    }

    fun closeFloat(f: FloatWin) {
        floats.remove(f)
        if (Browser.current === f.tab) Browser.current = panes.firstOrNull()
        Browser.capture(f.tab)
        Browser.bumpView()
        Browser.syncActive()
    }

    fun snap(f: FloatWin, edge: Float) {
        when {
            f.x <= edge -> { f.x = 0f; f.y = 0f; f.w = areaW / 2; f.h = areaH }
            f.x + f.w >= areaW - edge -> { f.x = areaW / 2; f.y = 0f; f.w = areaW / 2; f.h = areaH }
            f.y <= edge -> { f.x = 0f; f.y = 0f; f.w = areaW; f.h = areaH / 2 }
            f.y + f.h >= areaH - edge -> { f.x = 0f; f.y = areaH / 2; f.w = areaW; f.h = areaH / 2 }
        }
    }
}

/** Makes a tap anywhere inside a pane give it focus, without stopping the tap. */
private fun Modifier.focusOnPress(t: Tab) = this.pointerInput(t) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.type == PointerEventType.Press) Browser.focus(t)
        }
    }
}

@Composable
fun Workspace(page: @Composable (Tab) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        with(density) { Win.areaW = maxWidth.toPx(); Win.areaH = maxHeight.toPx() }
        val panes = Win.panes.toList()
        val landscape = maxWidth > maxHeight
        val gap = 4.dp
        @Composable
        fun Pane(t: Tab, m: Modifier) {
            val focused = panes.size > 1 && Browser.current === t
            val shape = RoundedCornerShape(if (panes.size > 1) 14.dp else 0.dp)
            Box(m.focusOnPress(t).clip(shape)
                .then(if (focused) Modifier.border(2.dp, AccentBrushH, shape) else if (panes.size > 1) Modifier.border(1.dp, Glass.edge(), shape) else Modifier)) {
                key(t.id) { page(t) }
            }
        }
        when (panes.size) {
            0 -> {}
            1 -> Pane(panes[0], Modifier.fillMaxSize())
            2 -> if (landscape) Row(Modifier.fillMaxSize().padding(gap), horizontalArrangement = Arrangement.spacedBy(gap)) {
                Pane(panes[0], Modifier.weight(1f).fillMaxHeight()); Pane(panes[1], Modifier.weight(1f).fillMaxHeight())
            } else Column(Modifier.fillMaxSize().padding(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
                Pane(panes[0], Modifier.weight(1f).fillMaxWidth()); Pane(panes[1], Modifier.weight(1f).fillMaxWidth())
            }
            3 -> if (landscape) Row(Modifier.fillMaxSize().padding(gap), horizontalArrangement = Arrangement.spacedBy(gap)) {
                Pane(panes[0], Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
                    Pane(panes[1], Modifier.weight(1f).fillMaxWidth()); Pane(panes[2], Modifier.weight(1f).fillMaxWidth())
                }
            } else Column(Modifier.fillMaxSize().padding(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
                Pane(panes[0], Modifier.weight(1f).fillMaxWidth())
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Pane(panes[1], Modifier.weight(1f).fillMaxHeight()); Pane(panes[2], Modifier.weight(1f).fillMaxHeight())
                }
            }
            else -> Column(Modifier.fillMaxSize().padding(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Pane(panes[0], Modifier.weight(1f).fillMaxHeight()); Pane(panes[1], Modifier.weight(1f).fillMaxHeight())
                }
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Pane(panes[2], Modifier.weight(1f).fillMaxHeight()); Pane(panes[3], Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
        Win.floats.toList().forEach { f -> key(f.tab.id) { FloatingWindow(f, page) } }
    }
}

@Composable
private fun FloatingWindow(f: FloatWin, page: @Composable (Tab) -> Unit) {
    val d = LocalDensity.current
    val edge = with(d) { 24.dp.toPx() }
    val minW = with(d) { 170.dp.toPx() }
    val minH = with(d) { 140.dp.toPx() }
    val focused = Browser.current === f.tab
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier.offset { IntOffset(f.x.roundToInt(), f.y.roundToInt()) }
            .size(with(d) { f.w.toDp() }, with(d) { f.h.toDp() })
            .shadow(18.dp, shape)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(if (focused) 2.dp else 1.dp, if (focused) AccentBrushH else Glass.edge(), shape)
            .focusOnPress(f.tab)
    ) {
        Column(Modifier.fillMaxSize()) {
            // title bar: drag to move, drop near an edge to snap to that half of the screen
            Row(
                Modifier.fillMaxWidth().height(34.dp).background(AccentBrushH)
                    .pointerInput(f) {
                        detectDragGestures(
                            onDragStart = { Browser.focus(f.tab) },
                            onDragEnd = { Win.snap(f, edge) }
                        ) { change, drag ->
                            change.consume()
                            f.x = (f.x + drag.x).coerceIn(-f.w + minW / 2, Win.areaW - minW / 2)
                            f.y = (f.y + drag.y).coerceIn(0f, Win.areaH - with(d) { 34.dp.toPx() })
                        }
                    }
                    .semantics { contentDescription = "Move window" },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.DragIndicator, null, tint = OnAccent, modifier = Modifier.padding(start = 6.dp).size(18.dp))
                Text(f.tab.label, color = OnAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 6.dp))
                Box(Modifier.size(34.dp).clip(CircleShape).clickable { Win.dock(f) }.semantics { contentDescription = "Full size" },
                    contentAlignment = Alignment.Center) { Icon(Icons.Filled.OpenInFull, null, tint = OnAccent, modifier = Modifier.size(16.dp)) }
                Box(Modifier.size(34.dp).clip(CircleShape).clickable { Win.closeFloat(f) }.semantics { contentDescription = "Close window" },
                    contentAlignment = Alignment.Center) { Icon(Icons.Filled.Close, null, tint = OnAccent, modifier = Modifier.size(18.dp)) }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) { page(f.tab) }
        }
        // corner handle: drag to resize
        Box(
            Modifier.align(Alignment.BottomEnd).size(30.dp).clip(RoundedCornerShape(topStart = 12.dp))
                .background(Color.Black.copy(alpha = 0.35f))
                .pointerInput(f) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        f.w = (f.w + drag.x).coerceIn(minW, Win.areaW - f.x.coerceAtLeast(0f))
                        f.h = (f.h + drag.y).coerceIn(minH, Win.areaH - f.y)
                    }
                }
                .semantics { contentDescription = "Resize window" },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.SouthEast, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
    }
}

fun Win.addPane(t: Tab) {
    if (split >= 4) { Browser.toast("Up to 4 tabs on screen"); return }
    changeSplit(split + 1)
    val last = panes.lastIndex
    val extra = panes[last]
    panes[last] = t
    if (extra !== t && extra.home && extra.webView == null && extra.pendingUrl == null && extra !== Browser.current) Browser.close(extra)
    if (!t.home || t.pendingUrl != null) Browser.ensureWebView(t)
    Browser.bumpView(); Browser.syncActive()
}
