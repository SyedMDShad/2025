package bd.shad.madrasa

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object App { val update = UpdateState() }

// ---------------- Home ----------------
@Composable
fun HomeScreen() {
    val p = Db.profile()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { App.update.check(scope, false) }
    val students = Logic.studying()
    val month = Fmt.thisMonth()
    val donations = Logic.receiptsIn(month).sumOf { it.num("amount") }
    val next = Db.all("events").filter { Fmt.daysUntil(it["endDate"].ifBlank { it["date"] }).let { d -> d != Long.MIN_VALUE && d >= 0 } }.minByOrNull { it["date"] }
    val today = Fmt.today()
    val att = Db.all("attendance").filter { it["date"] == today }
    Page("SYED Madrasa", p["nameEn"].ifBlank { p["nameBn"] }, root = true) {
        item {
            if (App.update.newRelease != null) {
                GlassCard(Modifier.padding(bottom = 12.dp), strong = true, onClick = { Nav.pick(Tab.SETTINGS) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Bubble(Icons.Filled.SystemUpdate, filled = true)
                        Spacer(Modifier.width(12.dp))
                        Text("A new version is ready. Tap to update; your records stay.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("students", students.size.toString(), Modifier.weight(1f))
                Stat("hifz", students.count { it["cls"] == "Hifz" }.toString(), Modifier.weight(1f))
                Stat("donations this month", Fmt.tk(donations), Modifier.weight(1.4f), Good)
            }
            if (next != null) {
                val d = Fmt.daysUntil(next["date"])
                GlassCard(Modifier.padding(bottom = 12.dp), strong = true, onClick = { Nav.go(Screen.Detail("events", next.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(58.dp).clip(RoundedCornerShape(18.dp)).background(AccentBrush), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(if (d <= 0) "Now" else d.toString(), color = OnAccent, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                                if (d > 0) Text(if (d == 1L) "day" else "days", color = OnAccent, fontSize = 11.sp)
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(next["title"], style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(listOf(Fmt.date(next["date"]), next["venue"]).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val open = Db.where("event_task", "event", next.id.toString()).count { !it.yes("done") }
                            val sp = Db.where("speakers", "event", next.id.toString()).count { it["status"] == "Confirmed" }
                            Text("$sp speakers confirmed · $open to-dos left", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            if (students.isNotEmpty()) {
                val classes = usedClasses()
                val taken = classes.count { c -> att.any { it["cls"] == c } }
                SmallNote(if (taken == classes.size) "Attendance taken for every class today." else "Attendance today: $taken of ${classes.size} classes taken.",
                    Modifier.padding(bottom = 6.dp))
            }
        }
        Tools.groups.forEach { g ->
            item(key = "g-$g") { SectionLabel(g) }
            item(key = "t-$g") {
                Tools.list.filter { it.group == g }.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { t -> ToolTile(t, Modifier.weight(1f)) }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolTile(t: Tool, modifier: Modifier) {
    val shape = RoundedCornerShape(22.dp)
    val tint = ToolTints[(Tools.list.indexOf(t)) % ToolTints.size]
    Column(
        modifier.height(112.dp).clip(shape).background(Glass.fill()).border(1.dp, Glass.edge(), shape)
            .clickable { Nav.go(t.open()) }.padding(12.dp).semantics { contentDescription = t.title },
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(t.icon, null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Text(t.title, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp)
    }
}

// ---------------- Settings ----------------
@Composable
fun SettingsScreen() {
    val p = Db.profile()
    val scope = rememberCoroutineScope()
    val u = App.update
    Page("Settings", root = true) {
        item {
            SectionLabel("Madrasa")
            GroupRow(true, false, onClick = { Nav.go(Screen.Profile) }) {
                Bubble(Icons.Filled.Mosque)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(p["nameEn"].ifBlank { "Madrasa details" }, style = MaterialTheme.typography.titleMedium)
                    Text("Name, address and phone for printed papers", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Filled.ChevronRight, null)
            }
            GroupRow(false, true) {
                Bubble(Icons.Filled.Translate)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Printed papers in", style = MaterialTheme.typography.titleMedium)
                    Text("Receipts, notices, marksheets and the rest", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row {
                    GlassChip("বাংলা", p["printLang"] != "en", { Db.saveProfile(Db.profile().with("printLang", "bn")) }, compact = true)
                    Spacer(Modifier.width(6.dp))
                    GlassChip("English", p["printLang"] == "en", { Db.saveProfile(Db.profile().with("printLang", "en")) }, compact = true)
                }
            }

            SectionLabel("Your records")
            GroupRow(true, true, onClick = { Nav.go(Screen.Backup) }) {
                Bubble(Icons.Filled.Backup)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Backup and restore", style = MaterialTheme.typography.titleMedium)
                    Text("Kept on this phone through every update. Copy a backup to be extra safe.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Filled.ChevronRight, null)
            }

            SectionLabel("App update")
            LaunchedEffect(Unit) { u.check(scope, false) }
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bubble(Icons.Filled.SystemUpdate)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Version " + BuildConfig.VERSION_NAME, style = MaterialTheme.typography.titleMedium)
                        val nr = u.newRelease
                        SmallNote(if (nr != null) "Version 1.0.${nr.build} is ready to install" else "Your records stay when you update.")
                    }
                }
                if (u.msg.isNotBlank()) SmallNote(u.msg, Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(12.dp))
                val nr = u.newRelease
                when {
                    u.progress >= 0f -> { ProgressBar(u.progress); SmallNote("Downloading… ${(u.progress * 100).toInt()}%", Modifier.padding(top = 6.dp)) }
                    nr != null -> PrimaryButton("Install update", { u.install(Ui.act, scope) }, icon = Icons.Filled.Download)
                    else -> GhostButton(if (u.busy) "Checking…" else "Check for updates", { u.check(scope, true) }, icon = Icons.Filled.Refresh)
                }
            }
            DevCredit()
        }
    }
}

@Composable
fun ProfileScreen() {
    var f by remember { mutableStateOf(Db.profile().f) }
    fun v(k: String) = f[k].orEmpty()
    fun set(k: String, x: String) { f = f + (k to x) }
    Page("Madrasa details", "Shown at the top of every printed paper", bottomBar = {
        BottomAction("Save", Icons.Filled.Check, Modifier.align(Alignment.BottomCenter)) {
            Db.saveProfile(Db.profile().copy(f = Db.profile().f + f)); Ui.toast("Saved"); Nav.back()
        }
    }) {
        item {
            Input("Name in English", v("nameEn"), { set("nameEn", it) })
            Input("Name in Bangla", v("nameBn"), { set("nameBn", it) }, hint = "বাংলায় নাম")
            Input("Address", v("address"), { set("address", it) }, singleLine = false)
            Input("Phone", v("phone"), { set("phone", it) }, type = FType.PHONE)
            Input("Email", v("email"), { set("email", it) })
            Input("Established (year)", v("est"), { set("est", it) }, type = FType.NUMBER)
            Input("Principal / Muhtamim (signs papers)", v("principal"), { set("principal", it) })
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Bismillah on printed papers", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                AccentSwitch(v("bismillah") != "0", { set("bismillah", if (it) "1" else "0") }, "Bismillah on printed papers")
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Print a receipt after each fee payment", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                AccentSwitch(v("feeReceipt") == "1", { set("feeReceipt", if (it) "1" else "") }, "Print a receipt after each fee payment")
            }
        }
    }
}

@Composable
fun BackupScreen() {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<(() -> Unit)?>(null) }
    var list by remember { mutableStateOf(Db.autoBackups()) }
    fun restore(open: () -> java.io.InputStream?) {
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { open()!!.use { Db.importZip(it) } } }
            busy = false
            r.onSuccess { Ui.toast("Restored. A copy of what was there before is kept below."); list = Db.autoBackups() }
                .onFailure { Ui.toast(it.message ?: "Could not restore") }
        }
    }
    Page("Backup and restore", "Every record and photo") {
        item {
            GlassCard(Modifier.padding(bottom = 12.dp)) {
                Text("Your records are kept on this phone and stay through every app update. The app also keeps a copy each day for the last 14 days.",
                    style = MaterialTheme.typography.bodyMedium)
            }
            PrimaryButton(if (busy) "Please wait…" else "Save a backup file", {
                Ui.act.saveZip("SYED Madrasa backup ${Db.stamp()}.zip") { uri ->
                    if (uri != null) scope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { Ui.act.contentResolver.openOutputStream(uri)!!.use { Db.exportZip(it) } } }
                        Ui.toast(if (r.isSuccess) "Backup saved" else "Could not save the backup")
                    }
                }
            }, icon = Icons.Filled.SaveAlt, enabled = !busy)
            SmallNote("Save it to Google Drive or send it to yourself, so it is safe even if the phone is lost.", Modifier.padding(vertical = 8.dp))
            GhostButton("Restore from a backup file", {
                Ui.act.openZip { uri -> if (uri != null) ask = { restore { Ui.act.contentResolver.openInputStream(uri) } } }
            }, icon = Icons.Filled.Restore)
            SectionLabel("Copies on this phone")
            if (list.isEmpty()) SmallNote("The first daily copy is made once you have some records.")
        }
        item {
            list.take(20).forEachIndexed { i, f ->
                GroupRow(i == 0, i == minOf(list.size, 20) - 1, onClick = { ask = { restore { f.inputStream() } } }) {
                    Bubble(Icons.Filled.History, size = 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(f.name.removeSuffix(".zip").replace("daily-", "Daily copy ").replace("before-restore-", "Before a restore "), style = MaterialTheme.typography.bodyLarge)
                        Text("${f.length() / 1024} KB", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Restore", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
    ask?.let { run ->
        ConfirmDialog("Restore this backup?", "Everything now in the app is replaced by the backup. A copy of what is there now is kept first, so you can go back.",
            "Restore", { run() }, { ask = null })
    }
}
