package bd.shad.sleep

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.TimeZone

// ---------------- First open

@Composable
fun WelcomeScreen(s: AppState, act: MainActivity) {
    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp)) {
            Spacer(Modifier.height(36.dp))
            Box(Modifier.size(84.dp).shadow(if (isDark()) 0.dp else 18.dp, RoundedCornerShape(28.dp), ambientColor = Apricot, spotColor = Apricot)
                .clip(RoundedCornerShape(28.dp)).background(AccentBrush), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.NightsStay, null, tint = Color(0xFF2E1604), modifier = Modifier.size(46.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text("SYED Sleep", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(6.dp))
            Text("Know when you sleep and wake, and hear your snoring in the morning.",
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

            SectionLabel("What it does")
            Feature(Icons.Filled.Bedtime, "Sleep times", "Tap when you go to bed and when you wake. Every night is kept.", first = true, last = false)
            Feature(Icons.Filled.GraphicEq, "Snore recording", "Listens through the night and saves short snore clips to play back.", first = false, last = false)
            Feature(Icons.Filled.Insights, "Trends", "Average sleep, usual bedtime and snoring over weeks.", first = false, last = true)

            SectionLabel("What it needs")
            PermissionRows(s, act)

            Spacer(Modifier.height(24.dp))
            PrimaryButton("Continue", { s.store.setupDone = true; s.welcome = false }, icon = Icons.Filled.ArrowForward)
            Spacer(Modifier.height(8.dp))
            SmallNote("You can change these later in Settings.", modifier = Modifier.padding(start = 6.dp))
            DevCredit()
        }
    }
}

@Composable
private fun Feature(icon: ImageVector, title: String, text: String, first: Boolean, last: Boolean) {
    GroupRow(first, last) {
        Bubble(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            SmallNote(text)
        }
    }
}

@Composable
fun PermissionRows(s: AppState, act: MainActivity) {
    PermRow(Icons.Filled.Mic, "Microphone", "To hear snoring. Sound is checked on your phone; only snore clips are saved and nothing is uploaded.",
        s.mic, first = true, last = false) { if (act.shouldAskAgain()) act.askPerms() else Perms.openAppInfo(act) }
    PermRow(Icons.Filled.Notifications, "Notifications", "Android shows a small notice while the microphone listens at night.",
        s.notes, first = false, last = false) { if (act.shouldAskAgain()) act.askPerms() else Perms.openAppInfo(act) }
    PermRow(Icons.Filled.BatteryChargingFull, "Battery: Unrestricted", "Samsung phones close apps at night to save battery. This keeps listening until morning.",
        s.battery, first = false, last = true) { Perms.askBattery(act) }
}

@Composable
private fun PermRow(icon: ImageVector, title: String, text: String, ok: Boolean, first: Boolean, last: Boolean, onAllow: () -> Unit) {
    GroupRow(first, last) {
        Bubble(icon, tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            SmallNote(text)
        }
        Spacer(Modifier.width(10.dp))
        if (ok) {
            Icon(Icons.Filled.CheckCircle, "$title allowed", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
        } else {
            Box(Modifier.clip(RoundedCornerShape(50)).background(AccentBrushH).clickable(onClick = onAllow)
                .padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text("Allow", color = Color(0xFF2E1604), style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp))
            }
        }
    }
}

// ---------------- Settings

@Composable
fun SettingsScreen(s: AppState, act: MainActivity) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { s.update.check(scope, false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        LargeTitle("Settings", subtitle = "SYED Sleep")

        SectionLabel("Sleep goal")
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(Fmt.durLong(s.goalMin * 60_000L), style = MaterialTheme.typography.headlineSmall)
                    SmallNote("For the goal ring and the dashed line on charts")
                }
                GlassCircleButton(Icons.Filled.Remove, "Less sleep goal", {
                    s.goalMin = (s.goalMin - 30).coerceAtLeast(300); s.store.goalMin = s.goalMin
                })
                Spacer(Modifier.width(10.dp))
                GlassCircleButton(Icons.Filled.Add, "More sleep goal", {
                    s.goalMin = (s.goalMin + 30).coerceAtMost(660); s.store.goalMin = s.goalMin
                })
            }
        }

        SectionLabel("Snore detection")
        GlassCard {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Low", "Medium", "High").forEachIndexed { i, t ->
                    GlassChip(t, s.sensitivity == i, { s.sensitivity = i; s.store.sensitivity = i }, Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(12.dp))
            SmallNote(when (s.sensitivity) {
                0 -> "Low: only clear, loud snoring is saved. Best if other sounds are being saved as snores."
                2 -> "High: quiet snoring is saved too, but some other sounds may be saved as well."
                else -> "Medium: the best balance for most rooms."
            } + " A change applies from your next night.")
        }

        SectionLabel("Permissions")
        PermissionRows(s, act)

        SectionLabel("Recordings")
        GroupRow(first = true, last = true) {
            Bubble(Icons.Filled.Folder)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Saved on this phone", style = MaterialTheme.typography.titleMedium)
                SmallNote("${Fmt.size(s.clipBytes)} used. Kept through updates until you delete them.")
            }
        }

        SectionLabel("App update")
        GlassCard {
            val u = s.update
            Row(verticalAlignment = Alignment.CenterVertically) {
                Bubble(Icons.Filled.SystemUpdate)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
                    val nr = u.newRelease
                    SmallNote(if (nr != null) "Version 1.0.${nr.build} is ready to install" else "Your nights and recordings stay when you update.")
                }
            }
            Spacer(Modifier.height(14.dp))
            val nr = u.newRelease
            when {
                u.progress >= 0f -> {
                    LinearProgressIndicator(progress = { u.progress }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = Apricot, trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), drawStopIndicator = {})
                    SmallNote("Downloading ${(u.progress * 100).toInt()}%", modifier = Modifier.padding(top = 8.dp))
                }
                nr != null -> PrimaryButton("Install update", { u.install(act, scope) }, icon = Icons.Filled.Download)
                else -> GhostButton(if (u.busy) "Checking…" else "Check for updates", { u.check(scope, true) }, icon = Icons.Filled.Refresh)
            }
            if (u.msg.isNotBlank()) SmallNote(u.msg, modifier = Modifier.padding(top = 10.dp))
        }

        SectionLabel("Backup")
        BackupCard(s)

        DevCredit()
        TabBarSpace()
    }
}

