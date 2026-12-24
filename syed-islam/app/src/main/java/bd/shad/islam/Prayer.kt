package bd.shad.islam

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import kotlin.math.*

data class Place(val id: String, val name: String, val area: String, val lat: Double, val lon: Double)

val Places = listOf(
    Place("dhaka", "Dhaka", "Dakshin Khan, near the airport", 23.8525, 90.4176),
    // Ids stay the same so a saved choice keeps working.
    Place("domar", "Chilahati", "Domar, Nilphamari", 26.2417, 88.8026),
    Place("gournadi", "Sanuhar", "Batajor, Gournadi, Barishal", 22.900, 90.267),
    Place("ctg", "Chattogram", "City", 22.3569, 91.7832),
    Place("rajshahi", "Rajshahi", "City", 24.3745, 88.6042),
    Place("khulna", "Khulna", "City", 22.8456, 89.5403),
    Place("sylhet", "Sylhet", "City", 24.8949, 91.8687),
    Place("rangpur", "Rangpur", "City", 25.7439, 89.2752),
    Place("mymensingh", "Mymensingh", "City", 24.7471, 90.4203),
    Place("barishal", "Barishal", "City", 22.7010, 90.3535),
)

val PrayerNames = listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha")

/** One day's times as minutes after midnight (local time of the place). */
data class DayTimes(val date: LocalDate, val minutes: List<Int>) {
    /** The same day with the user's own minutes added to each time (Settings, adjust prayer times). */
    fun adjusted(o: IntArray): DayTimes = if (o.all { it == 0 }) this else DayTimes(date, minutes.mapIndexed { i, m -> m + (o.getOrNull(i) ?: 0) })
    val fajr get() = minutes[0]
    val sunrise get() = minutes[1]
    val maghrib get() = minutes[4]
}

/**
 * Prayer times by the University of Islamic Sciences, Karachi method (Fajr and Isha at 18 degrees), used in Bangladesh,
 * with Hanafi Asr (shadow twice the length). Same maths as the well-known PrayTimes calculation.
 */
object PrayerCalc {
    private fun d2r(d: Double) = d * PI / 180
    private fun r2d(r: Double) = r * 180 / PI
    private fun fix(a: Double, b: Double): Double { val x = a - b * floor(a / b); return if (x < 0) x + b else x }

    private fun julian(year: Int, month: Int, day: Int): Double {
        var y = year; var m = month
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0); val b = 2 - a + floor(a / 4)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    /** Sun declination and equation of time. */
    private fun sun(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fix(357.529 + 0.98560028 * d, 360.0)
        val q = fix(280.459 + 0.98564736 * d, 360.0)
        val l = fix(q + 1.915 * sin(d2r(g)) + 0.020 * sin(d2r(2 * g)), 360.0)
        val e = 23.439 - 0.00000036 * d
        val ra = r2d(atan2(cos(d2r(e)) * sin(d2r(l)), cos(d2r(l)))) / 15
        val eqt = q / 15 - fix(ra, 24.0)
        val decl = r2d(asin(sin(d2r(e)) * sin(d2r(l))))
        return decl to eqt
    }

    fun times(date: LocalDate, lat: Double, lon: Double, tz: Double, asrFactor: Double = 2.0): DayTimes {
        val jd = julian(date.year, date.monthValue, date.dayOfMonth) - lon / (15 * 24)
        fun mid(t: Double) = fix(12 - sun(jd + t).second, 24.0)
        fun angle(a: Double, t: Double, ccw: Boolean): Double {
            val decl = sun(jd + t).first
            val noon = mid(t)
            val c = ((-sin(d2r(a)) - sin(d2r(decl)) * sin(d2r(lat))) / (cos(d2r(decl)) * cos(d2r(lat)))).coerceIn(-1.0, 1.0)
            val tt = r2d(acos(c)) / 15
            return noon + if (ccw) -tt else tt
        }
        fun asr(factor: Double, t: Double): Double {
            val decl = sun(jd + t).first
            val a = -r2d(atan(1 / (factor + tan(d2r(abs(lat - decl))))))
            return angle(a, t, false)
        }
        fun p(h: Double) = h / 24
        val raw = listOf(
            angle(18.0, p(5.0), true), angle(0.833, p(6.0), true), mid(p(12.0)),
            asr(asrFactor, p(13.0)), angle(0.833, p(18.0), false), angle(18.0, p(18.0), false)
        )
        return DayTimes(date, raw.map { ((it + tz - lon / 15) * 60).roundToInt() })
    }

