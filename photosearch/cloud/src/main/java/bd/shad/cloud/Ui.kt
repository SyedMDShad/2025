package bd.shad.cloud

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import bd.shad.skin.Skin
import bd.shad.skin.press
import bd.shad.skin.raised
import bd.shad.skin.sunk
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable fun dark() = LocalDark.current
val cs: ColorScheme @Composable get() = MaterialTheme.colorScheme

/** Night sky with two soft glows. */
@Composable
fun NebulaBackground(modifier: Modifier = Modifier) {
    Skin.now?.let { s -> Box(modifier.fillMaxSize().background(s.back)); return }
    val d = dark()
    val bg = cs.background
    Box(modifier.fillMaxSize().drawBehind {
        drawRect(bg)
        drawCircle(Brush.radialGradient(listOf(Violet.copy(alpha = if (d) 0.30f else 0.16f), Color.Transparent),
            center = Offset(size.width * 0.1f, size.height * 0.02f), radius = size.width * 0.9f),
            radius = size.width * 0.9f, center = Offset(size.width * 0.1f, size.height * 0.02f))
        drawCircle(Brush.radialGradient(listOf(Mint.copy(alpha = if (d) 0.16f else 0.14f), Color.Transparent),
            center = Offset(size.width * 1.0f, size.height * 0.45f), radius = size.width * 0.8f),
            radius = size.width * 0.8f, center = Offset(size.width * 1.0f, size.height * 0.45f))
    })
}

@Composable
fun Panel(modifier: Modifier = Modifier, pad: Dp = 16.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Skin.now?.let { s -> Column(modifier.raised(s, 24.dp, 5.dp).then(if (onClick != null) Modifier.press(act = onClick) else Modifier).padding(pad), content = content); return }
    val d = dark()
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.clip(shape)
            .background(if (d) Color(0xFF151D38).copy(alpha = 0.82f) else Color.White.copy(alpha = 0.9f))
            .border(1.dp, if (d) Color.White.copy(alpha = 0.07f) else Color(0xFF1B2350).copy(alpha = 0.07f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(pad),
        content = content
    )
}

@Composable
fun Title(text: String, sub: String = "", modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.headlineMedium, color = cs.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 2)
        }
        actions()
    }
}

@Composable
fun Section(text: String, modifier: Modifier = Modifier) =
    Text(text.uppercase(), modifier.padding(start = 24.dp, top = 18.dp, bottom = 8.dp), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)

@Composable
fun Note(text: String, modifier: Modifier = Modifier, color: Color = cs.onSurfaceVariant) =
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = color)

@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, brush: Brush = MainBrush, enabled: Boolean = true,
              icon: ImageVector? = null, busy: Boolean = false) {
    val shape = RoundedCornerShape(16.dp)
    val s = Skin.now
    Row(
        (if (s != null) modifier.heightIn(min = 52.dp).then(if (enabled) Modifier.raised(s, 26.dp, 4.dp, s.fill) else Modifier.sunk(s, 26.dp, 3.dp)).press(enabled && !busy, onClick)
        else modifier.heightIn(min = 52.dp).clip(shape).background(if (enabled) brush else Brush.linearGradient(listOf(cs.surfaceVariant, cs.surfaceVariant)))
            .clickable(enabled = enabled && !busy, onClick = onClick)).padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        val fg = if (enabled) OnBrush else cs.onSurfaceVariant
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = fg, strokeWidth = 2.dp)
        else if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
        if (busy || icon != null) Spacer(Modifier.width(8.dp))
        Text(text, color = fg, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color = cs.primary, enabled: Boolean = true) {
    val shape = RoundedCornerShape(14.dp)
    val s = Skin.now
    Row(
        (if (s != null) modifier.heightIn(min = 44.dp).raised(s, 22.dp, 3.dp).press(enabled, onClick)
        else modifier.heightIn(min = 44.dp).clip(shape).background(color.copy(alpha = if (enabled) 0.13f else 0.05f))
            .clickable(enabled = enabled, onClick = onClick)).padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, tint = color, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
        Text(text, color = if (enabled) color else cs.onSurfaceVariant, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
fun RoundIcon(icon: ImageVector, desc: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = cs.onBackground) {
    val s = Skin.now
    Box(if (s != null) modifier.size(42.dp).raised(s, 21.dp, 2.5.dp).press(act = onClick) else modifier.size(42.dp).clip(CircleShape).background(cs.onBackground.copy(alpha = 0.06f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = tint, modifier = Modifier.size(21.dp))
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, secret: Boolean = false,
          number: Boolean = false, singleLine: Boolean = true, placeholder: String = "") {
    var show by remember { mutableStateOf(false) }
    OutlinedTextField(
        value, onChange, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = singleLine,
        placeholder = if (placeholder.isNotEmpty()) ({ Text(placeholder) }) else null,
        visualTransformation = if (secret && !show) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = when { number -> KeyboardType.Number; secret -> KeyboardType.Password; else -> KeyboardType.Text }),
        trailingIcon = if (secret) ({ IconButton({ show = !show }) { Icon(if (show) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, if (show) "Hide" else "Show") } }) else null,
        shape = RoundedCornerShape(if (Skin.now != null) 24.dp else 14.dp)
    )
}

@Composable
fun SettingRow(title: String, sub: String = "", icon: ImageVector? = null, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            val s = Skin.now
            Box(if (s != null) Modifier.size(36.dp).sunk(s, 12.dp, 3.dp) else Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(cs.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = cs.primary, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = cs.onSurface)
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        trailing()
    }
}

@Composable
fun ToggleRow(title: String, sub: String, checked: Boolean, icon: ImageVector? = null, onChange: (Boolean) -> Unit) =
    SettingRow(title, sub, icon, onClick = { onChange(!checked) }) {
        Switch(checked, onChange, colors = if (Skin.now != null) SwitchDefaults.colors(checkedTrackColor = Skin.now!!.fill, checkedThumbColor = Skin.now!!.onFill, uncheckedTrackColor = cs.surfaceVariant, uncheckedBorderColor = cs.outlineVariant) else SwitchDefaults.colors(checkedTrackColor = cs.primary))
    }

@Composable
fun Bar(fraction: Float, modifier: Modifier = Modifier, brush: Brush = MainBrush, height: Dp = 8.dp) {
    val s = Skin.now
    Box(if (s != null) modifier.fillMaxWidth().height(height).sunk(s, height / 2, 1.5.dp).clip(CircleShape) else modifier.fillMaxWidth().height(height).clip(CircleShape).background(cs.onSurface.copy(alpha = 0.08f))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(brush))
    }
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Skin.now?.let { s ->
        Box(Modifier.raised(s, 20.dp, 2.5.dp, if (selected) s.fill else null).press(act = onClick).padding(horizontal = 14.dp, vertical = 9.dp)) { Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) s.onFill else s.text) }
        return
    }
    val shape = RoundedCornerShape(50)
    Box(Modifier.clip(shape).background(if (selected) cs.primary.copy(alpha = 0.2f) else cs.onSurface.copy(alpha = 0.06f))
        .border(BorderStroke(1.dp, if (selected) cs.primary.copy(alpha = 0.6f) else Color.Transparent), shape)
        .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) cs.primary else cs.onSurface)
    }
}

