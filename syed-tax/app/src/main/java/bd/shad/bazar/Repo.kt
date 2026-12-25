package bd.shad.bazar

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

const val TAG = "SyedBazar"

/**
 * Everything he saves lives in one JSON file in the app's private storage (files/data/bazar.json).
 * Android keeps this folder when the app is updated, so the data stays for life.
 * Each save writes a new file first and swaps it in, keeping the previous file as a spare.
 * Once a day a dated copy also goes to files/backups (the last 30 are kept).
 */
object Repo {
    private var loaded = false
    private val lock = Any()
    private lateinit var dir: File
    private lateinit var backupDir: File

    val areas = mutableStateListOf<Area>()
    val profiles = mutableStateListOf<Profile>()
    val lists = mutableStateListOf<ShopList>()
    val prices = mutableStateListOf<PriceEntry>()
    var areaId by mutableStateOf("dhaka")
    var profileId by mutableStateOf("home")

    /** Reads the file again after the old app's records came over. */
    fun reload(ctx: Context) { synchronized(lock) { loaded = false; init(ctx) } }

    fun init(ctx: Context) {
        synchronized(lock) {
            if (loaded) return
            dir = File(ctx.applicationContext.filesDir, "bazar/data").apply { mkdirs() }
            backupDir = File(ctx.applicationContext.filesDir, "bazar/backups").apply { mkdirs() }
            val o = readJson(File(dir, "bazar.json")) ?: readJson(File(dir, "bazar.json.bak"))
            if (o != null) apply(o) else { areas.addAll(DEFAULT_AREAS); profiles.addAll(DEFAULT_PROFILES) }
            if (areas.isEmpty()) areas.addAll(DEFAULT_AREAS)
            if (profiles.isEmpty()) profiles.addAll(DEFAULT_PROFILES)
            if (areas.none { it.id == areaId }) areaId = areas.first().id
            if (profiles.none { it.id == profileId }) profileId = profiles.first().id
            loaded = true
        }
    }

    private fun readJson(f: File): JSONObject? = runCatching { if (f.exists()) JSONObject(f.readText()) else null }
        .onFailure { Log.w(TAG, "could not read ${f.name}: ${it.message}") }.getOrNull()

    private fun <T> arr(o: JSONObject, key: String, f: (JSONObject) -> T): List<T> =
        o.optJSONArray(key)?.let { a -> (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { runCatching { f(it) }.getOrNull() } } } ?: emptyList()

    private fun apply(o: JSONObject) {
        areas.clear(); areas.addAll(arr(o, "areas", Area::fromJson))
        profiles.clear(); profiles.addAll(arr(o, "profiles", Profile::fromJson))
        lists.clear(); lists.addAll(arr(o, "lists", ShopList::fromJson))
        prices.clear(); prices.addAll(arr(o, "prices", PriceEntry::fromJson))
        areaId = o.optString("area", areaId); profileId = o.optString("profile", profileId)
        Lang.bangla = o.optBoolean("bangla", true)
    }

    fun toJson(): JSONObject = JSONObject().put("app", "SYED Bazar").put("version", 1).put("saved", System.currentTimeMillis())
        .put("bangla", Lang.bangla).put("area", areaId).put("profile", profileId)
        .put("areas", JSONArray().apply { areas.forEach { put(it.toJson()) } })
        .put("profiles", JSONArray().apply { profiles.forEach { put(it.toJson()) } })
        .put("lists", JSONArray().apply { lists.forEach { put(it.toJson()) } })
        .put("prices", JSONArray().apply { prices.forEach { put(it.toJson()) } })

    fun save() {
        synchronized(lock) {
            if (!loaded) return
            val text = toJson().toString()
            val main = File(dir, "bazar.json"); val tmp = File(dir, "bazar.json.tmp"); val spare = File(dir, "bazar.json.bak")
            tmp.writeText(text)
            if (main.exists()) main.copyTo(spare, overwrite = true)
            if (!tmp.renameTo(main)) { main.writeText(text); tmp.delete() }
            runCatching {
                File(backupDir, "bazar-" + Clock.today() + ".json").writeText(text)
                backupDir.listFiles { f -> f.name.startsWith("bazar-") }?.sortedByDescending { it.name }?.drop(30)?.forEach { it.delete() }
            }
        }
    }

    fun localCopies(): List<File> = backupDir.listFiles { f -> f.name.startsWith("bazar-") }?.sortedByDescending { it.name } ?: emptyList()

