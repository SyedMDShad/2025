package bd.shad.sleep

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import java.util.Calendar

/** Midnight of the day a time falls on. */
fun dayKey(ms: Long): Long = Calendar.getInstance().apply {
    timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** The last [count] evenings, oldest first, each with the nights that belong to it. */
fun lastDays(nights: List<Night>, count: Int): List<Pair<Long, List<Night>>> {
    val today = dayKey(System.currentTimeMillis() - 12 * 3600_000L)
    val byDay = nights.filter { !it.active }.groupBy { dayKey(it.nightOf) }
    val cal = Calendar.getInstance()
    return (count - 1 downTo 0).map { back ->
        cal.timeInMillis = today; cal.add(Calendar.DAY_OF_YEAR, -back)
        val k = cal.timeInMillis
        k to (byDay[k] ?: emptyList())
    }
}

@Composable
fun StatPill(value: String, label: String, modifier: Modifier = Modifier, accent: Color = MaterialTheme.colorScheme.primary) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(accent.copy(alpha = 0.10f)).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
    }
}

@Composable
fun TonightScreen(s: AppState, nights: List<Night>, onStart: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
    val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
    val greet = when (hour) { in 4..11 -> "Good morning"; in 12..16 -> "Good afternoon"; else -> "Good evening" }
    val last = nights.firstOrNull { !it.active }
    val goalMs = s.goalMin * 60_000L

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        LargeTitle(greet, subtitle = Fmt.day(now))

        GlassCard(strong = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Bubble(Icons.Filled.NightsStay, size = 52.dp, filled = true)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Ready for bed?", style = MaterialTheme.typography.titleLarge)
                    Text(if (hour in 6..17) "Tap Start sleep when you lie down tonight. Your goal is ${Fmt.durLong(goalMs)}."
                        else "Sleep now to reach your ${Fmt.durLong(goalMs)} goal at ${Fmt.time(now + goalMs)}.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(16.dp))
            SoftDivider()
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (s.listen) Icons.Filled.Mic else Icons.Filled.MicOff, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Record snoring", style = MaterialTheme.typography.titleMedium)
                    SmallNote(when {
                        !s.listen -> "Off: only your sleep times are saved"
                        !s.mic -> "Asks for the microphone when you start"
                        else -> "Short snore clips are saved to play back"
                    })
                }
                AccentSwitch(s.listen, { s.listen = it; s.store.listen = it }, "Record snoring")
            }
            PrimaryButton("Start sleep", onStart, icon = Icons.Filled.Bedtime)
        }

        if (last != null) {
            SectionLabel("Last night")
            GlassCard(onClick = { s.openNight = last.id }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val frac = last.duration.toFloat() / goalMs
                    GoalRing(frac, size = 78.dp) {
                        Text("${(frac * 100).toInt().coerceAtMost(999)}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(Fmt.dur(last.duration), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurface)
                        Text("${Fmt.time(last.start)}  →  ${Fmt.time(last.end)}", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (last.listened) {
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatPill(last.snores.toString(), if (last.snores == 1) "snore" else "snores", Modifier.weight(1f), Ember)
                        StatPill(Fmt.dur(last.snoreMs), "snoring", Modifier.weight(1f), Ember)
                        StatPill(last.clips.size.toString(), if (last.clips.size == 1) "recording" else "recordings", Modifier.weight(1f), Ember)
                    }
                }
            }
        }

        val week = lastDays(nights, 7)
        if (week.any { it.second.isNotEmpty() }) {
            SectionLabel("This week")
            GlassCard {
                val hours = week.map { (d, ns) -> d to ns.sumOf { it.duration } / 3600_000f }
                val withSleep = hours.filter { it.second > 0 }
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text("Average", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Fmt.dur((withSleep.map { it.second }.average() * 3600_000).toLong()), style = MaterialTheme.typography.headlineSmall)
                    }
                    Text("Goal ${Fmt.durLong(goalMs)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(14.dp))
                DayBars(hours, s.goalMin / 60f, AccentBrush, valueText = { "%.1f".format(it) }, desc = "Hours slept this week")
            }
        }
        TabBarSpace()
    }
}

// ---------------- While you sleep

