package bd.shad.seba

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint

/** Soft coloured light behind everything, so the frosted glass has something to show through. */
@Composable
fun MeshBackground(modifier: Modifier = Modifier) {
    val dark = isSystemInDarkTheme()
    val base = if (dark) Color(0xFF0A0F0D) else Color(0xFFEFF4F2)
    val blobs = if (dark) listOf(
        Color(0xFF0E5A43) to Offset(0.05f, 0.02f), Color(0xFF123F5A) to Offset(1.0f, 0.28f),
        Color(0xFF1F4A3A) to Offset(0.15f, 0.72f), Color(0xFF2A2F55) to Offset(0.95f, 0.95f)
    ) else listOf(
        Color(0xFF9FE3C6) to Offset(0.0f, 0.0f), Color(0xFFA9D8F5) to Offset(1.05f, 0.25f),
        Color(0xFFCDEFD9) to Offset(0.1f, 0.7f), Color(0xFFD9D4F7) to Offset(1.0f, 0.98f)
    )
    Canvas(modifier.fillMaxSize().background(base)) {
        val r = size.maxDimension * 0.62f
        blobs.forEach { (c, o) ->
            val center = Offset(size.width * o.x, size.height * o.y)
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = if (dark) 0.55f else 0.85f), c.copy(alpha = 0f)), center, r), r, center)
        }
    }
}

object Glass {
    @Composable fun fill(): Color = if (isSystemInDarkTheme()) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.62f)
    @Composable fun strongFill(): Color = if (isSystemInDarkTheme()) Color.White.copy(alpha = 0.11f) else Color.White.copy(alpha = 0.82f)
    @Composable fun edge(): Brush = if (isSystemInDarkTheme())
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.04f)))
    else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.35f)))

    @Composable fun barStyle(): HazeStyle = if (isSystemInDarkTheme())
        HazeStyle(backgroundColor = Color(0xFF0A0F0D), tint = HazeTint(Color(0xFF16201C).copy(alpha = 0.62f)), blurRadius = 28.dp, noiseFactor = 0.12f)
    else HazeStyle(backgroundColor = Color(0xFFEFF4F2), tint = HazeTint(Color.White.copy(alpha = 0.58f)), blurRadius = 28.dp, noiseFactor = 0.12f)
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    padding: Dp = 18.dp,
    strong: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var m = modifier.fillMaxWidth()
        .shadow(if (isSystemInDarkTheme()) 0.dp else 10.dp, shape, ambientColor = Color(0x22004030), spotColor = Color(0x22004030))
        .clip(shape)
        .background(if (strong) Glass.strongFill() else Glass.fill())
        .border(1.dp, Glass.edge(), shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(padding), content = content)
}

@Composable
fun GlassCircleButton(icon: ImageVector, desc: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 44.dp, badge: Boolean = false) {
    Box(
        modifier.size(size).clip(CircleShape).background(Glass.strongFill()).border(1.dp, Glass.edge(), CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, desc, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(size * 0.5f))
        if (badge) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(9.dp).clip(CircleShape).background(Coral))
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) {
    val shape = RoundedCornerShape(18.dp)
    val brush = if (enabled) Brush.horizontalGradient(listOf(Green700, Green500))
    else SolidColor(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))
    Row(
        modifier.fillMaxWidth().height(56.dp).clip(shape).background(brush).clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, color = if (enabled) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun GlassSearch(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, focusRequester: FocusRequester? = null) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.fillMaxWidth().height(50.dp).clip(shape).background(Glass.fill()).border(1.dp, Glass.edge(), shape).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            BasicTextField(value, onChange, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth().then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier))
        }
        if (value.isNotEmpty()) Icon(Icons.Filled.Close, "Clear", tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp).clickable { onChange("") })
    }
}

@Composable
fun LargeTitle(title: String, subtitle: String = "", modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (subtitle.isNotBlank()) Text(subtitle.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onBackground)
        }
        trailing()
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, action: String = "", onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 22.dp, bottom = 10.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
        if (onAction != null) Text(action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onAction))
    }
}

@Composable
fun FareText(amount: String, modifier: Modifier = Modifier, big: Boolean = false) {
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Text("Tk ", style = if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = if (big) 6.dp else 2.dp))
        Text(amount, style = if (big) MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun SoftDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)))
}

@Composable
fun Bubble(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 44.dp, tint: Color = MaterialTheme.colorScheme.primary) {
    Box(modifier.size(size).clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.52f))
    }
}

/** Back button plus title, for pages inside a tab. */
@Composable
fun PageHeader(title: String, subtitle: String = "", onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        GlassCircleButton(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** From and To fields with a swap button, in one glass card. */
@Composable
fun RouteFields(
    from: String, fromBn: String, to: String, toBn: String, toHint: String,
    onFrom: () -> Unit, onTo: () -> Unit, onSwap: () -> Unit, footer: @Composable ColumnScope.() -> Unit = {}
) {
    GlassCard(strong = true, padding = 0.dp) {
        Box {
            Column {
                RouteField("FROM", from, fromBn, "Choose a stop", Green500, onFrom)
                SoftDivider(Modifier.padding(start = 52.dp, end = 72.dp))
                RouteField("TO", to, toBn, toHint, Coral, onTo)
            }
            GlassCircleButton(androidx.compose.material.icons.Icons.Filled.SwapVert, "Swap", onSwap,
                Modifier.align(Alignment.CenterEnd).padding(end = 16.dp))
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), content = footer)
    }
}

@Composable
private fun RouteField(label: String, value: String, bn: String, hint: String, dot: Color, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 20.dp, end = 76.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(dot).border(3.dp, dot.copy(alpha = 0.25f), CircleShape))
        Spacer(Modifier.width(20.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (value.isBlank()) Text(hint, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f))
            else {
                Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                if (bn.isNotBlank()) Text(bn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Small rounded label, filled when selected. */
@Composable
fun GlassChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.clip(shape)
            .background(if (selected) Brush.horizontalGradient(listOf(Green700, Green500)) else SolidColor(Glass.strongFill()))
            .border(1.dp, if (selected) SolidColor(Color.Transparent) else Glass.edge(), shape)
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface)
    }
}

/** Vertical line of stops. Stops from a to b are drawn in green. */
@Composable
fun StopRow(name: String, bn: String, index: Int, last: Int, lo: Int, hi: Int, trailing: String = "", onClick: (() -> Unit)? = null) {
    val on = index in lo..hi && lo >= 0
    val end = index == lo || index == hi
    val green = MaterialTheme.colorScheme.primary
    val grey = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
    var m = Modifier.fillMaxWidth().height(IntrinsicSize.Min)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Row(m.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.width(22.dp).fillMaxHeight()) {
            val x = size.width / 2
            val w = 3.dp.toPx()
            if (index > 0) drawLine(if (on && index > lo) green else grey, Offset(x, 0f), Offset(x, size.height / 2), w)
            if (index < last) drawLine(if (on && index < hi) green else grey, Offset(x, size.height / 2), Offset(x, size.height), w)
            val r = if (end && on) 7.dp.toPx() else 4.5.dp.toPx()
            drawCircle(if (on) green else grey.copy(alpha = 0.5f), r, Offset(x, size.height / 2))
            if (end && on) drawCircle(Color.White, 3.dp.toPx(), Offset(x, size.height / 2))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(name, style = if (end && on) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium,
                color = if (on || lo < 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            if (bn.isNotBlank()) Text(bn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (trailing.isNotBlank()) Text(trailing, style = MaterialTheme.typography.labelLarge,
            color = if (on) green else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
