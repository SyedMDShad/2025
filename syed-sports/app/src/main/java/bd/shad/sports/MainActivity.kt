package bd.shad.sports

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Filled.Home), CRICKET("Cricket", Icons.Filled.SportsCricket), FOOTBALL("Football", Icons.Filled.SportsSoccer),
    TEAMS("My Teams", Icons.Filled.Star), SETTINGS("Settings", Icons.Filled.Settings)
}

sealed class Page {
    data class MatchPage(val match: Match) : Page()
    data class TablePage(val sport: Sport, val league: String, val name: String) : Page()
    data class TeamPage(val fav: Favourite) : Page()
    data class AddTeam(val sport: Sport) : Page()
}

class AppState(val ctx: Context) {
    var tab by mutableStateOf(Tab.HOME)
    val pages = mutableStateListOf<Page>()
    val update = UpdateState()
    var notes by mutableStateOf(true)
    var exact by mutableStateOf(true)
    var battery by mutableStateOf(true)

    fun open(p: Page) { pages.add(p) }
    fun back() { if (pages.isNotEmpty()) pages.removeAt(pages.lastIndex) }
    fun refresh() {
        notes = Notifier.canPost(ctx)
        exact = Planner.canExact(ctx)
        battery = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
    }
}

class MainActivity : ComponentActivity() {
    lateinit var state: AppState
    private val notePerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { state.refresh(); Planner.plan(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Store.init(applicationContext)
        Notifier.channels(applicationContext)
        state = AppState(applicationContext)
        runCatching { Planner.plan(applicationContext) }
        if (!Store.onboarded) {
            Store.onboarded = true
            if (!Notifier.canPost(this)) askNotes()
        }
        setContent { SportsTheme { Root(state, this) } }
    }

    override fun onResume() {
        super.onResume()
        state.refresh()
    }

    fun askNotes() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            val asked = getSharedPreferences("sports", MODE_PRIVATE).getBoolean("asked_notes", false)
            if (asked && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) openNoteSettings()
            else {
                getSharedPreferences("sports", MODE_PRIVATE).edit().putBoolean("asked_notes", true).apply()
                notePerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else openNoteSettings()
    }

    fun openNoteSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) }
    }

    fun openExactSettings() {
        if (Build.VERSION.SDK_INT >= 31) runCatching {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
        }
    }

    @android.annotation.SuppressLint("BatteryLife")
    fun askBattery() {
        runCatching {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        }.onFailure { runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }
    }
}

@Composable
fun Root(s: AppState, act: MainActivity) {
    BackHandler(enabled = s.pages.isNotEmpty() || s.tab != Tab.HOME) {
        if (s.pages.isNotEmpty()) s.back() else s.tab = Tab.HOME
    }
    LaunchedEffect(Unit) { s.update.check(this, false) }
    val top = s.pages.lastOrNull()
    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        AnimatedContent(targetState = top to s.tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "page") { (page, tab) ->
            if (page != null) when (page) {
                is Page.MatchPage -> MatchScreen(s, page.match)
                is Page.TablePage -> TableScreen(s, page.sport, page.league, page.name)
                is Page.TeamPage -> TeamScreen(s, page.fav)
                is Page.AddTeam -> AddTeamScreen(s, page.sport)
            } else when (tab) {
                Tab.HOME -> HomeScreen(s)
                Tab.CRICKET -> ScoresScreen(s, Sport.CRICKET)
                Tab.FOOTBALL -> ScoresScreen(s, Sport.FOOTBALL)
                Tab.TEAMS -> TeamsScreen(s)
                Tab.SETTINGS -> SettingsScreen(s, act)
            }
        }
        if (top == null) TabBar(s.tab, Modifier.align(Alignment.BottomCenter)) { s.tab = it }
    }
}

/** A scrolling page with the usual side margins. */
@Composable
fun PageColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
        content = content
    )
}

@Composable
fun TabBar(current: Tab, modifier: Modifier = Modifier, onPick: (Tab) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    val tint = Color(0x332F6BFF)
    Row(
        modifier.navigationBarsPadding().padding(horizontal = 14.dp, vertical = 12.dp).fillMaxWidth()
            .shadow(if (isDark()) 0.dp else 18.dp, shape, ambientColor = tint, spotColor = tint)
            .clip(shape).background(if (isDark()) Color(0xFF0E1736).copy(alpha = 0.95f) else Color(0xFFFCFDFF).copy(alpha = 0.96f))
            .border(1.dp, Glass.edge(), shape).padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Tab.entries.forEach { t ->
            val sel = t == current
            val pill = RoundedCornerShape(24.dp)
            Column(
                Modifier.weight(1f).clip(pill)
                    .background(if (sel) MaterialTheme.colorScheme.primary.copy(alpha = if (isDark()) 0.18f else 0.12f) else Color.Transparent)
                    .clickable { onPick(t) }.padding(vertical = 8.dp).semantics { contentDescription = t.label },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(t.icon, null, Modifier.size(22.dp),
                    tint = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
                Text(t.label, fontSize = 10.sp, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall,
                    color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun TabBarSpace() = Spacer(Modifier.navigationBarsPadding().height(110.dp))

@Composable
fun BottomSpace() = Spacer(Modifier.navigationBarsPadding().height(30.dp))
