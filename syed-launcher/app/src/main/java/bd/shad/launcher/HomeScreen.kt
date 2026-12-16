package bd.shad.launcher

import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What the Home Screen asks of its activity. */
interface HomeHost {
    fun addWidget(info: AppWidgetProviderInfo?, page: Int)
    fun restoreWidget(item: WidgetItem)
    fun openSettings()
    fun pickWallpaper()
    fun expandNotifications()
    fun setWallpaperOffset(x: Float)
    fun setBlur(on: Boolean)
    fun launch(app: AppInfo, bounds: Rect?)
    fun openClock()
}

val LabelStyle = TextStyle(
    color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
    shadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 1.5f), 5f)
)

private val DockH = 92.dp
private val DotsH = 26.dp

@Composable
fun HomeScreen(ui: HomeUi, host: HomeHost) {
    val layout = L.layout
    val prefs = L.prefs
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    if (layout == null) {
        Box(Modifier.fillMaxSize())
        return
    }
    val homeCount = layout.pages.size
    val pager = rememberPagerState(0) { L.layout?.pages?.size?.plus(1) ?: 2 }
    val libraryPage = homeCount

    // Keeps the pager on a real page when pages are removed.
    LaunchedEffect(homeCount) { if (pager.currentPage > homeCount) pager.scrollToPage(homeCount) }

    // Wallpaper moves gently with the pages.
    LaunchedEffect(Unit) {
        snapshotFlow { pager.currentPage + pager.currentPageOffsetFraction }.collect { pos ->
            val n = (L.layout?.pages?.size ?: 1)
            val x = if (n <= 1) 0.5f else (pos / (n - 1)).coerceIn(0f, 1f)
            host.setWallpaperOffset(if (L.prefs.parallax) x else 0.5f)
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { ui.openFolder != null || ui.search || ui.menu != null || ui.openCategory != null }.collect { host.setBlur(it && L.prefs.blurBehind) }
    }
    // Home button: close what's open, else go to the first page.
    LaunchedEffect(ui.homePress) {
        if (ui.homePress == 0) return@LaunchedEffect
        when {
            ui.overlayOpen -> ui.closeAll()
            ui.edit -> exitEdit(ui)
            else -> pager.animateScrollToPage(0)
        }
    }
    BackHandler(ui.overlayOpen || ui.edit || ui.librarySearch || pager.currentPage != 0) {
        when {
            ui.removeAsk != null -> ui.removeAsk = null
            ui.overlayOpen -> ui.closeAll()
            ui.librarySearch -> ui.librarySearch = false
            ui.edit -> exitEdit(ui)
            else -> scope.launch { pager.animateScrollToPage(0) }
        }
    }
    // While dragging: work out the drop spot and turn pages at the screen edges.
    LaunchedEffect(Unit) {
        snapshotFlow { ui.dragPos to ui.drag }.collect { (p, d) -> ui.hover = if (d == null) null else ui.target(p, pager.currentPage) }
    }
    LaunchedEffect(ui.drag != null) {
        if (ui.drag == null) return@LaunchedEffect
        val edge = with(density) { 28.dp.toPx() }
        while (ui.drag != null) {
            delay(120)
            val x = ui.dragPos.x
            val n = L.layout?.pages?.size ?: 1
            val cur = pager.currentPage
            val dir = when { x < edge -> -1; x > ui.screenW - edge -> 1; else -> 0 }
            if (dir == 0) continue
            delay(520)
            val x2 = ui.dragPos.x
            val still = if (dir < 0) x2 < edge else x2 > ui.screenW - edge
            if (!still || ui.drag == null) continue
            if (dir < 0 && cur > 0) pager.animateScrollToPage(cur - 1)
            else if (dir > 0 && cur < n - 1) pager.animateScrollToPage(cur + 1)
            else if (dir > 0 && cur == n - 1 && (L.layout?.pages?.get(cur)?.items?.any { it.item.id != ui.drag?.item?.id } == true)) {
                L.update { it.copy(pages = it.pages + Page(newId(), emptyList())) }
                delay(60)
                pager.animateScrollToPage(cur + 1)
            }
            delay(350)
        }
    }

    val libFraction = ((pager.currentPage + pager.currentPageOffsetFraction) - (homeCount - 1)).coerceIn(0f, 1f)
    val overlayBlur = prefs.blurBehind && (ui.openFolder != null || ui.search || ui.openCategory != null)
    val blurDp by animateFloatAsState(if (overlayBlur) 22f else 0f, tween(260), label = "blur")
    val view = LocalView.current

    Box(
        Modifier.fillMaxSize().onGloballyPositioned { ui.screenW = it.size.width.toFloat() }
    ) {
        Box(Modifier.fillMaxSize().then(if (blurDp > 0.5f) Modifier.blur(blurDp.dp) else Modifier)) {
            // Pages.
            Box(
                Modifier.fillMaxSize().statusBarsPadding().padding(top = if (ui.edit) 46.dp else 4.dp)
                    .onGloballyPositioned { c ->
                        val b = c.boundsInRoot()
                        with(density) {
                            val bottomReserve = DockH.toPx() + DotsH.toPx() + 22.dp.toPx() + navBarPx(view)
                            val g = Rect(b.left + 10.dp.toPx(), b.top + 6.dp.toPx(), b.right - 10.dp.toPx(), b.bottom - bottomReserve)
                            ui.gridRect = g
                            ui.cellW = g.width / prefs.cols
                            ui.cellH = g.height / prefs.rows
                            ui.cellWdp = ui.cellW / density.density
                            ui.cellHdp = ui.cellH / density.density
                        }
                    }
            ) {
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                    userScrollEnabled = ui.drag == null && !ui.overlayOpen,
                    key = { i -> L.layout?.pages?.getOrNull(i)?.id ?: "library" }
                ) { i ->
                    val l = L.layout
                    if (l != null && i < l.pages.size) {
                        HomePage(i, l.pages[i], ui, host, pager)
                    } else {
                        AppLibrary(ui, host, Modifier.fillMaxSize())
                    }
                }
            }

            // Page dots and the dock fade away on the App Library page.
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 10.dp)
                    .graphicsLayer { alpha = 1f - libFraction; translationY = libFraction * 60f },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PageDots(homeCount, pager, onLibrary = { scope.launch { pager.animateScrollToPage(libraryPage) } })
                Spacer(Modifier.height(8.dp))
                if (libFraction < 0.99f) Dock(ui, host, pager)
            }

            if (ui.edit) EditBar(ui, host, Modifier.align(Alignment.TopCenter))
        }

        // Things that float above the Home Screen.
        val folder = ui.openFolder?.let { id -> layout.allItems().firstOrNull { it.id == id } as? FolderItem }
        if (ui.openFolder != null && folder == null) LaunchedEffect(ui.openFolder) { ui.openFolder = null }
        AnimatedVisibility(folder != null, enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.9f), exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.92f)) {
            if (folder != null) FolderOverlay(folder, ui, host, pager)
        }
        ui.openCategory?.let { cat -> CategoryOverlay(cat, ui, host) }
        AnimatedVisibility(ui.search, enter = fadeIn(tween(180)), exit = fadeOut(tween(150))) { SearchOverlay(ui, host) }
        if (ui.widgetPicker) WidgetPicker(ui.cellWdp, ui.cellHdp, onPick = { info ->
            ui.widgetPicker = false
            host.addWidget(info, pager.currentPage.coerceAtMost(homeCount - 1))
        }, onClose = { ui.widgetPicker = false })
        ui.menu?.let { MenuOverlay(it, ui, host, pager) }
        ui.removeAsk?.let { RemoveAlert(it, ui) }
        DragGhost(ui)
    }
}

