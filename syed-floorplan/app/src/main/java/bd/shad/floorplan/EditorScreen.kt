package bd.shad.floorplan

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bathtub
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ElectricalServices
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Rotate90DegreesCw
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Weekend
import androidx.compose.material.icons.filled.Window
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private enum class Sheet { NONE, MENU, FLOORS, SETTINGS, SUMMARY, EXPORT, HELP }

@Composable
fun EditorScreen(planId: String, onBack: () -> Unit) {
    val start = remember(planId) { Repo.get(planId) }
    if (start == null) { LaunchedEffect(Unit) { onBack() }; return }
    val density = LocalDensity.current.density
    val ed = remember(planId) { Editor(start, density) }
    val dark = isDark()
    val pal = remember(dark) { if (dark) Palette.dark() else Palette.light() }
    var sheet by remember { mutableStateOf(Sheet.NONE) }

    BackHandler {
        when {
            sheet != Sheet.NONE -> sheet = Sheet.NONE
            ed.pendingText != null -> ed.pendingText = null
            ed.sel != null -> ed.sel = null
            ed.tool != Tool.SELECT -> { ed.tool = Tool.SELECT; ed.wireStart = null }
            else -> onBack()
        }
    }

    LaunchedEffect(ed.flashAt) { if (ed.flash.isNotEmpty()) { delay(2600); ed.flash = "" } }

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier.fillMaxSize()
                .onSizeChanged { ed.onSize(it.width.toFloat(), it.height.toFloat()) }
                .pointerInput(ed) { planGestures(ed) }
                .semantics { contentDescription = "Plan drawing" }
        ) {
            val opts = RenderOpts(
                pal, ed.units, ed.plan.wallThick, density, ed.showDims, ed.showFurn, ed.showElec,
                ed.elecFocus, ed.snapLevel != 0, ed.sel, ed.wireStart
            )
            val f = ed.floor; val v = ed.view
            drawIntoCanvas { Renderer.draw(it.nativeCanvas, f, v, opts, size.width, size.height) }
        }

        // ---------- top ----------
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp)) {
            TopBar(ed, onBack = onBack, onFloors = { sheet = Sheet.FLOORS }, onMenu = { sheet = Sheet.MENU })
            Spacer(Modifier.size(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    AnimatedVisibility(ed.flash.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) { Pill(ed.flash, warn = true) }
                    if (ed.flash.isEmpty()) toolHint(ed)?.let { Pill(it) }
                }
                Spacer(Modifier.width(8.dp))
                SideButtons(ed)
            }
        }

        // ---------- bottom ----------
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().imePadding()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            val s = ed.sel
            if (s != null && ed.tool == Tool.SELECT && ed.exists(s)) {
                PropsPanel(ed, s)
                Spacer(Modifier.size(8.dp))
            } else {
                SubTypes(ed)
            }
            ToolBar(ed)
        }
    }

    ed.pendingText?.let {
        TextDialog(onAdd = { t -> ed.placeText(t) }, onDismiss = { ed.pendingText = null })
    }

    when (sheet) {
        Sheet.MENU -> MenuSheet(ed, onPick = { sheet = it }, onDismiss = { sheet = Sheet.NONE })
        Sheet.FLOORS -> FloorsSheet(ed) { sheet = Sheet.NONE }
        Sheet.SETTINGS -> PlanSettingsSheet(ed) { sheet = Sheet.NONE }
        Sheet.SUMMARY -> SummaryPage(ed) { sheet = Sheet.NONE }
        Sheet.EXPORT -> ExportSheet(ed) { sheet = Sheet.NONE }
        Sheet.HELP -> HelpSheet { sheet = Sheet.NONE }
        Sheet.NONE -> {}
    }
}

