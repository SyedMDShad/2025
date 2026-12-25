package bd.shad.floorplan

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Every length in a plan is kept in inches (as a decimal number), whatever unit the plan shows.
 * x grows to the right (east), y grows downwards (south), like the screen.
 */

fun newId(): String = UUID.randomUUID().toString().replace("-", "").substring(0, 14)

const val IN_PER_M = 39.37007874015748

enum class Units { FEET, METRES }

/** A room is a rectangle: top-left corner, width (x) and length (y). Its walls are drawn on its four sides. */
data class Room(
    val id: String = newId(), val name: String = "Room",
    val x: Double, val y: Double, val w: Double, val h: Double,
    val color: Int = 0
) {
    val area: Double get() = w * h
    fun contains(px: Double, py: Double, pad: Double = 0.0) = px >= x - pad && px <= x + w + pad && py >= y - pad && py <= y + h + pad
    /** The four sides as segments: top, right, bottom, left. */
    fun sides(): List<Seg> = listOf(
        Seg(x, y, x + w, y), Seg(x + w, y, x + w, y + h), Seg(x, y + h, x + w, y + h), Seg(x, y, x, y + h)
    )
}

/** A wall drawn on its own, like a boundary wall or a part wall that is not a room side. */
data class Wall(val id: String = newId(), val x1: Double, val y1: Double, val x2: Double, val y2: Double, val thick: Double = 5.0) {
    val length: Double get() = hypot(x2 - x1, y2 - y1)
    fun seg() = Seg(x1, y1, x2, y2)
}

object OpenKind {
    const val DOOR = 0; const val DOUBLE = 1; const val SLIDING = 2; const val OPENING = 3; const val WINDOW = 4; const val VENT = 5
    val names = listOf("Door", "Double door", "Sliding door", "Opening", "Window", "Ventilator")
    fun isDoor(k: Int) = k <= OPENING
    fun defaultWidth(k: Int) = when (k) { DOOR -> 36.0; DOUBLE -> 60.0; SLIDING -> 72.0; OPENING -> 42.0; WINDOW -> 48.0; else -> 24.0 }
}

/** A door or window sitting in a wall. (x, y) is its middle; angle is the wall direction in degrees. */
data class Opening(
    val id: String = newId(), val kind: Int = OpenKind.DOOR,
    val x: Double, val y: Double, val angle: Double = 0.0, val width: Double = 36.0,
    val flip: Boolean = false, val mirror: Boolean = false
)

/** Fixtures and furniture. (x, y) is the middle; w is across, h is along; rot is 0..3 quarter turns. */
data class Item(val id: String = newId(), val kind: String, val x: Double, val y: Double, val w: Double, val h: Double, val rot: Int = 0) {
    val bw: Double get() = if (rot % 2 == 0) w else h
    val bh: Double get() = if (rot % 2 == 0) h else w
    fun contains(px: Double, py: Double, pad: Double = 0.0) = abs(px - x) <= bw / 2 + pad && abs(py - y) <= bh / 2 + pad
}

data class ItemKind(val key: String, val name: String, val w: Double, val h: Double)

object Items {
    val all = listOf(
        ItemKind("stairs", "Stairs", 42.0, 120.0),
        ItemKind("commode", "Commode", 20.0, 28.0),
        ItemKind("lowpan", "Low pan", 18.0, 24.0),
        ItemKind("basin", "Basin", 22.0, 18.0),
        ItemKind("shower", "Shower", 36.0, 36.0),
        ItemKind("tub", "Bathtub", 30.0, 60.0),
        ItemKind("sink", "Kitchen sink", 36.0, 20.0),
        ItemKind("counter", "Counter", 96.0, 24.0),
        ItemKind("stove", "Stove", 30.0, 20.0),
        ItemKind("fridge", "Fridge", 28.0, 28.0),
        ItemKind("bed", "Bed", 60.0, 78.0),
        ItemKind("sofa", "Sofa", 78.0, 34.0),
        ItemKind("table", "Dining table", 60.0, 36.0),
        ItemKind("desk", "Desk", 48.0, 24.0),
        ItemKind("wardrobe", "Wardrobe", 48.0, 24.0),
        ItemKind("tank", "Water tank", 36.0, 36.0),
        ItemKind("car", "Car", 72.0, 168.0),
        ItemKind("column", "Column", 10.0, 10.0)
    )
    fun of(key: String): ItemKind = all.firstOrNull { it.key == key } ?: ItemKind(key, key.replaceFirstChar { it.uppercase() }, 24.0, 24.0)
    /** Kinds that are part of the building (always shown), not loose furniture. */
    val fixed = setOf("stairs", "commode", "lowpan", "basin", "shower", "tub", "sink", "counter", "tank", "column")
}