private fun navBarPx(view: android.view.View): Float {
    val insets = androidx.core.view.ViewCompat.getRootWindowInsets(view) ?: return 0f
    return insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).bottom.toFloat()
}

/** Swipe down: search (or notifications); swipe up: App Library. */
fun swipeAction(dy: Float, density: Float, ui: HomeUi, host: HomeHost, pager: PagerState, scope: kotlinx.coroutines.CoroutineScope) {
    val limit = 70f * density
    if (dy > limit) {
        if (L.prefs.swipeDown == 1) host.expandNotifications() else ui.search = true
    } else if (dy < -limit) {
        scope.launch { pager.animateScrollToPage(pager.pageCount - 1) }
    }
}

fun exitEdit(ui: HomeUi) {
    ui.edit = false
    ui.resizeWidget = null
    L.update { Ops.dropEmptyPages(it) }
}

/** One Home Screen page: a grid of apps, folders and widgets. */
@Composable
private fun HomePage(index: Int, page: Page, ui: HomeUi, host: HomeHost, pager: PagerState) {
    val prefs = L.prefs
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize()) {
        // Empty space: long press to edit, swipe down for search, swipe up for the App Library.
        Box(Modifier.fillMaxSize().pointerInput(Unit) {
            val slop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var moved: Offset? = null
                var lifted = false
                val res = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id }
                        if (ch == null || !ch.pressed) { lifted = true; break }
                        val d = ch.position - down.position
                        if (d.getDistance() > slop) { moved = d; break }
                    }
                }
                if (lifted) {
                    if (ui.edit) exitEdit(ui)
                    return@awaitEachGesture
                }
                val m = moved
                if (m != null) {
                    if (abs(m.y) > abs(m.x) && !ui.edit) {
                        var total = m
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            total = ch.position - down.position
                            if (!ch.pressed) break
                        }
                        swipeAction(total.y, density.density, ui, host, pager, scope)
                    }
                    return@awaitEachGesture
                }
                if (res == null) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    ui.edit = true
                }
            }
        })
        val g = ui.gridRect
        val w = (ui.cellWdp).dp
        val h = (ui.cellHdp).dp
        val offX = with(density) { 10.dp.roundToPx() }
        val offY = with(density) { 6.dp.roundToPx() }
        // Where the dragged item would land.
        val hv = ui.hover
        val d = ui.drag
        if (d != null && hv is DropTarget.ToCell && hv.page == index) {
            val cw = d.w; val chh = d.h
            Box(
                Modifier.offset { IntOffset(offX + (hv.x * ui.cellW).roundToInt(), offY + (hv.y * ui.cellH).roundToInt()) }
                    .size(w * cw, h * chh).padding(6.dp).clip(RoundedCornerShape(22.dp))
                    .background(Color.White.copy(alpha = 0.16f)).border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
            )
        }
        page.items.forEach { pl ->
            val cell = pl.cell
            if (cell.x + cell.w > prefs.cols || cell.y + cell.h > prefs.rows) return@forEach
            androidx.compose.runtime.key(pl.item.id) {
                Box(
                    Modifier.offset { IntOffset(offX + (cell.x * ui.cellW).roundToInt(), offY + (cell.y * ui.cellH).roundToInt()) }
                        .size(w * cell.w, h * cell.h)
                ) {
                    PlacedItem(pl.item, Src.Page(index), cell.w, cell.h, ui, host, pager, highlight = hv is DropTarget.OnItem && hv.id == pl.item.id)
                }
            }
        }
    }
}

