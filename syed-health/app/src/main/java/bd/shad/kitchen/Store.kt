package bd.shad.kitchen

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * All saved data lives in one JSON file inside the app's private storage (files/data/kitchen.json),
 * and recipe photos in files/photos. Android keeps both when the app is updated, so recipes,
 * the shopping list and past halal checks stay forever. Each save writes a new file first and
 * then swaps it in, and keeps the previous file as a spare.
 */
object Repo {
    private var loaded = false
    private val lock = Any()
    private lateinit var dir: File
    lateinit var photoDir: File; private set
    lateinit var prefs: SharedPreferences; private set

    /** Her own recipes (new ones and edited copies of built-in ones). */
    val mine = mutableStateListOf<Recipe>()
    val favourites = mutableStateListOf<String>()
    /** Built-in recipes she deleted or replaced with an edited copy. */
    val hidden = mutableStateListOf<String>()
    val shopping = mutableStateListOf<ShopItem>()
    val halal = mutableStateListOf<HalalRecord>()
    val timers = mutableStateListOf<KTimer>()
    var timerSeq by mutableIntStateOf(1); private set

    /** Reads the file again after the old app's records came over. */
    fun reload(ctx: Context) { synchronized(lock) { loaded = false; init(ctx) } }

    fun init(ctx: Context) {
        synchronized(lock) {
            if (loaded) return
            val app = ctx.applicationContext
            prefs = app.getSharedPreferences("kitchen_settings", Context.MODE_PRIVATE)
            dir = File(app.filesDir, "kitchen/data").apply { mkdirs() }
            photoDir = File(app.filesDir, "kitchen/photos").apply { mkdirs() }
            val o = readJson(File(dir, "kitchen.json")) ?: readJson(File(dir, "kitchen.json.bak"))
            if (o != null) apply(o)
            loaded = true
        }
    }

    private fun readJson(f: File): JSONObject? = runCatching { if (f.exists()) JSONObject(f.readText()) else null }
        .onFailure { Log.w(TAG, "could not read ${f.name}: ${it.message}") }.getOrNull()

    private fun apply(o: JSONObject, withTimers: Boolean = true) {
        mine.clear(); mine.addAll(o.optJSONArray("recipes").objects().map { Recipe.fromJson(it) }.filter { it.title.isNotBlank() })
        favourites.clear(); favourites.addAll(o.optJSONArray("favourites").strings().distinct())
        hidden.clear(); hidden.addAll(o.optJSONArray("hidden").strings().distinct())
        shopping.clear(); shopping.addAll(o.optJSONArray("shopping").objects().map { ShopItem.fromJson(it) })
        halal.clear(); halal.addAll(o.optJSONArray("halal").objects().map { HalalRecord.fromJson(it) })
        if (withTimers) {
            timers.clear(); timers.addAll(o.optJSONArray("timers").objects().map { KTimer.fromJson(it) }.filter { it.totalMs > 0 })
            timerSeq = maxOf(o.optInt("timerSeq", 1), (timers.maxOfOrNull { it.id } ?: 0) + 1)
        }
    }

    fun toJson(withTimers: Boolean = true): JSONObject = JSONObject().put("app", "SYED Kitchen").put("version", 1)
        .put("recipes", JSONArray().apply { mine.forEach { put(it.toJson()) } })
        .put("favourites", JSONArray(favourites.toList()))
        .put("hidden", JSONArray(hidden.toList()))
        .put("shopping", JSONArray().apply { shopping.forEach { put(it.toJson()) } })
        .put("halal", JSONArray().apply { halal.forEach { put(it.toJson()) } })
        .apply { if (withTimers) put("timers", JSONArray().apply { timers.forEach { put(it.toJson()) } }).put("timerSeq", timerSeq) }

    fun save() {
        synchronized(lock) {
            if (!loaded) return
            val text = toJson().toString()
            val main = File(dir, "kitchen.json"); val tmp = File(dir, "kitchen.json.tmp"); val spare = File(dir, "kitchen.json.bak")
            runCatching {
                tmp.writeText(text)
                if (main.exists()) main.copyTo(spare, overwrite = true)
                if (!tmp.renameTo(main)) { main.writeText(text); tmp.delete() }
            }.onFailure { Log.e(TAG, "save failed", it) }
        }
    }

    /** Text for a backup file (recipes, favourites, shopping list, halal checks; photos are not included). */
    fun backupText(): String = toJson(withTimers = false).toString(1)

    /** Restores from a backup file. Returns false if the file is not a Kitchen backup. */
    fun restore(text: String): Boolean {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return false
        if (o.optString("app") != "SYED Kitchen" && !o.has("recipes")) return false
        // What is here now is kept as a copy first, so a wrong restore can be undone.
        runCatching { File(dir, "before-restore-${System.currentTimeMillis()}.json").writeText(toJson().toString()) }
        synchronized(lock) { apply(o, withTimers = false) }
        save(); return true
    }

    // ---------- recipes ----------

    /** Every recipe to show: her own first, then the built-in ones she hasn't hidden. */
    fun allRecipes(): List<Recipe> {
        val h = hidden.toSet()
        return mine.sortedByDescending { it.updatedAt } + Starters.all.filter { it.id !in h }
    }

