package bd.shad.cloud

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Downloads and decrypts a file into the app's own cache (removed when the app starts again). */
suspend fun fetch(ctx: Context, space: Space, n: Node, dir: String, progress: (Long) -> Unit = {}): File = withContext(Dispatchers.IO) {
    if (space.key == "tg" && !Tg.ready) { Tg.start(); if (!Tg.awaitReady(30_000)) throw java.io.IOException("Telegram is not connected") }
    val out = File(ctx.cacheDir, "$dir/${n.id}/${n.name.replace('/', '_')}")
    if (out.exists() && out.length() == n.size) return@withContext out
    out.parentFile?.mkdirs()
    val part = File(out.parentFile, out.name + ".part")
    try {
        part.outputStream().buffered(256 * 1024).use { o -> Engine.download(n, { space.store(it) }, o, space.tmp, progress, { false }) }
        part.renameTo(out)
    } finally { part.delete() }
    out
}

fun uriFor(ctx: Context, f: File) = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)

/** Shares a file with another app. Returns an error to show, or null. */
suspend fun shareNode(ctx: Context, space: Space, n: Node): String? = try {
    val f = fetch(ctx, space, n, "share")
    val i = Intent(Intent.ACTION_SEND).setType(n.mime.ifBlank { Transfers.mimeOf(n.name) }).putExtra(Intent.EXTRA_STREAM, uriFor(ctx, f))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    AutoLock.hold = true
    ctx.startActivity(Intent.createChooser(i, "Share ${n.name}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    null
} catch (e: Exception) { "Could not share: ${e.message}" }

fun openWith(ctx: Context, f: File, mime: String): String? = try {
    AutoLock.hold = true
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(uriFor(ctx, f), mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Open with")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); null
} catch (e: ActivityNotFoundException) { AutoLock.hold = false; "No app on this phone can open this file." }

private val textExt = setOf("txt", "md", "json", "csv", "log", "xml", "html", "htm", "kt", "java", "py", "js", "css", "ini", "yml", "yaml", "srt")

@Composable
fun PreviewScreen(act: MainActivity, space: Space, id: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    @Suppress("UNUSED_VARIABLE") val rev = space.rev
    val n = space.snap[id]
    BackHandlerCompat(true, onBack)
    if (n == null) { LaunchedEffect(Unit) { onBack() }; return }
    var file by remember { mutableStateOf<File?>(null) }
    var got by remember { mutableLongStateOf(0L) }
    var err by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        err = ""
        try { file = fetch(ctx, space, n, "preview") { got = it } } catch (e: Exception) { err = e.message ?: "Could not open the file" }
    }
    val mime = n.mime.ifBlank { Transfers.mimeOf(n.name) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.Filled.ArrowBack, "Back", onBack)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(n.name, style = MaterialTheme.typography.titleMedium, color = cs.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Fmt.size(n.size), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            IconButton({ scope.launch { msg = shareNode(ctx, space, n) ?: "" } }) { Icon(Icons.Filled.Share, "Share") }
            IconButton({ file?.let { msg = openWith(ctx, it, mime) ?: "" } }, enabled = file != null) { Icon(Icons.Filled.OpenInNew, "Open with") }
            IconButton({ act.askNotify(); Transfers.save(space, listOf(n.id)); msg = "Saving to Download/SYED Cloud" }) { Icon(Icons.Filled.Download, "Save to phone") }
        }
        if (msg.isNotEmpty()) { LaunchedEffect(msg) { kotlinx.coroutines.delay(2500); msg = "" }; Note(msg, Modifier.padding(horizontal = 20.dp)) }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val f = file
            when {
                err.isNotEmpty() -> ErrorBox(err) { attempt++ }
                f == null -> Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Opening…", color = cs.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Bar(if (n.size > 0) got.toFloat() / n.size else 0f, Modifier.width(240.dp))
                    Spacer(Modifier.height(6.dp))
                    Note(Fmt.size(got) + " of " + Fmt.size(n.size))
                }
                n.kind == Kind.IMAGE -> ImageView(f)
                n.kind == Kind.VIDEO || n.kind == Kind.AUDIO -> MediaView(f, n.kind == Kind.AUDIO)
                n.kind == Kind.PDF -> PdfView(f)
                n.name.substringAfterLast('.', "").lowercase() in textExt || mime.startsWith("text/") -> TextView(f)
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    KindTile(n.kind, 72)
                    Spacer(Modifier.height(12.dp))
                    Text("No preview for this kind of file", color = cs.onSurfaceVariant)
                    Spacer(Modifier.height(14.dp))
                    BigButton("Open with another app", { msg = openWith(ctx, f, mime) ?: "" }, icon = Icons.Filled.OpenInNew)
                }
            }
        }
    }
}

