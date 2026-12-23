package bd.shad.cctv

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

/** A time he wants saved: picked by hand (for example after watching in Hik-Connect), downloaded later. */
data class TimeNote(
    val id: String, val serial: String, val ch: Int, val from: String, val to: String,
    val word: String = "", val jobs: List<String> = emptyList(), val done: Boolean = false,
) {
    val fromT: LocalDateTime get() = LocalDateTime.parse(from)
    val toT: LocalDateTime get() = LocalDateTime.parse(to)
    fun json(): JSONObject = JSONObject().put("id", id).put("serial", serial).put("ch", ch).put("from", from).put("to", to)
        .put("word", word).put("jobs", JSONArray(jobs)).put("done", done)
    companion object {
        fun of(o: JSONObject) = TimeNote(o.getString("id"), o.getString("serial"), o.getInt("ch"), o.getString("from"), o.getString("to"),
            o.optString("word"), o.optJSONArray("jobs")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
            o.optBoolean("done"))
    }
}

/** Saved times, kept in the app's storage so they stay across updates. */
object Notes {
    val list = mutableStateListOf<TimeNote>()
    private lateinit var p: SharedPreferences

    fun init(ctx: Context) {
        if (::p.isInitialized) return
        p = ctx.applicationContext.getSharedPreferences("cctv_notes", Context.MODE_PRIVATE)
        runCatching {
            val a = JSONArray(p.getString("notes", "[]"))
            for (i in 0 until a.length()) list += TimeNote.of(a.getJSONObject(i))
        }
    }

    private fun save() = p.edit().putString("notes", JSONArray().apply { list.forEach { put(it.json()) } }.toString()).apply()

    fun put(n: TimeNote) {
        val i = list.indexOfFirst { it.id == n.id }
        if (i >= 0) list[i] = n else list.add(0, n)
        save()
    }

    fun remove(id: String) { list.removeAll { it.id == id }; save() }

    /** Pending, Waiting, Downloading, Paused, Failed or Done, from the downloads it started. */
    fun status(n: TimeNote): String {
        if (n.jobs.isEmpty()) return if (n.done) "Done" else "Pending"
        val js = Downloads.jobs.filter { it.id in n.jobs }
        if (js.isEmpty()) return if (n.done) "Done" else "Pending"
        return when {
            js.all { it.state == "done" } && js.any { it.dest == "drive" && it.up != "done" } -> "Uploading"
            js.all { it.state == "done" } -> "Done"
            js.any { it.state == "run" || it.state == "convert" } -> "Downloading"
            js.any { it.state == "fail" } -> "Failed"
            js.any { it.state == "pause" } -> "Paused"
            else -> "Waiting"
        }
    }

    fun download(ctx: Context, n: TimeNote) {
        val site = Store.site(n.serial) ?: return
        // A failed or paused earlier try is cleared first, so a note is downloaded once.
        n.jobs.forEach { id -> Downloads.jobs.firstOrNull { it.id == id }?.let { if (it.state != "done") Downloads.remove(id) } }
        val mins = java.time.Duration.between(n.fromT, n.toT).toMinutes()
        val ids = Downloads.add(ctx, site, n.ch, n.fromT, n.toT, if (mins <= 180) 180 else 60, Drive.defaultDest(ctx))
        put(n.copy(jobs = ids, done = false))
    }

    fun pending(): List<TimeNote> = list.filter { status(it) in setOf("Pending", "Failed") }
}

@Composable
fun NotesScreen() {
    val ctx = LocalContext.current
    var edit by remember { mutableStateOf<TimeNote?>(null) }
    var adding by remember { mutableStateOf(false) }
    val all = Notes.list.toList()
    PageColumn {
        TopBar("Saved times", sub = if (all.isEmpty()) "Times to download later" else "${Notes.pending().size} waiting to download",
            onBack = { Nav.back() }) {
            RoundIcon(Icons.Rounded.Add, "Add a time", { adding = true }, tint = Lime)
        }
        val waiting = Notes.pending()
        var dest by remember { mutableStateOf(Drive.defaultDest(ctx)) }
        if (waiting.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 16.dp)) { DestPick(dest) { dest = it; Drive.setDefaultDest(ctx, it) } }
            Gap(10)
            SignalButton("Download all ${waiting.size}", Modifier.fillMaxWidth().padding(horizontal = 16.dp), icon = Icons.Rounded.CloudDownload) {
                waiting.forEach { Notes.download(ctx, it) }
            }
            Gap(12)
        }
        if (all.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    InfoLine("Add the times you want: pick the recorder, camera, day and minutes. They wait here until you tap Download.")
                    Gap(16)
                    SignalButton("Add a time", icon = Icons.Rounded.Add) { adding = true }
                }
            }
            return@PageColumn
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(all, key = { it.id }) { n -> NoteCard(n, { edit = n }) }
        }
    }
    if (adding) NoteEditor(null) { adding = false }
    edit?.let { n -> NoteEditor(n) { edit = null } }
}