/** A point on the electrical layer. */
data class Elec(val id: String = newId(), val kind: String, val x: Double, val y: Double, val label: String = "", val rot: Int = 0, val ways: Int = 0)

data class ElecKind(val key: String, val name: String, val short: String)

object ElecKinds {
    val all = listOf(
        ElecKind("board", "Switch board", "SB"),
        ElecKind("switch", "Switch", "S"),
        ElecKind("socket", "Socket", "SKT"),
        ElecKind("power", "Power socket (15A)", "P"),
        ElecKind("ac", "AC point", "AC"),
        ElecKind("light", "Light", "L"),
        ElecKind("tube", "Tube light", "T"),
        ElecKind("fan", "Ceiling fan", "F"),
        ElecKind("exhaust", "Exhaust fan", "EX"),
        ElecKind("tv", "TV / internet", "TV"),
        ElecKind("bell", "Calling bell", "B"),
        ElecKind("db", "DB box", "DB"),
        ElecKind("meter", "Meter", "M"),
        ElecKind("ips", "IPS / solar", "IPS"),
        ElecKind("cctv", "CCTV camera", "CAM")
    )
    fun of(key: String): ElecKind = all.firstOrNull { it.key == key } ?: ElecKind(key, key, key.uppercase())
}

/** A wire run between two electrical points. */
data class Wire(val id: String = newId(), val a: String, val b: String)

data class Label(val id: String = newId(), val text: String, val x: Double, val y: Double, val size: Int = 1)

/** A measuring line drawn by hand. */
data class Dim(val id: String = newId(), val x1: Double, val y1: Double, val x2: Double, val y2: Double) {
    val length: Double get() = hypot(x2 - x1, y2 - y1)
}

data class Floor(
    val id: String = newId(), val name: String = "Ground floor",
    val rooms: List<Room> = emptyList(), val walls: List<Wall> = emptyList(), val openings: List<Opening> = emptyList(),
    val items: List<Item> = emptyList(), val elecs: List<Elec> = emptyList(), val wires: List<Wire> = emptyList(),
    val labels: List<Label> = emptyList(), val dims: List<Dim> = emptyList()
) {
    val area: Double get() = rooms.sumOf { it.area }
    fun isEmpty() = rooms.isEmpty() && walls.isEmpty() && openings.isEmpty() && items.isEmpty() && elecs.isEmpty() && labels.isEmpty() && dims.isEmpty()
}

data class Plan(
    val id: String = newId(), val name: String = "My House", val units: Units = Units.FEET,
    val wallThick: Double = 5.0, val floors: List<Floor> = listOf(Floor()),
    val created: Long = System.currentTimeMillis(), val updated: Long = System.currentTimeMillis()
) {
    val area: Double get() = floors.sumOf { it.area }
}

data class Seg(val x1: Double, val y1: Double, val x2: Double, val y2: Double) {
    val length: Double get() = hypot(x2 - x1, y2 - y1)
    /** Degrees, 0 along x, 90 along y. */
    val angle: Double get() = Math.toDegrees(atan2(y2 - y1, x2 - x1))
}

data class Bounds(val minX: Double, val minY: Double, val maxX: Double, val maxY: Double) {
    val w get() = maxX - minX
    val h get() = maxY - minY
}

object Geo {
    /** Closest point on a segment and its distance. Returns (x, y, t, dist). */
    fun project(s: Seg, px: Double, py: Double): DoubleArray {
        val dx = s.x2 - s.x1; val dy = s.y2 - s.y1
        val l2 = dx * dx + dy * dy
        val t = if (l2 == 0.0) 0.0 else (((px - s.x1) * dx + (py - s.y1) * dy) / l2).coerceIn(0.0, 1.0)
        val x = s.x1 + t * dx; val y = s.y1 + t * dy
        return doubleArrayOf(x, y, t, hypot(px - x, py - y))
    }

    fun dist(s: Seg, px: Double, py: Double) = project(s, px, py)[3]

    fun snap(v: Double, step: Double): Double = if (step <= 0) v else round(v / step) * step

