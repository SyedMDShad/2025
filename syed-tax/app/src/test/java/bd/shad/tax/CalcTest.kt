package bd.shad.tax

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalcTest {
    private val y26 = BuiltIn.get("2026-27")!!
    private val y25 = BuiltIn.get("2025-26")!!
    private val y28 = BuiltIn.get("2028-29")!!

    @Test fun groupsNumbersTheBangladeshWay() {
        assertEquals("0", Fmt.group(0))
        assertEquals("999", Fmt.group(999))
        assertEquals("1,000", Fmt.group(1000))
        assertEquals("1,00,000", Fmt.group(100_000))
        assertEquals("12,34,567", Fmt.group(1_234_567))
        assertEquals("1,23,45,67,890", Fmt.group(1_234_567_890))
        assertEquals("-4,50,000", Fmt.group(-450_000))
        assertEquals("10%", Fmt.pct(0.10))
        assertEquals("2.5%", Fmt.pct(0.025))
        assertEquals(1_200_000L, Fmt.parse("Tk 12,00,000"))
        assertEquals("4 crore", Fmt.words(40_000_000))
    }

    @Test fun salaryCaseWithRebate() {
        // Salary 12 lakh: exempt 4 lakh (one third), taxable 8 lakh.
        // 4 lakh free, next 3 lakh at 10% = 30,000, next 1 lakh at 15% = 15,000 -> 45,000.
        // Investment 1 lakh: rebate = lowest of 24,000 / 10,000 / 7.5 lakh = 10,000 -> 35,000.
        val res = TaxCalc.calc(TaxInput(salary = 1_200_000, savingsCert = 100_000), y26)
        assertEquals(400_000L, res.salaryExempt)
        assertEquals(800_000L, res.taxable)
        assertEquals(45_000L, res.slabTax)
        assertEquals(10_000L, res.rebate)
        assertEquals(35_000L, res.incomeTax)
        assertEquals(35_000L, res.total)
    }

    @Test fun salaryExemptionIsCapped() {
        val res = TaxCalc.calc(TaxInput(salary = 3_000_000), y26)
        assertEquals(500_000L, res.salaryExempt)
        assertEquals(2_500_000L, res.taxable)
    }

    @Test fun belowLimitPaysNothing() {
        val res = TaxCalc.calc(TaxInput(business = 390_000), y26)
        assertEquals(0L, res.total)
        assertTrue(res.belowLimit)
        val woman = TaxCalc.calc(TaxInput(business = 440_000, category = Category.WOMAN), y26)
        assertEquals(0L, woman.total)
    }

    @Test fun minimumTaxApplies() {
        // 4.2 lakh: slab tax 2,000, minimum 5,000.
        val res = TaxCalc.calc(TaxInput(business = 420_000), y26)
        assertEquals(2_000L, res.slabTax)
        assertEquals(5_000L, res.incomeTax)
        assertTrue(res.minApplied)
        val first = TaxCalc.calc(TaxInput(business = 420_000, firstTime = true), y26)
        assertEquals(2_000L, first.incomeTax)
    }

    @Test fun minimumTaxByAreaInOldYear() {
        val res = TaxCalc.calc(TaxInput(ay = "2025-26", business = 360_000, area = 2), y25)
        assertEquals(500L, res.slabTax)
        assertEquals(3_000L, res.incomeTax)
        val dhaka = TaxCalc.calc(TaxInput(ay = "2025-26", business = 360_000, area = 0), y25)
        assertEquals(5_000L, dhaka.incomeTax)
    }

    @Test fun topSlabs() {
        // Taxable 1 crore in 2026-27: 30,000 + 60,000 + 1,00,000 + 5,00,000 + 30% of 64 lakh (19,20,000) = 26,10,000.
        val res = TaxCalc.calc(TaxInput(business = 10_000_000), y26)
        assertEquals(2_610_000L, res.slabTax)
        // 2028-29 has a 35% band after 2.635 crore at 30%.
        val big = TaxCalc.calc(TaxInput(business = 40_000_000), y28)
        val expected = 30_000L + 60_000 + 100_000 + 500_000 + 7_905_000 + ((40_000_000L - 450_000 - 3_200_000 - 26_350_000) * 35 / 100)
        assertEquals(expected, big.slabTax)
    }

    @Test fun dpsIsCapped() {
        val i = TaxInput(dps = 300_000)
        assertEquals(120_000L, i.investTotal)
    }

    @Test fun surchargeAndFiling() {
        val base = TaxInput(business = 2_000_000, netWealth = 50_000_000)
        val res = TaxCalc.calc(base, y26)
        assertEquals(0.10, res.surchargeRate, 1e-9)
        assertEquals(res.incomeTax / 10, res.surcharge)
        val car = TaxCalc.calc(TaxInput(business = 2_000_000, carsOrBigHouse = true), y26)
        assertEquals(0.10, car.surchargeRate, 1e-9)
        val early = TaxCalc.calc(TaxInput(business = 2_000_000, filing = 0), y26)
        assertEquals(-minOf(early.incomeTax * 5 / 100, 25_000L), early.filingAdjust)
        val late = TaxCalc.calc(TaxInput(business = 420_000, filing = 2), y26)
        assertEquals(3_000L, late.filingAdjust)
        val old = TaxCalc.calc(TaxInput(business = 2_000_000, filing = 3), y25)
        assertEquals(0L, old.filingAdjust)
    }

    @Test fun refundWhenPaidMore() {
        val res = TaxCalc.calc(TaxInput(salary = 1_200_000, taxPaid = 60_000), y26)
        assertEquals(res.total - 60_000, res.net)
        assertTrue(res.net < 0)
    }

    @Test fun stepsEndWithResult() {
        val i = TaxInput(salary = 1_200_000, savingsCert = 100_000)
        val s = TaxCalc.steps(i, y26, TaxCalc.calc(i, y26))
        assertEquals("Tax to pay", s.last().label)
        assertEquals("Tk 35,000", s.last().value)
    }
}
