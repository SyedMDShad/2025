package bd.shad.sports

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Football leagues shown as chips. Slugs are ESPN's. */
data class LeagueInfo(val slug: String, val name: String, val short: String)

val FootballLeagues = listOf(
    LeagueInfo("eng.1", "Premier League", "EPL"),
    LeagueInfo("esp.1", "LaLiga", "LaLiga"),
    LeagueInfo("uefa.champions", "Champions League", "UCL"),
    LeagueInfo("ita.1", "Serie A", "Serie A"),
    LeagueInfo("ger.1", "Bundesliga", "Bundesliga"),
    LeagueInfo("fra.1", "Ligue 1", "Ligue 1"),
    LeagueInfo("uefa.europa", "Europa League", "UEL"),
    LeagueInfo("ksa.1", "Saudi Pro League", "Saudi"),
    LeagueInfo("ind.1", "Indian Super League", "ISL"),
    LeagueInfo("usa.1", "MLS", "MLS"),
    LeagueInfo("por.1", "Liga Portugal", "Portugal"),
    LeagueInfo("ned.1", "Eredivisie", "Eredivisie"),
    LeagueInfo("eng.fa", "FA Cup", "FA Cup"),
    LeagueInfo("esp.copa_del_rey", "Copa del Rey", "Copa"),
    LeagueInfo("eng.2", "Championship", "EFL"),
    LeagueInfo("fifa.world", "FIFA World Cup", "World Cup"),
    LeagueInfo("fifa.friendly", "International friendlies", "Friendlies"),
    LeagueInfo("afc.asian.cup", "AFC Asian Cup", "Asian Cup"),
    LeagueInfo("uefa.euro", "UEFA Euro", "Euro"),
    LeagueInfo("conmebol.america", "Copa America", "Copa Am."),
)

/** Teams offered in the team picker for cricket, before live data adds more. ESPN ids. */
val CricketNations = listOf(
    Triple("25", "Bangladesh", "BAN"), Triple("6", "India", "IND"), Triple("7", "Pakistan", "PAK"),
    Triple("8", "Sri Lanka", "SL"), Triple("40", "Afghanistan", "AFG"), Triple("2", "Australia", "AUS"),
    Triple("1", "England", "ENG"), Triple("5", "New Zealand", "NZ"), Triple("3", "South Africa", "SA"),
    Triple("4", "West Indies", "WI"), Triple("9", "Zimbabwe", "ZIM"), Triple("29", "Ireland", "IRE"),
)

fun cricketLogo(id: String) = "https://a.espncdn.com/i/teamlogos/cricket/500/$id.png"

object Espn {
    private const val SITE = "https://site.api.espn.com/apis/site/v2/sports"
    private const val V2 = "https://site.api.espn.com/apis/v2"
    val Dhaka: ZoneId get() = ZoneId.systemDefault()
    private val dayFmt = DateTimeFormatter.ofPattern("yyyyMMdd")

    fun dayKey(d: LocalDate) = d.format(dayFmt)

    /* ---------------- fetch ---------------- */

    private fun ttlFor(d: LocalDate?): Long {
        val today = LocalDate.now()
        return when {
            d == null || d == today -> 45_000L
            d.isBefore(today.minusDays(1)) -> 6 * 3600_000L
            d.isAfter(today.plusDays(1)) -> 2 * 3600_000L
            else -> 5 * 60_000L
        }
    }

    /** Every match of the sport on one day (ESPN's day), grouped by series or league. */
    fun day(sport: Sport, d: LocalDate, fresh: Boolean = false): Pair<List<LeagueGroup>, Boolean> {
        val url = "$V2/scoreboard/header?sport=${sport.key}&lang=en&region=in&dates=${dayKey(d)}"
        val r = Net.get(url, if (fresh) 15_000L else ttlFor(d))
        return parseHeader(r.body, sport) to r.stale
    }

    /** What ESPN calls the current day for the sport (no date given): used by the live tracker. */
    fun current(sport: Sport): List<Match> {
        val url = "$V2/scoreboard/header?sport=${sport.key}&lang=en&region=in"
        return parseHeader(Net.get(url, 15_000L).body, sport).flatMap { it.matches }
    }