/** Any item on a page or in the dock, with its touch handling. */
@Composable
fun PlacedItem(item: Item, from: Src, w: Int, h: Int, ui: HomeUi, host: HomeHost, pager: PagerState, highlight: Boolean = false, showLabel: Boolean = true) {
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val dragging = ui.drag?.item?.id == item.id
    val app = (item as? AppItem)?.let { L.apps.byKey[it.app] }
    val isWidget = item is WidgetItem
    val boxSize = remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current

    fun bounds(): Rect? = coords?.takeIf { it.isAttached }?.boundsInRoot()

    val gestures = Modifier.homeGestures(
        key = item.id to from,
        ui = ui,
        coords = { coords },
        edit = { ui.edit },
        onTap = {
            if (ui.edit && item !is FolderItem) return@homeGestures
            when (item) {
                is AppItem -> app?.let { host.launch(it, bounds()) }
                is FolderItem -> ui.openFolder = item.id
                is ClockItem -> if (!ui.edit) host.openClock()
                is WidgetItem -> if (item.widgetId < 0 && !ui.edit) host.restoreWidget(item)
            }
        },
        onLongPress = {
            val b = bounds() ?: return@homeGestures
            ui.menu = MenuInfo(
                when (item) {
                    is AppItem -> MenuTarget.HomeApp(item.id, item.app)
                    is FolderItem -> MenuTarget.Folder(item.id)
                    is WidgetItem -> MenuTarget.Widget(item.id)
                    is ClockItem -> MenuTarget.Clock(item.id)
                }, b
            )
        },
        startDrag = { local ->
            ui.menu = null
            ui.drag = DragInfo(item, from, w, h, local, boxSize.value)
            true
        },
        currentPage = { pager.currentPage },
        pass = if (isWidget) PointerEventPass.Initial else PointerEventPass.Main,
        pager = if (isWidget) pager else null,
        scope = scope,
        onHaptic = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
        onVertical = if (isWidget) null else { dy -> swipeAction(dy, density.density, ui, host, pager, scope) }
    )

    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned { coords = it; boxSize.value = it.size }
            .alpha(if (dragging) 0f else 1f)
            .then(gestures)
            .jiggle(ui.edit && !dragging, item.id),
        contentAlignment = Alignment.TopCenter
    ) {
        ItemVisual(item, w, h, highlight, showLabel)
        if (ui.edit && !dragging) {
            MinusBadge(Modifier.align(Alignment.TopStart).padding(start = if (w == 1) 6.dp else 0.dp)) {
                ui.removeAsk = when (item) {
                    is AppItem -> MenuTarget.HomeApp(item.id, item.app)
                    is FolderItem -> MenuTarget.Folder(item.id)
                    is WidgetItem -> MenuTarget.Widget(item.id)
                    is ClockItem -> MenuTarget.Clock(item.id)
                }
            }
        }
    }
}

/** How an item looks (also used for the dragged copy). */
@Composable
fun ItemVisual(item: Item, w: Int, h: Int, highlight: Boolean = false, showLabel: Boolean = true) {
    val prefs = L.prefs
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val boxW = maxWidth; val boxH = maxHeight
        val iconSize = iconSizeFor(maxWidth, maxHeight)
        when (item) {
            is AppItem -> {
                val app = L.apps.byKey[item.app]
                Column(Modifier.fillMaxSize().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.scale(if (highlight) 1.12f else 1f)) {
                        if (app != null) AppIcon(app, iconSize)
                        else Box(Modifier.size(iconSize).clip(Squircle).background(Glass.homeFill))
                    }
                    if (showLabel && prefs.showLabels) {
                        Spacer(Modifier.height(5.dp))
                        Text(app?.label ?: "App", style = LabelStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
                    }
                }
            }
            is FolderItem -> {
                Column(Modifier.fillMaxSize().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    FolderIcon(item, iconSize, highlight)
                    if (showLabel && prefs.showLabels) {
                        Spacer(Modifier.height(5.dp))
                        Text(item.name, style = LabelStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
                    }
                }
            }
            is WidgetItem -> Box(Modifier.fillMaxSize().padding(6.dp).clip(RoundedCornerShape(24.dp))) {
                AndroidWidget(item, boxW - 12.dp, boxH - 12.dp)
            }
            is ClockItem -> ClockFace(Modifier.fillMaxSize().padding(6.dp))
        }
    }
}

