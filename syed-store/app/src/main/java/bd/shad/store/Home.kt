package bd.shad.store

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.Icons.Filled as Fill
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** What a page can ask the frame around it to do. */
class Go(val app: (id: String, from: String) -> Unit, val list: (Show, String?) -> Unit, val updates: () -> Unit, val open: (String) -> Unit, val refresh: () -> Unit)

/** Something is wrong or waits for you; each line says what to do. */
@Composable
fun Notices(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Column(modifier) {
        AnimatedVisibility(Repo.error.isNotBlank()) { Note(Fill.CloudOff, look.warn.c, Repo.error) }
        AnimatedVisibility(Installer.message.isNotBlank()) { Note(Fill.Info, look.accent.c, Installer.message) { Installer.message = "" } }
        AnimatedVisibility(Installer.pendingConfirm != null && Installer.jobs.values.any { it == JobState.WaitingYou }) {
            Card(Modifier.padding(bottom = 10.dp), pad = 14.dp) {
                T("The phone asks if it may install the app.", 14.sp)
                Spacer(Modifier.height(10.dp))
                Btn("Show its question", small = true) { Installer.showConfirm(ctx) }
            }
        }
    }
}

@Composable
private fun Note(icon: ImageVector, col: Color, text: String, close: (() -> Unit)? = null) {
    Card(Modifier.padding(bottom = 10.dp), pad = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(22.dp), col); Spacer(Modifier.width(12.dp))
            T(text, 13.5.sp, modifier = Modifier.weight(1f))
            if (close != null) RoundBtn(Fill.Close, "Close", close)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Pull(refresh: () -> Unit, content: @Composable () -> Unit) =
    PullToRefreshBox(Repo.refreshing, refresh, Modifier.fillMaxSize()) { content() }

@Composable
fun HomePage(board: List<Place>, go: Go) {
    val rows = remember(board) { Board.rows(board) }
    Pull(go.refresh) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = barSpace)) {
            item(key = "notes") { Notices() }
            if (rows.isEmpty()) item { Card { T("Every box is hidden.", 15.sp, bold = true); Muted("Settings, Arrange boxes brings them back.") } }
            items(rows, key = { r -> r.joinToString("+") { it.box.key } }) { row ->
                Row(Modifier.animateItem().fillMaxWidth().padding(bottom = 10.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) {
                    row.forEach { p -> Tile(p, go, Modifier.weight(1f).fillMaxHeight()) }
                    if (row.size == 1 && !row[0].wide) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

private fun colour(key: String) = when (key) { "updates" -> 0; "phone" -> 1; "fresh" -> 3; "latest" -> 2; "kinds" -> 4; "missing" -> 2; else -> 1 }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(p: Place, go: Go, modifier: Modifier) {
    val l = look; val pas = pastel; val k = p.box.key; val style = LocalStyle.current
    val deep = if (pas) Blocks.deep(colour(k), l.dark).c else l.accent.c
    val fill = if (pas) Blocks.fill(colour(k), l.dark).c else null
    val back = if (pas) l.text.c.copy(alpha = 0.11f) else l.track.c
    val touch: () -> Unit = when (k) {
        "updates" -> go.updates; "phone" -> ({ go.list(Show.ON_PHONE, null) }); "fresh" -> go.updates; "latest" -> go.updates
        "kinds" -> ({ go.list(Show.ALL, null) }); "missing" -> ({ go.list(Show.NOT_YET, null) }); else -> ({ go.open("history") })
    }
    val h = (if (p.wide) 148 else 172) + p.tall * 56
    val shape = RoundedCornerShape(l.radius.dp)
    Box(modifier.heightIn(min = h.dp).combinedClickable(remember { MutableInteractionSource() }, null, onLongClickLabel = "Arrange boxes", onLongClick = { go.open("board") }, onClick = touch).surface(shape, fill)) {
        if (pas) Art(k, if (p.wide) 58.dp else 38.dp, Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp))
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            // The quiet style names the box in grey, the others in black.
            T(p.box.name, 13.5.sp, if (style == Style.DASH) l.muted.c else l.text.c, true, Modifier.padding(end = if (pas) (if (p.wide) 66.dp else 40.dp) else 0.dp), lines = if (pas && !p.wide) 2 else 1)
            Spacer(Modifier.height(6.dp))
            when (k) {
                "updates" -> Updates(p, go, deep, back)
                "phone" -> OnPhone(p, deep, back)
                "fresh" -> { val f = Repo.visible().filter { System.currentTimeMillis() - it.at < WEEK && it.app.id != SELF_ID }.sortedByDescending { it.at }
                    Roll("${f.size}", 30.sp); Muted(if (f.size == 1) "new version" else "new versions"); Spacer(Modifier.height(10.dp)); IconsRow(f.take(if (p.wide) 6 else 3), f.size, "fresh", go) }
                "latest" -> { val f = Repo.visible().filter { it.latest != null && it.app.id != SELF_ID }.sortedByDescending { it.at }.take(3 + p.tall)
                    if (pas && p.wide) Spacer(Modifier.height(26.dp))   // room for the drawing
                    if (f.isEmpty()) Muted("Nothing here yet"); f.forEach { Small(it, p.wide, go) } }
                "kinds" -> Kinds(go)
                "missing" -> { val f = Repo.visible().filter { Repo.installed[it.app.pkg] == null }.sortedByDescending { it.at }
                    Roll("${f.size}", 30.sp); Muted(if (f.isEmpty()) "You have them all" else if (f.size == 1) "app to install" else "apps to install"); Spacer(Modifier.height(10.dp)); IconsRow(f.take(if (p.wide) 6 else 3), f.size, "missing", go) }
                else -> { val ctx = LocalContext.current; val last = remember(Installer.jobs.size, Repo.checkedAt) { History.load(ctx).filter { it.ok }.take(if (p.wide) 3 + p.tall else 2 + p.tall) }
                    if (last.isEmpty()) Muted("Nothing yet")
                    last.forEach { h2 -> T(h2.name.removePrefix("SYED "), 15.sp, bold = true, modifier = Modifier.padding(top = 4.dp), lines = 1); Muted(Fmt.time(h2.at), 12.sp, lines = 1) } }
            }
        }
    }
}

@Composable
private fun Updates(p: Place, go: Go, deep: Color, back: Color) {
    val ctx = LocalContext.current
    val ups = Repo.updates()
    val job = Repo.apps.firstOrNull { Installer.jobs[it.app.id].let { j -> j != null && j !is JobState.Queued && j !is JobState.Failed } }
    if (job != null) {
        val j = Installer.jobs[job.app.id]
        T(job.app.name, 20.sp, bold = true, lines = 1, modifier = Modifier.padding(end = 60.dp))
        Muted(jobLine(j)); Spacer(Modifier.height(12.dp))
        Line((j as? JobState.Downloading)?.part ?: 1f, color = deep, back = back)
        val more = Installer.jobs.values.count { it == JobState.Queued }
        if (more > 0) Muted("$more more after this one", modifier = Modifier.padding(top = 8.dp))
    } else {
        Row(verticalAlignment = Alignment.Bottom) {
            Roll("${ups.size}", 40.sp)
            Spacer(Modifier.width(10.dp))
            Muted(if (ups.isEmpty()) "Everything is up to date" else "ready to install", 13.sp, Modifier.padding(bottom = 9.dp))
        }
        Spacer(Modifier.height(8.dp))
        if (ups.isEmpty()) Muted(if (Repo.refreshing) "Looking for new versions…" else Fmt.ago(Repo.checkedAt))
        else {
            IconsRow(ups.take(if (p.wide) 7 else 3), ups.size, "updates", go)
            Spacer(Modifier.height(14.dp))
            Btn(if (p.wide) "Update all  ·  ${Fmt.size(ups.sumOf { it.latest?.size ?: 0 })}" else "Update all", Modifier.fillMaxWidth(), Fill.SystemUpdate) { Installer.enqueue(ctx, ups) }
        }
    }
}

@Composable
private fun OnPhone(p: Place, deep: Color, back: Color) {
    val all = Repo.visible(); val here = all.count { Repo.installed[it.app.pkg] != null }
    val ring = if (p.tall > 0) 112.dp else 92.dp
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.Center, Alignment.CenterVertically) {
        Ring(if (all.isEmpty()) 0f else here.toFloat() / all.size, deep, back, ring) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) { Roll("$here", 24.sp); Muted("of ${all.size}", 11.5.sp) }
        }
        if (p.wide) { Spacer(Modifier.width(24.dp)); Column { T("${all.size} apps in the Store", 14.sp, bold = true); Muted("${all.size - here} not on this phone") } }
    }
}

