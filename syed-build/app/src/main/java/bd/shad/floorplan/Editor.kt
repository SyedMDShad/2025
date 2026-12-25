package bd.shad.floorplan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class Tool(val label: String) {
    SELECT("Select"), ROOM("Room"), WALL("Wall"), DOOR("Door"), WINDOW("Window"), ITEM("Fixtures"),
    ELEC("Electric"), WIRE("Wire"), TEXT("Text"), MEASURE("Measure")
}

/** Something a one-finger drag is doing. */
interface DragAct {
    fun move(sx: Float, sy: Float)
    fun end() {}
}

/**
 * Holds one plan while it is being drawn: the current floor, tool, selection, view and undo history.
 * Every finished change is saved at once, so nothing is lost if the phone closes the app.
 */
class Editor(start: Plan, private val d: Float) {
    var plan by mutableStateOf(start)
    var floorIx by mutableIntStateOf(0)
    var tool by mutableStateOf(Tool.SELECT)
    var itemKind by mutableStateOf("stairs")
    var elecKind by mutableStateOf("socket")
    var doorKind by mutableIntStateOf(OpenKind.DOOR)
    var windowKind by mutableIntStateOf(OpenKind.WINDOW)
    var sel by mutableStateOf<Sel?>(null)
    var view by mutableStateOf(ViewT())
    var wireStart by mutableStateOf<String?>(null)
    var pendingText by mutableStateOf<Pair<Double, Double>?>(null)
    var flash by mutableStateOf("")
    var flashAt by mutableLongStateOf(0L)
    var history by mutableIntStateOf(0)
    var showDims by mutableStateOf(Prefs.showDims)
    var showFurn by mutableStateOf(Prefs.showFurniture)
    var showElec by mutableStateOf(Prefs.showElec)
    var snapLevel by mutableIntStateOf(Prefs.snap)
    private var w = 0f
    private var h = 0f
    private var fitted = false

    private val undoStack = ArrayList<Plan>()
    private val redoStack = ArrayList<Plan>()
    private var lastEditKey: String? = null

    val canUndo: Boolean get() { history; return undoStack.isNotEmpty() }
    val canRedo: Boolean get() { history; return redoStack.isNotEmpty() }
    val floor: Floor get() = plan.floors[floorIx.coerceIn(0, plan.floors.lastIndex)]
    val units: Units get() = plan.units
    val elecFocus: Boolean get() = tool == Tool.ELEC || tool == Tool.WIRE

    fun snapStep(): Double {
        val ft = units == Units.FEET
        return when (snapLevel) { 0 -> 0.0; 1 -> if (ft) 1.0 else 0.984252; 2 -> if (ft) 6.0 else 3.937008; else -> if (ft) 12.0 else 19.68504 }
    }
    private fun sn(v: Double) = Geo.snap(v, snapStep())
    private fun snFine(v: Double) = Geo.snap(v, min(snapStep(), if (units == Units.FEET) 3.0 else 1.968504))

    fun say(msg: String) { flash = msg; flashAt = System.currentTimeMillis() }

    // ---------- view ----------
    fun onSize(width: Float, height: Float) {
        if (width <= 0 || height <= 0) return
        val first = w == 0f
        w = width; h = height
        if (first || !fitted) { fit(); fitted = true }
    }

    fun fit() { if (w > 0) view = ViewT.fit(Geo.bounds(floor), w, h, 30f * d) }

    fun zoomAt(z: Float, cx: Float, cy: Float) {
        if (z == 1f || z.isNaN()) return
        val v = view
        val ns = (v.scale * z).coerceIn(ViewT.MIN_SCALE, ViewT.MAX_SCALE)
        val k = ns / v.scale
        view = ViewT(ns, cx - (cx - v.ox) * k, cy - (cy - v.oy) * k)
    }

    fun panBy(dx: Float, dy: Float) { view = view.copy(ox = view.ox + dx, oy = view.oy + dy) }

    // ---------- history ----------
    private fun setFloorData(f: Floor) {
        val l = plan.floors.toMutableList(); l[floorIx.coerceIn(0, l.lastIndex)] = f; plan = plan.copy(floors = l)
    }

