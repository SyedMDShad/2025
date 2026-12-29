package bd.shad.cctv

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    BackHandler(enabled = Nav.stack.size > 1) { Nav.back() }
    Box(Modifier.fillMaxSize().background(BackdropBrush)) {
        AnimatedContent(targetState = page, transitionSpec = {
            val fwd = Nav.stack.size >= navDepth.also { navDepth = Nav.stack.size }
            val spec = androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.9f, stiffness = 500f)
            (androidx.compose.animation.slideInHorizontally(spec) { w -> if (fwd) w / 5 else -w / 5 } + fadeIn(androidx.compose.animation.core.tween(180))) togetherWith
                (androidx.compose.animation.slideOutHorizontally(spec) { w -> if (fwd) -w / 8 else w / 8 } + fadeOut(androidx.compose.animation.core.tween(140)))
        }, label = "page") { p ->
            when (p) {
                Page.Home -> HomeScreen(update)
                Page.Add -> AddScreen()
                Page.Settings -> SettingsScreen(update)
                Page.Downloads -> DownloadsScreen()
                Page.Notes -> NotesScreen()
                Page.Share -> ShareScreen()
                Page.AddRemote -> AddRemoteScreen()
                is Page.Live -> LiveScreen(p.serial, p.ch)
                is Page.Playback -> PlaybackScreen(p.serial, p.ch)
                is Page.Edit -> EditScreen(p.serial)
            }
        }
    }
}

/** Shared bottom padding for pages. */
val PagePad = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp)

@Composable
fun PageColumn(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().navigationBarsPadding()) { content() }
}
