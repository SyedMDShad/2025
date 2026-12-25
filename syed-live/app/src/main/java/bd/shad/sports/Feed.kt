package bd.shad.sports

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** What the Home page shows for one favourite team. */
data class TeamFeed(val fav: Favourite, val live: List<Match>, val next: List<Match>, val last: List<Match>)

object Feed {
    private val rank = mapOf("in" to 3, "post" to 2, "pre" to 1)

    /** Keep one copy of each match, the copy with the most advanced state. */
    fun distinct(list: List<Match>): List<Match> =
        list.groupBy { it.sport.key + it.id }.values.map { same -> same.maxBy { rank[it.state] ?: 0 } }

    /** All cricket matches from [from] to [to] days around today. Many days load at once. */
    suspend fun cricketRange(from: Int, to: Int, fresh: Boolean = false): Pair<List<Match>, Boolean> = coroutineScope {
        val today = LocalDate.now()
        val jobs = (from..to).map { off ->
            async(Dispatchers.IO) { runCatching { Espn.day(Sport.CRICKET, today.plusDays(off.toLong()), fresh && off == 0) }.getOrNull() }
        }
        val res = jobs.awaitAll()
        val stale = res.any { it == null || it.second }
        distinct(res.filterNotNull().flatMap { r -> r.first.flatMap { it.matches } }) to stale
    }

    /** Matches of football favourites, from each team's own schedule, plus today's live state. */
    private suspend fun footballFor(favs: List<Favourite>, fresh: Boolean): Pair<List<Match>, Boolean> = coroutineScope {
        if (favs.isEmpty()) return@coroutineScope emptyList<Match>() to false
        val today = async(Dispatchers.IO) { runCatching { Espn.day(Sport.FOOTBALL, LocalDate.now(), fresh) }.getOrNull() }
        val jobs = favs.flatMap { f ->
            listOf(
                async(Dispatchers.IO) { runCatching { Espn.teamSchedule(f.id, false) }.getOrNull() },
                async(Dispatchers.IO) { runCatching { Espn.teamSchedule(f.id, true) }.getOrNull() }
            )
        }
        val lists = jobs.awaitAll()
        val t = today.await()
        val all = lists.filterNotNull().flatten() + (t?.first?.flatMap { it.matches } ?: emptyList())
        distinct(all) to (t == null || t.second || lists.any { it == null })
    }

    suspend fun load(fresh: Boolean = false): Pair<List<TeamFeed>, Boolean> = withContext(Dispatchers.IO) {
        val favs = Store.favourites.toList()
        val cricketFavs = favs.filter { it.sport == Sport.CRICKET }
        val footballFavs = favs.filter { it.sport == Sport.FOOTBALL }
        coroutineScope {
            val c = async { if (cricketFavs.isEmpty()) emptyList<Match>() to false else cricketRange(-4, 12, fresh) }
            val f = async { footballFor(footballFavs, fresh) }
            val (cm, cs) = c.await()
            val (fm, fs) = f.await()
            val all = cm + fm
            favs.map { fav -> build(fav, all.filter { m -> m.sport == fav.sport && m.sides.any { s -> fav.matches(s) || (Store.womenAndYouth.value && s.name.startsWith(fav.name + " ", true)) } }) } to (cs || fs)
        }
    }

    fun build(fav: Favourite, ms: List<Match>): TeamFeed {
        val now = System.currentTimeMillis()
        val live = ms.filter { it.live }.sortedBy { it.start }
        // A "pre" match whose start passed long ago and never started is dropped (postponed).
        val next = ms.filter { it.upcoming && it.start > now - 6 * 3600_000L }.sortedBy { it.start }.take(3)
        val last = ms.filter { it.finished }.sortedByDescending { it.start }.take(3)
        return TeamFeed(fav, live, next, last)
    }
}