@Composable
fun SleepingScreen(s: AppState, night: Night, onEnd: () -> Unit, onDiscard: () -> Unit, onEndAt: (Long) -> Unit, onResume: () -> Unit) {
    val live by SleepService.live.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    val breathe = rememberInfiniteTransition(label = "breathe")
    val phase by breathe.animateFloat(0f, 1f, infiniteRepeatable(tween(4200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "phase")
    var ask by remember { mutableStateOf(false) }
    val listening = live.running && live.nightId == night.id
    val snores = if (listening) live.snores else night.snores

    Box(Modifier.fillMaxSize().background(Color(0xFF0A0705))) {
        MeshBackground(Modifier.background(Color(0xFF0A0705)))
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (listening) Honey else MaterialTheme.colorScheme.onSurfaceVariant))
                Spacer(Modifier.width(8.dp))
                Text("SLEEPING", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 2.sp),
                    color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.weight(1f))
                Text(Fmt.shortDay(now), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(36.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(Fmt.clock(now), style = MaterialTheme.typography.displayLarge.copy(fontSize = 84.sp), color = Cream)
                val ap = Fmt.ampm(now)
                if (ap.isNotEmpty()) Text(" $ap", style = MaterialTheme.typography.titleLarge, color = Sand, modifier = Modifier.padding(bottom = 16.dp))
            }
            Text("In bed since ${Fmt.time(night.start)}  ·  ${Fmt.dur(now - night.start)}", style = MaterialTheme.typography.bodyLarge, color = Sand)

            Spacer(Modifier.weight(1f))
            Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
                LevelGlow(if (listening) live.level else -90f, phase, Modifier.fillMaxSize())
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(if (night.listened) Icons.Filled.GraphicEq else Icons.Filled.Bedtime, null, tint = Honey, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.height(6.dp))
                    if (night.listened) {
                        Text(snores.toString(), style = MaterialTheme.typography.displayMedium, color = Cream,
                            modifier = Modifier.semantics { contentDescription = "Snores so far $snores" })
                        Text(if (snores == 1) "snore so far" else "snores so far", style = MaterialTheme.typography.bodyMedium, color = Sand)
                    } else {
                        Text("Sleep well", style = MaterialTheme.typography.headlineSmall, color = Cream)
                        Text("Snoring is not recorded", style = MaterialTheme.typography.bodyMedium, color = Sand)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            val status = when {
                !night.listened -> ""
                live.problem.isNotBlank() && listening -> live.problem
                listening -> "Listening for snoring"
                else -> "Starting the microphone…"
            }
            SmallNote(status, color = Sand, modifier = Modifier.padding(horizontal = 12.dp))
            Spacer(Modifier.weight(1f))
            PrimaryButton(if (s.ending) "Saving your night…" else "I'm awake", { if (!s.ending) ask = true }, icon = Icons.Filled.WbSunny, enabled = !s.ending)
            Spacer(Modifier.height(10.dp))
            SmallNote("You can lock the phone now. Keep it near your pillow, on charge if you can.",
                color = Sand.copy(alpha = 0.8f), modifier = Modifier.padding(bottom = 8.dp))
        }
    }

    if (ask) {
        GlassDialog(onDismiss = { ask = false }) {
            Text("Wake up at ${Fmt.time(System.currentTimeMillis())}?", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            SmallNote("You slept ${Fmt.durLong(System.currentTimeMillis() - night.start)}. Your night and any snore recordings are saved.")
            Spacer(Modifier.height(18.dp))
            PrimaryButton("End sleep", { ask = false; onEnd() }, icon = Icons.Filled.WbSunny)
            Spacer(Modifier.height(10.dp))
            GhostButton("Keep sleeping", { ask = false })
            Spacer(Modifier.height(6.dp))
            TextLink("Delete this night", MaterialTheme.colorScheme.error) { ask = false; onDiscard() }
        }
    }

    s.stoppedNight?.takeIf { it.id == night.id && !listening }?.let { n ->
        val at = maxOf(n.heartbeat, n.start)
        GlassDialog(onDismiss = { s.stoppedNight = null }) {
            Text("Listening stopped at ${Fmt.time(at)}", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            SmallNote("The phone closed SYED Sleep in the night, so snoring after ${Fmt.time(at)} was not recorded. " +
                "Setting Battery to Unrestricted (in Settings) stops this.")
            Spacer(Modifier.height(18.dp))
            PrimaryButton("Keep listening", { onResume() }, icon = Icons.Filled.Mic)
            Spacer(Modifier.height(10.dp))
            GhostButton("I'm awake now", { s.stoppedNight = null; onEnd() })
            Spacer(Modifier.height(6.dp))
            TextLink("I woke up at ${Fmt.time(at)}", MaterialTheme.colorScheme.primary) { s.stoppedNight = null; onEndAt(at) }
        }
    }
}

@Composable
fun TextLink(text: String, color: Color, onClick: () -> Unit) {
    Text(text, color = color, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(12.dp))
}

/** A dialog drawn as a solid glass card in the app's own colours. */
@Composable
fun GlassDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val shape = RoundedCornerShape(30.dp)
        Column(
            Modifier.padding(22.dp).fillMaxWidth().clip(shape)
                .background(if (isDark()) Color(0xFF231A12) else Color(0xFFFFFAF2))
                .border(1.dp, Glass.edge(), shape).padding(22.dp),
            content = content
        )
    }
}
