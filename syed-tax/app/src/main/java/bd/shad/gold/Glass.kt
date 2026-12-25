package bd.shad.gold

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Warm gold light behind every screen so the glass has something to show through. */
@Composable
fun MeshBackground(modifier: Modifier = Modifier) {
    val dark = isDark()
    val base = if (dark) Obsidian else Ivory
    val blobs = if (dark) listOf(
        Color(0xFF5A4413) to Offset(0.0f, -0.05f), Color(0xFF3A2C0C) to Offset(1.05f, 0.35f),
        Color(0xFF2A2F36) to Offset(-0.05f, 0.82f), Color(0xFF4A3812) to Offset(1.0f, 1.05f)
    ) else listOf(
        Color(0xFFF6E3A6) to Offset(0.0f, 0.0f), Color(0xFFEFE6D0) to Offset(1.05f, 0.3f),
        Color(0xFFE6EAF0) to Offset(0.0f, 0.8f), Color(0xFFF5DFA0) to Offset(1.0f, 1.02f)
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
    @Composable fun fill(): Color = if (isDark()) Color(0xFFFFF3D6).copy(alpha = 0.06f) else Color.White.copy(alpha = 0.62f)
    @Composable fun strongFill(): Color = if (isDark()) Color(0xFFFFF3D6).copy(alpha = 0.11f) else Color.White.copy(alpha = 0.88f)
    @Composable fun edge(): Brush = if (isDark())
        Brush.verticalGradient(listOf(Color(0xFFF7E7A1).copy(alpha = 0.26f), Color.White.copy(alpha = 0.03f)))
    else Brush.verticalGradient(listOf(Color.White, Color(0xFFF1E4C2).copy(alpha = 0.7f)))
}

private val ShadowTint = Color(0x339A7418)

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
fun GlassCircleButton(icon: ImageVector, desc: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    Box(
        modifier.size(size).clip(CircleShape).background(Glass.strongFill()).border(1.dp, Glass.edge(), CircleShape)
            .clickable(onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(size * 0.5f)) }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) {
    val shape = RoundedCornerShape(18.dp)
    val brush = if (enabled) AccentBrushH else SolidColor(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
    Row(
        modifier.fillMaxWidth().heightIn(min = 54.dp)
            .shadow(if (enabled && !isDark()) 12.dp else 0.dp, shape, ambientColor = GoldMid, spotColor = GoldMid)
            .clip(shape).background(brush).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, tint = OnAccent, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, color = if (enabled) OnAccent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
            style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color = Color.Unspecified) {
    val shape = RoundedCornerShape(18.dp)
    val c = if (color == Color.Unspecified) MaterialTheme.colorScheme.primary else color
    Row(
        modifier.fillMaxWidth().heightIn(min = 50.dp).clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape)
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, tint = c, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, color = c, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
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
fun Bubble(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 40.dp, silver: Boolean = false) {
    Box(modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(if (silver) SilverBrush else AccentBrush), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = if (silver) Color(0xFF20252C) else OnAccent, modifier = Modifier.size(size * 0.52f))
    }
}

@Composable
fun SmallNote(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    if (text.isBlank()) return
    Text(text, style = MaterialTheme.typography.bodySmall,
        color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else color, modifier = modifier)
}

@Composable
fun GlassChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier.clip(shape)
            .background(if (selected) AccentBrushH else SolidColor(Glass.strongFill()))
            .border(1.dp, if (selected) SolidColor(Color.Transparent) else Glass.edge(), shape)
            .clickable(onClick = onClick).padding(horizontal = 15.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
            color = if (selected) OnAccent else MaterialTheme.colorScheme.onSurface, maxLines = 1)
    }
}

/** A row of choices that fill the width, like an iOS segmented control. */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Row(modifier.fillMaxWidth().clip(shape).background(Glass.fill()).border(1.dp, Glass.edge(), shape).padding(4.dp)) {
        options.forEachIndexed { i, o ->
            val sel = i == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .background(if (sel) AccentBrushH else SolidColor(Color.Transparent))
                    .clickable { onSelect(i) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(o, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                    color = if (sel) OnAccent else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun GlassField(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    placeholder: String = "", number: Boolean = false, suffix: String = "", singleLine: Boolean = true
) {
    val shape = RoundedCornerShape(16.dp)
    Column(modifier) {
        if (label.isNotBlank()) Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        Row(
            Modifier.fillMaxWidth().clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape)
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) {
                if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                BasicTextField(
                    value = value, onValueChange = onChange, singleLine = singleLine,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    else KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = label.ifBlank { placeholder } }
                )
            }
            if (suffix.isNotBlank()) Text(suffix, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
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

@Composable
fun GoldSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(
        checkedThumbColor = Color.White, checkedTrackColor = GoldMid, checkedBorderColor = GoldMid,
        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant, uncheckedTrackColor = Glass.strongFill()
    ))
}

/** A floating glass sheet in the middle of the screen. */
@Composable
fun GlassDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val shape = RoundedCornerShape(28.dp)
        Column(
            Modifier.padding(horizontal = 22.dp).fillMaxWidth().clip(shape)
                .background(if (isDark()) Color(0xFF1D1A13) else Color(0xFFFFFDF8)).border(1.dp, Glass.edge(), shape).padding(22.dp),
            content = content
        )
    }
}

@Composable
fun ChangeTag(delta: Double?, modifier: Modifier = Modifier, onDark: Boolean = false) {
    if (delta == null || kotlin.math.abs(delta) < 0.5) {
        if (delta != null) Text("No change", style = MaterialTheme.typography.bodySmall,
            color = if (onDark) Color.White.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
        return
    }
    val up = delta > 0
    val c = if (up) UpColor else DownColor
    Box(modifier.clip(RoundedCornerShape(50)).background(c.copy(alpha = 0.16f)).padding(horizontal = 9.dp, vertical = 3.dp)) {
        Text((if (up) "▲ " else "▼ ") + Fmt.tk(kotlin.math.abs(delta)), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c)
    }
}
