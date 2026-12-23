package bd.shad.store

import android.os.Build
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons.AutoMirrored.Filled as Auto
import androidx.compose.material.icons.Icons.Filled as Fill
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

/** How the Store looks, as the pages need it. A change is kept at once. */
class Appearance {
    var style by mutableIntStateOf(Prefs.style); private set
    var id by mutableStateOf(Prefs.look); private set
    /** 0 = as the phone, 1 = light, 2 = dark */
    var mode by mutableIntStateOf(Prefs.theme); private set
    fun mode(m: Int) { mode = m; Prefs.theme = m }
    fun look(i: String) { id = i; Prefs.look = i }
    /** Pastel and Bento come in their own colours; any colours can still be picked after that. */
    fun style(s: Int) { style = s; Prefs.style = s; if (s == Style.PASTEL) look("pastel") else if (s == Style.BENTO) look("chalk") }
}

@Composable
private fun Page(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    PageTop(title, onBack)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) { content(); Spacer(Modifier.navigationBarsPadding().height(28.dp)) }
}

@Composable
private fun Row2(title: String, sub: String, trailing: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { T(title, 15.sp, bold = true); if (sub.isNotEmpty()) Muted(sub, modifier = Modifier.padding(top = 2.dp)) }
    Spacer(Modifier.width(12.dp)); trailing()
}

@Composable
private fun Door(icon: ImageVector, i: Int, title: String, sub: String, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().press(onClick = onClick).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
    Tag(icon, i); Spacer(Modifier.width(13.dp))
    Column(Modifier.weight(1f)) { T(title, 15.sp, bold = true); Muted(sub) }
    Icon(Auto.KeyboardArrowRight, null, Modifier.size(22.dp), look.muted.c)
}

@Composable
private fun Tag(icon: ImageVector, i: Int) {
    val col = if (pastel) Blocks.deep(i, look.dark).c else look.accent.c
    Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(col.copy(alpha = 0.14f)), Alignment.Center) { Icon(icon, null, Modifier.size(21.dp), col) }
}

