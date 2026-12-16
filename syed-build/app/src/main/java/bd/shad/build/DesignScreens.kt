package bd.shad.build

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.round

fun snapHalf(d: Double): Double = round(d * 2) / 2.0

@Composable
fun DesignScreen(onOpen: (String) -> Unit) {
    val pid = Repo.currentId
    val plans = Repo.plans.filter { it.projectId == pid }.sortedByDescending { it.updated }
    val dark = isDark()
    val dens = androidx.compose.ui.platform.LocalDensity.current.density
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            LargeTitle("Design", Repo.current.name)
            if (plans.isEmpty()) {
                EmptyState(Icons.Filled.Architecture, "No plans yet", "Draw your rooms to scale, then add doors, windows and furniture to see what fits.")
                Gap(16)
                PrimaryButton("New plan", { onOpen(newPlan().id) }, icon = Icons.Filled.Add)
            }
            plans.forEach { p ->
                GlassCard(padding = 10.dp, onClick = { onOpen(p.id) }, modifier = Modifier.padding(bottom = 12.dp)) {
                    Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (dark) androidx.compose.ui.graphics.Color(0x22000000) else androidx.compose.ui.graphics.Color(0x66FFFFFF))) {
                        Canvas(Modifier.fillMaxSize()) {
                            val v = PlanDraw.fit(p.items, size.width, size.height, 1.5)
                            drawIntoCanvas { PlanDraw.draw(it.nativeCanvas, p.items, v, size.width, size.height, dark, grid = false, dp = dens * 0.8f) }
                        }
                    }
                    Row(Modifier.padding(start = 6.dp, top = 10.dp, end = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            SmallNote("${Fmt.count(p.rooms.size, "room")} · ${Fmt.num(p.roomArea, 0)} sqft")
                        }
                        Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            TabBarSpace()
        }
        if (plans.isNotEmpty()) RoundAddButton("New plan", { onOpen(newPlan().id) }, Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 100.dp))
    }
}

private fun newPlan(): Plan {
    val n = Repo.plans.count { it.projectId == Repo.currentId } + 1
    val p = Plan(projectId = Repo.currentId, name = if (n == 1) "Ground floor" else "Plan $n",
        items = listOf(PlanItem(kind = Kind.ROOM, label = "Bedroom", x = 0.0, y = 0.0, w = 12.0, h = 10.0)))
    Repo.upsertPlan(p)
    return p
}

private enum class DragMode { NONE, MOVE, RESIZE, PAN }

