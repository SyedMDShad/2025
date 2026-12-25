package bd.shad.sports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks the ESPN readers against real answers saved from ESPN in December 2026. */
class ParseTest {
    private fun res(name: String): String =
        javaClass.classLoader!!.getResourceAsStream(name)!!.bufferedReader().use { it.readText() }

    @Test fun cricketHeaderDay() {
        val groups = Espn.parseHeader(res("cri_hdr_d2.json"), Sport.CRICKET)
        assertTrue(groups.size > 5)
        val all = groups.flatMap { it.matches }
        val ban = all.first { it.id == "1525667" }
        assertTrue(ban.finished)
        assertTrue(ban.sides.any { it.id == "25" && it.name == "Bangladesh" })
        assertTrue(ban.detail.contains("won"))
        assertEquals("24484", ban.league)
        all.forEach { assertTrue(it.first.name.isNotBlank() && it.second.name.isNotBlank()) }
    }

    @Test fun cricketHeaderNow() {
        val all = Espn.parseHeader(res("cri_hdr_now.json"), Sport.CRICKET).flatMap { it.matches }
        assertTrue(all.isNotEmpty())
        assertTrue(all.any { it.live })
    }

    @Test fun footballHeaderNow() {
        val groups = Espn.parseHeader(res("soc_hdr_now.json"), Sport.FOOTBALL)
        assertTrue(groups.isNotEmpty())
        groups.forEach { g -> assertTrue(g.id.isNotBlank()); g.matches.forEach { assertTrue(it.first.name.isNotBlank()) } }
    }

    @Test fun footballScoreboard() {
        val ms = Espn.parseScoreboard(res("soc_day.json"), "eng.1")
        assertTrue(ms.isNotEmpty())
        val done = ms.first { it.finished }
        assertNotNull(done.first.score.toIntOrNull())
        assertEquals("FT", done.status)
        assertTrue(done.first.home)
    }

    @Test fun footballSummaryPost() {
        val d = Espn.parseFootballSummary(res("soc_sum_post.json"), "eng.1")
        assertTrue(d.match.finished)
        assertTrue(d.stats.any { it.label == "Possession %" })
        assertEquals(2, d.lineups.size)
        assertTrue(d.lineups.all { lu -> lu.players.count { it.starter } == 11 })
        val goals = d.events.count { it.scoring }
        val score = (d.match.first.score.toIntOrNull() ?: 0) + (d.match.second.score.toIntOrNull() ?: 0)
        assertEquals(score, goals)
    }

    @Test fun footballSummaryLive() {
        val d = Espn.parseFootballSummary(res("soc_sum_live.json"), "eng.league_cup")
        assertTrue(d.match.first.name.isNotBlank())
    }

    @Test fun cricketSummaryT20() {
        val d = Espn.parseCricketSummary(res("cri_sum_test.json"), "24484")
        assertEquals(2, d.innings.size)
        val ban = d.innings[0]
        assertEquals("25", ban.teamId)
        assertEquals(208, ban.runs)
        assertEquals(4, ban.wickets)
        assertTrue(ban.batting.size >= 4)
        assertTrue(ban.batting.any { it.name.startsWith("Tanzid Hasan") && it.runs.toInt() >= 100 })
        // Runs off the bat can never be more than the total.
        assertTrue(ban.batting.sumOf { it.runs.toInt() } <= ban.runs)
        assertTrue(ban.bowling.isNotEmpty())
        val sa = d.innings[1]
        assertEquals("3", sa.teamId)
        assertEquals(214, sa.runs)
        assertTrue(d.notes.any { it.startsWith("Toss:") })
    }

    @Test fun cricketSummaryWomenAndLive() {
        val w = Espn.parseCricketSummary(res("cri_sum_t20w.json"), "24465")
        assertEquals(2, w.innings.size)
        assertTrue(w.innings.all { it.batting.isNotEmpty() && it.bowling.isNotEmpty() })
        val live = Espn.parseCricketSummary(res("cri_sum_live.json"), "8828")
        assertTrue(live.match.live)
        assertEquals(3, live.innings.size)
        assertEquals("127", live.innings[1].total)
        assertTrue(live.innings[2].teamName.contains("2nd"))
    }

    @Test fun standings() {
        val esp = Espn.parseStandings(res("soc_std_esp.json"), Sport.FOOTBALL)
        assertEquals(20, esp.sumOf { it.rows.size })
        assertEquals(1, esp[0].rows[0].rank)
        assertTrue(esp[0].header.isNotEmpty())
        assertTrue(Espn.parseStandings(res("soc_std_ucl.json"), Sport.FOOTBALL).sumOf { it.rows.size } >= 30)
        assertTrue(Espn.parseStandings(res("cri_std_bbl.json"), Sport.CRICKET).sumOf { it.rows.size } >= 8)
        Espn.parseStandings(res("cri_std_test.json"), Sport.CRICKET) // a series with no table must not crash
    }