    /** Restores a backup. Returns a message, or null if the file isn't a Bazar backup. What is there now is kept as a copy first. */
    fun restore(text: String): String? {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return null
        if (o.optString("app") != "SYED Bazar" || !o.has("lists")) return null
        synchronized(lock) {
            runCatching { File(backupDir, "before-restore-${System.currentTimeMillis()}.json").writeText(toJson().toString()) }
            apply(o)
        }
        save()
        return t("${digits(lists.size.toString())}টা লিস্ট ফিরে এসেছে।", "Restored ${lists.size} lists.")
    }

    // ---------- areas and profiles ----------
    fun area(id: String?): Area? = areas.firstOrNull { it.id == id }
    fun profile(id: String?): Profile? = profiles.firstOrNull { it.id == id }
    val currentArea: Area get() = area(areaId) ?: areas.first()

    fun selectArea(id: String) { areaId = id; save() }
    fun selectProfile(id: String) { profileId = id; save() }
    fun setBangla(b: Boolean) { Lang.bangla = b; save() }

    fun upsertArea(a: Area) { val i = areas.indexOfFirst { it.id == a.id }; if (i >= 0) areas[i] = a else areas.add(a); save() }
    fun deleteArea(id: String) {
        if (areas.size <= 1) return
        areas.removeAll { it.id == id }
        if (areaId == id) areaId = areas.first().id
        save()
    }
    fun upsertProfile(p: Profile) { val i = profiles.indexOfFirst { it.id == p.id }; if (i >= 0) profiles[i] = p else profiles.add(p); save() }
    /** A profile with lists can't be removed, so no spending history is ever lost. */
    fun canDeleteProfile(id: String) = profiles.size > 1 && lists.none { it.profileId == id && it.status != "draft" }
    fun deleteProfile(id: String) {
        if (!canDeleteProfile(id)) return
        lists.removeAll { it.profileId == id && it.status != "draft" }
        profiles.removeAll { it.id == id }
        if (profileId == id) profileId = profiles.first().id
        // The cart is never deleted with a profile; it moves to another one.
        lists.indexOfFirst { it.status == "draft" && it.profileId == id }.takeIf { it >= 0 }?.let { lists[it] = lists[it].copy(profileId = profileId) }
        save()
    }

    // ---------- the cart (one draft list) ----------
    val cart: ShopList
        get() = lists.firstOrNull { it.status == "draft" } ?: ShopList(profileId = profileId, areaId = areaId, date = Clock.today()).also { lists.add(it) }

    fun cartQty(itemId: String): Double = cart.items.firstOrNull { it.itemId == itemId }?.qty ?: 0.0

    fun addToCart(item: Item, qty: Double = 1.0) {
        val c = cart
        val ex = c.items.firstOrNull { it.itemId == item.id }
        val items = if (ex != null) c.items.map { if (it.id == ex.id) it.copy(qty = it.qty + qty) else it }
                    else c.items + ListItem(itemId = item.id, unit = item.unit, qty = qty)
        upsertList(c.copy(items = items))
    }

    /** Sets how much of an item is in the cart, adding it if it isn't there yet. */
    fun putCart(item: Item, qty: Double) {
        if (cart.items.any { it.itemId == item.id }) setCartQty(item.id, qty) else if (qty > 0) addToCart(item, qty)
    }

    fun setCartQty(itemId: String, qty: Double) {
        val c = cart
        val items = if (qty <= 0) c.items.filterNot { it.itemId == itemId } else c.items.map { if (it.itemId == itemId) it.copy(qty = qty) else it }
        upsertList(c.copy(items = items))
    }

    /** Saves the cart as a list for its date and starts an empty cart. */
    fun saveCart(profileId: String, areaId: String, date: LocalDate, title: String): ShopList? {
        val c = cart
        if (c.items.isEmpty()) return null
        val saved = c.copy(profileId = profileId, areaId = areaId, date = date, title = title.trim(), status = "planned", created = System.currentTimeMillis())
        upsertList(saved)
        return saved
    }

    // ---------- lists ----------
    fun list(id: String?): ShopList? = lists.firstOrNull { it.id == id }
    fun upsertList(l: ShopList) { val i = lists.indexOfFirst { it.id == l.id }; if (i >= 0) lists[i] = l else lists.add(l); save() }
    fun deleteList(id: String) {
        prices.removeAll { p -> p.fromList && p.id.startsWith("$id:") }
        lists.removeAll { it.id == id }; save()
    }