    fun forPlace(date: LocalDate, s: Settings): DayTimes {
        val (lat, lon) = s.coords()
        return times(date, lat, lon, s.tzHours(date), if (s.asrShafi) 1.0 else 2.0).adjusted(s.offsets())
    }
}

fun fmtTime(min: Int, use24: Boolean = false): String {
    val m = ((min % 1440) + 1440) % 1440
    val h = m / 60; val mm = m % 60
    if (use24) return num("%02d:%02d".format(h, mm))
    val h12 = if (h % 12 == 0) 12 else h % 12
    if (Lang.bn) return dayPart(h) + " " + num("%d:%02d".format(h12, mm))
    return num("%d:%02d %s".format(h12, mm, if (h < 12) "AM" else "PM"))
}

/** Which prayer is next right now, and how many minutes until it. Sunrise counts as the end of Fajr. */
data class NextPrayer(val index: Int, val name: String, val atMin: Int, val minutesLeft: Int, val tomorrow: Boolean)

fun nextPrayer(now: LocalDateTime, today: DayTimes, tomorrow: DayTimes): NextPrayer {
    val nowMin = now.hour * 60 + now.minute
    for (i in today.minutes.indices) {
        if (today.minutes[i] > nowMin) return NextPrayer(i, PrayerNames[i], today.minutes[i], today.minutes[i] - nowMin, false)
    }
    return NextPrayer(0, PrayerNames[0], tomorrow.fajr, tomorrow.fajr + 1440 - nowMin, true)
}

val HijriMonths = listOf(
    "Muharram", "Safar", "Rabi al-Awwal", "Rabi al-Thani", "Jumada al-Ula", "Jumada al-Akhirah",
    "Rajab", "Shaban", "Ramadan", "Shawwal", "Dhul Qadah", "Dhul Hijjah"
)

data class Hijri(val day: Int, val month: Int, val year: Int) {
    val text get() = if (Lang.bn) num("$day ${hijriMonth(month)} $year হিজরি") else "$day ${HijriMonths[month - 1]} $year AH"
}

/**
 * Hijri date from the Umm al-Qura calendar, moved by [adjust] days. In Bangladesh the month usually starts one day
 * after Saudi Arabia (Rajab 1448 began on 11 Dec 2026 here, 10 Dec there), so the default is -1.
 */
object HijriCal {
    fun of(date: LocalDate, adjust: Int): Hijri {
        val h = HijrahDate.from(date.plusDays(adjust.toLong()))
        return Hijri(h.get(ChronoField.DAY_OF_MONTH), h.get(ChronoField.MONTH_OF_YEAR), h.get(ChronoField.YEAR))
    }

    /** Gregorian date of the first day of a Hijri month, with the same adjustment. */
    fun start(year: Int, month: Int, adjust: Int): LocalDate =
        LocalDate.from(HijrahDate.of(year, month, 1)).minusDays(adjust.toLong())

    fun monthLength(year: Int, month: Int): Int = HijrahDate.of(year, month, 1).lengthOfMonth()

    /** The Ramadan that is coming or going on now. */
    fun ramadanYear(today: LocalDate, adjust: Int): Int {
        val h = of(today, adjust)
        if (h.month < 9) return h.year
        if (h.month == 9) return h.year
        return h.year + 1
    }
}

val Dhaka: ZoneId = ZoneId.of("Asia/Dhaka")


/** Bangla time-of-day word, the way clocks are read in Bangladesh: ভোর ৫:১০, রাত ৮:০৫. */
fun dayPart(h: Int): String = when (h) {
    in 4..5 -> "ভোর"
    in 6..11 -> "সকাল"
    in 12..14 -> "দুপুর"
    in 15..17 -> "বিকাল"
    in 18..19 -> "সন্ধ্যা"
    else -> "রাত"
}
