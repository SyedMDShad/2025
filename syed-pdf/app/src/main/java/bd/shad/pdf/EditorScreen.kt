package bd.shad.pdf

import android.graphics.Bitmap
import android.graphics.PointF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.min

/** Small cache of finished-page pictures for the editor, keyed by the page's settings. */
private object Previews {
    private val cache = object : android.util.LruCache<String, Bitmap>(40 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    fun key(p: ScanPage, size: Int) = "${p.id}|${p.quad.pts.joinToString { "${it.x},${it.y}" }}|${p.turn}|${p.filter}|$size"
    fun get(k: String): Bitmap? = cache.get(k)
    fun put(k: String, b: Bitmap) { cache.put(k, b) }
}

@Composable
fun EditorScreen(s: AppState, a: Actions) {
    if (s.pages.isEmpty()) {
        if (LocalActive.current) LaunchedEffect(Unit) { s.back() }
        return
    }
    val idx = s.current.coerceIn(0, s.pages.lastIndex)
    val page = s.pages[idx]
    var cropping by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }

    fun update(p: ScanPage) { if (idx in s.pages.indices) s.pages[idx] = p }

    Column(Modifier.fillMaxSize()) {
        // Top bar
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassCircleButton(Icons.Filled.Close, "Discard", { discard = true })
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (cropping) "Adjust the corners" else "Page ${idx + 1} of ${s.pages.size}", style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground)
                SmallNote(if (cropping) "Drag the round handles onto the paper's corners" else if (page.auto) "Paper found automatically" else "")
            }
            if (!cropping) {
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(AccentBrushH).clickable { saving = true }
                        .padding(horizontal = 18.dp, vertical = 11.dp).semantics { contentDescription = "Save PDF" }
                ) { Text("Save PDF", color = OnAccent, style = MaterialTheme.typography.labelLarge) }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
            if (cropping) CropView(page, onChange = { q -> update(page.copy(quad = q, auto = false)) })
            else PagePreview(page)
        }

        if (cropping) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("Auto", {
                    s.work("Finding the paper") {
                        val small = Scan.decodeMax(page.source, 900)
                        val q = Scan.findPaper(small); small.recycle()
                        withContext(Dispatchers.Main) {
                            if (q != null) update(page.copy(quad = q, auto = true)) else s.toast = "Could not find the paper. Drag the corners instead."
                        }
                    }
                }, Modifier.weight(1f), icon = Icons.Filled.AutoFixHigh)
                GhostButton("Full photo", { update(page.copy(quad = Quad.FULL, auto = false)) }, Modifier.weight(1f), icon = Icons.Filled.Fullscreen)
            }
            PrimaryButton("Done", { cropping = false }, Modifier.padding(horizontal = 18.dp).padding(bottom = 16.dp), icon = Icons.Filled.Check)
        } else {
            // Filters
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Filter.entries.forEach { f -> GlassChip(f.label, page.filter == f, { update(page.copy(filter = f)) }) }
            }
            // Page strip
            PageStrip(s, idx)
            // Tools
            val shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
            Row(
                Modifier.fillMaxWidth().clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape)
                    .horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                EdTool(Icons.Filled.Crop, "Crop") { cropping = true }
                EdTool(Icons.Filled.Rotate90DegreesCw, "Rotate") { update(page.copy(turn = (page.turn + 90) % 360)) }
                EdTool(Icons.Filled.ChevronLeft, "Earlier", enabled = idx > 0) {
                    val p = s.pages.removeAt(idx); s.pages.add(idx - 1, p); s.current = idx - 1
                }
                EdTool(Icons.Filled.ChevronRight, "Later", enabled = idx < s.pages.lastIndex) {
                    val p = s.pages.removeAt(idx); s.pages.add(idx + 1, p); s.current = idx + 1
                }
                EdTool(Icons.Filled.Delete, "Remove") {
                    val p = s.pages.removeAt(idx); p.source.delete()
                    if (s.pages.isEmpty()) { s.back(); s.toast = "No pages left" }
                    else s.current = idx.coerceAtMost(s.pages.lastIndex)
                }
                Box {
                    EdTool(Icons.Filled.AddPhotoAlternate, "Add page") { addMenu = true }
                    DropdownMenu(addMenu, { addMenu = false }) {
                        DropdownMenuItem({ Text("Scan with camera") }, { addMenu = false; a.scan() }, leadingIcon = { Icon(Icons.Filled.DocumentScanner, null) })
                        DropdownMenuItem({ Text("Take a photo") }, { addMenu = false; a.camera() }, leadingIcon = { Icon(Icons.Filled.PhotoCamera, null) })
                        DropdownMenuItem({ Text("From photos") }, { addMenu = false; a.photos(s.editorScan) }, leadingIcon = { Icon(Icons.Filled.PhotoLibrary, null) })
                    }
                }
            }
        }
    }

    if (saving) NameDialog("Save as PDF", "Scan ${Store.stamp()}", "Save", { saving = false }) { name ->
        saving = false; s.saveScan(name)
    }
    if (discard) ConfirmDialog("Discard these pages?", "The ${pagesText(s.pages.size)} you added here will not be saved.", "Discard", true,
        { discard = false }) {
        discard = false; s.clearScan(); s.back()
    }
}

