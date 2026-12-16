package bd.shad.moving

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun MoreScreen(nav: Nav, update: UpdateState, onTheme: (Int) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var theme by remember { mutableIntStateOf(Prefs.theme) }
    var remind by remember { mutableStateOf(Prefs.remind) }
    var moveDay by remember { mutableStateOf(Prefs.remindMoveDay) }
    var hour by remember { mutableIntStateOf(Prefs.remindHour) }
    var pickHour by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var copies by remember { mutableStateOf(false) }
    var restoreFile by remember { mutableStateOf<File?>(null) }
    var restoreText by remember { mutableStateOf<String?>(null) }
    val today = Fmt.iso(Clock.today())
    val move = Repo.current()

    val backupOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { Export.backup(ctx, uri) }.isSuccess }
            msg = if (ok) "Backup saved." else "Could not save the backup."
        }
    }
    val backupIn = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val text = withContext(Dispatchers.IO) { runCatching { Export.readBackup(ctx, uri) }.getOrNull() }
            if (text == null) msg = "This file is not a SYED Moving backup." else restoreText = text
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle("More")

        GlassCard(padding = 14.dp) {
            SettingRow(Icons.Filled.LocalShipping, "All moves", "${Repo.moves.size} moves" + (move?.let { " · open: ${it.name}" } ?: ""), onClick = { nav.open(Page.Moves) })
            SoftDivider(Modifier.padding(vertical = 4.dp))
            SettingRow(Icons.Filled.Contacts, "Contacts", "Truck, labour, landlords and more", onClick = { nav.open(Page.Contacts) })
            SoftDivider(Modifier.padding(vertical = 4.dp))
            SettingRow(Icons.Filled.Search, "Search everything", "Tasks, boxes, costs and contacts", onClick = { nav.open(Page.Search) })
            SoftDivider(Modifier.padding(vertical = 4.dp))
            SettingRow(Icons.Filled.Home, "My homes", Repo.homes.joinToString(", "), onClick = { nav.open(Page.Homes) })
        }

        SectionLabel("Reminders")
        GlassCard(padding = 14.dp) {
            SettingRow(Icons.Filled.NotificationsActive, "Daily task reminder", if (remind) "At ${Fmt.hour(hour)}, for tasks due today or late" else "Off",
                trailing = { LemonSwitch(remind) { remind = it; Prefs.remind = it; Reminders.schedule(ctx) } })
            SoftDivider(Modifier.padding(vertical = 4.dp))
            SettingRow(Icons.Filled.Event, "Moving day countdown", if (moveDay) "3 days before, the day before, and on the day" else "Off",
                trailing = { LemonSwitch(moveDay) { moveDay = it; Prefs.remindMoveDay = it; Reminders.schedule(ctx) } })
            SoftDivider(Modifier.padding(vertical = 4.dp))
            SettingRow(Icons.Filled.Schedule, "Time", Fmt.hour(hour), onClick = { pickHour = true })
            SmallNote("You can also set a reminder on any task, at its own day and time.", Modifier.padding(top = 8.dp))
            if (!Reminders.canNotify(ctx)) {
                Spacer(Modifier.height(10.dp))
                SmallNote("Notifications are turned off for this app, so reminders cannot show.", color = DangerColor)
                Spacer(Modifier.height(8.dp))
                GhostButton("Turn on notifications", {
                    ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                })
            }
        }

        SectionLabel("Look")
        GlassCard {
            Text("Theme", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Segmented(listOf("Phone", "Light", "Dark"), theme, { theme = it; onTheme(it) })
        }

        SectionLabel("Backup")
        GlassCard {
            SmallNote("Everything stays on this phone and is kept when the app updates. A copy of each day is also kept on the phone (the last 14 days). The backup file has your box photos too.")
            if (msg.isNotBlank()) Text(msg, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 10.dp))
            Spacer(Modifier.height(12.dp))
            GhostButton("Save a backup file", { backupOut.launch("SYED-Moving-backup-$today.zip") }, icon = Icons.Filled.Upload)
            Spacer(Modifier.height(10.dp))
            GhostButton("Restore from a backup file", { backupIn.launch(arrayOf("application/zip", "application/json", "application/octet-stream", "*/*")) }, icon = Icons.Filled.Download)
            Spacer(Modifier.height(10.dp))
            GhostButton("Daily copies on this phone", { copies = true }, icon = Icons.Filled.History)
        }

        SectionLabel("App update")
        GlassCard {
            SettingRow(Icons.Filled.SystemUpdate, "SYED Moving", "Version ${BuildConfig.VERSION_NAME}")
            Spacer(Modifier.height(6.dp))
            val nr = update.newRelease
            when {
                update.progress >= 0f -> {
                    LinearProgressIndicator(progress = { update.progress }, modifier = Modifier.fillMaxWidth(), color = Indigo)
                    SmallNote("Downloading… ${(update.progress * 100).toInt()}%", Modifier.padding(top = 6.dp))
                }
                nr != null -> PrimaryButton("Install version 1.0.${nr.build}", { update.install(ctx, scope) }, icon = Icons.Filled.Download)
                else -> GhostButton(if (update.busy) "Checking…" else "Check for update", { update.check(scope, manual = true) }, icon = Icons.Filled.Refresh)
            }
            if (update.msg.isNotBlank()) SmallNote(update.msg, Modifier.padding(top = 8.dp))
            SmallNote("Updates install over this version. Your moves, boxes and photos stay.", Modifier.padding(top = 8.dp))
        }

        SectionLabel("About")
        GlassCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("SYED Moving", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                SmallNote("Every move, planned and packed.", Modifier.padding(bottom = 12.dp))
                Text("Developed by Syed MD Shad", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                Text("Shad.Linux@Gmail.Com", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("+8801756684429", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TabBarSpace()
    }

    if (pickHour) GlassDialog({ pickHour = false }) {
        Text("Reminder time", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(12.dp))
        listOf(6, 7, 8, 9, 10, 12, 14, 17, 19, 21).chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { h -> GlassChip(Fmt.hour(h), h == hour, { hour = h; Prefs.remindHour = h; Reminders.schedule(ctx); pickHour = false }, Modifier.weight(1f)) }
            }
        }
    }
    if (copies) GlassDialog({ copies = false }) {
        Text("Daily copies", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        SmallNote("Pick a day to bring everything back to how it was at the end of that day.", Modifier.padding(top = 4.dp, bottom = 12.dp))
        val list = remember { Repo.localCopies() }
        if (list.isEmpty()) SmallNote("No copies yet. One is made the first time you change something each day.")
        list.take(14).forEach { f -> SettingRow(Icons.Filled.History, f.name.removePrefix("moving-").removeSuffix(".json"), onClick = { copies = false; restoreFile = f }) }
    }
    restoreFile?.let { f ->
        ConfirmDialog("Go back to ${f.name.removePrefix("moving-").removeSuffix(".json")}?",
            "Everything will be replaced by that day's copy. What you have now is kept as a spare copy first.", "Restore", { restoreFile = null }) {
            restoreFile = null
            msg = runCatching { f.readText() }.getOrNull()?.let { Repo.restore(it) } ?: "That copy could not be read."
            Reminders.schedule(ctx)
        }
    }
    restoreText?.let { text ->
        ConfirmDialog("Restore this backup?", "Everything will be replaced by the backup file. What you have now is kept as a spare copy first.", "Restore",
            { restoreText = null }) {
            restoreText = null
            msg = Repo.restore(text) ?: "This file is not a SYED Moving backup."
            Reminders.schedule(ctx)
        }
    }
}

@Composable
fun ContactsScreen(nav: Nav) {
    val ctx = LocalContext.current
    val move = Repo.current()
    val list = Repo.contactsFor(move?.id)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        PageHeader("Contacts", move?.name ?: "", onBack = { nav.back() }) {
            GlassCircleButton(Icons.Filled.Add, "Add contact", { nav.open(Page.EditContact(null)) })
        }
        if (list.isEmpty()) {
            EmptyState(Icons.Filled.Contacts, "No contacts yet", "Save the truck driver, labour leader, old and new landlord, caretaker and technicians here, so their numbers are one tap away.") {
                PrimaryButton("Add a contact", { nav.open(Page.EditContact(null)) }, icon = Icons.Filled.Add)
            }
        }
        list.groupBy { it.role }.toSortedMap(compareBy<String>({ r -> ContactRoles.indexOf(r).let { if (it < 0) 99 else it } }, { it })).forEach { (role, cs) ->
            SectionLabel(role)
            GlassCard(padding = 8.dp) {
                cs.forEachIndexed { i, c ->
                    if (i > 0) SoftDivider(Modifier.padding(start = 64.dp))
                    Row(Modifier.fillMaxWidth().clickable { nav.open(Page.EditContact(c.id)) }.padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Avatar(c.name)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            SmallNote(listOf(c.phone, c.note).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "No number" })
                        }
                        if (c.phone.isNotBlank()) GlassCircleButton(Icons.Filled.Call, "Call ${c.name}", {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + c.phone.filter { it.isDigit() || it == '+' })).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }, size = 40.dp)
                    }
                }
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
fun EditContactScreen(id: String?, role0: String, nav: Nav) {
    val old = Repo.contact(id)
    val move = Repo.current()
    var name by remember { mutableStateOf(old?.name ?: "") }
    var role by remember { mutableStateOf(old?.role ?: role0) }
    var phone by remember { mutableStateOf(old?.phone ?: "") }
    var note by remember { mutableStateOf(old?.note ?: "") }
    var everyMove by remember { mutableStateOf(old?.moveId?.isBlank() ?: (move == null)) }
    var askDelete by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).imePadding()) {
        PageHeader(if (old == null) "New contact" else "Edit contact", onBack = { nav.back() })
        GlassCard {
            GlassField(name, { name = it }, "Name", placeholder = "e.g. Karim (truck)")
            Spacer(Modifier.height(14.dp))
            GlassField(phone, { phone = it }, "Phone", placeholder = "01XXXXXXXXX", phone = true)
            Spacer(Modifier.height(14.dp))
            Text("Who", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            ChipRow(ContactRoles, role, { role = it })
            Spacer(Modifier.height(14.dp))
            GlassField(note, { note = it }, "Note (optional)", placeholder = "Price, truck size, address…", singleLine = false)
        }
        if (move != null) {
            Spacer(Modifier.height(14.dp))
            GlassCard(padding = 14.dp) {
                SettingRow(Icons.Filled.Public, "Show with every move", if (everyMove) "Shown in all moves" else "Only in ${move.name}",
                    trailing = { LemonSwitch(everyMove) { everyMove = it } })
            }
        }
        if (err.isNotBlank()) SmallNote(err, Modifier.padding(top = 10.dp), color = DangerColor)
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Save", {
            if (name.isBlank()) err = "Write a name."
            else {
                Repo.upsertContact((old ?: Contact(name = "")).copy(name = name.trim(), role = role, phone = phone.trim(), note = note.trim(),
                    moveId = if (everyMove || move == null) "" else (old?.moveId?.takeIf { it.isNotBlank() } ?: move.id)))
                nav.back()
            }
        }, icon = Icons.Filled.Check)
        if (old != null) {
            Spacer(Modifier.height(10.dp))
            GhostButton("Delete contact", { askDelete = true }, icon = Icons.Filled.Delete, color = DangerColor)
        }
        Spacer(Modifier.height(40.dp))
    }
    if (askDelete && old != null) ConfirmDialog("Delete ${old.name}?", "The contact is removed from the app (not from your phone).", "Delete", { askDelete = false }) {
        askDelete = false; Repo.deleteContact(old.id); nav.back()
    }
}