    /** Marks a line bought with what he paid. The price per unit also goes into his own price book for that area. */
    fun markBought(listId: String, lineId: String, paid: Double?, qty: Double) {
        val l = list(listId) ?: return
        val line = l.items.firstOrNull { it.id == lineId } ?: return
        val nl = line.copy(bought = true, paid = paid, qty = qty)
        val pid = "$listId:$lineId"
        prices.removeAll { it.id == pid }
        if (paid != null && paid > 0 && qty > 0 && nl.itemId != null) {
            prices.add(PriceEntry(pid, nl.itemId, l.areaId, paid / qty, l.date, fromList = true))
        }
        upsertList(l.copy(items = l.items.map { if (it.id == lineId) nl else it }))
    }

    fun unmark(listId: String, lineId: String) {
        val l = list(listId) ?: return
        prices.removeAll { it.id == "$listId:$lineId" }
        upsertList(l.copy(items = l.items.map { if (it.id == lineId) it.copy(bought = false, paid = null) else it }))
    }

    /** Sets how much of a catalogue item a saved list has: adds it, changes the amount, or removes it at 0. */
    fun putInList(listId: String, item: Item, qty: Double) {
        val l = list(listId) ?: return
        val ex = l.items.firstOrNull { it.itemId == item.id && !it.bought }
        if (ex != null && qty <= 0) { removeLine(listId, ex.id); return }
        val items = when {
            ex != null -> l.items.map { if (it.id == ex.id) it.copy(qty = qty) else it }
            qty > 0 -> l.items + ListItem(itemId = item.id, unit = item.unit, qty = qty)
            else -> return
        }
        upsertList(l.copy(items = items))
    }

    /** Something not in the catalogue, typed by hand (a chair, a gift). */
    fun addFreeLine(listId: String?, text: String, unit: String, qty: Double) {
        if (text.isBlank() || qty <= 0) return
        val l = if (listId == null) cart else list(listId) ?: return
        upsertList(l.copy(items = l.items + ListItem(text = text.trim(), unit = unit, qty = qty)))
    }

    fun setLineQty(listId: String, lineId: String, qty: Double) {
        val l = list(listId) ?: return
        if (qty <= 0) { removeLine(listId, lineId); return }
        upsertList(l.copy(items = l.items.map { if (it.id == lineId) it.copy(qty = qty) else it }))
    }

    fun removeLine(listId: String, lineId: String) {
        val l = list(listId) ?: return
        prices.removeAll { it.id == "$listId:$lineId" }
        upsertList(l.copy(items = l.items.filterNot { it.id == lineId }))
    }

    /** After a list's area or date changes, the prices it taught move with it. */
    fun retagListPrices(listId: String) {
        val l = list(listId) ?: return
        var changed = false
        for (i in prices.indices) {
            val p = prices[i]
            if (p.fromList && p.id.startsWith("$listId:") && (p.areaId != l.areaId || p.date != l.date)) { prices[i] = p.copy(areaId = l.areaId, date = l.date); changed = true }
        }
        if (changed) save()
    }

    /** Empties the cart. */
    fun clearCart() { val c = cart; upsertList(c.copy(items = emptyList())) }

    fun finish(listId: String) { list(listId)?.let { upsertList(it.copy(status = "done", done = System.currentTimeMillis())) } }
    fun reopen(listId: String) { list(listId)?.let { upsertList(it.copy(status = "planned", done = 0)) } }

    /** Copies a list (for example last week's bazar) into the cart. */
    fun copyToCart(listId: String) {
        val l = list(listId) ?: return
        val c = cart
        val merged = c.items.toMutableList()
        l.items.forEach { li ->
            val i = merged.indexOfFirst { (li.itemId != null && it.itemId == li.itemId) || (li.itemId == null && it.itemId == null && it.text == li.text) }
            if (i >= 0) merged[i] = merged[i].copy(qty = merged[i].qty + li.qty)
            else merged.add(li.copy(id = newId(), bought = false, paid = null))
        }
        upsertList(c.copy(items = merged))
    }

    // ---------- his own prices ----------
    fun addPrice(e: PriceEntry) { prices.add(e); save() }
    fun deletePrice(id: String) { prices.removeAll { it.id == id }; save() }
    fun pricesFor(itemId: String, areaId: String? = null): List<PriceEntry> =
        prices.filter { it.itemId == itemId && (areaId == null || it.areaId == areaId) }.sortedByDescending { it.date }
}
