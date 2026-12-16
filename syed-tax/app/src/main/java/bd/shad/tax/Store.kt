package bd.shad.tax

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class SavedCalc(val id: String, val input: TaxInput, val savedAt: Long)

/**
 * Everything is kept in one JSON file in the app's private storage (files/data/tax.json).
 * Android keeps this folder when the app is updated, so saved calculations and edited rates stay forever.
 * Each save writes a new file first and swaps it in, and keeps the previous file as a spare.
 */
object Repo {
    private const val TAG = "SyedTax"
    private val lock = Any()
    private var loaded = false
    private lateinit var dir: File
    lateinit var prefs: SharedPreferences; private set

    var draft by mutableStateOf(TaxInput()); private set
    var editingId by mutableStateOf<String?>(null); private set
    val saved = mutableStateListOf<SavedCalc>()
    val overrides = mutableStateMapOf<String, RateTable>()

    var theme: Int
        get() = prefs.getInt("theme", 0)
        set(v) = prefs.edit().putInt("theme", v).apply()

    fun init(ctx: Context) {
        synchronized(lock) {
            if (loaded) return
            prefs = ctx.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
            dir = File(ctx.applicationContext.filesDir, "data").apply { mkdirs() }
            val o = read(File(dir, "tax.json")) ?: read(File(dir, "tax.json.bak"))
            if (o != null) runCatching { load(o) }.onFailure { Log.e(TAG, "load failed", it) }
            loaded = true
            Log.i(TAG, "loaded ${saved.size} saved, ${overrides.size} edited years")
        }
    }

    private fun read(f: File): JSONObject? = try { if (f.exists()) JSONObject(f.readText()) else null } catch (e: Exception) { null }

    private fun load(o: JSONObject) {
        o.optJSONObject("draft")?.let { draft = inputFrom(it) }
        editingId = o.optString("editingId").ifBlank { null }
        saved.clear()
        o.optJSONArray("saved")?.let { a ->
            for (i in 0 until a.length()) {
                val s = a.optJSONObject(i) ?: continue
                saved.add(SavedCalc(s.optString("id"), inputFrom(s.optJSONObject("input") ?: JSONObject()), s.optLong("savedAt")))
            }
        }
        overrides.clear()
        o.optJSONArray("tables")?.let { a ->
            for (i in 0 until a.length()) {
                val t = a.optJSONObject(i)?.let { tableFrom(it) } ?: continue
                overrides[t.ay] = t
            }
        }
        if (editingId != null && saved.none { it.id == editingId }) editingId = null
    }

    private fun persist() {
        synchronized(lock) {
            val o = JSONObject()
            o.put("version", 1)
            o.put("draft", inputJson(draft))
            o.put("editingId", editingId ?: "")
            o.put("saved", JSONArray().apply { saved.forEach { s -> put(JSONObject().put("id", s.id).put("savedAt", s.savedAt).put("input", inputJson(s.input))) } })
            o.put("tables", JSONArray().apply { overrides.values.forEach { put(tableJson(it)) } })
            val main = File(dir, "tax.json"); val tmp = File(dir, "tax.json.tmp"); val bak = File(dir, "tax.json.bak")
            try {
                tmp.writeText(o.toString())
                if (main.exists()) main.copyTo(bak, overwrite = true)
                if (!tmp.renameTo(main)) { main.writeText(o.toString()); tmp.delete() }
            } catch (e: Exception) { Log.e(TAG, "save failed", e) }
        }
    }

    // ---- Years and rates ----

    fun tables(): List<RateTable> {
        val m = LinkedHashMap<String, RateTable>()
        BuiltIn.tables.forEach { m[it.ay] = it }
        overrides.forEach { (k, v) -> m[k] = v }
        return m.values.sortedBy { it.startYear }
    }

    fun table(ay: String): RateTable = overrides[ay] ?: BuiltIn.get(ay) ?: BuiltIn.get(BuiltIn.DEFAULT_AY)!!

    fun saveTable(t: RateTable) {
        val builtIn = BuiltIn.get(t.ay)
        overrides[t.ay] = t.copy(edited = builtIn != null, custom = builtIn == null)
        persist()
    }

    fun resetTable(ay: String) { overrides.remove(ay); persist() }

