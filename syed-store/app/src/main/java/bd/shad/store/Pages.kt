package bd.shad.store

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons.Filled as Fill
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Install, Update, Open, Resume, or what the job of this app needs now. */
@Composable
fun ActionBtn(s: StoreApp, wide: Boolean = false) {
    val ctx = LocalContext.current
    val m = if (wide) Modifier.fillMaxWidth() else Modifier.widthIn(min = 82.dp)
    val go = { Installer.enqueue(ctx, listOf(s)) }
    val half = Installer.halfway[s.app.id] ?: 0
    when (Installer.jobs[s.app.id]) {
        is JobState.Queued, is JobState.Downloading, JobState.Checking ->
            if (wide) Btn("Stop", m, Fill.Close, false) { Installer.cancel(s.app.id) }
            else Box(Modifier.size(44.dp).press(label = "Stop") { Installer.cancel(s.app.id) }.semantics { contentDescription = "Stop ${s.app.name}" }, Alignment.Center) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(50)).background(look.track.c), Alignment.Center) { Icon(Fill.Close, null, Modifier.size(18.dp), look.text.c) }
            }
        JobState.Installing -> Btn("Installing", m, small = !wide, strong = false, enabled = false) {}
        JobState.WaitingYou -> Btn("Confirm", m, small = !wide) { Installer.showConfirm(ctx) }
        is JobState.Failed -> Btn("Retry", m, small = !wide, strong = false, color = look.bad.c, onClick = go)
        null -> when (Repo.action(s)) {
            Action.INSTALL -> Btn(if (half > 0) "Resume" else "Install", m, small = !wide, onClick = go)
            Action.UPDATE -> Btn(if (half > 0) "Resume" else "Update", m, small = !wide, onClick = go)
            Action.OPEN -> if (s.app.id == SELF_ID) Btn("Up to date", m, small = !wide, strong = false, enabled = false) {}
                else Btn("Open", m, small = !wide, strong = false) { Installer.open(ctx, s.app.pkg) }
            Action.NONE -> Btn("Soon", m, small = !wide, strong = false, enabled = false) {}
        }
    }
}

/** One app in a list. [news] adds what changed. */
@Composable
fun AppRow(s: StoreApp, from: String, go: Go, news: Boolean = false) {
    val job = Installer.jobs[s.app.id]
    val inst = Repo.installed[s.app.pkg]; val rel = s.latest
    Column(Modifier.fillMaxWidth().press(label = "Details") { go.app(s.app.id, from) }.padding(vertical = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(s.app, 52.dp, Modifier.fly("$from-${s.app.id}"))
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                T(s.app.name, 15.5.sp, bold = true, lines = 1)
                when {
                    job is JobState.Failed -> T(job.msg, 12.5.sp, look.bad.c, lines = 4)
                    job != null -> Muted(jobLine(job), lines = 2)
                    else -> {
                        Muted(s.app.about, lines = 1)
                        val v = when (Repo.action(s)) {
                            Action.UPDATE -> "${inst?.label()} → ${rel!!.label()}"
                            Action.OPEN -> inst?.label() ?: ""
                            else -> rel?.label() ?: "Not built yet"
                        }
                        val size = if (Repo.action(s) == Action.OPEN) Fmt.day(s.at) else Fmt.size(rel?.size ?: 0)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (s.app.no > 0) { T("No. ${s.app.no}", 12.sp, look.accent.c, true, lines = 1); Muted(" · ", 12.sp) }
                            Muted(listOf(v, size).filter { it.isNotEmpty() }.distinct().joinToString(" · "), 12.sp, lines = 1)
                        }
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            ActionBtn(s)
        }
        if (job is JobState.Downloading) Line(job.part, Modifier.padding(start = 65.dp, top = 9.dp), thick = 5.dp)
        if (news && job == null && rel != null && rel.notes.isNotBlank()) Muted(rel.notes.lines().filter { it.isNotBlank() }.take(3).joinToString("\n"), 12.5.sp, Modifier.padding(start = 65.dp, top = 7.dp), 4)
    }
}

fun LazyListScope.appList(list: List<StoreApp>, from: String, go: Go, news: Boolean = false) =
    itemsIndexed(list, key = { _, s -> "$from-${s.app.id}" }) { i, s -> Slice(i == 0, i == list.lastIndex, Modifier.animateItem()) { AppRow(s, from, go, news) } }

/** What the list shows. It stays when you look at an app and come back. */
class ListState { var query by mutableStateOf(""); var show by mutableStateOf(Show.ALL); var cat by mutableStateOf<String?>(null) }

private val SORTS = listOf(Sort.NUMBER to 2, Sort.NEWEST to 0, Sort.NAME to 1)   // the numbers are how earlier versions kept the choice

@Composable
fun AppsPage(st: ListState, go: Go) {
    var sort by remember { mutableIntStateOf(Prefs.sort) }
    val all = Repo.visible()
    val by = all.associateBy { it.app.id }
    val entries = all.map { Repo.entry(it) }
    val order = (SORTS.firstOrNull { it.second == sort } ?: SORTS[0]).first
    val list = remember(entries.map { listOf(it.id, it.publishedAt, it.installed, it.update, it.no) }, st.query, st.show, st.cat, order) { Finder.find(entries, st.query, order, st.show, st.cat) }
        .mapNotNull { by[it.id] }
    val state = rememberLazyListState()
    // A new question starts at the top of its answer.
    var asked by rememberSaveable { mutableStateOf("") }
    val question = "${st.query}|${st.show}|${st.cat}|$order"
    LaunchedEffect(question) { if (asked.isNotEmpty() && asked != question) state.scrollToItem(0); asked = question }
    Column(Modifier.fillMaxSize()) {
        SearchField(st.query, { st.query = it }, Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp))
        Pull(go.refresh) {
            LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(start = 16.dp, end = 16.dp, bottom = barSpace)) {
                item(key = "notes") { Notices() }
                item(key = "filters") {
                    Column {
                        ChipRow {
                            listOf(Show.ALL to "All", Show.UPDATES to "Updates", Show.ON_PHONE to "On this phone", Show.NOT_YET to "Not installed").forEach { (s, n) ->
                                val c = when (s) { Show.ALL -> entries.size; Show.UPDATES -> entries.count { it.update }; Show.ON_PHONE -> entries.count { it.installed }; else -> entries.count { !it.installed } }
                                Chip("$n  $c", st.show == s) { st.show = s }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        ChipRow { Repo.kinds().forEach { (n, _) -> Chip(n, st.cat == n) { st.cat = if (st.cat == n) null else n } } }
                        Spacer(Modifier.height(10.dp))
                        Segments(listOf("Number", "Newest", "A to Z"), SORTS.indexOfFirst { it.first == order }) { sort = SORTS[it].second; Prefs.sort = sort }
                        Muted(if (list.size == 1) "1 app" else "${list.size} apps", modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 8.dp))
                    }
                }
                if (list.isEmpty()) item(key = "none") {
                    Card {
                        T(if (all.isEmpty()) (if (Repo.refreshing) "Loading the apps…" else "No apps yet") else "No app fits", 16.sp, bold = true)
                        Muted(if (all.isEmpty()) "Pull down to check again." else "Try another word or its number, or show all apps.", modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                        if (all.isNotEmpty()) Btn("Show all apps", small = true) { st.query = ""; st.show = Show.ALL; st.cat = null }
                    }
                }
                appList(list, "list", go)
            }
        }
    }
}

@Composable
private fun ChipRow(content: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), content = content)

