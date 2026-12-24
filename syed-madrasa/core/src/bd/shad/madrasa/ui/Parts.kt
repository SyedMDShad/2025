package bd.shad.madrasa.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp

val R20 = RoundedCornerShape(20.dp)
val R14 = RoundedCornerShape(14.dp)

@Composable fun Gap(h: Int) = Spacer(Modifier.height(h.dp))
@Composable fun GapW(w: Int) = Spacer(Modifier.width(w.dp))

/** A page: a slim bar on top that shows the title once the big one scrolled away, and a list under it. */
@Composable
fun Page(title: String, sub: String = "", root: Boolean = false, big: Boolean = true, acts: Boolean = true, solid: Boolean = false, actions: @Composable RowScope.() -> Unit = {}, bottom: (@Composable () -> Unit)? = null, state: LazyListState = rememberLazyListState(), content: LazyListScope.() -> Unit) {
    val scrolled by remember { derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 90 } }
    val barTitle = !big || scrolled
    Column(Modifier.fillMaxSize().background(C.bg).windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        val line = C.line
        Row(Modifier.fillMaxWidth().height(if (root && !acts) 26.dp else 56.dp).drawBehind { if (scrolled) drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!root) IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { Nav.back() } else GapW(14)
            Box(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                androidx.compose.animation.AnimatedVisibility(barTitle, enter = fadeIn(tween(160)), exit = fadeOut(tween(120))) { Text(title, style = T.head, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            actions()
        }
        val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Box(Modifier.weight(1f).imePadding()) {
            LazyColumn(Modifier.fillMaxSize(), state, contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = nav + if (bottom != null || root) 110.dp else 40.dp)) {
                if (big) item(key = "title") {
                    Column(Modifier.padding(start = 2.dp, bottom = 14.dp)) {
                        Text(title, style = T.display, modifier = Modifier.semantics { heading() })
                        if (sub.isNotBlank()) Text(sub, style = T.small, color = C.soft, modifier = Modifier.padding(top = 2.dp))
                    }
                }
                content()
            }
            val bg = C.bg
            if (!root && nav > 0.dp && !solid) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(nav).background(bg.copy(alpha = .94f)))
            if (bottom != null && solid) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(104.dp + nav).background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to bg.copy(alpha = 0f), 0.35f to bg, 1f to bg)))
            if (bottom != null) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().then(if (root) Modifier.padding(bottom = 76.dp) else Modifier).navigationBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp), contentAlignment = Alignment.BottomEnd) { bottom() }
        }
    }
}
fun many(n: Int, what: String) = "$n $what" + if (n == 1) "" else "s"
/** While the first records are being read. */
@Composable fun Loading(title: String = "", root: Boolean = false) = Page(title, root = root) { }

@Composable fun Section(text: String, action: String = "", onAction: () -> Unit = {}) = Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 8.dp, start = 2.dp).heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(text, style = T.title, modifier = Modifier.weight(1f).semantics { heading() })
    if (action.isNotBlank()) TextBtn(action, onClick = onAction)
}

@Composable
fun Card(modifier: Modifier = Modifier, pad: Int = 16, color: Color = C.card, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(R20).background(color).border(1.dp, C.line, R20).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(pad.dp), content = content)

