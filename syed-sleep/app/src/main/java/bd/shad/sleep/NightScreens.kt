package bd.shad.sleep

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File
import java.util.Calendar
import kotlin.math.roundToInt

// ---------------- One night

@Composable
fun NightScreen(s: AppState, n: Night, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var askDelete by remember { mutableStateOf(false) }
    var askClip by remember { mutableStateOf<Clip?>(null) }
    val goalMs = s.goalMin * 60_000L
    val frac = n.duration.toFloat() / goalMs

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        PageHeader("Night of ${Fmt.shortDay(n.nightOf)}", if (n.manual) "Added by hand" else Fmt.date(n.start), onBack)

        GlassCard(strong = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GoalRing(frac, size = 92.dp, stroke = 10.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${(frac * 100).roundToInt().coerceAtMost(999)}%", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text("of goal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text("Slept", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Fmt.dur(n.duration), style = MaterialTheme.typography.displaySmall)
                    Text(if (n.duration >= goalMs) "Goal reached" else "${Fmt.dur(goalMs - n.duration)} short of your goal",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(16.dp)); SoftDivider(); Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                TimeBlock(Icons.Filled.Bedtime, "Went to bed", n.start, Modifier.weight(1f))
                TimeBlock(Icons.Filled.WbSunny, "Woke up", n.end, Modifier.weight(1f))
            }
            Spacer(Modifier.height(14.dp))
            GhostButton("Change times", { s.edit = EditTarget(n.id, n.start, n.end) }, icon = Icons.Filled.Edit)
        }

        SectionLabel("Snoring")
        GlassCard {
            if (!n.listened) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bubble(Icons.Filled.MicOff, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    SmallNote(if (n.manual) "This night was added by hand, so there is no snoring record." else "Snore recording was off this night.")
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatPill(n.snores.toString(), if (n.snores == 1) "snore" else "snores", Modifier.weight(1f), Ember)
                    StatPill(Fmt.dur(n.snoreMs), "snoring", Modifier.weight(1f), Ember)
                    val share = if (n.duration > 0) (n.snoreMs * 100f / n.duration).coerceAtMost(100f) else 0f
                    StatPill(if (share in 0.01f..0.99f) "<1%" else "${share.roundToInt()}%", "of the night", Modifier.weight(1f), Ember)
                }
                Spacer(Modifier.height(18.dp))
                NightTimeline(n)
                if (n.problem.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    SmallNote(n.problem, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        if (n.listened) {
            SectionLabel(if (n.clips.isEmpty()) "Recordings" else "Recordings · ${n.clips.size}")
            if (n.clips.isEmpty()) {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Bubble(Icons.Filled.CheckCircle)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("No snoring heard", style = MaterialTheme.typography.titleMedium)
                            SmallNote("Nothing was saved this night.")
                        }
                    }
                }
            } else {
                val err = s.player.error
                if (err.isNotBlank()) SmallNote(err, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(bottom = 8.dp, start = 6.dp))
                n.clips.sortedBy { it.at }.forEachIndexed { i, c ->
                    ClipRow(s, c, first = i == 0, last = i == n.clips.size - 1,
                        onPlay = { s.player.toggle(File(s.store.clipDir, c.file), scope) }, onDelete = { askClip = c })
                }
                SmallNote("Recordings stay on this phone until you delete them.", modifier = Modifier.padding(top = 10.dp, start = 6.dp))
            }
        }

        Spacer(Modifier.height(22.dp))
        TextLink("Delete this night", MaterialTheme.colorScheme.error) { askDelete = true }
        Spacer(Modifier.navigationBarsPadding().height(24.dp))
    }

    if (askDelete) {
        GlassDialog(onDismiss = { askDelete = false }) {
            Text("Delete this night?", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            SmallNote("The night of ${Fmt.shortDay(n.nightOf)}" + (if (n.clips.isNotEmpty()) " and its ${Fmt.plural(n.clips.size, "recording")}" else "") +
                " will be removed from this phone. This can't be undone.")
            Spacer(Modifier.height(18.dp))
            DangerButton("Delete night") { askDelete = false; s.player.stop(); s.store.delete(n.id); s.refresh(); onBack() }
            Spacer(Modifier.height(10.dp))
            GhostButton("Keep it", { askDelete = false })
        }
    }
    askClip?.let { c ->
        GlassDialog(onDismiss = { askClip = null }) {
            Text("Delete this recording?", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            SmallNote("The ${Fmt.time(c.at)} recording will be removed. The night's snore count stays the same.")
            Spacer(Modifier.height(18.dp))
            DangerButton("Delete recording") { askClip = null; s.player.stop(); s.store.deleteClip(n.id, c); s.refresh() }
            Spacer(Modifier.height(10.dp))
            GhostButton("Keep it", { askClip = null })
        }
    }
}

@Composable
fun DangerButton(text: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(Modifier.fillMaxWidth().height(54.dp).clip(shape).background(MaterialTheme.colorScheme.error).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onError, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun TimeBlock(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, at: Long, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(Fmt.time(at), style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun ClipRow(s: AppState, c: Clip, first: Boolean, last: Boolean, onPlay: () -> Unit, onDelete: () -> Unit) {
    val playing = s.player.playing == c.file
    GroupRow(first, last) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(if (playing) AccentBrush else Brush.linearGradient(listOf(Ember.copy(alpha = 0.16f), Ember.copy(alpha = 0.16f))))
                .clickable(onClick = onPlay).semantics { contentDescription = (if (playing) "Pause " else "Play ") + Fmt.time(c.at) },
            contentAlignment = Alignment.Center
        ) {
            Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null,
                tint = if (playing) androidx.compose.ui.graphics.Color(0xFF2E1604) else Ember, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(Fmt.time(c.at), style = MaterialTheme.typography.titleMedium)
            Text("${Fmt.plural(c.snores, "snore")} · ${Fmt.clipLen(c.ms)}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (playing) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { s.player.progress }, modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = Apricot, trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), drawStopIndicator = {})
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Filled.DeleteOutline, "Delete recording at ${Fmt.time(c.at)}", tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onDelete).padding(9.dp))
    }
}

// ---------------- History

@Composable
fun HistoryScreen(s: AppState, nights: List<Night>) {
    val done = nights.filter { !it.active }
    val goalMs = s.goalMin * 60_000L
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp)) {
        item {
            LargeTitle("History", subtitle = if (done.isEmpty()) "Your nights" else Fmt.plural(done.size, "night") + " saved") {
                GlassCircleButton(Icons.Filled.Add, "Add a past night", {
                    // Start on the latest evening that has no night saved yet (11 PM to 7 AM).
                    val now = System.currentTimeMillis()
                    var pick = 0L
                    for (back in 1..90) {
                        val y = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -back); set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
                        if (y + 8 * 3600_000L < now && done.none { it.start < y + 8 * 3600_000L && it.end > y }) { pick = y; break }
                    }
                    if (pick == 0L) pick = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1); set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
                    s.edit = EditTarget(0, pick, pick + 8 * 3600_000L)
                })
            }
        }
        if (done.isEmpty()) {
            item {
                GlassCard {
                    Bubble(Icons.Filled.CalendarMonth)
                    Spacer(Modifier.height(12.dp))
                    Text("No nights yet", style = MaterialTheme.typography.titleLarge)
                    SmallNote("Tap Start sleep on the Tonight tab when you go to bed. To add a night you already slept, tap +.")
                }
            }
        }
        val months = done.groupBy { Fmt.month(it.nightOf) }
        months.forEach { (month, list) ->
            item(key = "m$month") { SectionLabel(month) }
            items(list.size, key = { list[it].id }) { i ->
                val n = list[i]
                GroupRow(first = i == 0, last = i == list.size - 1, onClick = { s.openNight = n.id }) {
                    Column(Modifier.width(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Fmt.weekday(n.nightOf).uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary)
                        Text(Fmt.dayNum(n.nightOf), style = MaterialTheme.typography.headlineSmall)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(Fmt.dur(n.duration), style = MaterialTheme.typography.titleMedium)
                        Text("${Fmt.time(n.start)} – ${Fmt.time(n.end)}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))) {
                            Box(Modifier.fillMaxWidth((n.duration.toFloat() / goalMs).coerceIn(0.02f, 1f)).fillMaxHeight().background(AccentBrushH))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    if (n.listened) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(n.snores.toString(), style = MaterialTheme.typography.titleMedium, color = Ember)
                            Text("snores", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else Icon(Icons.Filled.MicOff, "Not recorded", tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                    Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
        item { TabBarSpace() }
    }
}

// ---------------- Trends

@Composable
fun TrendsScreen(s: AppState, nights: List<Night>) {
    var range by remember { mutableIntStateOf(7) }
    val days = lastDays(nights, range)
    val slept = days.filter { it.second.isNotEmpty() }
    val goalMs = s.goalMin * 60_000L

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        LargeTitle("Trends", subtitle = "Your sleep")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassChip("7 days", range == 7, { range = 7 })
            GlassChip("30 days", range == 30, { range = 30 })
        }
        Spacer(Modifier.height(16.dp))
        if (slept.isEmpty()) {
            GlassCard {
                Bubble(Icons.Filled.Insights)
                Spacer(Modifier.height(12.dp))
                Text("Not enough nights yet", style = MaterialTheme.typography.titleLarge)
                SmallNote("Your averages and charts appear here after your first night.")
            }
            TabBarSpace(); return@Column
        }
        val totals = slept.map { it.second.sumOf { n -> n.duration } }
        val main = slept.map { it.second.maxBy { n -> n.duration } }
        val avg = totals.average().toLong()
        val reached = totals.count { it >= goalMs }
        fun avgClock(times: List<Long>): String {
            // Times around midnight: count minutes from noon so 11 PM and 1 AM average to midnight.
            val mins = times.map { t -> val c = Calendar.getInstance().apply { timeInMillis = t }; (c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) + 720) % 1440 }
            return Fmt.minutesOfDay(((mins.average().roundToInt()) + 720) % 1440)
        }
        GlassCard(strong = true) {
            Row {
                BigStat("Average sleep", Fmt.dur(avg), Modifier.weight(1f))
                BigStat("Reached goal", "$reached of ${slept.size}", Modifier.weight(1f))
            }
            Spacer(Modifier.height(14.dp)); SoftDivider(); Spacer(Modifier.height(14.dp))
            Row {
                BigStat("Usual bedtime", avgClock(main.map { it.start }), Modifier.weight(1f))
                BigStat("Usual wake time", avgClock(main.map { it.end }), Modifier.weight(1f))
            }
        }

        SectionLabel("Hours slept")
        GlassCard {
            DayBars(days.map { (d, ns) -> d to ns.sumOf { it.duration } / 3600_000f }, s.goalMin / 60f, AccentBrush,
                labelEvery = if (range > 7) 5 else 1, valueText = { "%.1f".format(it) }, desc = "Hours slept each night")
            Spacer(Modifier.height(10.dp))
            SmallNote("The dashed line is your ${Fmt.durLong(goalMs)} goal.")
        }

        SectionLabel("Bedtime and wake time")
        GlassCard {
            WindowChart(days.map { (d, ns) -> d to ns.maxByOrNull { it.duration } })
            Spacer(Modifier.height(10.dp))
            val spread = run {
                val mins = main.map { val c = Calendar.getInstance().apply { timeInMillis = it.start }; (c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) + 720) % 1440 }
                (mins.maxOrNull() ?: 0) - (mins.minOrNull() ?: 0)
            }
            SmallNote(if (main.size < 2) "Each bar runs from bedtime (top) to wake time (bottom)."
                else "Your bedtime moved by up to ${Fmt.durLong(spread * 60_000L)} across these nights.")
        }

        val heard = slept.flatMap { it.second }.filter { it.listened }
        SectionLabel("Snoring")
        GlassCard {
            if (heard.isEmpty()) SmallNote("No nights with snore recording in this range.")
            else {
                Row {
                    BigStat("Snores a night", (heard.sumOf { it.snores } / heard.size).toString(), Modifier.weight(1f))
                    BigStat("Snoring a night", Fmt.dur(heard.sumOf { it.snoreMs } / heard.size), Modifier.weight(1f))
                }
                Spacer(Modifier.height(16.dp))
                DayBars(days.map { (d, ns) -> d to ns.filter { it.listened }.sumOf { it.snores }.toFloat() }, null, SnoreBrush,
                    height = 110.dp, labelEvery = if (range > 7) 5 else 1, valueText = { it.roundToInt().toString() }, desc = "Snores each night")
            }
        }
        TabBarSpace()
    }
}

@Composable
private fun BigStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