/** One finger draws or moves with the current tool; two fingers zoom and pan. */
private suspend fun PointerInputScope.planGestures(ed: Editor) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val start = down.position
        val slop = viewConfiguration.touchSlop
        var act: DragAct? = null
        var before: Plan? = null
        var moved = false
        var multi = false
        while (true) {
            val ev = awaitPointerEvent()
            val pressed = ev.changes.filter { it.pressed }
            if (pressed.isEmpty()) {
                if (!multi) {
                    if (!moved) ed.tap(start.x, start.y)
                    else { act?.end(); before?.let { ed.finishDrag(it) } }
                }
                break
            }
            if (pressed.size >= 2) {
                if (!multi) {
                    multi = true
                    before?.let { if (moved) ed.cancelDrag(it) }
                    act = null
                }
                val zoom = ev.calculateZoom()
                val pan = ev.calculatePan()
                val c = ev.calculateCentroid(useCurrent = true)
                if (c != Offset.Unspecified) ed.zoomAt(zoom, c.x, c.y)
                ed.panBy(pan.x, pan.y)
                ev.changes.forEach { it.consume() }
                continue
            }
            if (multi) continue
            val ch = pressed[0]
            if (!moved && (ch.position - start).getDistance() > slop) {
                moved = true
                before = ed.plan
                act = ed.beginDrag(start.x, start.y)
            }
            if (moved) { act?.move(ch.position.x, ch.position.y); ch.consume() }
        }
    }
}

private fun toolHint(ed: Editor): String? = when (ed.tool) {
    Tool.SELECT -> if (ed.floor.isEmpty()) "Pick Room below, then drag on the grid to draw your first room." else null
    Tool.ROOM -> "Drag to draw a room, or tap to drop one."
    Tool.WALL -> "Drag to draw a wall."
    Tool.DOOR -> "Tap on a wall to put a door there."
    Tool.WINDOW -> "Tap on a wall to put a window there."
    Tool.ITEM -> "Tap where the ${Items.of(ed.itemKind).name.lowercase(Locale.US)} goes."
    Tool.ELEC -> "Tap to place each ${ElecKinds.of(ed.elecKind).name.lowercase(Locale.US)}."
    Tool.WIRE -> if (ed.wireStart == null) "Tap a board or point to start a wire." else "Tap the next point. Tap empty space to stop."
    Tool.TEXT -> "Tap where the text goes."
    Tool.MEASURE -> "Drag to measure a distance."
}

@Composable
private fun Pill(text: String, warn: Boolean = false) {
    val shape = RoundedCornerShape(50)
    Text(
        text,
        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
        color = if (warn) Color.White else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.clip(shape)
            .background(if (warn) SolidColor(Azure) else SolidColor(Glass.strongFill()))
            .border(1.dp, Glass.edge(), shape).padding(horizontal = 14.dp, vertical = 8.dp),
        maxLines = 2
    )
}

@Composable
private fun TopBar(ed: Editor, onBack: () -> Unit, onFloors: () -> Unit, onMenu: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MiniIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack, tint = MaterialTheme.colorScheme.onSurface)
        Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onFloors).padding(horizontal = 6.dp, vertical = 2.dp)) {
            Text(ed.plan.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${ed.floor.name} · ${Fmt.area(ed.floor.area, ed.units)}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Filled.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            }
        }
        val on = MaterialTheme.colorScheme.onSurface
        val off = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
        MiniIcon(Icons.AutoMirrored.Filled.Undo, "Undo", { ed.undo() }, tint = if (ed.canUndo) on else off)
        MiniIcon(Icons.AutoMirrored.Filled.Redo, "Redo", { ed.redo() }, tint = if (ed.canRedo) on else off)
        MiniIcon(Icons.Filled.MoreHoriz, "More", onMenu, tint = on)
    }
}

@Composable
private fun SideButtons(ed: Editor) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassCircleButton(Icons.Filled.FitScreen, "Fit to screen", { ed.fit() }, size = 42.dp)
        ToggleCircle(Icons.Filled.Straighten, "Show sizes", ed.showDims) { ed.showDims = it; Prefs.showDims = it }
        ToggleCircle(Icons.Filled.Weekend, "Show furniture", ed.showFurn) { ed.showFurn = it; Prefs.showFurniture = it }
        ToggleCircle(Icons.Filled.Bolt, "Show electric", ed.showElec) { ed.showElec = it; Prefs.showElec = it }
    }
}

@Composable
private fun ToggleCircle(icon: ImageVector, desc: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Box(
        Modifier.size(42.dp).clip(CircleShape)
            .background(if (on) AccentBrushH else SolidColor(Glass.strongFill()))
            .border(1.dp, Glass.edge(), CircleShape)
            .clickable { onChange(!on) }.semantics { contentDescription = desc + if (on) " on" else " off" },
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = if (on) OnAccent else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) }
}