    /** Matches of one football league on one day. */
    fun league(slug: String, d: LocalDate, fresh: Boolean = false): Pair<List<Match>, Boolean> {
        val r = Net.get("$SITE/soccer/$slug/scoreboard?dates=${dayKey(d)}", if (fresh) 15_000L else ttlFor(d))
        return parseScoreboard(r.body, slug) to r.stale
    }

    fun footballSummary(slug: String, id: String): FootballDetails =
        parseFootballSummary(Net.get("$SITE/soccer/$slug/summary?event=$id", 20_000L).body, slug)

    fun cricketSummary(league: String, id: String): CricketDetails =
        parseCricketSummary(Net.get("$SITE/cricket/$league/summary?event=$id", 20_000L).body, league)

    fun table(sport: Sport, league: String): List<TableGroup> =
        parseStandings(Net.get("$V2/sports/${sport.key}/$league/standings", 30 * 60_000L).body, sport)

    /** Results (fixtures = false) or upcoming matches (fixtures = true) of one football team. */
    fun teamSchedule(id: String, fixtures: Boolean): List<Match> {
        val url = "$SITE/soccer/all/teams/$id/schedule" + if (fixtures) "?fixture=true" else ""
        return parseSchedule(Net.get(url, if (fixtures) 3 * 3600_000L else 15 * 60_000L).body)
    }

    fun leagueTeams(slug: String): List<Favourite> =
        parseTeams(Net.get("$SITE/soccer/$slug/teams", 7 * 24 * 3600_000L).body, slug)

    /* ---------------- parse ---------------- */

