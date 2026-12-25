package bd.shad.health

import android.Manifest
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Filled.Today), MEDS("Medicines", Icons.Filled.Medication), FAMILY("Family", Icons.Filled.FamilyRestroom),
    INFO("Med Info", Icons.Filled.MenuBook), MORE("More", Icons.Filled.GridView)
}

/** Pages that open on top of the tabs. */
sealed class Page {
    data class MedEdit(val id: String?, val personId: String = "") : Page()
    data class MedDetail(val id: String) : Page()
    data class PersonEdit(val id: String?) : Page()
    data class PersonDetail(val id: String) : Page()
    data class Readings(val personId: String, val type: String) : Page()
    data class VisitEdit(val personId: String, val id: String?) : Page()
    data class RecordEdit(val personId: String, val id: String?) : Page()
    data class Photos(val names: List<String>, val start: Int) : Page()
    data class DoctorEdit(val id: String?) : Page()
    data class DoctorDetail(val id: String) : Page()
    object Doctors : Page()
    data class Eye(val personId: String) : Page()
    data class InfoDetail(val index: Int) : Page()
    object Settings : Page()
    object Backup : Page()
    object AlarmCheck : Page()
    object History : Page()
}

/** A reading being typed in (shown as a dialog). */
data class ReadingDraft(val personId: String, val type: String, val id: String? = null)

class AppState(val ctx: Context) {
    val store = Store.get(ctx)
    var welcome by mutableStateOf(!store.setupDone)
    var tab by mutableStateOf(Tab.TODAY)
    val pages = mutableStateListOf<Page>()
    var reading by mutableStateOf<ReadingDraft?>(null)
    var textScale by mutableFloatStateOf(store.textScale)
    var notes by mutableStateOf(false)
    var exact by mutableStateOf(false)
    var full by mutableStateOf(false)
    var battery by mutableStateOf(false)
    var filterPerson by mutableStateOf("")
    var toast by mutableStateOf("")
    val update = UpdateState()
    val info: List<MedInfo> by lazy { MedInfo.load(ctx) }

    fun open(p: Page) { pages.add(p) }
    fun back() { if (pages.isNotEmpty()) pages.removeAt(pages.lastIndex) }
    fun refresh() {
        notes = Perms.notes(ctx); exact = Perms.exact(ctx); full = Perms.fullScreen(ctx); battery = Perms.battery(ctx)
    }
    val alarmsOk get() = notes && exact && full && battery
}

class MainActivity : ComponentActivity() {
    lateinit var state: AppState
    private var onPhotos: ((List<Uri>) -> Unit)? = null
    private var onCamera: ((Uri?) -> Unit)? = null
    private var cameraUri: Uri? = null
    private var onSaveFile: ((Uri?) -> Unit)? = null
    private var onOpenFile: ((Uri?) -> Unit)? = null