private fun toolIcon(t: Tool): ImageVector = when (t) {
    Tool.SELECT -> Icons.Filled.TouchApp
    Tool.ROOM -> Icons.Filled.CropSquare
    Tool.WALL -> Icons.Filled.HorizontalRule
    Tool.DOOR -> Icons.Filled.DoorFront
    Tool.WINDOW -> Icons.Filled.Window
    Tool.ITEM -> Icons.Filled.Bathtub
    Tool.ELEC -> Icons.Filled.ElectricalServices
    Tool.WIRE -> Icons.Filled.Cable
    Tool.TEXT -> Icons.Filled.TextFields
    Tool.MEASURE -> Icons.Filled.Straighten
}

@Composable
private fun ToolBar(ed: Editor) {
    val shape = RoundedCornerShape(24.dp)
    // Two rows of five, so every tool is always in sight.
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape).padding(5.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Tool.entries.chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                row.forEach { t ->
                    val sel = ed.tool == t
                    val s = RoundedCornerShape(16.dp)
                    Column(
                        Modifier.weight(1f).clip(s)
                            .background(if (sel) AccentBrush else SolidColor(Color.Transparent))
                            .clickable {
                                ed.tool = t; ed.wireStart = null; ed.pendingText = null
                                if (t != Tool.SELECT) ed.sel = null
                            }
                            .padding(vertical = 6.dp)
                            .semantics { contentDescription = "Tool ${t.label}" },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(toolIcon(t), null, tint = if (sel) OnAccent else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                        Text(t.label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                            color = if (sel) OnAccent else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChipRow(items: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { (key, name) -> GlassChip(name, key == selected, { onPick(key) }) }
    }
}

@Composable
private fun SubTypes(ed: Editor) {
    when (ed.tool) {
        Tool.DOOR -> ChipRow((0..3).map { it.toString() to OpenKind.names[it] }, ed.doorKind.toString()) { ed.doorKind = it.toInt() }
        Tool.WINDOW -> ChipRow((4..5).map { it.toString() to OpenKind.names[it] }, ed.windowKind.toString()) { ed.windowKind = it.toInt() }
        Tool.ITEM -> ChipRow(Items.all.map { it.key to it.name }, ed.itemKind) { ed.itemKind = it }
        Tool.ELEC -> ChipRow(ElecKinds.all.map { it.key to it.name }, ed.elecKind) { ed.elecKind = it }
        else -> {}
    }
}

// ---------------- properties of the picked part ----------------

@Composable
private fun PropsPanel(ed: Editor, s: Sel) {
    val f = ed.floor; val u = ed.units
    val title = when (s.type) {
        SelType.ROOM -> "Room"
        SelType.WALL -> "Wall"
        SelType.OPENING -> f.openings.firstOrNull { it.id == s.id }?.let { OpenKind.names.getOrElse(it.kind) { "Door" } } ?: "Door"
        SelType.ITEM -> f.items.firstOrNull { it.id == s.id }?.let { Items.of(it.kind).name } ?: "Fixture"
        SelType.ELEC -> f.elecs.firstOrNull { it.id == s.id }?.let { ElecKinds.of(it.kind).name } ?: "Electric point"
        SelType.WIRE -> "Wire"
        SelType.LABEL -> "Text"
        SelType.DIM -> "Measure line"
    }
    GlassCard(Modifier.heightIn(max = 330.dp), padding = 14.dp, strong = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            val canRotate = s.type == SelType.ITEM || s.type == SelType.ELEC || s.type == SelType.ROOM
            val canCopy = s.type == SelType.ITEM || s.type == SelType.ELEC || s.type == SelType.ROOM
            if (canRotate) MiniIcon(if (s.type == SelType.ROOM) Icons.Filled.SwapVert else Icons.Filled.Rotate90DegreesCw,
                if (s.type == SelType.ROOM) "Swap width and length" else "Rotate", { ed.rotateSel() })
            if (canCopy) MiniIcon(Icons.Filled.ContentCopy, "Duplicate", { ed.duplicateSel() })
            MiniIcon(Icons.Filled.Delete, "Delete", { ed.deleteSel() }, tint = Bad)
            MiniIcon(Icons.Filled.Close, "Done", { ed.sel = null })
        }
        Gap(6)
        Column(Modifier.verticalScroll(rememberScrollState())) {
            when (s.type) {
                SelType.ROOM -> f.rooms.firstOrNull { it.id == s.id }?.let { r -> RoomProps(ed, r, u) }
                SelType.WALL -> f.walls.firstOrNull { it.id == s.id }?.let { w ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LengthField("Length", w.length, u, { len ->
                            ed.setWall(w.id, "len") { o -> val (x2, y2) = ed.withLength(o.x1, o.y1, o.x2, o.y2, len); o.copy(x2 = x2, y2 = y2) }
                        }, Modifier.weight(1f), min = 6.0)
                        LengthField("Thickness", w.thick, u, { t -> ed.setWall(w.id, "thick") { it.copy(thick = t) } }, Modifier.weight(1f), min = 2.0)
                    }
                }
                SelType.OPENING -> f.openings.firstOrNull { it.id == s.id }?.let { o ->
                    ChipRow((0..5).map { it.toString() to OpenKind.names[it] }, o.kind.toString()) { k ->
                        ed.setOpening(o.id, "kind") { it.copy(kind = k.toInt()) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                        LengthField("Width", o.width, u, { wv -> ed.setOpening(o.id, "w") { it.copy(width = wv) } }, Modifier.weight(1f), min = 6.0)
                        if (OpenKind.isDoor(o.kind) && o.kind != OpenKind.OPENING) {
                            SmallAction(Icons.Filled.Flip, "Swing side") { ed.change { fl -> fl.copy(openings = fl.openings.map { if (it.id == o.id) it.copy(flip = !it.flip) else it }) } }
                            SmallAction(Icons.Filled.SwapVert, "Hinge side") { ed.change { fl -> fl.copy(openings = fl.openings.map { if (it.id == o.id) it.copy(mirror = !it.mirror) else it }) } }
                        }
                    }
                    SmallNote("Drag it along the wall to move it.")
                }
                SelType.ITEM -> f.items.firstOrNull { it.id == s.id }?.let { i ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LengthField("Width", i.w, u, { v -> ed.setItem(i.id, "w") { it.copy(w = v) } }, Modifier.weight(1f), min = 4.0)
                        LengthField(if (i.kind == "stairs") "Run (length)" else "Depth", i.h, u, { v -> ed.setItem(i.id, "h") { it.copy(h = v) } }, Modifier.weight(1f), min = 4.0)
                    }
                    if (i.kind == "stairs") SmallNote("The arrow points up the stairs. Rotate to turn it.")
                }
                SelType.ELEC -> f.elecs.firstOrNull { it.id == s.id }?.let { e -> ElecProps(ed, e) }
                SelType.WIRE -> f.wires.firstOrNull { it.id == s.id }?.let { w ->
                    val a = f.elecs.firstOrNull { it.id == w.a }; val b = f.elecs.firstOrNull { it.id == w.b }
                    fun nm(e: Elec?) = e?.let { it.label.ifBlank { ElecKinds.of(it.kind).name } } ?: "?"
                    ResultRow("From", nm(a)); ResultRow("To", nm(b))
                    ResultRow("Rough length", Geo.wireLength(f, w)?.let { Fmt.wire(it, u) } ?: "-", strong = true)
                    SmallNote("Measured straight along walls. Add extra for drops down to boards.")
                }
                SelType.LABEL -> f.labels.firstOrNull { it.id == s.id }?.let { l ->
                    SmallTextField("Text", l.text, { t -> ed.setLabel(l.id, "text") { it.copy(text = t) } })
                    Gap(8)
                    Segmented(listOf("Small", "Normal", "Big"), l.size, { v -> ed.change { fl -> fl.copy(labels = fl.labels.map { if (it.id == l.id) it.copy(size = v) else it }) } })
                }
                SelType.DIM -> f.dims.firstOrNull { it.id == s.id }?.let { m ->
                    LengthField("Length", m.length, u, { len ->
                        ed.setDim(m.id, "len") { o -> val (x2, y2) = ed.withLength(o.x1, o.y1, o.x2, o.y2, len); o.copy(x2 = x2, y2 = y2) }
                    }, min = 6.0)
                }
            }
        }
    }
}

@Composable
private fun SmallAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape).clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp).semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun RoomProps(ed: Editor, r: Room, u: Units) {
    SmallTextField("Name", r.name, { t -> ed.setRoom(r.id, "name") { it.copy(name = t) } })
    Gap(8)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LengthField("Width", r.w, u, { v -> ed.setRoom(r.id, "w") { it.copy(w = v) } }, Modifier.weight(1f), min = 12.0)
        LengthField("Length", r.h, u, { v -> ed.setRoom(r.id, "h") { it.copy(h = v) } }, Modifier.weight(1f), min = 12.0)
    }
    Gap(8)
    ResultRow("Area", Fmt.areaBoth(r.area), strong = true)
    val ops = Geo.openingsOn(r, ed.floor, ed.plan.wallThick / 2 + 1)
    val doors = ed.floor.openings.count { it.id in ops && OpenKind.isDoor(it.kind) }
    val wins = ed.floor.openings.count { it.id in ops && !OpenKind.isDoor(it.kind) }
    ResultRow("Doors · windows", "$doors · $wins")
    Gap(6)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Palette.swatches.forEachIndexed { i, c ->
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(Color(c))
                    .border(if (i == r.color) 3.dp else 1.dp, if (i == r.color) SolidColor(MaterialTheme.colorScheme.onSurface) else Glass.edge(), CircleShape)
                    .clickable { ed.change { fl -> fl.copy(rooms = fl.rooms.map { if (it.id == r.id) it.copy(color = i) else it }) } }
                    .semantics { contentDescription = "Colour ${i + 1}" }
            )
        }
    }
}