@Composable
fun UpdatesPage(go: Go) {
    val ctx = LocalContext.current
    val all = Repo.visible()
    val ups = Repo.updates().sortedByDescending { it.at }
    val jobs = Installer.jobs
    val working = all.filter { jobs[it.app.id] != null }.sortedBy { jobs[it.app.id] == JobState.Queued }
    val ready = ups.filter { jobs[it.app.id] == null }
    val recent = all.filter { it.latest != null && it.app.id != SELF_ID && it !in ups && it !in working }.sortedByDescending { it.at }.take(12)
    Pull(go.refresh) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = barSpace)) {
            item(key = "notes") { Notices() }
            item(key = "top") {
                Card(fill = if (pastel) Blocks.fill(0, look.dark).c else null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (ups.isEmpty()) { Icon(Fill.CheckCircle, null, Modifier.size(34.dp), look.good.c); Spacer(Modifier.width(14.dp)) }
                        else { Roll("${ups.size}", 38.sp); Spacer(Modifier.width(14.dp)) }
                        Column(Modifier.weight(1f)) {
                            T(if (ups.isEmpty()) "Everything is up to date" else if (ups.size == 1) "update is ready" else "updates are ready", 16.sp, bold = true)
                            Muted(if (Repo.refreshing) "Looking for new versions…" else Fmt.ago(Repo.checkedAt))
                        }
                    }
                    if (ready.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        Btn("Update all  ·  ${Fmt.size(ready.sumOf { it.latest?.size ?: 0 })}", Modifier.fillMaxWidth(), Fill.SystemUpdate) { Installer.enqueue(ctx, ready) }
                        Muted("What you saved in the apps stays.", modifier = Modifier.padding(top = 9.dp))
                    }
                    if (working.count { jobs[it.app.id] !is JobState.Failed } > 1) { Spacer(Modifier.height(10.dp)); Btn("Stop all", Modifier.fillMaxWidth(), Fill.Close, false) { Installer.cancelAll() } }
                }
            }
            if (working.isNotEmpty()) { item(key = "l1") { Label("In progress") }; appList(working, "work", go) }
            if (ready.isNotEmpty()) { item(key = "l2") { Label("Ready") }; appList(ready, "ready", go, true) }
            if (recent.isNotEmpty()) { item(key = "l3") { Label("Newest versions") }; appList(recent, "recent", go) }
            item(key = "history") { Spacer(Modifier.height(12.dp)); Btn("What the Store installed", Modifier.fillMaxWidth(), Fill.History, false) { go.open("history") } }
        }
    }
}

