@file:OptIn(ExperimentalSharedTransitionApi::class)
package bd.shad.store

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons.AutoMirrored.Filled as Auto
import androidx.compose.material.icons.Icons.Filled as Fill
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The colours and corners that are on now, and the layout that uses them. */
val LocalLook = compositionLocalOf { Looks.start }
val LocalStyle = compositionLocalOf { Style.PASTEL }
val LocalShared = compositionLocalOf<SharedTransitionScope?> { null }
val LocalVis = compositionLocalOf<AnimatedVisibilityScope?> { null }

val look: Look @Composable @ReadOnlyComposable get() = LocalLook.current
val pastel: Boolean @Composable @ReadOnlyComposable get() = LocalStyle.current == Style.PASTEL
val Int.c: Color get() = Color(this)

/** What a box or a row grows into: both ends carry the same key. */
@Composable
fun Modifier.fly(key: String): Modifier {
    val s = LocalShared.current ?: return this
    val v = LocalVis.current ?: return this
    val shape = RoundedCornerShape(look.radius.dp)
    return with(s) {
        this@fly.sharedBounds(rememberSharedContentState(key), v, boundsTransform = { _, _ -> spring(0.88f, 300f) },
            enter = fadeIn(), exit = fadeOut(), clipInOverlayDuringTransition = OverlayClip(shape))
    }
}

/** A touch that pushes the thing in a little, and lets it spring back. */
fun Modifier.press(enabled: Boolean = true, label: String? = null, onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val z by animateFloatAsState(if (down) 0.965f else 1f, spring(0.55f, 600f), label = "press")
    graphicsLayer { scaleX = z; scaleY = z }.clickable(src, null, enabled, onClickLabel = label, role = Role.Button, onClick = onClick)
}

@Composable
fun T(text: String, size: TextUnit = 14.sp, color: Color = look.text.c, bold: Boolean = false, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE, align: TextAlign? = null) =
    Text(text, modifier, color, size, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, maxLines = lines, overflow = TextOverflow.Ellipsis,
        lineHeight = size * 1.34f, textAlign = align)

@Composable fun Muted(text: String, size: TextUnit = 12.5.sp, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE) = T(text, size, look.muted.c, false, modifier, lines)

/** Only the digits that changed roll to their new place. */
@Composable
fun Roll(text: String, size: TextUnit, color: Color = look.text.c, modifier: Modifier = Modifier) {
    Row(modifier.clearAndSetSemantics { contentDescription = text }) {
        text.forEachIndexed { i, ch ->
            key(text.length - i) {
                AnimatedContent(ch, transitionSpec = {
                    val up = targetState > initialState
                    (slideInVertically(spring(0.8f, 380f)) { if (up) it else -it } + fadeIn()) togetherWith
                        (slideOutVertically(spring(0.8f, 380f)) { if (up) -it else it } + fadeOut()) using SizeTransform(clip = false)
                }, label = "digit") { T(it.toString(), size, color, true, lines = 1) }
            }
        }
    }
}

/** The page behind everything: one colour, or two with soft lights in it for the glass colours. */
@Composable
fun Backdrop(modifier: Modifier = Modifier) {
    val l = look
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(l.bg1.c, l.bg2.c)))
        if (l.glow > 0) {
            val r = size.maxDimension * 0.55f
            listOf(l.g1 to Offset(0f, 0f), l.g2 to Offset(size.width, size.height * 0.42f), l.g3 to Offset(0f, size.height * 0.95f)).forEach { (col, at) ->
                drawCircle(Brush.radialGradient(listOf(col.c.copy(alpha = l.glow / 255f), col.c.copy(alpha = 0f)), at, r), r, at)
            }
        }
    }
}

@Composable
fun Modifier.surface(shape: Shape, fill: Color? = null): Modifier {
    val l = look
    val lift = if (l.shadow > 0) shadow((l.shadow * 3).dp, shape, ambientColor = Color(0x22000000), spotColor = Color(0x22000000)) else this
    val base = lift.clip(shape)
    val filled = if (fill != null) base.background(fill) else base.background(Brush.verticalGradient(listOf(l.card1.c, l.card2.c)))
    return if (l.sw > 0) filled.border(BorderStroke(l.sw.dp, l.stroke.c), shape) else filled
}

