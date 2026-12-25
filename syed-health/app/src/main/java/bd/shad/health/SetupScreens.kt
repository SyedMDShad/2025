package bd.shad.health

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun WelcomeScreen(s: AppState, act: MainActivity) {
    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        PageColumn {
            Spacer(Modifier.height(40.dp))
            Bubble(Icons.Filled.Favorite, size = 84.dp, filled = true, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(18.dp))
            Text("Health", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.align(Alignment.CenterHorizontally))
            Text("Medicines, family health and doctors in one place. Everything stays on this phone.",
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            Spacer(Modifier.height(24.dp))
            val feats = listOf(
                Triple(Icons.Filled.Alarm, "Loud medicine alarms", "Rings on time, over the lock screen, even after a restart."),
                Triple(Icons.Filled.MenuBook, "Medicine info in Bangla", "Use, usual dose, side effects and warnings, offline."),
                Triple(Icons.Filled.FamilyRestroom, "Family health", "Blood group, allergies, BP and sugar charts, reports."),
                Triple(Icons.Filled.LocalHospital, "Doctors and eye test", "Chamber, schedule and a simple vision check.")
            )
            feats.forEachIndexed { i, (ic, t, n) -> ListRow(i == 0, i == feats.lastIndex, ic, t, n) }
            Spacer(Modifier.height(22.dp))
            SectionLabel("Let alarms ring")
            PermRows(s, act)
            SmallNote("You can change these later in More > Alarm check.", Modifier.padding(start = 4.dp, top = 8.dp))
            Spacer(Modifier.height(22.dp))
            PrimaryButton("Get started", {
                s.store.setupDone = true
                s.welcome = false
                if (s.store.d.people.isEmpty()) s.open(Page.PersonEdit(null))
            }, icon = Icons.Filled.ArrowForward)
            BottomSpace()
        }
    }
}

/** The four phone settings medicine alarms need, each with a button to turn it on. */
@Composable
fun PermRows(s: AppState, act: MainActivity) {
    val rows = listOf(
        PermRow(Icons.Filled.Notifications, "Notifications", "Shows the alarm and its buttons.", s.notes) { act.askNotes() },
        PermRow(Icons.Filled.Alarm, "Alarms on time", "Rings at the exact minute.", s.exact) { Perms.askExact(act) },
        PermRow(Icons.Filled.Fullscreen, "Alarm over lock screen", "Opens the big alarm page.", s.full) { Perms.askFullScreen(act) },
        PermRow(Icons.Filled.BatteryChargingFull, "No battery limit", "Stops the phone from silencing alarms.", s.battery) { Perms.askBattery(act) }
    )
    rows.forEachIndexed { i, r ->
        ListRow(i == 0, i == rows.lastIndex, r.icon, r.title, r.note, tint = if (r.ok) OkColor else WarnColor,
            onClick = if (r.ok) null else r.ask) {
            if (r.ok) Icon(Icons.Filled.CheckCircle, "Allowed", tint = OkColor)
            else Badge("Allow", WarnColor)
        }
    }
}

private class PermRow(val icon: androidx.compose.ui.graphics.vector.ImageVector, val title: String, val note: String, val ok: Boolean, val ask: () -> Unit)

