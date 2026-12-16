package bd.shad.tax

/** One band of the slab table. width = null means "the rest of the income". */
data class Slab(val width: Long?, val rate: Double)

/** Wealth surcharge: this rate applies when net wealth is above [over]. */
data class SurchargeSlab(val over: Long, val rate: Double)

enum class Category(val label: String, val short: String) {
    GENERAL("General taxpayer", "General"),
    WOMAN("Woman", "Woman"),
    SENIOR("Aged 65 or over", "65+"),
    DISABLED("Person with disability", "Disability"),
    THIRD_GENDER("Third gender", "Third gender"),
    FIGHTER("War-wounded freedom fighter or July fighter (gazetted)", "Freedom fighter")
}

val AREAS = listOf("Dhaka or Chattogram city", "Other city corporation", "Anywhere else")
val FILING = listOf("July to September", "October to December", "January to March", "April to June")
val FILING_SHORT = listOf("Jul-Sep", "Oct-Dec", "Jan-Mar", "Apr-Jun")

/** Deposit pension schemes (DPS) count for the investment rebate only up to this much a year. */
const val DPS_CAP = 120_000L

/** Every rate that the calculator needs for one assessment year. All of it can be changed in the app. */
data class RateTable(
    val ay: String,                  // assessment year, e.g. "2026-27"
    val incomeYear: String,          // e.g. "July 2025 to June 2026"
    val general: Long,
    val womenSenior: Long,
    val disabled: Long,
    val thirdGender: Long,
    val fighter: Long,
    val parentExtra: Long,           // extra tax-free amount for each child or dependant with a disability
    val slabs: List<Slab>,
    val minDhakaCtg: Long,
    val minOtherCity: Long,
    val minElsewhere: Long,
    val minNew: Long,                // 0 = no lower minimum for first-time filers
    val rebateIncomePct: Double,
    val rebateInvestPct: Double,
    val rebateCap: Long,
    val salaryExemptFraction: Double,
    val salaryExemptCap: Long,
    val surcharge: List<SurchargeSlab>,
    val carHouseRate: Double,        // surcharge when the taxpayer has more than one car or a house over 8,000 sq ft
    val filingRule: Boolean,         // year-round filing: rebate for early filing, extra for late filing
    val source: String,
    val note: String = "",
    val edited: Boolean = false,
    val custom: Boolean = false
) {
    fun threshold(c: Category): Long = when (c) {
        Category.GENERAL -> general
        Category.WOMAN, Category.SENIOR -> womenSenior
        Category.DISABLED -> disabled
        Category.THIRD_GENDER -> thirdGender
        Category.FIGHTER -> fighter
    }

    fun minTax(area: Int): Long = when (area) { 0 -> minDhakaCtg; 1 -> minOtherCity; else -> minElsewhere }

    val minTaxByArea: Boolean get() = !(minDhakaCtg == minOtherCity && minOtherCity == minElsewhere)

    /** "2026-27" -> 2026, used to sort years. */
    val startYear: Int get() = ay.take(4).toIntOrNull() ?: 0
}

private val WEALTH_SURCHARGE = listOf(
    SurchargeSlab(40_000_000, 0.10),
    SurchargeSlab(100_000_000, 0.20),
    SurchargeSlab(200_000_000, 0.30),
    SurchargeSlab(500_000_000, 0.35)
)

private val SLABS_2026 = listOf(
    Slab(300_000, 0.10), Slab(400_000, 0.15), Slab(500_000, 0.20), Slab(2_000_000, 0.25), Slab(null, 0.30)
)

private const val SRC_2026 = "Finance Act 2026, passed by Parliament on 29 June 2026, which raised the tax-free limit to Tk 4,00,000 " +
    "for 2026-27 and 2027-28 and kept the slabs. Read from: PwC Bangladesh \"Finance Act 2026 key amendments\", PwC Worldwide Tax " +
    "Summaries (Bangladesh, individual), UNB (29 June 2026) and Dhaka Tribune (5 July 2026)."

