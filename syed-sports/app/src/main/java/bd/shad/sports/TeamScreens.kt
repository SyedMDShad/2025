package bd.shad.sports

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/* ============================== My Teams tab ============================== */

@Composable
fun TeamsScreen(s: AppState) {
    var remove by remember { mutableStateOf<Favourite?>(null) }
    PageColumn {
        LargeTitle("My Teams", "Shown first, with alerts")
        if (Store.favourites.isEmpty()) {
            GlassCard(padding = 18.dp) { SmallNote("No teams yet. Add the teams you follow below.") }
        } else {
            Store.favourites.forEachIndexed { i, f ->
                GroupRow(i == 0, i == Store.favourites.lastIndex, onClick = { s.open(Page.TeamPage(f)) }) {
                    TeamLogo(f.logo, f.name, 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(f.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        SmallNote(f.sport.label)
                    }
                    if (i > 0) IconButton({ Store.move(i, i - 1); Planner.plan(s.ctx) }) { Icon(Icons.Filled.KeyboardArrowUp, "Move ${f.name} up", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    if (i < Store.favourites.lastIndex) IconButton({ Store.move(i, i + 1) }) { Icon(Icons.Filled.KeyboardArrowDown, "Move ${f.name} down", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    IconButton({ remove = f }) { Icon(Icons.Filled.Delete, "Remove ${f.name}", tint = LiveRed) }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Add cricket team", { s.open(Page.AddTeam(Sport.CRICKET)) }, icon = Icons.Filled.SportsCricket)
        Spacer(Modifier.height(10.dp))
        PrimaryButton("Add football team", { s.open(Page.AddTeam(Sport.FOOTBALL)) }, icon = Icons.Filled.SportsSoccer)
        Spacer(Modifier.height(12.dp))
        SmallNote("You get an alert when your team's match starts, for every goal or wicket, and for the result. Change alerts in Settings.",
            Modifier.padding(horizontal = 6.dp))
        TabBarSpace()
    }
    remove?.let { f ->
        ConfirmDialog("Remove ${f.name}?", "You will stop getting alerts for ${f.name}.", "Remove", {
            Store.toggle(f); Planner.plan(s.ctx)
        }, { remove = null })
    }
}

/* ============================== One team ============================== */

@Composable
fun TeamScreen(s: AppState, fav: Favourite) {
    val st = rememberLoad(fav.key, every = { l: List<Match> -> if (l.any { it.live }) 45_000L else 0L }) { fresh ->
        if (fav.sport == Sport.CRICKET) {
            val (all, stale) = Feed.cricketRange(-14, 21, fresh)
            all.filter { m -> m.sides.any { fav.matches(it) || (Store.womenAndYouth.value && it.name.startsWith(fav.name + " ", true)) } } to stale
        } else coroutineScope {
            val a = async(Dispatchers.IO) { runCatching { Espn.teamSchedule(fav.id, false) }.getOrDefault(emptyList()) }
            val b = async(Dispatchers.IO) { runCatching { Espn.teamSchedule(fav.id, true) }.getOrDefault(emptyList()) }
            val list = listOf(a, b).awaitAll().flatten()
            if (list.isEmpty()) error("Nothing loaded")
            Feed.distinct(list) to false
        }
    }
    val following = Store.isFavourite(fav.sport, fav.id, fav.name)
    PageColumn {
        PageHeader(fav.name, fav.sport.label, { s.back() }) {
            GlassCircleButton(if (following) Icons.Filled.Star else Icons.Filled.StarBorder, if (following) "Stop following" else "Follow", {
                Store.toggle(fav); Planner.plan(s.ctx)
            })
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
            TeamLogo(fav.logo, fav.name, 56.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(fav.name, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onBackground)
                SmallNote(if (following) "Following, with alerts" else "Not following")
            }
        }
        val d = st.data
        when {
            d == null && st.error -> ErrorCard({ st.refresh() })
            d == null -> Loading("Loading matches")
            else -> {
                StaleNote(st.stale)
                val now = System.currentTimeMillis()
                val live = d.filter { it.live }
                val next = d.filter { it.upcoming && it.start > now - 6 * 3600_000L }.sortedBy { it.start }
                val done = d.filter { it.finished }.sortedByDescending { it.start }
                if (live.isNotEmpty()) { SectionLabel("Live"); live.forEach { m -> MatchCard(m, { s.open(Page.MatchPage(m)) }, showLeague = true) } }
                SectionLabel("Coming matches")
                if (next.isEmpty()) GlassCard(padding = 16.dp) { SmallNote(if (fav.sport == Sport.CRICKET) "No match in the next three weeks." else "No match planned yet.") }
                next.take(10).forEach { m -> MatchCard(m, { s.open(Page.MatchPage(m)) }, showLeague = true) }
                SectionLabel("Results")
                if (done.isEmpty()) GlassCard(padding = 16.dp) { SmallNote(if (fav.sport == Sport.CRICKET) "No result in the last two weeks." else "No results yet.") }
                done.take(10).forEach { m -> MatchCard(m, { s.open(Page.MatchPage(m)) }, showLeague = true) }
            }
        }
        BottomSpace()
    }
}

/* ============================== Add a team ============================== */

private suspend fun cricketTeams(): Pair<List<Favourite>, Boolean> {
    val base = CricketNations.map { (id, n, a) -> Favourite(Sport.CRICKET, id, n, a, cricketLogo(id)) }
    val (ms, stale) = runCatching { Feed.cricketRange(-3, 7) }.getOrElse { emptyList<Match>() to true }
    val seen = ms.flatMap { it.sides }.filter { it.id.isNotBlank() && it.name.isNotBlank() }.distinctBy { it.id }
        .map { Favourite(Sport.CRICKET, it.id, it.name, it.abbr, it.logo.ifBlank { cricketLogo(it.id) }) }
    return (base + seen.filter { s -> base.none { it.id == s.id } }.sortedBy { it.name }) to stale
}

private suspend fun footballTeams(slugs: List<String>): List<Favourite> = coroutineScope {
    slugs.map { slug -> async(Dispatchers.IO) { runCatching { Espn.leagueTeams(slug) }.getOrDefault(emptyList()) } }.awaitAll().flatten().distinctBy { it.id }
}

@Composable
fun AddTeamScreen(s: AppState, sport: Sport) {
    var q by rememberSaveable { mutableStateOf("") }
    var league by rememberSaveable { mutableStateOf(FootballLeagues.first().slug) }
    val searching = sport == Sport.FOOTBALL && q.trim().length >= 2
    val st = rememberLoad(sport, if (sport == Sport.FOOTBALL) (if (searching) "*" else league) else "") { _ ->
        if (sport == Sport.CRICKET) cricketTeams()
        else {
            val list = footballTeams(if (searching) FootballLeagues.map { it.slug } else listOf(league))
            if (list.isEmpty()) error("Nothing loaded")
            list.sortedBy { it.name } to false
        }
    }
    PageColumn {
        PageHeader(if (sport == Sport.CRICKET) "Add cricket team" else "Add football team", "Tap the star to follow", { s.back() })
        SearchBox(q, { q = it }, if (sport == Sport.CRICKET) "Search country or club" else "Search any team")
        Spacer(Modifier.height(12.dp))
        if (sport == Sport.FOOTBALL && !searching) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FootballLeagues.forEach { l -> GlassChip(l.short, league == l.slug, { league = l.slug }) }
            }
        }
        val d = st.data
        when {
            d == null && st.error -> ErrorCard({ st.refresh() })
            d == null -> Loading(if (searching) "Searching all leagues" else "Loading teams")
            else -> {
                val words = q.trim()
                val list = if (words.isBlank()) d else d.filter { it.name.contains(words, true) || it.abbr.equals(words, true) }
                if (list.isEmpty()) GlassCard(padding = 16.dp) { SmallNote("No team found for \"$words\".") }
                list.take(120).forEachIndexed { i, f ->
                    val on = Store.isFavourite(f.sport, f.id, f.name)
                    GroupRow(i == 0, i == minOf(list.size, 120) - 1, onClick = { Store.toggle(f); Planner.plan(s.ctx) }) {
                        TeamLogo(f.logo, f.name, 34.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(f.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(if (on) Icons.Filled.Star else Icons.Filled.StarBorder, if (on) "Following ${f.name}" else "Follow ${f.name}",
                            tint = if (on) Sky else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (sport == Sport.CRICKET) SmallNote("Club and league teams playing this week are listed too.", Modifier.padding(top = 10.dp, start = 6.dp))
            }
        }
        BottomSpace()
    }
}