@Composable
fun AlarmCheckScreen(s: AppState, act: MainActivity) {
    val data by s.store.data.collectAsState()
    val next = Alarms.nextAlarm(s.ctx)
    PageColumn {
        PageHeader("Alarm check", "Make sure every alarm rings", onBack = { s.back() })
        GlassCard(strong = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Bubble(if (s.alarmsOk) Icons.Filled.VerifiedUser else Icons.Filled.Warning, tint = if (s.alarmsOk) OkColor else WarnColor)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (s.alarmsOk) "Alarms are ready" else "Some settings are off", style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface)
                    SmallNote(if (next > 0) "Next alarm: ${Fmt.relDay(next)}, ${Fmt.time(next)}" else
                        if (data.meds.any { it.active && !it.asNeeded }) "No alarm is set right now." else "No timed medicines yet.")
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        SectionLabel("Phone settings")
        PermRows(s, act)
        Spacer(Modifier.height(18.dp))
        SectionLabel("Try it")
        GlassCard {
            Text("Test the alarm", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            SmallNote("Rings a test alarm in 10 seconds. Lock the phone to see it over the lock screen.")
            Spacer(Modifier.height(12.dp))
            PrimaryButton("Ring a test in 10 seconds", { Alarms.test(s.ctx, 10); s.toast = "Test alarm in 10 seconds." }, icon = Icons.Filled.Alarm)
        }
        Spacer(Modifier.height(14.dp))
        SmallNote("Some phones (Xiaomi, Oppo, Vivo, Realme) also have an \"Autostart\" switch. Turn it on for Health in the phone's settings if alarms ever stop after a restart.",
            Modifier.padding(horizontal = 4.dp))
        BottomSpace()
    }
}

@Composable
fun MoreScreen(s: AppState, act: MainActivity, data: HealthData) {
    PageColumn {
        LargeTitle("More", "Health")
        val rows = listOf(
            Triple(Icons.Filled.LocalHospital, "Doctors", "${data.doctors.size} saved · chamber, schedule, call") to { s.open(Page.Doctors) },
            Triple(Icons.Filled.Visibility, "Eye test", "Simple vision check at reading distance") to {
                s.open(Page.Eye(s.store.mainPerson.takeIf { id -> data.person(id) != null } ?: data.people.firstOrNull()?.id ?: ""))
            },
            Triple(Icons.Filled.History, "Dose history", "Every dose taken, skipped or missed") to { s.open(Page.History) },
            Triple(Icons.Filled.Alarm, "Alarm check", if (s.alarmsOk) "Everything is set" else "Some settings need a look") to { s.open(Page.AlarmCheck) },
            Triple(Icons.Filled.CloudUpload, "Backup and restore", "Save everything to one file") to { s.open(Page.Backup) },
            Triple(Icons.Filled.Settings, "Settings", "Alarm sound, text size, app update") to { s.open(Page.Settings) }
        )
        rows.forEachIndexed { i, (r, go) ->
            ListRow(i == 0, i == rows.lastIndex, r.first, r.second, r.third, onClick = go) {
                Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(18.dp))
        SmallNote("Health helps you remember and keep records. It does not replace a doctor. Always follow your doctor's prescription.",
            Modifier.padding(horizontal = 4.dp))
        TabBarSpace()
    }
}

@Composable
fun SettingsScreen(s: AppState, act: MainActivity) {
    val st = s.store
    val scope = rememberCoroutineScope()
    var ring by remember { mutableIntStateOf(st.ringMinutes) }
    var snooze by remember { mutableIntStateOf(st.snoozeMinutes) }
    var again by remember { mutableStateOf(st.remindAgain) }
    var full by remember { mutableStateOf(st.fullVolume) }
    var vib by remember { mutableStateOf(st.vibrate) }
    LaunchedEffect(Unit) { s.update.check(scope, false) }
    PageColumn {
        PageHeader("Settings", onBack = { s.back() })
        SectionLabel("Alarm")
        GroupRow(true, false) {
            Column(Modifier.weight(1f)) {
                Text("Ring for", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                SmallNote("How long the alarm rings before it stops")
            }
        }
        GroupRow(false, false) {
            FlowChips(listOf("1 min", "2 min", "5 min", "10 min"), { it == "$ring min" }, { v ->
                ring = v.substringBefore(" ").toInt(); st.ringMinutes = ring
            })
        }
        GroupRow(false, false) {
            Column(Modifier.weight(1f)) {
                Text("Remind me in", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                SmallNote("Used by the \"Remind me\" button")
            }
        }
        GroupRow(false, false) {
            FlowChips(listOf("5 min", "10 min", "15 min", "30 min"), { it == "$snooze min" }, { v ->
                snooze = v.substringBefore(" ").toInt(); st.snoozeMinutes = snooze
            })
        }
        GroupRow(false, false) {
            Column(Modifier.weight(1f)) {
                Text("Ring again if not answered", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                SmallNote("Up to 3 more times, 10 minutes apart")
            }
            AccentSwitch(again, { again = it; st.remindAgain = it }, "Ring again if not answered")
        }
        GroupRow(false, false) {
            Column(Modifier.weight(1f)) {
                Text("Full alarm volume", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                SmallNote("Turns the alarm volume up while it rings")
            }
            AccentSwitch(full, { full = it; st.fullVolume = it }, "Full alarm volume")
        }
        GroupRow(false, true) {
            Column(Modifier.weight(1f)) {
                Text("Vibrate", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            AccentSwitch(vib, { vib = it; st.vibrate = it }, "Vibrate")
        }
        Spacer(Modifier.height(18.dp))
        SectionLabel("Text size")
        GlassCard {
            SmallNote("Bigger text is easier to read for older eyes.")
            Spacer(Modifier.height(10.dp))
            FlowChips(listOf("Normal", "Large", "Extra large", "Huge"), { n -> textSizeName(s.textScale) == n }, { n ->
                val v = when (n) { "Normal" -> 1f; "Large" -> 1.15f; "Extra large" -> 1.3f; else -> 1.45f }
                s.textScale = v; st.textScale = v
            })
        }
        Spacer(Modifier.height(18.dp))
        SectionLabel("Sleep and Kitchen")
        OldAppsCard()
        Spacer(Modifier.height(18.dp))
        SectionLabel("App update")
        GlassCard {
            val nr = s.update.newRelease
            Row(verticalAlignment = Alignment.CenterVertically) {
                Bubble(Icons.Filled.SystemUpdate)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    SmallNote(if (nr != null) "Version ${nr.name} is ready to install" else "Your medicines and records stay when you update.")
                }
            }
            Spacer(Modifier.height(12.dp))
            if (s.update.progress >= 0f) {
                LinearProgressIndicator(progress = { s.update.progress }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                SmallNote("Downloading ${(s.update.progress * 100).toInt()}%")
            } else if (nr != null) {
                PrimaryButton("Update now", { s.update.install(act, scope) }, icon = Icons.Filled.Download)
            } else {
                GhostButton(if (s.update.busy) "Checking..." else "Check for update", { s.update.check(scope, true) }, icon = Icons.Filled.Refresh)
            }
            if (s.update.msg.isNotBlank()) { Spacer(Modifier.height(8.dp)); SmallNote(s.update.msg) }
        }
        Spacer(Modifier.height(18.dp))
        SectionLabel("About")
        GlassCard {
            Text("Everything you add stays on this phone. Nothing is sent anywhere. Keep a backup file in a safe place (More > Backup and restore).",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DevCredit()
        BottomSpace()
    }
}

fun textSizeName(v: Float) = when {
    v < 1.07f -> "Normal"; v < 1.22f -> "Large"; v < 1.37f -> "Extra large"; else -> "Huge"
}
