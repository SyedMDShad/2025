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
    fun load(c: Context) {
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

/** Speed parts for a rate in bytes/second. Only two modes: "kbs" (KB/s) and "mbps" (Mbps). */
fun speedParts(bytesPerSec: Double, mbps: Boolean): Pair<String, String> {
    return if (mbps) {
        val v = bytesPerSec * 8 / 1_000_000.0
        (if (v >= 10) String.format(Locale.US, "%.0f", v) else String.format(Locale.US, "%.1f", v)) to "Mbps"
    } else {
        String.format(Locale.US, "%.0f", bytesPerSec / 1024.0) to "KB/s"
    }
}

fun fmtSpeed(bytesPerSec: Double, mbps: Boolean): String {
    val (n, u) = speedParts(bytesPerSec, mbps)
    return "$n $u"
}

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