    private fun persist() { Repo.upsert(plan) }

    fun record(before: Plan) {
        if (before == plan) return
        undoStack.add(before); if (undoStack.size > 100) undoStack.removeAt(0)
        redoStack.clear(); lastEditKey = null; history++
        persist()
    }

    fun change(fn: (Floor) -> Floor) { val b = plan; setFloorData(fn(floor)); record(b) }
    fun changePlan(fn: (Plan) -> Plan) { val b = plan; plan = fn(plan); record(b) }

    /** For typing in a field: one undo step for the whole word, not one per letter. */
    fun edit(key: String, fn: (Floor) -> Floor) {
        val b = plan
        setFloorData(fn(floor))
        if (b == plan) return
        if (lastEditKey != key) {
            undoStack.add(b); if (undoStack.size > 100) undoStack.removeAt(0)
            redoStack.clear(); history++
            lastEditKey = key
        }
        persist()
    }

    fun editPlan(key: String, fn: (Plan) -> Plan) {
        val b = plan
        plan = fn(plan)
        if (b == plan) return
        if (lastEditKey != key) { undoStack.add(b); redoStack.clear(); history++; lastEditKey = key }
        persist()
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.add(plan); plan = undoStack.removeAt(undoStack.lastIndex); afterHistory()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.add(plan); plan = redoStack.removeAt(redoStack.lastIndex); afterHistory()
    }

    private fun afterHistory() {
        floorIx = floorIx.coerceIn(0, plan.floors.lastIndex)
        if (sel != null && !exists(sel!!)) sel = null
        wireStart = wireStart?.takeIf { id -> floor.elecs.any { it.id == id } }
        lastEditKey = null; history++
        persist()
    }

    fun exists(s: Sel): Boolean {
        val f = floor
        return when (s.type) {
            SelType.ROOM -> f.rooms.any { it.id == s.id }
            SelType.WALL -> f.walls.any { it.id == s.id }
            SelType.OPENING -> f.openings.any { it.id == s.id }
            SelType.ITEM -> f.items.any { it.id == s.id }
            SelType.ELEC -> f.elecs.any { it.id == s.id }
            SelType.WIRE -> f.wires.any { it.id == s.id }
            SelType.LABEL -> f.labels.any { it.id == s.id }
            SelType.DIM -> f.dims.any { it.id == s.id }
        }
    }

    fun cancelDrag(before: Plan) {
        plan = before
        if (sel != null && !exists(sel!!)) sel = null
    }

    fun finishDrag(before: Plan) { record(before) }

    // ---------- floors ----------
    fun goFloor(i: Int) {
        if (i == floorIx) return
        floorIx = i.coerceIn(0, plan.floors.lastIndex); sel = null; wireStart = null; lastEditKey = null; fit()
    }

    fun addFloor(copyWalls: Boolean) {
        val names = listOf("Ground floor", "First floor", "Second floor", "Third floor", "Fourth floor", "Fifth floor", "Sixth floor")
        val n = plan.floors.size
        var name = names.getOrElse(n) { "Floor ${n + 1}" }
        if (plan.floors.any { it.name == name }) name = "Floor ${n + 1}"
        val src = floor
        val nf = if (copyWalls) Floor(
            name = name,
            rooms = src.rooms.map { it.copy(id = newId()) },
            walls = src.walls.map { it.copy(id = newId()) },
            openings = src.openings.map { it.copy(id = newId()) },
            items = src.items.filter { it.kind == "stairs" || it.kind == "column" }.map { it.copy(id = newId()) }
        ) else Floor(name = name)
        changePlan { it.copy(floors = it.floors + nf) }
        goFloor(plan.floors.lastIndex)
    }

    fun renameFloor(i: Int, name: String) {
        if (name.isBlank()) return
        changePlan { p -> p.copy(floors = p.floors.mapIndexed { k, f -> if (k == i) f.copy(name = name.trim()) else f }) }
    }

    fun deleteFloor(i: Int) {
        if (plan.floors.size <= 1) return
        changePlan { p -> p.copy(floors = p.floors.filterIndexed { k, _ -> k != i }) }
        floorIx = floorIx.coerceIn(0, plan.floors.lastIndex)
        if (floorIx >= i && floorIx > 0 && i <= floorIx) floorIx = (floorIx).coerceIn(0, plan.floors.lastIndex)
        sel = null; wireStart = null; fit()
    }