fun iconSizeFor(cellW: Dp, cellH: Dp): Dp {
    val want = 58.dp * L.prefs.iconScale
    return minOf(want, cellW * 0.8f, cellH * (if (L.prefs.showLabels) 0.66f else 0.8f))
}

@Composable
fun FolderIcon(f: FolderItem, size: Dp, highlight: Boolean = false) {
    val apps = f.apps.mapNotNull { L.apps.byKey[it] }.take(9)
    Box(
        Modifier.size(size).scale(if (highlight) 1.12f else 1f).clip(Squircle)
            .background(Glass.homeFillStrong).border(1.dp, Glass.homeEdge, Squircle)
            .padding(size * 0.11f)
    ) {
        val mini = (size * 0.78f) / 3f
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
            for (r in 0 until 3) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (c in 0 until 3) {
                    val a = apps.getOrNull(r * 3 + c)
                    if (a != null) AppIcon(a, mini * 0.86f) else Spacer(Modifier.size(mini * 0.86f))
                }
            }
        }
    }
}

@Composable
private fun MinusBadge(modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(24.dp).clip(CircleShape).background(Color(0xFF3A3D44).copy(alpha = 0.92f))
            .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Box(Modifier.size(10.dp, 2.5.dp).clip(RoundedCornerShape(2.dp)).background(Color.White)) }
}

@Composable
private fun Modifier.jiggle(on: Boolean, id: String): Modifier {
    if (!on) return this
    val t = rememberInfiniteTransition(label = "jiggle")
    val phase = (id.hashCode() and 0xff) % 2 == 0
    val a by t.animateFloat(
        if (phase) -1.4f else 1.4f, if (phase) 1.4f else -1.4f,
        infiniteRepeatable(tween(130 + (id.hashCode() and 0x3f), easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "a"
    )
    return this.rotate(a)
}

@Composable
private fun PageDots(count: Int, pager: PagerState, onLibrary: () -> Unit) {
    Row(
        Modifier.height(DotsH).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.12f)).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (i in 0 until count) {
            val on = pager.currentPage == i
            Box(Modifier.size(7.dp).clip(CircleShape).background(Color.White.copy(alpha = if (on) 1f else 0.42f)))
        }
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = if (pager.currentPage == count) 1f else 0.42f)).clickable(onClick = onLibrary))
    }
}

@Composable
private fun Dock(ui: HomeUi, host: HomeHost, pager: PagerState) {
    val l = L.layout ?: return
    val prefs = L.prefs
    val shape = RoundedCornerShape(34.dp)
    val hv = ui.hover
    val hovering = hv is DropTarget.ToDock
    Box(
        Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(DockH).clip(shape)
            .background(if (hovering) Glass.homeFillStrong else Glass.homeFill)
            .border(if (hovering) 1.5.dp else 1.dp, Glass.homeEdge, shape)
            .onGloballyPositioned { ui.dockRect = it.boundsInRoot() }
            .pointerInput(Unit) { detectLongPressEmpty { ui.edit = true } }
    ) {
        val n = prefs.dockSize.coerceAtLeast(1)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val slot = maxWidth / n
            val items = l.dock
            val shown = items
            val total = slot * shown.size
            Row(Modifier.align(Alignment.Center).width(total), verticalAlignment = Alignment.CenterVertically) {
                shown.forEach { item ->
                    androidx.compose.runtime.key(item.id) {
                        Box(Modifier.width(slot).height(DockH)) {
                            PlacedItem(item, Src.Dock, 1, 1, ui, host, pager, highlight = hv is DropTarget.ToDock && hv.onId == item.id, showLabel = false)
                        }
                    }
                }
            }
        }
    }
}

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectLongPressEmpty(onLong: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = true)
        val r = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!ch.pressed || ch.isConsumed || (ch.position - down.position).getDistance() > viewConfiguration.touchSlop) break
            }
            true
        }
        if (r == null) onLong()
    }
}

