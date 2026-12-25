package bd.shad.sports

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/* ============================== Home ============================== */

@Composable
fun HomeScreen(s: AppState) {
    val favKey = Store.favourites.joinToString { it.key } + Store.womenAndYouth.value
    val st = rememberLoad(favKey, every = { list: List<TeamFeed> -> if (list.any { it.live.isNotEmpty() }) 45_000L else 5 * 60_000L }) { fresh -> Feed.load(fresh) }
    PageColumn {
        LargeTitle("SYED Sports", LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.US))) {
            GlassCircleButton(Icons.Filled.Refresh, "Refresh", { st.refresh() })
        }
        SmallNote("This app is now part of Live Sports & TV. Get that one from the Store, open it once, and your teams move there by themselves.")
        if (Store.favourites.isEmpty()) {
            EmptyCard(Icons.Filled.Star, "Pick your teams", "Add the cricket and football teams you follow. Their matches show here first, and you get alerts for them.",
                "Add a team") { s.tab = Tab.TEAMS }
            TabBarSpace(); return@PageColumn
        }
        val data = st.data
        when {
            data == null && st.error -> ErrorCard({ st.refresh() })
            data == null -> Loading()
            else -> {
                StaleNote(st.stale)
                val liveAll = data.flatMap { it.live }.distinctBy { it.sport.key + it.id }
                if (liveAll.isNotEmpty()) {
                    SectionLabel("Live now")
                    liveAll.forEach { m -> MatchCard(m, { s.open(Page.MatchPage(m)) }, showLeague = true) }
                }
                data.forEach { tf -> TeamBlock(s, tf) }
            }
        }
        TabBarSpace()
    }
}

@Composable
private fun TeamBlock(s: AppState, tf: TeamFeed) {
    val f = tf.fav
    Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 10.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TeamLogo(f.logo, f.name, 26.dp)
        Spacer(Modifier.width(10.dp))
        Text(f.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f))
        Icon(if (f.sport == Sport.CRICKET) Icons.Filled.SportsCricket else Icons.Filled.SportsSoccer, null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("All matches", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickableNoRipple { s.open(Page.TeamPage(f)) }.padding(4.dp))
    }
    val nextOnes = tf.next.take(if (tf.live.isEmpty()) 2 else 1)
    val lastOne = tf.last.take(1)
    if (nextOnes.isEmpty() && lastOne.isEmpty() && tf.live.isEmpty()) {
        GlassCard(Modifier.padding(bottom = 10.dp), padding = 16.dp) {
            SmallNote(if (f.sport == Sport.CRICKET) "No match found for ${f.name} from a few days ago to 12 days ahead." else "No recent or coming match found for ${f.name}.")
        }
        return
    }
    nextOnes.forEach { m -> MatchCard(m, { s.open(Page.MatchPage(m)) }, showLeague = true) }
    lastOne.forEach { m -> MatchCard(m, { s.open(Page.MatchPage(m)) }, showLeague = true) }
}

/* ============================== Cricket and Football tabs ============================== */

@Composable
fun ScoresScreen(s: AppState, sport: Sport) {
    var date by rememberSaveable(sport.key + "date") { mutableStateOf(LocalDate.now().toEpochDay()) }
    var league by rememberSaveable(sport.key + "league") { mutableStateOf("") }
    val d = LocalDate.ofEpochDay(date)
    val isToday = d == LocalDate.now()
    val st = rememberLoad(sport, date, league, every = { gs: List<LeagueGroup> -> if (isToday && gs.any { g -> g.matches.any { it.live } }) 45_000L else 0L }) { fresh ->
        if (sport == Sport.FOOTBALL && league.isNotBlank()) {
            val (ms, stale) = Espn.league(league, d, fresh)
            val name = FootballLeagues.firstOrNull { it.slug == league }?.name ?: league
            listOf(LeagueGroup(league, name, sport, ms)) to stale
        } else Espn.day(sport, d, fresh)
    }
    PageColumn {
        LargeTitle(sport.label, if (sport == Sport.CRICKET) "Live scores and results" else "Scores, fixtures and tables") {
            GlassCircleButton(Icons.Filled.Refresh, "Refresh", { st.refresh() })
        }
        DateStrip(d, { date = it.toEpochDay() })
        if (sport == Sport.FOOTBALL) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassChip("All", league.isBlank(), { league = "" })
                FootballLeagues.forEach { l -> GlassChip(l.short, league == l.slug, { league = l.slug }) }
            }
        }
        val data = st.data
        when {
            data == null && st.error -> ErrorCard({ st.refresh() })
            data == null -> Loading()
            data.all { it.matches.isEmpty() } -> {
                GlassCard(padding = 20.dp) {
                    Text("No matches", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    SmallNote("Nothing on ${dayText(d)}. Pick another day above.")
                }
                if (sport == Sport.FOOTBALL && league.isNotBlank()) TableButton(s, sport, league, FootballLeagues.firstOrNull { it.slug == league }?.name ?: league)
            }
            else -> {
                StaleNote(st.stale)
                val mine = data.flatMap { it.matches }.filter { Store.follows(it) }
                if (mine.isNotEmpty()) {
                    SectionLabel("Your teams")
                    mine.forEach { m -> MatchCard(m, { s.open(Page.MatchPage(m)) }, showLeague = true) }
                }
                // Live groups first, then by start time.
                data.sortedWith(compareByDescending<LeagueGroup> { g -> g.matches.any { it.live } }.thenBy { g -> g.matches.minOf { it.start } })
                    .forEach { g ->
                        SectionLabel(g.name.ifBlank { sport.label }) {
                            Text("Table", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickableNoRipple { s.open(Page.TablePage(sport, g.id, g.name)) }.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                        g.matches.forEach { m -> MatchCard(m, { s.open(Page.MatchPage(m)) }) }
                    }
            }
        }
        TabBarSpace()
    }
}

@Composable
private fun TableButton(s: AppState, sport: Sport, league: String, name: String) {
    Spacer(Modifier.height(12.dp))
    GhostButton("$name table", { s.open(Page.TablePage(sport, league, name)) }, icon = Icons.Filled.TableChart)
}
