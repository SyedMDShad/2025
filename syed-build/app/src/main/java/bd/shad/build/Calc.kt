package bd.shad.build

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToLong

/** Number and money formatting in the Bangladeshi way (lakh grouping: 1,23,456). */
object Fmt {
    fun group(n: Long): String {
        val neg = n < 0
        val s = abs(n).toString()
        val out = if (s.length <= 3) s else {
            val last3 = s.takeLast(3)
            var rest = s.dropLast(3)
            val parts = ArrayList<String>()
            while (rest.length > 2) { parts.add(0, rest.takeLast(2)); rest = rest.dropLast(2) }
            if (rest.isNotEmpty()) parts.add(0, rest)
            parts.joinToString(",") + "," + last3
        }
        return if (neg) "-$out" else out
    }

    fun tk(d: Double): String = "Tk " + group(d.roundToLong())

    /** Plain number with up to [dec] decimals, trailing zeros removed. */
    fun num(d: Double, dec: Int = 2): String {
        if (d.isNaN() || d.isInfinite()) return "0"
        val whole = d.roundToLong()
        if (abs(d - whole) < 1e-9) return group(whole)
        val s = String.format(Locale.US, "%.${dec}f", d).trimEnd('0').trimEnd('.')
        val dot = s.indexOf('.')
        if (dot < 0) return group(s.toLong())
        val intPart = s.substring(0, dot)
        val sign = if (intPart.startsWith("-")) "-" else ""
        return sign + group(intPart.removePrefix("-").toLongOrNull() ?: 0) + s.substring(dot)
    }

    fun parse(s: String): Double? {
        val t = s.trim().replace(",", "")
        if (t.isEmpty()) return null
        return t.toDoubleOrNull()
    }

    /** "1 day", "2 days", "1.5 days". */
    fun count(n: Double, one: String, many: String = one + "s"): String = num(n) + " " + if (n == 1.0) one else many
    fun count(n: Int, one: String, many: String = one + "s"): String = count(n.toDouble(), one, many)

    /** Feet in builders' style: 12.5 -> 12'6" */
    fun feet(d: Double): String {
        if (d <= 0) return "0'"
        var ft = floor(d).toLong()
        var inch = ((d - ft) * 12).let { Math.round(it).toLong() }
        if (inch >= 12) { ft += 1; inch = 0 }
        return if (inch == 0L) "$ft'" else "$ft'$inch\""
    }
}

/** Lengths typed by the user: "10.5", "10'6", "10' 6\"", "10ft 6in" all mean 10.5 feet. */
object Feet {
    private val ftIn = Regex("""^\s*(\d+(?:\.\d+)?)\s*(?:'|ft|feet)\s*(?:(\d+(?:\.\d+)?)\s*(?:"|''|in|inch)?)?\s*$""")
    fun parse(s: String): Double? {
        val t = s.trim().replace(",", "").lowercase(Locale.US)
        if (t.isEmpty()) return null
        t.toDoubleOrNull()?.let { return it }
        val m = ftIn.matchEntire(t) ?: return null
        val ft = m.groupValues[1].toDoubleOrNull() ?: return null
        val inch = m.groupValues[2].toDoubleOrNull() ?: 0.0
        return ft + inch / 12.0
    }
}

object Day {
    private val iso = DateTimeFormatter.ISO_LOCAL_DATE
    private val nice = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.US)
    private val short = DateTimeFormatter.ofPattern("d MMM", Locale.US)
    fun today(): String = LocalDate.now().format(iso)
    fun parse(d: String): LocalDate = runCatching { LocalDate.parse(d, iso) }.getOrElse { LocalDate.now() }
    fun nice(d: String): String = parse(d).format(nice)
    fun short(d: String): String = parse(d).format(short)
    fun plus(d: String, days: Long): String = parse(d).plusDays(days).format(iso)
    fun of(y: Int, m: Int, dd: Int): String = LocalDate.of(y, m, dd).format(iso)
}

