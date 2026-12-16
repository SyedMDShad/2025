package bd.shad.pdf

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Every place the app can show. */
sealed interface Screen {
    data object Home : Screen
    data class Viewer(val id: String) : Screen
    data object Editor : Screen
    data class Pick(val tool: Tool) : Screen
    data class Merge(val ids: List<String>) : Screen
    data class Split(val id: String) : Screen
    data class Compress(val id: String) : Screen
    data class Lock(val id: String) : Screen
    data class Organize(val id: String) : Screen
    data class Sign(val id: String) : Screen
    data class Text(val id: String) : Screen
    data object Settings : Screen
    data object Trash : Screen
    data object SignPad : Screen
}

enum class Tool(val label: String, val multi: Boolean = false) {
    MERGE("Merge", true), SPLIT("Split"), COMPRESS("Compress"), LOCK("Password"), ORGANIZE("Pages"),
    SIGN("Sign"), TEXT("Read text"), SHARE("Share", true)
}

class AppState(val ctx: Context, val scope: CoroutineScope) {
    val store = Store.get(ctx)
    val stack = mutableStateListOf<Screen>(Screen.Home)
    val screen: Screen get() = stack.last()
    var busy by mutableStateOf<String?>(null)
    var progress by mutableFloatStateOf(-1f)
    var error by mutableStateOf<String?>(null)
    var toast by mutableStateOf<String?>(null)
    val update = UpdateState()

    /** Pages waiting in the scan editor. */
    val pages = mutableStateListOf<ScanPage>()
    var editorScan by mutableStateOf(true) // true: scan (find paper + clean); false: plain photos
    var current by mutableIntStateOf(0)

    /** Passwords typed this session, so a locked file asks only once. Never saved. */
    val passwords = mutableStateMapOf<String, String>()

    val workDir: File get() = File(ctx.cacheDir, "work").apply { mkdirs() }