    // ---------- finding things ----------
    private fun tol(): Double = (14f * d / view.scale).toDouble()

    fun hitElec(sx: Float, sy: Float): Elec? {
        val px = view.wx(sx); val py = view.wy(sy)
        val r = Renderer.elecR(view, d) / view.scale + tol() * 0.6
        return floor.elecs.lastOrNull { hypot(it.x - px, it.y - py) <= r }
    }

    fun hit(sx: Float, sy: Float): Sel? {
        val f = floor; val v = view
        val px = v.wx(sx); val py = v.wy(sy); val t = tol()
        if (showElec) hitElec(sx, sy)?.let { return Sel(SelType.ELEC, it.id) }
        f.labels.lastOrNull { l ->
            val size = Renderer.labelSize(l, d) / v.scale
            val lines = l.text.split("\n")
            val wide = lines.maxOf { it.length } * size * 0.3 + t
            val tall = lines.size * size * 0.6 + t * 0.5
            abs(l.x - px) <= wide && abs(l.y - py) <= tall
        }?.let { return Sel(SelType.LABEL, it.id) }
        f.dims.lastOrNull { Geo.dist(Seg(it.x1, it.y1, it.x2, it.y2), px, py) <= t * 0.8 }?.let { return Sel(SelType.DIM, it.id) }
        f.openings.lastOrNull { Geo.dist(Geo.openingSeg(it), px, py) <= max(plan.wallThick / 2, t * 0.8) }?.let { return Sel(SelType.OPENING, it.id) }
        f.items.filter { showFurn || it.kind in Items.fixed }.filter { it.contains(px, py, t * 0.25) }
            .minByOrNull { it.bw * it.bh }?.let { return Sel(SelType.ITEM, it.id) }
        f.walls.lastOrNull { Geo.dist(it.seg(), px, py) <= it.thick / 2 + t * 0.6 }?.let { return Sel(SelType.WALL, it.id) }
        if (showElec) {
            f.wires.lastOrNull { w ->
                val a = f.elecs.firstOrNull { it.id == w.a }; val b = f.elecs.firstOrNull { it.id == w.b }
                a != null && b != null && Geo.dist(Seg(a.x, a.y, b.x, b.y), px, py) <= t * 0.6
            }?.let { return Sel(SelType.WIRE, it.id) }
        }
        Geo.roomAt(f, px, py)?.let { return Sel(SelType.ROOM, it.id) }
        return null
    }

    fun handleAt(sx: Float, sy: Float): Int {
        val hs = Renderer.handles(floor, sel)
        var best = -1; var bestD = 24f * d
        hs.forEachIndexed { i, (hx, hy) ->
            val dd = hypot(view.x(hx) - sx, view.y(hy) - sy)
            if (dd < bestD) { bestD = dd; best = i }
        }
        return best
    }

    /** Pulls a value onto a nearby room edge so rooms line up wall to wall. */
    private fun magnet(v: Double, edges: List<Double>): Double {
        val m = 10f * d / view.scale
        var best = v; var bd = m.toDouble()
        for (e in edges) { val dd = abs(e - v); if (dd < bd) { bd = dd; best = e } }
        return best
    }

    private fun edgesX(skip: String?) = floor.rooms.filter { it.id != skip }.flatMap { listOf(it.x, it.x + it.w) } +
        floor.walls.flatMap { listOf(it.x1, it.x2) }
    private fun edgesY(skip: String?) = floor.rooms.filter { it.id != skip }.flatMap { listOf(it.y, it.y + it.h) } +
        floor.walls.flatMap { listOf(it.y1, it.y2) }

    /** Keeps a line straight across or straight down when it is nearly so. */
    private fun ortho(x1: Double, y1: Double, x2: Double, y2: Double): Pair<Double, Double> {
        val ang = Math.toDegrees(atan2(y2 - y1, x2 - x1))
        val a = ((ang % 90) + 90) % 90
        return when {
            a < 6 || a > 84 -> if (abs(x2 - x1) >= abs(y2 - y1)) x2 to y1 else x1 to y2
            else -> x2 to y2
        }
    }