    fun deleteYear(ay: String) {
        if (BuiltIn.get(ay) != null) return
        overrides.remove(ay)
        if (draft.ay == ay) draft = draft.copy(ay = BuiltIn.DEFAULT_AY)
        persist()
    }

    // ---- Calculations ----

    fun updateDraft(i: TaxInput) { draft = i; persist() }

    fun newDraft() {
        draft = TaxInput(ay = draft.ay, category = draft.category, area = draft.area, filing = draft.filing)
        editingId = null
        persist()
    }

    /** Saves the calculation on screen. Updates the saved copy if it was opened from the list. */
    fun saveDraft(): SavedCalc {
        val now = System.currentTimeMillis()
        val title = draft.title.ifBlank { "Tax " + draft.ay + " (" + Fmt.day(now) + ")" }
        draft = draft.copy(title = title)
        val id = editingId
        val idx = saved.indexOfFirst { it.id == id }
        val s: SavedCalc
        if (id != null && idx >= 0) {
            s = SavedCalc(id, draft, now); saved[idx] = s
        } else {
            s = SavedCalc(UUID.randomUUID().toString(), draft, now); saved.add(0, s); editingId = s.id
        }
        persist()
        return s
    }

    fun open(id: String) {
        val s = saved.firstOrNull { it.id == id } ?: return
        draft = s.input; editingId = s.id; persist()
    }

    fun duplicate(id: String) {
        val s = saved.firstOrNull { it.id == id } ?: return
        saved.add(0, SavedCalc(UUID.randomUUID().toString(), s.input.copy(title = s.input.title + " (copy)"), System.currentTimeMillis()))
        persist()
    }

    fun delete(id: String) {
        saved.removeAll { it.id == id }
        if (editingId == id) editingId = null
        persist()
    }

    // ---- Backup file ----

    fun exportJson(): String = synchronized(lock) {
        JSONObject().put("app", "SYED Tax").put("version", 1)
            .put("saved", JSONArray().apply { saved.forEach { s -> put(JSONObject().put("id", s.id).put("savedAt", s.savedAt).put("input", inputJson(s.input))) } })
            .put("tables", JSONArray().apply { overrides.values.forEach { put(tableJson(it)) } })
            .toString(2)
    }

