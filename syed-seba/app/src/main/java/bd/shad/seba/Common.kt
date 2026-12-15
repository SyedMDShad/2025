package bd.shad.seba

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

fun openUrl(ctx: Context, url: String) {
    if (url.isBlank()) return
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        Toast.makeText(ctx, "No app can open this link", Toast.LENGTH_SHORT).show()
    }
}

/** Opens the phone dialer with the number filled in. Nothing is called until you press call. */
fun dial(ctx: Context, code: String) {
    if (code.isBlank()) return
    try {
        ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(code))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        Toast.makeText(ctx, "No dialer found", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun SmallNote(text: String, modifier: Modifier = Modifier) {
    if (text.isBlank()) return
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

@Composable
fun KeyValue(k: String, v: String) {
    if (v.isBlank()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(k, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.4f))
        Text(v, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(0.6f))
    }
}

data class PickItem(val key: String, val title: String, val subtitle: String = "")

class PickRequest(val title: String, val items: List<PickItem>, val onPick: (PickItem) -> Unit)

/** One stop picker for the whole app, drawn above everything in the same window. */
class PickerHost {
    var request by mutableStateOf<PickRequest?>(null)
    fun open(title: String, items: List<PickItem>, onPick: (PickItem) -> Unit) { request = PickRequest(title, items, onPick) }
}

val LocalPicker = staticCompositionLocalOf { PickerHost() }

/** Full screen list with search, used to pick a stop or station. */
@Composable
fun PickerOverlay(req: PickRequest, onDismiss: () -> Unit) {
    var q by remember(req) { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val shown = remember(q, req) {
        val t = q.trim().lowercase()
        if (t.isEmpty()) req.items else req.items.filter { it.title.lowercase().contains(t) || it.subtitle.contains(q.trim()) }
            .sortedBy { if (it.title.lowercase().startsWith(t)) 0 else 1 }
    }
    BackHandler(onBack = onDismiss)
    LaunchedEffect(req) { runCatching { focus.requestFocus(); keyboard?.show() } }
    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 20.dp)) {
            LargeTitle(req.title) { GlassCircleButton(Icons.Filled.Close, "Close", onDismiss) }
            GlassSearch(q, { q = it }, "Search stops", focusRequester = focus)
            Spacer(Modifier.height(12.dp))
            if (shown.isEmpty()) EmptyState("No stop found", "Try a shorter word, like Mirpur or Farm.")
            else GlassCard(Modifier.weight(1f, fill = false), padding = 0.dp) {
                LazyColumn {
                    items(shown, key = { it.key }) { item ->
                        Row(Modifier.fillMaxWidth().clickable { keyboard?.hide(); req.onPick(item); onDismiss() }
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Place, null, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                if (item.subtitle.isNotBlank()) SmallNote(item.subtitle)
                            }
                        }
                        SoftDivider(Modifier.padding(start = 48.dp))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}


/** Shown when a search finds nothing, so the screen is never blank. */
@Composable
fun EmptyState(title: String, hint: String, modifier: Modifier = Modifier) {
    GlassCard(modifier.fillMaxWidth(), padding = 24.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Bubble(Icons.Filled.SearchOff, size = 48.dp)
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}