    /** All wall lines of a floor (room sides and loose walls). */
    fun wallSegs(f: Floor): List<Seg> = f.rooms.flatMap { it.sides() } + f.walls.map { it.seg() }

    /** The end points of a door or window. */
    fun openingSeg(o: Opening): Seg {
        val a = Math.toRadians(o.angle)
        val hx = cos(a) * o.width / 2; val hy = sin(a) * o.width / 2
        return Seg(o.x - hx, o.y - hy, o.x + hx, o.y + hy)
    }

    fun bounds(f: Floor): Bounds? {
        var minX = Double.MAX_VALUE; var minY = Double.MAX_VALUE; var maxX = -Double.MAX_VALUE; var maxY = -Double.MAX_VALUE
        fun add(x: Double, y: Double) { minX = min(minX, x); minY = min(minY, y); maxX = max(maxX, x); maxY = max(maxY, y) }
        f.rooms.forEach { add(it.x, it.y); add(it.x + it.w, it.y + it.h) }
        f.walls.forEach { add(it.x1, it.y1); add(it.x2, it.y2) }
        f.items.forEach { add(it.x - it.bw / 2, it.y - it.bh / 2); add(it.x + it.bw / 2, it.y + it.bh / 2) }
        f.elecs.forEach { add(it.x, it.y) }
        f.labels.forEach { add(it.x, it.y) }
        f.dims.forEach { add(it.x1, it.y1); add(it.x2, it.y2) }
        f.openings.forEach { val s = openingSeg(it); add(s.x1, s.y1); add(s.x2, s.y2) }
        if (minX == Double.MAX_VALUE) return null
        return Bounds(minX, minY, maxX, maxY)
    }

    fun boundsAll(p: Plan): Bounds? = p.floors.mapNotNull { bounds(it) }.reduceOrNull { a, b ->
        Bounds(min(a.minX, b.minX), min(a.minY, b.minY), max(a.maxX, b.maxX), max(a.maxY, b.maxY))
    }

    /** Puts a door or window on the nearest wall within [reach] inches. Returns null when no wall is near. */
    fun placeOnWall(f: Floor, px: Double, py: Double, reach: Double, step: Double): Opening? {
        var best: Seg? = null; var bestD = reach
        for (s in wallSegs(f)) {
            if (s.length < 6) continue
            val d = dist(s, px, py)
            if (d < bestD) { bestD = d; best = s }
        }
        val s = best ?: return null
        val pr = project(s, px, py)
        // snap the middle along the wall to the grid, measured from the wall start
        val along = snap(pr[2] * s.length, step).coerceIn(0.0, s.length)
        val a = Math.toRadians(s.angle)
        var ang = s.angle
        while (ang < 0) ang += 180.0
        while (ang >= 180) ang -= 180.0
        return Opening(x = s.x1 + cos(a) * along, y = s.y1 + sin(a) * along, angle = ang)
    }

    /** Doors and windows that sit on one of the sides of this room. */
    fun openingsOn(r: Room, f: Floor, tol: Double = 2.0): Set<String> {
        val sides = r.sides()
        return f.openings.filter { o -> sides.any { dist(it, o.x, o.y) <= tol } }.map { it.id }.toSet()
    }

    /** Which room holds this point (the smallest one, when rooms overlap). */
    fun roomAt(f: Floor, x: Double, y: Double, pad: Double = 0.0): Room? =
        f.rooms.filter { it.contains(x, y, pad) }.minByOrNull { it.area }

    /** Approximate wire length: wires run along walls and ceilings, so straight sideways plus straight up/down. */
    fun wireLength(f: Floor, w: Wire): Double? {
        val a = f.elecs.firstOrNull { it.id == w.a } ?: return null
        val b = f.elecs.firstOrNull { it.id == w.b } ?: return null
        return abs(a.x - b.x) + abs(a.y - b.y)
    }

    fun rotateTurns(r: Int) = ((r % 4) + 4) % 4
    fun sq(v: Double) = v * v
    fun len(x: Double, y: Double) = sqrt(x * x + y * y)
}

/** Lengths and areas for the screen, in feet and inches or metres. */
object Fmt {
    fun len(inches: Double, u: Units): String = if (u == Units.FEET) ftIn(inches) else metres(inches)

    fun ftIn(inches: Double): String {
        val total = Math.round(abs(inches))
        val ft = total / 12; val inch = total % 12
        val sign = if (inches < -0.5) "-" else ""
        return "$sign$ft'$inch\""
    }

