package bd.shad.build

import android.os.Bundle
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
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) bd.shad.movein.MoveIn.atStart(this)
        enableEdgeToEdge()
        Repo.init(this)
        setContent {
            var theme by remember { mutableIntStateOf(Prefs.theme) }
            BuildTheme(theme) { App(onTheme = { theme = it; Prefs.theme = it }) }
        }
    }
}

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Filled.Home), CALC("Calculate", Icons.Filled.Calculate), LOG("Log", Icons.Filled.EditNote),
    LABOUR("Labour", Icons.Filled.Engineering), DESIGN("Design", Icons.Filled.Architecture)
}

/** A page opened on top of the tabs. */
sealed class Page {
    data object Settings : Page()
    data class ProjectEdit(val id: String?) : Page()
    data class LogEdit(val id: String?) : Page()
    data class WorkerEdit(val id: String?) : Page()
    data class WorkerView(val id: String) : Page()
    data class PlanEdit(val id: String) : Page()
}

/** Which calculator is open on the Calculate tab: 0 paint, 1 tiles, 2 material, 3 rod. */
object Nav {
    var calc by mutableIntStateOf(0)
    var material by mutableIntStateOf(0)
}

@Composable
fun App(onTheme: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var page by remember { mutableStateOf<Page?>(null) }
    val update = remember { UpdateState() }
    LaunchedEffect(Unit) { update.check(scope, manual = false) }

    BackHandler(enabled = page != null || tab != 0) { if (page != null) page = null else tab = 0 }

    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        AnimatedContent(targetState = page to tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { (p, t) ->
            Box(Modifier.fillMaxSize().systemBarsPadding()) {
                when (p) {
                    Page.Settings -> SettingsScreen(update, onTheme, onBack = { page = null })
                    is Page.ProjectEdit -> ProjectEditScreen(p.id, onDone = { page = null })
                    is Page.LogEdit -> LogEditScreen(p.id, onDone = { page = null })
                    is Page.WorkerEdit -> WorkerEditScreen(p.id, onDone = { id -> page = if (id != null && p.id != null) Page.WorkerView(id) else null })
                    is Page.WorkerView -> WorkerScreen(p.id, onBack = { page = null }, onEdit = { page = Page.WorkerEdit(p.id) })
                    is Page.PlanEdit -> PlanEditorScreen(p.id, onBack = { page = null })
                    null -> when (Tab.entries[t]) {
                        Tab.HOME -> HomeScreen(
                            onSettings = { page = Page.Settings },
                            onEditProject = { page = Page.ProjectEdit(it) },
                            onCalc = { c, m -> Nav.calc = c; Nav.material = m; tab = Tab.CALC.ordinal },
                            onTab = { tab = it.ordinal },
                            onAddLog = { page = Page.LogEdit(null) },
                            onOpenLog = { page = Page.LogEdit(it) }
                        )
                        Tab.CALC -> CalcScreen()
                        Tab.LOG -> LogScreen(onAdd = { page = Page.LogEdit(null) }, onOpen = { page = Page.LogEdit(it) })
                        Tab.LABOUR -> LabourScreen(onAddWorker = { page = Page.WorkerEdit(null) }, onOpenWorker = { page = Page.WorkerView(it) })
                        Tab.DESIGN -> DesignScreen(onOpen = { page = Page.PlanEdit(it) })
                    }
                }
            }
        }
        if (page == null) {
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp)) {
                TabBar(tab) { tab = it }
            }
        }
    }
}

@Composable
fun TabBar(selected: Int, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Row(
        Modifier.padding(horizontal = 14.dp).fillMaxWidth()
            .shadow(if (isDark()) 0.dp else 18.dp, shape, ambientColor = Color(0x443F5A75), spotColor = Color(0x443F5A75))
            .clip(shape).background(if (isDark()) Color(0xF0141D26) else Color(0xF2FAFBFC)).border(1.dp, Glass.edge(), shape)
            .padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Tab.entries.forEachIndexed { i, t ->
            val sel = i == selected
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                    .background(if (sel) SolidColor(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)) else SolidColor(Color.Transparent))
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