/** Local prices in Taka. Every value can be changed in Settings > Material rates. */
data class Rates(
    val brick: Double = 13.0,          // per piece, first-class brick
    val cement: Double = 560.0,        // per 50 kg bag
    val sandFine: Double = 30.0,       // per cft, local sand for masonry and plaster
    val sandCoarse: Double = 60.0,     // per cft, Sylhet sand for concrete
    val stone: Double = 210.0,         // per cft, stone chips
    val brickChips: Double = 130.0,    // per cft, brick chips (khoa)
    val rod: Double = 95.0,            // per kg
    val paint: Double = 450.0,         // per litre
    val primer: Double = 300.0,        // per litre
    val tile: Double = 85.0            // per sqft
) {
    fun toMap(): Map<String, Double> = linkedMapOf(
        "brick" to brick, "cement" to cement, "sandFine" to sandFine, "sandCoarse" to sandCoarse, "stone" to stone,
        "brickChips" to brickChips, "rod" to rod, "paint" to paint, "primer" to primer, "tile" to tile
    )

    companion object {
        val labels = linkedMapOf(
            "brick" to ("Brick" to "per piece"), "cement" to ("Cement" to "per bag"), "sandFine" to ("Local sand" to "per cft"),
            "sandCoarse" to ("Sylhet sand" to "per cft"), "stone" to ("Stone chips" to "per cft"), "brickChips" to ("Brick chips" to "per cft"),
            "rod" to ("Rod (steel)" to "per kg"), "paint" to ("Paint" to "per litre"), "primer" to ("Primer" to "per litre"), "tile" to ("Tiles" to "per sqft")
        )

        fun fromMap(m: Map<String, Double>): Rates {
            val d = Rates()
            return Rates(
                m["brick"] ?: d.brick, m["cement"] ?: d.cement, m["sandFine"] ?: d.sandFine, m["sandCoarse"] ?: d.sandCoarse,
                m["stone"] ?: d.stone, m["brickChips"] ?: d.brickChips, m["rod"] ?: d.rod, m["paint"] ?: d.paint,
                m["primer"] ?: d.primer, m["tile"] ?: d.tile
            )
        }
    }
}

data class Line(val label: String, val value: String, val strong: Boolean = false)

data class CalcResult(val lines: List<Line>, val cost: Double, val summary: String) {
    val ok: Boolean get() = lines.isNotEmpty()
    companion object { val EMPTY = CalcResult(emptyList(), 0.0, "") }
}

/**
 * The building calculators. Units are the ones used on Bangladeshi sites: feet, inches, cft, 50 kg cement bags.
 * 1 bag of cement = 1.25 cft. Standard brick with mortar 10" x 5" x 3" (11.52 bricks per cft of brickwork).
 */
object Calc {
    const val BAG_CFT = 1.25
    const val BRICKS_PER_CFT = 11.52
    const val MORTAR_WET_PER_CFT = 0.2163   // mortar in 1 cft of brickwork (wet)
    const val MORTAR_DRY = 1.33
    const val CONCRETE_DRY = 1.54
    const val CFT_PER_M3 = 35.3147

    // ---------- Paint ----------
    data class PaintIn(
        val length: Double, val width: Double, val height: Double, val ceiling: Boolean,
        val directArea: Double = 0.0,           // if > 0, used instead of the room
        val doors: Int = 1, val doorW: Double = 3.5, val doorH: Double = 7.0,
        val windows: Int = 1, val winW: Double = 5.0, val winH: Double = 4.0,
        val coats: Int = 2, val coverage: Double = 110.0, val wastePct: Double = 5.0,
        val primer: Boolean = true, val primerCoverage: Double = 130.0,
        val labourPerSqft: Double = 0.0
    )

    fun paintArea(p: PaintIn): Double {
        if (p.directArea > 0) return p.directArea
        val walls = 2 * (p.length + p.width) * p.height
        val openings = p.doors * p.doorW * p.doorH + p.windows * p.winW * p.winH
        val ceil = if (p.ceiling) p.length * p.width else 0.0
        return (walls - openings).coerceAtLeast(0.0) + ceil
    }

    /** Cans to buy: 18.2 L drums, 3.64 L gallons and 1 L tins, with little left over. */
    fun cans(litres: Double): Triple<Int, Int, Int> {
        if (litres <= 0) return Triple(0, 0, 0)
        var big = floor(litres / 18.2).toInt()
        var rem = litres - big * 18.2
        var mid = floor(rem / 3.64).toInt()
        rem -= mid * 3.64
        var small = ceil(rem - 1e-9).toInt().coerceAtLeast(0)
        if (small >= 3) { mid += 1; small = 0 }
        if (mid >= 4) { big += 1; mid = 0; small = 0 }
        return Triple(big, mid, small)
    }

    fun cansText(litres: Double): String {
        val (b, m, s) = cans(litres)
        val parts = buildList {
            if (b > 0) add("$b x 18.2 L")
            if (m > 0) add("$m x 3.64 L")
            if (s > 0) add("$s x 1 L")
        }
        return if (parts.isEmpty()) "-" else parts.joinToString(" + ")
    }

