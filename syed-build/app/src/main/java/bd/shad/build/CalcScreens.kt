package bd.shad.build

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Calculator inputs, kept while the app is open so switching tabs does not clear them. */
object Form {
    val m = mutableStateMapOf<String, String>()
    fun get(k: String, def: String): String = m[k] ?: def
    fun set(k: String, v: String) { m[k] = v }
    fun d(k: String, def: String): Double = Feet.parse(get(k, def)) ?: 0.0
    fun i(k: String, def: String): Int = (Feet.parse(get(k, def)) ?: 0.0).toInt()
    fun b(k: String, def: Boolean): Boolean = get(k, if (def) "1" else "0") == "1"
    fun setB(k: String, v: Boolean) { m[k] = if (v) "1" else "0" }
}

@Composable
fun FField(key: String, def: String, label: String, modifier: Modifier = Modifier, suffix: String = "", placeholder: String = "") {
    GlassField(Form.get(key, def), { Form.set(key, it) }, label, modifier, placeholder = placeholder, number = true, suffix = suffix)
}

@Composable
fun FSwitch(key: String, def: Boolean, title: String, sub: String = "") {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (sub.isNotBlank()) SmallNote(sub)
        }
        BuildSwitch(Form.b(key, def)) { Form.setB(key, it) }
    }
}

@Composable
fun Gap(h: Int = 12) = Spacer(Modifier.height(h.dp))

@Composable
fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
}

@Composable
fun CalcScreen() {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 18.dp)) {
        LargeTitle("Calculate", Repo.current.name)
        Segmented(listOf("Paint", "Tiles", "Material", "Rod"), Nav.calc, { Nav.calc = it })
        Gap(14)
        when (Nav.calc) {
            0 -> PaintCalc()
            1 -> TilesCalc()
            2 -> MaterialCalc()
            else -> RodCalc()
        }
        SavedEstimates()
        TabBarSpace()
    }
}

