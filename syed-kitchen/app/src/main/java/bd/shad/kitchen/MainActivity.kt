package bd.shad.kitchen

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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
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
    /** Set when a timer notification opens the app, so it shows the Timers tab. */
    private val openTab = mutableIntStateOf(-1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Repo.init(this)
        L.load()
        Timers.channel(this)
        Timers.resync(this)
        if (savedInstanceState == null) openTab.intValue = intent?.getIntExtra("tab", -1) ?: -1
        setContent {
            var theme by remember { mutableIntStateOf(Prefs.theme) }
            KitchenTheme(theme) { App(openTab, onTheme = { theme = it; Prefs.theme = it }) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val t = intent.getIntExtra("tab", -1)
        if (t >= 0) openTab.intValue = t
    }
}

enum class KTab(val label: String, val icon: ImageVector) {
    RECIPES("Recipes", Icons.AutoMirrored.Filled.MenuBook), SHOPPING("Shopping", Icons.Filled.ShoppingCart), TIMERS("Timers", Icons.Filled.Timer),
    HALAL("Halal", Icons.Filled.VerifiedUser), SETTINGS("Settings", Icons.Filled.Settings);

    val text: String get() = when (this) {
        RECIPES -> L.t("Recipes", "রেসিপি"); SHOPPING -> L.t("Shopping", "বাজার"); TIMERS -> L.t("Timers", "টাইমার")
        HALAL -> L.t("Halal", "হালাল"); SETTINGS -> L.t("Settings", "সেটিংস")
    }
}

/** A page opened on top of the tabs. */
sealed class Page {
    data class Detail(val id: String) : Page()
    data class Edit(val id: String?) : Page()
    data object ENumbers : Page()
}

@Composable
fun App(openTab: MutableIntState, onTheme: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val pages = remember { mutableStateListOf<Page>() }
    val update = remember { UpdateState() }
    val notifyAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(openTab.intValue) {
        val t = openTab.intValue
        if (t in KTab.entries.indices) { tab = t; pages.clear(); openTab.intValue = -1 }
    }
    LaunchedEffect(Unit) {
        if (!Prefs.askedNotify && Build.VERSION.SDK_INT >= 33) {
            Prefs.askedNotify = true
            notifyAsk.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        update.check(scope, manual = false)
    }

    BackHandler(enabled = pages.isNotEmpty() || tab != 0) { if (pages.isNotEmpty()) pages.removeAt(pages.lastIndex) else tab = 0 }

    val top = pages.lastOrNull()
    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        AnimatedContent(targetState = top to tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { (p, t) ->
            Box(Modifier.fillMaxSize().systemBarsPadding()) {
                when (p) {
                    is Page.Detail -> RecipeDetailScreen(p.id, onBack = { pages.removeLastOrNull() }, onEdit = { pages.add(Page.Edit(it)) })
                    is Page.Edit -> RecipeEditScreen(p.id) { saved, deleted ->
                        pages.removeLastOrNull()
                        when {
                            deleted -> if (pages.lastOrNull() is Page.Detail) pages.removeLastOrNull()
                            saved != null -> {
                                // Show the saved recipe (an edited built-in recipe gets a new id).
                                if (pages.lastOrNull() is Page.Detail) pages[pages.lastIndex] = Page.Detail(saved) else pages.add(Page.Detail(saved))
                            }
                        }
                    }
                    Page.ENumbers -> ENumbersScreen(onBack = { pages.removeLastOrNull() })
                    null -> when (KTab.entries[t]) {
                        KTab.RECIPES -> RecipesScreen(onOpen = { pages.add(Page.Detail(it)) }, onNew = { pages.add(Page.Edit(null)) })
                        KTab.SHOPPING -> ShoppingScreen()
                        KTab.TIMERS -> TimerScreen()
                        KTab.HALAL -> HalalScreen(onENumbers = { pages.add(Page.ENumbers) })
                        KTab.SETTINGS -> SettingsScreen(update, onTheme = onTheme, onENumbers = { pages.add(Page.ENumbers) })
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
    val running = Repo.timers.size
    Row(
        Modifier.padding(horizontal = 14.dp).fillMaxWidth()
            .shadow(if (isDark()) 0.dp else 18.dp, shape, ambientColor = Color(0x44B24A2B), spotColor = Color(0x44B24A2B))
            .clip(shape).background(if (isDark()) Color(0xF01E140F) else Color(0xF2FFFAF4)).border(1.dp, Glass.edge(), shape)
            .padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        KTab.entries.forEachIndexed { i, t ->
            val sel = i == selected
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                    .background(if (sel) SolidColor(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)) else SolidColor(Color.Transparent))
                    .clickable { onSelect(i) }.padding(vertical = 7.dp).semantics { contentDescription = t.text },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box {
                    Icon(t.icon, null, tint = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                    if (t == KTab.TIMERS && running > 0) {
                        Box(Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-3).dp).size(15.dp).clip(RoundedCornerShape(50)).background(AccentBrush),
                            contentAlignment = Alignment.Center) {
                            Text("$running", fontSize = 9.sp, color = OnAccent)
                        }
                    }
                }
                Text(t.text, fontSize = 10.5.sp, maxLines = 1,
                    color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Space at the bottom of each tab so the last card is not hidden behind the tab bar. */
@Composable
fun TabBarSpace() = Spacer(Modifier.height(110.dp))