@Composable
fun Card(modifier: Modifier = Modifier, fill: Color? = null, pad: Dp = 18.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(look.radius.dp)
    val m = if (onClick != null) modifier.press(onClick = onClick) else modifier
    Column(m.fillMaxWidth().surface(shape, fill).padding(pad), content = content)
}

/** One row of a long list that looks like a single card: the first row has the upper corners, the last one the lower. */
@Composable
fun Slice(first: Boolean, last: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val r = look.radius.dp
    val l = look
    val shape = RoundedCornerShape(if (first) r else 0.dp, if (first) r else 0.dp, if (last) r else 0.dp, if (last) r else 0.dp)
    Box(modifier.fillMaxWidth().clip(shape).background(l.card1.c).padding(start = 14.dp, end = 14.dp, top = if (first) 8.dp else 0.dp, bottom = if (last) 8.dp else 0.dp)) {
        content()
        if (!last) Box(Modifier.align(Alignment.BottomEnd).padding(start = 66.dp).fillMaxWidth().height(1.dp).background(l.text.c.copy(alpha = 0.06f)))
    }
}

@Composable
fun Btn(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, strong: Boolean = true, color: Color? = null, small: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val l = look
    val shape = RoundedCornerShape(if (small) l.chip.coerceAtMost(40).dp else l.btn.coerceAtMost(40).dp)
    val fg = when { strong -> l.onFill.c; color != null -> color; else -> l.text.c }
    val back = if (strong) Brush.horizontalGradient(listOf(l.fill1.c, l.fill2.c)) else SolidColor(if (color != null) color.copy(alpha = 0.13f) else l.track.c)
    Row(modifier.press(enabled, onClick = onClick).clip(shape).background(back, alpha = if (enabled) 1f else 0.45f)
        .heightIn(min = if (small) 38.dp else 50.dp).padding(horizontal = if (small) 14.dp else 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, Modifier.size(if (small) 16.dp else 20.dp), fg); Spacer(Modifier.width(8.dp)) }
        T(text, if (small) 13.5.sp else 15.sp, fg, true, lines = 1)
    }
}

@Composable
fun Chip(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val l = look
    val shape = RoundedCornerShape(l.chip.coerceAtMost(40).dp)
    val back by animateColorAsState(if (on) l.fill1.c else l.track.c, label = "chip")
    val fg by animateColorAsState(if (on) l.onFill.c else l.text.c, label = "chipText")
    Box(modifier.semantics { selected = on }.press(onClick = onClick).clip(shape).background(back).heightIn(min = 38.dp).padding(horizontal = 15.dp, vertical = 8.dp), Alignment.Center) {
        T(text, 13.5.sp, fg, true, lines = 1)
    }
}

/** Choices side by side; the mark slides to the one that is touched. */
@Composable
fun Segments(options: List<String>, on: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val l = look
    val r = l.chip.coerceAtMost(24).dp
    val at by animateFloatAsState(on.toFloat(), spring(0.75f, 380f), label = "segment")
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(r)).background(l.track.c).drawBehind {
        val p = 4.dp.toPx(); val w = (size.width - 2 * p) / options.size
        drawRoundRect(Brush.horizontalGradient(listOf(l.fill1.c, l.fill2.c)), Offset(p + w * at, p), Size(w, size.height - 2 * p), CornerRadius((r - 3.dp).toPx().coerceAtLeast(0f)))
    }.padding(4.dp)) {
        options.forEachIndexed { i, o ->
            Box(Modifier.weight(1f).semantics { selected = i == on }.clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { onPick(i) }.heightIn(min = 40.dp).padding(horizontal = 4.dp), Alignment.Center) {
                T(o, 13.5.sp, if (i == on) l.onFill.c else l.text.c, true, lines = 1)
            }
        }
    }
}