@Composable
private fun EditBar(ui: HomeUi, host: HomeHost, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassPill(Icons.Filled.Add, "Widget") { ui.widgetPicker = true }
        Spacer(Modifier.width(8.dp))
        GlassPill(Icons.Filled.Wallpaper, "Wallpaper") { host.pickWallpaper() }
        Spacer(Modifier.width(8.dp))
        GlassPill(Icons.Filled.Settings, null) { host.openSettings() }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.clip(RoundedCornerShape(50)).background(HoloBrushH).border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(50))
                .clickable { exitEdit(ui) }.padding(horizontal = 18.dp, vertical = 9.dp)
        ) { Text("Done", color = HoloInk, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold)) }
    }
}

@Composable
fun GlassPill(icon: ImageVector, text: String?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape).background(Glass.homeFillStrong).border(1.dp, Glass.homeEdge, shape).clickable(onClick = onClick)
            .padding(horizontal = if (text == null) 10.dp else 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, text, tint = Color.White, modifier = Modifier.size(18.dp))
        if (text != null) {
            Spacer(Modifier.width(6.dp))
            Text(text, color = Color.White, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold))
        }
    }
}

@Composable
private fun DragGhost(ui: HomeUi) {
    val d = ui.drag ?: return
    val density = LocalDensity.current
    val (wDp, hDp) = with(density) { d.size.width.toDp() to d.size.height.toDp() }
    Box(
        Modifier.offset { IntOffset((ui.dragPos.x - d.touch.x).roundToInt(), (ui.dragPos.y - d.touch.y).roundToInt()) }
            .size(wDp, hDp).graphicsLayer { scaleX = 1.1f; scaleY = 1.1f; alpha = 0.95f }
    ) { ItemVisual(d.item, d.w, d.h, showLabel = d.from !is Src.Dock) }
}