    fun time(s: String?): Long {
        if (s.isNullOrBlank()) return 0L
        return runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }.getOrElse {
            runCatching { OffsetDateTime.parse(s.replace("Z", ":00Z")).toInstant().toEpochMilli() }.getOrDefault(0L)
        }
    }

    private fun JSONObject.s(k: String): String = if (isNull(k)) "" else optString(k, "")

    private fun scoreText(c: JSONObject): String {
        val v = c.opt("score")
        return when (v) {
            is JSONObject -> v.optString("displayValue", "")
            is String -> v
            is Number -> v.toString()
            else -> ""
        }
    }

    private fun logoOf(team: JSONObject?): String {
        if (team == null) return ""
        team.s("logo").takeIf { it.isNotBlank() }?.let { return it }
        val logos = team.optJSONArray("logos") ?: return ""
        return logos.optJSONObject(0)?.s("href") ?: ""
    }

    /** Competitor from scoreboard/summary/schedule (has a nested team object). */
    private fun sideOf(c: JSONObject): Side {
        val t = c.optJSONObject("team") ?: c
        val win = c.opt("winner") == true || (c.optJSONObject("score")?.optBoolean("winner") == true)
        return Side(
            id = t.s("id").ifBlank { c.s("id") },
            name = t.s("displayName").ifBlank { t.s("name") },
            abbr = t.s("abbreviation"),
            logo = logoOf(t),
            score = scoreText(c),
            winner = win,
            home = c.s("homeAway") == "home"
        )
    }

    /** Puts the home side first. For cricket the first-listed team stays first. */
    private fun ordered(list: List<Side>, sport: Sport, raw: JSONArray?): Pair<Side, Side>? {
        if (list.size < 2) return null
        if (sport == Sport.CRICKET && raw != null) {
            // order field: lower first
            val withOrder = list.mapIndexed { i, s -> s to (raw.optJSONObject(i)?.optInt("order", i + 1) ?: (i + 1)) }
            val sorted = withOrder.sortedBy { it.second }.map { it.first }
            return sorted[0] to sorted[1]
        }
        val h = list.firstOrNull { it.home } ?: list[0]
        val a = list.firstOrNull { it !== h } ?: list[1]
        return h to a
    }

    private fun footballStatus(state: String, typeName: String, shortDetail: String, clock: String): String = when (state) {
        "in" -> when {
            typeName.contains("HALFTIME") -> "HT"
            clock.isNotBlank() && clock != "0'" -> clock
            else -> shortDetail.ifBlank { "Live" }
        }
        "post" -> shortDetail.ifBlank { "FT" }
        else -> when {
            typeName.contains("POSTPONED") -> "Postponed"
            typeName.contains("CANCELED") || typeName.contains("CANCELLED") -> "Cancelled"
            else -> ""
        }
    }

    fun parseHeader(json: String, sport: Sport): List<LeagueGroup> {
        val root = JSONObject(json)
        val sp = root.optJSONArray("sports")?.optJSONObject(0) ?: return emptyList()
        val leagues = sp.optJSONArray("leagues") ?: return emptyList()
        val out = ArrayList<LeagueGroup>()
        for (i in 0 until leagues.length()) {
            val lg = leagues.optJSONObject(i) ?: continue
            val lid = if (sport == Sport.FOOTBALL) lg.s("slug").ifBlank { lg.s("id") } else lg.s("id")
            val lname = if (sport == Sport.FOOTBALL) lg.s("abbreviation").ifBlank { lg.s("name") } else lg.s("name").ifBlank { lg.s("shortName") }
            val evs = lg.optJSONArray("events") ?: continue
            val ms = ArrayList<Match>()
            for (j in 0 until evs.length()) {
                val e = evs.optJSONObject(j) ?: continue
                val comps = e.optJSONArray("competitors") ?: continue
                val sides = (0 until comps.length()).mapNotNull { k ->
                    comps.optJSONObject(k)?.let { c ->
                        Side(c.s("id"), c.s("displayName").ifBlank { c.s("name") }, c.s("abbreviation"), c.s("logo"),
                            c.s("score"), c.optBoolean("winner"), c.s("homeAway") == "home")
                    }
                }
                val (a, b) = ordered(sides, sport, comps) ?: continue
                val state = e.s("status").ifBlank { "pre" }
                val fs = e.optJSONObject("fullStatus")
                val type = fs?.optJSONObject("type")
                val status: String
                val detail: String
                if (sport == Sport.FOOTBALL) {
                    status = footballStatus(state, type?.s("name") ?: "", type?.s("shortDetail") ?: e.s("summary"), e.s("clock").ifBlank { fs?.s("displayClock") ?: "" })
                    detail = ""
                } else {
                    status = when (state) {
                        "in" -> (type?.s("description") ?: "").ifBlank { "Live" }
                        "post" -> (type?.s("description") ?: "").ifBlank { e.s("summary").ifBlank { "Result" } }
                        else -> ""
                    }
                    detail = (fs?.s("summary") ?: "").ifBlank { e.s("summary").takeIf { state != "pre" && it != "Result" && it != status } ?: "" }
                }
                val title = listOf(e.s("title"), e.s("locationAndDate").ifBlank { e.s("location") }).filter { it.isNotBlank() }.joinToString(", ")
                ms += Match(e.s("id"), sport, lid, lname, time(e.s("date")), state, status, detail, title, a, b, e.s("location"))
            }
            if (ms.isNotEmpty()) out += LeagueGroup(lid, lname, sport, ms.sortedBy { it.start })
        }
        return out
    }

    private fun eventToMatch(e: JSONObject, sport: Sport, slugHint: String, leagueNameHint: String): Match? {
        val comp = e.optJSONArray("competitions")?.optJSONObject(0) ?: return null
        val comps = comp.optJSONArray("competitors") ?: return null
        val sides = (0 until comps.length()).mapNotNull { comps.optJSONObject(it)?.let(::sideOf) }
        val (a, b) = ordered(sides, sport, comps) ?: return null
        val st = comp.optJSONObject("status") ?: e.optJSONObject("status")
        val type = st?.optJSONObject("type")
        val state = type?.s("state")?.ifBlank { null } ?: "pre"
        val lg = e.optJSONObject("league")
        val slug = lg?.s("slug")?.ifBlank { null } ?: slugHint
        val lname = lg?.s("abbreviation")?.ifBlank { null } ?: lg?.s("name")?.ifBlank { null } ?: leagueNameHint
        val status: String
        val detail: String
        if (sport == Sport.FOOTBALL) {
            status = footballStatus(state, type?.s("name") ?: "", type?.s("shortDetail") ?: "", st?.s("displayClock") ?: "")
            detail = ""
        } else {
            status = when (state) { "in" -> type?.s("description")?.ifBlank { "Live" } ?: "Live"; "post" -> type?.s("description") ?: "Result"; else -> "" }
            detail = st?.s("summary") ?: ""
        }
        val venue = comp.optJSONObject("venue")?.s("fullName") ?: ""
        return Match(e.s("id"), sport, slug, lname, time(e.s("date").ifBlank { comp.s("date") }), state, status, detail, "", a, b, venue)
    }

    fun parseScoreboard(json: String, slug: String): List<Match> {
        val root = JSONObject(json)
        val lname = root.optJSONArray("leagues")?.optJSONObject(0)?.let { it.s("abbreviation").ifBlank { it.s("name") } } ?: slug
        val evs = root.optJSONArray("events") ?: return emptyList()
        return (0 until evs.length()).mapNotNull { evs.optJSONObject(it)?.let { e -> eventToMatch(e, Sport.FOOTBALL, slug, lname) } }.sortedBy { it.start }
    }

    fun parseSchedule(json: String): List<Match> {
        val root = JSONObject(json)
        val evs = root.optJSONArray("events") ?: return emptyList()
        return (0 until evs.length()).mapNotNull { evs.optJSONObject(it)?.let { e -> eventToMatch(e, Sport.FOOTBALL, "all", "") } }.sortedBy { it.start }
    }

    fun parseTeams(json: String, slug: String): List<Favourite> {
        val root = JSONObject(json)
        val teams = root.optJSONArray("sports")?.optJSONObject(0)?.optJSONArray("leagues")?.optJSONObject(0)?.optJSONArray("teams") ?: return emptyList()
        return (0 until teams.length()).mapNotNull { i ->
            val t = teams.optJSONObject(i)?.optJSONObject("team") ?: return@mapNotNull null
            Favourite(Sport.FOOTBALL, t.s("id"), t.s("displayName"), t.s("abbreviation"), logoOf(t), slug)
        }
    }

    private fun headerMatch(root: JSONObject, sport: Sport, league: String): Match? {
        val h = root.optJSONObject("header") ?: return null
        val comp = h.optJSONArray("competitions")?.optJSONObject(0) ?: return null
        val comps = comp.optJSONArray("competitors") ?: return null
        val sides = (0 until comps.length()).mapNotNull { comps.optJSONObject(it)?.let(::sideOf) }
        val (a, b) = ordered(sides, sport, comps) ?: return null
        val st = comp.optJSONObject("status")
        val type = st?.optJSONObject("type")
        val state = type?.s("state")?.ifBlank { null } ?: "pre"
        val lgo = h.optJSONObject("league")
        val lname = lgo?.let { it.s("abbreviation").ifBlank { it.s("name") } } ?: ""
        val venue = root.optJSONObject("gameInfo")?.optJSONObject("venue")?.s("fullName") ?: ""
        val status: String
        val detail: String
        if (sport == Sport.FOOTBALL) {
            status = footballStatus(state, type?.s("name") ?: "", type?.s("shortDetail") ?: "", st?.s("displayClock") ?: "")
            detail = ""
        } else {
            status = when (state) { "in" -> type?.s("description")?.ifBlank { "Live" } ?: "Live"; "post" -> type?.s("description") ?: "Result"; else -> "" }
            detail = st?.s("summary") ?: ""
        }
        val title = listOf(h.s("title").ifBlank { comp.s("description") }).filter { it.isNotBlank() }.joinToString()
        return Match(h.s("id"), sport, league, lname, time(comp.s("date")), state, status, detail, title, a, b, venue)
    }

    fun parseFootballSummary(json: String, slug: String): FootballDetails {
        val root = JSONObject(json)
        val m = headerMatch(root, Sport.FOOTBALL, slug) ?: error("No match data")
        val events = ArrayList<KeyEvent>()
        root.optJSONArray("keyEvents")?.let { arr ->
            for (i in 0 until arr.length()) {
                val k = arr.optJSONObject(i) ?: continue
                val type = k.optJSONObject("type")?.s("text") ?: ""
                val scoring = k.optBoolean("scoringPlay")
                val keep = scoring || type.contains("Card", true) || type.contains("Substitution", true) ||
                    type.contains("Penalty", true) || type.contains("Own Goal", true)
                if (!keep) continue
                val tid = k.optJSONObject("team")?.s("id") ?: ""
                val parts = k.optJSONArray("participants")
                val names = (0 until (parts?.length() ?: 0)).mapNotNull { parts?.optJSONObject(it)?.optJSONObject("athlete")?.s("displayName") }
                val text = when {
                    type.contains("Substitution", true) && names.size >= 2 -> "${names[0]} on, ${names[1]} off"
                    scoring && names.size >= 2 && !type.contains("Penalty", true) -> "${names[0]} (assist ${names[1]})"
                    names.isNotEmpty() -> names[0]
                    else -> k.s("shortText")
                }
                val home = when (tid) { m.first.id -> true; m.second.id -> false; else -> null }
                events += KeyEvent(k.optJSONObject("clock")?.s("displayValue") ?: "", type, tid, text, scoring, home)
            }
        }
        val stats = ArrayList<StatLine>()
        val teams = root.optJSONObject("boxscore")?.optJSONArray("teams")
        if (teams != null && teams.length() >= 2) {
            fun statMap(t: JSONObject?): Map<String, String> {
                val a = t?.optJSONArray("statistics") ?: return emptyMap()
                return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.associate { it.s("name") to it.s("displayValue") }
            }
            val t0 = teams.optJSONObject(0); val t1 = teams.optJSONObject(1)
            val firstIsHome = t0?.optJSONObject("team")?.s("id") == m.first.id || t1?.optJSONObject("team")?.s("id") == m.second.id
            val hm = statMap(if (firstIsHome) t0 else t1); val am = statMap(if (firstIsHome) t1 else t0)
            listOf(
                "possessionPct" to "Possession %", "totalShots" to "Shots", "shotsOnTarget" to "Shots on target",
                "wonCorners" to "Corners", "foulsCommitted" to "Fouls", "offsides" to "Offsides",
                "yellowCards" to "Yellow cards", "redCards" to "Red cards", "saves" to "Saves",
                "totalPasses" to "Passes", "accuratePasses" to "Accurate passes"
            ).forEach { (k, label) ->
                val h = hm[k]; val a = am[k]
                if (!h.isNullOrBlank() || !a.isNullOrBlank()) stats += StatLine(label, h ?: "-", a ?: "-")
            }
        }
        val lineups = ArrayList<Lineup>()
        root.optJSONArray("rosters")?.let { rs ->
            val list = (0 until rs.length()).mapNotNull { rs.optJSONObject(it) }
            val sorted = list.sortedBy { if (it.optJSONObject("team")?.s("id") == m.first.id) 0 else 1 }
            for (r in sorted) {
                val roster = r.optJSONArray("roster") ?: continue
                val players = (0 until roster.length()).mapNotNull { roster.optJSONObject(it) }.map { p ->
                    Player(p.s("jersey"), p.optJSONObject("athlete")?.s("displayName") ?: "", p.optJSONObject("position")?.s("abbreviation") ?: "",
                        p.optBoolean("starter"), p.optBoolean("subbedIn"), p.optBoolean("subbedOut"))
                }
                if (players.isNotEmpty()) lineups += Lineup(r.optJSONObject("team")?.s("displayName") ?: "", r.s("formation"), players)
            }
        }
        return FootballDetails(m, events, stats, lineups)
    }

    private fun statsOf(o: JSONObject?): Map<String, String> {
        val cats = o?.optJSONArray("categories") ?: return emptyMap()
        val out = HashMap<String, String>()
        for (i in 0 until cats.length()) {
            val st = cats.optJSONObject(i)?.optJSONArray("stats") ?: continue
            for (j in 0 until st.length()) {
                val s = st.optJSONObject(j) ?: continue
                out[s.s("name")] = s.s("displayValue").ifBlank { s.opt("value")?.toString() ?: "" }
            }
        }
        return out
    }

    fun parseCricketSummary(json: String, league: String): CricketDetails {
        val root = JSONObject(json)
        val m = headerMatch(root, Sport.CRICKET, league) ?: error("No match data")
        val comp = root.optJSONObject("header")?.optJSONArray("competitions")?.optJSONObject(0)
        val comps = comp?.optJSONArray("competitors")
        val session = comp?.optJSONObject("status")?.s("session") ?: ""

        // players per team id
        data class P(val name: String, val captain: Boolean, val keeper: Boolean, val ls: JSONArray?)
        val rosterByTeam = HashMap<String, List<P>>()
        root.optJSONArray("rosters")?.let { rs ->
            for (i in 0 until rs.length()) {
                val r = rs.optJSONObject(i) ?: continue
                val tid = r.optJSONObject("team")?.s("id") ?: continue
                val arr = r.optJSONArray("roster") ?: continue
                rosterByTeam[tid] = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map { p ->
                    P(p.optJSONObject("athlete")?.s("displayName") ?: "", p.optBoolean("captain"), p.opt("keeper") == true, p.optJSONArray("linescores"))
                }
            }
        }
        fun periodStats(p: P, period: Int): Pair<Map<String, String>, JSONObject?>? {
            val ls = p.ls ?: return null
            for (i in 0 until ls.length()) {
                val l = ls.optJSONObject(i) ?: continue
                if (l.optInt("period") != period) continue
                val inner = l.optJSONArray("linescores")?.optJSONObject(0)?.optJSONObject("statistics") ?: l.optJSONObject("statistics")
                return statsOf(inner) to inner?.optJSONObject("batting")
            }
            return null
        }

        data class Raw(val period: Int, val teamId: String, val teamName: String, val runs: Int, val wkts: Int, val overs: String, val note: String, val target: Int, val current: Boolean)
        val raws = ArrayList<Raw>()
        val teamIds = ArrayList<String>()
        if (comps != null) for (i in 0 until comps.length()) {
            val c = comps.optJSONObject(i) ?: continue
            val t = c.optJSONObject("team")
            val tid = t?.s("id") ?: c.s("id")
            teamIds += tid
            val name = t?.s("displayName") ?: ""
            val ls = c.optJSONArray("linescores") ?: continue
            for (j in 0 until ls.length()) {
                val l = ls.optJSONObject(j) ?: continue
                if (!l.optBoolean("isBatting")) continue
                val ov = l.opt("overs")
                val overs = when (ov) { is Number -> fmtOvers(ov.toDouble()); is String -> ov; else -> "" }
                raws += Raw(l.optInt("period"), tid, name, l.optInt("runs"), l.optInt("wickets"), overs, l.s("description"),
                    l.optInt("target"), l.optInt("isCurrent") == 1)
            }
        }
        val innings = raws.sortedBy { it.period }.mapIndexed { idx, r ->
            val batters = rosterByTeam[r.teamId].orEmpty()
            val bat = ArrayList<BatRow>(); val yet = ArrayList<String>()
            for (p in batters) {
                val (st, b) = periodStats(p, r.period) ?: run { yet += p.name; null } ?: continue
                if ((st["batted"] ?: "0") != "1") { yet += p.name + (if (p.captain) " (c)" else ""); continue }
                val outText = b?.optJSONObject("outDetails")?.s("shortText")?.trim().orEmpty()
                val notOut = (st["dismissal"] ?: "0") == "0" || outText.equals("not out", true)
                val tag = (if (p.captain) " (c)" else "") + (if (p.keeper) " †" else "")
                bat += BatRow(p.name + tag, if (notOut) "not out" else outText.ifBlank { "out" }, st["runs"] ?: "0", st["ballsFaced"] ?: "0",
                    st["fours"] ?: "0", st["sixes"] ?: "0", st["strikeRate"] ?: "", b?.optBoolean("active") == true,
                    st["battingPosition"]?.toIntOrNull() ?: 99)
            }
            val bowlTeam = teamIds.firstOrNull { it != r.teamId }
            val bowl = ArrayList<BowlRow>()
            for (p in rosterByTeam[bowlTeam].orEmpty()) {
                val (st, _) = periodStats(p, r.period) ?: continue
                val balls = st["balls"]?.toIntOrNull() ?: 0
                val overs = st["overs"] ?: "0"
                if (balls <= 0 && (overs == "0" || overs.isBlank())) continue
                bowl += BowlRow(p.name, overs, st["maidens"] ?: "0", st["conceded"] ?: "0", st["wickets"] ?: "0", st["economyRate"] ?: "",
                    st["bowlingPosition"]?.toIntOrNull() ?: 99)
            }
            val nth = raws.take(idx + 1).count { it.teamId == r.teamId }
            Innings(idx + 1, r.teamId, r.teamName, r.runs, r.wkts, r.overs, r.note, r.target,
                bat.sortedBy { it.order }, bowl.sortedBy { it.order }, if (bat.isEmpty()) emptyList() else yet,
                r.current).let { if (nth > 1) it.copy(teamName = r.teamName + " (2nd inns)") else it }
        }
        val notes = ArrayList<String>()
        root.optJSONArray("notes")?.let { ns ->
            for (i in 0 until ns.length()) {
                val n = ns.optJSONObject(i) ?: continue
                when (n.s("type")) {
                    "toss" -> notes += "Toss: " + n.s("text").replace(" ,", ",")
                    "matchdays" -> notes += n.s("text")
                    "playerofthematch", "potm" -> notes += "Player of the match: " + n.s("text")
                }
            }
        }
        return CricketDetails(m, innings, notes, session)
    }

    fun fmtOvers(o: Double): String {
        val s = if (o == Math.floor(o)) o.toInt().toString() else "%.1f".format(java.util.Locale.US, o)
        return s
    }

    fun parseStandings(json: String, sport: Sport): List<TableGroup> {
        val root = JSONObject(json)
        val children = root.optJSONArray("children")
        val groups = ArrayList<JSONObject>()
        if (children != null && children.length() > 0) for (i in 0 until children.length()) children.optJSONObject(i)?.let { groups += it }
        else groups += root
        val out = ArrayList<TableGroup>()
        for (g in groups) {
            val entries = g.optJSONObject("standings")?.optJSONArray("entries") ?: continue
            val header = if (sport == Sport.FOOTBALL) listOf("P", "W", "D", "L", "GD", "Pts") else listOf("M", "W", "L", "NR", "NRR", "Pts")
            val keys = if (sport == Sport.FOOTBALL) listOf("gamesPlayed", "wins", "ties", "losses", "pointDifferential", "points")
            else listOf("matchesPlayed", "matchesWon", "matchesLost", "noresult", "netrr", "matchPoints")
            val rows = (0 until entries.length()).mapNotNull { entries.optJSONObject(it) }.mapIndexed { idx, e ->
                val t = e.optJSONObject("team")
                val st = HashMap<String, String>()
                e.optJSONArray("stats")?.let { a -> for (j in 0 until a.length()) a.optJSONObject(j)?.let { st[it.s("name")] = it.s("displayValue") } }
                val note = e.optJSONObject("note")
                val color = note?.s("color")?.trim('#')?.takeIf { it.length == 6 }?.toLongOrNull(16)?.let { it or 0xFF000000 }
                TableRow(st["rank"]?.toIntOrNull()?.takeIf { it > 0 } ?: (idx + 1), t?.s("id") ?: "", t?.s("displayName") ?: "", logoOf(t),
                    keys.map { st[it]?.ifBlank { "-" } ?: "-" }, color, note?.s("description") ?: "")
            }.sortedBy { it.rank }
            if (rows.isNotEmpty()) out += TableGroup(g.s("name").ifBlank { g.s("abbreviation") }, header, rows)
        }
        return out
    }

    /* ---------------- cricket score maths for alerts ---------------- */

    /**
     * Runs and wickets of the innings being played, from a header score like "127 & 190/6 (52.1 ov, target 338)".
     * Wickets are null when the score does not show them (a finished innings shows only runs).
     */
    fun currentInnings(score: String): Pair<Int, Int?>? {
        if (score.isBlank()) return null
        val last = score.substringAfterLast("&").trim()
        val m = Regex("""^(\d+)(?:/(\d+))?""").find(last) ?: return null
        val runs = m.groupValues[1].toIntOrNull() ?: return null
        return runs to m.groupValues[2].toIntOrNull()
    }

    fun inningsCount(score: String): Int = if (score.isBlank()) 0 else score.count { it == '&' } + 1
}
