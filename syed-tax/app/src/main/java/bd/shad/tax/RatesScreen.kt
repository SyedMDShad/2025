package bd.shad.tax

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun RatesScreen(ay: String, onYear: (String) -> Unit, onEdit: (String) -> Unit, onAdd: () -> Unit, onUse: (String) -> Unit) {
    val years = Repo.tables()
    val t = years.firstOrNull { it.ay == ay } ?: Repo.table(BuiltIn.DEFAULT_AY)
    var confirmReset by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle("Tax Rates", "Individuals · Bangladesh") {
            GlassCircleButton(Icons.Filled.Edit, "Edit rates", { onEdit(t.ay) })
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            years.forEach { y -> GlassChip("AY " + y.ay, y.ay == t.ay, { onYear(y.ay) }) }
            GlassChip("+ New year", false, onAdd)
        }
        SmallNote("Assessment year ${t.ay}: income earned ${t.incomeYear}." +
            when { t.custom -> " Added by you."; t.edited -> " Edited by you."; else -> "" },
            Modifier.padding(top = 10.dp, start = 4.dp))
        if (t.note.isNotBlank()) SmallNote(t.note, Modifier.padding(top = 4.dp, start = 4.dp))

        SectionLabel("Tax-free limit")
        GlassCard(padding = 16.dp) {
            KV("General taxpayer", Fmt.tk(t.general))
            KV("Women, and people aged 65 or over", Fmt.tk(t.womenSenior))
            KV("Persons with disability", Fmt.tk(t.disabled))
            KV("Third gender", Fmt.tk(t.thirdGender))
            KV("War-wounded freedom fighters, July fighters", Fmt.tk(t.fighter))
            KV("Parent of a child with a disability", "+ " + Fmt.tk(t.parentExtra) + " each", last = true)
        }

        SectionLabel("Tax slabs")
        GlassCard(padding = 16.dp) {
            KV("Up to the tax-free limit", "0%")
            t.slabs.forEachIndexed { i, s ->
                KV(if (s.width == null) "Rest of the income" else "Next " + Fmt.tk(s.width), Fmt.pct(s.rate), last = i == t.slabs.lastIndex)
            }
        }

        SectionLabel("Minimum tax")
        GlassCard(padding = 16.dp) {
            if (t.minTaxByArea) {
                KV("Dhaka and Chattogram city corporation", Fmt.tk(t.minDhakaCtg))
                KV("Other city corporations", Fmt.tk(t.minOtherCity))
                KV("Anywhere else", Fmt.tk(t.minElsewhere), last = t.minNew <= 0)
            } else KV("Anyone above the tax-free limit", Fmt.tk(t.minDhakaCtg), last = t.minNew <= 0)
            if (t.minNew > 0) KV("First-time return", Fmt.tk(t.minNew), last = true)
        }

        SectionLabel("Investment rebate")
        GlassCard(padding = 16.dp) {
            KV("Share of taxable income", Fmt.pct(t.rebateIncomePct))
            KV("Share of allowed investment", Fmt.pct(t.rebateInvestPct))
            KV("Highest rebate", Fmt.tk(t.rebateCap), last = true)
            SmallNote("The rebate is the lowest of the three. DPS counts up to ${Fmt.tk(DPS_CAP)} a year.", Modifier.padding(top = 8.dp))
        }

        SectionLabel("Salary")
        GlassCard(padding = 16.dp) {
            KV("Tax-free part of salary", "One third, up to " + Fmt.tk(t.salaryExemptCap), last = true)
        }

        SectionLabel("Wealth surcharge")
        GlassCard(padding = 16.dp) {
            t.surcharge.forEach { s -> KV("Net wealth above " + Fmt.tk(s.over) + " (" + Fmt.words(s.over) + ")", Fmt.pct(s.rate)) }
            KV("More than one car, or a house over 8,000 sq ft", Fmt.pct(t.carHouseRate), last = true)
            SmallNote("Charged on the income tax, not on wealth. Car owners may also owe a separate environmental surcharge when renewing a car's papers; this app does not count it.",
                Modifier.padding(top = 8.dp))
        }

        SectionLabel("When the return is filed")
        GlassCard(padding = 16.dp) {
            if (t.filingRule) {
                KV("July to September", "5% off, up to Tk 25,000")
                KV("October to December", "No change")
                KV("January to March", "2% extra, at least Tk 3,000")
                KV("April to June", "5% extra, at least Tk 5,000", last = true)
            } else KV("Filing-time rebate or extra", "Not used this year", last = true)
        }

        SectionLabel("Source")
        GlassCard(padding = 16.dp) {
            SmallNote(t.source)
            SmallNote("Check the NBR website or a tax adviser before you file. If a budget changes the rates, press Edit and type the new ones.",
                Modifier.padding(top = 8.dp))
        }

        Spacer(Modifier.height(18.dp))
        PrimaryButton("Use AY ${t.ay} in the calculator", { onUse(t.ay) }, icon = Icons.Filled.Calculate)
        Spacer(Modifier.height(10.dp))
        GhostButton("Edit these rates", { onEdit(t.ay) }, icon = Icons.Filled.Edit)
        if (t.edited) {
            Spacer(Modifier.height(10.dp))
            GhostButton("Go back to the built-in rates", { confirmReset = true }, icon = Icons.Filled.Restore)
        }
        if (t.custom) {
            Spacer(Modifier.height(10.dp))
            GhostButton("Delete this year", { confirmDelete = true }, icon = Icons.Filled.DeleteOutline, color = PayColor)
        }
        TabBarSpace()
    }

    if (confirmReset) GlassDialog(onDismiss = { confirmReset = false }) {
        Text("Use the built-in rates?", style = MaterialTheme.typography.titleLarge)
        SmallNote("Your changes to AY ${t.ay} will be replaced with the rates that came with the app. Saved calculations stay.", Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Use built-in rates", { Repo.resetTable(t.ay); confirmReset = false }, icon = Icons.Filled.Restore)
        Spacer(Modifier.height(8.dp))
        GhostButton("Cancel", { confirmReset = false })
    }
    if (confirmDelete) GlassDialog(onDismiss = { confirmDelete = false }) {
        Text("Delete AY ${t.ay}?", style = MaterialTheme.typography.titleLarge)
        SmallNote("The rates you added for this year will be removed. Saved calculations for it will use AY ${BuiltIn.DEFAULT_AY} rates.", Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Delete", { Repo.deleteYear(t.ay); onYear(BuiltIn.DEFAULT_AY); confirmDelete = false }, icon = Icons.Filled.Delete)
        Spacer(Modifier.height(8.dp))
        GhostButton("Cancel", { confirmDelete = false })
    }
}

@Composable
fun KV(k: String, v: String, last: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(k, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f).padding(end = 10.dp))
        Text(v, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End)
    }
    if (!last) SoftDivider()
}