/** An open folder: its name and its apps, on frosted glass. */
@Composable
private fun FolderOverlay(f: FolderItem, ui: HomeUi, host: HomeHost, pager: PagerState) {
    val dragging = ui.drag != null
    val shape = RoundedCornerShape(38.dp)
    var name by remember(f.id) { mutableStateOf(f.name) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(ui.folderRename) { if (ui.folderRename) runCatching { focus.requestFocus() } }
    fun saveName() {
        val n = name.trim().ifBlank { "Folder" }
        if (n != f.name) L.update { Ops.replaceItem(it, f.copy(name = n)) }
    }
    Box(
        Modifier.fillMaxSize().alpha(if (dragging) 0f else 1f).background(Color.Black.copy(alpha = 0.28f))
            .clickable(interactionSource = null, indication = null) { saveName(); ui.openFolder = null; ui.folderRename = false },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 26.dp)) {
            if (ui.edit || ui.folderRename) {
                BasicTextField(
                    name, { name = it.take(30) }, singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                    cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.widthIn(min = 120.dp, max = 300.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.18f))
                        .padding(horizontal = 14.dp, vertical = 6.dp).focusRequester(focus)
                )
            } else {
                Text(f.name, color = Color.White, style = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.SemiBold, shadow = LabelStyle.shadow),
                    modifier = Modifier.clickable(interactionSource = null, indication = null) { ui.folderRename = true })
            }
            Spacer(Modifier.height(16.dp))
            val cols = 4
            val rows = (f.apps.size + cols - 1) / cols
            Box(
                Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.24f)).border(1.dp, Glass.homeEdge, shape)
                    .clickable(interactionSource = null, indication = null) {}
                    .padding(vertical = 16.dp, horizontal = 8.dp)
            ) {
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                    for (r in 0 until rows) Row(Modifier.fillMaxWidth()) {
                        for (c in 0 until cols) {
                            val key = f.apps.getOrNull(r * cols + c)
                            Box(Modifier.weight(1f).height(104.dp)) {
                                if (key != null) androidx.compose.runtime.key(key) { FolderAppTile(f, key, ui, host, pager) }
                            }
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun FolderAppTile(f: FolderItem, key: String, ui: HomeUi, host: HomeHost, pager: PagerState) {
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val haptic = LocalHapticFeedback.current
    val app = L.apps.byKey[key]
    val sizeState = remember { mutableStateOf(IntSize.Zero) }
    val dragging = ui.drag?.let { it.from is Src.Folder && (it.from as Src.Folder).app == key } == true
    Box(
        Modifier.fillMaxSize().onGloballyPositioned { coords = it; sizeState.value = it.size }
            .alpha(if (dragging) 0f else 1f)
            .homeGestures(
                key = f.id + key, ui = ui, coords = { coords }, edit = { ui.edit },
                onTap = { if (!ui.edit) app?.let { host.launch(it, coords?.boundsInRoot()) } },
                onLongPress = { coords?.boundsInRoot()?.let { b -> ui.menu = MenuInfo(MenuTarget.FolderApp(f.id, key), b) } },
                startDrag = { local -> ui.drag = DragInfo(AppItem(newId(), key), Src.Folder(f.id, key), 1, 1, local, sizeState.value); true },
                currentPage = { pager.currentPage },
                onHaptic = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            )
            .jiggle(ui.edit, key),
        contentAlignment = Alignment.TopCenter
    ) {
        ItemVisual(AppItem("f", key), 1, 1)
    }
}

/** The long-press menu: an app's own shortcuts and what can be done with the item. */
@Composable
private fun MenuOverlay(m: MenuInfo, ui: HomeUi, host: HomeHost, pager: PagerState) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val conf = LocalConfiguration.current
    val l = L.layout ?: return
    val t = m.target
    val appKey = when (t) { is MenuTarget.HomeApp -> t.app; is MenuTarget.FolderApp -> t.app; is MenuTarget.LibraryApp -> t.app; else -> null }
    val app = appKey?.let { L.apps.byKey[it] }
    val shortcuts = remember(appKey) { app?.let { L.apps.shortcuts(it) } ?: emptyList() }
    var resize by remember { mutableStateOf(false) }
    fun close() { ui.menu = null }

    data class Row2(val text: String, val icon: ImageVector, val danger: Boolean = false, val act: () -> Unit)
    val rows = mutableListOf<Row2>()
    when (t) {
        is MenuTarget.HomeApp, is MenuTarget.FolderApp, is MenuTarget.LibraryApp -> {
            if (t !is MenuTarget.LibraryApp) rows += Row2("Edit Home Screen", Icons.Filled.GridView) { close(); ui.openFolder = null; ui.edit = true }
            if (t is MenuTarget.LibraryApp && appKey != null && appKey !in l.appsOnHome())
                rows += Row2("Add to Home Screen", Icons.Filled.AddToHomeScreen) {
                    close(); L.update { Ops.addApp(it, appKey, L.prefs.cols, L.prefs.rows, 0) }
                    android.widget.Toast.makeText(ctx, "Added to your Home Screen", android.widget.Toast.LENGTH_SHORT).show()
                }
            app?.let { a -> rows += Row2("App Info", Icons.Filled.Info) { close(); L.apps.appInfo(a) } }
            if (t is MenuTarget.HomeApp) rows += Row2("Remove from Home", Icons.Filled.RemoveCircleOutline, true) { close(); ui.removeAsk = t }
            if (t is MenuTarget.FolderApp) rows += Row2("Remove from Folder", Icons.Filled.RemoveCircleOutline, true) {
                close(); L.update { Ops.removeAppFromFolders(it, t.app, t.folderId) }
            }
            if (t is MenuTarget.LibraryApp) rows += Row2("Hide App", Icons.Filled.VisibilityOff) { close(); ui.removeAsk = MenuTarget.LibraryApp("hide:" + t.app) }
            app?.takeIf { it.canUninstall }?.let { a -> rows += Row2("Uninstall", Icons.Filled.Delete, true) { close(); L.apps.uninstall(a) } }
        }
        is MenuTarget.Folder -> {
            rows += Row2("Rename", Icons.Filled.Edit) { close(); ui.openFolder = t.id; ui.folderRename = true }
            rows += Row2("Edit Home Screen", Icons.Filled.GridView) { close(); ui.edit = true }
            rows += Row2("Remove Folder", Icons.Filled.RemoveCircleOutline, true) { close(); ui.removeAsk = t }
        }
        is MenuTarget.Widget -> {
            val w = Ops.find(l, t.id) as? WidgetItem
            val info = w?.let { WidgetTools.findProvider(ctx, it.provider, it.userSerial) }
            if (WidgetTools.sizeOptions(info, L.prefs.cols, L.prefs.rows).size > 1) rows += Row2("Resize", Icons.Filled.AspectRatio) { resize = true }
            rows += Row2("Edit Home Screen", Icons.Filled.GridView) { close(); ui.edit = true }
            rows += Row2("Remove Widget", Icons.Filled.RemoveCircleOutline, true) { close(); ui.removeAsk = t }
        }
        is MenuTarget.Clock -> {
            rows += Row2("Edit Home Screen", Icons.Filled.GridView) { close(); ui.edit = true }
            rows += Row2("Remove Widget", Icons.Filled.RemoveCircleOutline, true) { close(); ui.removeAsk = t }
        }
    }

    val screenH = with(density) { conf.screenHeightDp.dp.toPx() }
    val below = m.anchor.bottom < screenH * 0.58f
    val menuW = 250.dp
    val x = with(density) { m.anchor.center.x - menuW.toPx() / 2 }.coerceIn(with(density) { 12.dp.toPx() }, with(density) { conf.screenWidthDp.dp.toPx() - menuW.toPx() - 12.dp.toPx() })
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)).clickable(interactionSource = null, indication = null) { close() }
    ) {
        val shape = RoundedCornerShape(20.dp)
        val panel = Modifier.width(menuW).clip(shape)
            .background(if (isDark()) Color(0xFF2A2C32).copy(alpha = 0.95f) else Color(0xFFF6F5F9).copy(alpha = 0.96f))
            .border(1.dp, Glass.edge(), shape)
            .clickable(interactionSource = null, indication = null) {}
        var panelH by remember { mutableStateOf(0) }
        Column(
            Modifier.offset {
                val y = if (below) m.anchor.bottom + 10f else m.anchor.top - panelH - 10f
                IntOffset(x.roundToInt(), y.roundToInt().coerceAtLeast(40))
            }.then(panel).onGloballyPositioned { panelH = it.size.height }
        ) {
            if (resize) {
                val w = Ops.find(l, (t as MenuTarget.Widget).id) as? WidgetItem
                val info = w?.let { WidgetTools.findProvider(ctx, it.provider, it.userSerial) }
                Text("Widget size", style = androidx.compose.material3.MaterialTheme.typography.titleSmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(14.dp))
                WidgetTools.sizeOptions(info, L.prefs.cols, L.prefs.rows).forEach { (cw, chh) ->
                    MenuRow("$cw × $chh", Icons.Filled.AspectRatio, false) {
                        close()
                        if (w != null) resizeItem(ctx, w.id, cw, chh)
                    }
                }
            } else {
                shortcuts.forEach { s ->
                    val icon = remember(s.id) { L.apps.shortcutIcon(s)?.let { L.icons.drawableBitmap(it, 72) } }
                    MenuRowImg(s.shortLabel?.toString() ?: "", icon) { close(); L.apps.startShortcut(s) }
                }
                if (shortcuts.isNotEmpty()) Box(Modifier.fillMaxWidth().height(6.dp).background(Color.Black.copy(alpha = 0.06f)))
                rows.forEachIndexed { i, r ->
                    if (i > 0) SoftDivider()
                    MenuRow(r.text, r.icon, r.danger, r.act)
                }
            }
        }
    }
}

