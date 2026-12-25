package bd.shad.cam

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.io.File

/** "Phone cameras" (was the app SYED Cam, 22): a phone as CCTV camera, baby monitor or dashcam. Opened from the CCTV home page. */
class MainActivity : ComponentActivity() {
    /** Set by a notification: open this camera's live view. */
    val openCam = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Prefs.init(this); Data.init(this); Net.init(this)
        Handover.start(this)
        CamService.channels(this)
        openCam.value = intent?.getStringExtra("open_cam")
        ViewerService.sync(this)
        setContent {
            var theme by remember { mutableIntStateOf(Prefs.theme) }
            CamTheme(theme) { App(this, onTheme = { theme = it; Prefs.theme = it }) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("open_cam")?.let { openCam.value = it }
    }

    // the app updates itself only while it is off the screen
    override fun onResume() { super.onResume(); bd.shad.cctv.Nav.visible = true }
    override fun onPause() { bd.shad.cctv.Nav.visible = false; super.onPause() }

    fun keepAwake(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    /** Very low screen light while the camera runs (saves battery, screen stays on). */
    fun dim(on: Boolean) {
        val lp = window.attributes
        lp.screenBrightness = if (on) 0.01f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
    }
}

fun Context.has(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

enum class Tab(val label: String, val icon: ImageVector) {
    CAMERA("Camera", Icons.Filled.Videocam), WATCH("Watch", Icons.Filled.Visibility),
    CLIPS("Recordings", Icons.Filled.VideoLibrary), SETTINGS("Settings", Icons.Filled.Settings)
}

/** A page opened on top of the tabs. */
sealed class Page {
    data class LiveView(val camId: String) : Page()
    data object AddCamera : Page()
    data class RemoteClips(val camId: String) : Page()
    data class RemoteEvents(val camId: String) : Page()
    data class PlayFile(val path: String) : Page()
    data class PlayRemote(val camId: String, val name: String) : Page()
    data class ModeSettings(val mode: Mode) : Page()
}

@Composable
fun App(act: MainActivity, onTheme: (Int) -> Unit) {
    var tab by remember { mutableIntStateOf(Prefs.tab.coerceIn(0, Tab.entries.size - 1)) }
    var stack by remember { mutableStateOf(listOf<Page>()) }
    val page = stack.lastOrNull()
    fun open(p: Page) { stack = stack + p }
    fun back() { stack = stack.dropLast(1) }

    val oc by act.openCam
    LaunchedEffect(oc) {
        val id = oc ?: return@LaunchedEffect
        act.openCam.value = null
        if (Data.cams.any { it.id == id }) { tab = Tab.WATCH.ordinal; stack = listOf(Page.LiveView(id)) }
    }
    LaunchedEffect(Unit) {
        if (Prefs.mode == Mode.DASH && Prefs.dashOpenStart && !Live.running.value &&
            act.has(Manifest.permission.CAMERA)) CamService.start(act)
    }

    BackHandler(enabled = page != null || tab != 0) { if (page != null) back() else { tab = 0; Prefs.tab = 0 } }

    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        AnimatedContent(targetState = page to tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { (p, t) ->
            Box(Modifier.fillMaxSize().then(if (p is Page.LiveView || p is Page.PlayFile || p is Page.PlayRemote) Modifier else Modifier.systemBarsPadding())) {
                when (p) {
                    is Page.LiveView -> LiveViewScreen(p.camId, onBack = ::back,
                        onClips = { open(Page.RemoteClips(p.camId)) }, onEvents = { open(Page.RemoteEvents(p.camId)) })
                    Page.AddCamera -> AddCameraScreen(onBack = ::back, onAdded = { id -> stack = listOf(Page.LiveView(id)) })
                    is Page.RemoteClips -> RemoteClipsScreen(p.camId, onBack = ::back, onPlay = { open(Page.PlayRemote(p.camId, it)) })
                    is Page.RemoteEvents -> RemoteEventsScreen(p.camId, onBack = ::back)
                    is Page.PlayFile -> PlayerScreen(File(p.path), null, null, onBack = ::back)
                    is Page.PlayRemote -> PlayerScreen(null, p.camId, p.name, onBack = ::back)
                    is Page.ModeSettings -> ModeSettingsScreen(p.mode, onBack = ::back)
                    null -> when (Tab.entries[t]) {
                        Tab.CAMERA -> CameraScreen(act, onModeSettings = { open(Page.ModeSettings(it)) })
                        Tab.WATCH -> WatchScreen(onOpen = { open(Page.LiveView(it)) }, onAdd = { open(Page.AddCamera) })
                        Tab.CLIPS -> ClipsScreen(onPlay = { open(Page.PlayFile(it.path)) })
                        Tab.SETTINGS -> SettingsScreen(onTheme = onTheme, onModeSettings = { open(Page.ModeSettings(it)) })
                    }
                }
            }
        }
        if (page == null && !CamUi.dimmed.value) {
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp)) {
                TabBar(tab) { tab = it; Prefs.tab = it }
            }
        }
    }
}

/** Small screen state shared between the camera screen and the tab bar. */
object CamUi {
    val dimmed = mutableStateOf(false)
}

@Composable
fun TabBar(selected: Int, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Row(
        Modifier.padding(horizontal = 14.dp).fillMaxWidth()
            .shadow(if (isDark()) 0.dp else 18.dp, shape, ambientColor = Color(0x44505A68), spotColor = Color(0x44505A68))
            .clip(shape).background(if (isDark()) Color(0xF0161A1F) else Color(0xF2FBFCFD)).border(1.dp, Glass.edge(), shape)
            .padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Tab.entries.forEachIndexed { i, t ->
            val sel = i == selected
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                    .background(if (sel) SolidColor(MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)) else SolidColor(Color.Transparent))
                    .clickable { onSelect(i) }.padding(vertical = 7.dp).semantics { contentDescription = t.label },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(t.icon, null, tint = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                Text(t.label, fontSize = 10.5.sp, maxLines = 1,
                    color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Space at the bottom of each tab so the last card is not hidden behind the tab bar. */
@Composable
fun TabBarSpace() = Spacer(Modifier.height(110.dp))
