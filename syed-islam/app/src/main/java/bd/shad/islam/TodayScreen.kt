package bd.shad.islam

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
fun placeNow(s: Settings): LocalDateTime = LocalDateTime.now(if (s.place != null || s.inBangladesh()) Dhaka else ZoneId.systemDefault())

@Composable
fun rememberNow(s: Settings): LocalDateTime {
    var now by remember { mutableStateOf(placeNow(s)) }
    LaunchedEffect(s.placeId, s.autoLoc) {
        while (true) { now = placeNow(s); delay(15_000) }
    }
    return now
}

fun leftText(min: Int): String {
    val h = min / 60; val m = min % 60
    if (Lang.bn) return num(when { h == 0 -> "$m মিনিট বাকি"; m == 0 -> "$h ঘণ্টা বাকি"; else -> "$h ঘণ্টা $m মিনিট বাকি" })
    return when { h == 0 -> "in $m min"; m == 0 -> "in $h h"; else -> "in $h h $m min" }
}

@Composable
fun TodayScreen() {
    val app = LocalApp.current
    val s = app.settings
    val now = rememberNow(s)
    val today = now.toLocalDate()
    val times = remember(today, s.placeId, s.myLat, s.myLon, s.autoLoc) { PrayerCalc.forPlace(today, s) }
    val tomorrow = remember(today, s.placeId, s.myLat, s.myLon, s.autoLoc) { PrayerCalc.forPlace(today.plusDays(1), s) }
    val next = nextPrayer(now, times, tomorrow)
    val hijri = HijriCal.of(today, s.hijriAdjust)
    val nowMin = now.hour * 60 + now.minute
    val current = times.minutes.indices.lastOrNull { times.minutes[it] <= nowMin && it != 1 }

    Page {
        item {
            // Small header: the date and Hijri date, no greeting, so the times sit near the top.
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(fmtDate(today, "EEEE, d MMMM"), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                    Text(hijri.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                GlassCircleButton(Icons.Filled.Settings, tr("Settings"), { app.nav.go(Route.SettingsPage) })
            }
        }
        app.update.newRelease?.let { rel ->
            item {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                val scope = rememberCoroutineScope()
                GlassCard(Modifier.padding(bottom = 12.dp), strong = true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Bubble(Icons.Filled.SystemUpdate, size = 40.dp, filled = true)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tr("A new version is ready"), style = MaterialTheme.typography.titleMedium)
                            SmallNote(num("%.1f".format(rel.size / 1048576.0)) + " MB · " + tr("Your data stays."))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val p = app.update.progress
                    if (p >= 0f) androidx.compose.material3.LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
                    else PrimaryButton("Update now", { app.update.install(ctx, scope) }, icon = Icons.Filled.Download)
                    if (app.update.msg.isNotBlank()) SmallNote(app.update.msg, Modifier.padding(top = 8.dp))
                }
            }
        }
        item {
            val shape = RoundedCornerShape(24.dp)
            Row(Modifier.fillMaxWidth().clip(shape).background(AccentBrush).padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (next.index == 1) tr("Sunrise") else tr("Next") + ": " + tr(next.name), color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelLarge)
                    Text(fmtTime(next.atMin, s.use24h), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text(leftText(next.minutesLeft) + if (next.tomorrow) " (" + tr("tomorrow") + ")" else "", color = Champagne,
                        style = MaterialTheme.typography.labelLarge)
                }
                Row(
                    Modifier.widthIn(max = 150.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f))
                        .clickable { app.nav.go(Route.SettingsPage) }.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(if (s.autoLoc) Icons.Filled.MyLocation else Icons.Filled.Place, null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(s.placeName(), color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        item { AutoSilentCard() }
        item {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MiniStat("Sehri ends", fmtTime(times.fajr, s.use24h), Icons.Filled.Bedtime, Modifier.weight(1f))
                MiniStat("Iftar", fmtTime(times.maghrib, s.use24h), Icons.Filled.WbTwilight, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            AskBar { app.nav.go(Route.Ask()) }
        }
        item { SectionLabel("Prayer times today") }
        items(PrayerNames.size) { i ->
            val on = i == current
            GroupRow(first = i == 0, last = i == PrayerNames.lastIndex) {
                Bubble(prayerIcon(i), size = 38.dp, filled = on)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr(PrayerNames[i]), style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Medium))
                    if (on) SmallNote("Now", color = MaterialTheme.colorScheme.primary)
                    else if (i == 1) SmallNote("Fajr time ends")
                }
                Text(fmtTime(times.minutes[i], s.use24h), style = MaterialTheme.typography.titleMedium,
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.width(12.dp))
                PrayedMark(today, i)
            }
        }
        item {
            SmallNote(tr(if (s.asrShafi) "Shafi Asr" else "Hanafi Asr") + ", " + tr("Karachi method (18°). Tap the circle when you have prayed. Keep a few minutes of margin for sehri and iftar."),
                Modifier.padding(top = 8.dp, start = 6.dp))
        }
        item {
            SectionLabel("Other times today")
            val extra = remember(times) { extraTimes(times) }
            GlassCard {
                extra.forEachIndexed { k, e ->
                    if (k > 0) SoftDivider(Modifier.padding(vertical = 8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tr(e.name), style = MaterialTheme.typography.titleSmall)
                            SmallNote(tr(e.note))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(fmtShort(e.from, s.use24h) + "–" + fmtShort(e.to, s.use24h), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(8.dp))
                SmallNote("All approximate. Leave a few minutes of margin.")
            }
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
                            Text(surahName(su), style = MaterialTheme.typography.titleMedium)
                            SmallNote(if (Lang.bn) num("আয়াত ${s.lastAyah.coerceAtLeast(1)} / ${su.count}") else "Ayah ${s.lastAyah.coerceAtLeast(1)} of ${su.count}")
                        }
                        Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                val (qs, qa) = remember(today) { Quran.ofTheDay(today.toEpochDay()) }
                SectionLabel("Ayah of the day")
                GlassCard(onClick = { app.nav.go(Route.Reader(qs, qa)) }) {
                    Pill(surahName(Quran.surah(qs)) + " " + num("$qs:$qa"))
                    Spacer(Modifier.height(12.dp))
                    ArabicText(Quran.arabic(qs, qa), 24, quran = true)
                    if (s.showPron) PronText(Quran.pron(qs, qa), s.textSize + 2)
                    Spacer(Modifier.height(8.dp))
                    if (s.showBangla) BodyText(Quran.bangla(qs, qa), 15)
                    if (s.showEnglish) { Spacer(Modifier.height(6.dp)); BodyText(Quran.english(qs, qa), 14, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
        item {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val v = Library.version
            var hod by remember { mutableStateOf<EncItem?>(null) }
            LaunchedEffect(today, v) { hod = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { Enc.ofTheDay(ctx, today.toEpochDay()) }.getOrNull() } }
            val h = hod
            if (h != null) {
                SectionLabel("Hadith of the day")
                GlassCard(onClick = { app.nav.go(Route.EncOne(h.id)) }) {
                    if (h.grade.isNotBlank()) Pill(h.grade)
                    Spacer(Modifier.height(10.dp))
                    Text(h.bn, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp), maxLines = 7, overflow = TextOverflow.Ellipsis)
                    if (h.attribution.isNotBlank()) { Spacer(Modifier.height(8.dp)); SmallNote(h.attribution) }
                    Spacer(Modifier.height(6.dp))
                    SmallNote("Tap for the explanation · HadeethEnc.com")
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
                QuickTile("Tasbih", Icons.Filled.TouchApp, Modifier.weight(1f)) { app.nav.go(Route.Tasbih) }
                QuickTile("Qibla", Icons.Filled.Explore, Modifier.weight(1f)) { app.nav.go(Route.Qibla) }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickTile("Prayer tracker", Icons.Filled.TaskAlt, Modifier.weight(1f)) { app.nav.go(Route.Tracker) }
                QuickTile("Prayer alerts", Icons.Filled.NotificationsActive, Modifier.weight(1f)) { app.nav.go(Route.Alerts) }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickTile("Ramadan", Icons.Filled.NightsStay, Modifier.weight(1f)) { app.nav.tab = 3 }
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
            SmallNote(tr(label))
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
            Text(tr(label), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Looks like a search box; opens the question page, where Quran, hadith and fatwa answers are searched together. */
@Composable
fun AskBar(hint: String = "Ask any Islamic question", icon: ImageVector = Icons.Filled.QuestionAnswer, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(shape).background(Glass.strongFill())
            .border(1.dp, Glass.edge(), shape).clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(tr(hint), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
    }
}