@Composable
private fun MenuRow(text: String, icon: ImageVector, danger: Boolean, onClick: () -> Unit) {
    val c = if (danger) DangerRed else androidx.compose.material3.MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = c, style = TextStyle(fontSize = 16.sp), modifier = Modifier.weight(1f))
        Icon(icon, null, tint = c, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun MenuRowImg(text: String, img: ImageBitmap?, onClick: () -> Unit) {
    val c = androidx.compose.material3.MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = c, style = TextStyle(fontSize = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (img != null) Image(img, null, Modifier.size(22.dp))
    }
}

fun resizeItem(ctx: android.content.Context, id: String, w: Int, h: Int) {
    val prefs = L.prefs
    var ok = true
    L.update { l ->
        val pi = Ops.pageOf(l, id)
        if (pi < 0) return@update l
        val page = l.pages[pi]
        val pl = page.items.first { it.item.id == id }
        var cell = pl.cell.copy(w = w, h = h)
        if (cell.x + w > prefs.cols) cell = cell.copy(x = prefs.cols - w)
        if (cell.y + h > prefs.rows) cell = cell.copy(y = prefs.rows - h)
        if (!Ops.fits(page, cell, prefs.cols, prefs.rows, exceptId = id)) {
            cell = Ops.findFree(page, w, h, prefs.cols, prefs.rows, exceptId = id, nearX = pl.cell.x, nearY = pl.cell.y) ?: run { ok = false; return@update l }
        }
        l.copy(pages = l.pages.mapIndexed { i, p -> if (i == pi) p.copy(items = p.items.map { if (it.item.id == id) it.copy(cell = cell) else it }) else p })
    }
    if (!ok) android.widget.Toast.makeText(ctx, "There isn't room on this page for that size", android.widget.Toast.LENGTH_SHORT).show()
}

/** iOS-style confirmation before something leaves the Home Screen. */
@Composable
private fun RemoveAlert(t: MenuTarget, ui: HomeUi) {
    val l = L.layout ?: return
    fun done() { ui.removeAsk = null }
    when (t) {
        is MenuTarget.HomeApp -> {
            val name = L.apps.byKey[t.app]?.label ?: "this app"
            GlassAlert("Remove “$name”?", "It stays in your App Library, so you can add it back any time.", listOf(
                AlertButton("Remove from Home Screen", danger = true) { done(); L.update { Ops.remove(it, t.id) } },
                AlertButton("Cancel", bold = true) { done() }
            ), ::done)
        }
        is MenuTarget.Folder -> {
            val f = Ops.find(l, t.id) as? FolderItem
            GlassAlert("Remove “${f?.name ?: "Folder"}”?", "The folder leaves your Home Screen. Its apps stay in the App Library.", listOf(
                AlertButton("Remove Folder", danger = true) { done(); L.update { Ops.remove(it, t.id) } },
                AlertButton("Cancel", bold = true) { done() }
            ), ::done)
        }
        is MenuTarget.Widget, is MenuTarget.Clock -> {
            val id = if (t is MenuTarget.Widget) t.id else (t as MenuTarget.Clock).id
            GlassAlert("Remove this widget?", "You can add it again from the widget gallery.", listOf(
                AlertButton("Remove", danger = true) {
                    done()
                    L.update { Ops.remove(it, id) }
                    L.cleanupWidgetIds()
                },
                AlertButton("Cancel", bold = true) { done() }
            ), ::done)
        }
        is MenuTarget.LibraryApp -> {
            val key = t.app.removePrefix("hide:")
            val name = L.apps.byKey[key]?.label ?: "this app"
            GlassAlert("Hide “$name”?", "It leaves your Home Screen, App Library and search. Settings › Hidden Apps brings it back.", listOf(
                AlertButton("Hide App", danger = true) {
                    done()
                    L.prefs.setHidden(key, true)
                    L.update { lay ->
                        var out = Ops.removeAppFromFolders(lay, key)
                        out.allItems().filter { it is AppItem && it.app == key }.forEach { out = Ops.remove(out, it.id) }
                        out
                    }
                },
                AlertButton("Cancel", bold = true) { done() }
            ), ::done)
        }
        is MenuTarget.FolderApp -> done()
    }
}

/** Swipe down: search apps, or the web. */
@Composable
private fun SearchOverlay(ui: HomeUi, host: HomeHost) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(120); runCatching { focus.requestFocus() } }
    val hidden = L.prefs.hidden
    val apps = L.apps.apps.filter { it.key !in hidden }
    val results = remember(q, apps) { searchApps(apps, q) }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
            .clickable(interactionSource = null, indication = null) { ui.search = false }
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
            SearchPill(q, { q = it }, "Search apps and the web", onHome = true, focus = focus)
            Spacer(Modifier.height(18.dp))
            if (q.isBlank()) {
                Text("Suggestions", color = Color.White.copy(alpha = 0.85f), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold))
                Spacer(Modifier.height(10.dp))
            }
            val shown = if (q.isBlank()) suggestions(apps, 8) else results.take(16)
            AppGridSimple(shown, cols = 4, onTap = { a, b -> ui.search = false; host.launch(a, b) }, onLong = { a, b -> ui.menu = MenuInfo(MenuTarget.LibraryApp(a.key), b) })
            if (q.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                val shape = RoundedCornerShape(18.dp)
                Row(
                    Modifier.fillMaxWidth().clip(shape).background(Glass.homeFillStrong).border(1.dp, Glass.homeEdge, shape)
                        .clickable { ui.search = false; webSearch(ctx, q) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Search, null, tint = Color.White, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Search the web for “$q”", color = Color.White, style = TextStyle(fontSize = 16.sp), maxLines = 2)
                }
                if (results.isEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("No apps match.", color = Color.White.copy(alpha = 0.8f), style = TextStyle(fontSize = 14.sp))
                }
            }
        }
    }
}

