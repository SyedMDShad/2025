package bd.shad.madrasa

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import bd.shad.madrasa.data.Data
import bd.shad.madrasa.data.Fmt
import bd.shad.madrasa.data.Meta
import bd.shad.madrasa.data.Rec
import bd.shad.madrasa.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream

class MainActivity : ComponentActivity() {
    private var photoKey = ""
    private val photo = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> val k = photoKey; photoKey = ""
        if (uri != null && k.isNotBlank()) background({ Pictures.keep(this, uri) }, "That photo could not be used") { Picked.photo[k] = it } }
    private val saver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> if (uri != null) phone.writeBackup(uri) }
    private val opener = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) restoreFrom { contentResolver.openInputStream(uri) ?: error("This file could not be opened.") } }
    private val folder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) phone.folderChosen(uri) }
    private lateinit var phone: Phone

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(); if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        phone = Phone.of(this); P = phone
        photoKey = savedInstanceState?.getString("photo").orEmpty()
        // Android closed the app while it was away: go back to the page that was open
        if (!Phone.alive) savedInstanceState?.getStringArrayList("nav")?.takeIf { it.isNotEmpty() }?.let { Nav.load(it) }
        Phone.alive = true
        phone.openRecords()
        setContent { MadrasaTheme {
            val dark = isSystemInDarkTheme(); val hero = Phone.state == "open" && Nav.top.name == "home"
            SideEffect { WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !dark && !hero }
            when (Phone.state) {
                "open" -> { BackHandler(Nav.deep || Nav.tab != Tab.HOME || Over.items.isNotEmpty() || Busy.text.isNotBlank()) { if (Busy.text.isBlank()) Nav.back() }; Root() }
                "" -> Opening(Phone.first)
                else -> Failed(Phone.state)
            }
        } }
    }
    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); outState.putString("photo", photoKey); outState.putStringArrayList("nav", Nav.save()) }
    override fun onStart() { super.onStart(); Updater.visible = true; Phone.of(this); phone.daily(); phone.checkUpdate(false) }
    override fun onStop() { super.onStop(); Updater.visible = false }
    override fun onDestroy() { super.onDestroy(); phone.gone(this) }

    fun askPhoto(key: String) { photoKey = key; launch { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }
    fun askSave(name: String) = launch { saver.launch(name) }
    fun askOpen() = launch { opener.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed", "*/*")) }
    fun askFolder() = launch { folder.launch(null) }
    private fun launch(f: () -> Unit) { runCatching(f).onFailure { P.toast("This phone has no app for that") } }
    fun <X> background(slow: () -> X, sorry: String, then: (X) -> Unit = {}) { lifecycleScope.launch { withContext(Dispatchers.IO) { runCatching(slow) }.onSuccess(then).onFailure { P.toast(sorry) } } }
}

@Composable
private fun Opening(first: Boolean) = Box(Modifier.fillMaxSize().background(C.bg).padding(40.dp), contentAlignment = Alignment.Center) { if (first) Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("Madrasa", style = T.display); Spacer(Modifier.height(8.dp)); Text("Bringing your records into the new app. This happens once.", style = T.body, color = C.soft, textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }

/** The records could not be opened. Nothing is ever deleted here; the person can try again, update, or send what went wrong. */
@Composable
private fun Failed(why: String) = Column(Modifier.fillMaxSize().background(C.bg).systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
    Spacer(Modifier.height(40.dp)); Text("Your records could not be opened", style = T.display); Spacer(Modifier.height(10.dp))
    Text("They are still on this phone and nothing was deleted. Please don't remove the app.", style = T.body, color = C.soft); Spacer(Modifier.height(10.dp)); Text(why, style = T.small, color = C.soft); Spacer(Modifier.height(20.dp))
    Btn("Try again", modifier = Modifier.fillMaxWidth()) { (P as Phone).openRecords() }; Spacer(Modifier.height(10.dp)); UpdateCard(); Spacer(Modifier.height(10.dp))
    SoftBtn("Send what went wrong", modifier = Modifier.fillMaxWidth()) { P.share("Madrasa ${P.versionName}, Android ${Build.VERSION.RELEASE}, ${Build.MODEL}: $why") }
}

/** Everything the pages need from the phone. One for the whole app; it holds the window that is open now. */
class Phone private constructor(private val app: Context) : Platform {
    private var act: MainActivity? = null
    override val versionName: String = BuildConfig.VERSION_NAME
    override val sans = FontFamily(font("figtree-400", FontWeight.Normal), font("figtree-500", FontWeight.Medium), font("figtree-600", FontWeight.SemiBold), font("figtree-700", FontWeight.Bold))
    override val serif = FontFamily(font("fraunces-600", FontWeight.SemiBold))
    private fun font(n: String, w: FontWeight) = Font("fonts/$n.ttf", app.assets, w)
    private val prefs = app.getSharedPreferences("phone", Context.MODE_PRIVATE)
    private fun go(i: Intent, sorry: String) { val a = act; if (a == null || runCatching { a.startActivity(i) }.isFailure) toast(sorry) }
    fun gone(a: MainActivity) { if (act === a) act = null }

    override fun toast(msg: String) { appScope.launch { Toast.makeText(app, msg, if (msg.length > 40) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show() } }
    override fun call(phone: String) = go(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone, null)), "This phone cannot call")
    override fun sms(phones: List<String>, text: String) = go(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + phones.joinToString(";") { Uri.encode(it) })).putExtra("sms_body", text), "No message app was found")
    override fun share(text: String) = go(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share"), "Nothing to share with")
    override fun open(url: String) = go(Intent(Intent.ACTION_VIEW, Uri.parse(url)), "That could not be opened")
    override fun print(name: String, html: String, landscape: Boolean) { val a = act ?: return; runCatching { Printer.print(a, name, html, landscape) { toast("Printing is not available on this phone") } }.onFailure { toast("Printing needs Android System WebView. Update it in the Play Store.") } }
    override fun pickPhoto(key: String) { act?.askPhoto(key) }
    override fun photo(name: String, px: Int): ImageBitmap? = Pictures.load(app, name, px)?.asImageBitmap()
    override fun poster(f: Map<String, String>, width: Int): ImageBitmap? = Posters.render(Rec(f), width.toFloat() / Posters.dims(Rec(f)).first).asImageBitmap()
    override fun seal(f: Map<String, String>, width: Int): ImageBitmap? = Seals.render(f, width).asImageBitmap()
    override fun picture(kind: String, f: Map<String, String>, what: String) {
        val a = act ?: return; val name = if (kind == "seal") "Seal" else f["title"].orEmpty().ifBlank { "Poster" }
        fun make() = if (kind == "seal") Seals.render(f, 1200) else Posters.render(Rec(f), 1f)
        when (what) {
            "print" -> a.background(::make, "The picture could not be made") { runCatching { Pictures.print(a, it, name) }.onFailure { toast("Printing is not available on this phone") } }
            "share" -> a.background({ Pictures.shareFile(app, make(), name) }, "The picture could not be made") { runCatching { Pictures.share(a, it) }.onFailure { toast("Nothing to share with") } }
            else -> a.background({ Pictures.save(app, make(), name, what, kind == "poster" && f["size"] !in setOf("Square", "Wide")) }, "It could not be saved") { toast(it) }
        }
    }

    // ---------- the records ----------
    fun openRecords() {
        if (state == "open" || opening) return
        opening = true; state = ""; first = !File(app.filesDir, "madrasa.db").exists() && File(app.filesDir, "data").list()?.isNotEmpty() == true
        appScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Data.start(app.filesDir) { AndroidSql(it) } } }
            opening = false
            r.onSuccess { state = "open"; if (Data.moved != null) Nav.go("moved"); daily() }.onFailure { android.util.Log.e("Madrasa", "open", it); state = it.message?.take(400) ?: it.javaClass.simpleName }
        }
    }
    private var saving = false
    /** The day's copies, made quietly while the app is open. */
    fun daily() {
        if (state != "open" || saving || Busy.text.isNotBlank()) return
        saving = true
        appScope.launch {
            val f = folder(); val ok = withContext(Dispatchers.IO) { runCatching { Data.daily(if (f == null) null else { name, write -> toFolder(f, name, write) }) } }
            saving = false
            if (ok.getOrNull() == false) toast("The daily copy could not be saved in $folderName. Choose the folder again in Settings, Backup.")
        }
    }
    override fun saveBackup() { act?.askSave("Madrasa ${Data.stamp()}.zip") }
    fun writeBackup(uri: Uri) {
        Busy.text = "Saving the backup..."
        appScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { (app.contentResolver.openOutputStream(uri, "wt") ?: error("no place")).use { Data.export(it) } }.onFailure { runCatching { DocumentsContract.deleteDocument(app.contentResolver, uri) } } }
            Busy.text = ""; toast(if (r.isSuccess) "Backup saved" else "The backup could not be saved there. Try another place.")
        }
    }
    override fun openBackup() { act?.askOpen() }
    override fun chooseFolder() { act?.askFolder() }
    private var name by mutableStateOf(prefs.getString("folder_name", "").orEmpty())
    override val folderName get() = name
    private fun folder(): Uri? = prefs.getString("folder", null)?.let(Uri::parse)
    fun folderChosen(tree: Uri) {
        runCatching { app.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }.onFailure { return toast("This folder cannot be used. Choose another one.") }
        val label = Uri.decode(DocumentsContract.getTreeDocumentId(tree)).substringAfter(':').substringAfterLast('/').ifBlank { "the chosen folder" }
        prefs.edit().putString("folder", tree.toString()).putString("folder_name", label).apply(); name = label
        appScope.launch { withContext(Dispatchers.IO) { runCatching { Data.write { Meta.set(this, "outside_day", "") } } }; daily() }
    }
    private fun toFolder(tree: Uri, name: String, write: (OutputStream) -> Unit) {
        val r = app.contentResolver; val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val mine = Regex("Madrasa backup \\d{4}-\\d\\d-\\d\\d\\.zip"); val have = ArrayList<Pair<String, String>>()
        r.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)), arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c -> while (c.moveToNext()) c.getString(1)?.let { n -> if (mine.matches(n)) have.add(n to c.getString(0)) } }
        fun doc(id: String) = DocumentsContract.buildDocumentUriUsingTree(tree, id)
        have.firstOrNull { it.first == name }?.let { runCatching { DocumentsContract.deleteDocument(r, doc(it.second)) } }
        val to = DocumentsContract.createDocument(r, parent, "application/zip", name) ?: error("no file")
        try { r.openOutputStream(to)!!.use(write) } catch (e: Throwable) { runCatching { DocumentsContract.deleteDocument(r, to) }; throw e }
        // only the app's own daily copies, and only the oldest
        have.filter { it.first != name }.sortedByDescending { it.first }.drop(13).forEach { runCatching { DocumentsContract.deleteDocument(r, doc(it.second)) } }
    }

    // ---------- update ----------
    override var update by mutableStateOf(UpdateInfo()); private set
    private var found: AppRelease? = null
    override fun checkUpdate(byHand: Boolean) {
        if (update.busy || update.progress >= 0f || (!byHand && (found != null || System.currentTimeMillis() - prefs.getLong("looked", 0) < 6 * 3_600_000L))) return
        update = update.copy(busy = true, msg = "")
        appScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Updater.latest(byHand) } }
            r.onSuccess { rel -> prefs.edit().putLong("looked", System.currentTimeMillis()).apply(); val new = rel != null && rel.build > BuildConfig.VERSION_CODE; found = if (new) rel else null
                update = UpdateInfo(ready = if (new) "2.0.${rel!!.build}" else "", msg = if (byHand && !new) "You have the newest version." else "")
            }.onFailure { update = update.copy(busy = false, msg = if (byHand) "Could not look just now. Check the internet and try again." else "") }
        }
    }
    override fun installUpdate() {
        val rel = found ?: return checkUpdate(true); if (update.progress >= 0f) return
        if (!Updater.allowed(app)) { update = update.copy(msg = "Allow Madrasa to install updates, then come back and press the button again."); runCatching { Updater.askLeave(app) }; return }
        update = update.copy(progress = 0f, msg = "")
        appScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching {
                if (Data.isOpen) runCatching { Data.daily(null) }
                var last = 0L; Updater.download(app, rel) { p -> val t = System.currentTimeMillis(); if (t - last > 120) { last = t; appScope.launch { if (update.progress >= 0f) update = update.copy(progress = p.coerceIn(0f, 1f)) } } }
            } }
            update = update.copy(progress = -1f, msg = if (r.isFailure) "The download did not finish. Check the internet and try again." else "")
            r.onSuccess { runCatching { Updater.install(app, it) }.onFailure { update = update.copy(msg = "The phone did not open the installer. Try again.") } }
        }
    }

    companion object {
        private var one: Phone? = null
        fun of(a: MainActivity): Phone = (one ?: Phone(a.applicationContext).also { one = it }).also { it.act = a }
        /** False only when Android has just started this app again. */
        var alive = false
        private var opening = false
        /** Empty while opening, "open", or what went wrong. */
        var state by mutableStateOf("")
        var first by mutableStateOf(false)
    }
}