@Composable
fun PlanEditorScreen(id: String, onBack: () -> Unit) {
    val plan0 = Repo.plans.firstOrNull { it.id == id }
    if (plan0 == null) { LaunchedEffect(Unit) { onBack() }; return }
    val items = remember { mutableStateListOf<PlanItem>().apply { addAll(plan0.items) } }
    var name by remember { mutableStateOf(plan0.name) }
    var selected by remember { mutableStateOf<String?>(null) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(0f) }
    var ox by remember { mutableDoubleStateOf(-2.0) }
    var oy by remember { mutableDoubleStateOf(-2.0) }
    var furniture by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var confirmDel by remember { mutableStateOf(false) }
    val dark = isDark()
    val dens = androidx.compose.ui.platform.LocalDensity.current.density

    fun persist() { Repo.upsertPlan(plan0.copy(name = name.ifBlank { "Plan" }, items = items.toList(), updated = System.currentTimeMillis())) }
    fun fit() {
        if (size.width == 0) return
        val v = PlanDraw.fit(items, size.width.toFloat(), size.height.toFloat())
        scale = v.scale; ox = v.ox; oy = v.oy
    }
    fun replace(it: PlanItem) { val i = items.indexOfFirst { x -> x.id == it.id }; if (i >= 0) items[i] = it }
    fun add(kind: Kind) {
        val cx = if (scale > 0) ox + size.width / scale / 2 else 6.0
        val cy = if (scale > 0) oy + size.height / scale / 2 else 5.0
        val count = items.count { it.kind == kind } + 1
        val lbl = when (kind) { Kind.ROOM -> "Room $count"; else -> kind.label }
        val rooms = items.filter { it.kind == Kind.ROOM }
        val it = if (kind == Kind.ROOM && rooms.isNotEmpty()) {
            // Put a new room against the right wall of the plan, sharing that wall.
            PlanItem(kind = kind, label = lbl, x = rooms.maxOf { r -> r.x + r.w }, y = rooms.minOf { r -> r.y }, w = kind.w, h = kind.h)
        } else PlanItem(kind = kind, label = lbl, x = snapHalf(cx - kind.w / 2), y = snapHalf(cy - kind.h / 2), w = kind.w, h = kind.h)
        items.add(it); selected = it.id; persist()
        if (kind == Kind.ROOM) fit()
    }

    LaunchedEffect(size) { if (scale == 0f && size.width > 0) fit() }
    BackHandler { persist(); onBack() }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 18.dp)) {
            PageHeader(name, "${Fmt.count(items.count { it.kind == Kind.ROOM }, "room")} · ${Fmt.num(items.filter { it.kind == Kind.ROOM }.sumOf { it.area }, 0)} sqft",
                onBack = { persist(); onBack() }, trailing = { GlassCircleButton(Icons.Filled.MoreHoriz, "Plan options", { rename = true }) })
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(22.dp))
            .background(Glass.strongFill()).border(1.dp, Glass.edge(), RoundedCornerShape(22.dp))) {
            Canvas(Modifier.fillMaxSize().onSizeChanged { size = it }
                .semantics { contentDescription = "Plan drawing" }
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { pos ->
                        if (scale <= 0f) return@detectTapGestures
                        val fx = ox + pos.x / scale; val fy = oy + pos.y / scale
                        selected = PlanDraw.hit(items, fx, fy, 6.0 * dens / scale)?.id
                    })
                }
                .pointerInput(Unit) {
                    var mode = DragMode.NONE
                    var dragId: String? = null
                    var accX = 0.0; var accY = 0.0
                    var start: PlanItem? = null
                    detectDragGestures(
                        onDragStart = { pos: Offset ->
                            val s = scale
                            val fx = ox + pos.x / s; val fy = oy + pos.y / s
                            val sel = items.firstOrNull { it.id == selected }
                            val hx = sel?.let { ((it.x + it.w - ox) * s).toFloat() + 4f * dens }
                            val hy = sel?.let { ((it.y + it.h - oy) * s).toFloat() + 4f * dens }
                            accX = 0.0; accY = 0.0
                            if (sel != null && hx != null && hy != null && abs(pos.x - hx) < 16f * dens && abs(pos.y - hy) < 16f * dens) {
                                mode = DragMode.RESIZE; dragId = sel.id; start = sel
                            } else {
                                val h = PlanDraw.hit(items, fx, fy, 6.0 * dens / s)
                                if (h != null && h.id == selected) { mode = DragMode.MOVE; dragId = h.id; start = h }
                                else if (h != null && h.kind != Kind.ROOM) { mode = DragMode.MOVE; dragId = h.id; start = h; selected = h.id }
                                else mode = DragMode.PAN
                            }
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            val s = scale
                            when (mode) {
                                DragMode.PAN -> { ox -= amount.x / s; oy -= amount.y / s }
                                DragMode.MOVE -> {
                                    accX += amount.x / s; accY += amount.y / s
                                    start?.let { st -> replace(st.copy(x = snapHalf(st.x + accX), y = snapHalf(st.y + accY))) }
                                }
                                DragMode.RESIZE -> {
                                    accX += amount.x / s; accY += amount.y / s
                                    start?.let { st -> replace(st.copy(w = snapHalf(st.w + accX).coerceAtLeast(0.5), h = snapHalf(st.h + accY).coerceAtLeast(0.5))) }
                                }
                                DragMode.NONE -> {}
                            }
                        },
                        onDragEnd = { if (mode == DragMode.MOVE || mode == DragMode.RESIZE) persist(); mode = DragMode.NONE; dragId = null },
                        onDragCancel = { mode = DragMode.NONE }
                    )
                }
            ) {
                if (scale > 0f) {
                    val v = PlanDraw.View(scale, ox, oy)
                    drawIntoCanvas { PlanDraw.draw(it.nativeCanvas, items.toList(), v, size.width.toFloat(), size.height.toFloat(), dark, selected, dp = dens) }
                }
            }
            Column(Modifier.align(Alignment.TopEnd).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassCircleButton(Icons.Filled.Add, "Zoom in", { zoom(1.3f, size) { s, x, y -> scale = s; ox = x; oy = y }.invoke(scale, ox, oy) }, size = 38.dp)
                GlassCircleButton(Icons.Filled.Remove, "Zoom out", { zoom(1 / 1.3f, size) { s, x, y -> scale = s; ox = x; oy = y }.invoke(scale, ox, oy) }, size = 38.dp)
                GlassCircleButton(Icons.Filled.FitScreen, "Fit to screen", { fit() }, size = 38.dp)
            }
            SmallNote("Grid: 1 square = 1 ft. Tap to pick, drag to move, drag the dot to resize.",
                Modifier.align(Alignment.BottomStart).padding(12.dp))
        }
        val sel = items.firstOrNull { it.id == selected }
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp).navigationBarsPadding()) {
            if (sel == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AddTile("Room", Icons.Filled.CropSquare, Modifier.weight(1f)) { add(Kind.ROOM) }
                    AddTile("Door", Icons.Filled.DoorFront, Modifier.weight(1f)) { add(Kind.DOOR) }
                    AddTile("Window", Icons.Filled.Window, Modifier.weight(1f)) { add(Kind.WINDOW) }
                    AddTile("Furniture", Icons.Filled.Chair, Modifier.weight(1f)) { furniture = true }
                }
            } else {
                key(sel.id) { ItemEditor(sel, onChange = { replace(it); persist() }, onRotate = {
                    replace(sel.copy(w = sel.h, h = sel.w)); persist()
                }, onCopy = {
                    val c = sel.copy(id = newId(), x = sel.x + 1, y = sel.y + 1); items.add(c); selected = c.id; persist()
                }, onDelete = { items.removeAll { it.id == sel.id }; selected = null; persist() }, onDone = { selected = null }) }
            }
        }
    }
    if (furniture) GlassDialog({ furniture = false }) {
        Text("Add furniture", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Gap()
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            Kind.entries.filter { it.furniture }.forEach { k ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { furniture = false; add(k) }.padding(horizontal = 8.dp, vertical = 12.dp)) {
                    Text(k.label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    SmallNote("${Fmt.feet(k.w)} x ${Fmt.feet(k.h)}")
                }
            }
        }
    }
    if (rename) {
        var t by remember { mutableStateOf(name) }
        GlassDialog({ rename = false }) {
            Text("Plan", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Gap()
            GlassField(t, { t = it }, "Plan name")
            Gap(16)
            PrimaryButton("Save name", { name = t.trim().ifBlank { "Plan" }; persist(); rename = false }, icon = Icons.Filled.Check)
            Gap(10)
            GhostButton("Delete plan", { rename = false; confirmDel = true }, icon = Icons.Filled.Delete, color = Bad)
        }
    }
    if (confirmDel) ConfirmDialog("Delete $name?", "The whole plan will be removed.", "Delete",
        onYes = { confirmDel = false; Repo.deletePlan(id); onBack() }, onNo = { confirmDel = false })
}