fun searchApps(apps: List<AppInfo>, q: String): List<AppInfo> {
    val s = q.trim().lowercase()
    if (s.isEmpty()) return emptyList()
    return apps.filter { it.label.lowercase().contains(s) || it.pkg.lowercase().contains(s) }
        .sortedWith(compareBy<AppInfo>({ !it.label.lowercase().startsWith(s) }, { !it.label.lowercase().split(' ').any { w -> w.startsWith(s) } }, { it.label.lowercase() }))
}

fun suggestions(apps: List<AppInfo>, n: Int): List<AppInfo> {
    val counts = L.prefs.launches
    val used = apps.filter { (counts[it.key] ?: 0) > 0 }.sortedByDescending { counts[it.key] ?: 0 }
    return (used + apps.sortedByDescending { it.installTime }).distinctBy { it.key }.take(n)
}

fun webSearch(ctx: android.content.Context, q: String) {
    val i = android.content.Intent(android.content.Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, q)
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    val ok = runCatching { ctx.startActivity(i) }.isSuccess
    if (!ok) runCatching {
        ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
            android.net.Uri.parse("https://www.google.com/search?q=" + android.net.Uri.encode(q))).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** A simple grid of app icons with labels, white on the wallpaper. */
@Composable
fun AppGridSimple(apps: List<AppInfo>, cols: Int, onTap: (AppInfo, Rect?) -> Unit, onLong: (AppInfo, Rect) -> Unit, dark: Boolean = false) {
    val rows = (apps.size + cols - 1) / cols
    val haptic = LocalHapticFeedback.current
    Column {
        for (r in 0 until rows) Row(Modifier.fillMaxWidth()) {
            for (c in 0 until cols) {
                val a = apps.getOrNull(r * cols + c)
                Box(Modifier.weight(1f).height(98.dp), contentAlignment = Alignment.TopCenter) {
                    if (a != null) androidx.compose.runtime.key(a.key) {
                        var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                        Column(
                            Modifier.fillMaxSize().onGloballyPositioned { coords = it }
                                .pointerInput(a.key) {
                                    detectTapGestures(
                                        onTap = { onTap(a, coords?.boundsInRoot()) },
                                        onLongPress = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); coords?.boundsInRoot()?.let { b -> onLong(a, b) } }
                                    )
                                },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(Modifier.height(6.dp))
                            AppIcon(a, 56.dp)
                            Spacer(Modifier.height(5.dp))
                            Text(a.label, style = if (dark) LabelStyle.copy(color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface, shadow = null) else LabelStyle,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
                        }
                    }
                }
            }
        }
    }
}
