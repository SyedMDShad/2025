package com.saad.netpulse

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

object Prefs {
    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("np", Context.MODE_PRIVATE)
    fun s(c: Context, k: String, d: String = ""): String = sp(c).getString(k, d) ?: d
    fun i(c: Context, k: String, d: Int = 0): Int = sp(c).getInt(k, d)
    fun l(c: Context, k: String, d: Long = 0L): Long = sp(c).getLong(k, d)
    fun b(c: Context, k: String, d: Boolean = false): Boolean = sp(c).getBoolean(k, d)
    fun put(c: Context, k: String, v: Any) {
        val e = sp(c).edit()
        when (v) {
            is String -> e.putString(k, v)
            is Int -> e.putInt(k, v)
            is Long -> e.putLong(k, v)
            is Boolean -> e.putBoolean(k, v)
        }
        e.apply()
    }
}

/** Observable UI settings (theme, accent, language). */
object UiState {
    var theme by mutableStateOf("system")
    var accent by mutableIntStateOf(0)
    var bn by mutableStateOf(false)
    var style by mutableStateOf("glass")
    fun load(c: Context) {
        style = Prefs.s(c, "style", "glass")
        theme = Prefs.s(c, "theme", "system")
        accent = Prefs.i(c, "accent", 0)
        bn = Prefs.s(c, "lang", "en") == "bn"
    }
}

object L {
    fun t(en: String, bn: String): String = if (UiState.bn) bn else en
}

fun fmtBytes(b: Long): String {
    if (b < 1024) return "$b B"
    val u = arrayOf("KB", "MB", "GB", "TB")
    var v = b.toDouble()
    var i = -1
    while (v >= 1024 && i < 3) { v /= 1024; i++ }
    val f = if (v >= 100) "%.0f %s" else if (v >= 10) "%.1f %s" else "%.2f %s"
    return String.format(Locale.US, f, v, u[i])
}

/** Short size for chart labels, e.g. "53G", "820M". */
fun fmtShort(b: Long): String {
    val g = b / 1073741824.0
    val m = b / 1048576.0
    return when {
        g >= 100 -> String.format(Locale.US, "%.0fG", g)
        g >= 1 -> String.format(Locale.US, "%.1fG", g).replace(".0G", "G")
        m >= 1 -> String.format(Locale.US, "%.0fM", m)
        b >= 1024 -> String.format(Locale.US, "%.0fK", b / 1024.0)
        else -> "0"
    }
}

/** Speed parts for a rate in bytes/second. mode: "kbs", "mbps" or "auto" (KB/s below ~1 MB/s, then Mbps). */
fun speedParts(bytesPerSec: Double, mode: String): Pair<String, String> {
    val useMbps = mode == "mbps" || (mode == "auto" && bytesPerSec >= 1_000_000.0)
    return if (useMbps) {
        val v = bytesPerSec * 8 / 1_000_000.0
        (if (v >= 10) String.format(Locale.US, "%.0f", v) else String.format(Locale.US, "%.1f", v)) to "Mbps"
    } else {
        String.format(Locale.US, "%.0f", bytesPerSec / 1024.0) to "KB/s"
    }
}

fun fmtSpeed(bytesPerSec: Double, mode: String): String {
    val (n, u) = speedParts(bytesPerSec, mode)
    return "$n $u"
}

/** Speed test result: Kbps below 1 Mbps, else Mbps. */
fun fmtMbps(mbps: Double): String =
    if (mbps < 1.0) String.format(Locale.US, "%.0f Kbps", mbps * 1000)
    else if (mbps >= 100) String.format(Locale.US, "%.0f Mbps", mbps)
    else String.format(Locale.US, "%.1f Mbps", mbps)

fun fmtMBs(mbps: Double): String = String.format(Locale.US, "%.2f MB/s", mbps / 8.0)

fun fmtDur(ms: Long): String {
    val s = ms / 1000
    return when {
        s < 60 -> "${s}s"
        s < 3600 -> "${s / 60}m ${s % 60}s"
        else -> "${s / 3600}h ${(s % 3600) / 60}m"
    }
}

/** 12-hour clock, e.g. "29 Nov, 09:48 AM". */
fun fmtTime12(ms: Long): String =
    java.text.SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(java.util.Date(ms))

fun zone(): ZoneId = ZoneId.systemDefault()

fun dayOf(ms: Long, startHour: Int): LocalDate =
    Instant.ofEpochMilli(ms).atZone(zone()).toLocalDateTime().minusHours(startHour.toLong()).toLocalDate()

fun dayRange(d: LocalDate, startHour: Int): Pair<Long, Long> {
    val s = d.atStartOfDay(zone()).plusHours(startHour.toLong()).toInstant().toEpochMilli()
    val e = d.plusDays(1).atStartOfDay(zone()).plusHours(startHour.toLong()).toInstant().toEpochMilli()
    return s to e
}