    fun metres(inches: Double): String = String.format(Locale.US, "%.2f m", inches / IN_PER_M)

    /** Short for typing back into a field: 12'6" or 3.81 */
    fun edit(inches: Double, u: Units): String = if (u == Units.FEET) ftIn(inches) else String.format(Locale.US, "%.2f", inches / IN_PER_M)

    fun area(sqIn: Double, u: Units): String = if (u == Units.FEET) String.format(Locale.US, "%,.0f sq ft", sqIn / 144.0)
    else String.format(Locale.US, "%,.1f m²", sqIn / (IN_PER_M * IN_PER_M))

    fun areaBoth(sqIn: Double): String = String.format(Locale.US, "%,.0f sq ft · %,.1f m²", sqIn / 144.0, sqIn / (IN_PER_M * IN_PER_M))

    fun size(w: Double, h: Double, u: Units): String = if (u == Units.FEET) "${ftIn(w)} × ${ftIn(h)}"
    else String.format(Locale.US, "%.2f × %.2f m", w / IN_PER_M, h / IN_PER_M)

    fun wire(inches: Double, u: Units): String = if (u == Units.FEET) String.format(Locale.US, "%,.0f ft", inches / 12.0)
    else String.format(Locale.US, "%,.1f m", inches / IN_PER_M)

    private val ftInRe = Regex("""^(\d+(?:\.\d+)?)\s*'\s*(?:(\d+(?:\.\d+)?)\s*"?)?$""")
    private val inRe = Regex("""^(\d+(?:\.\d+)?)\s*"$""")
    private val twoNums = Regex("""^(\d+)\s+(\d+(?:\.\d+)?)$""")
    private val metreRe = Regex("""^(\d+(?:\.\d+)?)\s*m$""")
    private val cmRe = Regex("""^(\d+(?:\.\d+)?)\s*cm$""")
    private val mmRe = Regex("""^(\d+(?:\.\d+)?)\s*mm$""")

    /**
     * Reads what someone typed as a length and gives inches.
     * Feet plans: 12'6", 12' 6, 12 6, 12.5 (feet), 150" (inches), and also 3.8 m or 380 cm.
     * Metre plans: 3.8 (metres), 380 cm, 3800 mm, and also 12'6".
     */
    fun parseLen(s: String, u: Units): Double? {
        var t = s.trim().lowercase(Locale.US).replace(",", ".")
            .replace("’", "'").replace("′", "'").replace("″", "\"").replace("”", "\"").replace("''", "\"")
            .replace(Regex("""\s*(feet|foot|ft)\b"""), "'").replace(Regex("""\s*(inches|inch|in)\b"""), "\"")
            .replace(Regex("""\s*(metres|meters|metre|meter)\b"""), "m")
        t = t.trim()
        if (t.isEmpty()) return null
        val v: Double? = run {
            ftInRe.matchEntire(t)?.let { m ->
                val ft = m.groupValues[1].toDouble(); val inch = m.groupValues[2].toDoubleOrNull() ?: 0.0
                return@run ft * 12 + inch
            }
            inRe.matchEntire(t)?.let { return@run it.groupValues[1].toDouble() }
            mmRe.matchEntire(t)?.let { return@run it.groupValues[1].toDouble() / 1000.0 * IN_PER_M }
            cmRe.matchEntire(t)?.let { return@run it.groupValues[1].toDouble() / 100.0 * IN_PER_M }
            metreRe.matchEntire(t)?.let { return@run it.groupValues[1].toDouble() * IN_PER_M }
            if (u == Units.FEET) twoNums.matchEntire(t)?.let { m -> return@run m.groupValues[1].toDouble() * 12 + m.groupValues[2].toDouble() }
            t.toDoubleOrNull()?.let { n -> return@run if (u == Units.FEET) n * 12 else n * IN_PER_M }
            null
        }
        return v?.takeIf { it > 0 && it < 1_000_000 }
    }

    fun date(ms: Long): String = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        .format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US))
}

object Day {
    fun today(): String = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
    fun nice(d: String): String = runCatching { LocalDate.parse(d).format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.US)) }.getOrDefault(d)
}

/** Room-by-room counts of electrical points, for the schedule and the PDF. */
data class RoomElec(val room: String, val counts: Map<String, Int>)

