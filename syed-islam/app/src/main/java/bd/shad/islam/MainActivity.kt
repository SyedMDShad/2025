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
import androidx.compose.material.icons.filled.NightsStay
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

/** Every page you can open on top of the six tabs. */
sealed interface Route {
    val key: String
    data class Reader(val surah: Int, val ayah: Int = 1) : Route { override val key get() = "reader$surah-$ayah" }
    data object QuranSearch : Route { override val key = "qsearch" }
    data class Book(val book: String) : Route { override val key get() = "book$book" }
    data class Chapter(val book: String, val section: Int, val focus: String = "") : Route { override val key get() = "ch$book-$section-$focus" }
    data object HadithSearch : Route { override val key = "hsearch" }
    data object HadithMarks : Route { override val key = "hmarks" }
    data class Duas(val cat: Int = -1) : Route { override val key get() = "duas$cat" }
    data class Lessons(val cat: Int = -1) : Route { override val key get() = "lessons$cat" }
    data object Names : Route { override val key = "names" }
    data class Guide(val file: String) : Route { override val key get() = "guide$file" }
    data class Timeline(val file: String) : Route { override val key get() = "time$file" }
    data object Words : Route { override val key = "words" }
    data object Zakat : Route { override val key = "zakat" }
    data object Ramadan : Route { override val key = "ramadan" }
    data object Month : Route { override val key = "month" }
    data object SettingsPage : Route { override val key = "settings" }
    data object Sources : Route { override val key = "sources" }
    data class Ask(val q: String = "", val cat: String = "") : Route { override val key get() = "ask$q|$cat" }
    data class Answer(val url: String) : Route { override val key get() = "ans$url" }
    data object AskSaved : Route { override val key = "asksaved" }
    data class RamadanTopic(val index: Int) : Route { override val key get() = "rtopic$index" }
    data class Tafsir(val surah: Int, val ayah: Int) : Route { override val key get() = "tafsir$surah-$ayah" }
    data class Enc(val parent: Int = 0) : Route { override val key get() = "enc$parent" }
    data class EncOne(val id: Int) : Route { override val key get() = "encone$id" }
    data object Tracker : Route { override val key = "tracker" }
    data object Tasbih : Route { override val key = "tasbih" }
    data object Qibla : Route { override val key = "qibla" }
    data object Alerts : Route { override val key = "alerts" }
    data object Silent : Route { override val key = "silent" }
    data object Calendar : Route { override val key = "calendar" }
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
    val log = PrayerLog(ctx)
    val tasbih = TasbihStore(ctx)
    val nav = Nav()
    val update = UpdateState()
    var resumes by mutableIntStateOf(0)
    /** The Ask page's search, kept while you open an answer and come back. */
    val ask = SearchState()
    val bg = kotlinx.coroutines.MainScope()
    init {
        Lang.bn = settings.lang == "bn"
        ThemeState.id = settings.theme
        ThemeState.mode = settings.themeMode
        val ac = ctx.applicationContext
        WebGrab.appCtx = ac
        QuranPlayer.filesDir = ac.filesDir
        QuranPlayer.repeat = settings.repeat
        QuranPlayer.appCtx = ac
        QuranPlayer.speakMeaning = settings.speakMeaning
        runCatching { FatwaStore.init(ac) }
        runCatching { MbIndex.init(ac) }
    }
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

    override fun onResume() {
        super.onResume()
        app?.let { it.resumes++ }
    }

    override fun onStop() {
        super.onStop()
        runCatching { PrayerWidget.refresh(applicationContext) }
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
    TabItem("Ramadan", Icons.Filled.NightsStay),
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
        Library.autoStart(ctx)
        withContext(Dispatchers.IO) { runCatching { PrayerAlerts.schedule(ctx) }; runCatching { SilentHandover.run(ctx) }; runCatching { AutoSilent.schedule(ctx) }; runCatching { PrayerWidget.refresh(ctx) } }
    }
    val s = app.settings
    val permLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok -> if (ok) app.resumes++ else s.autoLoc = s.autoLoc }
    LaunchedEffect(app.resumes) {
        if (s.autoLoc && !Loc.allowed(ctx) && !s.locAsked) {
            s.locAsked = true
            permLauncher.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)
        } else Loc.refresh(ctx, s)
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
        3 -> RamadanHome()
        4 -> LearnHome()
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
        is Route.Lessons -> if (r.cat < 0) LessonCategories() else DuaList(r.cat, "lessons")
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
        is Route.Ask -> AskScreen(r.q, r.cat)
        is Route.Answer -> FatwaAnswerScreen(r.url)
        Route.AskSaved -> AskSavedScreen()
        is Route.RamadanTopic -> RamadanTopicScreen(r.index)
        is Route.Tafsir -> TafsirScreen(r.surah, r.ayah)
        is Route.Enc -> EncHome(r.parent)
        is Route.EncOne -> EncScreen(r.id)
        Route.Tracker -> TrackerScreen()
        Route.Tasbih -> TasbihScreen()
        Route.Qibla -> QiblaScreen()
        Route.Alerts -> AlertsScreen()
        Route.Silent -> SilentScreen()
        Route.Calendar -> CalendarScreen()
    }
}

@Composable
private fun TabBar(selected: Int, modifier: Modifier, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Row(
        modifier.navigationBarsPadding().padding(horizontal = 10.dp, vertical = 10.dp).fillMaxWidth().height(66.dp)
            .shadow(if (isDark()) 0.dp else 18.dp, shape, ambientColor = Wine.copy(alpha = 0.2f), spotColor = Wine.copy(alpha = 0.2f))
            // Nearly solid, so text scrolling behind it never shows through the tab names.
            .clip(shape).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.985f)).border(1.dp, Glass.edge(), shape).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Tabs.forEachIndexed { i, t ->
            val on = i == selected
            Column(
                Modifier.weight(1f).fillMaxHeight().padding(vertical = 6.dp).clip(RoundedCornerShape(22.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable { onSelect(i) }.semantics { contentDescription = tr(t.label) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Icon(t.icon, null, tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp))
                Text(tr(t.label), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Clip,
                    fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium,
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
            }
        }
    }
}

/** Space so the last row of a tab is not hidden behind the floating tab bar. */
@Composable
fun TabBarSpace() = Spacer(Modifier.navigationBarsPadding().height(110.dp))

@Composable
fun PageSpace() = Spacer(Modifier.navigationBarsPadding().height(40.dp))
