package bd.shad.floorplan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Repo.init(this)
        setContent {
            var theme by remember { mutableIntStateOf(Prefs.theme) }
            PlanTheme(theme) { App(onTheme = { theme = it; Prefs.theme = it }) }
        }
    }

    override fun onPause() {
        super.onPause()
        Repo.saveNow()
    }
}

/** "" is the plan list, "settings" is Settings, anything else is the id of the plan being drawn. */
@Composable
fun App(onTheme: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var page by rememberSaveable { androidx.compose.runtime.mutableStateOf("") }
    val update = remember { UpdateState() }
    LaunchedEffect(Unit) { update.check(scope, manual = false) }

    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        AnimatedContent(targetState = page, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "page") { p ->
            when (p) {
                "" -> Box(Modifier.fillMaxSize().systemBarsPadding()) {
                    HomeScreen(onOpen = { page = it }, onSettings = { page = "settings" })
                }
                "settings" -> Box(Modifier.fillMaxSize().systemBarsPadding()) {
                    SettingsScreen(update, onTheme, onBack = { page = "" })
                }
                else -> EditorScreen(p, onBack = { page = "" })
            }
        }
    }
}
