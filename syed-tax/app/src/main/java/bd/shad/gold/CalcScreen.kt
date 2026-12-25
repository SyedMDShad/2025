package bd.shad.gold

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToLong

@Composable
fun CalcScreen() {
    var metalIdx by remember { mutableIntStateOf(0) }
    var grade by remember { mutableStateOf(Grade.K22) }
    val metal = if (metalIdx == 0) Metal.GOLD else Metal.SILVER
    var gramMode by remember { mutableStateOf(false) }
    var vori by remember { mutableStateOf("1") }
    var ana by remember { mutableStateOf("") }
    var rati by remember { mutableStateOf("") }
    var point by remember { mutableStateOf("") }
    var grams by remember { mutableStateOf("") }
    val today = (Repo.active?.price(metal, grade) ?: if (metal == Metal.SILVER) Repo.spot?.localVori(metal, grade) else null)
    var rate by remember(metal, grade) { mutableStateOf(today?.roundToLong()?.toString() ?: "") }
    var typed by remember(metal, grade) { mutableStateOf(false) }
    // A new rate that arrives while this page is open goes in, but never over what the person typed.
    LaunchedEffect(today) { if (!typed && today != null) rate = today.roundToLong().toString() }
    val src = Repo.active
    val real = src?.isLocal == true && src.price(metal, grade) != null
    val srcText = when { !real -> "estimate, not a BAJUS rate"; src!!.fresh() -> "BAJUS, ${Day.time(src.fetchedAt)}"; else -> "old BAJUS rate, ${Day.time(src.fetchedAt)}" }
    var making by remember { mutableStateOf(Fmt.num(Prefs.making)) }
    var vat by remember { mutableStateOf(Fmt.num(Prefs.vat)) }

    val weightVori = if (gramMode) Units.gramToVori(Fmt.parse(grams) ?: 0.0)
    else Units.toVori(Fmt.parse(vori) ?: 0.0, Fmt.parse(ana) ?: 0.0, Fmt.parse(rati) ?: 0.0, Fmt.parse(point) ?: 0.0)
    val r = Fmt.parse(rate) ?: 0.0
    val mk = Fmt.parse(making) ?: 0.0
    val vt = Fmt.parse(vat) ?: 0.0
    val bill = Bill(weightVori, r, mk, vt)
    val metalValue = bill.metal; val makingTk = bill.making; val vatTk = bill.vat; val total = bill.total

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle("Calculator", "Jewellery price")
        Segmented(listOf("Gold", "Silver"), metalIdx, { metalIdx = it })
        Spacer(Modifier.height(12.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Grade.entries.forEach { g -> GlassChip(g.label, g == grade, { grade = g }) }
        }

        SectionLabel("Weight")
        GlassCard {
            Segmented(listOf("Vori · Ana · Rati", "Gram"), if (gramMode) 1 else 0, { i ->
                // Carry the same weight over when switching.
                if (i == 1 && !gramMode) grams = if (weightVori > 0) Fmt.num(Units.voriToGram(weightVori), 3) else ""
                if (i == 0 && gramMode) {
                    val s = Units.split(weightVori)
                    vori = if (s[0] > 0) Fmt.num(s[0], 0) else ""; ana = if (s[1] > 0) Fmt.num(s[1], 0) else ""
                    rati = if (s[2] > 0) Fmt.num(s[2], 0) else ""; point = if (s[3] > 0) Fmt.num(s[3], 1) else ""
                }
                gramMode = i == 1
            })
            Spacer(Modifier.height(14.dp))
            if (gramMode) {
                GlassField(grams, { grams = it }, "Weight", placeholder = "0", number = true, suffix = "gram")
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassField(vori, { vori = it }, "Vori", Modifier.weight(1f), "0", number = true)
                    GlassField(ana, { ana = it }, "Ana", Modifier.weight(1f), "0", number = true)
                    GlassField(rati, { rati = it }, "Rati", Modifier.weight(1f), "0", number = true)
                    GlassField(point, { point = it }, "Point", Modifier.weight(1f), "0", number = true)
                }
            }
            Spacer(Modifier.height(10.dp))
            SmallNote("= ${Fmt.num(Units.voriToGram(weightVori), 3)} gram  ·  ${Units.describe(weightVori)}")
            SmallNote("1 vori = 16 ana = 11.664 gram. 1 ana = 6 rati. 1 rati = 10 point.")
        }

        SectionLabel("Price and charges")
        GlassCard {
            GlassField(rate, { rate = it; typed = true }, "Rate per vori", placeholder = "Rate", number = true, suffix = "Tk")
            Row(Modifier.padding(top = 6.dp, start = 4.dp)) {
                SmallNote(if (today != null) "${Fmt.tk(today)} ($srcText)" else "No price yet",
                    Modifier.weight(1f))
                if (today != null && Fmt.parse(rate)?.roundToLong() != today.roundToLong())
                    Text("Use this rate", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { typed = false; rate = today.roundToLong().toString() })
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassField(making, { making = it; Fmt.parse(it)?.let { v -> Prefs.making = v } }, "Making charge", Modifier.weight(1f), "0", number = true, suffix = "%")
                GlassField(vat, { vat = it; Fmt.parse(it)?.let { v -> Prefs.vat = v } }, "VAT", Modifier.weight(1f), "0", number = true, suffix = "%")
            }
            Spacer(Modifier.height(6.dp))
            SmallNote("Making charge is worked out on the metal price, VAT on metal plus making. Shops differ, so change these to match your bill.")
        }

        Spacer(Modifier.height(16.dp))
        val shape = RoundedCornerShape(26.dp)
        Column(Modifier.fillMaxWidth().clip(shape).background(HeroBrush).border(1.dp, Gilt.copy(alpha = 0.35f), shape).padding(20.dp)) {
            Text("TOTAL PRICE", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp), color = Gilt)
            Spacer(Modifier.height(8.dp))
            Text(Fmt.tk(total), style = TextStyle(brush = AccentBrushH, fontSize = 36.sp, fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(12.dp))
            DarkLine("Metal (${Fmt.num(Units.voriToGram(weightVori), 2)} g)", Fmt.tk(metalValue))
            DarkLine("Making charge ${Fmt.num(mk)}%", Fmt.tk(makingTk))
            DarkLine("VAT ${Fmt.num(vt)}%", Fmt.tk(vatTk))
            if (weightVori > 0) DarkLine("Per gram, all in", Fmt.tk(bill.perGram))
        }
        TabBarSpace()
    }
}

@Composable
private fun DarkLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.65f), modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
    }
}
