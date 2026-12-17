package bd.shad.kitchen

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

private val Presets = listOf(1, 3, 5, 10, 15, 20, 30, 45, 60)

@Composable
fun TimerScreen() {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(250) } }
    var label by rememberSaveable { mutableStateOf("") }
    var mins by rememberSaveable { mutableStateOf("") }
    var canNotify by remember { mutableStateOf(Timers.canNotify(ctx)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canNotify = Timers.canNotify(ctx) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) canNotify = Timers.canNotify(ctx) }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    fun start(m: Int, name: String) {
        if (m <= 0) return
        Timers.start(ctx, name.trim().ifBlank { L.t("${Fmt.minutes(m)} timer", "${Fmt.minutes(m)}-এর টাইমার") }, m * 60_000L)
        label = ""; mins = ""
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle(L.t("Timers", "টাইমার"), if (Repo.timers.isEmpty()) "" else L.t("${Repo.timers.size} running", "${Repo.timers.size}টি চলছে"))

        if (!canNotify) {
            GlassCard {
                Text(L.t("Notifications are off", "নোটিফিকেশন বন্ধ"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                SmallNote(L.t("A timer can only ring when SYED Kitchen is allowed to show notifications.", "SYED Kitchen-কে নোটিফিকেশনের অনুমতি দিলে তবেই টাইমার বাজবে।"))
                Spacer(Modifier.height(12.dp))
                PrimaryButton(L.t("Allow notifications", "অনুমতি দিন"), {
                    if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                })
            }
            Spacer(Modifier.height(12.dp))
        }

        Repo.timers.sortedBy { it.leftMs(now) }.forEach { t ->
            TimerCard(t, now)
            Spacer(Modifier.height(12.dp))
        }
        if (Repo.timers.isEmpty()) EmptyState(Icons.Filled.Timer, L.t("No timers running", "কোনো টাইমার চলছে না"), L.t("Start one below, or tap the timer button on a recipe step.", "নিচ থেকে চালু করুন, অথবা রেসিপির ধাপে টাইমারের বোতাম চাপুন।"))

        SectionLabel(L.t("Quick start", "এক চাপে চালু"))
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Presets.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { m -> GlassChip(Fmt.minutes(m), false, { start(m, label) }, Modifier.weight(1f)) }
                    }
                }
            }
        }

        SectionLabel(L.t("Your own timer", "নিজের মতো টাইমার"))
        GlassCard {
            GlassField(label, { label = it }, L.t("Name", "নাম"), placeholder = L.t("e.g. Rice, Biryani dum", "যেমন: ভাত, বিরিয়ানির দম"))
            Spacer(Modifier.height(10.dp))
            GlassField(mins, { mins = it.filter { c -> c.isDigit() }.take(3) }, L.t("Minutes", "মিনিট"), placeholder = L.t("e.g. 25", "যেমন: 25"), number = true, suffix = L.t("min", "মিনিট"))
            Spacer(Modifier.height(14.dp))
            val m = mins.toIntOrNull() ?: 0
            PrimaryButton(L.t("Start timer", "টাইমার চালু করুন"), { start(m, label) }, enabled = m in 1..600, icon = Icons.Filled.PlayArrow)
            SmallNote(L.t("Timers ring with the alarm sound even when the app is closed or the screen is off.", "অ্যাপ বন্ধ থাকলেও বা স্ক্রিন অফ থাকলেও টাইমার অ্যালার্মের শব্দে বাজবে।"), Modifier.padding(top = 10.dp))
        }
        TabBarSpace()
    }
}

@Composable
private fun TimerCard(t: KTimer, now: Long) {
    val ctx = LocalContext.current
    val left = t.leftMs(now)
    val done = !t.paused && left == 0L
    GlassCard(strong = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(if (done) Icons.Filled.NotificationsActive else Icons.Filled.Timer, size = 38.dp)
            Spacer(Modifier.width(12.dp))
            Text(t.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), maxLines = 2)
            if (t.paused) Text(L.t("Paused", "থামানো"), style = MaterialTheme.typography.labelLarge, color = DoubtColor)
            if (done) Text(L.t("Done", "শেষ"), style = MaterialTheme.typography.labelLarge, color = HaramColor)
        }
        Spacer(Modifier.height(8.dp))
        Text(if (done) "00:00" else Fmt.clock(left),
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 48.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
            color = if (done) HaramColor else MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        val frac = if (t.totalMs > 0) (1f - left.toFloat() / t.totalMs).coerceIn(0f, 1f) else 1f
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))) {
            Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(50)).background(if (done) HerbBrush else AccentBrushH))
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!done) {
                if (t.paused) GhostButton(L.t("Resume", "আবার চালু"), { Timers.resume(ctx, t) }, Modifier.weight(1f), icon = Icons.Filled.PlayArrow)
                else GhostButton(L.t("Pause", "থামান"), { Timers.pause(ctx, t) }, Modifier.weight(1f), icon = Icons.Filled.Pause)
            }
            GhostButton(L.t("+1 min", "+1 মিনিট"), { Timers.addMinute(ctx, t) }, Modifier.weight(1f))
            GhostButton(if (done) L.t("Dismiss", "বন্ধ করুন") else L.t("Stop", "বন্ধ"), { Timers.cancel(ctx, t) }, Modifier.weight(1f), color = HaramColor)
        }
    }
}