    fun paint(p: PaintIn, r: Rates): CalcResult {
        val area = paintArea(p)
        if (area <= 0 || p.coverage <= 0 || p.coats <= 0) return CalcResult.EMPTY
        val waste = 1 + p.wastePct / 100
        val litres = area * p.coats / p.coverage * waste
        val primerL = if (p.primer && p.primerCoverage > 0) area / p.primerCoverage * waste else 0.0
        val labour = area * p.labourPerSqft
        val cost = litres * r.paint + primerL * r.primer + labour
        val lines = buildList {
            add(Line("Area to paint", "${Fmt.num(area, 1)} sqft"))
            add(Line("Paint (${p.coats} coats)", "${Fmt.num(litres, 1)} L"))
            add(Line("Cans to buy", cansText(litres)))
            if (primerL > 0) { add(Line("Primer (1 coat)", "${Fmt.num(primerL, 1)} L")); add(Line("Primer cans", cansText(primerL))) }
            add(Line("Paint cost", Fmt.tk(litres * r.paint)))
            if (primerL > 0) add(Line("Primer cost", Fmt.tk(primerL * r.primer)))
            if (labour > 0) add(Line("Painter labour", Fmt.tk(labour)))
            add(Line("Total cost", Fmt.tk(cost), strong = true))
        }
        return CalcResult(lines, cost, "${Fmt.num(area, 0)} sqft, ${Fmt.num(litres, 1)} L paint")
    }

    // ---------- Tiles ----------
    /** mode 0 = floor (L x W), 1 = walls (perimeter x height minus doors/windows), 2 = area typed in */
    data class TileIn(
        val mode: Int, val length: Double, val width: Double, val height: Double = 0.0,
        val directArea: Double = 0.0, val openingsArea: Double = 0.0,
        val tileW: Double = 24.0, val tileH: Double = 24.0,     // inches
        val perBox: Int = 4, val wastePct: Double = 10.0,
        val priceMode: Int = 0, val price: Double = 0.0,         // 0 = per sqft, 1 = per box
        val layingMortar: Boolean = false, val mortarInch: Double = 1.0
    )

    fun tileArea(t: TileIn): Double = when (t.mode) {
        0 -> t.length * t.width
        1 -> (2 * (t.length + t.width) * t.height - t.openingsArea).coerceAtLeast(0.0)
        else -> t.directArea
    }

    fun tiles(t: TileIn, r: Rates): CalcResult {
        val area = tileArea(t)
        val tileSqft = t.tileW * t.tileH / 144.0
        if (area <= 0 || tileSqft <= 0 || t.perBox <= 0) return CalcResult.EMPTY
        val pieces = ceil(area / tileSqft * (1 + t.wastePct / 100) - 1e-9).toInt()
        val boxes = ceil(pieces.toDouble() / t.perBox - 1e-9).toInt()
        val sqftBought = boxes * t.perBox * tileSqft
        val price = if (t.price > 0) t.price else if (t.priceMode == 0) r.tile else r.tile * t.perBox * tileSqft
        val tileCost = if (t.priceMode == 0) sqftBought * price else boxes * price
        var cost = tileCost
        val lines = mutableListOf(
            Line(if (t.mode == 1) "Wall area" else "Floor area", "${Fmt.num(area, 1)} sqft"),
            Line("Tile size", "${Fmt.num(t.tileW, 1)}\" x ${Fmt.num(t.tileH, 1)}\" (${Fmt.num(tileSqft, 2)} sqft)"),
            Line("Tiles needed (+${Fmt.num(t.wastePct, 0)}% cut and breakage)", "$pieces pcs"),
            Line("Boxes (${t.perBox} pcs each)", "$boxes boxes"),
            Line("You get", "${Fmt.num(sqftBought, 1)} sqft"),
            Line("Tiles cost", Fmt.tk(tileCost))
        )
        if (t.layingMortar && t.mortarInch > 0) {
            val m = mortar(area * t.mortarInch / 12.0, 4.0)
            lines.add(Line("Laying mortar 1:4, ${Fmt.num(t.mortarInch, 1)}\" bed", "${Fmt.num(m.bags, 1)} bags cement, ${Fmt.num(m.sand, 1)} cft sand"))
            val mc = m.bags * r.cement + m.sand * r.sandFine
            lines.add(Line("Mortar cost", Fmt.tk(mc)))
            cost += mc
        }
        lines.add(Line("Total cost", Fmt.tk(cost), strong = true))
        return CalcResult(lines, cost, "${Fmt.num(area, 0)} sqft, $boxes boxes")
    }

