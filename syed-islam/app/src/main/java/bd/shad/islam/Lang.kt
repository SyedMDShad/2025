package bd.shad.islam

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** App language. Every screen reads [bn] so a switch in Settings redraws the whole app at once. */
object Lang {
    var bn by mutableStateOf(false)
}

/** Text for the chosen language. English is the key; the Bangla comes from [BnText]. */
fun tr(en: String): String = if (Lang.bn) BnText[en] ?: en else en

/** Bangla digits when the app is in Bangla. */
fun num(s: String): String = if (Lang.bn) bnDigits(s) else s
fun num(n: Int): String = num(n.toString())

private val BnLocale = Locale.forLanguageTag("bn-BD")

fun fmtDate(d: LocalDate, pattern: String): String =
    if (Lang.bn) bnDigits(d.format(DateTimeFormatter.ofPattern(pattern, BnLocale))) else d.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))

val HijriMonthsBn = listOf(
    "মুহাররম", "সফর", "রবিউল আউয়াল", "রবিউস সানি", "জমাদিউল আউয়াল", "জমাদিউস সানি",
    "রজব", "শাবান", "রমজান", "শাওয়াল", "জিলকদ", "জিলহজ"
)

fun hijriMonth(m: Int): String = if (Lang.bn) HijriMonthsBn[m - 1] else HijriMonths[m - 1]
