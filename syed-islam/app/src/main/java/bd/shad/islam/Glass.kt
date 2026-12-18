package bd.shad.islam

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Soft ruby and gold light behind every screen, so the glass has colour to show through. */
@Composable
fun MeshBackground(modifier: Modifier = Modifier) {
    val dark = isDark()
    val base = if (dark) Color(0xFF130A0F) else Parchment
    val blobs = if (dark) listOf(
        Color(0xFF7A1736) to Offset(0.05f, -0.02f), Color(0xFF5A4318) to Offset(1.05f, 0.32f),
        Color(0xFF4A1030) to Offset(0.0f, 0.8f), Color(0xFF6A1A3A) to Offset(1.0f, 1.02f)
    ) else listOf(
        Color(0xFFF7C9D6) to Offset(0.0f, 0.0f), Color(0xFFF3E1B8) to Offset(1.05f, 0.3f),
        Color(0xFFF9DCE3) to Offset(0.05f, 0.78f), Color(0xFFEEDDBA) to Offset(1.0f, 1.0f)
    )
    Canvas(modifier.fillMaxSize().background(base)) {
        val r = size.maxDimension * 0.6f
        blobs.forEach { (c, o) ->
            val center = Offset(size.width * o.x, size.height * o.y)
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = if (dark) 0.55f else 0.9f), c.copy(alpha = 0f)), center, r), r, center)
        }
    }
}

object Glass {
    @Composable fun fill(): Color = if (isDark()) Color(0xFFFFE3EA).copy(alpha = 0.07f) else Color(0xFFFFFCFA).copy(alpha = 0.64f)
    @Composable fun strongFill(): Color = if (isDark()) Color(0xFFFFE3EA).copy(alpha = 0.12f) else Color(0xFFFFFCFA).copy(alpha = 0.88f)
    @Composable fun edge(): Brush = if (isDark())
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f)))
    else Brush.verticalGradient(listOf(Color.White, Color.White.copy(alpha = 0.4f)))
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(26.dp),
    padding: Dp = 18.dp,
    strong: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var m = modifier.fillMaxWidth()
        .shadow(if (isDark()) 0.dp else 12.dp, shape, ambientColor = Color(0x228C1D40), spotColor = Color(0x228C1D40))
        .clip(shape)
        .background(if (strong) Glass.strongFill() else Glass.fill())
        .border(1.dp, Glass.edge(), shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(padding), content = content)
}

@Composable
fun GlassCircleButton(icon: ImageVector, desc: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    Box(
        modifier.size(size).clip(CircleShape).background(Glass.strongFill()).border(1.dp, Glass.edge(), CircleShape)
            .clickable(onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) {
    val shape = RoundedCornerShape(20.dp)
    val brush = if (enabled) AccentBrushH else SolidColor(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))
    Row(
        modifier.fillMaxWidth().height(56.dp)
            .shadow(if (enabled && !isDark()) 14.dp else 0.dp, shape, ambientColor = Wine, spotColor = Wine)
            .clip(shape).background(brush).clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(tr(text), color = if (enabled) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier.fillMaxWidth().height(52.dp).clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(tr(text), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun LargeTitle(title: String, subtitle: String = "", modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (subtitle.isNotBlank()) Text(tr(subtitle).uppercase(), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary)
            Text(tr(title), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        }
        trailing()
    }
}

@Composable
fun PageHeader(title: String, subtitle: String = "", onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        GlassCircleButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(tr(title), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(tr(subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(tr(text).uppercase(), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.fillMaxWidth().padding(top = 22.dp, bottom = 10.dp, start = 6.dp))
}

@Composable
fun SoftDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)))
}

@Composable
fun Bubble(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 42.dp, tint: Color = MaterialTheme.colorScheme.primary, filled: Boolean = false) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.32f))
            .background(if (filled) AccentBrush else SolidColor(tint.copy(alpha = 0.14f))),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = if (filled) Color.White else tint, modifier = Modifier.size(size * 0.52f))
    }
}

@Composable
fun SmallNote(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    if (text.isBlank()) return
    Text(withSalawat(tr(text)), style = MaterialTheme.typography.bodySmall,
        color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else color, modifier = modifier)
}

@Composable
fun GlassChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier.clip(shape)
            .background(if (selected) AccentBrushH else SolidColor(Glass.strongFill()))
            .border(1.dp, if (selected) SolidColor(Color.Transparent) else Glass.edge(), shape)
            .clickable(onClick = onClick).padding(horizontal = if (compact) 6.dp else 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(tr(text), style = if (compact) MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp) else MaterialTheme.typography.labelLarge,
            overflow = TextOverflow.Ellipsis, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface, maxLines = 1)
    }
}

@Composable
fun AccentSwitch(checked: Boolean, onChange: (Boolean) -> Unit, desc: String) {
    Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.semantics { contentDescription = desc },
        colors = SwitchDefaults.colors(checkedTrackColor = Ruby, checkedThumbColor = Color.White, checkedBorderColor = Color.Transparent,
            uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), uncheckedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White))
}

/** Rounded corners only at the top of the first row and the bottom of the last, so a list reads as one glass card. */
fun groupShape(first: Boolean, last: Boolean, r: Dp = 22.dp): Shape =
    RoundedCornerShape(if (first) r else 0.dp, if (first) r else 0.dp, if (last) r else 0.dp, if (last) r else 0.dp)

@Composable
fun GroupRow(first: Boolean, last: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    val shape = groupShape(first, last)
    var m = modifier.fillMaxWidth().clip(shape).background(Glass.fill())
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column {
        Row(m.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, content = content)
        if (!last) Box(Modifier.fillMaxWidth().background(Glass.fill())) { SoftDivider(Modifier.padding(start = 70.dp)) }
    }
}

@Composable
fun DevCredit(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(top = 30.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Developed by Syed MD Shad", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Shad.Linux@Gmail.Com", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("+8801756684429", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