@Composable
private fun NoteCard(n: TimeNote, onEdit: () -> Unit) {
    val ctx = LocalContext.current
    val site = Store.site(n.serial)
    val st = Notes.status(n)
    if (st == "Done" && !n.done) SideEffect { Notes.put(n.copy(done = true)) }
    Glass(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${site?.name ?: "Recorder"} · ${site?.camName(n.ch) ?: "Camera ${n.ch}"}", color = Ink, fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${DAY.format(n.fromT)} · ${HM.format(n.fromT)} to ${HM.format(n.toT)}", color = InkSoft, fontSize = 13.sp)
                if (n.word.isNotBlank()) Text(n.word, color = Cyan, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Chip(st, when (st) { "Done" -> Lime; "Failed" -> LiveRed; "Downloading" -> Cyan; "Pending" -> Amber; else -> InkDim })
        }
        Gap(10)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (st) {
                "Pending", "Failed" -> GhostButton(if (st == "Failed") "Try again" else "Download", Modifier.weight(1f), Icons.Rounded.CloudDownload, color = Lime) {
                    Notes.download(ctx, n)
                }
                "Done" -> GhostButton("Open downloads", Modifier.weight(1f), Icons.Rounded.CloudDownload) { Nav.go(Page.Downloads) }
                else -> GhostButton("See progress", Modifier.weight(1f), Icons.Rounded.CloudDownload) { Nav.go(Page.Downloads) }
            }
            GhostButton("Edit", Modifier.weight(0.7f), Icons.Rounded.Edit, color = InkSoft) { onEdit() }
            RoundIcon(Icons.Rounded.Delete, "Delete", { Notes.remove(n.id) }, tint = InkSoft, size = 46)
        }
    }
}

/** Add or change a saved time. Everything is picked by tapping; the short word is the only typing, and it is optional. */
@Composable
fun NoteEditor(old: TimeNote?, start: TimeNote? = null, onClose: () -> Unit) {
    val seed = old ?: start
    val sites = Store.sites.toList()
    var serial by remember { mutableStateOf(seed?.serial ?: sites.firstOrNull()?.serial ?: "") }
    val site = Store.site(serial)
    val cams = site?.shownCams() ?: emptyList()
    var ch by remember { mutableStateOf(seed?.ch ?: cams.firstOrNull()?.ch ?: 1) }
    var day by remember { mutableStateOf(seed?.fromT?.toLocalDate() ?: LocalDate.now()) }
    var fromT by remember { mutableStateOf(seed?.fromT?.toLocalTime() ?: LocalTime.now().withSecond(0).withNano(0).minusMinutes(10)) }
    var toT by remember { mutableStateOf(seed?.toT?.toLocalTime() ?: fromT.plusMinutes(10)) }
    var word by remember { mutableStateOf(seed?.word ?: "") }
    var step by remember { mutableStateOf(0) }
    var cal by remember { mutableStateOf(false) }
    val from = day.atTime(fromT)
    var to = day.atTime(toT)
    if (!to.isAfter(from)) to = to.plusDays(1)
    val mins = java.time.Duration.between(from, to).toMinutes()
    if (cal && site != null) { RecCalendar(site, ch, day, { day = it; cal = false }) { cal = false }; return }
    AlertDialog(onDismissRequest = onClose, containerColor = NightHi,
        title = { Text(if (old == null) "Save a time" else "Change saved time", color = Ink) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Recorder", color = InkSoft, fontSize = 12.sp); Gap(4)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(sites, key = { it.serial }) { s ->
                        Pick(s.name, s.serial == serial) { serial = s.serial; ch = s.shownCams().firstOrNull()?.ch ?: 1 }
                    }
                }
                Gap(10)
                Text("Camera", color = InkSoft, fontSize = 12.sp); Gap(4)
                for (row in cams.chunked(3)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (c in row) Box(Modifier.weight(1f)) { Pick(site?.camName(c.ch) ?: "Camera ${c.ch}", c.ch == ch, Modifier.fillMaxWidth()) { ch = c.ch } }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Gap(6)
                }
                Gap(4)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(GlassFill).clickable { cal = true }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CalendarMonth, null, tint = Lime, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(DAY.format(day), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("Change", color = Lime, fontSize = 13.sp)
                }
                Gap(6)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.weight(1f)) { Pick("Today", day == LocalDate.now(), Modifier.fillMaxWidth()) { day = LocalDate.now() } }
                    Box(Modifier.weight(1f)) { Pick("Yesterday", day == LocalDate.now().minusDays(1), Modifier.fillMaxWidth()) { day = LocalDate.now().minusDays(1) } }
                }
                Gap(10)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((i, l) in listOf("From", "To").withIndex()) {
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (step == i) Lime.copy(alpha = 0.18f) else GlassFill)
                            .clickable { step = i }.padding(10.dp), contentAlignment = Alignment.Center) {
                            Text("$l  ${HM.format(if (i == 0) from else to)}", color = if (step == i) Lime else Ink, fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                Gap(10)
                if (step == 0) TimePick(fromT) { fromT = it } else TimePick(toT) { toT = it }
                Gap(8)
                InfoLine("${HM.format(from)} to ${HM.format(to)} (${if (mins >= 60) "${mins / 60} h " else ""}${mins % 60} min)")
                Gap(8)
                Field(word, { word = it.take(60) }, "Short note (optional)")
            }
        },
        confirmButton = {
            TextButton(enabled = site != null && mins in 1..(24 * 60), onClick = {
                val n = TimeNote(old?.id ?: UUID.randomUUID().toString(), serial, ch, from.toString(), to.toString(), word.trim(),
                    if (old != null && old.from == from.toString() && old.to == to.toString() && old.ch == ch && old.serial == serial) old.jobs else emptyList(),
                    old?.done == true && old.from == from.toString() && old.to == to.toString())
                Notes.put(n); onClose()
            }) { Text("Save", color = Lime) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel", color = InkSoft) } })
}

@Composable
private fun Pick(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(if (on) Lime else GlassFill2).clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (on) Night else Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