@Composable
fun Line() = HorizontalDivider(Modifier.padding(start = 16.dp), color = cs.outlineVariant)

@Composable
fun Busy(text: String) {
    Column(Modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = cs.primary)
        Spacer(Modifier.height(14.dp))
        Text(text, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
fun ErrorBox(text: String, retry: (() -> Unit)? = null) {
    Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.ErrorOutline, null, tint = Danger)
            Spacer(Modifier.width(10.dp))
            Text(text, Modifier.weight(1f), color = cs.onSurface, style = MaterialTheme.typography.bodyMedium)
        }
        if (retry != null) { Spacer(Modifier.height(10.dp)); SoftButton("Try again", retry, icon = Icons.Filled.Refresh) }
    }
}

@Composable
fun Credit() {
    Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Developed by Syed MD Shad", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
        Text("Shad.Linux@Gmail.Com", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        Text("+8801756684429", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
    }
}

@Composable
fun Dialog(title: String, onDismiss: () -> Unit, confirm: String, onConfirm: () -> Unit, confirmEnabled: Boolean = true,
           dismiss: String = "Cancel", danger: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, containerColor = cs.surface, shape = RoundedCornerShape(24.dp),
        title = { Text(title) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = content) },
        confirmButton = { TextButton(onConfirm, enabled = confirmEnabled) { Text(confirm, color = if (danger) Danger else cs.primary, fontWeight = FontWeight.SemiBold) } },
        dismissButton = if (dismiss.isNotEmpty()) ({ TextButton(onDismiss) { Text(dismiss) } }) else null)
}

object When {
    private val day = SimpleDateFormat("d MMM yyyy", Locale.US)
    private val time = SimpleDateFormat("h:mm a", Locale.US)
    fun short(t: Long): String {
        if (t <= 0) return ""
        val now = System.currentTimeMillis()
        return if (now - t < 20 * 3600_000L && day.format(Date(t)) == day.format(Date(now))) time.format(Date(t)) else day.format(Date(t))
    }
    fun full(t: Long) = if (t <= 0) "" else day.format(Date(t)) + ", " + time.format(Date(t))
}

fun kindIcon(k: Kind): ImageVector = when (k) {
    Kind.FOLDER -> Icons.Filled.Folder
    Kind.IMAGE -> Icons.Filled.Image
    Kind.VIDEO -> Icons.Filled.Movie
    Kind.AUDIO -> Icons.Filled.MusicNote
    Kind.PDF -> Icons.Filled.PictureAsPdf
    Kind.DOC -> Icons.Filled.Description
    Kind.ARCHIVE -> Icons.Filled.FolderZip
    Kind.APK -> Icons.Filled.Android
    Kind.OTHER -> Icons.Filled.InsertDriveFile
}

fun kindColor(k: Kind): Color = Skin.now?.let { s -> when (k) {
    Kind.FOLDER, Kind.VIDEO -> s.accent
    Kind.IMAGE -> s.c2
    Kind.AUDIO, Kind.APK -> s.c3
    Kind.PDF -> s.bad
    Kind.ARCHIVE -> s.c4
    else -> s.muted
} } ?: when (k) {
    Kind.FOLDER -> Periwinkle
    Kind.IMAGE -> Color(0xFFFF9BB8)
    Kind.VIDEO -> Color(0xFFB79CFF)
    Kind.AUDIO -> Amber
    Kind.PDF -> Color(0xFFFF7A6B)
    Kind.DOC -> Sky
    Kind.ARCHIVE -> Color(0xFFE0B46B)
    Kind.APK -> Mint
    Kind.OTHER -> Color(0xFF9AA4C8)
}
