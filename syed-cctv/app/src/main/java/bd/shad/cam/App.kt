package bd.shad.cam

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import bd.shad.look.TabBar
import bd.shad.look.TabItem
import bd.shad.look.Tone
import bd.shad.look.behindGlass
import bd.shad.look.glassHere
import bd.shad.look.rememberBackdrop
import java.io.File

enum class Tab(val label: String, val icon: ImageVector) {
    CAMERA("Camera", Icons.Outlined.Videocam), WATCH("Watch", Icons.Outlined.Monitor),
    CLIPS("Recordings", Icons.Outlined.VideoLibrary), SETTINGS("Settings", Icons.Outlined.Settings)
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
fun App(act: MainActivity) {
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

    val bar = page == null && !CamUi.dimmed.value; val glass = rememberBackdrop()
    Box(Modifier.fillMaxSize().background(Tone.bg)) {
        AnimatedContent(targetState = page to tab, modifier = if (bar) Modifier.fillMaxSize().behindGlass(glass) else Modifier.fillMaxSize(), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { (p, t) ->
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
                        Tab.SETTINGS -> SettingsScreen(onModeSettings = { open(Page.ModeSettings(it)) })
                    }
                }
            }
        }
        if (bar) {
            if (!glassHere()) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(120.dp).background(Brush.verticalGradient(listOf(Tone.bg.copy(alpha = 0f), Tone.bg.copy(alpha = 0.92f), Tone.bg))))
            TabBar(Tab.entries.map { TabItem(it.label, it.icon) }, tab, glass, Modifier.align(Alignment.BottomCenter)) { tab = it; Prefs.tab = it }
        }
    }
}

/** Small screen state shared between the camera screen and the tab bar. */
object CamUi {
    val dimmed = mutableStateOf(false)
}

/** Space at the bottom of each tab so the last card is not hidden behind the tab bar. */
@Composable
fun TabBarSpace() = Spacer(Modifier.height(130.dp))