// ---------------- Change times / add a night

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTimesDialog(s: AppState, e: EditTarget) {
    var start by remember(e) { mutableLongStateOf(e.start) }
    var end by remember(e) { mutableLongStateOf(e.end) }
    var pickDate by remember { mutableStateOf(0) } // 1 = bed date, 2 = wake date
    var pickTime by remember { mutableStateOf(0) }
    val error = when {
        end <= start -> "Wake time must be after bedtime."
        end - start > 20 * 3600_000L -> "That is more than 20 hours. Check the dates."
        end > System.currentTimeMillis() + 60_000 -> "Wake time can't be in the future."
        else -> s.store.nights.value.firstOrNull { it.id != e.id && !it.active && it.start < end && it.end > start }
            ?.let { "This overlaps the night of ${Fmt.shortDay(it.nightOf)}." } ?: ""
    }

    GlassDialog(onDismiss = { s.edit = null }) {
        Text(if (e.id == 0L) "Add a past night" else "Change times", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(16.dp))
        TimeEditRow(Icons.Filled.Bedtime, "Went to bed", start, { pickDate = 1 }, { pickTime = 1 })
        Spacer(Modifier.height(12.dp))
        TimeEditRow(Icons.Filled.WbSunny, "Woke up", end, { pickDate = 2 }, { pickTime = 2 })
        Spacer(Modifier.height(14.dp))
        if (error.isNotBlank()) SmallNote(error, color = MaterialTheme.colorScheme.error)
        else Text("Slept ${Fmt.durLong(end - start)}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Save", {
            if (e.id == 0L) s.store.add(Night(id = start, start = start, end = end, manual = true))
            else s.store.update(e.id) { n ->
                // Keep the snore chart lined up with the new bedtime.
                val shift = ((n.start - start) / BUCKET_MS).toInt()
                val b = if (shift >= 0) List(shift) { 0 } + n.buckets else n.buckets.drop(-shift)
                n.copy(start = start, end = end, buckets = b)
            }
            s.edit = null
        }, enabled = error.isBlank(), icon = Icons.Filled.Check)
        Spacer(Modifier.height(10.dp))
        GhostButton("Cancel", { s.edit = null })
    }

    if (pickDate != 0) {
        val cur = if (pickDate == 1) start else end
        val local = Calendar.getInstance().apply { timeInMillis = cur }
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear(); set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
        val st = rememberDatePickerState(initialSelectedDateMillis = utc)
        DatePickerDialog(onDismissRequest = { pickDate = 0 },
            confirmButton = { TextButton({
                st.selectedDateMillis?.let { sel ->
                    val u = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = sel }
                    val c = Calendar.getInstance().apply { timeInMillis = cur; set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH)) }
                    if (pickDate == 1) start = c.timeInMillis else end = c.timeInMillis
                }
                pickDate = 0
            }) { Text("OK") } },
            dismissButton = { TextButton({ pickDate = 0 }) { Text("Cancel") } }
        ) { DatePicker(st) }
    }
    if (pickTime != 0) {
        val cur = if (pickTime == 1) start else end
        val c0 = Calendar.getInstance().apply { timeInMillis = cur }
        val st = rememberTimePickerState(c0.get(Calendar.HOUR_OF_DAY), c0.get(Calendar.MINUTE), Fmt.use24)
        AlertDialog(onDismissRequest = { pickTime = 0 },
            title = { Text(if (pickTime == 1) "Went to bed" else "Woke up") },
            text = { TimePicker(st) },
            confirmButton = { TextButton({
                val c = Calendar.getInstance().apply { timeInMillis = cur; set(Calendar.HOUR_OF_DAY, st.hour); set(Calendar.MINUTE, st.minute); set(Calendar.SECOND, 0) }
                if (pickTime == 1) start = c.timeInMillis else end = c.timeInMillis
                pickTime = 0
            }) { Text("OK") } },
            dismissButton = { TextButton({ pickTime = 0 }) { Text("Cancel") } })
    }
}