// ---------------- Editing ----------------

private class SlabEdit(width: String, rate: String) { var width by mutableStateOf(width); var rate by mutableStateOf(rate) }
private class SurEdit(over: String, rate: String) { var over by mutableStateOf(over); var rate by mutableStateOf(rate) }

private fun num(n: Long) = n.toString()
private fun rate(r: Double): String = Fmt.pct(r).removeSuffix("%")

/** Edit the rates of one year, or (ay = null) add a new year starting from the newest one. */
@Composable
fun EditRatesScreen(ay: String?, onDone: (String?) -> Unit) {
    val base = remember(ay) { if (ay != null) Repo.table(ay) else Repo.tables().last() }
    val isNew = ay == null
    var year by remember { mutableStateOf(if (isNew) nextAy(base.ay) else base.ay) }
    var incomeYear by remember { mutableStateOf(if (isNew) nextIncomeYear(base.incomeYear) else base.incomeYear) }
    var general by remember { mutableStateOf(num(base.general)) }
    var women by remember { mutableStateOf(num(base.womenSenior)) }
    var disabled by remember { mutableStateOf(num(base.disabled)) }
    var third by remember { mutableStateOf(num(base.thirdGender)) }
    var fighter by remember { mutableStateOf(num(base.fighter)) }
    var parent by remember { mutableStateOf(num(base.parentExtra)) }
    val slabs = remember { mutableStateListOf<SlabEdit>().apply { base.slabs.filter { it.width != null }.forEach { add(SlabEdit(num(it.width!!), rate(it.rate))) } } }
    var restRate by remember { mutableStateOf(rate(base.slabs.lastOrNull { it.width == null }?.rate ?: 0.30)) }
    var minA by remember { mutableStateOf(num(base.minDhakaCtg)) }
    var minB by remember { mutableStateOf(num(base.minOtherCity)) }
    var minC by remember { mutableStateOf(num(base.minElsewhere)) }
    var minNew by remember { mutableStateOf(num(base.minNew)) }
    var rIncome by remember { mutableStateOf(rate(base.rebateIncomePct)) }
    var rInvest by remember { mutableStateOf(rate(base.rebateInvestPct)) }
    var rCap by remember { mutableStateOf(num(base.rebateCap)) }
    var salCap by remember { mutableStateOf(num(base.salaryExemptCap)) }
    val surs = remember { mutableStateListOf<SurEdit>().apply { base.surcharge.forEach { add(SurEdit(num(it.over), rate(it.rate))) } } }
    var carRate by remember { mutableStateOf(rate(base.carHouseRate)) }
    var filingRule by remember { mutableStateOf(base.filingRule) }
    var note by remember { mutableStateOf(if (isNew) "" else base.note) }
    var error by remember { mutableStateOf("") }

    fun save() {
        error = ""
        val y = year.trim()
        if (!Regex("""\d{4}-\d{2}""").matches(y)) { error = "Write the assessment year like 2029-30."; return }
        if (isNew && Repo.tables().any { it.ay == y }) { error = "AY $y is already in the list. Edit it instead."; return }
        fun r(s: String, what: String): Double? {
            val v = Fmt.parseRate(s)
            if (v == null || v < 0 || v > 1) { error = "Check the percent for $what (0 to 100)."; return null }
            return v
        }
        val slabList = ArrayList<Slab>()
        for ((i, s) in slabs.withIndex()) {
            val w = Fmt.parse(s.width)
            if (w <= 0) { error = "Slab ${i + 1} needs an amount."; return }
            slabList.add(Slab(w, r(s.rate, "slab ${i + 1}") ?: return))
        }
        slabList.add(Slab(null, r(restRate, "the rest of the income") ?: return))
        val surList = ArrayList<SurchargeSlab>()
        for ((i, s) in surs.withIndex()) {
            val o = Fmt.parse(s.over)
            if (o <= 0) { error = "Surcharge row ${i + 1} needs a wealth amount."; return }
            surList.add(SurchargeSlab(o, r(s.rate, "surcharge row ${i + 1}") ?: return))
        }
        val t = RateTable(
            ay = y, incomeYear = incomeYear.trim().ifBlank { base.incomeYear },
            general = Fmt.parse(general), womenSenior = Fmt.parse(women), disabled = Fmt.parse(disabled),
            thirdGender = Fmt.parse(third), fighter = Fmt.parse(fighter), parentExtra = Fmt.parse(parent),
            slabs = slabList,
            minDhakaCtg = Fmt.parse(minA), minOtherCity = Fmt.parse(minB), minElsewhere = Fmt.parse(minC), minNew = Fmt.parse(minNew),
            rebateIncomePct = r(rIncome, "rebate on income") ?: return, rebateInvestPct = r(rInvest, "rebate on investment") ?: return,
            rebateCap = Fmt.parse(rCap),
            salaryExemptFraction = base.salaryExemptFraction, salaryExemptCap = Fmt.parse(salCap),
            surcharge = surList.sortedBy { it.over }, carHouseRate = r(carRate, "car or house surcharge") ?: return,
            filingRule = filingRule,
            source = if (isNew) "Typed in by you on " + Fmt.day(System.currentTimeMillis()) + "." else base.source,
            note = note.trim()
        )
        if (t.general <= 0) { error = "The general tax-free limit cannot be zero."; return }
        Repo.saveTable(t)
        onDone(y)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        PageHeader(if (isNew) "Add a tax year" else "Edit AY ${base.ay}",
            if (isNew) "Starts from AY ${base.ay}. Change what the new budget changed." else "Saved on this phone and kept through updates",
            onBack = { onDone(null) })

        SectionLabel("Year")
        GlassCard {
            if (isNew) {
                GlassField(year, { year = it.take(7) }, "Assessment year", placeholder = "2029-30")
                Spacer(Modifier.height(12.dp))
            }
            GlassField(incomeYear, { incomeYear = it.take(40) }, "Income earned", placeholder = "July 2028 to June 2029")
        }

        SectionLabel("Tax-free limit")
        GlassCard {
            MoneyBox(general, { general = it }, "General taxpayer")
            MoneyBox(women, { women = it }, "Women, and aged 65 or over")
            MoneyBox(disabled, { disabled = it }, "Persons with disability")
            MoneyBox(third, { third = it }, "Third gender")
            MoneyBox(fighter, { fighter = it }, "War-wounded freedom fighters, July fighters")
            MoneyBox(parent, { parent = it }, "Extra for each child with a disability", last = true)
        }

        SectionLabel("Tax slabs (after the tax-free limit)")
        GlassCard {
            slabs.forEachIndexed { i, s ->
                Row(verticalAlignment = Alignment.Bottom) {
                    GlassField(s.width, { s.width = it.filter { c -> c.isDigit() }.take(12) }, if (i == 0) "Next amount" else "Then next",
                        Modifier.weight(1.4f), "0", number = true, suffix = "Tk")
                    Spacer(Modifier.width(8.dp))
                    GlassField(s.rate, { s.rate = it.take(6) }, "Rate", Modifier.weight(0.8f), "0", number = true, suffix = "%")
                    Spacer(Modifier.width(6.dp))
                    GlassCircleButton(Icons.Filled.Close, "Remove slab ${i + 1}", { slabs.removeAt(i) }, size = 40.dp)
                }
                Spacer(Modifier.height(10.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Rest of the income", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1.4f).padding(start = 4.dp))
                GlassField(restRate, { restRate = it.take(6) }, "", Modifier.weight(0.8f), "0", number = true, suffix = "%")
                Spacer(Modifier.width(46.dp))
            }
            Spacer(Modifier.height(12.dp))
            GhostButton("Add a slab", { slabs.add(SlabEdit("", "")) }, icon = Icons.Filled.Add)
        }

        SectionLabel("Minimum tax")
        GlassCard {
            MoneyBox(minA, { minA = it }, "Dhaka and Chattogram city corporation")
            MoneyBox(minB, { minB = it }, "Other city corporations")
            MoneyBox(minC, { minC = it }, "Anywhere else")
            MoneyBox(minNew, { minNew = it }, "First-time return (0 = no lower minimum)", last = true)
            SmallNote("Type the same amount three times if the minimum is the same everywhere.", Modifier.padding(top = 8.dp))
        }

        SectionLabel("Investment rebate")
        GlassCard {
            Row {
                GlassField(rIncome, { rIncome = it.take(6) }, "Of taxable income", Modifier.weight(1f), "3", number = true, suffix = "%")
                Spacer(Modifier.width(10.dp))
                GlassField(rInvest, { rInvest = it.take(6) }, "Of investment", Modifier.weight(1f), "10", number = true, suffix = "%")
            }
            Spacer(Modifier.height(12.dp))
            MoneyBox(rCap, { rCap = it }, "Highest rebate", last = true)
        }

        SectionLabel("Salary")
        GlassCard { MoneyBox(salCap, { salCap = it }, "Tax-free part: one third, up to", last = true) }

        SectionLabel("Wealth surcharge")
        GlassCard {
            surs.forEachIndexed { i, s ->
                Row(verticalAlignment = Alignment.Bottom) {
                    GlassField(s.over, { s.over = it.filter { c -> c.isDigit() }.take(13) }, "Net wealth above", Modifier.weight(1.4f), "0", number = true,
                        suffix = Fmt.parse(s.over).let { v -> if (v >= 100_000) Fmt.words(v) else "Tk" })
                    Spacer(Modifier.width(8.dp))
                    GlassField(s.rate, { s.rate = it.take(6) }, "Rate", Modifier.weight(0.8f), "0", number = true, suffix = "%")
                    Spacer(Modifier.width(6.dp))
                    GlassCircleButton(Icons.Filled.Close, "Remove surcharge row ${i + 1}", { surs.removeAt(i) }, size = 40.dp)
                }
                Spacer(Modifier.height(10.dp))
            }
            GhostButton("Add a row", { surs.add(SurEdit("", "")) }, icon = Icons.Filled.Add)
            Spacer(Modifier.height(12.dp))
            GlassField(carRate, { carRate = it.take(6) }, "More than one car, or house over 8,000 sq ft", placeholder = "10", number = true, suffix = "%")
        }

        SectionLabel("Filing time")
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Year-round filing rule", style = MaterialTheme.typography.bodyLarge)
                    SmallNote("5% off for July to September, extra for January to June")
                }
                LimeSwitch(filingRule) { filingRule = it }
            }
        }

        SectionLabel("Note")
        GlassCard { GlassField(note, { note = it.take(300) }, "", placeholder = "e.g. From the 2028 budget speech", singleLine = false) }

        if (error.isNotBlank()) SmallNote(error, Modifier.padding(top = 14.dp, start = 6.dp), color = PayColor)
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Save rates", { save() }, icon = Icons.Filled.Check)
        Spacer(Modifier.height(10.dp))
        GhostButton("Cancel", { onDone(null) })
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun MoneyBox(value: String, onChange: (String) -> Unit, label: String, last: Boolean = false) {
    val v = Fmt.parse(value)
    GlassField(value, { onChange(it.filter { c -> c.isDigit() }.take(13)) }, label, placeholder = "0", number = true,
        suffix = if (v >= 100_000) Fmt.words(v) else "Tk")
    if (!last) Spacer(Modifier.height(12.dp))
}

private fun nextAy(ay: String): String {
    val y = ay.take(4).toIntOrNull() ?: return ""
    return "${y + 1}-" + ((y + 2) % 100).toString().padStart(2, '0')
}

private fun nextIncomeYear(s: String): String = Regex("""\d{4}""").replace(s) { m -> (m.value.toInt() + 1).toString() }