/** Rates built into the app. Changes made in the app are saved on top of these and never lost. */
object BuiltIn {
    val tables: List<RateTable> = listOf(
        RateTable(
            ay = "2025-26", incomeYear = "July 2024 to June 2025",
            general = 350_000, womenSenior = 400_000, disabled = 475_000, thirdGender = 475_000, fighter = 500_000,
            parentExtra = 50_000,
            slabs = listOf(Slab(100_000, 0.05), Slab(400_000, 0.10), Slab(500_000, 0.15), Slab(500_000, 0.20),
                Slab(2_000_000, 0.25), Slab(null, 0.30)),
            minDhakaCtg = 5_000, minOtherCity = 4_000, minElsewhere = 3_000, minNew = 0,
            rebateIncomePct = 0.03, rebateInvestPct = 0.15, rebateCap = 1_000_000,
            salaryExemptFraction = 1.0 / 3, salaryExemptCap = 450_000,
            surcharge = WEALTH_SURCHARGE, carHouseRate = 0.10, filingRule = false,
            source = "Finance Act 2024 rates, kept unchanged for this year by the Finance Ordinance 2025. Read from: UNB (2 June 2025) " +
                "and The Financial Express (2 June 2025).",
            note = "Past year, kept for older calculations."
        ),
        RateTable(
            ay = "2026-27", incomeYear = "July 2025 to June 2026",
            general = 400_000, womenSenior = 450_000, disabled = 525_000, thirdGender = 525_000, fighter = 550_000,
            parentExtra = 50_000, slabs = SLABS_2026,
            minDhakaCtg = 5_000, minOtherCity = 5_000, minElsewhere = 5_000, minNew = 1_000,
            rebateIncomePct = 0.03, rebateInvestPct = 0.10, rebateCap = 750_000,
            salaryExemptFraction = 1.0 / 3, salaryExemptCap = 500_000,
            surcharge = WEALTH_SURCHARGE, carHouseRate = 0.10, filingRule = true,
            source = SRC_2026,
            note = "The return filed in 2026-27. The investment rebate here uses the Finance Act 2026 rule (10% of investment, " +
                "up to Tk 7,50,000). If your adviser uses the older rule (15%, up to Tk 10,00,000), change it in Edit."
        ),
        RateTable(
            ay = "2027-28", incomeYear = "July 2026 to June 2027",
            general = 400_000, womenSenior = 450_000, disabled = 525_000, thirdGender = 525_000, fighter = 550_000,
            parentExtra = 50_000, slabs = SLABS_2026,
            minDhakaCtg = 5_000, minOtherCity = 5_000, minElsewhere = 5_000, minNew = 1_000,
            rebateIncomePct = 0.03, rebateInvestPct = 0.10, rebateCap = 750_000,
            salaryExemptFraction = 1.0 / 3, salaryExemptCap = 500_000,
            surcharge = WEALTH_SURCHARGE, carHouseRate = 0.10, filingRule = true,
            source = SRC_2026,
            note = "This year's income (July 2026 to June 2027), filed from July 2027."
        ),
        RateTable(
            ay = "2028-29", incomeYear = "July 2027 to June 2028",
            general = 450_000, womenSenior = 500_000, disabled = 575_000, thirdGender = 575_000, fighter = 600_000,
            parentExtra = 50_000,
            slabs = listOf(Slab(300_000, 0.10), Slab(400_000, 0.15), Slab(500_000, 0.20), Slab(2_000_000, 0.25),
                Slab(26_350_000, 0.30), Slab(null, 0.35)),
            minDhakaCtg = 5_000, minOtherCity = 5_000, minElsewhere = 5_000, minNew = 1_000,
            rebateIncomePct = 0.03, rebateInvestPct = 0.10, rebateCap = 750_000,
            salaryExemptFraction = 1.0 / 3, salaryExemptCap = 500_000,
            surcharge = WEALTH_SURCHARGE, carHouseRate = 0.10, filingRule = true,
            source = "Planned rates set in advance by the Finance Act 2026 (PwC Bangladesh summary). A later budget may change them.",
            note = "Planned, not final."
        )
    )

    /** The year whose return people file now (Bangladesh returns for 2026-27 are filed from July 2026). */
    const val DEFAULT_AY = "2026-27"

    fun get(ay: String): RateTable? = tables.firstOrNull { it.ay == ay }
}
