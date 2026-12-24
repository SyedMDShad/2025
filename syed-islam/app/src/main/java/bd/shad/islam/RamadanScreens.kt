package bd.shad.islam

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.time.temporal.ChronoUnit

data class RItem(val h: String, val hbn: String, val en: String, val bn: String, val ref: String, val ar: String, val bnp: String)
data class RTopic(val en: String, val bn: String, val icon: String, val subEn: String, val subBn: String, val items: List<RItem>)

object RamadanData {
    private var topics: List<RTopic>? = null
    fun topics(ctx: Context): List<RTopic> = topics ?: run {
        val a = JSONObject(ctx.assets.open("learn/ramadan.json").bufferedReader().use { it.readText() }).getJSONArray("topics")
        (0 until a.length()).map { i ->
            val t = a.getJSONObject(i); val ia = t.getJSONArray("items")
            RTopic(t.getString("en"), t.getString("bn"), t.optString("icon"), t.optString("subEn"), t.optString("subBn"),
                (0 until ia.length()).map { k -> ia.getJSONObject(k).let { o ->
                    RItem(o.optString("h"), o.optString("hbn"), o.optString("en"), o.optString("bn"), o.optString("ref"), o.optString("ar"), o.optString("bnp"))
                } })
        }
    }.also { topics = it }
}

fun ramadanIcon(k: String): ImageVector = when (k) {
    "rules" -> Icons.Filled.Rule; "dua" -> Icons.Filled.FrontHand; "mosque" -> Icons.Filled.Mosque; "star" -> Icons.Filled.AutoAwesome
    "home" -> Icons.Filled.HomeWork; "give" -> Icons.Filled.VolunteerActivism; else -> Icons.Filled.Celebration
}