@Composable
fun ResultCard(kind: String, r: CalcResult, defaultTitle: String) {
    var saving by remember { mutableStateOf(false) }
    var saved by remember(r) { mutableStateOf(false) }
    SectionLabel("Result")
    if (!r.ok) {
        GlassCard { SmallNote("Fill in the sizes above to see the result.") }
        return
    }
    GlassCard(strong = true, modifier = Modifier.animateContentSize()) {
        r.lines.forEachIndexed { i, l ->
            if (l.strong && i > 0) { Gap(4); SoftDivider(); Gap(4) }
            ResultRow(l.label, l.value, l.strong)
        }
        Gap(12)
        if (saved) SmallNote("Saved to ${Repo.current.name}.", color = Good)
        else PrimaryButton("Save to project", { saving = true }, icon = Icons.Filled.BookmarkAdd)
    }
    SmallNote("Prices come from Settings > Material rates. Check local prices before buying.", Modifier.padding(top = 8.dp, start = 6.dp))
    if (saving) {
        var title by remember { mutableStateOf(defaultTitle) }
        GlassDialog({ saving = false }) {
            Text("Save estimate", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Gap()
            GlassField(title, { title = it }, "Name", placeholder = "e.g. Bedroom 1")
            Gap(16)
            PrimaryButton("Save", {
                Repo.addEstimate(Estimate(projectId = Repo.currentId, kind = kind, title = title.trim().ifBlank { kind },
                    summary = r.summary, lines = r.lines, cost = r.cost))
                saving = false; saved = true
            }, icon = Icons.Filled.Check)
        }
    }
}

// ---------------- Paint ----------------
@Composable
fun PaintCalc() {
    val rates = Repo.rates
    val mode = Form.i("p.mode", "0")
    GlassCard {
        Segmented(listOf("Room", "Area I know"), mode, { Form.set("p.mode", it.toString()) })
        Gap()
        if (mode == 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField("p.l", "12", "Length", Modifier.weight(1f), "ft")
                FField("p.w", "10", "Width", Modifier.weight(1f), "ft")
                FField("p.h", "10", "Height", Modifier.weight(1f), "ft")
            }
            Gap(6)
            SmallNote("Feet. 10.5 or 10'6 both mean 10 ft 6 in.")
            Gap(8)
            FSwitch("p.ceil", true, "Paint the ceiling too")
        } else {
            FField("p.area", "", "Area to paint", suffix = "sqft", placeholder = "e.g. 1200")
        }
    }
    if (mode == 0) {
        SectionLabel("Doors and windows (not painted)")
        GlassCard {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField("p.dn", "1", "Doors", Modifier.weight(0.8f))
                FField("p.dw", "3.5", "Width", Modifier.weight(1f), "ft")
                FField("p.dh", "7", "Height", Modifier.weight(1f), "ft")
            }
            Gap()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField("p.wn", "1", "Windows", Modifier.weight(0.8f))
                FField("p.ww", "5", "Width", Modifier.weight(1f), "ft")
                FField("p.wh", "4", "Height", Modifier.weight(1f), "ft")
            }
        }
    }
    SectionLabel("Paint")
    GlassCard {
        FieldLabel("Coats")
        Segmented(listOf("1 coat", "2 coats", "3 coats"), (Form.i("p.coats", "2") - 1).coerceIn(0, 2), { Form.set("p.coats", (it + 1).toString()) })
        Gap()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FField("p.cov", "110", "Covers per litre", Modifier.weight(1f), "sqft")
            FField("p.waste", "5", "Extra", Modifier.weight(1f), "%")
        }
        Gap()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FField("p.price", Fmt.num(rates.paint).replace(",", ""), "Paint price", Modifier.weight(1f), "Tk/L")
            FField("p.lab", "", "Painter labour", Modifier.weight(1f), "Tk/sqft", placeholder = "Optional")
        }
        Gap(8)
        FSwitch("p.primer", true, "Primer coat first", "Needed on new plaster")
        SmallNote("Emulsion covers about 100 to 120 sqft per litre per coat. The can usually says.")
    }
    val input = Calc.PaintIn(
        length = Form.d("p.l", "12"), width = Form.d("p.w", "10"), height = Form.d("p.h", "10"), ceiling = Form.b("p.ceil", true),
        directArea = if (mode == 1) Form.d("p.area", "") else 0.0,
        doors = Form.i("p.dn", "1"), doorW = Form.d("p.dw", "3.5"), doorH = Form.d("p.dh", "7"),
        windows = Form.i("p.wn", "1"), winW = Form.d("p.ww", "5"), winH = Form.d("p.wh", "4"),
        coats = Form.i("p.coats", "2"), coverage = Form.d("p.cov", "110"), wastePct = Form.d("p.waste", "5"),
        primer = Form.b("p.primer", true), labourPerSqft = Form.d("p.lab", "")
    )
    val r = Calc.paint(input, rates.copy(paint = Form.d("p.price", rates.paint.toString())))
    ResultCard("Paint", r, if (mode == 0) "Paint - room ${Fmt.feet(input.length)} x ${Fmt.feet(input.width)}" else "Paint")
}

// ---------------- Tiles ----------------
data class TileSize(val label: String, val w: Double, val h: Double, val box: Int)

val tileSizes = listOf(
    TileSize("24x24", 24.0, 24.0, 4), TileSize("16x16", 16.0, 16.0, 6), TileSize("12x12", 12.0, 12.0, 10),
    TileSize("12x24", 12.0, 24.0, 8), TileSize("12x18", 12.0, 18.0, 6), TileSize("8x12", 8.0, 12.0, 15),
    TileSize("24x48", 24.0, 48.0, 2), TileSize("Custom", 0.0, 0.0, 4)
)