    @Test fun schedulesAndTeams() {
        val arg = Espn.parseSchedule(res("soc_team_arg_all.json"))
        assertTrue(arg.isNotEmpty())
        assertTrue(arg.all { it.sides.any { s -> s.id == "202" } })
        assertTrue(arg.any { it.league != "all" })
        assertTrue(Espn.parseSchedule(res("soc_team_bar_fix.json")).isNotEmpty())
        val teams = Espn.parseTeams(res("soc_teams_fifa.json"), "fifa.world")
        assertTrue(teams.size >= 32)
        assertTrue(teams.any { it.name == "Argentina" })
    }

    @Test fun cricketScoreMaths() {
        assertEquals(190 to 6, Espn.currentInnings("127 & 190/6 (52.1 ov, target 338)"))
        assertEquals(214 to 3, Espn.currentInnings("214/3 (19.3/20 ov, target 209)"))
        assertEquals(261 to null, Espn.currentInnings("147 & 261 (83.1 ov)"))
        assertNull(Espn.currentInnings(""))
        assertEquals(2, Espn.inningsCount("147 & 261 (83.1 ov)"))
        assertEquals(1, Espn.inningsCount("208/4"))
        assertEquals("19.3", Espn.fmtOvers(19.3))
        assertEquals("20", Espn.fmtOvers(20.0))
    }

    private fun side(id: String, name: String, score: String) = Side(id, name, name.take(3).uppercase(), "", score, false, false)
    private fun match(sport: Sport, state: String, a: String, b: String, start: Long = 0L) =
        Match("1", sport, "x", "Test League", start, state, if (state == "in") "45'" else "", "", "", side("1", "Home", a), side("2", "Away", b))

    @Test fun alerts() {
        val now = System.currentTimeMillis()
        // Kick-off
        val started = Alerts.changes(Alerts.Snap("pre", "", ""), match(Sport.FOOTBALL, "in", "0", "0", now), now)
        assertTrue(started.any { it.first == "Match started" })
        // Goal
        val goal = Alerts.changes(Alerts.Snap("in", "0", "0"), match(Sport.FOOTBALL, "in", "0", "1"), now)
        assertTrue(goal.any { it.first == "GOAL! Away" && it.second.contains("0 - 1") })
        // No change, no alert
        assertTrue(Alerts.changes(Alerts.Snap("in", "1", "1"), match(Sport.FOOTBALL, "in", "1", "1"), now).isEmpty())
        // Wicket
        val w = Alerts.changes(Alerts.Snap("in", "120/3 (20 ov)", ""), match(Sport.CRICKET, "in", "124/4 (21 ov)", ""), now)
        assertTrue(w.any { it.first == "WICKET! Home" })
        // New innings is not a wicket
        assertTrue(Alerts.changes(Alerts.Snap("in", "", "300/9"), match(Sport.CRICKET, "in", "0/1", "310"), now).none { it.first == "WICKET! Home" })
        // All out
        assertTrue(Alerts.changes(Alerts.Snap("in", "250/9", ""), match(Sport.CRICKET, "in", "261", ""), now).any { it.first.contains("all out") })
        // Result
        assertTrue(Alerts.changes(Alerts.Snap("in", "2", "1"), match(Sport.FOOTBALL, "post", "2", "1"), now).any { it.first.startsWith("Result") })
        // An old match seen for the first time does not ring
        assertTrue(Alerts.changes(null, match(Sport.FOOTBALL, "post", "2", "1"), now).isEmpty())
    }

    @Test fun distinctKeepsMostAdvanced() {
        val pre = match(Sport.CRICKET, "pre", "", "")
        val live = match(Sport.CRICKET, "in", "10/0", "")
        val list = Feed.distinct(listOf(pre, live, pre))
        assertEquals(1, list.size)
        assertEquals("in", list[0].state)
        assertFalse(list[0].upcoming)
    }

    @Test fun sameNameOtherTeamIsNotFavourite() {
        val fav = Favourite(Sport.FOOTBALL, "83", "Barcelona", "BAR", "")
        assertTrue(fav.matches(Side("83", "Barcelona", "BAR", "", "", false, true)))
        assertFalse(fav.matches(Side("21869", "Barcelona", "BAR", "", "", false, true)))
        assertTrue(Favourite(Sport.CRICKET, "", "Bangladesh", "BAN", "").matches(Side("25", "Bangladesh", "BAN", "", "", false, true)))
    }
}