@Composable
private fun ImageView(f: File) {
    val bmp by produceState<Bitmap?>(null, f) {
        value = withContext(Dispatchers.IO) {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, o)
            var s = 1; while (o.outWidth / s > 2600 || o.outHeight / s > 2600) s *= 2
            BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = s })
        }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var ox by remember { mutableFloatStateOf(0f) }
    var oy by remember { mutableFloatStateOf(0f) }
    val b = bmp
    if (b == null) { CircularProgressIndicator(); return }
    Image(b.asImageBitmap(), null, Modifier.fillMaxSize().pointerInput(Unit) {
        detectTransformGestures { _, pan, zoom, _ ->
            scale = (scale * zoom).coerceIn(1f, 6f)
            if (scale == 1f) { ox = 0f; oy = 0f } else { ox += pan.x; oy += pan.y }
        }
    }.graphicsLayer(scaleX = scale, scaleY = scale, translationX = ox, translationY = oy), contentScale = ContentScale.Fit)
}

@Composable
private fun MediaView(f: File, audio: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (audio) { KindTile(Kind.AUDIO, 96); Spacer(Modifier.height(16.dp)) }
        AndroidView({ c ->
            VideoView(c).apply {
                val mc = MediaController(c); mc.setAnchorView(this); setMediaController(mc)
                setVideoPath(f.absolutePath)
                setOnPreparedListener { start(); mc.show(0) }
            }
        }, if (audio) Modifier.fillMaxWidth().height(80.dp) else Modifier.fillMaxSize(), onRelease = { it.stopPlayback() })
    }
}

@Composable
private fun PdfView(f: File) {
    val lock = remember { Mutex() }
    val renderer = remember(f) { runCatching { PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)) }.getOrNull() }
    DisposableEffect(renderer) { onDispose { runCatching { renderer?.close() } } }
    if (renderer == null) { Text("This PDF can't be shown here (it may have a password).", color = cs.onSurfaceVariant); return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(renderer.pageCount) { i ->
            val page by produceState<Bitmap?>(null, i) {
                value = withContext(Dispatchers.IO) {
                    lock.withLock {
                        runCatching {
                            renderer.openPage(i).use { p ->
                                val w = 1400; val h = (w.toFloat() * p.height / p.width).toInt()
                                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
                                    b.eraseColor(AColor.WHITE); p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                }
                            }
                        }.getOrNull()
                    }
                }
            }
            val b = page
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.White).aspectRatio(b?.let { it.width.toFloat() / it.height } ?: 0.707f)) {
                if (b != null) Image(b.asImageBitmap(), "Page ${i + 1}", Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun TextView(f: File) {
    val text by produceState("", f) {
        value = withContext(Dispatchers.IO) { f.inputStream().use { val b = it.readNBytesCompat(300_000); String(b) + if (f.length() > 300_000) "\n\n… (only the start is shown)" else "" } }
    }
    Text(text, Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.bodySmall, color = cs.onBackground)
}

fun java.io.InputStream.readNBytesCompat(n: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(8192); var left = n
    while (left > 0) { val r = read(buf, 0, minOf(buf.size, left)); if (r < 0) break; out.write(buf, 0, r); left -= r }
    return out.toByteArray()
}
