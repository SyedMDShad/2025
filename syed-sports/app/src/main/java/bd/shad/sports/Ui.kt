package bd.shad.sports

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/* ---------------- time text ---------------- */

private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.US)

fun localDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
fun clockText(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(timeFmt)

fun dayText(d: LocalDate): String {
    val t = LocalDate.now()
    return when (d) {
        t -> "Today"
        t.minusDays(1) -> "Yesterday"
        t.plusDays(1) -> "Tomorrow"
        else -> d.format(dayFmt)
    }
}

fun whenText(ms: Long): String {
    if (ms <= 0) return ""
    val d = localDate(ms)
    return dayText(d) + ", " + clockText(ms)
}

/* ---------------- logos ---------------- */

@Composable
fun TeamLogo(url: String, name: String, size: Dp = 30.dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        LetterBubble(name, MaterialTheme.colorScheme.primary, size = size)
        if (url.isNotBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(url).crossfade(true).build(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(size).clip(CircleShape).background(if (isDark()) Color(0xFFF3F6FF) else Color.White).padding(size * 0.1f)
            )
        }
    }
}

/* ---------------- live badge ---------------- */

@Composable
fun LiveDot(size: Dp = 8.dp) {
    val t = rememberInfiniteTransition(label = "live")
    val a by t.animateFloat(1f, 0.25f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "a")
    Box(Modifier.size(size).alpha(a).clip(CircleShape).background(LiveRed))
}

@Composable
fun StatusPill(m: Match) {
    val shape = RoundedCornerShape(50)
    when {
        m.live -> Row(
            Modifier.clip(shape).background(LiveRed.copy(alpha = 0.14f)).padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiveDot()
            Spacer(Modifier.width(6.dp))
            Text(if (m.sport == Sport.FOOTBALL) m.status.ifBlank { "LIVE" } else "LIVE", color = LiveRed,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
        }
        m.finished -> Text(m.status.ifBlank { "Result" }, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            modifier = Modifier.clip(shape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)).padding(horizontal = 9.dp, vertical = 4.dp))
        else -> Text(
            if (m.status.isNotBlank()) m.status else if (localDate(m.start) == LocalDate.now()) clockText(m.start) else whenText(m.start),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary, maxLines = 1,
            modifier = Modifier.clip(shape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)).padding(horizontal = 9.dp, vertical = 4.dp))
    }
}

/* ---------------- match card ---------------- */

@Composable
private fun SideRow(s: Side, m: Match, fav: Boolean) {
    val lost = m.finished && !s.winner && (m.first.winner || m.second.winner)
    val c = MaterialTheme.colorScheme.onSurface.copy(alpha = if (lost) 0.55f else 1f)
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        TeamLogo(s.logo, s.name, 30.dp)
        Spacer(Modifier.width(12.dp))
        Text(s.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (s.winner) FontWeight.Bold else FontWeight.SemiBold),
            color = c, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (fav) Icon(Icons.Filled.Star, "Favourite", tint = Sky, modifier = Modifier.padding(horizontal = 4.dp).size(16.dp))
        if (!m.upcoming || s.score.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            val big = m.sport == Sport.FOOTBALL
            Text(
                if (big) s.score.ifBlank { "-" } else s.score,
                style = if (big) MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold)
                else MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = c, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End,
                modifier = Modifier.widthIn(max = if (big) 60.dp else 170.dp)
            )
        }
    }
}

@Composable
fun MatchCard(m: Match, onClick: () -> Unit, showLeague: Boolean = false, modifier: Modifier = Modifier) {
    val favFirst = Store.favourites.any { f -> f.sport == m.sport && f.matches(m.first) }
    val favSecond = Store.favourites.any { f -> f.sport == m.sport && f.matches(m.second) }
    GlassCard(modifier.padding(bottom = 10.dp), padding = 16.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val top = listOf(if (showLeague) m.leagueName else "", m.title.substringBefore(",")).filter { it.isNotBlank() }.distinct().joinToString(" · ")
            Text(top.ifBlank { if (m.sport == Sport.CRICKET) "Cricket" else "Football" }, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            StatusPill(m)
        }
        Spacer(Modifier.height(8.dp))
        SideRow(m.first, m, favFirst)
        SideRow(m.second, m, favSecond)
        if (m.detail.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(m.detail, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (m.live) LiveRed else MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/* ---------------- date strip ---------------- */

@Composable
fun DateStrip(selected: LocalDate, onPick: (LocalDate) -> Unit, back: Int = 7, ahead: Int = 14) {
    val today = LocalDate.now()
    val days = remember(today) { (-back..ahead).map { today.plusDays(it.toLong()) } }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (back - 2).coerceAtLeast(0))
    LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 2.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        items(days, key = { it.toEpochDay() }) { d ->
            val sel = d == selected
            val shape = RoundedCornerShape(18.dp)
            Column(
                Modifier.width(62.dp).clip(shape)
                    .background(if (sel) AccentBrush else SolidColor(Glass.strongFill()))
                    .border(1.dp, if (sel) SolidColor(Color.Transparent) else Glass.edge(), shape)
                    .clickable { onPick(d) }.semantics { contentDescription = "Day " + dayText(d) }
                    .padding(vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val top = when (d) { today -> "Today"; today.minusDays(1) -> "Yest."; today.plusDays(1) -> "Tmrw"; else -> d.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() } }
                Text(top, style = MaterialTheme.typography.labelSmall, color = if (sel) OnAccent else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text(d.dayOfMonth.toString(), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = if (sel) OnAccent else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/* ---------------- loading and errors ---------------- */

@Composable
fun Loading(text: String = "Loading scores") {
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
        Spacer(Modifier.height(12.dp))
        SmallNote(text)
    }
}

@Composable
fun ErrorCard(onRetry: () -> Unit, text: String = "Could not load. Check the internet and try again.") {
    EmptyCard(Icons.Filled.CloudOff, "No connection", text, "Try again", onRetry)
}

@Composable
fun StaleNote(stale: Boolean) {
    if (stale) SmallNote("Offline: showing the last saved scores.", Modifier.padding(start = 6.dp, bottom = 8.dp), color = LiveRed)
}

@Composable
fun SegmentTabs(items: List<String>, selected: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Row(modifier.fillMaxWidth().clip(shape).background(Glass.fill()).border(1.dp, Glass.edge(), shape).padding(4.dp)) {
        items.forEachIndexed { i, t ->
            val sel = i == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                    .background(if (sel) AccentBrushH else SolidColor(Color.Transparent))
                    .clickable { onPick(i) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(t, style = MaterialTheme.typography.labelLarge, color = if (sel) OnAccent else MaterialTheme.colorScheme.onSurface, maxLines = 1)
            }
        }
    }
}

@Composable
fun KeyValue(k: String, v: String) {
    if (v.isBlank()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(k, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(96.dp))
        Text(v, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
    }
}

/** A narrow cell for score tables. */
@Composable
fun RowScope.Cell(text: String, w: Dp, bold: Boolean = false, color: Color = Color.Unspecified, start: Boolean = false) {
    Text(text, modifier = Modifier.width(w), textAlign = if (start) TextAlign.Start else TextAlign.End, maxLines = 1,
        style = MaterialTheme.typography.bodySmall.copy(fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontSize = 13.sp),
        color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color)
}

/** A plain tap target for small text links. */
fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick)