    // ---------- taps ----------
    fun tap(sx: Float, sy: Float) {
        val px = view.wx(sx); val py = view.wy(sy)
        when (tool) {
            Tool.SELECT -> { sel = hit(sx, sy); wireStart = null }
            Tool.ROOM -> {
                val ft = units == Units.FEET
                val rw = if (ft) 120.0 else 3.0 * IN_PER_M; val rh = if (ft) 144.0 else 3.6 * IN_PER_M
                val r = Room(name = nextRoomName(), x = sn(px - rw / 2), y = sn(py - rh / 2), w = rw, h = rh, color = floor.rooms.size % 8)
                change { it.copy(rooms = it.rooms + r) }
                sel = Sel(SelType.ROOM, r.id); tool = Tool.SELECT
            }
            Tool.WALL -> say("Drag your finger to draw a wall.")
            Tool.MEASURE -> say("Drag your finger to measure.")
            Tool.DOOR, Tool.WINDOW -> {
                val kind = if (tool == Tool.DOOR) doorKind else windowKind
                val o = Geo.placeOnWall(floor, px, py, (40f * d / view.scale).toDouble(), snapStep())
                if (o == null) { say("Tap on a wall to put the ${OpenKind.names[kind].lowercase()} there."); return }
                val op = o.copy(kind = kind, width = OpenKind.defaultWidth(kind))
                change { it.copy(openings = it.openings + op) }
                sel = Sel(SelType.OPENING, op.id); tool = Tool.SELECT
            }
            Tool.ITEM -> {
                val k = Items.of(itemKind)
                val it = Item(kind = k.key, x = sn(px), y = sn(py), w = k.w, h = k.h)
                change { f -> f.copy(items = f.items + it) }
                if (!showFurn && it.kind !in Items.fixed) { showFurn = true; Prefs.showFurniture = true }
                sel = Sel(SelType.ITEM, it.id); tool = Tool.SELECT
            }
            Tool.ELEC -> {
                if (!showElec) { showElec = true; Prefs.showElec = true }
                val label = when (elecKind) {
                    "board" -> "SB" + (floor.elecs.count { it.kind == "board" } + 1)
                    "db" -> if (floor.elecs.none { it.kind == "db" }) "DB" else "DB" + (floor.elecs.count { it.kind == "db" } + 1)
                    else -> ""
                }
                val e = Elec(kind = elecKind, x = snFine(px), y = snFine(py), label = label, ways = if (elecKind == "board") 4 else 0)
                change { it.copy(elecs = it.elecs + e) }
                sel = Sel(SelType.ELEC, e.id)
            }
            Tool.WIRE -> {
                if (!showElec) { showElec = true; Prefs.showElec = true }
                val e = hitElec(sx, sy)
                val a = wireStart
                when {
                    e == null -> { wireStart = null; say("Tap a switch board or point to start a wire.") }
                    a == null || a == e.id -> wireStart = e.id
                    else -> {
                        val dup = floor.wires.any { (it.a == a && it.b == e.id) || (it.b == a && it.a == e.id) }
                        if (!dup) {
                            val wr = Wire(a = a, b = e.id)
                            change { it.copy(wires = it.wires + wr) }
                            sel = Sel(SelType.WIRE, wr.id)
                        }
                        wireStart = e.id
                    }
                }
            }
            Tool.TEXT -> pendingText = px to py
        }
    }

    private fun nextRoomName(): String {
        var n = floor.rooms.size + 1
        while (floor.rooms.any { it.name == "Room $n" }) n++
        return "Room $n"
    }

    fun placeText(text: String) {
        val at = pendingText ?: return
        pendingText = null
        if (text.isBlank()) return
        val l = Label(text = text.trim(), x = at.first, y = at.second)
        change { it.copy(labels = it.labels + l) }
        sel = Sel(SelType.LABEL, l.id); tool = Tool.SELECT
    }

    // ---------- drags ----------
    private inner class Pan(private val sx0: Float, private val sy0: Float) : DragAct {
        private val v0 = view
        override fun move(sx: Float, sy: Float) { view = v0.copy(ox = v0.ox + (sx - sx0), oy = v0.oy + (sy - sy0)) }
    }