@Composable
fun TilesCalc() {
    val rates = Repo.rates
    val mode = Form.i("t.mode", "0")
    val sizeIdx = Form.i("t.size", "0").coerceIn(0, tileSizes.size - 1)
    val size = tileSizes[sizeIdx]
    GlassCard {
        Segmented(listOf("Floor", "Walls", "Area I know"), mode, { Form.set("t.mode", it.toString()) })
        Gap()
        when (mode) {
            0 -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField("t.l", "12", "Length", Modifier.weight(1f), "ft")
                FField("t.w", "10", "Width", Modifier.weight(1f), "ft")
            }
            1 -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FField("t.l", "8", "Length", Modifier.weight(1f), "ft")
                    FField("t.w", "5", "Width", Modifier.weight(1f), "ft")
                    FField("t.h", "7", "Tile height", Modifier.weight(1f), "ft")
                }
                Gap()
                FField("t.open", "17.5", "Doors and windows to leave out", suffix = "sqft")
                SmallNote("A washroom door 2.5 x 7 ft = 17.5 sqft.", Modifier.padding(top = 6.dp))
            }
            else -> FField("t.area", "", "Area to tile", suffix = "sqft", placeholder = "e.g. 450")
        }
    }
    SectionLabel("Tile size (inches)")
    GlassCard {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tileSizes.forEachIndexed { i, s -> GlassChip(s.label, i == sizeIdx, { Form.set("t.size", i.toString()) }) }
        }
        if (size.label == "Custom") {
            Gap()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField("t.cw", "20", "Tile width", Modifier.weight(1f), "in")
                FField("t.ch", "20", "Tile length", Modifier.weight(1f), "in")
            }
        }
        Gap()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FField("t.box.${size.label}", size.box.toString(), "Pieces per box", Modifier.weight(1f), "pcs")
            FField("t.waste", "10", "Extra for cutting", Modifier.weight(1f), "%")
        }
        SmallNote("Use 10% for straight laying, 15% for diagonal.", Modifier.padding(top = 6.dp))
    }
    SectionLabel("Price")
    GlassCard {
        val pm = Form.i("t.pm", "0")
        Segmented(listOf("Per sqft", "Per box"), pm, { Form.set("t.pm", it.toString()) })
        Gap()
        if (pm == 0) FField("t.psq", Fmt.num(rates.tile).replace(",", ""), "Tiles price", suffix = "Tk/sqft")
        else FField("t.pbox", "", "Tiles price", suffix = "Tk/box", placeholder = "Price of one box")
        if (mode == 0) {
            Gap(8)
            FSwitch("t.mortar", false, "Add cement and sand for laying", "Mortar bed under floor tiles, 1:4")
            if (Form.b("t.mortar", false)) FField("t.mt", "1", "Mortar bed thickness", suffix = "in")
        }
    }
    val tw = if (size.label == "Custom") Form.d("t.cw", "20") else size.w
    val th = if (size.label == "Custom") Form.d("t.ch", "20") else size.h
    val pm = Form.i("t.pm", "0")
    val input = Calc.TileIn(
        mode = mode, length = Form.d("t.l", if (mode == 1) "8" else "12"), width = Form.d("t.w", if (mode == 1) "5" else "10"),
        height = Form.d("t.h", "7"), directArea = Form.d("t.area", ""), openingsArea = Form.d("t.open", "17.5"),
        tileW = tw, tileH = th, perBox = Form.i("t.box.${size.label}", size.box.toString()), wastePct = Form.d("t.waste", "10"),
        priceMode = pm, price = if (pm == 0) Form.d("t.psq", rates.tile.toString()) else Form.d("t.pbox", ""),
        layingMortar = mode == 0 && Form.b("t.mortar", false), mortarInch = Form.d("t.mt", "1")
    )
    val r = Calc.tiles(input, rates)
    ResultCard("Tiles", r, when (mode) { 0 -> "Floor tiles"; 1 -> "Wall tiles"; else -> "Tiles" } + " ${size.label.takeIf { it != "Custom" } ?: ""}".trimEnd())
}

// ---------------- Material ----------------
@Composable
fun MaterialCalc() {
    Segmented(listOf("Brick wall", "Concrete", "Plaster"), Nav.material, { Nav.material = it })
    Gap(14)
    when (Nav.material) {
        0 -> BrickCalc()
        1 -> ConcreteCalc()
        else -> PlasterCalc()
    }
}

@Composable
fun BrickCalc() {
    val thick = Form.i("b.t", "5")
    val ratios = listOf(4.0, 5.0, 6.0)
    val defRatio = if (thick == 10) "2" else "0"
    GlassCard {
        FieldLabel("Wall thickness")
        Segmented(listOf("5 inch (half brick)", "10 inch (one brick)"), if (thick == 10) 1 else 0, { Form.set("b.t", if (it == 1) "10" else "5") })
        Gap()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FField("b.l", "40", "Total length", Modifier.weight(1f), "ft")
            FField("b.h", "10", "Height", Modifier.weight(1f), "ft")
        }
        Gap()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FField("b.open", "0", "Doors, windows", Modifier.weight(1f), "sqft")
            FField("b.waste", "5", "Breakage", Modifier.weight(1f), "%")
        }
        Gap()
        FieldLabel("Mortar (cement : sand)")
        Segmented(listOf("1:4", "1:5", "1:6"), Form.i("b.r$thick", defRatio), { Form.set("b.r$thick", it.toString()) })
        SmallNote("Add up the length of all walls of the same thickness. Usual mix: 1:4 for 5 inch, 1:6 for 10 inch.", Modifier.padding(top = 8.dp))
    }
    val input = Calc.BrickIn(Form.d("b.l", "40"), Form.d("b.h", "10"), thick, 1, Form.d("b.open", "0"),
        ratios[Form.i("b.r$thick", defRatio).coerceIn(0, 2)], Form.d("b.waste", "5"))
    ResultCard("Brick wall", Calc.brickWall(input, Repo.rates), "$thick inch wall")
}

