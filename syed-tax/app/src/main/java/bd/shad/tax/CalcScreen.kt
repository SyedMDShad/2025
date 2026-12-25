package bd.shad.tax

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

private fun edit(f: (TaxInput) -> TaxInput) = Repo.updateDraft(f(Repo.draft))

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalcScreen(onPdf: (TaxInput) -> Unit, onRates: () -> Unit) {
    val ctx = LocalContext.current
    val d = Repo.draft
    val t = Repo.table(d.ay)
    val res = remember(d, t) { TaxCalc.calc(d, t) }
    val steps = remember(d, t, res) { TaxCalc.steps(d, t, res) }
    var askNew by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle("Income Tax", "Bangladesh · AY ${t.ay}") {
            GlassCircleButton(Icons.Filled.Add, "New calculation", { askNew = true })
        }
        AppDoors(Modifier.padding(bottom = 14.dp))
        HeroCard(res, d)

        SectionLabel("Tax year")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Repo.tables().forEach { y -> GlassChip("AY " + y.ay, y.ay == d.ay, { edit { it.copy(ay = y.ay) } }) }
        }
        Row(Modifier.padding(top = 8.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallNote("Income earned " + t.incomeYear + (if (t.edited || t.custom) ". Rates edited by you." else "."), Modifier.weight(1f))
            Text("See rates", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onRates).padding(8.dp))
        }

        SectionLabel("About you")
        GlassCard {
            GlassField(d.title, { v -> edit { it.copy(title = v.take(60)) } }, "Name for this calculation", placeholder = "e.g. My return 2026-27")
            Spacer(Modifier.height(14.dp))
            Text("Taxpayer type", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Category.entries.forEach { c -> GlassChip(c.short, d.category == c, { edit { it.copy(category = c) } }) }
            }
            SmallNote(d.category.label + ": tax-free up to " + Fmt.tk(t.threshold(d.category)), Modifier.padding(top = 8.dp, start = 4.dp))
            Spacer(Modifier.height(14.dp))
            SoftDivider()
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Children with a disability", style = MaterialTheme.typography.bodyLarge)
                    SmallNote("Each adds " + Fmt.tk(t.parentExtra) + " to the tax-free limit (one parent claims it)")
                }
                Stepper(d.disabledChildren, { n -> edit { it.copy(disabledChildren = n) } })
            }
            Spacer(Modifier.height(12.dp))
            SoftDivider()
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("First tax return", style = MaterialTheme.typography.bodyLarge)
                    SmallNote(if (t.minNew > 0) "Minimum tax is " + Fmt.tk(t.minNew) + " instead of " + Fmt.tk(t.minDhakaCtg)
                        else "No lower minimum for first-time filers in AY ${t.ay}")
                }
                LimeSwitch(d.firstTime) { v -> edit { it.copy(firstTime = v) } }
            }
            if (t.minTaxByArea) {
                Spacer(Modifier.height(14.dp))
                Text("Where you live (for minimum tax)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
                Segmented(listOf("Dhaka/Ctg", "Other city", "Elsewhere"), d.area.coerceIn(0, 2), { a -> edit { it.copy(area = a) } })
                SmallNote("Minimum tax: " + Fmt.tk(t.minTax(d.area)) + " (" + AREAS[d.area.coerceIn(0, 2)] + ")", Modifier.padding(top = 8.dp, start = 4.dp))
            }
        }

        SectionLabel("Income for the year")
        GlassCard {
            AmountField(d.salary, { v -> edit { it.copy(salary = v) } }, "Salary (gross, whole year)")
            if (d.salary > 0) SmallNote("Tax-free part: " + Fmt.tk(res.salaryExempt) + " (one third, up to " + Fmt.tk(t.salaryExemptCap) + ")",
                Modifier.padding(top = 6.dp, start = 4.dp))
            Spacer(Modifier.height(12.dp))
            AmountField(d.business, { v -> edit { it.copy(business = v) } }, "Business or freelance profit")
            Spacer(Modifier.height(12.dp))
            AmountField(d.rent, { v -> edit { it.copy(rent = v) } }, "House rent income (after allowed costs)")
            Spacer(Modifier.height(12.dp))
            AmountField(d.other, { v -> edit { it.copy(other = v) } }, "Other income (interest, etc.)")
            SmallNote("Total income: " + Fmt.tk(d.grossIncome), Modifier.padding(top = 10.dp, start = 4.dp))
        }

        SectionLabel("Investments for the rebate")
        GlassCard {
            AmountField(d.savingsCert, { v -> edit { it.copy(savingsCert = v) } }, "Savings certificates and bonds")
            Spacer(Modifier.height(12.dp))
            AmountField(d.dps, { v -> edit { it.copy(dps = v) } }, "DPS (counts up to " + Fmt.tk(DPS_CAP) + ")")
            Spacer(Modifier.height(12.dp))
            AmountField(d.insurance, { v -> edit { it.copy(insurance = v) } }, "Life insurance premium")
            Spacer(Modifier.height(12.dp))
            AmountField(d.providentFund, { v -> edit { it.copy(providentFund = v) } }, "Provident fund contribution")
            Spacer(Modifier.height(12.dp))
            AmountField(d.shares, { v -> edit { it.copy(shares = v) } }, "Listed shares and mutual funds")
            Spacer(Modifier.height(12.dp))
            AmountField(d.donation, { v -> edit { it.copy(donation = v) } }, "Zakat and approved donations")
            Spacer(Modifier.height(12.dp))
            AmountField(d.otherInvest, { v -> edit { it.copy(otherInvest = v) } }, "Other allowed investment")
            SmallNote("Counted: " + Fmt.tk(d.investTotal) + ". Rebate is the lowest of " + Fmt.pct(t.rebateIncomePct) + " of taxable income, " +
                Fmt.pct(t.rebateInvestPct) + " of investments and " + Fmt.tk(t.rebateCap) + ".", Modifier.padding(top = 10.dp, start = 4.dp))
        }

        SectionLabel("Wealth and tax already paid")
        GlassCard {
            AmountField(d.netWealth, { v -> edit { it.copy(netWealth = v) } }, "Net wealth (for surcharge)")
            SmallNote("Surcharge starts above " + Fmt.tk(t.surcharge.minOfOrNull { it.over } ?: 0L) + " net wealth", Modifier.padding(top = 6.dp, start = 4.dp))
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("More than one car, or a house over 8,000 sq ft", style = MaterialTheme.typography.bodyLarge)
                    SmallNote("Adds a " + Fmt.pct(t.carHouseRate) + " surcharge at any wealth")
                }
                LimeSwitch(d.carsOrBigHouse) { v -> edit { it.copy(carsOrBigHouse = v) } }
            }
            Spacer(Modifier.height(12.dp))
            AmountField(d.taxPaid, { v -> edit { it.copy(taxPaid = v) } }, "Tax already paid (TDS, advance tax)")
        }

        if (t.filingRule) {
            SectionLabel("When the return is filed")
            Segmented(FILING_SHORT, d.filing.coerceIn(0, 3), { f -> edit { it.copy(filing = f) } })
            SmallNote(when (d.filing) {
                0 -> "Early filing: 5% off the tax, up to Tk 25,000."
                2 -> "Late: 2% extra, at least Tk 3,000."
                3 -> "Late: 5% extra, at least Tk 5,000."
                else -> "No rebate and no extra."
            }, Modifier.padding(top = 8.dp, start = 4.dp))
        }

        SectionLabel("Step by step")
        GlassCard(padding = 16.dp) {
            steps.forEachIndexed { i, s ->
                StepRow(s)
                if (i < steps.lastIndex) SoftDivider()
            }
        }

        Spacer(Modifier.height(18.dp))
        PrimaryButton(if (Repo.editingId != null) "Save changes" else "Save calculation", {
            val s = Repo.saveDraft()
            Toast.makeText(ctx, "Saved: " + s.input.title, Toast.LENGTH_SHORT).show()
        }, icon = Icons.Filled.Save)
        Spacer(Modifier.height(10.dp))
        GhostButton("Export PDF summary", { onPdf(Repo.draft) }, icon = Icons.Filled.PictureAsPdf)
        SmallNote("An estimate from the rates in this app. Tax & Money only calculates; it does not file or send anything.",
            Modifier.padding(top = 14.dp, start = 6.dp, end = 6.dp))
        TabBarSpace()
    }

    if (askNew) GlassDialog(onDismiss = { askNew = false }) {
        Text("Start a new calculation?", style = MaterialTheme.typography.titleLarge)
        SmallNote(if (Repo.editingId != null) "The saved copy stays in Saved. Changes you have not saved are cleared."
            else "The numbers on this screen will be cleared. Save first if you want to keep them.", Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Start new", { Repo.newDraft(); askNew = false }, icon = Icons.Filled.Add)
        Spacer(Modifier.height(8.dp))
        GhostButton("Cancel", { askNew = false })
    }
}