@Composable
fun SettingsPage(ap: Appearance, go: Go, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var check by remember { mutableStateOf(Prefs.autoCheck) }
    var auto by remember { mutableStateOf(Prefs.autoUpdate) }
    var mobile by remember { mutableStateOf(Prefs.autoMobile) }
    var freed by remember { mutableStateOf("") }
    val self = Repo.apps.firstOrNull { it.app.id == SELF_ID }
    // Read again when the page is drawn after coming back from the phone's settings.
    val allowed = remember(Installer.seen) { Installer.canInstall(ctx) }
    val notes = remember(Installer.seen) { Checker.canNotify(ctx) }
    Page("Settings", onBack) {
        Card {
            T("App update", 16.sp, bold = true)
            Row2("SYED Store ${BuildConfig.VERSION_NAME}", when {
                Repo.refreshing -> "Looking for a new version…"
                self?.latest != null && self.latest.build > BuildConfig.VERSION_CODE -> "${self.latest.label()} is ready, ${Fmt.size(self.latest.size)}. Your settings stay."
                else -> "You have the newest version. ${Fmt.ago(Repo.checkedAt)}."
            }) { if (self == null || self.latest == null || self.latest.build <= BuildConfig.VERSION_CODE) Btn("Check", strong = false, small = true, onClick = go.refresh) }
            if (self?.latest != null && self.latest.build > BuildConfig.VERSION_CODE) {
                (Installer.jobs[SELF_ID])?.let { j -> if (j is JobState.Downloading) Line(j.part, Modifier.padding(vertical = 6.dp)); T(jobLine(j), 13.sp, if (j is JobState.Failed) look.bad.c else look.text.c); Spacer(Modifier.height(8.dp)) }
                ActionBtn(self, true)
            }
        }
        Spacer(Modifier.height(12.dp))
        Card {
            T("Appearance", 16.sp, bold = true)
            Door(Fill.Palette, 0, "Appearance", "${Style.name(ap.style)}  ·  ${look.name}  ·  ${listOf("As the phone", "Light", "Dark")[ap.mode]}") { go.open("look") }
            Door(Fill.Widgets, 1, "Arrange boxes", "Show, hide, move and resize the boxes of the first page") { go.open("board") }
        }
        Spacer(Modifier.height(12.dp))
        Card {
            T("Updates", 16.sp, bold = true)
            Row2("Look for new versions", "Every 6 hours. Tells you about updates and new apps.") { Toggle(check, "Look for new versions") { check = it; Prefs.autoCheck = it; Checker.schedule(ctx) } }
            Row2("Update apps by themselves", if (Build.VERSION.SDK_INT >= 31) "With no question, for apps that came through the Store. Others ask once." else "This phone's Android asks for each update, so you get a notification.") {
                Toggle(auto, "Update apps by themselves") { auto = it; Prefs.autoUpdate = it } }
            Row2("Also on mobile data", "Off: updates that start by themselves wait for Wi-Fi.") { Toggle(mobile, "Also on mobile data") { mobile = it; Prefs.autoMobile = it } }
        }
        Spacer(Modifier.height(12.dp))
        Card {
            T("Permissions", 16.sp, bold = true)
            Row2("Install apps", "The Store can't install anything without it.") { Btn(if (allowed) "Allowed" else "Allow", strong = allowed, small = true) { if (!allowed) runCatching { Installer.askPermission(ctx) } } }
            Row2("Notifications", "To tell you about updates.") { Btn(if (notes) "Allowed" else "Allow", strong = notes, small = true) { if (!notes) Checker.askNotify(ctx) } }
        }
        Spacer(Modifier.height(12.dp))
        Card {
            T("Storage", 16.sp, bold = true)
            Door(Fill.History, 3, "What the Store installed", "Every install and update") { go.open("history") }
            Row2("Downloaded files", freed.ifEmpty { "They go away by themselves after an install." }) { Btn("Clear", strong = false, small = true) {
                val b = Installer.clearDownloads(ctx); freed = if (b > 0) "Freed ${Fmt.size(b)}." else if (Installer.busy) "An app is being installed now." else "Nothing to clear." } }
        }
        T("Developed by Syed MD Shad\nShad.Linux@Gmail.Com\n+8801756684429", 12.5.sp, look.muted.c, modifier = Modifier.fillMaxWidth().padding(top = 26.dp), align = TextAlign.Center)
    }
}

