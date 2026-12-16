package bd.shad.madrasa

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.util.Calendar

/** A scrolling page with the glass header. Root pages get a large title; inner pages a back button. */
@Composable
fun Page(
    title: String,
    subtitle: String = "",
    root: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
    bottomBar: (@Composable BoxScope.() -> Unit)? = null,
    content: LazyListScope.() -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding().imePadding(),
            state = rememberLazyListState(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 130.dp)
        ) {
            item(key = "header") {
                if (root) LargeTitle(title, subtitle, trailing = { Row(verticalAlignment = Alignment.CenterVertically, content = trailing) })
                else Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { PageHeader(title, subtitle) { Nav.back() } }
                    trailing()
                }
            }
            content()
        }
        bottomBar?.invoke(this)
    }
}

@Composable
fun BottomAction(text: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 14.dp)) {
        PrimaryButton(text, onClick, icon = icon)
    }
}

@Composable
fun Input(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    type: FType = FType.TEXT, hint: String = "", singleLine: Boolean = true, minLines: Int = 1
) {
    val kb = when (type) {
        FType.NUMBER, FType.MONEY -> KeyboardOptions(keyboardType = KeyboardType.Decimal)
        FType.PHONE -> KeyboardOptions(keyboardType = KeyboardType.Phone)
        else -> KeyboardOptions.Default
    }
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        placeholder = { if (hint.isNotBlank()) Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)) },
        singleLine = singleLine, minLines = minLines, keyboardOptions = kb,
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Glass.strongFill(), unfocusedContainerColor = Glass.fill(),
            focusedBorderColor = MaterialTheme.colorScheme.primary, unfocusedBorderColor = MaterialTheme.colorScheme.outline
        ),
        modifier = modifier.fillMaxWidth().padding(bottom = 10.dp)
    )
}

/** A field that opens a picker when tapped. */
@Composable
fun PickerField(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier, onClear: (() -> Unit)? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.fillMaxWidth().padding(bottom = 10.dp).clip(shape).background(Glass.fill())
            .border(1.dp, MaterialTheme.colorScheme.outline, shape).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value.ifBlank { "Tap to choose" }, style = MaterialTheme.typography.bodyLarge,
                color = if (value.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onSurface,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (onClear != null && value.isNotBlank()) {
            Icon(Icons.Filled.Close, "Clear $label", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp).clickable(onClick = onClear))
        }
    }
}

fun pickDate(current: String, onPick: (String) -> Unit) {
    val c = Calendar.getInstance()
    Fmt.parse(current)?.let { c.time = it }
    DatePickerDialog(Ui.act, { _, y, m, d -> onPick("%04d-%02d-%02d".format(y, m + 1, d)) },
        c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
}

fun pickTime(current: String, onPick: (String) -> Unit) {
    val p = current.split(":")
    val h = p.getOrNull(0)?.toIntOrNull() ?: 20
    val m = p.getOrNull(1)?.toIntOrNull() ?: 0
    TimePickerDialog(Ui.act, { _, hh, mm -> onPick("%02d:%02d".format(hh, mm)) }, h, m, false).show()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChoiceChips(options: List<String>, selected: String, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> GlassChip(o, o == selected, { onPick(o) }) }
    }
}

