package bd.shad.cam

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Fmt {
    fun size(bytes: Long): String = when {
        bytes >= 1L shl 30 -> String.format(Locale.US, "%.1f GB", bytes / (1L shl 30).toDouble())
        bytes >= 1L shl 20 -> String.format(Locale.US, "%.0f MB", bytes / (1L shl 20).toDouble())
        bytes >= 1L shl 10 -> String.format(Locale.US, "%.0f KB", bytes / (1L shl 10).toDouble())
        else -> "$bytes B"
    }

    fun duration(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec) else String.format(Locale.US, "%d:%02d", m, sec)
    }

    fun clock(t: Long): String = SimpleDateFormat(if (bd.shad.look.Clock.h24) "HH:mm" else "h:mm a", Locale.US).format(Date(t))
    fun clockSec(t: Long): String = SimpleDateFormat(if (bd.shad.look.Clock.h24) "HH:mm:ss" else "h:mm:ss a", Locale.US).format(Date(t))
    fun day(t: Long): String = SimpleDateFormat("EEE d MMM yyyy", Locale.US).format(Date(t))
    fun stamp(t: Long): String = SimpleDateFormat("d MMM yyyy  HH:mm:ss", Locale.US).format(Date(t))
    fun fileStamp(t: Long): String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(t))

    fun ago(t: Long, now: Long = System.currentTimeMillis()): String {
        val d = (now - t) / 1000
        return when {
            d < 10 -> "just now"
            d < 60 -> "${d}s ago"
            d < 3600 -> "${d / 60} min ago"
            d < 86400 -> "${d / 3600} h ago"
            else -> day(t)
        }
    }
}
