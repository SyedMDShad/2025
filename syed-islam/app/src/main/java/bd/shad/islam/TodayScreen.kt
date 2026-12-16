package bd.shad.islam

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Local time of the chosen place: Bangladesh time for the listed places, the phone's zone for "My location". */
fun placeNow(s: Settings): LocalDateTime = LocalDateTime.now(if (s.place != null) Dhaka else ZoneId.systemDefault())

@Composable
fun rememberNow(s: Settings): LocalDateTime {
    var now by remember { mutableStateOf(placeNow(s)) }
    LaunchedEffect(s.placeId) {
        while (true) { now = placeNow(s); delay(15_000) }
    }
    return now
}

fun leftText(min: Int): String {
    val h = min / 60; val m = min % 60
    return when { h == 0 -> "in $m min"; m == 0 -> "in $h h"; else -> "in $h h $m min" }
}

@Composable
fun TodayScreen() {
    val app = LocalApp.current
    val s = app.settings
    val now = rememberNow(s)
    val today = now.toLocalDate()
    val times = remember(today, s.placeId, s.myLat, s.myLon) { PrayerCalc.forPlace(today, s) }
    val tomorrow = remember(today, s.placeId, s.myLat, s.myLon) { PrayerCalc.forPlace(today.plusDays(1), s) }
    val next = nextPrayer(now, times, tomorrow)
    val hijri = HijriCal.of(today, s.hijriAdjust)
    val nowMin = now.hour * 60 + now.minute
    val current = times.minutes.indices.lastOrNull { times.minutes[it] <= nowMin && it != 1 }

    Page {
        item {
            LargeTitle("Assalamu alaikum", today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH))) {
                GlassCircleButton(Icons.Filled.Settings, "Settings", { app.nav.go(Route.SettingsPage) })
            }
        }
        item {
            val shape = RoundedCornerShape(30.dp)
            Column(Modifier.fillMaxWidth().clip(shape).background(AccentBrush).padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.NightsStay, null, tint = Champagne, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(hijri.text, color = Color.White.copy(alpha = 0.92f), style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.height(18.dp))
                Text(if (next.index == 1) "Sunrise" else "Next: ${next.name}", color = Color.White.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.titleSmall)
                Text(fmtTime(next.atMin, s.use24h), color = Color.White, fontSize = 46.sp, fontWeight = FontWeight.Bold)
                Text(leftText(next.minutesLeft) + if (next.tomorrow) " (tomorrow)" else "", color = Champagne,
                    style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f))
                        .clickable { app.nav.go(Route.SettingsPage) }.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Place, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.placeName(), color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        item { SectionLabel("Prayer times today") }
        items(PrayerNames.size) { i ->
            val on = i == current
            GroupRow(first = i == 0, last = i == PrayerNames.lastIndex) {
                Bubble(prayerIcon(i), size = 38.dp, filled = on)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(PrayerNames[i], style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Medium))
                    if (on) SmallNote("Now", color = MaterialTheme.colorScheme.primary)
                    else if (i == 1) SmallNote("Fajr time ends")
                }
                Text(fmtTime(times.minutes[i], s.use24h), style = MaterialTheme.typography.titleMedium,
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            }
        }
        item {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MiniStat("Sehri ends", fmtTime(times.fajr, s.use24h), Icons.Filled.Bedtime, Modifier.weight(1f))
                MiniStat("Iftar", fmtTime(times.maghrib, s.use24h), Icons.Filled.WbTwilight, Modifier.weight(1f))
            }
            SmallNote("Hanafi Asr, Karachi method (18°). Keep a few minutes of margin for sehri and iftar.",
                Modifier.padding(top = 8.dp, start = 6.dp))
        }
        if (Quran.ready) {
            if (s.lastSurah > 0) item {
                SectionLabel("Continue reading")
                val su = Quran.surah(s.lastSurah)
                GlassCard(onClick = { app.nav.go(Route.Reader(s.lastSurah, s.lastAyah.coerceAtLeast(1))) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Bubble(Icons.AutoMirrored.Filled.MenuBook)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(su.en, style = MaterialTheme.typography.titleMedium)
                            SmallNote("Ayah ${s.lastAyah.coerceAtLeast(1)} of ${su.count}")
                        }
                        Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                val (qs, qa) = remember(today) { Quran.ofTheDay(today.toEpochDay()) }
                SectionLabel("Ayah of the day")
                GlassCard(onClick = { app.nav.go(Route.Reader(qs, qa)) }) {
                    Pill("${Quran.surah(qs).en} $qs:$qa")
                    Spacer(Modifier.height(12.dp))
                    ArabicText(Quran.arabic(qs, qa), 24, quran = true)
                    Spacer(Modifier.height(8.dp))
                    if (s.showBangla) BodyText(Quran.bangla(qs, qa), 15)
                    if (s.showEnglish) { Spacer(Modifier.height(6.dp)); BodyText(Quran.english(qs, qa), 14, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
        item {
            SectionLabel("Quick open")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickTile("Duas", Icons.Filled.FrontHand, Modifier.weight(1f)) { app.nav.go(Route.Duas()) }
                QuickTile("99 Names", Icons.Filled.AutoAwesome, Modifier.weight(1f)) { app.nav.go(Route.Names) }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickTile("Ramadan", Icons.Filled.NightsStay, Modifier.weight(1f)) { app.nav.go(Route.Ramadan) }
                QuickTile("Zakat", Icons.Filled.Calculate, Modifier.weight(1f)) { app.nav.go(Route.Zakat) }
            }
        }
        item { TabBarSpace() }
    }
}

fun prayerIcon(i: Int): ImageVector = when (i) {
    0 -> Icons.Filled.Bedtime
    1 -> Icons.Filled.WbTwilight
    2 -> Icons.Filled.WbSunny
    3 -> Icons.Filled.LightMode
    4 -> Icons.Filled.WbTwilight
    else -> Icons.Filled.NightsStay
}

@Composable
fun MiniStat(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    GlassCard(modifier, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            SmallNote(label)
        }
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
fun QuickTile(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    GlassCard(modifier, padding = 14.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(icon, size = 36.dp)
            Spacer(Modifier.width(10.dp))
            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
