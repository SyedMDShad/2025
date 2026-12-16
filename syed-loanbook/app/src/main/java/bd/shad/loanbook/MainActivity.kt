package bd.shad.loanbook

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
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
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
    /** A loan to open, from a reminder notification. */
    private val openLoan = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Repo.init(this)
        Reminders.channel(this)
        Reminders.schedule(this)
        openLoan.value = intent?.getStringExtra("loan")
        setContent {
            var theme by remember { mutableIntStateOf(Prefs.theme) }
            LoanTheme(theme) { App(openLoan, onTheme = { theme = it; Prefs.theme = it }) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("loan")?.let { openLoan.value = it }
    }
}

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Filled.Home), PEOPLE("People", Icons.Filled.Group),
    LOANS("Loans", Icons.AutoMirrored.Filled.ReceiptLong), SETTINGS("Settings", Icons.Filled.Settings)
}

/** A page opened on top of the tabs. Pages stack, so Back goes to the one before. */
sealed class Page {
    data class PersonPage(val id: String) : Page()
    data class LoanPage(val id: String) : Page()
    data class EditPerson(val id: String?) : Page()
    data class EditLoan(val id: String?, val personId: String? = null, val kind: Kind = Kind.LENT) : Page()
}

class Nav {
    val stack = mutableStateListOf<Page>()
    fun open(p: Page) { stack.add(p) }
    fun back() { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    /** Replaces the top page, e.g. after saving a new loan go straight to it. */
    fun replace(p: Page) { back(); open(p) }
}

@Composable
fun App(openLoan: MutableState<String?>, onTheme: (Int) -> Unit) {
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
    val wanted = openLoan.value
    LaunchedEffect(wanted) {
        if (wanted != null) {
            if (Repo.loan(wanted) != null) { nav.stack.clear(); nav.open(Page.LoanPage(wanted)) }
            openLoan.value = null
        }
    }

    BackHandler(enabled = nav.stack.isNotEmpty() || tab != 0) { if (nav.stack.isNotEmpty()) nav.back() else tab = 0 }

    val top = nav.stack.lastOrNull()
    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        AnimatedContent(targetState = top to tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { (p, t) ->
            Box(Modifier.fillMaxSize().systemBarsPadding()) {
                when (p) {
                    is Page.PersonPage -> PersonScreen(p.id, nav)
                    is Page.LoanPage -> LoanScreen(p.id, nav)
                    is Page.EditPerson -> EditPersonScreen(p.id, nav)
                    is Page.EditLoan -> EditLoanScreen(p.id, p.personId, p.kind, nav)
                    null -> when (Tab.entries[t]) {
                        Tab.HOME -> HomeScreen(nav, onSeeAll = { tab = Tab.LOANS.ordinal })
                        Tab.PEOPLE -> PeopleScreen(nav)
                        Tab.LOANS -> LoansScreen(nav)
                        Tab.SETTINGS -> SettingsScreen(update, onTheme = onTheme)
                    }
                }
            }
        }
        if (top == null) {
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom = 10.dp)) {
                TabBar(tab) { tab = it }
            }
        }
    }
}

@Composable
fun TabBar(selected: Int, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Row(
        Modifier.padding(horizontal = 18.dp).fillMaxWidth()
            .shadow(if (isDark()) 0.dp else 18.dp, shape, ambientColor = Color(0x44A0522D), spotColor = Color(0x44A0522D))
            .clip(shape).background(if (isDark()) Color(0xF01B1D22) else Color(0xF2FFFCFA)).border(1.dp, Glass.edge(), shape)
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
                Text(t.label, fontSize = 11.sp, maxLines = 1,
                    color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Space at the bottom of each tab so the last card is not hidden behind the tab bar. */
@Composable
fun TabBarSpace() = Spacer(Modifier.height(110.dp))
