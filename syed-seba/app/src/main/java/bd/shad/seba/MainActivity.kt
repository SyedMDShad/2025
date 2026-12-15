package bd.shad.seba

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B6E4F), onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEDE0), onPrimaryContainer = Color(0xFF00210F),
    secondaryContainer = Color(0xFFD7E8DE), tertiary = Color(0xFF9A4A00),
    background = Color(0xFFF7FAF8), surface = Color(0xFFF7FAF8)
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FD8B2), onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF00513D), onPrimaryContainer = Color(0xFFCDEDE0),
    secondaryContainer = Color(0xFF2E4A3E), tertiary = Color(0xFFFFB77C),
    background = Color(0xFF101413), surface = Color(0xFF101413)
)

private data class Dest(val title: String, val icon: ImageVector)
private val dests = listOf(
    Dest("Bus", Icons.Filled.DirectionsBus),
    Dest("Metro", Icons.Filled.Train),
    Dest("Trips", Icons.Filled.Map),
    Dest("SIM", Icons.Filled.SimCard),
    Dest("Govt", Icons.Filled.AccountBalance)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val state = AppState(DataStore(applicationContext))
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors) {
                Root(state)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Root(app: AppState) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var settings by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val stale = System.currentTimeMillis() - app.store.lastCheck > 3L * 60 * 60 * 1000
        if (app.store.autoUpdate && stale) app.refreshData(scope, manual = false)
        app.checkApp(scope, manual = false)
    }
    if (settings) BackHandler { settings = false }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (settings) "Settings" else "SYED Seba") },
                navigationIcon = {
                    if (settings) IconButton(onClick = { settings = false }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    if (!settings) IconButton(onClick = { settings = true }) {
                        BadgedBox(badge = { if (app.newRelease != null) Badge() }) { Icon(Icons.Filled.Settings, "Settings") }
                    }
                }
            )
        },
        bottomBar = {
            if (!settings) NavigationBar {
                dests.forEachIndexed { i, d ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(d.icon, null) }, label = { Text(d.title) })
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            if (settings) SettingsScreen(app)
            else {
                Column {
                    if (app.newRelease != null && tab == 0) {
                        Surface(color = MaterialTheme.colorScheme.primaryContainer, onClick = { settings = true }) {
                            Text("A new version of SYED Seba is ready. Tap to update.", Modifier.fillMaxWidth().padding(12.dp),
                                color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                    when (tab) {
                        0 -> BusScreen(app.data)
                        1 -> MetroScreen(app.data)
                        2 -> TripsScreen(app.data)
                        3 -> SimScreen(app.data)
                        else -> GovtScreen(app.data)
                    }
                }
            }
        }
    }
}
