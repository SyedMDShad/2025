package bd.shad.seba

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild

private data class Dest(val title: String, val icon: ImageVector)
private val dests = listOf(
    Dest("Bus", Icons.Filled.DirectionsBus),
    Dest("Metro", Icons.Filled.Train),
    Dest("Services", Icons.Filled.AccountBalance)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val state = AppState(DataStore(applicationContext))
        setContent { SebaTheme { Root(state) } }
    }
}

@Composable
private fun Root(app: AppState) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var settings by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haze = remember { HazeState() }
    val picker = remember { PickerHost() }
    val saved = androidx.compose.runtime.saveable.rememberSaveableStateHolder()

    LaunchedEffect(Unit) {
        val stale = System.currentTimeMillis() - app.store.lastCheck > 3L * 60 * 60 * 1000
        if (app.store.autoUpdate && stale) app.refreshData(scope, manual = false)
        app.checkApp(scope, manual = false)
    }
    if (settings) BackHandler { settings = false }

    val bars = WindowInsets.systemBars.asPaddingValues()
    val dir = LocalLayoutDirection.current
    val top = bars.calculateTopPadding()
    val bottom = bars.calculateBottomPadding()
    val pad = PaddingValues(top = top + 4.dp, bottom = bottom + if (settings) 24.dp else 104.dp)
    val badge = app.newRelease != null
    val open = { settings = true }

    CompositionLocalProvider(LocalPicker provides picker) {
    Box(Modifier.fillMaxSize().padding(start = bars.calculateStartPadding(dir), end = bars.calculateEndPadding(dir))) {
        Box(Modifier.fillMaxSize().haze(haze)) {
            MeshBackground()
            // Each tab keeps its own state (chosen stops, page, search) when you switch tabs or open Settings.
            if (settings) SettingsScreen(app, pad) { settings = false }
            else saved.SaveableStateProvider("tab$tab") {
                when (tab) {
                    0 -> BusScreen(app.data, pad, badge, open)
                    1 -> MetroScreen(app.data, pad, badge, open)
                    else -> GovtScreen(app.data, pad, badge, open)
                }
            }
        }
        // Frosted strip under the clock and battery icons.
        Box(Modifier.fillMaxWidth().height(top).hazeChild(haze, Glass.barStyle()))

        if (!settings) {
            val shape = RoundedCornerShape(30.dp)
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = bottom + 14.dp)
                    .shadow(18.dp, shape, ambientColor = Color(0x33003020), spotColor = Color(0x33003020))
                    .clip(shape).hazeChild(haze, Glass.barStyle())
                    .border(1.dp, Glass.edge(), shape).padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                dests.forEachIndexed { i, d -> NavItem(d, tab == i) { tab = i } }
            }
        }

        AnimatedVisibility(picker.request != null, enter = fadeIn() + slideInVertically { it / 8 }, exit = fadeOut()) {
            val req = remember { mutableStateOf(picker.request) }
            picker.request?.let { req.value = it }
            req.value?.let { PickerOverlay(it) { picker.request = null } }
        }
    }
    }
}

@Composable
private fun NavItem(d: Dest, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.width(96.dp).clip(shape)
            .then(if (selected) Modifier.background(Brush.horizontalGradient(listOf(Green700, Green500))) else Modifier)
            .clickable(onClick = onClick).padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val c = if (selected) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
        Icon(d.icon, null, tint = c, modifier = Modifier.size(22.dp))
        Text(d.title, style = MaterialTheme.typography.labelMedium, color = c)
    }
}
