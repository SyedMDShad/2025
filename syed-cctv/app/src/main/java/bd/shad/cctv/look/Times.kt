package bd.shad.cctv

import bd.shad.look.Shown

/** 18:10 or 6:10 PM */
internal val HM = Shown("HH:mm", "h:mm a")

internal val HMS = Shown("HH:mm:ss", "h:mm:ss a")

/** Only the hour: 18:00 or 6 PM */
internal val HOUR = Shown("HH:00", "h a")

/** Tue 8 Dec 2026 */
internal val DAY = Shown("EEE d MMM yyyy", "EEE d MMM yyyy")

/** 8 Dec 2026 */
internal val DATE = Shown("d MMM yyyy", "d MMM yyyy")

/** 8 Dec */
internal val DATE_SHORT = Shown("d MMM", "d MMM")

/** "55 min", "1 h 10 m" */
internal fun lengthShort(min: Long) = when { min < 60 -> "$min min"; min % 60 == 0L -> "${min / 60} h"; else -> "${min / 60} h ${min % 60} m" }

/** "55 min", "3 h 25 min" */
internal fun lengthLong(min: Long) = when { min < 60 -> "$min min"; min % 60 == 0L -> "${min / 60} h"; else -> "${min / 60} h ${min % 60} min" }

/** To stands before From and the clip would run more than half a day into the next one: most likely a slip. */
internal fun overDay(a: java.time.LocalDateTime, b: java.time.LocalDateTime) = a.toLocalDate() != b.toLocalDate() && minutes(a, b) > 12 * 60

internal fun minutes(a: java.time.LocalDateTime, b: java.time.LocalDateTime) = java.time.Duration.between(a, b).toMinutes()