@Composable
fun ConcreteCalc() {
    val els = Calc.Element.entries
    val e = els[Form.i("c.el", "0").coerceIn(0, els.size - 1)]
    GlassCard {
        FieldLabel("What are you casting?")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            els.forEachIndexed { i, x -> GlassChip(x.label, x == e, { Form.set("c.el", i.toString()) }) }
        }
        Gap()
        val k = e.name
        if (e.sizeInFeet) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField("c.l.$k", if (e == Calc.Element.FOOTING) "5" else "30", "Length", Modifier.weight(1f), "ft")
                FField("c.w.$k", if (e == Calc.Element.FOOTING) "5" else "25", "Width", Modifier.weight(1f), "ft")
            }
            Gap()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField("c.d.$k", if (e == Calc.Element.SLAB) "5" else if (e == Calc.Element.FOOTING) "15" else "3", "Thickness", Modifier.weight(1f), "in")
                FField("c.n.$k", "1", "How many", Modifier.weight(1f))
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField("c.l.$k", if (e == Calc.Element.COLUMN) "10" else "15", if (e == Calc.Element.COLUMN) "Height" else "Length", Modifier.weight(1f), "ft")
                FField("c.n.$k", if (e == Calc.Element.COLUMN) "6" else "4", "How many", Modifier.weight(1f))
            }
            Gap()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FField("c.w.$k", "10", "Width", Modifier.weight(1f), "in")
                FField("c.d.$k", if (e == Calc.Element.COLUMN) "12" else "15", "Depth", Modifier.weight(1f), "in")
            }
        }
    }
    SectionLabel("Mix")
    GlassCard {
        Segmented(Calc.mixes.map { it.label }, Form.i("c.mix", "1"), { Form.set("c.mix", it.toString()) })
        SmallNote("1:1.5:3 for columns and beams, 1:2:4 for roof slab, 1:3:6 for floor base.", Modifier.padding(top = 8.dp))
        Gap()
        Segmented(listOf("Stone chips", "Brick chips"), if (Form.b("c.stone", true)) 0 else 1, { Form.setB("c.stone", it == 0) })
        Gap()
        FField("c.rod.${e.name}", Fmt.num(e.rodKgPerCft), "Rod", suffix = "kg per cft")
        SmallNote("A rough guide. Your engineer's drawing gives the real rod amount.", Modifier.padding(top = 6.dp))
    }
    val k = e.name
    val defL = if (e.sizeInFeet) (if (e == Calc.Element.FOOTING) "5" else "30") else (if (e == Calc.Element.COLUMN) "10" else "15")
    val defW = if (e.sizeInFeet) (if (e == Calc.Element.FOOTING) "5" else "25") else "10"
    val defD = when (e) { Calc.Element.SLAB -> "5"; Calc.Element.FOOTING -> "15"; Calc.Element.GRADE -> "3"; Calc.Element.COLUMN -> "12"; else -> "15" }
    val defN = when (e) { Calc.Element.COLUMN -> "6"; Calc.Element.BEAM -> "4"; else -> "1" }
    val input = Calc.ConcreteIn(e, Form.d("c.l.$k", defL), Form.d("c.w.$k", defW), Form.d("c.d.$k", defD), Form.i("c.n.$k", defN),
        Form.i("c.mix", "1"), Form.b("c.stone", true), Form.d("c.rod.$k", e.rodKgPerCft.toString()))
    ResultCard("Concrete", Calc.concrete(input, Repo.rates), e.label)
}