private fun zoom(f: Float, size: IntSize, set: (Float, Double, Double) -> Unit): (Float, Double, Double) -> Unit = { s, ox, oy ->
    if (s > 0f) {
        val ns = (s * f).coerceIn(2f, 400f)
        val cx = ox + size.width / s / 2; val cy = oy + size.height / s / 2
        set(ns, cx - size.width / ns / 2, cy - size.height / ns / 2)
    }
}

@Composable
private fun AddTile(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.clip(shape).background(Glass.fill()).border(1.dp, Glass.edge(), shape).clickable(onClick = onClick)
        .semantics { contentDescription = "Add $label" }.padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Bubble(icon, size = 36.dp)
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun ItemEditor(it: PlanItem, onChange: (PlanItem) -> Unit, onRotate: () -> Unit, onCopy: () -> Unit, onDelete: () -> Unit, onDone: () -> Unit) {
    var label by remember { mutableStateOf(it.label) }
    var w by remember { mutableStateOf(Fmt.feet(it.w)) }
    var h by remember { mutableStateOf(Fmt.feet(it.h)) }
    LaunchedEffect(it.w, it.h) {
        if (Feet.parse(w) != it.w) w = Fmt.feet(it.w)
        if (Feet.parse(h) != it.h) h = Fmt.feet(it.h)
    }
    GlassCard(padding = 14.dp, strong = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(it.kind.label + if (it.kind == Kind.ROOM) " · ${Fmt.num(it.area, 0)} sqft" else "", style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            MiniIcon(Icons.Filled.Check, "Done editing", onDone)
        }
        Gap(6)
        GlassField(label, { v -> label = v; onChange(it.copy(label = v)) }, "Name")
        Gap(8)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassField(w, { v -> w = v; Feet.parse(v)?.takeIf { x -> x >= 0.25 }?.let { x -> onChange(it.copy(w = x)) } }, "Width (ft)", Modifier.weight(1f))
            GlassField(h, { v -> h = v; Feet.parse(v)?.takeIf { x -> x >= 0.25 }?.let { x -> onChange(it.copy(h = x)) } }, "Length (ft)", Modifier.weight(1f))
        }
        Gap(10)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassChip("Turn", false, onRotate)
            GlassChip("Copy", false, onCopy)
            GlassChip("Delete", false, onDelete)
        }
    }
}