/** One line of a list; lines that belong together share one card. */
@Composable
fun Line(title: String, sub: String = "", first: Boolean = true, last: Boolean = true, trail: String = "", trailColor: Color = Color.Unspecified, trailSub: String = "", lead: (@Composable () -> Unit)? = null, end: (@Composable () -> Unit)? = null, strike: Boolean = false, onClick: (() -> Unit)? = null) {
    val sh = RoundedCornerShape(if (first) 20.dp else 0.dp, if (first) 20.dp else 0.dp, if (last) 20.dp else 0.dp, if (last) 20.dp else 0.dp)
    val line = C.line; val inset = if (lead != null) 70.dp else 16.dp
    Row(Modifier.fillMaxWidth().clip(sh).background(C.card)
        .drawBehind {
            val w = 1.dp.toPx(); val r = 20.dp.toPx(); val h = w / 2
            // the card's edge, drawn piece by piece so lines join
            drawLine(line, Offset(h, if (first) r else 0f), Offset(h, size.height - if (last) r else 0f), w); drawLine(line, Offset(size.width - h, if (first) r else 0f), Offset(size.width - h, size.height - if (last) r else 0f), w)
            val a = androidx.compose.ui.geometry.Size(2 * r, 2 * r); val st = androidx.compose.ui.graphics.drawscope.Stroke(w)
            if (first) { drawLine(line, Offset(r, h), Offset(size.width - r, h), w); drawArc(line, 180f, 90f, false, Offset(h, h), a, style = st); drawArc(line, 270f, 90f, false, Offset(size.width - 2 * r - h, h), a, style = st) }
            if (last) { drawLine(line, Offset(r, size.height - h), Offset(size.width - r, size.height - h), w); drawArc(line, 90f, 90f, false, Offset(h, size.height - 2 * r - h), a, style = st); drawArc(line, 0f, 90f, false, Offset(size.width - 2 * r - h, size.height - 2 * r - h), a, style = st) }
            else drawLine(line, Offset(inset.toPx(), size.height), Offset(size.width - 14.dp.toPx(), size.height), w)
        }
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (lead != null) { lead(); GapW(12) }
        Column(Modifier.weight(1f)) {
            Text(title, style = T.head.copy(textDecoration = if (strike) androidx.compose.ui.text.style.TextDecoration.LineThrough else null), color = if (strike) C.soft else C.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (sub.isNotBlank()) Text(sub, style = T.small, color = C.soft, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (trail.isNotBlank()) { GapW(10); Column(horizontalAlignment = Alignment.End) { Text(trail, style = T.money, color = if (trailColor == Color.Unspecified) C.ink else trailColor, textAlign = TextAlign.End, modifier = Modifier.widthIn(max = 150.dp)); if (trailSub.isNotBlank()) Text(trailSub, style = T.tiny, color = C.soft) } }
        if (end != null) { GapW(6); end() }
    }
}
fun <X> LazyListScope.lines(list: List<X>, key: ((X) -> Any)? = null, line: @Composable (x: X, first: Boolean, last: Boolean) -> Unit) = items(list.size, key = key?.let { k -> { i: Int -> k(list[i]) } }) { i -> line(list[i], i == 0, i == list.lastIndex) }

@Composable
fun ArchIcon(icon: ImageVector, size: Dp = 42.dp, bg: Color = C.lapisSoft, fg: Color = C.lapisText) = Box(Modifier.size(size, size * 1.12f).clip(Arch).background(bg), contentAlignment = Alignment.Center) { Icon(icon, null, tint = fg, modifier = Modifier.padding(top = size * 0.12f).size(size * 0.5f)) }

@Composable
fun Avatar(photo: String, name: String, size: Dp = 42.dp) {
    val b = if (photo.isBlank()) null else rememberPhoto(photo, if (size > 60.dp) 400 else 160)
    Box(Modifier.size(size, size * 1.12f).clip(Arch).background(C.brassSoft), contentAlignment = Alignment.Center) {
        if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(name.trim().firstOrNull()?.uppercase() ?: "", style = T.title.copy(fontSize = T.title.fontSize * (size / 42.dp)), color = C.brassText, modifier = Modifier.padding(top = size * 0.1f))
    }
}

@Composable
fun Btn(text: String, icon: ImageVector? = null, modifier: Modifier = Modifier, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val bg = if (danger) C.bad else C.lapis; val fg = if (danger && C.dark) C.bg else Color(0xFFFFFDF6)
    Row(modifier.heightIn(min = 52.dp).clip(R14).background(if (enabled) bg else C.sunk).clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, tint = if (enabled) fg else C.soft, modifier = Modifier.size(20.dp)); GapW(8) }
        Text(text, style = T.head, color = if (enabled) fg else C.soft, textAlign = TextAlign.Center)
    }
}
@Composable
fun SoftBtn(text: String, icon: ImageVector? = null, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Row(modifier.heightIn(min = 48.dp).clip(R14).background(C.lapisSoft).clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, tint = C.lapisText, modifier = Modifier.size(19.dp)); GapW(8) }
        Text(text, style = T.label, color = if (enabled) C.lapisText else C.soft, textAlign = TextAlign.Center)
    }