/** The Ramadan tab: today's sehri and iftar, the topics, and the whole month's calendar for where the phone is. */
@Composable
fun RamadanHome() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val s = app.settings
    val now = rememberNow(s)
    val today = now.toLocalDate()
    val year = HijriCal.ramadanYear(today, s.hijriAdjust)
    val start = HijriCal.start(year, 9, s.hijriAdjust)
    val len = HijriCal.monthLength(year, 9)
    val days = remember(year, s.hijriAdjust, s.myLat, s.myLon, s.autoLoc, s.placeId) {
        (0 until len).map { start.plusDays(it.toLong()) }.map { it to PrayerCalc.forPlace(it, s) }
    }
    val todayIdx = days.indexOfFirst { it.first == today }
    val todayTimes = remember(today, s.myLat, s.myLon, s.autoLoc, s.placeId) { PrayerCalc.forPlace(today, s) }
    val topics = remember { RamadanData.topics(ctx) }
    val state = rememberLazyListState()
    val nowMin = now.hour * 60 + now.minute

    Page(state) {
        item { LargeTitle(tr("Ramadan") + " " + num(year), fmtDate(start, "d MMMM yyyy").let { if (Lang.bn) "শুরু সম্ভাব্য $it" else "Begins about $it" }) }
        item {
            val shape = RoundedCornerShape(26.dp)
            Column(Modifier.fillMaxWidth().clip(shape).background(AccentBrush).padding(18.dp)) {
                val head = when {
                    todayIdx >= 0 -> if (Lang.bn) num("${todayIdx + 1} রমজান") else "Day ${todayIdx + 1} of Ramadan"
                    else -> {
                        val d = ChronoUnit.DAYS.between(today, start)
                        if (d > 0) (if (Lang.bn) num("রমজান আসতে $d দিন বাকি") else "$d days until Ramadan") else tr("Eid Mubarak")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.NightsStay, null, tint = Champagne, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(head, color = Color.White, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                }
                Spacer(Modifier.height(12.dp))
                Row {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Sehri ends"), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge)
                        Text(fmtTime(todayTimes.fajr, s.use24h), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(tr("Iftar"), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge)
                        Text(fmtTime(todayTimes.maghrib, s.use24h), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    }
                }
                val left = when {
                    nowMin < todayTimes.fajr -> tr("Sehri ends") + " " + leftText(todayTimes.fajr - nowMin)
                    nowMin < todayTimes.maghrib -> tr("Iftar") + " " + leftText(todayTimes.maghrib - nowMin)
                    else -> ""
                }
                if (left.isNotBlank()) Text(left, color = Champagne, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(10.dp))
                Row(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (s.autoLoc) Icons.Filled.MyLocation else Icons.Filled.Place, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(s.placeName(), color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        item { SectionLabel("Learn about Ramadan") }
        items(topics.chunked(2).size) { r ->
            val pair = topics.chunked(2)[r]
            Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { t ->
                    val i = topics.indexOf(t)
                    GlassCard(Modifier.weight(1f).height(108.dp), padding = 14.dp, onClick = { app.nav.go(Route.RamadanTopic(i)) }) {
                        Bubble(ramadanIcon(t.icon), size = 34.dp, filled = true)
                        Spacer(Modifier.height(8.dp))
                        Text(if (Lang.bn) t.bn else t.en, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (Lang.bn) t.subBn else t.subEn, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        item {
            SectionLabel("Sehri and iftar calendar")
            SmallNote("Times follow your location by themselves. Dates follow the Hijri setting and may move by a day after the moon is sighted. Keep a few minutes of margin.",
                Modifier.padding(start = 6.dp, bottom = 10.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                SmallNote("Fast", Modifier.width(44.dp)); SmallNote("Date", Modifier.weight(1f))
                SmallNote("Sehri ends", Modifier.width(84.dp)); SmallNote("Iftar", Modifier.width(64.dp))
            }
        }
        items(days.size) { i ->
            val (d, t) = days[i]
            val on = i == todayIdx
            GroupRow(first = i == 0, last = i == days.lastIndex) {
                Text(num(i + 1), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(44.dp))
                Text(if (on) tr("Today") else fmtDate(d, "EEE d MMM"), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Normal),
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Text(fmtShort(t.fajr, s.use24h), style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(84.dp))
                Text(fmtShort(t.maghrib, s.use24h), style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(64.dp))
            }
        }
        item {
            Spacer(Modifier.height(10.dp))
            GhostButton("Prayer times by month", { app.nav.go(Route.Month) }, icon = Icons.Filled.CalendarMonth)
            TabBarSpace()
        }
    }
}

@Composable
fun RamadanTopicScreen(index: Int) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val s = app.settings
    val t = remember { RamadanData.topics(ctx)[index] }
    Page {
        item { PageHeader(if (Lang.bn) t.bn else t.en, if (Lang.bn) t.subBn else t.subEn, app.nav::back) }
        item { SummaryNote("ramadan") }
        items(t.items.size) { i ->
            val it = t.items[i]
            GlassCard(Modifier.padding(bottom = 12.dp), padding = 16.dp) {
                Text(if (Lang.bn) it.hbn else it.h, style = MaterialTheme.typography.titleMedium)
                if (it.ar.isNotBlank()) { Spacer(Modifier.height(10.dp)); ArabicText(it.ar, s.arabicSize - 4) }
                if (s.showPron) PronText(it.bnp, s.textSize + 1)
                Spacer(Modifier.height(8.dp))
                BodyText(if (Lang.bn) it.bn.ifBlank { it.en } else it.en, s.textSize)
                if (it.ar.isNotBlank() && it.ref.isNotBlank()) DuaMeaning(Dua(it.h, it.ar, emptyList(), "", "", it.ref, ""))
                if (it.ref.isNotBlank()) { Spacer(Modifier.height(10.dp)); Pill(refText(it.ref)) }
            }
        }
        item { SmallNote("Hanafi school. For a special case, ask a local mufti.", Modifier.padding(start = 6.dp)); PageSpace() }
    }
}