@Composable
fun DetailPage(id: String, from: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val s = Repo.apps.firstOrNull { it.app.id == id }
    if (s == null) { LaunchedEffect(Unit) { onBack() }; return }
    val rel = s.latest; val inst = Repo.installed[s.app.pkg]; val job = Installer.jobs[id]
    val i = s.app.no.takeIf { it > 0 } ?: id.length
    Column(Modifier.fillMaxSize()) {
        PageTop(s.app.name, onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Notices()
            Card(fill = if (pastel) Blocks.fill(i, look.dark).c else null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(s.app, 86.dp, Modifier.fly("$from-$id"))
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        T(s.app.name, 21.sp, bold = true)
                        val top = listOf(if (s.app.no > 0) "No. ${s.app.no}" else "", s.app.cat).filter { it.isNotEmpty() }.joinToString("  ·  ")
                        if (top.isNotEmpty()) T(top, 13.sp, if (pastel) Blocks.deep(i, look.dark).c else look.accent.c, true, Modifier.padding(top = 4.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
                AnimatedVisibility(job != null && job !is JobState.Failed) {
                    Column {
                        if (job is JobState.Downloading) Line(job.part, Modifier.padding(bottom = 8.dp), back = look.text.c.copy(alpha = 0.1f))
                        T(jobLine(job), 13.5.sp, bold = true); Spacer(Modifier.height(12.dp))
                    }
                }
                if (job is JobState.Failed) { T(job.msg, 13.5.sp, look.bad.c); Spacer(Modifier.height(12.dp)) }
                ActionBtn(s, true)
                val half = Installer.halfway[id] ?: 0
                if (job == null && half > 0 && Repo.action(s) != Action.OPEN) Muted("${Fmt.size(half)} of ${Fmt.size(rel?.size ?: 0)} is already here.", modifier = Modifier.padding(top = 8.dp))
                if (inst != null && id != SELF_ID && Repo.action(s) == Action.UPDATE && job == null) { Spacer(Modifier.height(9.dp)); Btn("Open", Modifier.fillMaxWidth(), strong = false) { Installer.open(ctx, s.app.pkg) } }
            }
            if (s.app.about.isNotBlank()) { Label("About"); Card { T(s.app.about, 15.sp) } }
            if (rel != null) {
                Label("What's new" + rel.version.let { if (it.isBlank()) "" else " in $it" })
                Card { if (rel.notes.isBlank()) Muted("This version came without notes.", 14.sp) else T(rel.notes, 14.sp) }
            }
            if (s.app.note.isNotBlank()) { Label("Good to know"); Card { T(s.app.note, 14.sp) } }
            Label("Details")
            Card {
                val rows = listOf("Newest version" to (rel?.label() ?: "Not built yet"), "Size" to Fmt.size(rel?.size ?: 0), "Came out" to Fmt.time(s.at),
                    "On this phone" to (inst?.label() ?: "Not installed"), "Package" to s.app.pkg).filter { it.second.isNotEmpty() }
                rows.forEach { (a, b) -> Row(Modifier.fillMaxWidth().padding(vertical = 7.dp)) { Muted(a, 13.5.sp); Spacer(Modifier.width(16.dp)); T(b, 13.5.sp, bold = true, modifier = Modifier.weight(1f), align = TextAlign.End) } }
            }
            if (inst != null && id != SELF_ID && (job == null || job is JobState.Failed)) {
                Spacer(Modifier.height(14.dp))
                Btn("Uninstall", Modifier.fillMaxWidth(), Fill.Delete, false, look.bad.c) { Installer.uninstall(ctx, s.app.pkg) }
            }
            Spacer(Modifier.navigationBarsPadding().height(28.dp))
        }
    }
}

@Composable
fun HistoryPage(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val list = remember { History.load(ctx) }
    Column(Modifier.fillMaxSize()) {
        PageTop("What the Store installed", onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp)) {
            if (list.isEmpty()) item { Card { T("Nothing yet", 16.sp, bold = true); Muted("Every install and update is written here.") } }
            itemsIndexed(list) { i, h -> Slice(i == 0, i == list.lastIndex) {
                Row(Modifier.fillMaxWidth().padding(vertical = 11.dp)) {
                    Dot(if (h.ok) look.good.c else look.bad.c, Modifier.padding(top = 0.dp).align(Alignment.CenterVertically)); Spacer(Modifier.width(13.dp))
                    Column { T("${h.name} ${h.version}".trim(), 15.sp, bold = true); Muted("${Fmt.time(h.at)}  ·  ${h.note}") }
                }
            } }
        }
    }
}
