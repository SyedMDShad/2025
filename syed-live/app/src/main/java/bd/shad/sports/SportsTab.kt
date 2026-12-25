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
    HOME("My matches", Icons.Filled.Home), CRICKET("Cricket", Icons.Filled.SportsCricket), FOOTBALL("Football", Icons.Filled.SportsSoccer),
    TEAMS("My teams", Icons.Filled.Star)
}

sealed class Page {
    data class MatchPage(val match: Match) : Page()
    data class TablePage(val sport: Sport, val league: String, val name: String) : Page()
    data class TeamPage(val fav: Favourite) : Page()
    data class AddTeam(val sport: Sport) : Page()
}

class AppState(val ctx: Context) {
    var tab by mutableStateOf(Tab.HOME)
    /** true = the free channels part of the tab is open */
    var free by mutableStateOf(true)
    val pages = mutableStateListOf<Page>()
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

/**
 * The Sports tab of Live Sports & TV: free sports channels, then scores (joined from SYED Sports, app 15).
 * [free] shows the channels part, which lives in bd/shad/live/FreeSports.kt.
 */
@Composable
fun SportsTab(s: AppState, act: bd.shad.live.MainActivity, free: @Composable () -> Unit) {
    BackHandler(enabled = s.pages.isNotEmpty()) { s.back() }
    val top = s.pages.lastOrNull()
    SportsTheme {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (top == null) {
                Spacer(Modifier.height(10.dp))
                bd.shad.live.ChipRow(listOf("FREE" to "Free channels") + Tab.entries.map { it.name to it.label },
                    if (s.free) "FREE" else s.tab.name, Modifier.padding(horizontal = 18.dp)) { k ->
                    s.free = k == "FREE"
                    if (!s.free) s.tab = Tab.valueOf(k)
                }
                HandoverNote(act)
            }
            AnimatedContent(targetState = Triple(top, s.tab, s.free), modifier = Modifier.weight(1f),
                transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "page") { (page, tab, isFree) ->
                if (page != null) when (page) {
                    is Page.MatchPage -> MatchScreen(s, page.match)
                    is Page.TablePage -> TableScreen(s, page.sport, page.league, page.name)
                    is Page.TeamPage -> TeamScreen(s, page.fav)
                    is Page.AddTeam -> AddTeamScreen(s, page.sport)
                } else if (isFree) free() else when (tab) {
                    Tab.HOME -> HomeScreen(s)
                    Tab.CRICKET -> ScoresScreen(s, Sport.CRICKET)
                    Tab.FOOTBALL -> ScoresScreen(s, Sport.FOOTBALL)
                    Tab.TEAMS -> TeamsScreen(s)
                }
            }
        }
    }
}

/** Only while the old SYED Sports app is still on the phone: says whether its teams came over. */
@Composable
private fun HandoverNote(act: bd.shad.live.MainActivity) {
    val st = Handover.state.value
    if (st == Handover.NONE) return
    GlassCard(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), padding = 14.dp) {
        SmallNote(if (st == Handover.DONE) "Your teams and alerts from SYED Sports are here. You can uninstall the old app."
            else OldApp.state.ifEmpty { "To bring your teams here, SYED Sports needs its last version once." })
        if (st == Handover.DONE) { Spacer(Modifier.height(8.dp)); GhostButton("Uninstall SYED Sports", { Handover.uninstall(act) }) }
        else { Spacer(Modifier.height(8.dp)); GhostButton("Update SYED Sports", { OldApp.get(act, "bd.shad.sports", "sports-build-") { Handover.run(it) } }) }
    }
}

/** A scrolling page with the usual side margins. */
@Composable
fun PageColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), content = content)
}

@Composable
fun TabBarSpace() = Spacer(Modifier.height(20.dp))

@Composable
fun BottomSpace() = Spacer(Modifier.height(30.dp))