@Composable
fun LookPage(ap: Appearance, onBack: () -> Unit) {
    val ctx = LocalContext.current
    Page("Appearance", onBack) {
        Card {
            T("Layout", 16.sp, bold = true)
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
                Style.LIST.forEach { s ->
                    Column(Modifier.weight(1f).semantics { selected = ap.style == s }.press(label = Style.name(s)) { ap.style(s) }) {
                        LayoutPicture(s, ap.style == s)
                        T(Style.name(s), 13.5.sp, if (ap.style == s) look.accent.c else look.text.c, true, Modifier.padding(top = 7.dp), 1)
                        Muted(Style.about(s), 11.5.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Card {
            T("Light or dark", 16.sp, bold = true); Spacer(Modifier.height(12.dp))
            Segments(listOf("Light", "Dark", "As the phone"), listOf(1, 2, 0).indexOf(ap.mode)) { ap.mode(listOf(1, 2, 0)[it]) }
            if (Looks.onlyDark(ap.id)) Muted("${look.name} is dark only.", modifier = Modifier.padding(top = 9.dp))
        }
        Spacer(Modifier.height(12.dp))
        Card {
            T("Colours", 16.sp, bold = true)
            Looks.ids.chunked(2).forEach { two ->
                Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp)) {
                    two.forEach { id ->
                        val dark = look.dark; val l = remember(id, dark) { Looks.of(ctx, id, dark) }; val on = id == ap.id
                        Column(Modifier.weight(1f).semantics { selected = on }.press(label = l.name) { ap.look(id) }) {
                            CompositionLocalProvider(LocalLook provides l) {
                                Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(18.dp))) {
                                    Backdrop()
                                    Column(Modifier.padding(10.dp).fillMaxWidth().surface(RoundedCornerShape((l.radius / 2).dp)).padding(10.dp)) {
                                        T("Update", 12.sp, bold = true); Spacer(Modifier.height(7.dp)); Line(0.65f, thick = 5.dp); Spacer(Modifier.height(9.dp))
                                        Box(Modifier.size(46.dp, 15.dp).clip(RoundedCornerShape(l.chip.coerceAtMost(8).dp)).background(l.fill1.c))
                                    }
                                }
                            }
                            T(l.name + if (on) "  ✓" else "", 13.5.sp, if (on) look.accent.c else look.text.c, true, Modifier.padding(top = 6.dp, start = 4.dp), 1)
                        }
                    }
                    if (two.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LayoutPicture(s: Int, on: Boolean) {
    val l = look; val pas = s == Style.PASTEL
    Canvas(Modifier.fillMaxWidth().height(128.dp).border(if (on) 2.5.dp else 1.dp, if (on) l.accent.c else l.track.c, RoundedCornerShape(16.dp)).padding(9.dp)) {
        val g = 5.dp.toPx(); val w = size.width; val hw = (w - g) / 2; val r = CornerRadius(7.dp.toPx())
        fun box(i: Int, x: Float, y: Float, bw: Float, h: Float) {
            drawRoundRect(if (pas) Blocks.fill(i, l.dark).c else l.track.c, Offset(x, y), Size(bw, h), r)
            val ink = if (pas) Blocks.deep(i, l.dark).c else if (s == Style.DASH) l.muted.c else l.text.c
            drawRoundRect(ink, Offset(x + g, y + g * 1.3f), Size(bw * (if (s == Style.DASH) 0.6f else 0.4f), g * (if (s == Style.DASH) 0.45f else 0.9f)), r)
            if (s == Style.DASH) for (k in 1..2) drawRoundRect(l.accent.c, Offset(x + g, y + g * (1.3f + k * 1.3f)), Size(bw * (0.75f - k * 0.18f), g * 0.4f), r)
        }
        val h = (size.height - 3 * g) / 4.2f
        box(0, 0f, 0f, w, h * 1.2f); box(1, 0f, h * 1.2f + g, hw, h); box(3, hw + g, h * 1.2f + g, hw, h); box(2, 0f, h * 2.2f + 2 * g, w, h); box(4, 0f, h * 3.2f + 3 * g, w, h)
    }
}

@Composable
fun BoardPage(board: List<Place>, onChange: (List<Place>) -> Unit, onBack: () -> Unit) {
    var size by remember { mutableStateOf<String?>(null) }
    var reset by remember { mutableStateOf(false) }
    val now by rememberUpdatedState(board); val change by rememberUpdatedState(onChange)
    val hap = LocalHapticFeedback.current
    val rowH = 66.dp; val px = with(LocalDensity.current) { rowH.toPx() }
    var drag by remember { mutableStateOf<String?>(null) }; var off by remember { mutableFloatStateOf(0f) }
    Page("Arrange boxes", onBack) {
        Card {
            Row {
                Column(Modifier.width(96.dp), Arrangement.spacedBy(4.dp)) {
                    Board.rows(board).forEach { r -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                        r.forEach { p -> val i = Board.ALL.indexOf(p.box); Box(Modifier.weight(1f).height((24 + p.tall * 9).dp).clip(RoundedCornerShape(6.dp)).background(Blocks.fill(i, look.dark).c)) }
                        if (r.size == 1 && !r[0].wide) Spacer(Modifier.weight(1f)) } }
                }
                Spacer(Modifier.width(16.dp))
                Column { T("Your own order", 16.sp, bold = true); Muted("Drag a box by its lines to move it. Turn off what you don't need. The three dots change its size.", modifier = Modifier.padding(top = 5.dp))
                    Muted("Holding a box on the first page opens this page too.", modifier = Modifier.padding(top = 7.dp)) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Card {
            Box(Modifier.fillMaxWidth().height(rowH * board.size)) {
                board.forEachIndexed { i, p ->
                    key(p.box.key) {
                        val mine = drag == p.box.key
                        val y by animateDpAsState(rowH * i, if (mine) snap() else spring(0.8f, 420f), label = "row")
                        Row(Modifier.fillMaxWidth().height(rowH).zIndex(if (mine) 1f else 0f).offset(y = y).graphicsLayer { translationY = if (mine) off else 0f; val z = if (mine) 1.02f else 1f; scaleX = z; scaleY = z },
                            verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp, 48.dp).semantics { contentDescription = "Move ${p.box.name}" }.pointerInput(p.box.key) {
                                detectVerticalDragGestures(onDragStart = { drag = p.box.key; off = 0f; hap.performHapticFeedback(HapticFeedbackType.LongPress) }, onDragEnd = { drag = null; off = 0f }, onDragCancel = { drag = null; off = 0f }) { c, dy ->
                                    c.consume(); off += dy
                                    val at = now.indexOfFirst { it.box.key == p.box.key }; val to = (at + (off / px).roundToInt()).coerceIn(now.indices)
                                    if (to != at) { off -= (to - at) * px; hap.performHapticFeedback(HapticFeedbackType.TextHandleMove); change(now.toMutableList().apply { add(to, removeAt(at)) }) }
                                }
                            }, Alignment.Center) { Icon(Fill.DragHandle, null, Modifier.size(22.dp), look.muted.c) }
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) { T(p.box.name, 15.sp, bold = true, lines = 1); Muted(p.size, 12.sp, lines = 1) }
                            Box(Modifier.size(44.dp).press(label = "Size") { size = p.box.key }.semantics { contentDescription = "Size of ${p.box.name}" }, Alignment.Center) { Icon(Fill.MoreVert, null, Modifier.size(21.dp), look.text.c) }
                            Toggle(p.on, "Show ${p.box.name}") { v -> onChange(board.map { if (it.box === p.box) it.copy(on = v) else it }) }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Btn("Back to the first arrangement", Modifier.fillMaxWidth(), strong = false) { reset = true }
    }
    board.firstOrNull { it.box.key == size }?.let { p ->
        Sheet({ size = null }) {
            T(p.box.name, 18.sp, bold = true); Spacer(Modifier.height(14.dp))
            if (p.box.key != "kinds") { Segments(listOf("Half width", "Full width"), if (p.wide) 1 else 0) { w -> onChange(board.map { if (it.box === p.box) it.copy(wide = w == 1) else it }) }; Spacer(Modifier.height(10.dp)) }
            Segments(listOf("Normal", "Tall", "Extra tall"), p.tall) { t -> onChange(board.map { if (it.box === p.box) it.copy(tall = t) else it }) }
            Spacer(Modifier.height(16.dp)); Btn("Done", Modifier.fillMaxWidth()) { size = null }
        }
    }
    if (reset) Sheet({ reset = false }) {
        T("Put every box back?", 18.sp, bold = true); Muted("Order, sizes and hidden boxes go back to how the Store came.", 14.sp, Modifier.padding(top = 6.dp, bottom = 16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Btn("Cancel", Modifier.weight(1f), strong = false) { reset = false }; Btn("Put back", Modifier.weight(1f)) { reset = false; onChange(Board.read("")) } }
    }
}

@Composable
private fun Sheet(close: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Dialog(close) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(look.radius.dp)).background(look.solid.c).padding(20.dp), content = content)
}