object Summary {
    fun elecByRoom(f: Floor, pad: Double): List<RoomElec> {
        val by = linkedMapOf<String, MutableMap<String, Int>>()
        f.rooms.sortedBy { it.name.lowercase(Locale.US) }.forEach { by[it.name] = linkedMapOf() }
        for (e in f.elecs) {
            val r = Geo.roomAt(f, e.x, e.y, pad)?.name ?: "Outside rooms"
            val m = by.getOrPut(r) { linkedMapOf() }
            m[e.kind] = (m[e.kind] ?: 0) + 1
        }
        return by.filter { it.value.isNotEmpty() }.map { RoomElec(it.key, it.value) }
    }

    fun elecTotals(f: Floor): Map<String, Int> {
        val m = linkedMapOf<String, Int>()
        ElecKinds.all.forEach { k -> val n = f.elecs.count { it.kind == k.key }; if (n > 0) m[k.key] = n }
        f.elecs.filter { e -> ElecKinds.all.none { it.key == e.kind } }.forEach { m[it.kind] = (m[it.kind] ?: 0) + 1 }
        return m
    }

    fun wireTotal(f: Floor): Double = f.wires.sumOf { Geo.wireLength(f, it) ?: 0.0 }

    fun countsText(m: Map<String, Int>): String = m.entries.joinToString(", ") { "${it.value} ${ElecKinds.of(it.key).name.lowercase(Locale.US)}" }
}

// ---------------- JSON ----------------

object Json {
    const val APP = "syed-floorplan"

    private fun d(o: JSONObject, k: String, def: Double = 0.0): Double = o.optDouble(k, def).let { if (it.isNaN()) def else it }

    fun room(r: Room) = JSONObject().put("id", r.id).put("name", r.name).put("x", r.x).put("y", r.y).put("w", r.w).put("h", r.h).put("color", r.color)
    fun room(o: JSONObject) = Room(o.optString("id", newId()), o.optString("name", "Room"), d(o, "x"), d(o, "y"), d(o, "w", 120.0), d(o, "h", 120.0), o.optInt("color", 0))

    fun wall(w: Wall) = JSONObject().put("id", w.id).put("x1", w.x1).put("y1", w.y1).put("x2", w.x2).put("y2", w.y2).put("t", w.thick)
    fun wall(o: JSONObject) = Wall(o.optString("id", newId()), d(o, "x1"), d(o, "y1"), d(o, "x2"), d(o, "y2"), d(o, "t", 5.0))

    fun open(p: Opening) = JSONObject().put("id", p.id).put("k", p.kind).put("x", p.x).put("y", p.y).put("a", p.angle).put("w", p.width)
        .put("flip", p.flip).put("mirror", p.mirror)
    fun open(o: JSONObject) = Opening(o.optString("id", newId()), o.optInt("k", 0), d(o, "x"), d(o, "y"), d(o, "a"), d(o, "w", 36.0),
        o.optBoolean("flip"), o.optBoolean("mirror"))

    fun item(i: Item) = JSONObject().put("id", i.id).put("k", i.kind).put("x", i.x).put("y", i.y).put("w", i.w).put("h", i.h).put("r", i.rot)
    fun item(o: JSONObject) = Item(o.optString("id", newId()), o.optString("k", "table"), d(o, "x"), d(o, "y"), d(o, "w", 24.0), d(o, "h", 24.0), o.optInt("r", 0))

    fun elec(e: Elec) = JSONObject().put("id", e.id).put("k", e.kind).put("x", e.x).put("y", e.y).put("l", e.label).put("r", e.rot).put("ways", e.ways)
    fun elec(o: JSONObject) = Elec(o.optString("id", newId()), o.optString("k", "socket"), d(o, "x"), d(o, "y"), o.optString("l", ""), o.optInt("r", 0), o.optInt("ways", 0))

    fun wire(w: Wire) = JSONObject().put("id", w.id).put("a", w.a).put("b", w.b)
    fun wire(o: JSONObject) = Wire(o.optString("id", newId()), o.optString("a"), o.optString("b"))

    fun label(l: Label) = JSONObject().put("id", l.id).put("t", l.text).put("x", l.x).put("y", l.y).put("s", l.size)
    fun label(o: JSONObject) = Label(o.optString("id", newId()), o.optString("t", ""), d(o, "x"), d(o, "y"), o.optInt("s", 1))

