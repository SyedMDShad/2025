package bd.shad.pdf

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun sizeText(b: Long): String = when {
    b >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f GB", b / 1073741824.0)
    b >= 1024L * 1024 -> String.format(Locale.US, "%.1f MB", b / 1048576.0)
    b >= 1024 -> "${b / 1024} KB"
    else -> "$b B"
}

fun dateText(t: Long): String {
    val now = System.currentTimeMillis()
    val day = SimpleDateFormat("yyyyMMdd", Locale.US)
    return when {
        day.format(Date(t)) == day.format(Date(now)) -> "Today " + SimpleDateFormat("h:mm a", Locale.US).format(Date(t))
        day.format(Date(t)) == day.format(Date(now - 86400000L)) -> "Yesterday"
        else -> SimpleDateFormat("d MMM yyyy", Locale.US).format(Date(t))
    }
}

fun pagesText(n: Int) = if (n == 1) "1 page" else "$n pages"

/** Small pictures of first pages, kept in memory while the app is open. */
object Thumbs {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    fun get(key: String): Bitmap? = cache.get(key)
    fun put(key: String, b: Bitmap) { cache.put(key, b) }
}

@Composable
fun DocThumb(s: AppState, d: Doc, width: Dp = 52.dp, height: Dp = 68.dp) {
    val key = d.id + "_" + d.modified
    val bmp by produceState(Thumbs.get(key), key) {
        if (value == null && !d.locked) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    PageRenderer(s.store.fileOf(d)).use { r -> r.render(0, 220) }
                }.getOrNull()?.also { Thumbs.put(key, it) }
            }
        }
    }
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.size(width, height).clip(shape).background(Color.White).border(1.dp, MaterialTheme.colorScheme.outline, shape),
        contentAlignment = Alignment.Center
    ) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        else Icon(if (d.locked) Icons.Filled.Lock else Icons.Filled.PictureAsPdf, null, tint = Scarlet, modifier = Modifier.size(24.dp))
    }
}

@Composable
fun DocRow(s: AppState, d: Doc, first: Boolean, last: Boolean, trailing: @Composable RowScope.() -> Unit = {}, onClick: () -> Unit) {
    GroupRow(first, last, onClick = onClick) {
        DocThumb(s, d)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(d.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (d.locked) {
                    Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                }
                val parts = listOfNotNull(if (d.pages > 0) pagesText(d.pages) else null, sizeText(d.size), dateText(d.modified))
                Text(parts.joinToString("  ·  "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing()
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.fillMaxWidth().height(50.dp).clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            BasicTextField(value, onChange, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint })
        }
        if (value.isNotEmpty()) Icon(Icons.Filled.Close, "Clear search", tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp).clickable { onChange("") })
    }
}

@Composable
fun GlassField(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    password: Boolean = false, number: Boolean = false, onDone: (() -> Unit)? = null
) {
    var show by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
        Row(
            Modifier.fillMaxWidth().height(52.dp).clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value, onChange, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                visualTransformation = if (password && !show) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(
                    keyboardType = when { password -> KeyboardType.Password; number -> KeyboardType.Text; else -> KeyboardType.Text },
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
                modifier = Modifier.weight(1f).semantics { contentDescription = label }
            )
            if (password) Icon(if (show) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, if (show) "Hide password" else "Show password",
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp).clickable { show = !show })
        }
    }
}

@Composable
fun BusyOverlay(s: AppState) {
    val label = s.busy ?: return
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center
    ) {
        GlassCard(Modifier.padding(40.dp).widthIn(max = 320.dp), strong = true, padding = 24.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (s.progress in 0f..1f) {
                    LinearProgressIndicator(progress = { s.progress }, color = Scarlet, trackColor = Scarlet.copy(alpha = 0.18f),
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape))
                } else CircularProgressIndicator(color = Scarlet, strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
                Spacer(Modifier.height(16.dp))
                Text(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
fun MessageLayer(s: AppState) {
    s.error?.let { msg ->
        AlertDialog(
            onDismissRequest = { s.error = null },
            confirmButton = { TextButton(onClick = { s.error = null }) { Text("OK") } },
            title = { Text("Could not finish") },
            text = { Text(msg) },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }
    val t = s.toast
    LaunchedEffect(t) { if (t != null) { delay(2600); if (s.toast == t) s.toast = null } }
    if (t != null) {
        Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 96.dp, start = 24.dp, end = 24.dp), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(Ink.copy(alpha = 0.92f)).clickable { s.toast = null }
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) { Text(t, color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
fun NameDialog(title: String, start: String, button: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var text by remember { mutableStateOf(start) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { GlassField(text, { text = it }, "Name", onDone = { if (text.isNotBlank()) onOk(text.trim()) }) },
        confirmButton = { TextButton(onClick = { if (text.isNotBlank()) onOk(text.trim()) }, enabled = text.isNotBlank()) { Text(button) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, button: String, danger: Boolean = false, onDismiss: () -> Unit, onOk: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onOk) { Text(button, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

/**
 * Shows [content] with the password of a locked file (or null for files without one).
 * For a locked file it first asks for the password and checks it.
 */
@Composable
fun PasswordGate(s: AppState, d: Doc, content: @Composable (String?) -> Unit) {
    val known = s.passwords[d.id]
    if (!d.locked || known != null) { content(known); return }
    var pw by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun check() {
        if (pw.isEmpty() || checking) return
        checking = true
        scope.launchIo {
            val ok = runCatching { Pdf.checkPassword(s.store.fileOf(d), pw) }.getOrDefault(false)
            withContext(Dispatchers.Main) { checking = false; if (ok) s.passwords[d.id] = pw else wrong = true }
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Bubble(Icons.Filled.Lock, filled = true)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("This PDF has a password", style = MaterialTheme.typography.titleMedium)
                    SmallNote("Type it once to open it. It is not saved.")
                }
            }
            Spacer(Modifier.height(16.dp))
            GlassField(pw, { pw = it; wrong = false }, "Password", password = true, onDone = { check() })
            if (wrong) SmallNote("That password is not right.", Modifier.padding(top = 8.dp, start = 6.dp), MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(16.dp))
            PrimaryButton(if (checking) "Checking" else "Open", { check() }, enabled = pw.isNotEmpty() && !checking, icon = Icons.Filled.LockOpen)
        }
    }
}

fun kotlinx.coroutines.CoroutineScope.launchIo(block: suspend () -> Unit) =
    launch(Dispatchers.IO) { block() }

@Composable
fun EmptyNote(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Bubble(icon, size = 64.dp, filled = true)
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(4.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** A document that no longer exists (deleted forever) closes its screen. */
@Composable
fun WithDoc(s: AppState, id: String, content: @Composable (Doc) -> Unit) {
    val docs by s.store.docs.collectAsStateCompat()
    val d = docs.firstOrNull { it.id == id }
    if (d == null) {
        if (LocalActive.current) LaunchedEffect(Unit) { s.back() }
        return
    }
    content(d)
}

@Composable
fun <T> kotlinx.coroutines.flow.StateFlow<T>.collectAsStateCompat(): State<T> = collectAsState()

@Composable
fun BoldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
}

/** Stops the current job with a message people can read. */
fun fail(msg: String): Nothing = throw IllegalStateException(msg)
