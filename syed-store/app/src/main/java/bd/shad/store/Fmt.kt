package bd.shad.store

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object Fmt {
    fun size(b: Long): String = when {
        b <= 0 -> ""
        b < 1024 * 1024 -> "${(b + 1023) / 1024} KB"
        else -> String.format(Locale.US, "%.1f MB", b / 1048576.0)
    }

    fun millis(iso: String): Long = runCatching {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(iso)!!.time
    }.getOrDefault(0L)

    /** "Today, 4:21 AM", "17 Dec, 4:21 AM"; the year only when it is not this year. */
    fun time(ms: Long, now: Long = System.currentTimeMillis()): String {
        if (ms <= 0) return ""
        val a = Calendar.getInstance().apply { timeInMillis = ms }; val b = Calendar.getInstance().apply { timeInMillis = now }
        val year = a[Calendar.YEAR] == b[Calendar.YEAR]
        val pat = when { year && a[Calendar.DAY_OF_YEAR] == b[Calendar.DAY_OF_YEAR] -> "'Today', h:mm a"; year -> "d MMM, h:mm a"; else -> "d MMM yyyy" }
        return SimpleDateFormat(pat, Locale.US).format(Date(ms))
    }

    fun day(ms: Long): String = if (ms <= 0) "" else SimpleDateFormat("d MMM", Locale.US).format(Date(ms))

    fun ago(ms: Long): String {
        if (ms <= 0) return "Not checked yet"
        val m = (System.currentTimeMillis() - ms) / 60000
        return when {
            m < 1 -> "Checked just now"
            m < 60 -> "Checked $m min ago"
            m < 24 * 60 -> "Checked ${m / 60} h ago"
            else -> "Checked ${time(ms)}"
        }
    }
}

const val WEEK = 7 * 24 * 3600_000L
fun StoreApp.shortName() = app.name.removePrefix("SYED ")
val StoreApp.at: Long get() = latest?.let { Fmt.millis(it.publishedAt) } ?: 0L
/** The version on the phone as people know it. */
fun Installed.label() = name.ifBlank { "$code" }
fun Release.label() = version.ifBlank { Fmt.day(Fmt.millis(publishedAt)) }