@Composable
fun TextBtn(text: String, color: Color = C.lapisText, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.heightIn(min = 44.dp).clip(R14).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) { Text(text, style = T.label, color = color) }
@Composable
fun IconBtn(icon: ImageVector, label: String, tint: Color = C.ink, onClick: () -> Unit) =
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint, modifier = Modifier.size(23.dp)) }

/** The main thing to do on a page, floating at the bottom right. */
@Composable
fun AddBtn(text: String, icon: ImageVector = Icons.Rounded.Add, onClick: () -> Unit) = Row(Modifier.shadow(if (C.dark) 0.dp else 10.dp, R14, spotColor = Color(0xFF22407F)).heightIn(min = 54.dp).clip(R14).background(C.lapis).clickable(role = Role.Button, onClick = onClick).padding(start = 16.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, null, tint = Color(0xFFFFFDF6), modifier = Modifier.size(22.dp)); GapW(8); Text(text, style = T.head, color = Color(0xFFFFFDF6)) }

data class Act(val label: String, val icon: ImageVector, val run: () -> Unit)
/** Small buttons side by side, two or three in a row, as wide as the page. */
@Composable
fun Acts(list: List<Act>, per: Int = if (list.size == 3) 3 else 2) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    list.chunked(per).forEach { row -> Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { a -> SoftBtn(a.label, a.icon, Modifier.weight(1f).fillMaxHeight(), onClick = a.run) }; repeat(per - row.size) { Spacer(Modifier.weight(1f)) } } }
}

