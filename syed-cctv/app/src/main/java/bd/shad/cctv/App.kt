package bd.shad.cctv

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.look.TabBar
import bd.shad.look.TabItem
import bd.shad.look.Tone
import bd.shad.look.behindGlass
import bd.shad.look.glassHere
import bd.shad.look.rememberBackdrop

private var navDepth = 1

@Composable
fun App(update: UpdateState) {
    val scope = rememberCoroutineScope()
    val ctx0 = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { update.check(scope, false) }
    var crash by remember { mutableStateOf(CctvApp.lastCrash(ctx0)) }
    crash?.let { c ->
        AlertDialog(onDismissRequest = { CctvApp.clearCrash(ctx0); crash = null }, containerColor = NightHi,
            title = { Text("CCTV closed last time", color = Ink) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    InfoLine("Send this to the developer so it can be fixed.")
                    Gap(8)
                    Text(c, color = InkSoft, fontSize = 10.sp, lineHeight = 13.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                }
            },
            confirmButton = { TextButton(onClick = {
                runCatching { ctx0.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, c), "Send the error").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                CctvApp.clearCrash(ctx0); crash = null
            }) { Text("Send", color = Lime) } },
            dismissButton = { TextButton(onClick = { CctvApp.clearCrash(ctx0); crash = null }) { Text("Close", color = InkSoft) } })
    }
    if (Nav.askKeepAlive.value) KeepAliveFlow { Nav.askKeepAlive.value = false }
    val page = Nav.stack.last()
    val tab = if (Nav.stack.size == 1) Nav.tabs.indexOf(page) else -1
    BackHandler(enabled = Nav.stack.size > 1 || page != Page.Home) { Nav.back() }
    val back = rememberBackdrop(); val keep = rememberSaveableStateHolder()
    Box(Modifier.fillMaxSize().background(Tone.bg)) {
        AnimatedContent(targetState = page, modifier = if (tab >= 0) Modifier.fillMaxSize().behindGlass(back) else Modifier.fillMaxSize(), transitionSpec = {
            val from = Nav.tabs.indexOf(initialState); val to = Nav.tabs.indexOf(targetState)
            val depth = Nav.stack.size
            val fwd = if (from >= 0 && to >= 0 && depth == navDepth) to > from else depth >= navDepth
            navDepth = depth
            val spec = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.9f, stiffness = 500f)
            (slideInHorizontally(spec) { w -> if (fwd) w / 6 else -w / 6 } + fadeIn(tween(180))) togetherWith
                (slideOutHorizontally(spec) { w -> if (fwd) -w / 8 else w / 8 } + fadeOut(tween(130)))
        }, label = "page") { p ->
            // The four main pages come back as they were left (how far they were scrolled, for example).
            if (p in Nav.tabs) keep.SaveableStateProvider("tab${Nav.tabs.indexOf(p)}") { PageOf(p, update) } else PageOf(p, update)
        }
        if (tab >= 0) {
            if (!glassHere()) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(120.dp)
                .background(Brush.verticalGradient(listOf(Tone.bg.copy(alpha = 0f), Tone.bg.copy(alpha = 0.92f), Tone.bg))))
            val running = Downloads.jobs.count { it.state == "wait" || it.state == "run" || it.state == "convert" }
            TabBar(listOf(TabItem("Cameras", Icons.Outlined.Videocam), TabItem("Times", Icons.AutoMirrored.Outlined.FormatListBulleted),
                TabItem("Downloads", Icons.Outlined.FileDownload, running), TabItem("Settings", Icons.Outlined.Settings, if (update.newRelease != null) 1 else 0)),
                tab, back, Modifier.align(Alignment.BottomCenter)) { Nav.go(Nav.tabs[it]) }
        }
    }
}

@Composable
private fun PageOf(p: Page, update: UpdateState) = when (p) {
    Page.Home -> HomeScreen()
    Page.Add -> AddScreen()
    Page.Settings -> SettingsScreen(update)
    Page.Downloads -> DownloadsScreen()
    Page.Notes -> TimesScreen()
    Page.Share -> ShareScreen()
    Page.AddRemote -> AddRemoteScreen()
    is Page.Live -> LiveScreen(p.serial, p.ch)
    is Page.Playback -> PlaybackScreen(p.serial, p.ch)
    is Page.Edit -> EditScreen(p.serial)
    is Page.TimeEdit -> TimeEditScreen(p.old, p.seed)
}

@Composable
fun PageColumn(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().navigationBarsPadding()) { content() }
}