    fun recipe(id: String): Recipe? = mine.firstOrNull { it.id == id } ?: Starters.get(id)?.takeIf { it.id !in hidden }
        ?: mine.firstOrNull { it.baseId == id }

    /**
     * Saves a recipe. Editing a built-in recipe saves her copy and hides the original,
     * so the original can come back if she deletes her copy. Returns the saved recipe.
     */
    fun saveRecipe(r: Recipe): Recipe {
        val now = System.currentTimeMillis()
        val saved = if (r.builtIn) {
            val copy = r.copy(id = newId(), builtIn = false, baseId = r.id, createdAt = now, updatedAt = now)
            if (r.id !in hidden) hidden.add(r.id)
            if (r.id in favourites) { favourites.remove(r.id); favourites.add(copy.id) }
            copy
        } else r.copy(createdAt = if (r.createdAt == 0L) now else r.createdAt, updatedAt = now)
        val i = mine.indexOfFirst { it.id == saved.id }
        val old = if (i >= 0) mine[i] else null
        if (i >= 0) mine[i] = saved else mine.add(0, saved)
        if (old?.photo != null && old.photo != saved.photo) deletePhoto(old.photo)
        save()
        return saved
    }

    fun deleteRecipe(r: Recipe) {
        if (r.builtIn) {
            if (r.id !in hidden) hidden.add(r.id)
        } else {
            mine.removeAll { it.id == r.id }
            // Deleting her edited copy brings the original built-in recipe back.
            r.baseId?.let { hidden.remove(it) }
            r.photo?.let { deletePhoto(it) }
        }
        favourites.remove(r.id)
        save()
    }

    /** Built-in recipes she deleted (not the ones she replaced with her own copy). */
    fun deletedStarters(): List<Recipe> {
        val replaced = mine.mapNotNull { it.baseId }.toSet()
        return Starters.all.filter { it.id in hidden && it.id !in replaced }
    }

    fun restoreStarters() {
        val ids = deletedStarters().map { it.id }.toSet()
        hidden.removeAll { it in ids }
        save()
    }

    fun isFavourite(id: String) = id in favourites
    fun toggleFavourite(id: String) {
        if (id in favourites) favourites.remove(id) else favourites.add(id)
        save()
    }

    private fun deletePhoto(name: String) {
        if (mine.any { it.photo == name }) return
        runCatching { File(photoDir, name).delete() }
    }

    // ---------- shopping list ----------

    fun addShopping(lines: List<String>, from: String = "") {
        val now = System.currentTimeMillis()
        val have = shopping.filter { !it.done }.map { it.text.lowercase() }.toMutableSet()
        lines.map { it.trim() }.filter { it.isNotEmpty() }.forEach { t ->
            if (have.add(t.lowercase())) shopping.add(ShopItem(newId(), t, false, from, now))
        }
        save()
    }

    fun toggleShop(id: String) {
        val i = shopping.indexOfFirst { it.id == id }
        if (i >= 0) { shopping[i] = shopping[i].copy(done = !shopping[i].done); save() }
    }

    fun editShop(id: String, text: String) {
        val i = shopping.indexOfFirst { it.id == id }
        if (i >= 0 && text.isNotBlank()) { shopping[i] = shopping[i].copy(text = text.trim()); save() }
    }

    fun removeShop(id: String) { shopping.removeAll { it.id == id }; save() }
    fun clearDone() { shopping.removeAll { it.done }; save() }
    fun clearShopping() { shopping.clear(); save() }

    // ---------- halal history ----------

    fun addHalal(rec: HalalRecord) {
        // The same product checked again replaces the older entry.
        if (rec.barcode.isNotBlank()) halal.removeAll { it.barcode == rec.barcode }
        else halal.removeAll { it.text == rec.text && it.title == rec.title }
        halal.add(0, rec)
        while (halal.size > 300) halal.removeAt(halal.lastIndex)
        save()
    }

    fun removeHalal(id: String) { halal.removeAll { it.id == id }; save() }
    fun clearHalal() { halal.clear(); save() }

    // ---------- timers ----------

    fun nextTimerId(): Int { val id = timerSeq; timerSeq = if (timerSeq >= 9000) 1 else timerSeq + 1; return id }

    fun putTimer(t: KTimer) {
        val i = timers.indexOfFirst { it.id == t.id }
        if (i >= 0) timers[i] = t else timers.add(t)
        save()
    }

    fun removeTimer(id: Int) { timers.removeAll { it.id == id }; save() }
}

/** Small settings, kept in SharedPreferences (also kept across updates). */
object Prefs {
    private val p get() = Repo.prefs
    var theme: Int get() = p.getInt("theme", 0); set(v) = p.edit().putInt("theme", v).apply()
    var onlineLookup: Boolean get() = p.getBoolean("onlineLookup", true); set(v) = p.edit().putBoolean("onlineLookup", v).apply()
    var askedNotify: Boolean get() = p.getBoolean("askedNotify", false); set(v) = p.edit().putBoolean("askedNotify", v).apply()
    var seenHalalNote: Boolean get() = p.getBoolean("seenHalalNote", false); set(v) = p.edit().putBoolean("seenHalalNote", v).apply()
}