    // ---------- Mortar helper ----------
    data class Mix(val bags: Double, val cementCft: Double, val sand: Double)

    /** Cement and sand for a wet mortar volume (cft) at 1:ratio. */
    fun mortar(wetCft: Double, ratio: Double): Mix {
        val dry = wetCft * MORTAR_DRY
        val cement = dry / (1 + ratio)
        return Mix(cement / BAG_CFT, cement, cement * ratio)
    }

    // ---------- Brick wall ----------
    data class BrickIn(
        val length: Double, val height: Double, val thicknessIn: Int = 5, val count: Int = 1,
        val openingsArea: Double = 0.0, val ratio: Double = 4.0, val wastePct: Double = 5.0
    )

    fun brickWall(b: BrickIn, r: Rates): CalcResult {
        val faceArea = (b.length * b.height * b.count - b.openingsArea).coerceAtLeast(0.0)
        val vol = faceArea * b.thicknessIn / 12.0
        if (vol <= 0) return CalcResult.EMPTY
        val bricks = ceil(vol * BRICKS_PER_CFT * (1 + b.wastePct / 100) - 1e-9)
        val m = mortar(vol * MORTAR_WET_PER_CFT, b.ratio)
        val cost = bricks * r.brick + m.bags * r.cement + m.sand * r.sandFine
        return CalcResult(listOf(
            Line("Wall face area", "${Fmt.num(faceArea, 1)} sqft"),
            Line("Brickwork volume", "${Fmt.num(vol, 1)} cft"),
            Line("Bricks (+${Fmt.num(b.wastePct, 0)}% breakage)", "${Fmt.num(bricks, 0)} pcs"),
            Line("Cement (mortar 1:${Fmt.num(b.ratio, 1)})", "${Fmt.num(m.bags, 1)} bags"),
            Line("Local sand", "${Fmt.num(m.sand, 1)} cft"),
            Line("Bricks cost", Fmt.tk(bricks * r.brick)),
            Line("Cement cost", Fmt.tk(m.bags * r.cement)),
            Line("Sand cost", Fmt.tk(m.sand * r.sandFine)),
            Line("Total cost", Fmt.tk(cost), strong = true)
        ), cost, "${b.thicknessIn}\" wall ${Fmt.num(faceArea, 0)} sqft, ${Fmt.num(bricks, 0)} bricks")
    }

    // ---------- Concrete ----------
    enum class Element(val label: String, val rodKgPerCft: Double, val sizeInFeet: Boolean) {
        SLAB("Roof slab", 2.3, true), BEAM("Beam", 4.0, false), COLUMN("Column", 5.0, false),
        FOOTING("Footing", 2.0, true), GRADE("Floor / casting", 0.0, true)
    }

    data class MixRatio(val label: String, val c: Double, val s: Double, val a: Double)

    val mixes = listOf(
        MixRatio("1:1.5:3", 1.0, 1.5, 3.0), MixRatio("1:2:4", 1.0, 2.0, 4.0), MixRatio("1:3:6", 1.0, 3.0, 6.0)
    )

    /**
     * For slab/footing/floor: length ft x width ft x depth inches.
     * For beam/column: length (height) ft x width inches x depth inches.
     */
    data class ConcreteIn(
        val element: Element, val length: Double, val width: Double, val depthIn: Double, val count: Int = 1,
        val mix: Int = 1, val stoneChips: Boolean = true, val rodKgPerCft: Double = -1.0, val wastePct: Double = 2.0
    )

    fun concreteVolume(c: ConcreteIn): Double {
        val w = if (c.element.sizeInFeet) c.width else c.width / 12.0
        return c.length * w * (c.depthIn / 12.0) * c.count.coerceAtLeast(1)
    }

