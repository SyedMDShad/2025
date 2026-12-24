package bd.shad.islam

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ToolsHome() {
    val app = LocalApp.current
    val s = app.settings
    val today = placeNow(s).toLocalDate()
    val ry = HijriCal.ramadanYear(today, s.hijriAdjust)
    val rStart = HijriCal.start(ry, 9, s.hijriAdjust)
    val rows = listOf(
        Triple("Tasbih", "Count dhikr with a tap", Icons.Filled.TouchApp) to Route.Tasbih,
        Triple("Qibla", "Compass to the Kaaba", Icons.Filled.Explore) to Route.Qibla,
        Triple("Prayer tracker", "Mark prayers, count qaza", Icons.Filled.TaskAlt) to Route.Tracker,
        Triple("Prayer alerts", "A notification at each prayer time", Icons.Filled.NotificationsActive) to Route.Alerts,
        Triple("Islamic calendar", "Eid, Shab-e-Barat, Ashura and more", Icons.Filled.Event) to Route.Calendar,
        Triple("Zakat calculator", "Gold, silver, cash and savings in taka", Icons.Filled.Calculate) to Route.Zakat,
        Triple("Prayer times by month", "Whole month with Hijri dates", Icons.Filled.CalendarMonth) to Route.Month,
        Triple("Settings", "Place, Hijri date, Quran, updates", Icons.Filled.Settings) to Route.SettingsPage,
    )
    Page {
        item { LargeTitle("Tools", "Everyday help") }
        items(rows, key = { it.first.first }) { (t, r) ->
            GlassCard(Modifier.padding(bottom = 12.dp), onClick = { app.nav.go(r) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bubble(t.third, size = 46.dp, filled = true)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tr(t.first), style = MaterialTheme.typography.titleMedium)
                        SmallNote(t.second)
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            GlassCard(Modifier.padding(bottom = 12.dp), onClick = { val (la, lo) = s.coords(); openMosques(ctx, la, lo) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bubble(Icons.Filled.Mosque, size = 46.dp, filled = true)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tr("Mosques near me"), style = MaterialTheme.typography.titleMedium)
                        SmallNote("Opens your map app")
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { TabBarSpace() }
    }
}

// ---------- Zakat ----------

const val GRAMS_PER_VORI = 11.664
const val GOLD_NISAB_G = 87.48     // 7.5 tola / vori
const val SILVER_NISAB_G = 612.36  // 52.5 tola / vori

fun amount(t: String): Double = t.replace(",", "").trim().toDoubleOrNull() ?: 0.0
fun taka(v: Double): String = "৳ " + NumberFormat.getNumberInstance(Locale("en", "IN")).apply { maximumFractionDigits = 0 }.format(v)

@Composable
fun NumberField(label: String, value: String, onChange: (String) -> Unit, suffix: String = "", note: String = "") {
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.padding(bottom = 10.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(tr(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Box(Modifier.width(130.dp), contentAlignment = Alignment.CenterEnd) {
                if (value.isEmpty()) Text("0", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
                BasicTextField(value, { v -> onChange(v.filter { it.isDigit() || it == '.' || it == ',' }.take(14)) }, singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = label })
            }
            if (suffix.isNotBlank()) { Spacer(Modifier.width(6.dp)); SmallNote(suffix) }
        }
        if (note.isNotBlank()) SmallNote(note, Modifier.padding(start = 8.dp, top = 4.dp))
    }
}

@Composable
fun ZakatScreen() {
    val app = LocalApp.current
    val s = app.settings
    val unitG = if (s.zUnit == "gram") 1.0 else GRAMS_PER_VORI
    val unitName = if (s.zUnit == "gram") "gram" else "vori"
    val gold = amount(s.zGold) * amount(s.zGoldPrice)
    val silver = amount(s.zSilver) * amount(s.zSilverPrice)
    val others = amount(s.zCash) + amount(s.zBank) + amount(s.zBusiness) + amount(s.zLent) + amount(s.zOther)
    val total = gold + silver + others - amount(s.zDebts)
    val onlyGold = amount(s.zGold) > 0 && amount(s.zSilver) == 0.0 && others == 0.0
    val useGold = s.zNisab == "gold" || (s.zNisab == "auto" && onlyGold)
    val nisab = if (useGold) GOLD_NISAB_G / unitG * amount(s.zGoldPrice) else SILVER_NISAB_G / unitG * amount(s.zSilverPrice)
    val priceMissing = (useGold && amount(s.zGoldPrice) == 0.0) || (!useGold && amount(s.zSilverPrice) == 0.0)
    val due = if (!priceMissing && total >= nisab && total > 0) total * 0.025 else 0.0

    Page {
        item { PageHeader("Zakat calculator", "Saved on this phone", app.nav::back) }
        item {
            val shape = RoundedCornerShape(28.dp)
            Column(Modifier.fillMaxWidth().clip(shape).background(AccentBrush).padding(22.dp)) {
                Text(tr("Zakat to give"), color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.titleSmall)
                Text(taka(due), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Text("Your zakatable wealth: ${taka(total.coerceAtLeast(0.0))}", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                Text(if (priceMissing) "Enter today's ${if (useGold) "gold" else "silver"} price to see the nisab."
                    else "Nisab (${if (useGold) "gold, 7.5 vori" else "silver, 52.5 vori"}): ${taka(nisab)}",
                    color = Champagne, style = MaterialTheme.typography.bodyMedium)
                if (!priceMissing && total in 0.0..nisab && total > 0) Text(tr("Below the nisab, so no zakat is due."), color = Color.White, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            SectionLabel("Gold and silver")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                GlassChip("Vori (tola)", s.zUnit != "gram", { s.zUnit = "vori" }, Modifier.weight(1f), compact = true)
                GlassChip("Gram", s.zUnit == "gram", { s.zUnit = "gram" }, Modifier.weight(1f), compact = true)
            }
            NumberField("Gold you own", s.zGold, { s.zGold = it }, unitName)
            NumberField("Gold price", s.zGoldPrice, { s.zGoldPrice = it }, "৳/$unitName", "Use the selling price of your gold today (BAJUS rate, minus making cost).")
            NumberField("Silver you own", s.zSilver, { s.zSilver = it }, unitName)
            NumberField("Silver price", s.zSilverPrice, { s.zSilverPrice = it }, "৳/$unitName", "Needed for the nisab even if you own no silver.")
        }
        item {
            SectionLabel("Money and goods")
            NumberField("Cash in hand", s.zCash, { s.zCash = it }, "৳")
            NumberField("Bank, bKash, savings", s.zBank, { s.zBank = it }, "৳")
            NumberField("Goods for sale", s.zBusiness, { s.zBusiness = it }, "৳", "Value of stock you keep for business.")
            NumberField("Money owed to you", s.zLent, { s.zLent = it }, "৳", "Loans you expect to get back.")
            NumberField("Other zakatable", s.zOther, { s.zOther = it }, "৳")
            NumberField("Debts due now", s.zDebts, { s.zDebts = it }, "৳", "Taken away from the total.")
        }
        item {
            SectionLabel("Nisab")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassChip("Auto", s.zNisab == "auto", { s.zNisab = "auto" }, Modifier.weight(1f), compact = true)
                GlassChip("Silver", s.zNisab == "silver", { s.zNisab = "silver" }, Modifier.weight(1f), compact = true)
                GlassChip("Gold", s.zNisab == "gold", { s.zNisab = "gold" }, Modifier.weight(1f), compact = true)
            }
            SmallNote("Auto follows the Hanafi view: if you own only gold, the gold nisab (7.5 vori) applies; with any mix of wealth, the silver nisab (52.5 vori) applies. Zakat is 2.5% of wealth held for one full Hijri year. Ask a trusted alim if your case is not simple.",
                Modifier.padding(start = 6.dp, top = 10.dp))
            Spacer(Modifier.height(14.dp))
            GhostButton("Clear all", {
                s.zGold = ""; s.zSilver = ""; s.zCash = ""; s.zBank = ""; s.zBusiness = ""; s.zLent = ""; s.zOther = ""; s.zDebts = ""
            }, icon = Icons.Filled.Refresh)
        }
        item { PageSpace() }
    }
}

// ---------- Ramadan ----------

@Composable
fun PlaceChips(selected: String, onSelect: (String) -> Unit) {
    val s = LocalApp.current.settings
    val ids = listOf("here", "dhaka", "domar", "gournadi").filter { it == "here" || it != s.place?.id }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ids.forEach { id ->
            val name = if (id == "here") s.placeName() else tr(Places.first { it.id == id }.name)
            GlassChip(name, id == selected, { onSelect(id) })
        }
    }
}

fun timesFor(date: LocalDate, placeId: String, s: Settings): DayTimes {
    val p = Places.firstOrNull { it.id == placeId }
    return if (p != null) PrayerCalc.times(date, p.lat, p.lon, 6.0, if (s.asrShafi) 1.0 else 2.0) else PrayerCalc.forPlace(date, s)
}

fun fmtShort(min: Int, use24: Boolean): String {
    val m = ((min % 1440) + 1440) % 1440
    val h = m / 60; val mm = m % 60
    return num(if (use24) "%02d:%02d".format(h, mm) else "%d:%02d".format(if (h % 12 == 0) 12 else h % 12, mm))
}

@Composable
fun RamadanScreen() {
    val app = LocalApp.current
    val s = app.settings
    var placeId by rememberSaveable { mutableStateOf("here") }
    val today = placeNow(s).toLocalDate()
    val year = HijriCal.ramadanYear(today, s.hijriAdjust)
    val start = HijriCal.start(year, 9, s.hijriAdjust)
    val len = HijriCal.monthLength(year, 9)
    val days = remember(placeId, year, s.hijriAdjust, s.myLat, s.myLon, s.autoLoc, s.placeId) { (0 until len).map { start.plusDays(it.toLong()) }.map { it to timesFor(it, placeId, s) } }
    val todayIdx = days.indexOfFirst { it.first == today }
    val state = rememberLazyListState()
    LaunchedEffect(todayIdx) { if (todayIdx > 3) state.scrollToItem(todayIdx + 2) }
    val fmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
    Page(state) {
        item { PageHeader("Ramadan $year", "Begins about ${start.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH))}", app.nav::back) }
        item {
            PlaceChips(placeId) { placeId = it }
            SmallNote("Dates follow the Hijri setting and may move by a day when the moon is sighted. Sehri ends at Fajr; keep a few minutes of margin. Times use the Karachi method.",
                Modifier.padding(start = 6.dp, bottom = 12.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                SmallNote("Day", Modifier.width(44.dp)); SmallNote("Date", Modifier.weight(1f))
                SmallNote("Sehri ends", Modifier.width(84.dp)); SmallNote("Iftar", Modifier.width(64.dp))
            }
        }
        items(days.size) { i ->
            val (d, t) = days[i]
            val on = i == todayIdx
            GroupRow(first = i == 0, last = i == days.lastIndex) {
                Text("${i + 1}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(44.dp))
                Text(if (on) "Today" else d.format(fmt), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Normal),
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Text(fmtShort(t.fajr, s.use24h) + if (s.use24h) "" else " am", style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(84.dp))
                Text(fmtShort(t.maghrib, s.use24h) + if (s.use24h) "" else " pm", style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(64.dp))
            }
        }
        item { PageSpace() }
    }
}

// ---------- Month of prayer times ----------

@Composable
fun MonthScreen() {
    val app = LocalApp.current
    val s = app.settings
    val today = placeNow(s).toLocalDate()
    var ym by rememberSaveable(stateSaver = androidx.compose.runtime.saveable.Saver<YearMonth, String>({ it.toString() }, { YearMonth.parse(it) })) {
        mutableStateOf(YearMonth.from(today))
    }
    var placeId by rememberSaveable { mutableStateOf("here") }
    val rows = remember(ym, placeId, s.hijriAdjust, s.myLat, s.myLon, s.autoLoc, s.placeId) { (1..ym.lengthOfMonth()).map { ym.atDay(it) }.map { it to timesFor(it, placeId, s) } }
    val h1 = HijriCal.of(ym.atDay(1), s.hijriAdjust); val h2 = HijriCal.of(ym.atEndOfMonth(), s.hijriAdjust)
    val hText = if (h1.month == h2.month) "${HijriMonths[h1.month - 1]} ${h1.year}" else "${HijriMonths[h1.month - 1]} – ${HijriMonths[h2.month - 1]} ${h2.year}"
    Page {
        item { PageHeader("Prayer times", hText, app.nav::back) }
        item {
            PlaceChips(placeId) { placeId = it }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
                GlassCircleButton(Icons.AutoMirrored.Filled.ArrowBack, "Previous month", { ym = ym.minusMonths(1) }, size = 40.dp)
                Text(ym.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)), style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                GlassCircleButton(Icons.AutoMirrored.Filled.ArrowForward, "Next month", { ym = ym.plusMonths(1) }, size = 40.dp)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)) {
                listOf("Date", "Fajr", "Dhuhr", "Asr", "Magh.", "Isha").forEachIndexed { i, h ->
                    SmallNote(h, if (i == 0) Modifier.weight(1.3f) else Modifier.weight(1f))
                }
            }
        }
        items(rows.size) { i ->
            val (d, t) = rows[i]
            val on = d == today
            val hj = HijriCal.of(d, s.hijriAdjust)
            Row(
                Modifier.fillMaxWidth().clip(groupShape(i == 0, i == rows.lastIndex)).background(
                    if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Glass.fill()).padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1.3f)) {
                    Text(d.format(DateTimeFormatter.ofPattern("d EEE", Locale.ENGLISH)), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                    Text("${hj.day} ${HijriMonths[hj.month - 1].take(6)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                listOf(0, 2, 3, 4, 5).forEach { k ->
                    Text(fmtShort(t.minutes[k], s.use24h), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
            }
        }
        item { SmallNote("Hanafi Asr · Karachi method (Fajr and Isha at 18°).", Modifier.padding(start = 6.dp, top = 10.dp)); PageSpace() }
    }
}