    fun beginDrag(sx0: Float, sy0: Float): DragAct {
        val f0 = floor
        val wx0 = view.wx(sx0); val wy0 = view.wy(sy0)
        fun at(sx: Float, sy: Float) = view.wx(sx) to view.wy(sy)
        when (tool) {
            Tool.SELECT -> {
                val s = sel
                if (s != null) {
                    val hix = handleAt(sx0, sy0)
                    if (hix >= 0) return resize(s, hix, f0)
                    val hit = hit(sx0, sy0)
                    if (hit == s) return moveSel(s, f0, wx0, wy0)
                }
                return Pan(sx0, sy0)
            }
            Tool.ROOM -> {
                val id = newId(); val name = nextRoomName(); val color = f0.rooms.size % 8
                val ax = magnet(sn(wx0), edgesX(null)); val ay = magnet(sn(wy0), edgesY(null))
                return object : DragAct {
                    var made = false
                    override fun move(sx: Float, sy: Float) {
                        val (px, py) = at(sx, sy)
                        val bx = magnet(sn(px), edgesX(null)); val by = magnet(sn(py), edgesY(null))
                        val r = Room(id, name, min(ax, bx), min(ay, by), abs(bx - ax), abs(by - ay), color)
                        made = r.w >= 12 && r.h >= 12
                        setFloorData(if (made) f0.copy(rooms = f0.rooms + r) else f0)
                    }
                    override fun end() {
                        if (made) { sel = Sel(SelType.ROOM, id); tool = Tool.SELECT } else say("That room is too small. Drag further.")
                    }
                }
            }
            Tool.WALL, Tool.MEASURE -> {
                val id = newId()
                val ax = magnet(sn(wx0), edgesX(null)); val ay = magnet(sn(wy0), edgesY(null))
                val isWall = tool == Tool.WALL
                return object : DragAct {
                    var made = false
                    override fun move(sx: Float, sy: Float) {
                        val (px, py) = at(sx, sy)
                        val (bx, by) = ortho(ax, ay, sn(px), sn(py))
                        made = hypot(bx - ax, by - ay) >= 6
                        setFloorData(
                            when {
                                !made -> f0
                                isWall -> f0.copy(walls = f0.walls + Wall(id, ax, ay, bx, by, plan.wallThick))
                                else -> f0.copy(dims = f0.dims + Dim(id, ax, ay, bx, by))
                            }
                        )
                    }
                    override fun end() { if (made) sel = Sel(if (isWall) SelType.WALL else SelType.DIM, id) }
                }
            }
            else -> return Pan(sx0, sy0)
        }
    }

    private fun moveSel(s: Sel, f0: Floor, wx0: Double, wy0: Double): DragAct = object : DragAct {
        override fun move(sx: Float, sy: Float) {
            val dx = view.wx(sx) - wx0; val dy = view.wy(sy) - wy0
            setFloorData(moved(f0, s, dx, dy))
        }
    }