/** Month picker row: ‹ December 2026 › */
@Composable
fun MonthBar(month: String, onChange: (String) -> Unit) {
    GlassCard(padding = 8.dp, modifier = Modifier.padding(bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassCircleButton(Icons.Filled.ChevronLeft, "Previous month", { onChange(Fmt.shiftMonth(month, -1)) })
            Text(Fmt.month(month), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            GlassCircleButton(Icons.Filled.ChevronRight, "Next month", { onChange(Fmt.shiftMonth(month, 1)) })
        }
    }
}

@Composable
fun DateBar(date: String, onChange: (String) -> Unit) {
    GlassCard(padding = 8.dp, modifier = Modifier.padding(bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassCircleButton(Icons.Filled.ChevronLeft, "Previous day", { onChange(Fmt.fromMillis(Fmt.millis(date) - 86_400_000L + 3_600_000L)) })
            Column(Modifier.weight(1f).clickable { pickDate(date, onChange) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Fmt.date(date), style = MaterialTheme.typography.titleMedium)
                Text(Fmt.daysEn.getOrElse(Fmt.weekday(date)) { "" } + if (date == Fmt.today()) " · Today" else "",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            GlassCircleButton(Icons.Filled.ChevronRight, "Next day", { onChange(Fmt.fromMillis(Fmt.millis(date) + 86_400_000L + 3_600_000L)) })
        }
    }
}

@Composable
fun PhotoAvatar(file: String, name: String, size: Dp = 44.dp) {
    val bmp = remember(file) {
        if (file.isBlank()) null else runCatching { BitmapFactory.decodeFile(File(Db.photoDir, file).path)?.asImageBitmap() }.getOrNull()
    }
    Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Text(name.trim().take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun RecordRow(title: String, sub: String, trail: String, first: Boolean, last: Boolean, lead: @Composable () -> Unit, trailColor: Color = Color.Unspecified, onClick: () -> Unit) {
    GroupRow(first, last, onClick = onClick) {
        lead()
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title.ifBlank { "(no name)" }, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (trail.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(trail, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End,
                color = if (trailColor == Color.Unspecified) MaterialTheme.colorScheme.primary else trailColor, maxLines = 2)
        }
    }
}

@Composable
fun EmptyCard(text: String, icon: ImageVector = Icons.Filled.Info) {
    GlassCard(modifier = Modifier.padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(icon)
            Spacer(Modifier.width(14.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    GlassCard(modifier, padding = 14.dp) {
        val base = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold)
        Text(value, style = if (value.length > 9) base.copy(fontSize = 15.sp) else if (value.length > 7) base.copy(fontSize = 18.sp) else base, maxLines = 1,
            color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color, overflow = TextOverflow.Ellipsis)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Buttons for things you can do with a record, two per row. */
@Composable
fun ActionGrid(actions: List<Pair<Pair<String, ImageVector>, () -> Unit>>) {
    actions.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { (li, run) ->
                val shape = RoundedCornerShape(18.dp)
                Row(
                    Modifier.weight(1f).height(52.dp).clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape)
                        .clickable(onClick = run).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(li.second, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(li.first, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, fontSize = 14.sp)
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, yes: String, onYes: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) }, text = { Text(text) },
        confirmButton = { TextButton(onClick = { onDismiss(); onYes() }) { Text(yes, color = Bad) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun SmallIconButton(icon: ImageVector, desc: String, onClick: () -> Unit) {
    GlassCircleButton(icon, desc, onClick, Modifier.padding(start = 8.dp), size = 42.dp)
}

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(AccentBrushH))
    }
}

@Composable
fun SearchBox(value: String, onChange: (String) -> Unit, hint: String = "Search") {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true,
        placeholder = { Text(hint) }, leadingIcon = { Icon(Icons.Filled.Search, null) },
        trailingIcon = { if (value.isNotEmpty()) Icon(Icons.Filled.Close, "Clear search", Modifier.clickable { onChange("") }) },
        shape = RoundedCornerShape(50),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Glass.strongFill(), unfocusedContainerColor = Glass.fill(),
            focusedBorderColor = MaterialTheme.colorScheme.primary, unfocusedBorderColor = Color.Transparent
        ),
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
    )
}

@Composable
fun FloatingAdd(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier.navigationBarsPadding().padding(end = 20.dp, bottom = 22.dp).height(56.dp)
            .shadow(if (isDark()) 0.dp else 14.dp, shape, ambientColor = Ruby, spotColor = Ruby)
            .clip(shape).background(AccentBrushH).clickable(onClick = onClick).padding(horizontal = 20.dp)
            .semantics { contentDescription = text },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Add, null, tint = OnAccent)
        Spacer(Modifier.width(6.dp))
        Text(text, color = OnAccent, style = MaterialTheme.typography.labelLarge)
    }
}
