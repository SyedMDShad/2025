package bd.shad.cam

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector

fun modeIcon(m: Mode): ImageVector = when (m) { Mode.CCTV -> Icons.Filled.Videocam; Mode.BABY -> Icons.Filled.ChildCare; Mode.DASH -> Icons.Filled.DirectionsCar }

fun modeAbout(m: Mode): String = when (m) {
    Mode.CCTV -> "Watches a room or door. Records and alerts you when something moves."
    Mode.BABY -> "Live video and sound. Alerts you when your baby cries. Talk back from your phone."
    Mode.DASH -> "Records the road in short clips that loop. Lock a clip to keep it."
}

fun modeSummary(m: Mode): String = when (m) {
    Mode.CCTV -> listOf(
        when (Prefs.cctvRecord) { 2 -> "Records all the time"; 1 -> "Records when motion is seen"; else -> "Live only, no recording" },
        if (Prefs.motionAlert) "motion alerts on" else "motion alerts off",
        "night boost " + nightWord(Prefs.cctvNight)
    ).joinToString(" · ")
    Mode.BABY -> listOf(
        when (Prefs.babyRecord) { 2 -> "Records all the time"; 1 -> "Records when there is sound"; else -> "Live only, no recording" },
        "crying alerts on",
        "night boost " + nightWord(Prefs.babyNight)
    ).joinToString(" · ")
    Mode.DASH -> listOf(
        "${Prefs.dashSegMin} min clips",
        if (Prefs.dashAutoRec) "records as soon as it starts" else "record by hand",
        if (Prefs.dashSpeed) "speed on video" else "no speed",
        "loop limit ${Prefs.limitGb} GB"
    ).joinToString(" · ")
}

fun nightWord(v: Int) = when (v) { 0 -> "off"; 2 -> "always"; else -> "auto" }
