package bd.shad.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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

/** Soft sea-glass light behind the list screens, so the glass has colour to show through. */
@Composable
fun SeaBackground(modifier: Modifier = Modifier) {
    val dark = isDark()
    val base = if (dark) Color(0xFF061316) else Color(0xFFF1F8F9)
    val blobs = if (dark) listOf(
        Color(0xFF0C5A6A) to Offset(0.0f, -0.05f), Color(0xFF0B3C5C) to Offset(1.05f, 0.35f),
        Color(0xFF0A4A50) to Offset(0.05f, 0.85f), Color(0xFF123E58) to Offset(1.0f, 1.05f)
    ) else listOf(
        Color(0xFFB4EEF5) to Offset(0.0f, 0.0f), Color(0xFFCFE6FA) to Offset(1.05f, 0.3f),
        Color(0xFFC6F3EC) to Offset(0.05f, 0.8f), Color(0xFFD6ECF7) to Offset(1.0f, 1.0f)
    )
    Canvas(modifier.fillMaxSize().background(base)) {
        val r = size.maxDimension * 0.6f
        blobs.forEach { (c, o) ->
            val center = Offset(size.width * o.x, size.height * o.y)
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = if (dark) 0.55f else 0.85f), c.copy(alpha = 0f)), center, r), r, center)
        }
    }
}

object Glass {
    @Composable fun fill(): Color = if (isDark()) Color(0xFFCFF7FB).copy(alpha = 0.07f) else Color.White.copy(alpha = 0.62f)
    @Composable fun strongFill(): Color = if (isDark()) Color(0xFF0E2128).copy(alpha = 0.90f) else Color.White.copy(alpha = 0.92f)
    @Composable fun edge(): Brush = if (isDark())
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f)))
    else Brush.verticalGradient(listOf(Color.White, Color.White.copy(alpha = 0.5f)))
}

private val ShadowTint = Color(0x330A6B80)

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    padding: Dp = 16.dp,
    strong: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var m = modifier.fillMaxWidth()
        .shadow(if (isDark()) 0.dp else 10.dp, shape, ambientColor = ShadowTint, spotColor = ShadowTint)
        .clip(shape)
        .background(if (strong) Glass.strongFill() else Glass.fill())
        .border(1.dp, Glass.edge(), shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(padding), content = content)
}

/** A floating glass panel over the map (always solid enough to read on any map colour). */
@Composable
fun FloatPanel(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(26.dp), padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.shadow(16.dp, shape, ambientColor = ShadowTint, spotColor = ShadowTint)
            .clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape).padding(padding),
        content = content
    )
}

@Composable
fun GlassCircleButton(icon: ImageVector, desc: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 48.dp, active: Boolean = false) {
    Box(
        modifier.size(size).shadow(10.dp, CircleShape, ambientColor = ShadowTint, spotColor = ShadowTint)
            .clip(CircleShape)
            .background(if (active) AccentBrush else SolidColor(Glass.strongFill()))
            .border(1.dp, Glass.edge(), CircleShape)
            .clickable(onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = if (active) Abyss else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(size * 0.48f))
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, height: Dp = 52.dp) {
    val shape = RoundedCornerShape(18.dp)
    val brush = if (enabled) AccentBrushH else SolidColor(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
    Row(
        modifier.height(height).clip(shape).background(brush).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        val c = if (enabled) Abyss else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
        if (icon != null) { Icon(icon, null, tint = c, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, color = c, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, height: Dp = 52.dp, danger: Boolean = false) {
    val shape = RoundedCornerShape(18.dp)
    val tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Row(
        modifier.height(height).clip(shape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
            .border(1.dp, tint.copy(alpha = 0.25f), shape).clickable(onClick = onClick).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, color = tint, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier.height(40.dp).clip(shape)
            .background(if (selected) AccentBrushH else SolidColor(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)))
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val c = if (selected) Abyss else MaterialTheme.colorScheme.onSurface
        if (icon != null) { Icon(icon, null, tint = c, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
        Text(text, color = c, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun LargeTitle(title: String, subtitle: String = "", modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (subtitle.isNotBlank()) Text(subtitle.uppercase(), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        }
        trailing()
    }
}

@Composable
fun PageHeader(title: String, subtitle: String = "", onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        GlassCircleButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack, size = 44.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp, start = 6.dp))
}

@Composable
fun IconBadge(icon: ImageVector, tint: Color = MaterialTheme.colorScheme.primary, size: Dp = 40.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(13.dp)).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
fun SettingRow(icon: ImageVector, title: String, subtitle: String = "", onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon, size = 38.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}
