package bd.shad.sports

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* ============================== Match page ============================== */

@Composable
fun MatchScreen(s: AppState, m0: Match) {
    if (m0.sport == Sport.FOOTBALL) FootballMatch(s, m0) else CricketMatch(s, m0)
}

@Composable
private fun ScoreHeader(m: Match) {
    GlassCard(strong = true, padding = 18.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(m.leagueName.ifBlank { m.sport.label }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            StatusPill(m)
        }
        Spacer(Modifier.height(14.dp))
        if (m.sport == Sport.FOOTBALL) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                TeamColumn(m.first, Modifier.weight(1f))
                Text(if (m.upcoming) "vs" else "${m.first.score.ifBlank { "0" }} - ${m.second.score.ifBlank { "0" }}",
                    style = if (m.upcoming) MaterialTheme.typography.titleLarge else MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                TeamColumn(m.second, Modifier.weight(1f))
            }
        } else {
            listOf(m.first, m.second).forEach { sd ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TeamLogo(sd.logo, sd.name, 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(sd.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(sd.score, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End, modifier = Modifier.widthIn(max = 180.dp))
                }
            }
        }
        if (m.detail.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(m.detail, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (m.live) LiveRed else MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(10.dp))
        SoftDivider()
        Spacer(Modifier.height(8.dp))
        if (m.start > 0) KeyValue("Start", whenText(m.start))
        if (m.venue.isNotBlank()) KeyValue("Venue", m.venue)
        if (m.title.isNotBlank() && m.title != m.venue) KeyValue("Match", m.title)
    }
}

@Composable
private fun TeamColumn(sd: Side, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        TeamLogo(sd.logo, sd.name, 54.dp)
        Spacer(Modifier.height(8.dp))
        Text(sd.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/* ---------------- football ---------------- */

@Composable
private fun FootballMatch(s: AppState, m0: Match) {
    val st = rememberLoad(m0.id, every = { d: FootballDetails -> if (d.match.live) 30_000L else 0L }) { _ ->
        val d = runCatching { Espn.footballSummary(m0.league, m0.id) }.getOrElse { Espn.footballSummary("all", m0.id) }
        d to false
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    PageColumn {
        val m = st.data?.match?.let { it.copy(leagueName = it.leagueName.ifBlank { m0.leagueName }, title = it.title.ifBlank { m0.title }, venue = it.venue.ifBlank { m0.venue }) } ?: m0
        PageHeader("${m.first.name} vs ${m.second.name}", m.leagueName, { s.back() }) {
            GlassCircleButton(Icons.Filled.Refresh, "Refresh", { st.refresh() })
        }
        ScoreHeader(m)
        Spacer(Modifier.height(14.dp))
        val d = st.data
        when {
            d == null && st.error -> ErrorCard({ st.refresh() }, "Could not load the match details. Try again.")
            d == null -> Loading("Loading match")
            else -> {
                SegmentTabs(listOf("Events", "Stats", "Line-ups"), tab, { tab = it })
                Spacer(Modifier.height(12.dp))
                when (tab) {
                    0 -> EventsCard(d)
                    1 -> StatsCard(d)
                    else -> LineupsCard(d)
                }
                if (m.league.isNotBlank() && m.league != "all") {
                    Spacer(Modifier.height(12.dp))
                    GhostButton("League table", { s.open(Page.TablePage(Sport.FOOTBALL, m.league, m.leagueName)) }, icon = Icons.Filled.TableChart)
                }
            }
        }
        BottomSpace()
    }
}

@Composable
private fun EventsCard(d: FootballDetails) {
    GlassCard(padding = 16.dp) {
        if (d.events.isEmpty()) { SmallNote(if (d.match.upcoming) "The match has not started yet." else "No goals or cards yet."); return@GlassCard }
        d.events.forEachIndexed { i, e ->
            if (i > 0) SoftDivider(Modifier.padding(vertical = 2.dp))
            val icon = when {
                e.scoring -> "⚽"
                e.type.contains("Red", true) -> "🟥"
                e.type.contains("Yellow", true) -> "🟨"
                e.type.contains("Substitution", true) -> "⇄"
                else -> "•"
            }
            val team = when (e.home) { true -> d.match.first.abbr.ifBlank { d.match.first.name }; false -> d.match.second.abbr.ifBlank { d.match.second.name }; null -> "" }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(e.minute, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(52.dp))
                Text(icon, modifier = Modifier.width(30.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.text, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (e.scoring) FontWeight.Bold else FontWeight.Normal),
                        color = MaterialTheme.colorScheme.onSurface)
                    SmallNote(listOf(e.type, team).filter { it.isNotBlank() }.joinToString(" · "))
                }
            }
        }
    }
}

@Composable
private fun StatsCard(d: FootballDetails) {
    GlassCard(padding = 16.dp) {
        if (d.stats.isEmpty()) { SmallNote("Match stats show once the match starts."); return@GlassCard }
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Text(d.match.first.abbr.ifBlank { d.match.first.name }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            Text(d.match.second.abbr.ifBlank { d.match.second.name }, style = MaterialTheme.typography.labelLarge, color = Sky)
        }
        d.stats.forEach { line ->
            val h = line.home.replace("%", "").toFloatOrNull() ?: 0f
            val a = line.away.replace("%", "").toFloatOrNull() ?: 0f
            val share = if (h + a > 0) h / (h + a) else 0.5f
            Column(Modifier.padding(vertical = 7.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Text(line.home, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
                    Text(line.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    Text(line.away, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(Modifier.height(5.dp))
                Row(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))) {
                    Box(Modifier.weight(share.coerceIn(0.02f, 0.98f)).fillMaxHeight().background(Cobalt))
                    Spacer(Modifier.width(3.dp))
                    Box(Modifier.weight((1 - share).coerceIn(0.02f, 0.98f)).fillMaxHeight().background(Sky))
                }
            }
        }
    }
}

@Composable
private fun LineupsCard(d: FootballDetails) {
    if (d.lineups.isEmpty()) { GlassCard(padding = 16.dp) { SmallNote("Line-ups show about an hour before kick-off.") }; return }
    d.lineups.forEach { lu ->
        GlassCard(Modifier.padding(bottom = 10.dp), padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(lu.teamName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                if (lu.formation.isNotBlank()) Badge(lu.formation, MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(8.dp))
            val starters = lu.players.filter { it.starter }
            val subs = lu.players.filter { !it.starter }
            starters.forEach { PlayerRow(it) }
            if (subs.isNotEmpty()) {
                SectionLabel("Substitutes", Modifier.padding(top = 0.dp))
                subs.forEach { PlayerRow(it) }
            }
        }
    }
}

@Composable
private fun PlayerRow(p: Player) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Text(p.number, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(10.dp))
        Text(p.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (p.subIn) Text("in ", style = MaterialTheme.typography.labelSmall, color = WinColor)
        if (p.subOut) Text("off ", style = MaterialTheme.typography.labelSmall, color = LiveRed)
        Text(p.position, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/* ---------------- cricket ---------------- */

@Composable
private fun CricketMatch(s: AppState, m0: Match) {
    val st = rememberLoad(m0.id, every = { d: CricketDetails -> if (d.match.live) 40_000L else 0L }) { _ -> Espn.cricketSummary(m0.league, m0.id) to false }
    var pick by rememberSaveable { mutableIntStateOf(-1) }
    PageColumn {
        val d = st.data
        // Header scores from the scoreboard read better than the summary's, so keep those when we have them.
        val m = d?.match?.let { dm ->
            dm.copy(
                first = dm.first.copy(score = m0.sides.firstOrNull { it.id == dm.first.id }?.score?.takeIf { !dm.live } ?: dm.first.score.ifBlank { m0.first.score }),
                second = dm.second.copy(score = m0.sides.firstOrNull { it.id == dm.second.id }?.score?.takeIf { !dm.live } ?: dm.second.score.ifBlank { m0.second.score }),
                leagueName = dm.leagueName.ifBlank { m0.leagueName }, title = m0.title.ifBlank { dm.title }, venue = dm.venue.ifBlank { m0.venue },
                detail = dm.detail.ifBlank { m0.detail }
            )
        } ?: m0
        PageHeader("${m.first.name} vs ${m.second.name}", m.leagueName, { s.back() }) {
            GlassCircleButton(Icons.Filled.Refresh, "Refresh", { st.refresh() })
        }
        ScoreHeader(m)
        when {
            d == null && st.error -> { Spacer(Modifier.height(14.dp)); ErrorCard({ st.refresh() }, "Could not load the scorecard. Try again.") }
            d == null -> Loading("Loading scorecard")
            else -> {
                if (d.notes.isNotEmpty() || d.session.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    GlassCard(padding = 16.dp) {
                        if (d.session.isNotBlank()) Text(d.session, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary)
                        d.notes.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 4.dp)) }
                    }
                }
                if (d.innings.isEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    GlassCard(padding = 16.dp) { SmallNote(if (m.upcoming) "The scorecard shows once the match starts." else "No scorecard for this match.") }
                } else {
                    val sel = if (pick in d.innings.indices) pick else (d.innings.indexOfLast { it.current }.takeIf { it >= 0 } ?: d.innings.lastIndex)
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        d.innings.forEachIndexed { i, inn -> GlassChip("${shortName(inn.teamName, m)} ${inn.total}", i == sel, { pick = i }) }
                    }
                    Spacer(Modifier.height(12.dp))
                    InningsCards(d.innings[sel])
                }
                if (m.league.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    GhostButton("Series table", { s.open(Page.TablePage(Sport.CRICKET, m.league, m.leagueName)) }, icon = Icons.Filled.TableChart)
                }
            }
        }
        BottomSpace()
    }
}

private fun shortName(teamName: String, m: Match): String {
    val base = teamName.removeSuffix(" (2nd inns)")
    val abbr = m.sides.firstOrNull { it.name == base }?.abbr?.ifBlank { null } ?: base
    return abbr + if (teamName.endsWith("(2nd inns)")) " 2nd" else ""
}

@Composable
private fun InningsCards(inn: Innings) {
    GlassCard(Modifier.padding(bottom = 10.dp), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(inn.teamName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Text(inn.total + if (inn.overs.isNotBlank()) " (${inn.overs} ov)" else "", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = MaterialTheme.colorScheme.primary)
        }
        if (inn.target > 0) SmallNote("Target ${inn.target}")
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Text("Batter", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Cell("R", 34.dp, true, MaterialTheme.colorScheme.onSurfaceVariant); Cell("B", 34.dp, true, MaterialTheme.colorScheme.onSurfaceVariant)
            Cell("4s", 28.dp, true, MaterialTheme.colorScheme.onSurfaceVariant); Cell("6s", 28.dp, true, MaterialTheme.colorScheme.onSurfaceVariant)
            Cell("SR", 48.dp, true, MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SoftDivider()
        if (inn.batting.isEmpty()) SmallNote("No batting details yet.", Modifier.padding(vertical = 8.dp))
        inn.batting.forEach { b ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(b.name + if (b.atCrease) " *" else "", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (b.atCrease) FontWeight.Bold else FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(b.out, style = MaterialTheme.typography.bodySmall, color = if (b.out == "not out") WinColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Cell(b.runs, 34.dp, bold = true); Cell(b.balls, 34.dp); Cell(b.fours, 28.dp); Cell(b.sixes, 28.dp); Cell(b.sr, 48.dp)
            }
        }
        if (inn.yetToBat.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            SmallNote("Yet to bat: " + inn.yetToBat.joinToString(", "))
        }
        if (inn.note.isNotBlank()) { Spacer(Modifier.height(4.dp)); SmallNote(inn.note) }
    }
    GlassCard(Modifier.padding(bottom = 10.dp), padding = 14.dp) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Text("Bowler", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Cell("O", 38.dp, true, MaterialTheme.colorScheme.onSurfaceVariant); Cell("M", 26.dp, true, MaterialTheme.colorScheme.onSurfaceVariant)
            Cell("R", 34.dp, true, MaterialTheme.colorScheme.onSurfaceVariant); Cell("W", 26.dp, true, MaterialTheme.colorScheme.onSurfaceVariant)
            Cell("Econ", 44.dp, true, MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SoftDivider()
        if (inn.bowling.isEmpty()) SmallNote("No bowling details yet.", Modifier.padding(vertical = 8.dp))
        inn.bowling.forEach { b ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(b.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Cell(b.overs, 38.dp); Cell(b.maidens, 26.dp); Cell(b.runs, 34.dp); Cell(b.wickets, 26.dp, bold = true); Cell(b.econ, 44.dp)
            }
        }
    }
}

/* ============================== Table page ============================== */

@Composable
fun TableScreen(s: AppState, sport: Sport, league: String, name: String) {
    val st = rememberLoad(sport, league) { _ -> Espn.table(sport, league) to false }
    PageColumn {
        PageHeader(name.ifBlank { "Table" }, "Table", { s.back() })
        val d = st.data
        when {
            d == null && st.error -> GlassCard(padding = 18.dp) {
                Text("No table", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                SmallNote("This ${if (sport == Sport.CRICKET) "series" else "competition"} has no table, or it could not load. Knockout cups and one-off tours have no table.")
                Spacer(Modifier.height(12.dp)); GhostButton("Try again", { st.refresh() })
            }
            d == null -> Loading("Loading table")
            d.isEmpty() -> GlassCard(padding = 18.dp) { SmallNote("No table for this ${if (sport == Sport.CRICKET) "series" else "competition"}.") }
            else -> d.forEach { g -> TableCard(g) }
        }
        BottomSpace()
    }
}

@Composable
private fun TableCard(g: TableGroup) {
    if (g.name.isNotBlank()) SectionLabel(g.name, Modifier.padding(top = 0.dp))
    GlassCard(Modifier.padding(bottom = 14.dp), padding = 12.dp) {
        // Fits the screen width (no sideways scroll), so the points column is always in view.
        fun colW(h: String) = when { h.length >= 3 -> 36.dp; h.length == 2 -> 30.dp; else -> 26.dp }
        val head = MaterialTheme.colorScheme.onSurfaceVariant
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Cell("#", 26.dp, true, head, start = true)
                Spacer(Modifier.width(8.dp))
                Text("Team", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
                    color = head, maxLines = 1, modifier = Modifier.weight(1f))
                g.header.forEach { Cell(it, colW(it), true, head) }
            }
            SoftDivider()
            g.rows.forEach { r ->
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(4.dp).height(22.dp).clip(RoundedCornerShape(2.dp)).background(r.noteColor?.let { Color(it) } ?: Color.Transparent))
                    Cell(r.rank.toString(), 22.dp, start = false)
                    Spacer(Modifier.width(8.dp))
                    TeamLogo(r.logo, r.team, 20.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(r.team, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    g.header.forEachIndexed { i, h -> Cell(r.cols.getOrElse(i) { "-" }, colW(h), bold = i == g.header.lastIndex) }
                }
            }
        }
        val notes = g.rows.mapNotNull { r -> r.noteColor?.let { it to r.note } }.filter { it.second.isNotBlank() }.distinctBy { it.second }
        if (notes.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            notes.forEach { (c, t) ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color(c)))
                    Spacer(Modifier.width(8.dp)); SmallNote(t)
                }
            }
        }
    }
}