@Composable
private fun ElecProps(ed: Editor, e: Elec) {
    ChipRow(ElecKinds.all.map { it.key to it.name }, e.kind) { k -> ed.setElec(e.id, "kind") { it.copy(kind = k) } }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SmallTextField("Label", e.label, { t -> ed.setElec(e.id, "label") { it.copy(label = t) } }, Modifier.weight(1f))
        if (e.kind == "board" || e.kind == "db") {
            SmallTextField(if (e.kind == "db") "Breakers" else "Switches", if (e.ways > 0) e.ways.toString() else "", { t ->
                val n = t.filter { it.isDigit() }.take(2).toIntOrNull() ?: 0
                ed.setElec(e.id, "ways") { it.copy(ways = n) }
            }, Modifier.weight(1f), number = true)
        }
    }
    val room = Geo.roomAt(ed.floor, e.x, e.y, ed.plan.wallThick)
    Gap(6)
    SmallNote(if (room != null) "In ${room.name}. Drag to move it." else "Outside rooms. Drag to move it.")
}

// ---------------- sheets ----------------

@Composable
private fun TextDialog(onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    var t by remember { mutableStateOf("") }
    GlassDialog(onDismiss) {
        Text("Add text", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Gap(12)
        GlassField(t, { t = it }, "Text", placeholder = "Kitchen, North, Water line…", singleLine = false)
        Gap(16)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("Cancel", onDismiss, Modifier.weight(1f))
            PrimaryButton("Add", { onAdd(t) }, Modifier.weight(1f), enabled = t.isNotBlank())
        }
    }
}