    private fun moved(f0: Floor, s: Sel, dx: Double, dy: Double): Floor {
        return when (s.type) {
            SelType.ROOM -> {
                val r0 = f0.rooms.firstOrNull { it.id == s.id } ?: return f0
                var nx = sn(r0.x + dx); var ny = sn(r0.y + dy)
                val ex = edgesX(r0.id); val ey = edgesY(r0.id)
                val mx = magnet(nx, ex); nx = if (mx != nx) mx else magnet(nx + r0.w, ex) - r0.w
                val my = magnet(ny, ey); ny = if (my != ny) my else magnet(ny + r0.h, ey) - r0.h
                val ddx = nx - r0.x; val ddy = ny - r0.y
                val ops = Geo.openingsOn(r0, f0, plan.wallThick / 2 + 1)
                val pad = plan.wallThick / 2 + 1
                fun inside(x: Double, y: Double) = Geo.roomAt(f0, x, y, pad)?.id == r0.id
                f0.copy(
                    rooms = f0.rooms.map { if (it.id == r0.id) it.copy(x = nx, y = ny) else it },
                    openings = f0.openings.map { if (it.id in ops) it.copy(x = it.x + ddx, y = it.y + ddy) else it },
                    items = f0.items.map { if (inside(it.x, it.y)) it.copy(x = it.x + ddx, y = it.y + ddy) else it },
                    elecs = f0.elecs.map { if (inside(it.x, it.y)) it.copy(x = it.x + ddx, y = it.y + ddy) else it },
                    labels = f0.labels.map { if (inside(it.x, it.y)) it.copy(x = it.x + ddx, y = it.y + ddy) else it }
                )
            }
            SelType.ITEM -> f0.copy(items = f0.items.map { if (it.id == s.id) it.copy(x = sn(it.x + dx), y = sn(it.y + dy)) else it })
            SelType.ELEC -> f0.copy(elecs = f0.elecs.map { if (it.id == s.id) it.copy(x = snFine(it.x + dx), y = snFine(it.y + dy)) else it })
            SelType.LABEL -> f0.copy(labels = f0.labels.map { if (it.id == s.id) it.copy(x = it.x + dx, y = it.y + dy) else it })
            SelType.WALL -> {
                val ddx = sn(dx); val ddy = sn(dy)
                f0.copy(walls = f0.walls.map { if (it.id == s.id) it.copy(x1 = it.x1 + ddx, y1 = it.y1 + ddy, x2 = it.x2 + ddx, y2 = it.y2 + ddy) else it })
            }
            SelType.DIM -> {
                val ddx = sn(dx); val ddy = sn(dy)
                f0.copy(dims = f0.dims.map { if (it.id == s.id) it.copy(x1 = it.x1 + ddx, y1 = it.y1 + ddy, x2 = it.x2 + ddx, y2 = it.y2 + ddy) else it })
            }
            SelType.OPENING -> {
                val o0 = f0.openings.firstOrNull { it.id == s.id } ?: return f0
                val rest = f0.copy(openings = f0.openings.filter { it.id != s.id })
                val p = Geo.placeOnWall(rest, o0.x + dx, o0.y + dy, (60f * d / view.scale).toDouble(), snapStep()) ?: return f0
                f0.copy(openings = f0.openings.map { if (it.id == s.id) it.copy(x = p.x, y = p.y, angle = p.angle) else it })
            }
            SelType.WIRE -> f0
        }
    }

    private fun resize(s: Sel, hix: Int, f0: Floor): DragAct = object : DragAct {
        override fun move(sx: Float, sy: Float) {
            val px = view.wx(sx); val py = view.wy(sy)
            setFloorData(resized(f0, s, hix, px, py))
        }
    }