    fun concrete(c: ConcreteIn, r: Rates): CalcResult {
        val vol = concreteVolume(c)
        if (vol <= 0) return CalcResult.EMPTY
        val m = mixes[c.mix.coerceIn(0, mixes.size - 1)]
        val sum = m.c + m.s + m.a
        val dry = vol * CONCRETE_DRY * (1 + c.wastePct / 100)
        val cementCft = dry * m.c / sum
        val bags = cementCft / BAG_CFT
        val sand = dry * m.s / sum
        val agg = dry * m.a / sum
        val rodRate = if (c.rodKgPerCft >= 0) c.rodKgPerCft else c.element.rodKgPerCft
        val rodKg = vol * rodRate
        val aggRate = if (c.stoneChips) r.stone else r.brickChips
        val cost = bags * r.cement + sand * r.sandCoarse + agg * aggRate + rodKg * r.rod
        val lines = buildList {
            add(Line("Concrete volume", "${Fmt.num(vol, 1)} cft (${Fmt.num(vol / CFT_PER_M3, 2)} m³)"))
            add(Line("Cement (${m.label})", "${Fmt.num(bags, 1)} bags"))
            add(Line("Sylhet sand", "${Fmt.num(sand, 1)} cft"))
            add(Line(if (c.stoneChips) "Stone chips" else "Brick chips", "${Fmt.num(agg, 1)} cft"))
            if (rodKg > 0) add(Line("Rod (about ${Fmt.num(rodRate, 1)} kg per cft)", "${Fmt.num(rodKg, 0)} kg (${Fmt.num(rodKg / 1000, 2)} ton)"))
            add(Line("Cement cost", Fmt.tk(bags * r.cement)))
            add(Line("Sand cost", Fmt.tk(sand * r.sandCoarse)))
            add(Line("Chips cost", Fmt.tk(agg * aggRate)))
            if (rodKg > 0) add(Line("Rod cost", Fmt.tk(rodKg * r.rod)))
            add(Line("Total cost", Fmt.tk(cost), strong = true))
        }
        return CalcResult(lines, cost, "${c.element.label} ${Fmt.num(vol, 0)} cft, ${Fmt.num(bags, 0)} bags cement")
    }

    // ---------- Plaster ----------
    data class PlasterIn(val area: Double, val thicknessIn: Double = 0.5, val ratio: Double = 4.0, val wastePct: Double = 5.0)

    fun plaster(p: PlasterIn, r: Rates): CalcResult {
        if (p.area <= 0 || p.thicknessIn <= 0) return CalcResult.EMPTY
        val wet = p.area * p.thicknessIn / 12.0 * (1 + p.wastePct / 100)
        val m = mortar(wet, p.ratio)
        val cost = m.bags * r.cement + m.sand * r.sandFine
        return CalcResult(listOf(
            Line("Plaster area", "${Fmt.num(p.area, 1)} sqft"),
            Line("Mortar (wet)", "${Fmt.num(wet, 1)} cft"),
            Line("Cement (1:${Fmt.num(p.ratio, 1)})", "${Fmt.num(m.bags, 1)} bags"),
            Line("Local sand", "${Fmt.num(m.sand, 1)} cft"),
            Line("Cement cost", Fmt.tk(m.bags * r.cement)),
            Line("Sand cost", Fmt.tk(m.sand * r.sandFine)),
            Line("Total cost", Fmt.tk(cost), strong = true)
        ), cost, "Plaster ${Fmt.num(p.area, 0)} sqft, ${Fmt.num(m.bags, 1)} bags cement")
    }

    // ---------- Rod weight ----------
    val rodSizes = listOf(8, 10, 12, 16, 20, 22, 25)

    /** kg per metre of a round bar = d² / 162.2 (d in mm) */
    fun rodKgPerFt(diaMm: Int): Double = diaMm.toDouble() * diaMm / 162.2 * 0.3048

    data class RodIn(val diaMm: Int, val lengthFt: Double = 40.0, val pieces: Int = 1)

    fun rod(rd: RodIn, r: Rates): CalcResult {
        if (rd.lengthFt <= 0 || rd.pieces <= 0 || rd.diaMm <= 0) return CalcResult.EMPTY
        val perFt = rodKgPerFt(rd.diaMm)
        val perPiece = perFt * rd.lengthFt
        val kg = perPiece * rd.pieces
        val cost = kg * r.rod
        return CalcResult(listOf(
            Line("${rd.diaMm} mm rod weight", "${Fmt.num(perFt, 3)} kg per ft"),
            Line("One ${Fmt.num(rd.lengthFt, 1)} ft piece", "${Fmt.num(perPiece, 2)} kg"),
            Line("Pieces in 1 ton", Fmt.num(1000 / perPiece, 0)),
            Line("${rd.pieces} pieces", "${Fmt.num(kg, 1)} kg (${Fmt.num(kg / 1000, 3)} ton)"),
            Line("Total cost", Fmt.tk(cost), strong = true)
        ), cost, "${rd.pieces} x ${rd.diaMm} mm rod, ${Fmt.num(kg, 0)} kg")
    }
}