@Composable
private fun MenuSheet(ed: Editor, onPick: (Sheet) -> Unit, onDismiss: () -> Unit) {
    GlassDialog(onDismiss) {
        Text(ed.plan.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Gap(6)
        SettingRow(Icons.Filled.TableChart, "Summary", "Areas, rooms and electric points", onClick = { onPick(Sheet.SUMMARY) })
        SettingRow(Icons.Filled.IosShare, "Export", "PNG picture or PDF", onClick = { onPick(Sheet.EXPORT) })
        SettingRow(Icons.Filled.Layers, "Floors", "${ed.plan.floors.size} floor" + if (ed.plan.floors.size == 1) "" else "s", onClick = { onPick(Sheet.FLOORS) })
        SettingRow(Icons.Filled.Tune, "Plan settings", "Name, units, wall thickness, snap", onClick = { onPick(Sheet.SETTINGS) })
        SettingRow(Icons.Filled.HelpOutline, "How to draw", onClick = { onPick(Sheet.HELP) })
    }
}

@Composable
private fun FloorsSheet(ed: Editor, onDismiss: () -> Unit) {
    var renaming by remember { mutableIntStateOf(-1) }
    var deleting by remember { mutableIntStateOf(-1) }
    GlassDialog(onDismiss) {
        Text("Floors", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Gap(10)
        Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            ed.plan.floors.forEachIndexed { i, fl ->
                val cur = i == ed.floorIx
                val shape = RoundedCornerShape(16.dp)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(shape)
                        .background(if (cur) SolidColor(Azure.copy(alpha = 0.16f)) else SolidColor(Glass.fill()))
                        .clickable { ed.goFloor(i); onDismiss() }.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(fl.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (cur) FontWeight.Bold else FontWeight.Normal),
                            color = MaterialTheme.colorScheme.onSurface)
                        Text("${fl.rooms.size} rooms · ${Fmt.area(fl.area, ed.units)}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    MiniIcon(Icons.Filled.Edit, "Rename ${fl.name}", { renaming = i })
                    if (ed.plan.floors.size > 1) MiniIcon(Icons.Filled.Delete, "Delete ${fl.name}", { deleting = i }, tint = Bad)
                }
            }
        }
        Gap(12)
        GhostButton("Add empty floor", { ed.addFloor(false); onDismiss() }, icon = Icons.Filled.GridOn)
        Gap(8)
        GhostButton("Add floor with same walls", { ed.addFloor(true); onDismiss() }, icon = Icons.Filled.Layers)
    }
    if (renaming >= 0) {
        var t by remember(renaming) { mutableStateOf(ed.plan.floors.getOrNull(renaming)?.name ?: "") }
        GlassDialog({ renaming = -1 }) {
            Text("Rename floor", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Gap(12)
            GlassField(t, { t = it }, "Name")
            Gap(16)
            PrimaryButton("Save", { ed.renameFloor(renaming, t); renaming = -1 }, enabled = t.isNotBlank())
        }
    }
    if (deleting >= 0) {
        val nm = ed.plan.floors.getOrNull(deleting)?.name ?: ""
        ConfirmDialog("Delete $nm?", "Everything drawn on this floor goes. You can undo it right after.", "Delete",
            onYes = { ed.deleteFloor(deleting); deleting = -1 }, onNo = { deleting = -1 })
    }
}

@Composable
private fun PlanSettingsSheet(ed: Editor, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(ed.plan.name) }
    GlassDialog(onDismiss) {
        Text("Plan settings", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Gap(12)
        GlassField(name, { name = it; if (it.isNotBlank()) ed.editPlan("plan:name") { p -> p.copy(name = it.trim()) } }, "Plan name")
        Gap(12)
        FieldLabel("Units")
        Segmented(listOf("Feet & inches", "Metres"), if (ed.units == Units.FEET) 0 else 1, { i ->
            ed.changePlan { it.copy(units = if (i == 0) Units.FEET else Units.METRES) }
        })
        Gap(12)
        LengthField("Wall thickness (room walls)", ed.plan.wallThick, ed.units, { v -> ed.editPlan("plan:wall") { it.copy(wallThick = v) } }, min = 2.0)
        Gap(12)
        FieldLabel("Snap to grid")
        Segmented(listOf("Off", "Fine", "Normal", "Coarse"), ed.snapLevel, { ed.snapLevel = it; Prefs.snap = it })
        Gap(6)
        SmallNote(
            if (ed.units == Units.FEET) "Fine 1\", normal 6\", coarse 1 ft. Lengths can also be typed exactly."
            else "Fine 2.5 cm, normal 10 cm, coarse 50 cm. Lengths can also be typed exactly."
        )
        Gap(16)
        PrimaryButton("Done", onDismiss)
    }
}

@Composable
private fun HelpSheet(onDismiss: () -> Unit) {
    GlassDialog(onDismiss) {
        Text("How to draw", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Gap(10)
        listOf(
            "Room: drag on the grid. Rooms snap to each other so walls line up.",
            "Select: tap anything to pick it, then type exact sizes. Drag a picked part to move it, or its round handles to resize.",
            "Door and Window: tap on a wall. Drag along the wall to move.",
            "Fixtures: stairs, commode, basin and furniture. Pick a type, then tap.",
            "Electric: pick switch board, socket, light or fan, then tap to place. Wire joins points.",
            "Two fingers zoom and move the plan. Undo and redo are at the top.",
            "Lengths: type 12'6\", 12 6 or 12.5 in feet, or 3.2, 320 cm in metres."
        ).forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(vertical = 4.dp)) }
        Gap(14)
        PrimaryButton("Got it", onDismiss)
    }
}