    private fun resized(f0: Floor, s: Sel, hix: Int, px: Double, py: Double): Floor {
        when (s.type) {
            SelType.ROOM -> {
                val r0 = f0.rooms.firstOrNull { it.id == s.id } ?: return f0
                val corners = listOf(r0.x to r0.y, r0.x + r0.w to r0.y, r0.x + r0.w to r0.y + r0.h, r0.x to r0.y + r0.h)
                val (ox, oy) = corners[(hix + 2) % 4]
                val nx = magnet(sn(px), edgesX(r0.id)); val ny = magnet(sn(py), edgesY(r0.id))
                var x1 = min(ox, nx); var x2 = max(ox, nx); var y1 = min(oy, ny); var y2 = max(oy, ny)
                if (x2 - x1 < 12) { if (nx < ox) x1 = x2 - 12 else x2 = x1 + 12 }
                if (y2 - y1 < 12) { if (ny < oy) y1 = y2 - 12 else y2 = y1 + 12 }
                val r = r0.copy(x = x1, y = y1, w = x2 - x1, h = y2 - y1)
                return f0.copy(rooms = f0.rooms.map { if (it.id == r0.id) r else it }, openings = keepOnSides(f0, r0, r))
            }
            SelType.ITEM -> {
                val i0 = f0.items.firstOrNull { it.id == s.id } ?: return f0
                val corners = listOf(
                    i0.x - i0.bw / 2 to i0.y - i0.bh / 2, i0.x + i0.bw / 2 to i0.y - i0.bh / 2,
                    i0.x + i0.bw / 2 to i0.y + i0.bh / 2, i0.x - i0.bw / 2 to i0.y + i0.bh / 2
                )
                val (ox, oy) = corners[(hix + 2) % 4]
                val nx = snFine(px); val ny = snFine(py)
                val bw = max(abs(nx - ox), 6.0); val bh = max(abs(ny - oy), 6.0)
                val cx = if (nx >= ox) ox + bw / 2 else ox - bw / 2
                val cy = if (ny >= oy) oy + bh / 2 else oy - bh / 2
                val (w, h) = if (i0.rot % 2 == 0) bw to bh else bh to bw
                return f0.copy(items = f0.items.map { if (it.id == i0.id) it.copy(x = cx, y = cy, w = w, h = h) else it })
            }
            SelType.WALL -> {
                val w0 = f0.walls.firstOrNull { it.id == s.id } ?: return f0
                val (fx, fy) = if (hix == 0) w0.x2 to w0.y2 else w0.x1 to w0.y1
                val (bx, by) = ortho(fx, fy, magnet(sn(px), edgesX(null)), magnet(sn(py), edgesY(null)))
                val w = if (hix == 0) w0.copy(x1 = bx, y1 = by) else w0.copy(x2 = bx, y2 = by)
                return f0.copy(walls = f0.walls.map { if (it.id == w0.id) w else it })
            }
            SelType.DIM -> {
                val m0 = f0.dims.firstOrNull { it.id == s.id } ?: return f0
                val (fx, fy) = if (hix == 0) m0.x2 to m0.y2 else m0.x1 to m0.y1
                val (bx, by) = ortho(fx, fy, sn(px), sn(py))
                val m = if (hix == 0) m0.copy(x1 = bx, y1 = by) else m0.copy(x2 = bx, y2 = by)
                return f0.copy(dims = f0.dims.map { if (it.id == m0.id) m else it })
            }
            else -> return f0
        }
    }

    /** When a room changes size, its doors and windows stay on the same side of it. */
    private fun keepOnSides(f0: Floor, r0: Room, r: Room): List<Opening> {
        val sides0 = r0.sides(); val tolS = plan.wallThick / 2 + 1
        return f0.openings.map { o ->
            val side = sides0.indexOfFirst { Geo.dist(it, o.x, o.y) <= tolS }
            if (side < 0) return@map o
            val hw = o.width / 2
            fun clampX(x: Double) = if (r.w <= o.width) r.x + r.w / 2 else x.coerceIn(r.x + hw, r.x + r.w - hw)
            fun clampY(y: Double) = if (r.h <= o.width) r.y + r.h / 2 else y.coerceIn(r.y + hw, r.y + r.h - hw)
            when (side) {
                0 -> o.copy(x = clampX(o.x), y = r.y)
                1 -> o.copy(x = r.x + r.w, y = clampY(o.y))
                2 -> o.copy(x = clampX(o.x), y = r.y + r.h)
                else -> o.copy(x = r.x, y = clampY(o.y))
            }
        }
    }

    // ---------- actions on the picked part ----------
    fun deleteSel() {
        val s = sel ?: return
        change { f ->
            when (s.type) {
                SelType.ROOM -> {
                    val r = f.rooms.firstOrNull { it.id == s.id } ?: return@change f
                    val others = f.copy(rooms = f.rooms.filter { it.id != r.id })
                    val keepSegs = Geo.wallSegs(others)
                    val mine = Geo.openingsOn(r, f, plan.wallThick / 2 + 1)
                    others.copy(openings = f.openings.filter { o -> o.id !in mine || keepSegs.any { Geo.dist(it, o.x, o.y) <= plan.wallThick / 2 + 1 } })
                }
                SelType.WALL -> f.copy(walls = f.walls.filter { it.id != s.id })
                SelType.OPENING -> f.copy(openings = f.openings.filter { it.id != s.id })
                SelType.ITEM -> f.copy(items = f.items.filter { it.id != s.id })
                SelType.ELEC -> f.copy(elecs = f.elecs.filter { it.id != s.id }, wires = f.wires.filter { it.a != s.id && it.b != s.id })
                SelType.WIRE -> f.copy(wires = f.wires.filter { it.id != s.id })
                SelType.LABEL -> f.copy(labels = f.labels.filter { it.id != s.id })
                SelType.DIM -> f.copy(dims = f.dims.filter { it.id != s.id })
            }
        }
        if (wireStart == s.id) wireStart = null
        sel = null
    }

