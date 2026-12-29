package bd.shad.cam

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Cool brushed-metal light behind every screen so the glass has something to show through. */
@Composable
fun MeshBackground(modifier: Modifier = Modifier) {
    val dark = isDark()
    val base = if (dark) Carbon else Mist
    val blobs = if (dark) listOf(
        Color(0xFF3B4450) to Offset(0.0f, -0.05f), Color(0xFF232A33) to Offset(1.05f, 0.35f),
        Color(0xFF2E2226) to Offset(-0.05f, 0.85f), Color(0xFF39414C) to Offset(1.0f, 1.05f)
    ) else listOf(
        Color(0xFFFFFFFF) to Offset(0.0f, 0.0f), Color(0xFFD7DDE5) to Offset(1.05f, 0.3f),
        Color(0xFFF1E6E6) to Offset(0.0f, 0.85f), Color(0xFFCFD6DF) to Offset(1.0f, 1.02f)
    )
    Canvas(modifier.fillMaxSize().background(base)) {
        val r = size.maxDimension * 0.6f
        blobs.forEach { (c, o) ->
            val center = Offset(size.width * o.x, size.height * o.y)
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = if (dark) 0.6f else 0.85f), c.copy(alpha = 0f)), center, r), r, center)
        }
    }
}

object Glass {
    @Composable fun fill(): Color = if (isDark()) Color(0xFFE8EEF6).copy(alpha = 0.06f) else Color.White.copy(alpha = 0.6f)
    @Composable fun strongFill(): Color = if (isDark()) Color(0xFFE8EEF6).copy(alpha = 0.11f) else Color.White.copy(alpha = 0.88f)
    @Composable fun edge(): Brush = if (isDark())
        Brush.verticalGradient(listOf(Color(0xFFF4F6F9).copy(alpha = 0.28f), Color.White.copy(alpha = 0.03f)))
    else Brush.verticalGradient(listOf(Color.White, Color(0xFFC9D0DA).copy(alpha = 0.7f)))
    /** Main button colour: platinum on dark screens, graphite on light ones. */
    @Composable fun accent(): Brush = if (isDark()) AccentBrushH else DarkAccentBrushH
    @Composable fun onAccent(): Color = if (isDark()) OnAccent else Color.White
}

private val ShadowTint = Color(0x33505A68)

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
        .shadow(if (isDark()) 0.dp else 10.dp, shape, ambientColor = ShadowTint, spotColor = ShadowTint)
        .clip(shape)
        .background(if (strong) Glass.strongFill() else Glass.fill())
        .border(1.dp, Glass.edge(), shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(padding), content = content)
}

@Composable
fun LargeTitle(title: String, subtitle: String = "", trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (subtitle.isNotBlank()) Text(subtitle.uppercase(), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        }
        trailing()
    }
}

@Composable
fun PageHeader(title: String, subtitle: String = "", onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        GlassCircleButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

@Composable
fun SectionLabel(text: String, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp, start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun SoftDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)))
}

@Composable
fun Bubble(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 40.dp, red: Boolean = false) {
    Box(modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(if (red) RecBrush else AccentBrush), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = if (red) Color.White else OnAccent, modifier = Modifier.size(size * 0.52f))
    }
}

@Composable
fun SmallNote(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    if (text.isBlank()) return
    Text(text, style = MaterialTheme.typography.bodySmall,
        color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else color, modifier = modifier)
}

@Composable
fun SettingRow(icon: ImageVector, title: String, value: String = "", onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Bubble(icon, size = 34.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (value.isNotBlank()) Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when {
            trailing != null -> trailing()
            onClick != null -> Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A floating glass sheet in the middle of the screen. */
@Composable
fun GlassDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val shape = RoundedCornerShape(28.dp)
        Column(
            Modifier.padding(horizontal = 22.dp).fillMaxWidth().clip(shape)
                .background(if (isDark()) Color(0xFF181C22) else Color(0xFFFAFBFC)).border(1.dp, Glass.edge(), shape).padding(22.dp),
            content = content
        )
    }
}

/** A small pill such as "REC" or "LIVE". */
@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, dot: Boolean = true, solid: Boolean = false) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(if (solid) color else color.copy(alpha = 0.16f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (dot) { Box(Modifier.size(7.dp).clip(CircleShape).background(if (solid) Color.White else color)); Spacer(Modifier.width(6.dp)) }
        Text(text, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = if (solid) Color.White else color, maxLines = 1)
    }
}

/** A thin level bar (motion or sound). */
@Composable
fun LevelBar(value: Float, color: Color, modifier: Modifier = Modifier, mark: Float = -1f) {
    val shape = RoundedCornerShape(50)
    Box(modifier.fillMaxWidth().height(8.dp).clip(shape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f))) {
        Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).fillMaxHeight().clip(shape).background(color))
        if (mark in 0f..1f) Box(Modifier.fillMaxWidth(mark).fillMaxHeight()) {
            Box(Modifier.align(Alignment.CenterEnd).width(2.dp).fillMaxHeight().background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)))
        }
    }
}