    fun dim(m: Dim) = JSONObject().put("id", m.id).put("x1", m.x1).put("y1", m.y1).put("x2", m.x2).put("y2", m.y2)
    fun dim(o: JSONObject) = Dim(o.optString("id", newId()), d(o, "x1"), d(o, "y1"), d(o, "x2"), d(o, "y2"))

    private fun <T> arr(list: List<T>, f: (T) -> JSONObject) = JSONArray().also { a -> list.forEach { a.put(f(it)) } }
    private fun <T> list(a: JSONArray?, f: (JSONObject) -> T): List<T> {
        if (a == null) return emptyList()
        val out = ArrayList<T>(a.length())
        for (i in 0 until a.length()) a.optJSONObject(i)?.let { o -> runCatching { f(o) }.getOrNull()?.let { out.add(it) } }
        return out
    }

    fun floor(f: Floor) = JSONObject().put("id", f.id).put("name", f.name)
        .put("rooms", arr(f.rooms, ::room)).put("walls", arr(f.walls, ::wall)).put("openings", arr(f.openings, ::open))
        .put("items", arr(f.items, ::item)).put("elecs", arr(f.elecs, ::elec)).put("wires", arr(f.wires, ::wire))
        .put("labels", arr(f.labels, ::label)).put("dims", arr(f.dims, ::dim))

    fun floor(o: JSONObject) = Floor(
        o.optString("id", newId()), o.optString("name", "Floor"),
        list(o.optJSONArray("rooms"), ::room), list(o.optJSONArray("walls"), ::wall), list(o.optJSONArray("openings"), ::open),
        list(o.optJSONArray("items"), ::item), list(o.optJSONArray("elecs"), ::elec), list(o.optJSONArray("wires"), ::wire),
        list(o.optJSONArray("labels"), ::label), list(o.optJSONArray("dims"), ::dim)
    )

    fun plan(p: Plan) = JSONObject().put("id", p.id).put("name", p.name).put("units", p.units.name).put("wall", p.wallThick)
        .put("floors", arr(p.floors, ::floor)).put("created", p.created).put("updated", p.updated)

    fun plan(o: JSONObject): Plan {
        val floors = list(o.optJSONArray("floors"), ::floor).ifEmpty { listOf(Floor()) }
        return Plan(
            o.optString("id", newId()), o.optString("name", "Plan"),
            runCatching { Units.valueOf(o.optString("units", "FEET")) }.getOrDefault(Units.FEET),
            d(o, "wall", 5.0), floors, o.optLong("created", System.currentTimeMillis()), o.optLong("updated", System.currentTimeMillis())
        )
    }

    fun all(plans: List<Plan>) = JSONObject().put("app", APP).put("version", 1).put("saved", System.currentTimeMillis())
        .put("plans", arr(plans, ::plan))

    fun isOurs(o: JSONObject) = o.optString("app") == APP && o.has("plans")

    fun plans(o: JSONObject): List<Plan> = list(o.optJSONArray("plans"), ::plan)
}

/** Starting plans. The sample follows the layout of a 4-room house with 2 washrooms, a hall and stairs. */
object Templates {
    val names = listOf("Blank", "4 rooms + 2 washrooms", "2-room flat")

    fun make(ix: Int, name: String, units: Units, wall: Double): Plan {
        val floor = when (ix) { 1 -> fourRoom(); 2 -> flat(); else -> Floor() }
        return Plan(name = name, units = units, wallThick = wall, floors = listOf(floor))
    }

    private fun ft(v: Double) = v * 12