    fun duplicateSel() {
        val s = sel ?: return
        val f = floor
        when (s.type) {
            SelType.ROOM -> f.rooms.firstOrNull { it.id == s.id }?.let { r ->
                val c = r.copy(id = newId(), name = r.name + " copy", x = r.x + r.w, color = (r.color + 1) % 8)
                change { it.copy(rooms = it.rooms + c) }; sel = Sel(SelType.ROOM, c.id)
            }
            SelType.ITEM -> f.items.firstOrNull { it.id == s.id }?.let { i ->
                val c = i.copy(id = newId(), x = i.x + 24, y = i.y + 24)
                change { it.copy(items = it.items + c) }; sel = Sel(SelType.ITEM, c.id)
            }
            SelType.ELEC -> f.elecs.firstOrNull { it.id == s.id }?.let { e ->
                val c = e.copy(id = newId(), x = e.x + 18)
                change { it.copy(elecs = it.elecs + c) }; sel = Sel(SelType.ELEC, c.id)
            }
            else -> {}
        }
    }

    fun rotateSel() {
        val s = sel ?: return
        when (s.type) {
            SelType.ITEM -> change { f -> f.copy(items = f.items.map { if (it.id == s.id) it.copy(rot = (it.rot + 1) % 4) else it }) }
            SelType.ELEC -> change { f -> f.copy(elecs = f.elecs.map { if (it.id == s.id) it.copy(rot = (it.rot + 1) % 4) else it }) }
            SelType.ROOM -> {
                val r0 = floor.rooms.firstOrNull { it.id == s.id } ?: return
                val r = r0.copy(w = r0.h, h = r0.w)
                change { f -> f.copy(rooms = f.rooms.map { if (it.id == r0.id) r else it }, openings = keepOnSides(f, r0, r)) }
            }
            else -> {}
        }
    }

    // ---------- field edits ----------
    fun setRoom(id: String, key: String, fn: (Room) -> Room) = edit("room:$id:$key") { f ->
        val r0 = f.rooms.firstOrNull { it.id == id } ?: return@edit f
        val r = fn(r0)
        f.copy(rooms = f.rooms.map { if (it.id == id) r else it }, openings = if (r.w != r0.w || r.h != r0.h) keepOnSides(f, r0, r) else f.openings)
    }
    fun setWall(id: String, key: String, fn: (Wall) -> Wall) = edit("wall:$id:$key") { f -> f.copy(walls = f.walls.map { if (it.id == id) fn(it) else it }) }
    fun setOpening(id: String, key: String, fn: (Opening) -> Opening) = edit("open:$id:$key") { f -> f.copy(openings = f.openings.map { if (it.id == id) fn(it) else it }) }
    fun setItem(id: String, key: String, fn: (Item) -> Item) = edit("item:$id:$key") { f -> f.copy(items = f.items.map { if (it.id == id) fn(it) else it }) }
    fun setElec(id: String, key: String, fn: (Elec) -> Elec) = edit("elec:$id:$key") { f -> f.copy(elecs = f.elecs.map { if (it.id == id) fn(it) else it }) }
    fun setLabel(id: String, key: String, fn: (Label) -> Label) = edit("label:$id:$key") { f -> f.copy(labels = f.labels.map { if (it.id == id) fn(it) else it }) }
    fun setDim(id: String, key: String, fn: (Dim) -> Dim) = edit("dim:$id:$key") { f -> f.copy(dims = f.dims.map { if (it.id == id) fn(it) else it }) }

    /** Changes a line's length, keeping its start point and direction. */
    fun withLength(x1: Double, y1: Double, x2: Double, y2: Double, len: Double): Pair<Double, Double> {
        val l = hypot(x2 - x1, y2 - y1)
        if (l < 0.01) return (x1 + len) to y1
        return (x1 + (x2 - x1) / l * len) to (y1 + (y2 - y1) / l * len)
    }
}