    private val notePerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { state.refresh() }
    private val pickPhotos = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { onPhotos?.invoke(it); onPhotos = null }
    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok -> onCamera?.invoke(if (ok) cameraUri else null); onCamera = null }
    private val saveFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { onSaveFile?.invoke(it); onSaveFile = null }
    private val openFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { onOpenFile?.invoke(it); onOpenFile = null }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) bd.shad.movein.MoveIn.atStart(this)
        enableEdgeToEdge()
        Fmt.init(this)
        Alarms.setupChannels(this)
        state = AppState(applicationContext)
        Alarms.reschedule(applicationContext)
        setContent { HealthTheme(state.textScale) { Root(state, this) } }
    }

    override fun onResume() {
        super.onResume()
        Fmt.init(this)
        state.refresh()
    }

    fun askNotes() {
        if (Build.VERSION.SDK_INT >= 33 && !Perms.notes(this)) {
            if (getSharedPreferences("settings", MODE_PRIVATE).getBoolean("askedNotes", false) &&
                !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) Perms.openNoteSettings(this)
            else {
                getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("askedNotes", true).apply()
                notePerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else Perms.openNoteSettings(this)
    }

    /** Picks photos from the gallery and copies them into the app. */
    fun pickPhotos(done: (List<String>) -> Unit) {
        onPhotos = { uris -> importPhotos(uris, done) }
        pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    fun takePhoto(done: (List<String>) -> Unit) {
        val dir = File(cacheDir, "camera").apply { mkdirs() }
        val f = File(dir, "shot_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(this, "$packageName.files", f)
        cameraUri = uri
        onCamera = { u -> if (u != null) importPhotos(listOf(u), done) { f.delete() } }
        runCatching { takePhoto.launch(uri) }.onFailure { state.toast = "No camera app found." }
    }

    private fun importPhotos(uris: List<Uri>, done: (List<String>) -> Unit, after: () -> Unit = {}) {
        lifecycleScope.launch {
            val names = withContext(Dispatchers.IO) { uris.mapNotNull { Photos.import(applicationContext, it) }.also { after() } }
            if (names.size < uris.size) state.toast = "Some photos could not be added."
            done(names)
        }
    }

    fun saveBackup(name: String, done: (Uri?) -> Unit) { onSaveFile = done; saveFile.launch(name) }
    fun openBackup(done: (Uri?) -> Unit) { onOpenFile = done; openFile.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }

}

@Composable
fun Root(s: AppState, act: MainActivity) {
    val data by s.store.data.collectAsStateWithLifecycle()
    if (s.welcome) { WelcomeScreen(s, act); return }

    BackHandler(enabled = s.pages.isNotEmpty() || s.tab != Tab.TODAY) {
        if (s.pages.isNotEmpty()) s.back() else s.tab = Tab.TODAY
    }
    val top = s.pages.lastOrNull()
    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        AnimatedContent(targetState = top to s.tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "page") { (page, tab) ->
            if (page != null) PageHost(s, act, data, page)
            else when (tab) {
                Tab.TODAY -> TodayScreen(s, act, data)
                Tab.MEDS -> MedsScreen(s, data)
                Tab.FAMILY -> FamilyScreen(s, data)
                Tab.INFO -> InfoScreen(s)
                Tab.MORE -> MoreScreen(s, act, data)
            }
        }
        if (top == null) TabBar(s.tab, Modifier.align(Alignment.BottomCenter)) { s.tab = it }
        s.reading?.let { ReadingDialog(s, it) }
        if (s.toast.isNotBlank()) {
            LaunchedEffect(s.toast) { kotlinx.coroutines.delay(2500); s.toast = "" }
            Box(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(16.dp).clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.inverseSurface).padding(horizontal = 18.dp, vertical = 12.dp)) {
                Text(s.toast, color = MaterialTheme.colorScheme.inverseOnSurface, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
fun PageHost(s: AppState, act: MainActivity, data: HealthData, page: Page) {
    when (page) {
        is Page.MedEdit -> MedEditScreen(s, data, page.id, page.personId)
        is Page.MedDetail -> MedDetailScreen(s, data, page.id)
        is Page.PersonEdit -> PersonEditScreen(s, data, page.id)
        is Page.PersonDetail -> PersonDetailScreen(s, data, page.id)
        is Page.Readings -> ReadingsScreen(s, data, page.personId, page.type)
        is Page.VisitEdit -> VisitEditScreen(s, act, data, page.personId, page.id)
        is Page.RecordEdit -> RecordEditScreen(s, act, data, page.personId, page.id)
        is Page.Photos -> PhotoViewer(s, page.names, page.start)
        is Page.DoctorEdit -> DoctorEditScreen(s, data, page.id)
        is Page.DoctorDetail -> DoctorDetailScreen(s, data, page.id)
        Page.Doctors -> DoctorsScreen(s, data)
        is Page.Eye -> EyeTestScreen(s, data, page.personId)
        is Page.InfoDetail -> InfoDetailScreen(s, page.index)
        Page.Settings -> SettingsScreen(s, act)
        Page.Backup -> BackupScreen(s, act, data)
        Page.AlarmCheck -> AlarmCheckScreen(s, act)
        Page.History -> DoseHistoryScreen(s, data)
    }
}

/** A scrolling page with the usual side margins. */
@Composable
fun PageColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
        content = content
    )
}

@Composable
fun TabBar(current: Tab, modifier: Modifier = Modifier, onPick: (Tab) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    val tint = Color(0x33B0144F)
    Row(
        modifier.navigationBarsPadding().padding(horizontal = 14.dp, vertical = 12.dp).fillMaxWidth()
            .shadow(if (isDark()) 0.dp else 18.dp, shape, ambientColor = tint, spotColor = tint)
            .clip(shape).background(if (isDark()) Color(0xFF26131B).copy(alpha = 0.95f) else Color(0xFFFFFCFD).copy(alpha = 0.96f))
            .border(1.dp, Glass.edge(), shape).padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Tab.entries.forEach { t ->
            val sel = t == current
            val pill = RoundedCornerShape(24.dp)
            Column(
                Modifier.weight(1f).clip(pill)
                    .background(if (sel) MaterialTheme.colorScheme.primary.copy(alpha = if (isDark()) 0.16f else 0.12f) else Color.Transparent)
                    .clickable { onPick(t) }.padding(vertical = 8.dp).semantics { contentDescription = t.label },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(t.icon, null, Modifier.size(22.dp),
                    tint = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
                Text(t.label, fontSize = 10.sp, maxLines = 1, softWrap = false,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Space at the bottom of each tab so the last card clears the floating tab bar. */
@Composable
fun TabBarSpace() = Spacer(Modifier.navigationBarsPadding().height(110.dp))

@Composable
fun BottomSpace() = Spacer(Modifier.navigationBarsPadding().height(30.dp))