@Composable
fun SearchScreen(nav: Nav) {
    val move = Repo.current()
    var q by remember { mutableStateOf("") }
    var everyMove by remember { mutableStateOf(false) }
    val today = Clock.today()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).imePadding()) {
        PageHeader("Search", if (everyMove || move == null) "All moves" else move.name, onBack = { nav.back() })
        GlassField(q, { q = it }, "", placeholder = "e.g. rice cooker, landlord, box 12")
        if (move != null && Repo.moves.size > 1) {
            Spacer(Modifier.height(10.dp))
            Segmented(listOf("This move", "All moves"), if (everyMove) 1 else 0, { everyMove = it == 1 })
        }
        fun inScope(moveId: String) = everyMove || move == null || moveId == move.id
        if (q.isBlank()) {
            Spacer(Modifier.height(14.dp))
            SmallNote("Find which box has something, a task, a cost or a phone number.")
        } else {
            val boxes = Repo.boxes.filter { inScope(it.moveId) && Plan.boxMatches(q, it) }.sortedBy { it.number }
            val tasks = Repo.tasks.filter { inScope(it.moveId) && Plan.matches(q, it.title, it.note, it.phase.label) }
            val costs = Repo.expenses.filter { inScope(it.moveId) && Plan.matches(q, it.title, it.kind, it.note, Fmt.plain(it.amount)) }
            val people = Repo.contacts.filter { (it.moveId.isBlank() || inScope(it.moveId)) && Plan.matches(q, it.name, it.role, it.phone, it.note) }
            if (boxes.isEmpty() && tasks.isEmpty() && costs.isEmpty() && people.isEmpty()) {
                Spacer(Modifier.height(14.dp)); GlassCard { SmallNote("Nothing found for \"$q\".") }
            }
            if (boxes.isNotEmpty()) {
                SectionLabel("Boxes (${boxes.size})")
                GlassCard(padding = 8.dp) { boxes.forEachIndexed { i, b -> if (i > 0) SoftDivider(Modifier.padding(start = 68.dp)); BoxRow(b) { nav.open(Page.BoxPage(b.id)) } } }
            }
            if (tasks.isNotEmpty()) {
                SectionLabel("Tasks (${tasks.size})")
                GlassCard(padding = 8.dp) {
                    tasks.forEachIndexed { i, t ->
                        if (i > 0) SoftDivider(Modifier.padding(start = 52.dp))
                        val m = Repo.move(t.moveId) ?: return@forEachIndexed
                        TaskRow(t, m, today, onOpen = { nav.open(Page.EditTask(t.id)) })
                    }
                }
            }
            if (costs.isNotEmpty()) {
                SectionLabel("Costs (${costs.size})")
                GlassCard(padding = 14.dp) {
                    costs.forEach { e -> SettingRow(kindIcon(e.kind), e.title + " · " + Fmt.tk(e.amount), e.kind + " · " + Fmt.date(e.day), onClick = { nav.open(Page.EditExpense(e.id)) }) }
                }
            }
            if (people.isNotEmpty()) {
                SectionLabel("Contacts (${people.size})")
                GlassCard(padding = 14.dp) {
                    people.forEach { c -> SettingRow(Icons.Filled.Person, c.name, listOf(c.role, c.phone).filter { it.isNotBlank() }.joinToString(" · "), onClick = { nav.open(Page.EditContact(c.id)) }) }
                }
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}
