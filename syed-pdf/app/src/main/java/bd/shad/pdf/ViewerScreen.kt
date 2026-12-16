package bd.shad.pdf

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tom_roush.pdfbox.rendering.PDFRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.ceil

/** Pages that can be drawn on screen, from the phone's own reader or (if that fails) from PDFBox. */
class Viewable(
    val sizes: List<Pair<Float, Float>>,
    val render: suspend (Int, Int) -> Bitmap,
    val close: () -> Unit
) { val count get() = sizes.size }

fun openViewable(file: File, password: String?): Viewable {
    if (password == null) {
        try {
            val r = PageRenderer(file)
            val sizes = r.sizes().map { it.first.toFloat() to it.second.toFloat() }
            return Viewable(sizes, { i, w -> r.render(i, w) }, { r.close() })
        } catch (e: Exception) { /* fall back to PDFBox */ }
    }
    val d = Pdf.open(file, password)
    val renderer = PDFRenderer(d)
    val lock = Mutex()
    val sizes = d.pages.map { p ->
        val turned = p.rotation % 180 != 0
        if (turned) p.cropBox.height to p.cropBox.width else p.cropBox.width to p.cropBox.height
    }
    return Viewable(sizes, { i, w ->
        lock.withLock {
            val scale = (w / sizes[i].first).coerceIn(0.1f, 6f)
            renderer.renderImage(i, scale)
        }
    }, { runCatching { d.close() } })
}

@Composable
fun ViewerScreen(s: AppState, id: String) {
    WithDoc(s, id) { d ->
        var rename by remember { mutableStateOf(false) }
        var delete by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassCircleButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", { s.back() })
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).clickable { rename = true }.semantics { contentDescription = "Rename" }) {
                    Text(d.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onBackground)
                    Text(listOfNotNull(if (d.pages > 0) pagesText(d.pages) else null, sizeText(d.size), if (d.locked) "Password on" else null).joinToString("  ·  "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(8.dp))
                GlassCircleButton(Icons.Filled.Share, "Share", { s.share(listOf(d)) })
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                PasswordGateBox(s, d) { pw -> PageList(s, d, pw) }
            }
            ActionBar(s, d, onRename = { rename = true }, onDelete = { delete = true })
        }
        if (rename) NameDialog("Rename", d.name, "Save", { rename = false }) { s.store.rename(d.id, it); rename = false }
        if (delete) ConfirmDialog("Delete this PDF?", "It goes to Recently deleted in Settings, where you can bring it back.", "Delete", true,
            { delete = false }) {
            delete = false; s.store.trash(d.id); s.back(); s.toast = "Moved to Recently deleted"
        }
    }
}

@Composable
private fun PasswordGateBox(s: AppState, d: Doc, content: @Composable (String?) -> Unit) {
    if (d.locked && s.passwords[d.id] == null) {
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) { PasswordGate(s, d) { content(it) } }
    } else content(s.passwords[d.id])
}

@Composable
private fun PageList(s: AppState, d: Doc, password: String?) {
    val key = d.id + "_" + d.modified
    val state by produceState<Result<Viewable>?>(null, key, password) {
        value = withContext(Dispatchers.IO) { runCatching { openViewable(s.store.fileOf(d), password) } }
    }
    val st = state
    DisposableEffect(st) { onDispose { st?.getOrNull()?.close?.invoke() } }
    when {
        st == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Scarlet) }
        st.isFailure -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            EmptyNote(Icons.Filled.BrokenImage, "This PDF could not be shown", "The file may be damaged. You can still share it or open it with another app.")
        }
        else -> Pages(st.getOrThrow(), key)
    }
}

@Composable
private fun Pages(v: Viewable, key: String) {
    var scale by remember { mutableFloatStateOf(1f) }
    val list = rememberLazyListState()
    val hScroll = rememberScrollState()
    val cache = remember(key) { object : LruCache<String, Bitmap>(64 * 1024 * 1024) { override fun sizeOf(k: String, b: Bitmap) = b.byteCount } }
    val density = LocalDensity.current
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val ev = awaitPointerEvent()
                        if (ev.changes.count { it.pressed } >= 2) {
                            val z = ev.calculateZoom()
                            if (z != 1f) {
                                scale = (scale * z).coerceIn(1f, 4f)
                                ev.changes.forEach { it.consume() }
                            }
                        }
                    } while (ev.changes.any { it.pressed })
                }
            }
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { scale = if (scale > 1.2f) 1f else 2.2f }) }
    ) {
        val viewW = maxWidth
        val pageW = viewW * scale
        val renderScale = ceil(scale.toDouble()).toFloat().coerceIn(1f, 3f)
        val renderPx = with(density) { (viewW * renderScale).toPx() }.toInt().coerceAtMost(3000)
        LazyColumn(
            Modifier.fillMaxHeight().horizontalScroll(hScroll, enabled = scale > 1f).width(pageW),
            state = list, contentPadding = PaddingValues(start = 14.dp * (1f / scale), end = 14.dp * (1f / scale), top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(v.count) { i ->
                val (pw, ph) = v.sizes[i]
                val ratio = if (pw > 0 && ph > 0) pw / ph else 0.707f
                val bmp by produceState<Bitmap?>(cache.get("$i@$renderPx"), i, renderPx) {
                    if (value == null) {
                        value = withContext(Dispatchers.IO) { runCatching { v.render(i, renderPx) }.getOrNull() }?.also { cache.put("$i@$renderPx", it) }
                    }
                }
                val shape = RoundedCornerShape(6.dp)
                Box(
                    Modifier.fillMaxWidth().aspectRatio(ratio).clip(shape).background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outline, shape).semantics { contentDescription = "Page ${i + 1}" },
                    contentAlignment = Alignment.Center
                ) {
                    val b = bmp
                    if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize())
                    else CircularProgressIndicator(color = Scarlet.copy(alpha = 0.5f), strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                }
            }
        }
        val first = list.firstVisibleItemIndex + 1
        Box(
            Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(50)).background(Ink.copy(alpha = 0.72f))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) { Text("$first / ${v.count}", color = Color.White, style = MaterialTheme.typography.labelMedium) }
    }
}

@Composable
private fun ActionBar(s: AppState, d: Doc, onRename: () -> Unit, onDelete: () -> Unit) {
    val shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape)
            .horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Act(Icons.Filled.TextFields, "Read text") { s.go(Screen.Text(d.id)) }
        Act(Icons.Filled.Draw, "Sign") { s.go(Screen.Sign(d.id)) }
        Act(Icons.Filled.GridView, "Pages") { s.go(Screen.Organize(d.id)) }
        Act(Icons.Filled.Compress, "Compress") { s.go(Screen.Compress(d.id)) }
        Act(Icons.Filled.CallSplit, "Split") { s.go(Screen.Split(d.id)) }
        Act(Icons.Filled.MergeType, "Merge") { s.go(Screen.Merge(listOf(d.id))) }
        Act(if (d.locked) Icons.Filled.LockOpen else Icons.Filled.Lock, if (d.locked) "Unlock" else "Password") { s.go(Screen.Lock(d.id)) }
        Act(Icons.Filled.Download, "Save to phone") { s.saveToPhone(d) }
        Act(Icons.Filled.OpenInNew, "Open with") { s.openWithOtherApp(d) }
        Act(Icons.Filled.Edit, "Rename", onRename)
        Act(Icons.Filled.Delete, "Delete", onDelete)
    }
}

@Composable
private fun Act(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.width(76.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 6.dp)
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Bubble(icon, size = 40.dp)
        Spacer(Modifier.height(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