@Composable
private fun TimeEditRow(icon: ImageVector, label: String, at: Long, onDate: () -> Unit, onTime: () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PickBox(Fmt.shortDay(at), "$label date", Modifier.weight(1.3f), onDate)
            PickBox(Fmt.time(at), "$label time", Modifier.weight(1f), onTime)
        }
    }
}

@Composable
private fun PickBox(text: String, desc: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(modifier.height(50.dp).clip(shape).background(Glass.strongFill())
        .clickable(onClick = onClick).semantics { contentDescription = desc }.padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
        Text(text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
    }
}

/** Save every night and recording to one file, or add the nights from such a file. */
@Composable
private fun BackupCard(s: AppState) {
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val out = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            busy = true
            val ok = withContext(Dispatchers.IO) { runCatching { Transfer.save(s.ctx, uri) }.isSuccess }
            busy = false
            msg = if (ok) "Saved, with ${Fmt.plural(s.store.nights.value.count { !it.active }, "night")} and all recordings." else "Could not save the file."
        }
    }
    val back = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            val n = withContext(Dispatchers.IO) { runCatching { Transfer.load(s.ctx, uri) }.getOrDefault(-1) }
            busy = false; s.refresh()
            msg = when { n < 0 -> "This file is not a Sleep backup."; n == 0 -> "Every night in that file is already here."; else -> "Added ${Fmt.plural(n, "night")}." }
        }
    }
    GlassCard {
        SmallNote("One file with every night and every recording. Restoring adds nights and never removes any.")
        Spacer(Modifier.height(12.dp))
        GhostButton(if (busy) "Working…" else "Save a backup file", { if (!busy) out.launch("Sleep-backup-" + SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date()) + ".zip") }, icon = Icons.Filled.Upload)
        Spacer(Modifier.height(10.dp))
        GhostButton("Restore from a backup file", { if (!busy) back.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }, icon = Icons.Filled.Download)
        if (msg.isNotBlank()) SmallNote(msg, modifier = Modifier.padding(top = 10.dp))
    }
}
