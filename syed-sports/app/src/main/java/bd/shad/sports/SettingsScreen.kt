package bd.shad.sports

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(s: AppState, act: MainActivity) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    PageColumn {
        LargeTitle("Settings", "SYED Sports")

        SectionLabel("Look")
        GlassCard(padding = 14.dp) {
            Text("Theme", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(10.dp))
            SegmentTabs(listOf("System", "Light", "Dark"), Store.theme.value, { Store.setTheme(it) })
        }

        SectionLabel("Alerts for my teams")
        ToggleRow(true, false, Icons.Filled.PlayCircle, "Match starts", "When your team's match begins", Store.alertStart.value) { set(s, "a_start", it) }
        ToggleRow(false, false, Icons.Filled.SportsScore, "Goals", "Every goal in your team's football match", Store.alertGoals.value) { set(s, "a_goals", it) }
        ToggleRow(false, false, Icons.Filled.NotificationsActive, "Wickets", "Every wicket in your team's cricket match", Store.alertWickets.value) { set(s, "a_wkts", it) }
        ToggleRow(false, false, Icons.Filled.Timer, "Result", "When the match ends", Store.alertResult.value) { set(s, "a_result", it) }
        ToggleRow(false, true, Icons.Filled.Notifications, "Live score bar", "Keeps the score in your notifications while the match is on", Store.liveBar.value) { set(s, "a_bar", it) }
        Spacer(Modifier.height(8.dp))
        ToggleRow(true, true, Icons.Filled.Groups, "Women's and youth teams too",
            "Also follow \"Bangladesh Women\", \"Bangladesh U19\" and the like for your teams", Store.womenAndYouth.value) { set(s, "women_youth", it) }

        SectionLabel("So alerts arrive on time")
        PermRow(true, false, Icons.Filled.Notifications, "Notifications", s.notes) { act.askNotes() }
        if (android.os.Build.VERSION.SDK_INT in 31..32) PermRow(false, false, Icons.Filled.Alarm, "Exact alarms", s.exact) { act.openExactSettings() }
        PermRow(false, true, Icons.Filled.BatteryChargingFull, "No battery limits", s.battery) { act.askBattery() }
        SmallNote("Scores are checked every minute or so only while your team's match is on, so battery and data use stay low.",
            Modifier.padding(start = 6.dp, top = 8.dp))

        SectionLabel("App update")
        val u = s.update
        GlassCard(padding = 16.dp) {
            Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            val rel = u.newRelease
            if (rel != null) SmallNote("Version 1.0.${rel.build} is ready. Your teams and settings stay.", color = MaterialTheme.colorScheme.primary)
            else SmallNote("Updates come from GitHub. Your teams and settings stay after an update.")
            Spacer(Modifier.height(12.dp))
            if (u.progress >= 0f) {
                LinearProgressIndicator(progress = { u.progress }, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp)); SmallNote("Downloading ${(u.progress * 100).toInt()}%")
            } else if (rel != null) {
                PrimaryButton("Download and install", { u.install(ctx, scope) }, icon = Icons.Filled.SystemUpdate)
            } else {
                GhostButton(if (u.busy) "Checking..." else "Check for update", { u.check(scope, true) }, icon = Icons.Filled.SystemUpdate)
            }
            if (u.msg.isNotBlank()) { Spacer(Modifier.height(8.dp)); SmallNote(u.msg) }
        }

        SectionLabel("About")
        GlassCard(padding = 16.dp) {
            Text("Live scores, fixtures, results and tables for cricket and football.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
            SmallNote("Scores come from ESPN's free public feed. No account is needed. It works with a VPN on.")
        }
        DevCredit()
        TabBarSpace()
    }
}

private fun set(s: AppState, key: String, v: Boolean) {
    Store.setBool(key, v)
    Planner.plan(s.ctx)
}

@Composable
private fun ToggleRow(first: Boolean, last: Boolean, icon: ImageVector, title: String, note: String, on: Boolean, onChange: (Boolean) -> Unit) {
    GroupRow(first, last, onClick = { onChange(!on) }) {
        Bubble(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            SmallNote(note)
        }
        Spacer(Modifier.width(8.dp))
        AccentSwitch(on, onChange, title)
    }
}

@Composable
private fun PermRow(first: Boolean, last: Boolean, icon: ImageVector, title: String, ok: Boolean, onFix: () -> Unit) {
    ListRow(first, last, icon, title, if (ok) "Allowed" else "Not allowed. Tap to allow.", tint = if (ok) WinColor else LiveRed,
        onClick = if (ok) null else onFix) {
        if (!ok) Badge("Fix", LiveRed) else Badge("OK", WinColor)
    }
}
