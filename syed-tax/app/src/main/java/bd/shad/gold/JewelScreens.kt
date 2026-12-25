package bd.shad.gold

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun JewelListScreen(onEdit: (String?) -> Unit) {
    val rates = Repo.active
    val silverRates = if (rates?.silver?.isNotEmpty() == true) rates else Repo.spot?.toRateSet()
    fun value(j: Jewel) = j.value(if (j.metal == Metal.SILVER) silverRates else rates)
    val list = Repo.jewels
    val total = list.sumOf { value(it) ?: 0.0 }
    val goldV = list.filter { it.metal == Metal.GOLD }.sumOf { it.vori }
    val silverV = list.filter { it.metal == Metal.SILVER }.sumOf { it.vori }
    val withPrice = list.filter { it.boughtPrice > 0 }
    val paid = withPrice.sumOf { it.boughtPrice }
    val nowOfPaid = withPrice.sumOf { value(it) ?: 0.0 }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle("Jewellery", "My collection") {
            GlassCircleButton(Icons.Filled.Add, "Add jewellery", { onEdit(null) })
        }
        val shape = RoundedCornerShape(28.dp)
        Column(Modifier.fillMaxWidth().clip(shape).background(HeroBrush).border(1.dp, Gilt.copy(alpha = 0.35f), shape).padding(22.dp)) {
            Text(when { rates == null || rates.fresh() -> "VALUE TODAY"; rates.isLocal -> "VALUE AT THE LAST RATE"; else -> "ESTIMATED VALUE" }, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp), color = Gilt)
            Spacer(Modifier.height(8.dp))
            Text(Fmt.tk(total), style = TextStyle(brush = AccentBrushH, fontSize = 36.sp, fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(10.dp))
            Text("${list.size} ${if (list.size == 1) "piece" else "pieces"}", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f))
            if (goldV > 0) Text("Gold: ${Units.describe(goldV)} (${Fmt.num(Units.voriToGram(goldV), 2)} g)", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
            if (silverV > 0) Text("Silver: ${Units.describe(silverV)} (${Fmt.num(Units.voriToGram(silverV), 2)} g)", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
            if (paid > 0) {
                val d = nowOfPaid - paid
                Spacer(Modifier.height(8.dp))
                Text("Bought for ${Fmt.tk(paid)}, now ${Fmt.tk(nowOfPaid)} (${Fmt.signedTk(d)})", style = MaterialTheme.typography.bodySmall,
                    color = if (d >= 0) Color(0xFF7FE0B0) else Color(0xFFFF9C8A))
            }
        }
        Spacer(Modifier.height(6.dp))
        SmallNote((when { rates == null || rates.fresh() -> ""; rates.isLocal -> "The last BAJUS rate is from ${Day.time(rates.fetchedAt)}. "; else -> "There is no BAJUS rate yet, so this uses an estimate. " }) + "Value = weight × the rate for its karat. It does not include making charge or VAT, and shops pay less when they buy back.",
            Modifier.padding(horizontal = 6.dp, vertical = 6.dp))

        if (list.isEmpty()) {
            Spacer(Modifier.height(20.dp))
            GlassCard {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Bubble(Icons.Filled.Diamond, size = 54.dp)
                    Spacer(Modifier.height(12.dp))
                    Text("No jewellery yet", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    SmallNote("Add each piece with its weight and karat to see what it is worth today.")
                    Spacer(Modifier.height(14.dp))
                    PrimaryButton("Add jewellery", { onEdit(null) }, icon = Icons.Filled.Add)
                }
            }
        } else {
            SectionLabel("Pieces")
            list.forEach { j ->
                GlassCard(Modifier.padding(bottom = 10.dp), padding = 14.dp, onClick = { onEdit(j.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Bubble(if (j.metal == Metal.SILVER) Icons.Outlined.Circle else Icons.Filled.Diamond, size = 42.dp, silver = j.metal == Metal.SILVER)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(j.name.ifBlank { j.type }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            SmallNote("${j.grade.label} ${if (j.metal == Metal.GOLD) "gold" else "silver"} · ${Units.describe(j.vori)}")
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            val v = value(j)
                            Text(Fmt.tk(v), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            if (j.boughtPrice > 0 && v != null) ChangeTag(v - j.boughtPrice, Modifier.padding(top = 3.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            PrimaryButton("Add jewellery", { onEdit(null) }, icon = Icons.Filled.Add)
        }
        TabBarSpace()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JewelEditScreen(id: String?, onDone: () -> Unit) {
    val old = remember(id) { Repo.jewels.firstOrNull { it.id == id } }
    var name by remember { mutableStateOf(old?.name ?: "") }
    var type by remember { mutableStateOf(old?.type ?: Jewel.TYPES.first()) }
    var metalIdx by remember { mutableIntStateOf(if (old?.metal == Metal.SILVER) 1 else 0) }
    var grade by remember { mutableStateOf(old?.grade ?: Grade.K22) }
    var gramMode by remember { mutableStateOf(false) }
    val s0 = remember { Units.split(old?.vori ?: 0.0) }
    fun n(v: Double, d: Int) = if (v > 0) Fmt.num(v, d) else ""
    var vori by remember { mutableStateOf(n(s0[0], 0)) }
    var ana by remember { mutableStateOf(n(s0[1], 0)) }
    var rati by remember { mutableStateOf(n(s0[2], 0)) }
    var point by remember { mutableStateOf(n(s0[3], 1)) }
    var grams by remember { mutableStateOf(n(Units.voriToGram(old?.vori ?: 0.0), 3)) }
    var price by remember { mutableStateOf(if ((old?.boughtPrice ?: 0.0) > 0) Fmt.num(old!!.boughtPrice, 0) else "") }
    var day by remember { mutableStateOf(old?.boughtDay ?: "") }
    var note by remember { mutableStateOf(old?.note ?: "") }
    var pickDate by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    val weight = if (gramMode) Units.gramToVori(Fmt.parse(grams) ?: 0.0)
    else Units.toVori(Fmt.parse(vori) ?: 0.0, Fmt.parse(ana) ?: 0.0, Fmt.parse(rati) ?: 0.0, Fmt.parse(point) ?: 0.0)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        PageHeader(if (old == null) "Add jewellery" else "Edit jewellery", onBack = onDone) {
            if (old != null) GlassCircleButton(Icons.Filled.Delete, "Delete", { askDelete = true })
        }
        GlassCard {
            GlassField(name, { name = it }, "Name", placeholder = "e.g. Wedding necklace")
            Spacer(Modifier.height(12.dp))
            Text("Type", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Jewel.TYPES.forEach { t -> GlassChip(t, t == type, { type = t }) }
            }
        }
        SectionLabel("Metal")
        GlassCard {
            Segmented(listOf("Gold", "Silver"), metalIdx, { metalIdx = it })
            Spacer(Modifier.height(12.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Grade.entries.forEach { g -> GlassChip(g.label, g == grade, { grade = g }) }
            }
        }
        SectionLabel("Weight")
        GlassCard {
            Segmented(listOf("Vori · Ana · Rati", "Gram"), if (gramMode) 1 else 0, { i ->
                if (i == 1 && !gramMode) grams = n(Units.voriToGram(weight), 3)
                if (i == 0 && gramMode) { val s = Units.split(weight); vori = n(s[0], 0); ana = n(s[1], 0); rati = n(s[2], 0); point = n(s[3], 1) }
                gramMode = i == 1
            })
            Spacer(Modifier.height(12.dp))
            if (gramMode) GlassField(grams, { grams = it }, "Weight", placeholder = "0", number = true, suffix = "gram")
            else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassField(vori, { vori = it }, "Vori", Modifier.weight(1f), "0", number = true)
                GlassField(ana, { ana = it }, "Ana", Modifier.weight(1f), "0", number = true)
                GlassField(rati, { rati = it }, "Rati", Modifier.weight(1f), "0", number = true)
                GlassField(point, { point = it }, "Point", Modifier.weight(1f), "0", number = true)
            }
            Spacer(Modifier.height(8.dp))
            SmallNote("= ${Fmt.num(Units.voriToGram(weight), 3)} gram")
        }
        SectionLabel("Purchase (optional)")
        GlassCard {
            GlassField(price, { price = it }, "Price paid", placeholder = "0", number = true, suffix = "Tk")
            Spacer(Modifier.height(12.dp))
            GhostButton(if (day.isBlank()) "Pick purchase date" else "Bought on ${Day.pretty(day)}", { pickDate = true }, icon = Icons.Filled.CalendarMonth)
            Spacer(Modifier.height(12.dp))
            GlassField(note, { note = it }, "Note", placeholder = "Shop, receipt number, who it belongs to…", singleLine = false)
        }
        if (error.isNotBlank()) SmallNote(error, Modifier.padding(top = 12.dp, start = 6.dp), color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Save", {
            if (weight <= 0) { error = "Enter the weight first."; return@PrimaryButton }
            Repo.upsertJewel(Jewel(old?.id ?: Jewel.newId(), name.trim(), type, if (metalIdx == 0) Metal.GOLD else Metal.SILVER, grade, weight,
                Fmt.parse(price) ?: 0.0, day, note.trim(), old?.created ?: System.currentTimeMillis()))
            onDone()
        })
        Spacer(Modifier.height(40.dp))
    }

    if (pickDate) {
        val st = rememberDatePickerState(initialSelectedDateMillis = Day.parse(day)?.plus(6 * 3600_000L))
        DatePickerDialog(onDismissRequest = { pickDate = false },
            confirmButton = { TextButton({ st.selectedDateMillis?.let { day = utcDay(it) }; pickDate = false }) { Text("OK") } },
            dismissButton = { TextButton({ day = ""; pickDate = false }) { Text("Clear") } }) {
            DatePicker(st)
        }
    }
    if (askDelete && old != null) {
        GlassDialog({ askDelete = false }) {
            Text("Delete ${old.name.ifBlank { old.type }}?", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            SmallNote("This piece will be removed from your list.")
            Spacer(Modifier.height(18.dp))
            PrimaryButton("Delete", { Repo.deleteJewel(old.id); askDelete = false; onDone() })
            Spacer(Modifier.height(10.dp))
            GhostButton("Keep it", { askDelete = false })
        }
    }
}

/** The date picker gives midnight UTC; turn it into yyyy-MM-dd without moving the day. */
private fun utcDay(ms: Long): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
    .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date(ms))