@Composable
private fun EdTool(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        Modifier.width(70.dp).clip(RoundedCornerShape(16.dp)).clickable(enabled = enabled, onClick = onClick).padding(vertical = 6.dp)
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Bubble(icon, size = 40.dp, tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f))
        Spacer(Modifier.height(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
    }
}

@Composable
private fun PagePreview(page: ScanPage) {
    val k = Previews.key(page, 1100)
    val bmp by produceState<Bitmap?>(Previews.get(k), k) {
        if (value == null) value = withContext(Dispatchers.Default) {
            runCatching { Scan.preview(page, 1100) }.getOrNull()?.also { Previews.put(k, it) }
        }
    }
    val b = bmp
    if (b == null) CircularProgressIndicator(color = Scarlet)
    else {
        val shape = RoundedCornerShape(8.dp)
        Image(
            b.asImageBitmap(), "Page picture",
            Modifier.aspectRatio(b.width.toFloat() / b.height).clip(shape).border(1.dp, MaterialTheme.colorScheme.outline, shape),
            contentScale = ContentScale.Fit
        )
    }
}

@Composable
private fun PageStrip(s: AppState, idx: Int) {
    val list = rememberLazyListState()
    LaunchedEffect(idx) { runCatching { list.animateScrollToItem(idx) } }
    LazyRow(
        state = list, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(s.pages, key = { _, p -> p.id }) { i, p ->
            val k = Previews.key(p, 200)
            val bmp by produceState<Bitmap?>(Previews.get(k), k) {
                if (value == null) value = withContext(Dispatchers.Default) {
                    runCatching { Scan.preview(p, 200) }.getOrNull()?.also { Previews.put(k, it) }
                }
            }
            val shape = RoundedCornerShape(10.dp)
            Box(
                Modifier.size(52.dp, 68.dp).clip(shape).background(Color.White)
                    .border(if (i == idx) 2.5.dp else 1.dp, if (i == idx) Scarlet else MaterialTheme.colorScheme.outline, shape)
                    .clickable { s.current = i }.semantics { contentDescription = "Page ${i + 1}" },
                contentAlignment = Alignment.BottomCenter
            ) {
                bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                Text("${i + 1}", style = MaterialTheme.typography.labelSmall, color = Color.White,
                    modifier = Modifier.padding(3.dp).clip(RoundedCornerShape(50)).background(Ink.copy(alpha = 0.7f)).padding(horizontal = 6.dp))
            }
        }
    }
}

/** The whole photo with the paper's four corners that can be dragged. */
@Composable
private fun CropView(page: ScanPage, onChange: (Quad) -> Unit) {
    val bmp by produceState<Bitmap?>(null, page.source) {
        value = withContext(Dispatchers.IO) { runCatching { Scan.decodeMax(page.source, 1400) }.getOrNull() }
    }
    val b = bmp ?: run { CircularProgressIndicator(color = Scarlet); return }
    var quad by remember(page.id) { mutableStateOf(page.quad) }
    LaunchedEffect(page.quad) { quad = page.quad }
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val maxW = with(density) { maxWidth.toPx() }
        val maxH = with(density) { maxHeight.toPx() }
        val scale = min(maxW / b.width, maxH / b.height)
        val w = b.width * scale; val h = b.height * scale
        val wDp = with(density) { w.toDp() }; val hDp = with(density) { h.toDp() }
        val grab = with(density) { 44.dp.toPx() }
        Box(Modifier.size(wDp, hDp)) {
            Image(b.asImageBitmap(), "Photo", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            var active by remember { mutableIntStateOf(-1) }
            Canvas(
                Modifier.fillMaxSize().pointerInput(w, h, page.id) {
                    detectDragGestures(
                        onDragStart = { o ->
                            val pts = quad.pts.map { Offset(it.x * w, it.y * h) }
                            val near = pts.withIndex().minByOrNull { hypot(it.value.x - o.x, it.value.y - o.y) }
                            active = if (near != null && hypot(near.value.x - o.x, near.value.y - o.y) < grab * 1.6f) near.index else -1
                        },
                        onDragEnd = { if (active >= 0) onChange(quad); active = -1 },
                        onDragCancel = { if (active >= 0) onChange(quad); active = -1 },
                        onDrag = { ch, d ->
                            if (active >= 0) {
                                ch.consume()
                                val p = quad.pts[active]
                                val nx = (p.x + d.x / w).coerceIn(0f, 1f)
                                val ny = (p.y + d.y / h).coerceIn(0f, 1f)
                                quad = quad.with(active, PointF(nx, ny))
                            }
                        }
                    )
                }.semantics { contentDescription = "Crop corners" }
            ) {
                val pts = quad.pts.map { Offset(it.x * size.width, it.y * size.height) }
                val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
                // Darken outside the paper
                val outside = Path().apply {
                    addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                    addPath(path)
                    fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
                }
                drawPath(outside, Color.Black.copy(alpha = 0.45f))
                drawPath(path, Scarlet, style = Stroke(width = 3.dp.toPx()))
                pts.forEachIndexed { i, p ->
                    drawCircle(Color.White, radius = 13.dp.toPx(), center = p)
                    drawCircle(Scarlet, radius = if (i == active) 10.dp.toPx() else 8.dp.toPx(), center = p)
                }
            }
        }
    }
}