@Composable
fun HeroCard(res: TaxResult, d: TaxInput) {
    val shape = RoundedCornerShape(26.dp)
    val pay = res.net >= 0
    Column(Modifier.fillMaxWidth().clip(shape).background(HeroBrush).border(1.dp, Lime.copy(alpha = 0.25f), shape).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (pay) "TAX TO PAY" else "REFUND DUE", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = Lime, modifier = Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(50)).background(Lime.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp)) {
                Text("AY " + d.ay, style = MaterialTheme.typography.labelMedium, color = Lime)
            }
        }
        Text(Fmt.tk(abs(res.net)), style = MaterialTheme.typography.displaySmall, color = Color.White, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            HeroStat("Taxable income", Fmt.tk(res.taxable), Modifier.weight(1f))
            HeroStat("Total tax", Fmt.tk(res.total), Modifier.weight(1f))
            HeroStat("Effective rate", Fmt.pct(Math.round(res.effectiveRate * 1000) / 1000.0), Modifier.weight(0.8f))
        }
        if (res.belowLimit && res.gross > 0) {
            Text("Within the tax-free limit of " + Fmt.tk(res.threshold), style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(top = 10.dp))
        }
    }
}

@Composable
private fun HeroStat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.62f), maxLines = 1)
        Text(value, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun StepRow(s: TaxCalc.Step) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(s.label, style = if (s.strong) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface)
            if (s.detail.isNotBlank()) SmallNote(s.detail)
        }
        Text(s.value, style = if (s.strong) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
            color = if (s.strong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End)
    }
}

