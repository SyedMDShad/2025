package bd.shad.moving

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Payments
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    /** A task to open, from a reminder notification. */
    private val openTask = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Repo.init(this)
        Reminders.channels(this)
        Reminders.schedule(this)
        openTask.value = intent?.getStringExtra("task")
        setContent {
            var theme by remember { mutableIntStateOf(Prefs.theme) }
            MovingTheme(theme) { App(openTask, onTheme = { theme = it; Prefs.theme = it }) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("task")?.let { openTask.value = it }
    }
}

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Filled.Home), TASKS("Checklist", Icons.Filled.Checklist),
    BOXES("Boxes", Icons.Filled.Inventory2), MONEY("Costs", Icons.Filled.Payments), MORE("More", Icons.Filled.MoreHoriz)
}

/** A page opened on top of the tabs. Pages stack, so Back goes to the one before. */
sealed class Page {
    data class EditMove(val id: String?) : Page()
    data object Moves : Page()
    data class EditTask(val id: String?, val phase: Phase = Phase.WEEK1) : Page()
    data class BoxPage(val id: String) : Page()
    data class EditBox(val id: String?) : Page()
    data class EditExpense(val id: String?) : Page()
    data object Contacts : Page()
    data class EditContact(val id: String?, val role: String = "Other") : Page()
    data object Search : Page()
    data object Homes : Page()
    data class Photo(val name: String) : Page()
}

class Nav {
    val stack = mutableStateListOf<Page>()
    fun open(p: Page) { stack.add(p) }
    fun back() { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    fun replace(p: Page) { back(); open(p) }
}

@Composable
fun App(openTask: MutableState<String?>, onTheme: (Int) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val nav = remember { Nav() }
    val update = remember { UpdateState() }

    val notifyAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (!Prefs.askedNotify && Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(ctx)) {
            Prefs.askedNotify = true
            notifyAsk.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        update.check(scope, manual = false)
    }
    val wanted = openTask.value
    LaunchedEffect(wanted) {
        if (wanted != null) {
            Repo.task(wanted)?.let { t ->
                Prefs.currentMove = t.moveId
                nav.stack.clear(); tab = Tab.TASKS.ordinal; nav.open(Page.EditTask(t.id))
            }
            openTask.value = null
        }
    }

    BackHandler(enabled = nav.stack.isNotEmpty() || tab != 0) { if (nav.stack.isNotEmpty()) nav.back() else tab = 0 }

    val top = nav.stack.lastOrNull()
    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        AnimatedContent(targetState = top to tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { (p, t) ->
            Box(Modifier.fillMaxSize().systemBarsPadding()) {
                when (p) {
                    is Page.EditMove -> EditMoveScreen(p.id, nav)
                    Page.Moves -> MovesScreen(nav)
                    is Page.EditTask -> EditTaskScreen(p.id, p.phase, nav)
                    is Page.BoxPage -> BoxScreen(p.id, nav)
                    is Page.EditBox -> EditBoxScreen(p.id, nav)
                    is Page.EditExpense -> EditExpenseScreen(p.id, nav)
                    Page.Contacts -> ContactsScreen(nav)
                    is Page.EditContact -> EditContactScreen(p.id, p.role, nav)
                    Page.Search -> SearchScreen(nav)
                    Page.Homes -> HomesScreen(nav)
                    is Page.Photo -> PhotoScreen(p.name, nav)
                    null -> when (Tab.entries[t]) {
                        Tab.HOME -> HomeScreen(nav, onTab = { tab = it.ordinal })
                        Tab.TASKS -> TasksScreen(nav)
                        Tab.BOXES -> BoxesScreen(nav)
                        Tab.MONEY -> MoneyScreen(nav)
                        Tab.MORE -> MoreScreen(nav, update, onTheme)
                    }
                }
            }
        }
        if (top == null) {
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
            .shadow(if (isDark()) 0.dp else 18.dp, shape, ambientColor = Color(0x443A3F8C), spotColor = Color(0x443A3F8C))
            .clip(shape).background(if (isDark()) Color(0xF01A1D3C) else Color(0xF2FFFEF8)).border(1.dp, Glass.edge(), shape)
            .padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Tab.entries.forEachIndexed { i, t ->
            val sel = i == selected
            val on = if (isDark()) Lemon else Indigo
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                    .background(if (sel) SolidColor(on.copy(alpha = 0.15f)) else SolidColor(Color.Transparent))
                    .clickable { onSelect(i) }.padding(vertical = 7.dp).semantics { contentDescription = t.label },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(t.icon, null, tint = if (sel) on else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                Text(t.label, fontSize = 11.sp, maxLines = 1, color = if (sel) on else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Space at the bottom of each tab so the last card is not hidden behind the tab bar. */
@Composable
fun TabBarSpace() = Spacer(Modifier.height(110.dp))