@Composable
private fun IconsRow(l: List<StoreApp>, all: Int, from: String, go: Go) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        l.forEach { AppIcon(it.app, 36.dp, Modifier.fly("$from-${it.app.id}").press(label = it.app.name) { go.app(it.app.id, from) }) }
        if (all > l.size) Muted("+${all - l.size}", 12.5.sp)
    }
}

@Composable
private fun Small(s: StoreApp, wide: Boolean, go: Go) {
    Row(Modifier.fillMaxWidth().press { go.app(s.app.id, "latest") }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(s.app, 34.dp, Modifier.fly("latest-${s.app.id}")); Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) { T(s.shortName(), 14.sp, bold = true, lines = 1); if (!wide) Muted(Fmt.day(s.at), 11.5.sp) }
        if (wide) { Muted(listOf(s.latest!!.version, Fmt.day(s.at)).filter { it.isNotEmpty() }.joinToString("  ·  "), 12.5.sp) }
    }
}

@Composable
private fun Kinds(go: Go) {
    val kinds = Repo.kinds()
    // A grid of our own: the pair of boxes in a row asks for heights that a flowing row cannot give.
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 30.dp.takeIf { pastel } ?: 4.dp)) {
        kinds.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (name, n) ->
                    Row(Modifier.weight(1f).press { go.list(Show.ALL, name) }.clip(RoundedCornerShape(look.chip.coerceAtMost(18).dp))
                        .background(if (pastel) look.card1.c.copy(alpha = if (look.dark) 0.5f else 0.75f) else look.track.c).padding(horizontal = 10.dp, vertical = 11.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        T(name, 13.sp, bold = true, lines = 1, modifier = Modifier.weight(1f)); Muted("$n", 12.sp)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** What is going on with an app, in a few words. */
fun jobLine(j: JobState?): String = when (j) {
    is JobState.Downloading -> if (j.done == 0L && j.perSecond == 0L) "Starting the download"
        else "${Fmt.size(j.done).ifEmpty { "0 MB" }} of ${Fmt.size(j.total)}" + (if (j.perSecond > 0) "  ·  ${Fmt.size(j.perSecond)}/s" else "")
    JobState.Checking -> "Checking the file"
    JobState.Installing -> "Installing"
    JobState.WaitingYou -> "Waiting for your OK"
    JobState.Queued -> "Waiting for its turn"
    is JobState.Failed -> j.msg
    null -> ""
}

@Composable
fun Dot(col: Color, modifier: Modifier = Modifier) = Box(modifier.size(8.dp).clip(CircleShape).background(col))