/** A taka amount box. Shows the amount in lakh or crore on the right so big numbers are easy to check. */
@Composable
fun AmountField(value: Long, onChange: (Long) -> Unit, label: String, modifier: Modifier = Modifier) {
    GlassField(
        value = if (value == 0L) "" else value.toString(),
        onChange = { onChange(Fmt.parse(it)) },
        label = label, modifier = modifier, placeholder = "0", number = true,
        suffix = if (value >= 100_000) Fmt.words(value) else "Tk"
    )
}

@Composable
fun Stepper(value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepBtn(Icons.Filled.Remove, "Fewer") { if (value > 0) onChange(value - 1) }
        Text(value.toString(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(34.dp), textAlign = TextAlign.Center)
        StepBtn(Icons.Filled.Add, "More") { if (value < 10) onChange(value + 1) }
    }
}

@Composable
private fun StepBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).background(Glass.strongFill()).border(1.dp, Glass.edge(), CircleShape)
        .clickable(onClick = onClick).semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
    }
}

/** Makes the PDF, then offers to share it, open it or keep it in Downloads. */
@Composable
fun PdfDialog(input: TaxInput, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var file by remember { mutableStateOf<File?>(null) }
    var msg by remember { mutableStateOf("") }
    LaunchedEffect(input) {
        val f = withContext(Dispatchers.IO) { runCatching { Pdf.build(ctx, input) }.getOrNull() }
        if (f == null) msg = "Could not make the PDF." else file = f
    }
    GlassDialog(onDismiss = onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(Icons.Filled.PictureAsPdf, size = 42.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("PDF summary", style = MaterialTheme.typography.titleLarge)
                SmallNote(file?.name ?: if (msg.isBlank()) "Making the PDF…" else "")
            }
        }
        Spacer(Modifier.height(18.dp))
        val f = file
        if (f == null && msg.isBlank()) {
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = Olive)
        } else if (f != null) {
            PrimaryButton("Share", { Pdf.share(ctx, f) }, icon = Icons.Filled.Share)
            Spacer(Modifier.height(8.dp))
            GhostButton("Save to Downloads", {
                val where = Pdf.saveToDownloads(ctx, f)
                msg = if (where != null) "Saved in $where" else "Could not save to Downloads."
            }, icon = Icons.Filled.Download)
            Spacer(Modifier.height(8.dp))
            GhostButton("Open", { if (!Pdf.open(ctx, f)) msg = "No app on this phone can open PDFs. Use Share instead." }, icon = Icons.Filled.OpenInNew)
        }
        if (msg.isNotBlank()) SmallNote(msg, Modifier.padding(top = 10.dp))
        Spacer(Modifier.height(8.dp))
        GhostButton("Close", onDismiss, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