/** One of several, as chips that can be scrolled sideways. */
@Composable
fun Chips(opts: List<Pair<String, String>>, sel: String, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    val st = rememberLazyListState(maxOf(0, opts.indexOfFirst { it.first == sel } - 1))
    LazyRow(modifier.fillMaxWidth(), st, horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(opts.size) { i -> val (k, l) = opts[i]; Chip(l, k == sel) { onPick(k) } } }
}
@Composable
fun Chip(text: String, on: Boolean, onClick: () -> Unit) = Box(Modifier.heightIn(min = 42.dp).clip(R14).background(if (on) C.lapis else C.card).border(1.dp, if (on) C.lapis else C.line, R14).selectable(on, onClick).padding(horizontal = 14.dp, vertical = 9.dp), contentAlignment = Alignment.Center) { Text(text, style = T.label, color = if (on) Color(0xFFFFFDF6) else C.ink) }
private fun Modifier.selectable(on: Boolean, f: () -> Unit) = clickable(role = Role.RadioButton, onClick = f).semantics { selected = on }
/** The same, but wrapping onto more lines: for forms, where every choice should be in sight. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Wrap(opts: List<Pair<String, String>>, sel: String, onPick: (String) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { opts.forEach { (k, l) -> Chip(l, k == sel) { onPick(k) } } }

@Composable
fun Fact(value: String, label: String, modifier: Modifier = Modifier, color: Color = C.ink, onClick: (() -> Unit)? = null) =
    Column(modifier.clip(R20).background(C.card).border(1.dp, C.line, R20).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(value, style = T.figure.copy(fontSize = (if (value.length < 5) 24f else (if (value.length > 10) 15f else if (value.length > 7) 19f else 24f) / LocalDensity.current.fontScale.coerceAtLeast(1f)).sp), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(label, style = T.small, color = C.soft)
    }
@Composable fun Facts(vararg f: Triple<String, String, Color?>) = Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) { f.forEach { Fact(it.first, it.second, Modifier.weight(1f).fillMaxHeight(), it.third ?: C.ink) } }

@Composable
fun Bar(part: Float, color: Color = C.brass, h: Dp = 8.dp) {
    val p by animateFloatAsState(part.coerceIn(0f, 1f), tween(500))
    Box(Modifier.fillMaxWidth().height(h).clip(CircleShape).background(C.sunk)) { Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(CircleShape).background(color)) }
}
@Composable fun Note(text: String, modifier: Modifier = Modifier, color: Color = C.soft) = Text(text, style = T.small, color = color, modifier = modifier.padding(vertical = 4.dp, horizontal = 2.dp))
@Composable fun Empty(text: String, icon: ImageVector, action: String = "", onAction: () -> Unit = {}) = Card { Row(verticalAlignment = Alignment.CenterVertically) { ArchIcon(icon, 48.dp, C.brassSoft, C.brassText); GapW(14); Text(text, style = T.body, color = C.soft, modifier = Modifier.weight(1f)) }; if (action.isNotBlank()) { Gap(14); SoftBtn(action, modifier = Modifier.fillMaxWidth(), onClick = onAction) } }

@Composable
fun OnOff(label: String, on: Boolean, sub: String = "", set: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().clip(R14).clickable(role = Role.Switch) { set(!on) }.semantics { toggleableState = if (on) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off }.padding(vertical = 8.dp, horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text(label, style = T.body); if (sub.isNotBlank()) Text(sub, style = T.small, color = C.soft) }
    GapW(10)
    Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = C.lapis, checkedThumbColor = Color(0xFFFFFDF6), uncheckedTrackColor = C.sunk, uncheckedBorderColor = C.line, uncheckedThumbColor = C.soft))
}

// ---------- typing ----------
enum class Keys { TEXT, NUMBER, DECIMAL, PHONE }
@Composable
fun Input(label: String, value: String, set: (String) -> Unit, modifier: Modifier = Modifier, hint: String = "", keys: Keys = Keys.TEXT, lines: Int = 1, prefix: String = "", error: String = "", help: String = "", style: TextStyle = T.body) = Column(modifier.fillMaxWidth().padding(bottom = 14.dp)) {
    if (label.isNotBlank()) Text(label, style = T.label, color = if (error.isNotBlank()) C.bad else C.soft, modifier = Modifier.padding(start = 2.dp, bottom = 6.dp))
    TypeBox(value, set, Modifier.fillMaxWidth(), hint, keys, lines, prefix, error.isNotBlank(), style, label)
    val under = error.ifBlank { help }
    if (under.isNotBlank()) Text(under, style = T.small, color = if (error.isNotBlank()) C.bad else C.soft, modifier = Modifier.padding(start = 2.dp, top = 4.dp))
}
@Composable
fun TypeBox(value: String, set: (String) -> Unit, modifier: Modifier = Modifier, hint: String = "", keys: Keys = Keys.TEXT, lines: Int = 1, prefix: String = "", bad: Boolean = false, style: TextStyle = T.body, name: String = "", lead: ImageVector? = null) {
    val src = remember { MutableInteractionSource() }; val focus by src.collectIsFocusedAsState()
    BasicTextField(value, set, modifier.semantics { if (name.isNotBlank()) contentDescription = name }, textStyle = style.copy(color = C.ink), singleLine = lines == 1, minLines = lines, maxLines = if (lines == 1) 1 else 14, interactionSource = src, cursorBrush = SolidColor(C.lapisText),
        keyboardOptions = KeyboardOptions(capitalization = if (keys == Keys.TEXT) KeyboardCapitalization.Sentences else KeyboardCapitalization.None, keyboardType = when (keys) { Keys.TEXT -> KeyboardType.Text; Keys.NUMBER -> KeyboardType.Number; Keys.DECIMAL -> KeyboardType.Decimal; Keys.PHONE -> KeyboardType.Phone }, imeAction = if (lines == 1) ImeAction.Next else ImeAction.Default)) { inner ->
        Row(Modifier.heightIn(min = 50.dp).clip(R14).background(C.card).border(if (focus) 2.dp else 1.dp, if (bad) C.bad else if (focus) C.lapisText else C.line, R14).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = if (lines == 1) Alignment.CenterVertically else Alignment.Top) {
            if (lead != null) { Icon(lead, null, tint = C.soft, modifier = Modifier.size(20.dp)); GapW(10) }
            if (prefix.isNotBlank()) { Text(prefix, style = style, color = C.soft); GapW(6) }
            Box(Modifier.weight(1f)) { if (value.isEmpty() && hint.isNotBlank()) Text(hint, style = style, color = C.soft.copy(alpha = 0.75f), maxLines = if (lines == 1) 1 else 4, overflow = TextOverflow.Ellipsis); inner() }
        }
    }
}
@Composable
fun Search(q: String, set: (String) -> Unit, hint: String) = Box(Modifier.padding(bottom = 12.dp)) {
    TypeBox(q, set, Modifier.fillMaxWidth(), hint, lead = Icons.Rounded.Search, name = hint)
    if (q.isNotEmpty()) Box(Modifier.align(Alignment.CenterEnd)) { IconBtn(Icons.Rounded.Close, "Clear search", C.soft) { set("") } }
}
/** Looks like a box to type in, but opens something to pick from. */
@Composable
fun PickBox(label: String, shown: String, icon: ImageVector = Icons.Rounded.ExpandMore, hint: String = "Choose", error: String = "", help: String = "", onClear: (() -> Unit)? = null, onClick: () -> Unit) = Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
    if (label.isNotBlank()) Text(label, style = T.label, color = if (error.isNotBlank()) C.bad else C.soft, modifier = Modifier.padding(start = 2.dp, bottom = 6.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(R14).background(C.card).border(1.dp, if (error.isNotBlank()) C.bad else C.line, R14).clickable(role = Role.Button, onClick = onClick).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(shown.ifBlank { hint }, style = T.body, color = if (shown.isBlank()) C.soft else C.ink, modifier = Modifier.weight(1f).padding(vertical = 12.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (shown.isNotBlank() && onClear != null) IconBtn(Icons.Rounded.Close, "Clear $label", C.soft, onClear) else Icon(icon, null, tint = C.soft, modifier = Modifier.padding(horizontal = 14.dp).size(22.dp))
    }
    val under = error.ifBlank { help }
    if (under.isNotBlank()) Text(under, style = T.small, color = if (error.isNotBlank()) C.bad else C.soft, modifier = Modifier.padding(start = 2.dp, top = 4.dp))
}
@Composable fun DateBox(label: String, d: String, clear: Boolean = true, error: String = "", set: (String) -> Unit) = PickBox(label, bd.shad.madrasa.data.Fmt.date(d), Icons.Rounded.CalendarMonth, "No date", error, onClear = if (clear) ({ set("") }) else null) { pickDate(d, set) }

/** Back and forward through months or days. */
@Composable
fun Stepper(text: String, sub: String = "", back: String, next: String, onBack: () -> Unit, onNext: () -> Unit, canNext: Boolean = true, onMid: (() -> Unit)? = null) = Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(R14).background(C.sunk), verticalAlignment = Alignment.CenterVertically) {
    IconBtn(Icons.Rounded.ChevronLeft, back, onClick = onBack)
    Column(Modifier.weight(1f).then(if (onMid != null) Modifier.clip(R14).clickable(onClick = onMid) else Modifier).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text(text, style = T.head); if (sub.isNotBlank()) Text(sub, style = T.tiny, color = C.soft) }
    if (canNext) IconBtn(Icons.Rounded.ChevronRight, next, onClick = onNext) else Spacer(Modifier.size(48.dp))
}
@Composable fun MonthBar(m: String, set: (String) -> Unit) = Stepper(bd.shad.madrasa.data.Fmt.month(m), if (m == bd.shad.madrasa.data.Fmt.thisMonth()) "This month" else "", "Month before", "Next month", { set(bd.shad.madrasa.data.Fmt.shiftMonth(m, -1)) }, { set(bd.shad.madrasa.data.Fmt.shiftMonth(m, 1)) })

// ---------- sheets and questions ----------
@Composable
fun BoxScope.OverHost() {
    for (i in Over.items.toList()) key(i.key) {
        val close = { Over.close(i) }
        var shown by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { shown = true }
        val a by animateFloatAsState(if (shown) 1f else 0f, tween(180))
        Box(Modifier.fillMaxSize().background(Color(0xFF060A14).copy(alpha = 0.5f * a)).clickable(remember { MutableInteractionSource() }, null) { if (i.sheet) close() else Unit }.imePadding(), contentAlignment = if (i.sheet) Alignment.BottomCenter else Alignment.Center) {
            val body = Modifier.offset(y = ((1 - a) * if (i.sheet) 40 else 14).dp).clickable(remember { MutableInteractionSource() }, null) { }
            if (i.sheet) Column(body.padding(top = 56.dp).fillMaxWidth().widthIn(max = 640.dp).clip(RoundedCornerShape(26.dp, 26.dp, 0.dp, 0.dp)).background(C.bg).navigationBarsPadding().padding(top = 10.dp)) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 4.dp).clip(CircleShape).background(C.line)); Gap(6)
                val b = i.body; b(close)
            } else Column(body.padding(24.dp).widthIn(max = 460.dp).fillMaxWidth().clip(R20).background(C.bg)) { val b = i.body; b(close) }
        }
    }
}
/** The inside of a sheet: a title, what can scroll, and buttons that always stay in sight. */
@Composable
fun ColumnScope.SheetBody(title: String, sub: String = "", foot: (@Composable ColumnScope.() -> Unit)? = null, body: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp)) { Text(title, style = T.title, modifier = Modifier.semantics { heading() }); if (sub.isNotBlank()) Text(sub, style = T.small, color = C.soft) }
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 10.dp), content = body)
    if (foot != null) Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp), content = foot)
}
@Composable
fun Question(title: String, text: String, yes: String, danger: Boolean, no: String, other: Pair<String, () -> Unit>?, onYes: () -> Unit, close: () -> Unit) = Column(Modifier.padding(22.dp)) {
    Text(title, style = T.title); Gap(8); Text(text, style = T.body, color = C.soft); Gap(20)
    Btn(yes, modifier = Modifier.fillMaxWidth(), danger = danger) { close(); onYes() }
    if (other != null) { Gap(8); SoftBtn(other.first, modifier = Modifier.fillMaxWidth()) { close(); other.second() } }
    Gap(4); TextBtn(no, C.soft, Modifier.fillMaxWidth(), close)
}
/** A list to pick one thing from, with search when it is long. */
fun pickFrom(title: String, opts: List<Pair<String, String>>, sel: String = "", none: String = "", onPick: (String) -> Unit) = Over.sheet { close ->
    var q by remember { mutableStateOf("") }
    val shown = (if (none.isNotBlank()) listOf("" to none) else emptyList()) + opts.filter { q.isBlank() || it.second.contains(q, true) }
    Text(title, style = T.title, modifier = Modifier.padding(horizontal = 20.dp)); Gap(10)
    if (opts.size > 8) Box(Modifier.padding(horizontal = 20.dp)) { Search(q, { q = it }, "Search") }
    LazyColumn(Modifier.weight(1f, false).padding(horizontal = 12.dp)) { items(shown.size) { i -> val (k, l) = shown[i]
        Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(R14).background(if (k == sel) C.lapisSoft else Color.Transparent).clickable { close(); onPick(k) }.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { Text(l, style = T.body, modifier = Modifier.weight(1f), color = if (k.isEmpty()) C.soft else C.ink); if (k == sel) Icon(Icons.Rounded.Check, null, tint = C.lapisText) } } }
    if (shown.isEmpty()) Note("Nothing matches.", Modifier.padding(horizontal = 20.dp)); Gap(16)
}