@Composable
fun Toggle(on: Boolean, label: String, onChange: (Boolean) -> Unit) {
    val l = look
    val at by animateFloatAsState(if (on) 1f else 0f, spring(0.72f, 420f), label = "switch")
    val hap = LocalHapticFeedback.current
    Canvas(Modifier.size(52.dp, 44.dp).semantics { contentDescription = label; toggleableState = if (on) ToggleableState.On else ToggleableState.Off }
        .clickable(remember { MutableInteractionSource() }, null, role = Role.Switch) { hap.performHapticFeedback(HapticFeedbackType.TextHandleMove); onChange(!on) }) {
        val w = 50.dp.toPx(); val h = 30.dp.toPx(); val x = (size.width - w) / 2; val y = (size.height - h) / 2; val r = CornerRadius(minOf(h / 2, l.chip.dp.toPx()))
        drawRoundRect(l.track.c, Offset(x, y), Size(w, h), r)
        drawRoundRect(l.fill1.c, Offset(x, y), Size(w, h), r, alpha = at.coerceIn(0f, 1f))
        val k = h - 7.dp.toPx(); val g = 3.5.dp.toPx()
        drawRoundRect(if (at > 0.5f) l.onFill.c else Color.White, Offset(x + g + (w - k - 2 * g) * at, y + g), Size(k, k), CornerRadius(minOf(k / 2, (l.chip.dp.toPx() - g).coerceAtLeast(0f))))
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val l = look
    val keys = LocalSoftwareKeyboardController.current
    Row(modifier.fillMaxWidth().surface(RoundedCornerShape(l.btn.coerceIn(12, 26).dp)).heightIn(min = 52.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Fill.Search, null, Modifier.size(22.dp), l.muted.c)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), Alignment.CenterStart) {
            if (value.isEmpty()) T("Name, number or what it does", 15.sp, l.muted.c, lines = 1)
            BasicTextField(value, onChange, Modifier.fillMaxWidth().padding(vertical = 14.dp).semantics { contentDescription = "Search apps" }, singleLine = true,
                textStyle = TextStyle(color = l.text.c, fontSize = 15.sp), cursorBrush = SolidColor(l.accent.c),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { keys?.hide() }))
        }
        if (value.isNotEmpty()) Box(Modifier.size(40.dp).press(label = "Clear") { onChange("") }.semantics { contentDescription = "Clear search" }, Alignment.Center) { Icon(Fill.Close, null, Modifier.size(19.dp), l.muted.c) }
    }
}

@Composable
fun RoundBtn(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).press(label = desc, onClick = onClick).surface(CircleShape).semantics { contentDescription = desc }, Alignment.Center) { Icon(icon, null, Modifier.size(23.dp), look.text.c) }
}

@Composable
fun PageTop(title: String, onBack: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) { RoundBtn(Auto.ArrowBack, "Back", onBack); Spacer(Modifier.width(14.dp)) }
        T(title, 23.sp, bold = true, modifier = Modifier.weight(1f), lines = 1)
        trailing()
    }
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier) = T(text, 16.sp, bold = true, modifier = modifier.padding(start = 6.dp, top = 20.dp, bottom = 10.dp))

/** A line that fills from the left. */
@Composable
fun Line(part: Float, modifier: Modifier = Modifier, color: Color = look.accent.c, back: Color = look.track.c, thick: Dp = 7.dp) {
    val p by animateFloatAsState(part.coerceIn(0f, 1f), spring(1f, 160f), label = "line")
    Canvas(modifier.fillMaxWidth().height(thick)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(back, cornerRadius = r)
        if (p > 0f) drawRoundRect(color, size = Size((size.width * p).coerceAtLeast(size.height), size.height), cornerRadius = r)
    }
}