@Composable
fun PlasterCalc() {
    val ths = listOf(0.5, 0.75, 1.0)
    GlassCard {
        FField("pl.area", "", "Area to plaster", suffix = "sqft", placeholder = "e.g. 800")
        SmallNote("Both sides of a wall count. Wall length x height x 2.", Modifier.padding(top = 6.dp))
        Gap()
        FieldLabel("Thickness")
        Segmented(listOf("1/2 inch", "3/4 inch", "1 inch"), Form.i("pl.t", "0"), { Form.set("pl.t", it.toString()) })
        Gap()
        FieldLabel("Mortar (cement : sand)")
        Segmented(listOf("1:4 inside", "1:6 outside"), Form.i("pl.r", "0"), { Form.set("pl.r", it.toString()) })
    }
    val input = Calc.PlasterIn(Form.d("pl.area", ""), ths[Form.i("pl.t", "0").coerceIn(0, 2)], if (Form.i("pl.r", "0") == 1) 6.0 else 4.0)
    ResultCard("Plaster", Calc.plaster(input, Repo.rates), "Plaster")
}

// ---------------- Rod ----------------
@Composable
fun RodCalc() {
    val sizes = Calc.rodSizes
    val di = Form.i("r.d", "2").coerceIn(0, sizes.size - 1)
    GlassCard {
        FieldLabel("Rod size")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            sizes.forEachIndexed { i, s -> GlassChip("$s mm", i == di, { Form.set("r.d", i.toString()) }) }
        }
        Gap()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FField("r.len", "40", "Length of one", Modifier.weight(1f), "ft")
            FField("r.n", "10", "Pieces", Modifier.weight(1f), "pcs")
        }
        Gap()
        FField("r.price", Fmt.num(Repo.rates.rod).replace(",", ""), "Rod price", suffix = "Tk/kg")
        SmallNote("Rods usually come in 40 ft lengths. Weight = mm x mm / 162 per metre.", Modifier.padding(top = 6.dp))
    }
    val r = Calc.rod(Calc.RodIn(sizes[di], Form.d("r.len", "40"), Form.i("r.n", "10")), Repo.rates.copy(rod = Form.d("r.price", Repo.rates.rod.toString())))
    ResultCard("Rod", r, "${sizes[di]} mm rod")
}

// ---------------- Saved estimates ----------------
@Composable
fun SavedEstimates() {
    val list = Repo.estimates.filter { it.projectId == Repo.currentId }
    SectionLabel("Saved for ${Repo.current.name}") {
        if (list.isNotEmpty()) Text(Fmt.tk(list.sumOf { it.cost }), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
    if (list.isEmpty()) {
        EmptyState(Icons.Filled.BookmarkBorder, "No saved estimates", "Press Save to project under a result to keep it here and in the report.")
        return
    }
    var open by remember { mutableStateOf<String?>(null) }
    var del by remember { mutableStateOf<Estimate?>(null) }
    GlassCard(padding = 8.dp, modifier = Modifier.animateContentSize()) {
        list.forEachIndexed { i, e ->
            if (i > 0) SoftDivider()
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Bubble(kindIcon(e.kind), size = 36.dp, steel = true)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                        SmallNote("${e.kind} · ${Day.short(e.day)} · ${e.summary}")
                    }
                    Text(Fmt.tk(e.cost), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                    MiniIcon(if (open == e.id) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, "Show ${e.title}", { open = if (open == e.id) null else e.id })
                }
                if (open == e.id) {
                    Column(Modifier.padding(horizontal = 12.dp)) {
                        e.lines.forEach { ResultRow(it.label, it.value, it.strong) }
                        Gap(6)
                        GhostButton("Delete", { del = e }, icon = Icons.Filled.Delete, color = Bad)
                        Gap(10)
                    }
                }
            }
        }
    }
    del?.let { e -> ConfirmDialog("Delete ${e.title}?", "This saved estimate will be removed.", "Delete", onYes = { Repo.deleteEstimate(e.id); del = null }, onNo = { del = null }) }
}

fun kindIcon(kind: String) = when (kind) {
    "Paint" -> Icons.Filled.FormatPaint
    "Tiles" -> Icons.Filled.GridOn
    "Brick wall" -> Icons.Filled.ViewModule
    "Concrete" -> Icons.Filled.Foundation
    "Plaster" -> Icons.Filled.Layers
    "Rod" -> Icons.Filled.LinearScale
    else -> Icons.Filled.Calculate
}
