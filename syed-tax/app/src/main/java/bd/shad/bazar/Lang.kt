package bd.shad.bazar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** Bangla or English for every word on screen. Bangla is the default. */
object Lang {
    var bangla by mutableStateOf(true)
}

fun t(bn: String, en: String): String = if (Lang.bangla) bn else en

private val BN_DIGITS = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

/** Turns 0-9 into Bangla digits when the app is in Bangla. */
fun digits(s: String): String = if (!Lang.bangla) s else buildString { s.forEach { c -> append(if (c in '0'..'9') BN_DIGITS[c - '0'] else c) } }

/** Reads a number typed with Bangla or English digits. */
fun parseNum(s: String): Double? {
    val e = buildString { s.trim().forEach { c -> val i = BN_DIGITS.indexOf(c); append(if (i >= 0) ('0' + i) else c) } }
        .replace(",", "").replace("৳", "").trim()
    return e.toDoubleOrNull()
}

object Fmt {
    /** 1234.5 -> "1,234.5" (no decimals when whole). */
    fun num(v: Double): String {
        val r = (v * 100).roundToLong() / 100.0
        val whole = abs(r - r.toLong()) < 0.005
        val s = if (whole) String.format(Locale.US, "%,d", r.toLong()) else String.format(Locale.US, "%,.2f", r).trimEnd('0').trimEnd('.')
        return digits(s)
    }
    fun money(v: Double): String = "৳" + num(v)
    /** Price ranges: whole taka once prices pass 20 (৳666.67 reads as ৳667). */
    fun range(lo: Double, hi: Double): String {
        val r = lo >= 20
        val a = if (r) Math.round(lo).toDouble() else lo; val b = if (r) Math.round(hi).toDouble() else hi
        return if (abs(b - a) < 0.5) money(a) else "৳" + num(a) + "–" + num(b)
    }
    fun qty(v: Double): String = num(v)

    private val BN_MONTHS = listOf("জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন", "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর")
    private val BN_DAYS = listOf("সোমবার", "মঙ্গলবার", "বুধবার", "বৃহস্পতিবার", "শুক্রবার", "শনিবার", "রবিবার")
    private val BN_SHORT = listOf("জানু", "ফেব্রু", "মার্চ", "এপ্রি", "মে", "জুন", "জুলা", "আগ", "সেপ্টে", "অক্টো", "নভে", "ডিসে")
    fun monthShort(m: Int): String = if (Lang.bangla) BN_SHORT[m - 1] else java.time.Month.of(m).getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
    fun monthName(m: Int): String = if (Lang.bangla) BN_MONTHS[m - 1] else java.time.Month.of(m).getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    fun date(d: LocalDate): String = digits("${d.dayOfMonth} ") + monthName(d.monthValue) + digits(" ${d.year}")
    fun dateShort(d: LocalDate): String = digits("${d.dayOfMonth} ") + monthName(d.monthValue).let { if (Lang.bangla) it else it.take(3) }
    fun dayName(d: LocalDate): String = if (Lang.bangla) BN_DAYS[d.dayOfWeek.value - 1] else d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    fun friendly(d: LocalDate): String {
        val today = Clock.today()
        return when (d) {
            today -> t("আজ", "Today")
            today.minusDays(1) -> t("গতকাল", "Yesterday")
            today.plusDays(1) -> t("আগামীকাল", "Tomorrow")
            else -> dateShort(d) + ", " + dayName(d)
        }
    }
    fun time(ms: Long): String {
        val z = java.time.Instant.ofEpochMilli(ms).atZone(Clock.ZONE)
        val h = z.hour % 12
        val ampm = if (!Lang.bangla) (if (z.hour < 12) "AM" else "PM") else when (z.hour) {
            in 4..11 -> "সকাল"; in 12..14 -> "দুপুর"; in 15..17 -> "বিকাল"; in 18..19 -> "সন্ধ্যা"; else -> "রাত"
        }
        val hh = if (h == 0) 12 else h
        val txt = String.format(Locale.US, "%d:%02d", hh, z.minute)
        return if (Lang.bangla) "$ampm ${digits(txt)}" else "$txt $ampm"
    }
    fun whenAgo(ms: Long): String {
        if (ms <= 0) return t("এখনো আসেনি", "not yet")
        val d = java.time.Instant.ofEpochMilli(ms).atZone(Clock.ZONE).toLocalDate()
        return friendly(d) + " " + time(ms)
    }
}

object Clock {
    val ZONE: java.time.ZoneId = java.time.ZoneId.of("Asia/Dhaka")
    fun today(): LocalDate = LocalDate.now(ZONE)
}

/** Unit words. */
object Units {
    fun name(u: String): String = when (u) {
        "kg" -> t("কেজি", "kg"); "L" -> t("লিটার", "litre"); "pc" -> t("পিস", "pc"); "hali" -> t("হালি", "hali (4)")
        "dozen" -> t("ডজন", "dozen"); "pack" -> t("প্যাকেট", "pack"); "bundle" -> t("আঁটি", "bundle"); "set" -> t("সেট", "set")
        else -> u
    }
    val ALL = listOf("kg", "L", "pc", "hali", "dozen", "pack", "bundle", "set")
}