@Composable
private fun SummaryPage(ed: Editor, onBack: () -> Unit) {
    val p = ed.plan; val u = p.units
    androidx.compose.ui.window.Dialog(onDismissRequest = onBack, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(if (isDark()) Ink else Paper)) {
            MeshBackground()
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                PageHeader("Summary", p.name, onBack = onBack)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("Total area", Fmt.area(p.area, u), Modifier.weight(1.6f), accent = true)
                    StatTile("Rooms", p.floors.sumOf { it.rooms.size }.toString(), Modifier.weight(0.9f))
                    StatTile("Floors", p.floors.size.toString(), Modifier.weight(0.9f))
                }
                if (u == Units.FEET) SmallNote(Fmt.areaBoth(p.area), Modifier.padding(top = 6.dp, start = 4.dp))
                p.floors.forEach { fl ->
                    Gap(16)
                    SectionLabel(fl.name)
                    GlassCard(padding = 14.dp) {
                        if (fl.rooms.isEmpty()) SmallNote("No rooms drawn yet.")
                        fl.rooms.sortedBy { it.name.lowercase(Locale.US) }.forEach { r ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(Color(Palette.swatches[r.color.coerceIn(0, 7)])))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(r.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                    Text(Fmt.size(r.w, r.h, u), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(Fmt.area(r.area, u), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        if (fl.rooms.isNotEmpty()) { SoftDivider(Modifier.padding(vertical = 6.dp)); ResultRow("Floor total", Fmt.area(fl.area, u), strong = true) }
                        val doors = fl.openings.count { OpenKind.isDoor(it.kind) }
                        val wins = fl.openings.size - doors
                        ResultRow("Doors · windows", "$doors · $wins")
                    }
                    val byRoom = Summary.elecByRoom(fl, p.wallThick)
                    if (byRoom.isNotEmpty()) {
                        Gap(10)
                        GlassCard(padding = 14.dp) {
                            Text("Electric points", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
                            Gap(6)
                            byRoom.forEach { re ->
                                Text(re.room, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                                Text(Summary.countsText(re.counts), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 6.dp))
                            }
                            SoftDivider(Modifier.padding(vertical = 6.dp))
                            Text("Total: " + Summary.countsText(Summary.elecTotals(fl)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            if (fl.wires.isNotEmpty()) {
                                Gap(6)
                                ResultRow("Wire drawn (rough)", Fmt.wire(Summary.wireTotal(fl), u), strong = true)
                                SmallNote("Straight runs along walls only. Add extra for drops and joints.")
                            }
                        }
                    }
                }
                Gap(30)
            }
        }
    }
}

@Composable
private fun ExportSheet(ed: Editor, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Pair<ByteArray, String>?>(null) }
    val safeName = ed.plan.name.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifBlank { "Floor plan" }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val data = pending
        if (uri != null && data != null) {
            val ok = runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(data.first) } != null }.getOrDefault(false)
            Toast.makeText(ctx, if (ok) "Saved" else "Could not save the file", Toast.LENGTH_SHORT).show()
        }
        pending = null
    }
    fun run(pdf: Boolean, share: Boolean) {
        if (busy) return
        busy = true
        scope.launch {
            val plan = ed.plan; val ix = ed.floorIx
            val opts = ExportOpts(ed.showDims, ed.showFurn, ed.showElec)
            val bytes = withContext(Dispatchers.Default) {
                runCatching { if (pdf) Export.pdf(plan, opts) else Export.png(plan, ix, opts) }.getOrNull()
            }
            busy = false
            if (bytes == null) { Toast.makeText(ctx, "Could not make the file", Toast.LENGTH_SHORT).show(); return@launch }
            val file = if (pdf) "$safeName.pdf" else "$safeName - ${plan.floors[ix].name}.png"
            val mime = if (pdf) "application/pdf" else "image/png"
            if (share) Export.share(ctx, bytes, file, mime)
            else { pending = bytes to mime; saver.launch(file) }
        }
    }
    GlassDialog(onDismiss) {
        Text("Export", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Gap(4)
        SmallNote("Uses what is shown now: sizes ${if (ed.showDims) "on" else "off"}, furniture ${if (ed.showFurn) "on" else "off"}, electric ${if (ed.showElec) "on" else "off"}.")
        Gap(14)
        FieldLabel("PNG picture of ${ed.floor.name}")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Share PNG", { run(pdf = false, share = true) }, Modifier.weight(1f), enabled = !busy)
            GhostButton("Save PNG", { run(pdf = false, share = false) }, Modifier.weight(1f))
        }
        Gap(14)
        FieldLabel("PDF with every floor and the room list")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Share PDF", { run(pdf = true, share = true) }, Modifier.weight(1f), enabled = !busy)
            GhostButton("Save PDF", { run(pdf = true, share = false) }, Modifier.weight(1f))
        }
        if (busy) { Gap(10); SmallNote("Making the file…") }
    }
}
