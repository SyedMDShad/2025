package bd.shad.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// ====================================================================== put a signature on a page

@Composable
fun SignScreen(s: AppState, id: String) {
    WithDoc(s, id) { d ->
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
            PageHeader("Sign", d.name) { s.back() }
            Box(Modifier.weight(1f)) { PasswordGate(s, d) { pw -> Signer(s, d, pw) } }
        }
    }
}

@Composable
private fun Signer(s: AppState, d: Doc, pw: String?) {
    val signs = remember { s.store.signatures() }
    if (signs.isEmpty()) {
        Column(Modifier.fillMaxSize()) {
            EmptyNote(Icons.Filled.Draw, "No signature yet", "Draw your signature once. Then you can put it on any PDF.")
            PrimaryButton("Draw my signature", { s.go(Screen.SignPad) }, icon = Icons.Filled.Draw)
        }
        return
    }
    val key = d.id + "_" + d.modified
    val view by produceState<Viewable?>(null, key) {
        value = withContext(Dispatchers.IO) { runCatching { openViewable(s.store.fileOf(d), pw) }.getOrNull() }
    }
    val opened = view
    DisposableEffect(opened) { onDispose { opened?.close?.invoke() } }
    val v = opened ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Scarlet) }; return
    }
    var chosen by remember { mutableStateOf(signs.first()) }
    val sig by produceState<Bitmap?>(null, chosen) {
        value = withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(chosen.absolutePath) }.getOrNull() }
    }
    var pageNo by remember(key) { mutableIntStateOf(v.count - 1) } // last page is the usual place to sign
    var px by remember { mutableFloatStateOf(0.52f) }
    var py by remember { mutableFloatStateOf(0.78f) }
    var pwid by remember { mutableFloatStateOf(0.36f) }
    var saveAsk by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            signs.forEach { f ->
                val thumb by produceState<Bitmap?>(null, f) {
                    value = withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull() }
                }
                val shape = RoundedCornerShape(14.dp)
                Box(
                    Modifier.size(96.dp, 52.dp).clip(shape).background(Color.White)
                        .border(if (f == chosen) 2.5.dp else 1.dp, if (f == chosen) Scarlet else MaterialTheme.colorScheme.outline, shape)
                        .clickable { chosen = f }.padding(6.dp).semantics { contentDescription = "Signature" },
                    contentAlignment = Alignment.Center
                ) { thumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }
            }
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(Glass.strongFill()).border(1.dp, Glass.edge(), CircleShape)
                    .clickable { s.go(Screen.SignPad) }.semantics { contentDescription = "New signature" },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.Add, null, tint = MaterialTheme.colorScheme.primary) }
        }

        // The page with the signature on it
        val (pw0, ph0) = v.sizes[pageNo]
        val ratio = if (pw0 > 0 && ph0 > 0) pw0 / ph0 else 0.707f
        val page by produceState<Bitmap?>(null, pageNo, key) {
            value = withContext(Dispatchers.IO) { runCatching { v.render(pageNo, 1200) }.getOrNull() }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val density = LocalDensity.current
            val boxW = with(density) { maxWidth.toPx() }; val boxH = with(density) { maxHeight.toPx() }
            val w = min(boxW, boxH * ratio); val h = w / ratio
            Box(Modifier.size(with(density) { w.toDp() }, with(density) { h.toDp() }).background(Color.White)
                .border(1.dp, MaterialTheme.colorScheme.outline)) {
                page?.let { Image(it.asImageBitmap(), "Page ${pageNo + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
                val sb = sig
                if (sb != null) {
                    val sw = pwid * w
                    val sh = sw * sb.height / sb.width
                    Box(
                        Modifier.offset { IntOffset((px * w).roundToInt(), (py * h).roundToInt()) }
                            .size(with(density) { sw.toDp() }, with(density) { sh.toDp() })
                            .border(1.5.dp, Scarlet.copy(alpha = 0.8f), RoundedCornerShape(4.dp))
                            .pointerInput(w, h, sb) {
                                detectDragGestures { ch, dd ->
                                    ch.consume()
                                    val curW = pwid * w; val curH = curW * sb.height / sb.width
                                    px = (px + dd.x / w).coerceIn(0f, max(0f, (w - curW) / w))
                                    py = (py + dd.y / h).coerceIn(0f, max(0f, (h - curH) / h))
                                }
                            }
                            .semantics { contentDescription = "Signature on page" }
                    ) {
                        Image(sb.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                        // Corner handle to make it bigger or smaller
                        Box(
                            Modifier.align(Alignment.BottomEnd).size(26.dp).clip(CircleShape).background(Scarlet)
                                .border(2.dp, Color.White, CircleShape)
                                .pointerInput(w, h, sb) {
                                    detectDragGestures { ch, dd ->
                                        ch.consume()
                                        val maxFrac = 1f - px
                                        pwid = (pwid + dd.x / w).coerceIn(0.08f, max(0.08f, maxFrac))
                                    }
                                }
                                .semantics { contentDescription = "Resize signature" }
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallIcon(Icons.Filled.ChevronLeft, "Previous page", pageNo > 0) { pageNo-- }
            Text("Page ${pageNo + 1} of ${v.count}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
            SmallIcon(Icons.Filled.ChevronRight, "Next page", pageNo < v.count - 1) { pageNo++ }
        }
        SmallNote("Drag the signature into place. Drag the red dot to change its size.", Modifier.padding(start = 6.dp, bottom = 10.dp))
        PrimaryButton("Save", { saveAsk = true }, enabled = sig != null, icon = Icons.Filled.Check, modifier = Modifier.padding(bottom = 14.dp))
    }
    if (saveAsk) SaveChoiceDialog({ saveAsk = false }) { copy ->
        saveAsk = false
        val sb = sig ?: return@SaveChoiceDialog
        val (pW, pH) = v.sizes[pageNo]
        val place = Place(px, py, pwid, pwid * (pW / pH) * sb.height / sb.width)
        val index = pageNo
        s.work("Adding your signature") {
            if (copy) {
                val (nid, out) = s.store.newFile()
                Pdf.stamp(s.store.fileOf(d), pw, index, sb, place, out)
                s.openNew(s.store.add(nid, "${d.name} signed"), "Signed copy saved")
            } else {
                val tmp = s.tempIn(d)
                Pdf.stamp(s.store.fileOf(d), pw, index, sb, place, tmp)
                s.replaceFile(d, tmp)
                withContext(Dispatchers.Main) { s.back(); s.toast = "Signature added" }
            }
        }
    }
}

// ====================================================================== draw a signature

@Composable
fun SignPadScreen(s: AppState) {
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    val current = remember { mutableStateListOf<Offset>() }
    var ink by remember { mutableStateOf(Color(0xFF111111)) }
    val density = LocalDensity.current
    val strokePx = with(density) { 3.5.dp.toPx() }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        PageHeader("Your signature", "Sign with your finger. It is saved on this phone only.") { s.back() }
        val shape = RoundedCornerShape(24.dp)
        Box(
            Modifier.fillMaxWidth().weight(1f).clip(shape).background(Color.White).border(1.dp, MaterialTheme.colorScheme.outline, shape)
        ) {
            Canvas(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { o -> current.clear(); current.add(o) },
                        onDragEnd = { if (current.size > 1) strokes.add(current.toList()); current.clear() },
                        onDragCancel = { if (current.size > 1) strokes.add(current.toList()); current.clear() },
                        onDrag = { ch, _ -> ch.consume(); current.add(ch.position) }
                    )
                }.semantics { contentDescription = "Signature pad" }
            ) {
                // Line to sign on
                val y = size.height * 0.72f
                drawLine(Color(0xFFDDD3D5), Offset(size.width * 0.08f, y), Offset(size.width * 0.92f, y), strokeWidth = 2f)
                (strokes + listOf(current.toList())).forEach { pts ->
                    if (pts.size > 1) drawPath(pathOf(pts), ink, style = Stroke(strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            if (strokes.isEmpty() && current.isEmpty()) {
                Text("Sign here", color = Color(0xFFB9A9AC), style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.align(Alignment.Center))
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(Color(0xFF111111) to "Black ink", Color(0xFF1A3FA8) to "Blue ink").forEach { (c, label) ->
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(c)
                        .border(if (ink == c) 3.dp else 1.dp, if (ink == c) Scarlet else MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { ink = c }.semantics { contentDescription = label }
                )
            }
            Spacer(Modifier.weight(1f))
            TextButton({ if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) }, enabled = strokes.isNotEmpty()) { Text("Undo") }
            TextButton({ strokes.clear(); current.clear() }, enabled = strokes.isNotEmpty()) { Text("Clear") }
        }
        PrimaryButton("Save signature", {
            val list = strokes.toList(); val color = ink.toArgb()
            s.work("Saving signature") {
                val f = s.store.newSignatureFile()
                saveSignature(list, color, strokePx, f)
                withContext(Dispatchers.Main) { s.back(); s.toast = "Signature saved" }
            }
        }, enabled = strokes.isNotEmpty(), icon = Icons.Filled.Check, modifier = Modifier.padding(bottom = 14.dp))
    }
}

private fun pathOf(pts: List<Offset>): Path = Path().apply {
    moveTo(pts[0].x, pts[0].y)
    for (i in 1 until pts.size) {
        val a = pts[i - 1]; val b = pts[i]
        quadraticTo(a.x, a.y, (a.x + b.x) / 2f, (a.y + b.y) / 2f)
    }
    lineTo(pts.last().x, pts.last().y)
}

/** Draws the strokes on a see-through picture cut to the ink, and saves it as PNG. */
private fun saveSignature(strokes: List<List<Offset>>, color: Int, width: Float, out: File) {
    val all = strokes.flatten()
    if (all.isEmpty()) fail("Nothing drawn")
    val pad = width * 3
    val minX = all.minOf { it.x } - pad; val minY = all.minOf { it.y } - pad
    val maxX = all.maxOf { it.x } + pad; val maxY = all.maxOf { it.y } + pad
    val bw = max(1f, maxX - minX); val bh = max(1f, maxY - minY)
    val scale = min(2f, 1400f / bw) // sharp enough for print
    val bmp = Bitmap.createBitmap((bw * scale).roundToInt().coerceAtLeast(1), (bh * scale).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; style = Paint.Style.STROKE; strokeWidth = width * scale
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    for (pts in strokes) {
        if (pts.size < 2) continue
        val p = android.graphics.Path()
        fun X(o: Offset) = (o.x - minX) * scale
        fun Y(o: Offset) = (o.y - minY) * scale
        p.moveTo(X(pts[0]), Y(pts[0]))
        for (i in 1 until pts.size) {
            val a = pts[i - 1]; val b = pts[i]
            p.quadTo(X(a), Y(a), (X(a) + X(b)) / 2f, (Y(a) + Y(b)) / 2f)
        }
        p.lineTo(X(pts.last()), Y(pts.last()))
        c.drawPath(p, paint)
    }
    val tmp = File(out.parentFile, out.name + ".part")
    tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    bmp.recycle()
    if (!tmp.renameTo(out)) { tmp.copyTo(out, true); tmp.delete() }
}
