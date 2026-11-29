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

/** Returns (number, unit) for a speed given in bytes per second. */
fun speedParts(bytesPerSec: Double, bits: Boolean): Pair<String, String> {
    var v = if (bits) bytesPerSec * 8 else bytesPerSec
    val base = if (bits) 1000.0 else 1024.0
    val units = if (bits) arrayOf("bps", "Kbps", "Mbps", "Gbps") else arrayOf("B/s", "KB/s", "MB/s", "GB/s")
    var i = 0
    if (!bits && v < 1024) { // show 0..1023 B/s as KB/s so it stays calm
        return String.format(Locale.US, "%.0f", v / 1024.0) to "KB/s"
    }
    while (v >= base && i < 3) { v /= base; i++ }
    val s = if (v >= 10) String.format(Locale.US, "%.0f", v) else String.format(Locale.US, "%.1f", v)
    return s to units[i]
}

fun fmtSpeed(bytesPerSec: Double, bits: Boolean): String {
    val (n, u) = speedParts(bytesPerSec, bits)
    return "$n $u"
}

fun zone(): ZoneId = ZoneId.systemDefault()

fun dayOf(ms: Long, startHour: Int): LocalDate =
    Instant.ofEpochMilli(ms).atZone(zone()).toLocalDateTime().minusHours(startHour.toLong()).toLocalDate()

fun dayRange(d: LocalDate, startHour: Int): Pair<Long, Long> {
    val s = d.atStartOfDay(zone()).plusHours(startHour.toLong()).toInstant().toEpochMilli()
    val e = d.plusDays(1).atStartOfDay(zone()).plusHours(startHour.toLong()).toInstant().toEpochMilli()
    return s to e
}
