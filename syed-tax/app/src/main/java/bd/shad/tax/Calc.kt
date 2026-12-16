package bd.shad.tax

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/** Everything the person types in for one calculation. Amounts are whole taka for the year. */
data class TaxInput(
    val title: String = "",
    val ay: String = BuiltIn.DEFAULT_AY,
    val category: Category = Category.GENERAL,
    val disabledChildren: Int = 0,
    val area: Int = 0,
    val firstTime: Boolean = false,
    val salary: Long = 0,
    val business: Long = 0,
    val rent: Long = 0,
    val other: Long = 0,
    val savingsCert: Long = 0,
    val dps: Long = 0,
    val insurance: Long = 0,
    val providentFund: Long = 0,
    val shares: Long = 0,
    val donation: Long = 0,
    val otherInvest: Long = 0,
    val taxPaid: Long = 0,
    val netWealth: Long = 0,
    val carsOrBigHouse: Boolean = false,
    val filing: Int = 1
) {
    val grossIncome: Long get() = salary + business + rent + other
    val dpsCounted: Long get() = min(dps, DPS_CAP)
    val investTotal: Long get() = savingsCert + dpsCounted + insurance + providentFund + shares + donation + otherInvest
}

data class SlabLine(val label: String, val base: Long, val rate: Double, val tax: Long)

data class TaxResult(
    val gross: Long,
    val salaryExempt: Long,
    val taxable: Long,
    val threshold: Long,
    val slabLines: List<SlabLine>,
    val slabTax: Long,
    val rebateByIncome: Long,
    val rebateByInvest: Long,
    val rebateCap: Long,
    val rebate: Long,
    val afterRebate: Long,
    val minTax: Long,
    val minApplied: Boolean,
    val incomeTax: Long,
    val surchargeRate: Double,
    val surcharge: Long,
    val filingAdjust: Long,      // minus = rebate for early filing, plus = extra for late filing
    val total: Long,
    val paid: Long,
    val net: Long                // plus = still to pay, minus = refund due
) {
    val effectiveRate: Double get() = if (gross > 0) total.toDouble() / gross else 0.0
    val belowLimit: Boolean get() = taxable <= threshold
}

object TaxCalc {
    private fun r(d: Double): Long = d.roundToLong()

    fun calc(input: TaxInput, t: RateTable): TaxResult {
        val gross = input.grossIncome
        val salaryExempt = min(r(input.salary * t.salaryExemptFraction), t.salaryExemptCap).coerceAtLeast(0)
        val taxable = (gross - salaryExempt).coerceAtLeast(0)
        val threshold = t.threshold(input.category) + t.parentExtra * input.disabledChildren.coerceAtLeast(0)

        // Slab by slab.
        val lines = ArrayList<SlabLine>()
        lines.add(SlabLine("First " + Fmt.tk(threshold), min(taxable, threshold), 0.0, 0))
        var left = (taxable - threshold).coerceAtLeast(0)
        var slabTax = 0L
        for (s in t.slabs) {
            val label = if (s.width == null) "Rest of the income" else "Next " + Fmt.tk(s.width)
            val base = if (s.width == null) left else min(left, s.width)
            val tax = r(base * s.rate)
            lines.add(SlabLine(label, base, s.rate, tax))
            slabTax += tax
            left -= base
            if (s.width == null) left = 0
        }

        val above = taxable > threshold
        val byIncome = r(taxable * t.rebateIncomePct)
        val byInvest = r(input.investTotal * t.rebateInvestPct)
        val rebate = if (above && input.investTotal > 0) minOf(byIncome, byInvest, t.rebateCap, slabTax).coerceAtLeast(0) else 0
        val afterRebate = slabTax - rebate
        val minTax = if (!above) 0 else if (input.firstTime && t.minNew > 0) t.minNew else t.minTax(input.area)
        val incomeTax = max(afterRebate, minTax)
        val minApplied = above && minTax > afterRebate

        var sRate = 0.0
        for (s in t.surcharge) if (input.netWealth > s.over) sRate = max(sRate, s.rate)
        if (input.carsOrBigHouse) sRate = max(sRate, t.carHouseRate)
        val surcharge = if (incomeTax > 0) r(incomeTax * sRate) else 0

        val adjust = if (!t.filingRule || incomeTax <= 0) 0L else when (input.filing) {
            0 -> -min(r(incomeTax * 0.05), 25_000)
            2 -> max(r(incomeTax * 0.02), 3_000)
            3 -> max(r(incomeTax * 0.05), 5_000)
            else -> 0L
        }
        val total = incomeTax + surcharge + adjust
        return TaxResult(
            gross = gross, salaryExempt = salaryExempt, taxable = taxable, threshold = threshold,
            slabLines = lines, slabTax = slabTax, rebateByIncome = byIncome, rebateByInvest = byInvest, rebateCap = t.rebateCap,
            rebate = rebate, afterRebate = afterRebate, minTax = minTax, minApplied = minApplied, incomeTax = incomeTax,
            surchargeRate = sRate, surcharge = surcharge, filingAdjust = adjust, total = total,
            paid = input.taxPaid, net = total - input.taxPaid
        )
    }

