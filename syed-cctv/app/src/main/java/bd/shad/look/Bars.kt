package bd.shad.look

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

/** The phone's own signs (clock, battery) in a colour that can be read on the app's background. */
fun ComponentActivity.softBars(dark: Boolean = Style.dark) {
    val t = android.graphics.Color.TRANSPARENT
    val s = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)
    enableEdgeToEdge(s, s)
}

/** For pages that are a video from edge to edge. */
@Composable
fun VideoBars() {
    val act = LocalContext.current as? ComponentActivity
    DisposableEffect(Unit) { act?.softBars(true); onDispose { act?.softBars() } }
}