    private fun fourRoom(): Floor {
        val rooms = listOf(
            Room(name = "R4", x = 0.0, y = 0.0, w = ft(12.0), h = ft(12.0), color = 0),
            Room(name = "W1", x = 0.0, y = ft(12.0), w = ft(6.0), h = ft(6.0), color = 4),
            Room(name = "W2", x = ft(6.0), y = ft(12.0), w = ft(6.0), h = ft(6.0), color = 4),
            Room(name = "R2", x = 0.0, y = ft(18.0), w = ft(12.0), h = ft(12.0), color = 1),
            Room(name = "Hall", x = ft(12.0), y = 0.0, w = ft(10.0), h = ft(30.0), color = 6),
            Room(name = "R3", x = ft(22.0), y = 0.0, w = ft(12.0), h = ft(15.0), color = 2),
            Room(name = "R1", x = ft(22.0), y = ft(15.0), w = ft(12.0), h = ft(15.0), color = 3)
        )
        val o = mutableListOf<Opening>()
        fun door(x: Double, y: Double, a: Double, w: Double = 36.0, flip: Boolean = false, k: Int = OpenKind.DOOR) =
            o.add(Opening(kind = k, x = x, y = y, angle = a, width = w, flip = flip))
        door(ft(12.0), ft(8.0), 90.0)                       // R4 to hall
        door(ft(3.0), ft(12.0), 0.0, 30.0, flip = true)     // W1 from R4
        door(ft(12.0), ft(15.0), 90.0, 30.0)                // W2 to hall
        door(ft(12.0), ft(22.0), 90.0)                      // R2 to hall
        door(ft(22.0), ft(11.0), 90.0, flip = true)         // R3 to hall
        door(ft(22.0), ft(19.0), 90.0, flip = true)         // R1 to hall
        door(ft(17.0), 0.0, 0.0, 42.0, flip = true)         // front door
        door(ft(17.0), ft(30.0), 0.0, 42.0)                 // back door
        fun win(x: Double, y: Double, a: Double, w: Double = 48.0, k: Int = OpenKind.WINDOW) = o.add(Opening(kind = k, x = x, y = y, angle = a, width = w))
        win(0.0, ft(6.0), 90.0); win(ft(6.0), 0.0, 0.0)
        win(ft(28.0), 0.0, 0.0); win(ft(34.0), ft(7.5), 90.0)
        win(ft(34.0), ft(22.5), 90.0); win(ft(28.0), ft(30.0), 0.0)
        win(0.0, ft(24.0), 90.0); win(ft(6.0), ft(30.0), 0.0)
        win(0.0, ft(15.0), 90.0, 18.0, OpenKind.VENT)
        val items = listOf(
            Item(kind = "stairs", x = ft(22.0) - 27.0, y = ft(6.5), w = 42.0, h = 120.0, rot = 2),
            Item(kind = "commode", x = ft(2.0), y = ft(17.0) - 14.0, w = 20.0, h = 28.0, rot = 2),
            Item(kind = "basin", x = ft(5.0), y = ft(17.5) - 9.0, w = 22.0, h = 18.0, rot = 2),
            Item(kind = "lowpan", x = ft(10.0), y = ft(17.0) - 12.0, w = 18.0, h = 24.0, rot = 2)
        )
        return Floor(name = "Ground floor", rooms = rooms, openings = o, items = items)
    }

    private fun flat(): Floor {
        val rooms = listOf(
            Room(name = "Bedroom 1", x = 0.0, y = 0.0, w = ft(12.0), h = ft(11.0), color = 0),
            Room(name = "Bedroom 2", x = ft(12.0), y = 0.0, w = ft(11.0), h = ft(11.0), color = 1),
            Room(name = "Living", x = 0.0, y = ft(11.0), w = ft(14.0), h = ft(12.0), color = 6),
            Room(name = "Kitchen", x = ft(14.0), y = ft(11.0), w = ft(9.0), h = ft(7.0), color = 5),
            Room(name = "Bath", x = ft(14.0), y = ft(18.0), w = ft(9.0), h = ft(5.0), color = 4)
        )
        val o = listOf(
            Opening(kind = OpenKind.DOOR, x = ft(6.0), y = ft(11.0), angle = 0.0, width = 36.0),
            Opening(kind = OpenKind.DOOR, x = ft(13.0), y = ft(11.0), angle = 0.0, width = 36.0),
            Opening(kind = OpenKind.OPENING, x = ft(14.0), y = ft(14.0), angle = 90.0, width = 36.0),
            Opening(kind = OpenKind.DOOR, x = ft(14.0), y = ft(20.5), angle = 90.0, width = 30.0, flip = true),
            Opening(kind = OpenKind.DOOR, x = ft(7.0), y = ft(23.0), angle = 0.0, width = 42.0),
            Opening(kind = OpenKind.WINDOW, x = ft(6.0), y = 0.0, angle = 0.0, width = 48.0),
            Opening(kind = OpenKind.WINDOW, x = ft(17.5), y = 0.0, angle = 0.0, width = 48.0),
            Opening(kind = OpenKind.WINDOW, x = 0.0, y = ft(17.0), angle = 90.0, width = 60.0)
        )
        return Floor(name = "Ground floor", rooms = rooms, openings = o)
    }
}
