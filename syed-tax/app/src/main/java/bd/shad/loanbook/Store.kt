package bd.shad.loanbook

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

const val TAG = "SyedLoanBook"

/**
 * All the book lives in one JSON file in the app's private storage (files/data/loanbook.json).
 * Android keeps this folder when the app is updated, so the book stays forever.
 * Each save writes a new file first, then swaps it in, and keeps the previous file as a spare.
 * Once a day a dated copy also goes to files/backups (the last 14 are kept).
 */
object Repo {
    private var loaded = false
    private val lock = Any()
    private lateinit var dir: File
    private lateinit var backupDir: File

    val people = mutableStateListOf<Person>()
    val loans = mutableStateListOf<Loan>()

    /** Reads the file again after the old app's records came over. */
    fun reload(ctx: Context) { synchronized(lock) { loaded = false; init(ctx) } }

    fun init(ctx: Context) {
        synchronized(lock) {
            if (loaded) return
            Prefs.init(ctx)
            dir = File(ctx.applicationContext.filesDir, "loanbook/data").apply { mkdirs() }
            backupDir = File(ctx.applicationContext.filesDir, "loanbook/backups").apply { mkdirs() }
            val o = readJson(File(dir, "loanbook.json")) ?: readJson(File(dir, "loanbook.json.bak"))
            if (o != null) apply(o)
            loaded = true
        }
    }

    private fun readJson(f: File): JSONObject? = runCatching { if (f.exists()) JSONObject(f.readText()) else null }
        .onFailure { Log.w(TAG, "could not read ${f.name}: ${it.message}") }.getOrNull()

    private fun apply(o: JSONObject) {
        val ps = o.optJSONArray("people")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(Person::fromJson) } } ?: emptyList()
        val ls = o.optJSONArray("loans")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(Loan::fromJson) } } ?: emptyList()
        people.clear(); people.addAll(ps)
        loans.clear(); loans.addAll(ls)
    }

    fun toJson(): JSONObject = JSONObject().put("app", "SYED Loan Book").put("version", 1).put("saved", System.currentTimeMillis())
        .put("people", JSONArray().apply { people.forEach { put(it.toJson()) } })
        .put("loans", JSONArray().apply { loans.forEach { put(it.toJson()) } })

    fun save() {
        synchronized(lock) {
            val text = toJson().toString()
            val main = File(dir, "loanbook.json"); val tmp = File(dir, "loanbook.json.tmp"); val spare = File(dir, "loanbook.json.bak")
            tmp.writeText(text)
            if (main.exists()) main.copyTo(spare, overwrite = true)
            if (!tmp.renameTo(main)) { main.writeText(text); tmp.delete() }
            runCatching { dailyCopy(text) }.onFailure { Log.w(TAG, "daily copy: ${it.message}") }
        }
    }

    private fun dailyCopy(text: String) {
        val name = "loanbook-" + Fmt.iso(LedgerClock.today()) + ".json"
        File(backupDir, name).writeText(text)
        backupDir.listFiles { f -> f.name.startsWith("loanbook-") }?.sortedByDescending { it.name }?.drop(14)?.forEach { it.delete() }
    }

    /** Dated copies kept on the phone, newest first. */
    fun localCopies(): List<File> = backupDir.listFiles { f -> f.name.startsWith("loanbook-") }?.sortedByDescending { it.name } ?: emptyList()

    /** Restores from a backup file. Returns a message for the person, or null if the file is not a Loan Book backup. */
    fun restore(text: String): String? {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return null
        if (!o.has("people") || !o.has("loans")) return null
        synchronized(lock) {
            // Keep what is there now as a copy first, so a wrong restore can be undone.
            runCatching { File(backupDir, "before-restore-${System.currentTimeMillis()}.json").writeText(toJson().toString()) }
            apply(o)
        }
        save()
        return "Restored ${people.size} people and ${loans.size} loans."
    }

    fun person(id: String): Person? = people.firstOrNull { it.id == id }
    fun loan(id: String): Loan? = loans.firstOrNull { it.id == id }
    fun loansOf(personId: String): List<Loan> = loans.filter { it.personId == personId }

    fun upsertPerson(p: Person) {
        val i = people.indexOfFirst { it.id == p.id }
        if (i >= 0) people[i] = p else people.add(p)
        save()
    }

    fun deletePerson(id: String) {
        loans.removeAll { it.personId == id }
        people.removeAll { it.id == id }
        save()
    }

    fun upsertLoan(l: Loan) {
        val i = loans.indexOfFirst { it.id == l.id }
        if (i >= 0) loans[i] = l else loans.add(l)
        save()
    }

    fun deleteLoan(id: String) { loans.removeAll { it.id == id }; save() }

    fun addPayment(loanId: String, p: Payment) {
        val l = loan(loanId) ?: return
        upsertLoan(l.copy(payments = l.payments + p))
    }

    fun deletePayment(loanId: String, payId: String) {
        val l = loan(loanId) ?: return
        upsertLoan(l.copy(payments = l.payments.filterNot { it.id == payId }))
    }

    /** Finds a person by name (any case), or adds them. */
    fun personByName(name: String, phone: String = ""): Person {
        val n = name.trim()
        people.firstOrNull { it.name.equals(n, ignoreCase = true) }?.let { return it }
        val p = Person(name = n, phone = phone.trim())
        people.add(p); save(); return p
    }
}

object Prefs {
    private lateinit var p: SharedPreferences
    fun init(ctx: Context) { p = ctx.applicationContext.getSharedPreferences("loanbook_settings", Context.MODE_PRIVATE) }

    var theme: Int get() = p.getInt("theme", 0); set(v) = p.edit().putInt("theme", v).apply()
    var remind: Boolean get() = p.getBoolean("remind", true); set(v) = p.edit().putBoolean("remind", v).apply()
    var remindHour: Int get() = p.getInt("remindHour", 9); set(v) = p.edit().putInt("remindHour", v).apply()
    /** Days before the due date to start reminding. */
    var remindBefore: Int get() = p.getInt("remindBefore", 1); set(v) = p.edit().putInt("remindBefore", v).apply()
    var askedNotify: Boolean get() = p.getBoolean("askedNotify", false); set(v) = p.edit().putBoolean("askedNotify", v).apply()
    var lastRemindDay: Long get() = p.getLong("lastRemindDay", 0); set(v) = p.edit().putLong("lastRemindDay", v).apply()
}