    /** Adds the calculations and edited rates from a backup file. Nothing already here is removed. */
    fun restore(text: String): Int? = runCatching {
        val o = JSONObject(text)
        if (o.optString("app") != "SYED Tax") return null
        var added = 0
        o.optJSONArray("saved")?.let { a ->
            for (i in 0 until a.length()) {
                val s = a.optJSONObject(i) ?: continue
                val id = s.optString("id").ifBlank { UUID.randomUUID().toString() }
                if (saved.any { it.id == id }) continue
                saved.add(SavedCalc(id, inputFrom(s.optJSONObject("input") ?: JSONObject()), s.optLong("savedAt")))
                added++
            }
        }
        o.optJSONArray("tables")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { tableFrom(it) }?.let { overrides[it.ay] = it } }
        saved.sortByDescending { it.savedAt }
        persist()
        added
    }.getOrNull()

    // ---- JSON ----

    private fun inputJson(i: TaxInput) = JSONObject()
        .put("title", i.title).put("ay", i.ay).put("category", i.category.name).put("disabledChildren", i.disabledChildren)
        .put("area", i.area).put("firstTime", i.firstTime)
        .put("salary", i.salary).put("business", i.business).put("rent", i.rent).put("other", i.other)
        .put("savingsCert", i.savingsCert).put("dps", i.dps).put("insurance", i.insurance).put("providentFund", i.providentFund)
        .put("shares", i.shares).put("donation", i.donation).put("otherInvest", i.otherInvest)
        .put("taxPaid", i.taxPaid).put("netWealth", i.netWealth).put("carsOrBigHouse", i.carsOrBigHouse).put("filing", i.filing)

    private fun inputFrom(o: JSONObject) = TaxInput(
        title = o.optString("title"), ay = o.optString("ay", BuiltIn.DEFAULT_AY).ifBlank { BuiltIn.DEFAULT_AY },
        category = runCatching { Category.valueOf(o.optString("category")) }.getOrDefault(Category.GENERAL),
        disabledChildren = o.optInt("disabledChildren"), area = o.optInt("area"), firstTime = o.optBoolean("firstTime"),
        salary = o.optLong("salary"), business = o.optLong("business"), rent = o.optLong("rent"), other = o.optLong("other"),
        savingsCert = o.optLong("savingsCert"), dps = o.optLong("dps"), insurance = o.optLong("insurance"),
        providentFund = o.optLong("providentFund"), shares = o.optLong("shares"), donation = o.optLong("donation"),
        otherInvest = o.optLong("otherInvest"), taxPaid = o.optLong("taxPaid"), netWealth = o.optLong("netWealth"),
        carsOrBigHouse = o.optBoolean("carsOrBigHouse"), filing = o.optInt("filing", 1)
    )

    private fun tableJson(t: RateTable) = JSONObject()
        .put("ay", t.ay).put("incomeYear", t.incomeYear).put("general", t.general).put("womenSenior", t.womenSenior)
        .put("disabled", t.disabled).put("thirdGender", t.thirdGender).put("fighter", t.fighter).put("parentExtra", t.parentExtra)
        .put("slabs", JSONArray().apply { t.slabs.forEach { put(JSONObject().put("width", it.width ?: -1L).put("rate", it.rate)) } })
        .put("minDhakaCtg", t.minDhakaCtg).put("minOtherCity", t.minOtherCity).put("minElsewhere", t.minElsewhere).put("minNew", t.minNew)
        .put("rebateIncomePct", t.rebateIncomePct).put("rebateInvestPct", t.rebateInvestPct).put("rebateCap", t.rebateCap)
        .put("salaryExemptFraction", t.salaryExemptFraction).put("salaryExemptCap", t.salaryExemptCap)
        .put("surcharge", JSONArray().apply { t.surcharge.forEach { put(JSONObject().put("over", it.over).put("rate", it.rate)) } })
        .put("carHouseRate", t.carHouseRate).put("filingRule", t.filingRule).put("source", t.source).put("note", t.note)
        .put("edited", t.edited).put("custom", t.custom)

    private fun tableFrom(o: JSONObject): RateTable? {
        val ay = o.optString("ay"); if (ay.isBlank()) return null
        val base = BuiltIn.get(ay) ?: BuiltIn.get(BuiltIn.DEFAULT_AY)!!
        val slabs = ArrayList<Slab>()
        o.optJSONArray("slabs")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { s ->
            val w = s.optLong("width", -1L); slabs.add(Slab(if (w < 0) null else w, s.optDouble("rate", 0.0))) } }
        val sur = ArrayList<SurchargeSlab>()
        o.optJSONArray("surcharge")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { s ->
            sur.add(SurchargeSlab(s.optLong("over"), s.optDouble("rate", 0.0))) } }
        return RateTable(
            ay = ay, incomeYear = o.optString("incomeYear", base.incomeYear),
            general = o.optLong("general", base.general), womenSenior = o.optLong("womenSenior", base.womenSenior),
            disabled = o.optLong("disabled", base.disabled), thirdGender = o.optLong("thirdGender", base.thirdGender),
            fighter = o.optLong("fighter", base.fighter), parentExtra = o.optLong("parentExtra", base.parentExtra),
            slabs = slabs.ifEmpty { base.slabs },
            minDhakaCtg = o.optLong("minDhakaCtg", base.minDhakaCtg), minOtherCity = o.optLong("minOtherCity", base.minOtherCity),
            minElsewhere = o.optLong("minElsewhere", base.minElsewhere), minNew = o.optLong("minNew", base.minNew),
            rebateIncomePct = o.optDouble("rebateIncomePct", base.rebateIncomePct), rebateInvestPct = o.optDouble("rebateInvestPct", base.rebateInvestPct),
            rebateCap = o.optLong("rebateCap", base.rebateCap),
            salaryExemptFraction = o.optDouble("salaryExemptFraction", base.salaryExemptFraction),
            salaryExemptCap = o.optLong("salaryExemptCap", base.salaryExemptCap),
            surcharge = sur.ifEmpty { base.surcharge }, carHouseRate = o.optDouble("carHouseRate", base.carHouseRate),
            filingRule = o.optBoolean("filingRule", base.filingRule), source = o.optString("source", base.source),
            note = o.optString("note", ""), edited = o.optBoolean("edited"), custom = o.optBoolean("custom")
        )
    }
}
