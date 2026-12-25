package bd.shad.sports

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject

/**
 * Favourite teams and settings. Kept in the app's own storage, which Android keeps when the app
 * is updated over itself (same signing key), so favourites stay forever.
 */
object Store {
    private lateinit var prefs: SharedPreferences
    val favourites = mutableStateListOf<Favourite>()
    val theme = mutableStateOf(0) // 0 system, 1 light, 2 dark

    val alertStart = mutableStateOf(true)
    val alertGoals = mutableStateOf(true)
    val alertWickets = mutableStateOf(true)
    val alertResult = mutableStateOf(true)
    val liveBar = mutableStateOf(true)
    val womenAndYouth = mutableStateOf(false)

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.applicationContext.getSharedPreferences("sports", Context.MODE_PRIVATE)
        Net.appContext = ctx.applicationContext
        favourites.clear()
        val raw = prefs.getString("favourites", null)
        if (raw == null) {
            // First run: Bangladesh cricket is picked for you.
            favourites += Favourite(Sport.CRICKET, "25", "Bangladesh", "BAN", cricketLogo("25"))
            saveFavourites()
        } else {
            runCatching {
                val a = JSONArray(raw)
                for (i in 0 until a.length()) a.optJSONObject(i)?.let { o ->
                    favourites += Favourite(Sport.of(o.optString("sport")), o.optString("id"), o.optString("name"),
                        o.optString("abbr"), o.optString("logo"), o.optString("league"))
                }
            }
        }
        theme.value = prefs.getInt("theme", 0)
        alertStart.value = prefs.getBoolean("a_start", true)
        alertGoals.value = prefs.getBoolean("a_goals", true)
        alertWickets.value = prefs.getBoolean("a_wkts", true)
        alertResult.value = prefs.getBoolean("a_result", true)
        liveBar.value = prefs.getBoolean("a_bar", true)
        womenAndYouth.value = prefs.getBoolean("women_youth", false)
    }

    private fun saveFavourites() {
        val a = JSONArray()
        favourites.forEach { f ->
            a.put(JSONObject().put("sport", f.sport.key).put("id", f.id).put("name", f.name).put("abbr", f.abbr)
                .put("logo", f.logo).put("league", f.league))
        }
        prefs.edit().putString("favourites", a.toString()).apply()
    }

    fun isFavourite(sport: Sport, id: String, name: String): Boolean =
        favourites.any { it.sport == sport && sameTeam(it.id, it.name, id, name) }

    fun toggle(f: Favourite) {
        val existing = favourites.firstOrNull { it.sport == f.sport && sameTeam(it.id, it.name, f.id, f.name) }
        if (existing != null) favourites.remove(existing) else favourites += f
        saveFavourites()
    }

    fun move(from: Int, to: Int) {
        if (from !in favourites.indices || to !in favourites.indices) return
        val f = favourites.removeAt(from); favourites.add(to, f); saveFavourites()
    }

    fun setBool(key: String, v: Boolean) {
        when (key) {
            "a_start" -> alertStart.value = v
            "a_goals" -> alertGoals.value = v
            "a_wkts" -> alertWickets.value = v
            "a_result" -> alertResult.value = v
            "a_bar" -> liveBar.value = v
            "women_youth" -> womenAndYouth.value = v
        }
        prefs.edit().putBoolean(key, v).apply()
    }

    fun setTheme(v: Int) { theme.value = v; prefs.edit().putInt("theme", v).apply() }

    /* ----- small key/value store used by the live tracker ----- */

    fun getBool(key: String): Boolean = prefs.getBoolean(key, false)
    fun getString(key: String): String? = prefs.getString(key, null)
    fun putString(key: String, v: String?) { prefs.edit().apply { if (v == null) remove(key) else putString(key, v) }.apply() }

    var onboarded: Boolean
        get() = prefs.getBoolean("onboarded", false)
        set(v) { prefs.edit().putBoolean("onboarded", v).apply() }

    /** Picked favourite cricket team matches by name and id. Women's and youth sides only when switched on. */
    fun favouriteFor(m: Match): Favourite? = favourites.toList().firstOrNull { f ->
        f.sport == m.sport && m.sides.any { s -> f.matches(s) || (womenAndYouth.value && s.name.startsWith(f.name + " ", true)) }
    }

    fun follows(m: Match): Boolean = favouriteFor(m) != null
}