@Composable
fun Ring(part: Float, color: Color, back: Color, size: Dp, stroke: Dp = 9.dp, content: @Composable BoxScope.() -> Unit = {}) {
    val p by animateFloatAsState(part.coerceIn(0f, 1f), spring(0.9f, 90f), label = "ring")
    Box(Modifier.size(size), Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(stroke / 2)) {
            drawArc(back, 0f, 360f, false, style = Stroke(stroke.toPx()))
            if (p > 0f) drawArc(color, -90f, 360f * p, false, style = Stroke(stroke.toPx(), cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun AppIcon(a: CatalogApp, size: Dp, modifier: Modifier = Modifier) {
    val inst = Repo.installed[a.pkg]
    val bmp = remember(a.id, inst?.code, Icons.version) { Icons.load(a, inst != null)?.asImageBitmap() }
    val shape = RoundedCornerShape(size * 0.27f)
    if (bmp != null) Image(bmp, null, modifier.size(size).clip(shape))
    else Box(modifier.size(size).clip(shape).background(Blocks.fill(a.id.hashCode(), look.dark).c), Alignment.Center) {
        T(a.name.removePrefix("SYED ").trim().take(1).uppercase(), (size.value * 0.42f).sp, Blocks.deep(a.id.hashCode(), look.dark).c, true)
    }
}

/** The bar that floats over the pages. The mark follows a finger and springs to the nearest page. */
@Composable
fun FloatBar(items: List<Triple<ImageVector, String, Int>>, on: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val l = look
    val r = (l.radius + 4).coerceAtMost(30).dp
    val at = remember { Animatable(on.toFloat()) }
    var held by remember { mutableStateOf<Float?>(null) }
    val pick by rememberUpdatedState(onPick)
    val hap = LocalHapticFeedback.current
    LaunchedEffect(on, held) { at.animateTo(held ?: on.toFloat(), spring(0.72f, 340f)) }
    val lit = Math.round(held ?: on.toFloat()).coerceIn(items.indices)
    val shape = RoundedCornerShape(r)
    Row(modifier.fillMaxWidth().shadow(12.dp, shape, ambientColor = Color(0x40000000), spotColor = Color(0x40000000)).clip(shape)
        .background(Look.over(if (l.blur) l.card1 else l.track, l.solid).c)
        .drawBehind {
            val p = 5.dp.toPx(); val w = (size.width - 2 * p) / items.size
            drawRoundRect(Brush.horizontalGradient(listOf(l.fill1.c, l.fill2.c)), Offset(p + w * at.value.coerceIn(-0.05f, items.size - 0.95f), p), Size(w, size.height - 2 * p), CornerRadius((r - 5.dp).toPx()))
        }.padding(5.dp).pointerInput(items.size) {
            awaitEachGesture {
                val d = awaitFirstDown()
                fun spot(x: Float) = (x / (size.width / items.size.toFloat()) - 0.5f).coerceIn(0f, items.size - 1f)
                var x = d.position.x; var moved = false
                held = Math.round(spot(x)).toFloat()
                while (true) {
                    val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break
                    x = c.position.x
                    if (kotlin.math.abs(x - d.position.x) > viewConfiguration.touchSlop) moved = true
                    if (moved) { val was = Math.round(held ?: 0f); held = spot(x); if (Math.round(spot(x)) != was) hap.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                    c.consume()
                    if (!c.pressed) break
                }
                held = null
                pick(Math.round(spot(x)))
            }
        }) {
        items.forEachIndexed { i, (icon, name, badge) ->
            val col by animateColorAsState(if (i == lit) l.onFill.c else l.text.c, label = "tab")
            Column(Modifier.weight(1f).height(52.dp).clearAndSetSemantics {
                contentDescription = name; role = Role.Tab; selected = i == on; if (badge > 0) stateDescription = "$badge"; onClick { onPick(i); true }
            }, Arrangement.Center, Alignment.CenterHorizontally) {
                Box {
                    Icon(icon, null, Modifier.size(22.dp), col)
                    if (badge > 0) Box(Modifier.align(Alignment.TopEnd).offset(12.dp, (-6).dp).clip(CircleShape).background(l.bad.c).padding(horizontal = 5.dp, vertical = 0.dp)) {
                        T("$badge", 10.sp, if (l.dark) Color.Black else Color.White, true)
                    }
                }
                T(name, 11.5.sp, col, true, lines = 1)
            }
        }
    }
}

val barSpace = 108.dp
val sdk get() = Build.VERSION.SDK_INT
