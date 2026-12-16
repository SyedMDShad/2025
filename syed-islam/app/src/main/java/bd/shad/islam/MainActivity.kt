package bd.shad.islam

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Every page you can open on top of the five tabs. */
sealed interface Route {
    val key: String
    data class Reader(val surah: Int, val ayah: Int = 1) : Route { override val key get() = "reader$surah-$ayah" }
    data object QuranSearch : Route { override val key = "qsearch" }
    data class Book(val book: String) : Route { override val key get() = "book$book" }
    data class Chapter(val book: String, val section: Int, val focus: String = "") : Route { override val key get() = "ch$book-$section-$focus" }
    data object HadithSearch : Route { override val key = "hsearch" }
    data object HadithMarks : Route { override val key = "hmarks" }
    data class Duas(val cat: Int = -1) : Route { override val key get() = "duas$cat" }
    data object Names : Route { override val key = "names" }
    data class Guide(val file: String) : Route { override val key get() = "guide$file" }
    data class Timeline(val file: String) : Route { override val key get() = "time$file" }
    data object Words : Route { override val key = "words" }
    data object Zakat : Route { override val key = "zakat" }
    data object Ramadan : Route { override val key = "ramadan" }
    data object Month : Route { override val key = "month" }
    data object SettingsPage : Route { override val key = "settings" }
    data object Sources : Route { override val key = "sources" }
}

class Nav {
    val stack = mutableStateListOf<Route>()
    var tab by mutableIntStateOf(0)
    var onPop: ((Route) -> Unit)? = null
    fun go(r: Route) { stack.removeAll { it.key == r.key }; stack.add(r) }
    fun back(): Boolean {
        if (stack.isEmpty()) return false
        val r = stack.removeAt(stack.lastIndex)
        onPop?.invoke(r)
        return true
    }
}

class App(ctx: android.content.Context) {
    val settings = Settings(ctx)
    val marks = Marks(ctx)
    val nav = Nav()
    val update = UpdateState()
}

val LocalApp = staticCompositionLocalOf<App> { error("no app") }

class MainActivity : ComponentActivity() {
    private var app: App? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        val a = app ?: App(applicationContext).also { app = it }
        setContent {
            IslamTheme {
                CompositionLocalProvider(LocalApp provides a) { Root(a) }
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) QuranPlayer.stop()
        super.onDestroy()
    }
}

private data class TabItem(val label: String, val icon: ImageVector)

private val Tabs = listOf(
    TabItem("Today", Icons.Filled.WbTwilight),
    TabItem("Quran", Icons.AutoMirrored.Filled.MenuBook),
    TabItem("Hadith", Icons.Filled.AutoStories),
    TabItem("Learn", Icons.Filled.School),
    TabItem("Tools", Icons.Filled.Calculate),
)

@Composable
fun Root(app: App) {
    val ctx = LocalContext.current
    val nav = app.nav
    val holder = rememberSaveableStateHolder()
    SideEffect { nav.onPop = { r -> if (nav.stack.none { it.key == r.key }) holder.removeState(r.key) } }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { runCatching { Quran.load(ctx) }.onFailure { android.util.Log.e(TAG, "quran load", it) } }
        app.update.check(this, manual = false)
    }
    BackHandler(enabled = nav.stack.isNotEmpty()) { nav.back() }
    BackHandler(enabled = nav.stack.isEmpty() && nav.tab != 0) { nav.tab = 0 }

    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        val top = nav.stack.lastOrNull()
        AnimatedContent(targetState = top?.key ?: "tab${nav.tab}", transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "page") { key ->
            holder.SaveableStateProvider(key) {
                val r = nav.stack.lastOrNull { it.key == key }
                if (r == null) TabContent(key.removePrefix("tab").toIntOrNull() ?: 0) else RouteContent(r)
            }
        }
        if (top == null) {
            TabBar(nav.tab, Modifier.align(Alignment.BottomCenter)) { nav.tab = it }
        }
        if (QuranPlayer.playing && top !is Route.Reader) {
            MiniPlayer(Modifier.align(Alignment.BottomCenter).padding(bottom = if (top == null) 96.dp else 16.dp))
        }
    }
}

@Composable
private fun TabContent(tab: Int) {
    when (tab) {
        0 -> TodayScreen()
        1 -> QuranHome()
        2 -> HadithHome()
        3 -> LearnHome()
        else -> ToolsHome()
    }
}

@Composable
private fun RouteContent(r: Route) {
    when (r) {
        is Route.Reader -> QuranReader(r.surah, r.ayah)
        Route.QuranSearch -> QuranSearchScreen()
        is Route.Book -> HadithBookScreen(r.book)
        is Route.Chapter -> HadithChapterScreen(r.book, r.section, r.focus)
        Route.HadithSearch -> HadithSearchScreen()
        Route.HadithMarks -> HadithMarksScreen()
        is Route.Duas -> if (r.cat < 0) DuaCategories() else DuaList(r.cat)
        Route.Names -> NamesScreen()
        is Route.Guide -> GuideScreen(r.file)
        is Route.Timeline -> TimelineScreen(r.file)
        Route.Words -> WordsScreen()
        Route.Zakat -> ZakatScreen()
        Route.Ramadan -> RamadanScreen()
        Route.Month -> MonthScreen()
        Route.SettingsPage -> SettingsScreen()
        Route.Sources -> SourcesScreen()
    }
}

@Composable
private fun TabBar(selected: Int, modifier: Modifier, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Row(
        modifier.navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth().height(68.dp)
            .shadow(if (isDark()) 0.dp else 18.dp, shape, ambientColor = Color(0x338C1D40), spotColor = Color(0x338C1D40))
            .clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Tabs.forEachIndexed { i, t ->
            val on = i == selected
            Column(
                Modifier.weight(1f).fillMaxHeight().padding(vertical = 6.dp).clip(RoundedCornerShape(22.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable { onSelect(i) }.semantics { contentDescription = t.label },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Icon(t.icon, null, tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(23.dp))
                Text(t.label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Clip,
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Space so the last row of a tab is not hidden behind the floating tab bar. */
@Composable
fun TabBarSpace() = Spacer(Modifier.navigationBarsPadding().height(110.dp))

@Composable
fun PageSpace() = Spacer(Modifier.navigationBarsPadding().height(40.dp))