    /** The step-by-step lines shown on screen and in the PDF. */
    data class Step(val label: String, val value: String, val detail: String = "", val strong: Boolean = false)

    fun steps(input: TaxInput, t: RateTable, res: TaxResult): List<Step> {
        val out = ArrayList<Step>()
        out.add(Step("Total income", Fmt.tk(res.gross), "Salary, business, rent and other income for the year"))
        if (input.salary > 0) out.add(Step("Less salary exemption", "- " + Fmt.tk(res.salaryExempt),
            "One third of salary, up to " + Fmt.tk(t.salaryExemptCap)))
        out.add(Step("Taxable income", Fmt.tk(res.taxable), strong = true))
        out.add(Step("Tax-free limit", Fmt.tk(res.threshold),
            input.category.label + if (input.disabledChildren > 0) ", plus " + Fmt.tk(t.parentExtra * input.disabledChildren) +
                " for ${input.disabledChildren} child${if (input.disabledChildren > 1) "ren" else ""} with a disability" else ""))
        for (l in res.slabLines) {
            if (l.rate == 0.0) continue
            if (l.base == 0L && res.taxable <= res.threshold) continue
            out.add(Step(l.label + " at " + Fmt.pct(l.rate), Fmt.tk(l.tax), "On " + Fmt.tk(l.base)))
        }
        out.add(Step("Tax by slabs", Fmt.tk(res.slabTax), strong = true))
        if (res.belowLimit) {
            out.add(Step("No tax", Fmt.tk(0), "Income is within the tax-free limit. A return may still be needed."))
        } else {
            out.add(Step("Less investment rebate", "- " + Fmt.tk(res.rebate),
                if (input.investTotal == 0L) "No investments entered" else
                    "Lowest of ${Fmt.pct(t.rebateIncomePct)} of taxable income (${Fmt.tk(res.rebateByIncome)}), " +
                        "${Fmt.pct(t.rebateInvestPct)} of investments (${Fmt.tk(res.rebateByInvest)}) and ${Fmt.tk(t.rebateCap)}"))
            out.add(Step("Tax after rebate", Fmt.tk(res.afterRebate)))
            out.add(Step("Minimum tax", Fmt.tk(res.minTax),
                (if (input.firstTime && t.minNew > 0) "First-time filer" else if (t.minTaxByArea) AREAS[input.area] else "Any area") +
                    if (res.minApplied) ". Minimum tax applies." else ""))
        }
        out.add(Step("Income tax", Fmt.tk(res.incomeTax), strong = true))
        if (res.surcharge > 0) out.add(Step("Wealth surcharge " + Fmt.pct(res.surchargeRate), "+ " + Fmt.tk(res.surcharge),
            if (input.carsOrBigHouse && input.netWealth <= 40_000_000) "More than one car or a house over 8,000 sq ft"
            else "Net wealth " + Fmt.tk(input.netWealth)))
        if (res.filingAdjust < 0) out.add(Step("Early filing rebate", "- " + Fmt.tk(-res.filingAdjust), "Return filed July to September: 5%, up to Tk 25,000"))
        if (res.filingAdjust > 0) out.add(Step("Late filing extra", "+ " + Fmt.tk(res.filingAdjust),
            if (input.filing == 2) "Return filed January to March: 2%, at least Tk 3,000" else "Return filed April to June: 5%, at least Tk 5,000"))
        out.add(Step("Total tax", Fmt.tk(res.total), strong = true))
        if (res.paid > 0) out.add(Step("Less tax already paid", "- " + Fmt.tk(res.paid), "Tax deducted at source and advance tax"))
        out.add(Step(if (res.net >= 0) "Tax to pay" else "Refund due", Fmt.tk(kotlin.math.abs(res.net)), strong = true))
        return out
    }
}