    fun go(s: Screen) { stack.add(s) }
    fun replace(s: Screen) { if (stack.size > 1) stack.removeAt(stack.lastIndex); stack.add(s) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex) }

    /** Runs slow work away from the screen with a "working" card, and shows a clear message if it fails. */
    fun work(label: String, block: suspend () -> Unit) {
        if (busy != null) return
        busy = label; progress = -1f
        scope.launch {
            try { withContext(Dispatchers.IO) { block() } }
            catch (e: WrongPasswordException) { error = "That password is not right." }
            catch (e: OutOfMemoryError) { error = "The phone ran out of memory for this. Try fewer pages at a time." }
            catch (e: Throwable) {
                Log.e(TAG, "work failed: $label", e)
                error = e.message?.takeIf { it.length < 160 && !it.contains("Exception") } ?: "Something went wrong. Please try again."
            }
            finally { busy = null; progress = -1f }
        }
    }

    // ------------------------------------------------------------ bringing files in

    fun importPdfs(uris: List<Uri>, open: Boolean = true) = work("Adding PDF") {
        var last: Doc? = null
        uris.forEachIndexed { i, uri ->
            progress = i.toFloat() / uris.size
            val (id, f) = store.newFile()
            ctx.contentResolver.openInputStream(uri)?.use { inp -> f.outputStream().use { inp.copyTo(it) } } ?: fail("File could not be opened")
            val head = f.inputStream().use { s -> ByteArray(5).also { s.read(it) } }
            if (String(head, Charsets.ISO_8859_1) != "%PDF-") { f.delete(); fail("This file is not a PDF") }
            last = store.add(id, displayName(uri) ?: "PDF ${Store.stamp()}")
        }
        withContext(Dispatchers.Main) {
            toast = if (uris.size == 1) "PDF added" else "${uris.size} PDFs added"
            if (open && uris.size == 1) last?.let { go(Screen.Viewer(it.id)) }
        }
    }

    fun displayName(uri: Uri): String? = try {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (e: Exception) { null } ?: uri.lastPathSegment?.substringAfterLast('/')

    /** Photos into the editor. scan = find the paper and clean it; otherwise keep photos as they are. */
    fun addImages(uris: List<Uri>, scan: Boolean, cropped: Boolean = false) = work(if (scan) "Finding the pages" else "Adding photos") {
        val dir = File(ctx.filesDir, "scan").apply { mkdirs() }
        val added = mutableListOf<ScanPage>()
        uris.forEachIndexed { i, uri ->
            progress = i.toFloat() / uris.size
            val f = Scan.importImage(ctx, uri, dir)
            added += makePage(f, scan && !cropped)
        }
        withContext(Dispatchers.Main) { openEditor(added, scan, cropped) }
    }

    fun addFiles(files: List<File>, scan: Boolean) = work("Finding the pages") {
        val dir = File(ctx.filesDir, "scan").apply { mkdirs() }
        val added = files.map { makePage(Scan.normalize(it, dir), scan) }
        withContext(Dispatchers.Main) { openEditor(added, scan, false) }
    }

    private fun makePage(f: File, find: Boolean): ScanPage {
        val quad = if (find) {
            val small = Scan.decodeMax(f, 900)
            val q = Scan.findPaper(small); small.recycle(); q
        } else null
        val filter = if (find) Filter.valueOf(store.defaultFilter) else Filter.ORIGINAL
        return ScanPage(System.nanoTime(), f, quad ?: Quad.FULL, 0, filter, quad != null)
    }

    private fun openEditor(added: List<ScanPage>, scan: Boolean, cropped: Boolean) {
        if (added.isEmpty()) return
        val wasEmpty = pages.isEmpty()
        if (wasEmpty) editorScan = scan
        pages.addAll(if (cropped) added.map { it.copy(filter = Filter.ORIGINAL) } else added)
        current = pages.size - added.size
        if (screen != Screen.Editor) go(Screen.Editor)
    }

    fun clearScan() {
        pages.forEach { it.source.delete() }
        pages.clear(); current = 0
    }

    fun saveScan(name: String) = work("Making your PDF") {
        val list = pages.toList()
        val dir = File(workDir, "out_${System.nanoTime()}").apply { mkdirs() }
        val q = if (store.quality == "High") 90 else 78
        val files = list.mapIndexed { i, p ->
            progress = i.toFloat() / (list.size + 1)
            File(dir, "p$i.jpg").also { Scan.render(p, it, q) }
        }
        val (id, out) = store.newFile()
        Pdf.fromImages(files, out, store.pageSize, q)
        dir.deleteRecursively()
        val doc = store.add(id, name)
        withContext(Dispatchers.Main) {
            clearScan()
            // Leave the editor and open the new PDF.
            stack.removeAll { it == Screen.Editor }
            go(Screen.Viewer(doc.id))
            toast = "Saved as PDF"
        }
    }

    // ------------------------------------------------------------ sending files out

    fun share(docs: List<Doc>) = work("Getting ready to share") {
        val dir = File(ctx.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
        val uris = ArrayList(docs.map { d ->
            val f = File(dir, store.cleanName(d.name).ifBlank { "Document" } + ".pdf")
            store.fileOf(d).copyTo(f, overwrite = true)
            FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        })
        val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        i.type = "application/pdf"
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        withContext(Dispatchers.Main) {
            ctx.startActivity(Intent.createChooser(i, "Share PDF").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun shareText(text: String, title: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, title)
        ctx.startActivity(Intent.createChooser(i, "Share text").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Saves a copy into the phone's Download/SYED PDF folder. */
    fun saveToPhone(d: Doc) = work("Saving to Downloads") {
        val name = store.cleanName(d.name).ifBlank { "Document" } + ".pdf"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/SYED PDF")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val res = ctx.contentResolver
        val uri = res.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: fail("Could not save to Downloads")
        res.openOutputStream(uri)?.use { o -> store.fileOf(d).inputStream().use { it.copyTo(o) } }
        values.clear(); values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        res.update(uri, values, null, null)
        withContext(Dispatchers.Main) { toast = "Saved to Download / SYED PDF" }
    }

    fun openWithOtherApp(d: Doc) = work("Opening") {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, store.cleanName(d.name).ifBlank { "Document" } + ".pdf")
        store.fileOf(d).copyTo(f, overwrite = true)
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        withContext(Dispatchers.Main) {
            try { ctx.startActivity(Intent.createChooser(i, "Open with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch (e: Exception) { error = "No other app can open PDFs on this phone." }
        }
    }
}

class MainActivity : ComponentActivity() {
    private lateinit var state: AppState
    private lateinit var pickPdfs: ActivityResultLauncher<Array<String>>
    private lateinit var pickPhotos: ActivityResultLauncher<PickVisualMediaRequest>
    private lateinit var takePhoto: ActivityResultLauncher<Uri>
    private lateinit var smartScan: ActivityResultLauncher<IntentSenderRequest>
    private var photoFile: File? = null
    private var photosForScan = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Pdf.init(this)
        state = AppState(applicationContext, lifecycleScope)

        pickPdfs = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) state.importPdfs(uris)
        }
        pickPhotos = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
            if (uris.isNotEmpty()) state.addImages(uris, photosForScan)
        }
        takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            val f = photoFile
            if (ok && f != null && f.length() > 0) state.addFiles(listOf(f), true)
        }
        smartScan = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
            if (r.resultCode == Activity.RESULT_OK) {
                val res = GmsDocumentScanningResult.fromActivityResultIntent(r.data)
                val uris = res?.pages?.map { it.imageUri }.orEmpty()
                if (uris.isNotEmpty()) state.addImages(uris, scan = true, cropped = true)
            }
        }

        handleIntent(intent)

        setContent {
            PdfTheme {
                App(state, Actions(
                    scan = { startScan() },
                    camera = { startCamera() },
                    photos = { scan -> photosForScan = scan; pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    importPdf = { pickPdfs.launch(arrayOf("application/pdf")) }
                ))
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        if (i == null) return
        if (BuildConfig.DEBUG) TestHooks.handle(this, state, i)
        val uris = mutableListOf<Uri>()
        when (i.action) {
            Intent.ACTION_VIEW -> i.data?.let { uris += it }
            Intent.ACTION_SEND -> streamOf(i)?.let { uris += it }
            Intent.ACTION_SEND_MULTIPLE -> uris += streamsOf(i)
            else -> return
        }
        if (uris.isEmpty()) return
        val type = i.type ?: contentResolver.getType(uris[0]) ?: ""
        if (type.startsWith("image/")) state.addImages(uris, scan = true) else state.importPdfs(uris)
        setIntent(Intent(Intent.ACTION_MAIN))
    }

    @Suppress("DEPRECATION")
    private fun streamOf(i: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else i.getParcelableExtra(Intent.EXTRA_STREAM)

    @Suppress("DEPRECATION")
    private fun streamsOf(i: Intent): List<Uri> =
        (if (Build.VERSION.SDK_INT >= 33) i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) else i.getParcelableArrayListExtra(Intent.EXTRA_STREAM)).orEmpty()

    private fun startScan() {
        if (!state.store.smartScanner) { startCamera(); return }
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(100)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        try {
            GmsDocumentScanning.getClient(options).getStartScanIntent(this)
                .addOnSuccessListener { sender -> smartScan.launch(IntentSenderRequest.Builder(sender).build()) }
                .addOnFailureListener { e ->
                    Log.w(TAG, "smart scanner not ready", e)
                    state.toast = "Smart scanner is not ready on this phone, using the camera instead"
                    startCamera()
                }
        } catch (e: Throwable) {
            Log.w(TAG, "smart scanner failed", e)
            startCamera()
        }
    }

    private fun startCamera() {
        val dir = File(cacheDir, "captures").apply { mkdirs() }
        val f = File(dir, "cap_${System.currentTimeMillis()}.jpg")
        photoFile = f
        val uri = FileProvider.getUriForFile(this, "$packageName.files", f)
        try { takePhoto.launch(uri) } catch (e: Exception) { state.error = "No camera app found on this phone." }
    }
}

/** True for the screen on top, false for one that is leaving. */
val LocalActive = staticCompositionLocalOf { true }

class Actions(
    val scan: () -> Unit,
    val camera: () -> Unit,
    val photos: (scan: Boolean) -> Unit,
    val importPdf: () -> Unit
)

@Composable
fun App(s: AppState, a: Actions) {
    BackHandler(enabled = s.stack.size > 1 && s.busy == null) {
        if (s.screen == Screen.Editor && s.pages.isNotEmpty()) s.toast = "Press Discard to leave without saving" else s.back()
    }
    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        AnimatedContent(targetState = s.screen, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { sc ->
            // A screen that is fading out must not act (for example go back) on its own.
            CompositionLocalProvider(LocalActive provides (sc == s.screen)) {
            Box(Modifier.fillMaxSize().systemBarsPadding()) {
                when (sc) {
                    Screen.Home -> HomeScreen(s, a)
                    is Screen.Viewer -> ViewerScreen(s, sc.id)
                    Screen.Editor -> EditorScreen(s, a)
                    is Screen.Pick -> PickScreen(s, sc.tool, a)
                    is Screen.Merge -> MergeScreen(s, sc.ids)
                    is Screen.Split -> SplitScreen(s, sc.id)
                    is Screen.Compress -> CompressScreen(s, sc.id)
                    is Screen.Lock -> LockScreen(s, sc.id)
                    is Screen.Organize -> OrganizeScreen(s, sc.id)
                    is Screen.Sign -> SignScreen(s, sc.id)
                    is Screen.Text -> TextScreen(s, sc.id)
                    Screen.Settings -> SettingsScreen(s)
                    Screen.Trash -> TrashScreen(s)
                    Screen.SignPad -> SignPadScreen(s)
                }
            }
            }
        }
        BusyOverlay(s)
        MessageLayer(s)
    }
}
