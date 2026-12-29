package bd.shad.cctv

import java.time.format.DateTimeFormatter

internal val HM = DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.US)

internal val HMS = DateTimeFormatter.ofPattern("h:mm:ss a", java.util.Locale.US)

internal val DAY = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", java.util.Locale.US)

internal val H12 = DateTimeFormatter.ofPattern("h a", java.util.Locale.US)
