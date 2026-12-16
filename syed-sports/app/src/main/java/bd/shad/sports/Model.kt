package bd.shad.sports

enum class Sport(val key: String, val label: String) {
    CRICKET("cricket", "Cricket"), FOOTBALL("soccer", "Football");

    companion object {
        fun of(key: String): Sport = entries.firstOrNull { it.key == key || it.name == key } ?: FOOTBALL
    }
}

data class Side(
    val id: String,
    val name: String,
    val abbr: String,
    val logo: String,
    val score: String,
    val winner: Boolean,
    val home: Boolean
)

data class Match(
    val id: String,
    val sport: Sport,
    /** Cricket: series id. Football: league slug such as eng.1. */
    val league: String,
    val leagueName: String,
    val start: Long,
    /** pre, in or post. */
    val state: String,
    /** Short status, for example 67', HT, FT, Stumps, Result, Live. */
    val status: String,
    /** Longer line, for example "Bangladesh won by 5 wickets" or "Auckland lead by 281 runs". */
    val detail: String,
    val title: String,
    val first: Side,
    val second: Side,
    val venue: String = ""
) {
    val live get() = state == "in"
    val finished get() = state == "post"
    val upcoming get() = state == "pre"
    val sides get() = listOf(first, second)

    fun involves(f: Favourite): Boolean = f.sport == sport && sides.any { f.matches(it) }
}

data class LeagueGroup(val id: String, val name: String, val sport: Sport, val matches: List<Match>)

data class Favourite(
    val sport: Sport,
    val id: String,
    val name: String,
    val abbr: String,
    val logo: String,
    /** Football: league slug the team was found in (schedule uses "all" anyway). */
    val league: String = ""
) {
    val key get() = sport.key + ":" + id.ifBlank { name.lowercase() }

    /** Same team: by ESPN id when both have one (a women's side can share the club's name), else by name. */
    fun matches(s: Side): Boolean = sameTeam(id, name, s.id, s.name)
}

/* ---------- match page details ---------- */

data class KeyEvent(val minute: String, val type: String, val teamId: String, val text: String, val scoring: Boolean, val home: Boolean?)

data class StatLine(val label: String, val home: String, val away: String)

data class Player(val number: String, val name: String, val position: String, val starter: Boolean, val subIn: Boolean, val subOut: Boolean)

data class Lineup(val teamName: String, val formation: String, val players: List<Player>)

data class FootballDetails(
    val match: Match,
    val events: List<KeyEvent>,
    val stats: List<StatLine>,
    val lineups: List<Lineup>
)

data class Innings(
    val number: Int,
    val teamId: String,
    val teamName: String,
    val runs: Int,
    val wickets: Int,
    val overs: String,
    val note: String,
    val target: Int,
    val batting: List<BatRow>,
    val bowling: List<BowlRow>,
    val yetToBat: List<String>,
    val current: Boolean
) {
    val total: String get() = if (wickets >= 10 || note.contains("all out", true)) "$runs" else "$runs/$wickets"
}

data class BatRow(val name: String, val out: String, val runs: String, val balls: String, val fours: String, val sixes: String, val sr: String, val atCrease: Boolean, val order: Int)

data class BowlRow(val name: String, val overs: String, val maidens: String, val runs: String, val wickets: String, val econ: String, val order: Int)

data class CricketDetails(
    val match: Match,
    val innings: List<Innings>,
    val notes: List<String>,
    val session: String
)

/* ---------- tables ---------- */

data class TableRow(
    val rank: Int,
    val teamId: String,
    val team: String,
    val logo: String,
    val cols: List<String>,
    val noteColor: Long?,
    val note: String
)

data class TableGroup(val name: String, val header: List<String>, val rows: List<TableRow>)

/** Two teams are the same when their ids match; names only count when one of them has no id. */
fun sameTeam(id1: String, name1: String, id2: String, name2: String): Boolean =
    if (id1.isNotBlank() && id2.isNotBlank()) id1 == id2 else name1.equals(name2, ignoreCase = true)
