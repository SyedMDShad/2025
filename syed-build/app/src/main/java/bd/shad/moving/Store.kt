package bd.shad.moving

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

const val TAG = "SyedMoving"

val DefaultHomes = listOf("Dhaka home", "In-laws' home (Barishal)", "Village home (Nilphamari)")

/**
 * Everything lives in one JSON file in the app's private storage (files/data/moving.json), and box
 * photos in files/photos. Android keeps these folders when the app is updated, so nothing is lost.
 * Each save writes a new file first, then swaps it in, and keeps the previous file as a spare.
 * Once a day a dated copy also goes to files/backups (the last 14 are kept).
 */
object Repo {
    private var loaded = false
    private val lock = Any()
    private lateinit var dir: File
    private lateinit var backupDir: File
    lateinit var photoDir: File
        private set

    val moves = mutableStateListOf<Move>()
    val tasks = mutableStateListOf<Task>()
    val boxes = mutableStateListOf<Box>()
    val expenses = mutableStateListOf<Expense>()
    val contacts = mutableStateListOf<Contact>()
    val homes = mutableStateListOf<String>()

    /** Reads the file again after the old app's records came over. */
    fun reload(ctx: Context) { synchronized(lock) { loaded = false; init(ctx) } }

    fun init(ctx: Context) {
        synchronized(lock) {
            if (loaded) return
            Prefs.init(ctx)
            val base = File(ctx.applicationContext.filesDir, "moving")
            dir = File(base, "data").apply { mkdirs() }
            backupDir = File(base, "backups").apply { mkdirs() }
            photoDir = File(base, "photos").apply { mkdirs() }
            val o = readJson(File(dir, "moving.json")) ?: readJson(File(dir, "moving.json.bak"))
            if (o != null) apply(o)
            if (homes.isEmpty()) homes.addAll(DefaultHomes)
            loaded = true
        }
    }

    private fun readJson(f: File): JSONObject? = runCatching { if (f.exists()) JSONObject(f.readText()) else null }
        .onFailure { Log.w(TAG, "could not read ${f.name}: ${it.message}") }.getOrNull()

    private fun <T> JSONObject.list(key: String, make: (JSONObject) -> T): List<T> =
        optJSONArray(key)?.let { a -> (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { runCatching { make(it) }.getOrNull() } } } ?: emptyList()

    private fun apply(o: JSONObject) {
        val m = o.list("moves", Move::fromJson)
        val t = o.list("tasks", Task::fromJson)
        val b = o.list("boxes", Box::fromJson)
        val e = o.list("expenses", Expense::fromJson)
        val c = o.list("contacts", Contact::fromJson)
        val h = o.optJSONArray("homes")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() } } ?: emptyList()
        moves.clear(); moves.addAll(m)
        tasks.clear(); tasks.addAll(t)
        boxes.clear(); boxes.addAll(b)
        expenses.clear(); expenses.addAll(e)
        contacts.clear(); contacts.addAll(c)
        homes.clear(); homes.addAll(h.ifEmpty { DefaultHomes })
    }

    fun toJson(): JSONObject = JSONObject().put("app", "SYED Moving").put("version", 1).put("saved", System.currentTimeMillis())
        .put("moves", JSONArray().apply { moves.forEach { put(it.toJson()) } })
        .put("tasks", JSONArray().apply { tasks.forEach { put(it.toJson()) } })
        .put("boxes", JSONArray().apply { boxes.forEach { put(it.toJson()) } })
        .put("expenses", JSONArray().apply { expenses.forEach { put(it.toJson()) } })
        .put("contacts", JSONArray().apply { contacts.forEach { put(it.toJson()) } })
        .put("homes", JSONArray(homes.toList()))

    fun save() {
        synchronized(lock) {
            val text = toJson().toString()
            val main = File(dir, "moving.json"); val tmp = File(dir, "moving.json.tmp"); val spare = File(dir, "moving.json.bak")
            tmp.writeText(text)
            if (main.exists()) main.copyTo(spare, overwrite = true)
            if (!tmp.renameTo(main)) { main.writeText(text); tmp.delete() }
            runCatching { dailyCopy(text) }.onFailure { Log.w(TAG, "daily copy: ${it.message}") }
        }
    }

    private fun dailyCopy(text: String) {
        val name = "moving-" + Fmt.iso(Clock.today()) + ".json"
        File(backupDir, name).writeText(text)
        backupDir.listFiles { f -> f.name.startsWith("moving-") }?.sortedByDescending { it.name }?.drop(14)?.forEach { it.delete() }
    }

    /** Dated copies kept on the phone, newest first. */
    fun localCopies(): List<File> = backupDir.listFiles { f -> f.name.startsWith("moving-") }?.sortedByDescending { it.name } ?: emptyList()

    /** True if the text looks like a Moving backup. */
    fun isBackup(text: String): Boolean = runCatching { JSONObject(text).has("moves") }.getOrDefault(false)

    /** Restores from backup text. Returns a message for the person, or null if it is not a Moving backup. */
    fun restore(text: String): String? {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return null
        if (!o.has("moves")) return null
        synchronized(lock) {
            // Keep what is there now as a copy first, so a wrong restore can be undone.
            runCatching { File(backupDir, "before-restore-${System.currentTimeMillis()}.json").writeText(toJson().toString()) }
            apply(o)
        }
        save()
        val cur = Prefs.currentMove
        if (moves.none { it.id == cur }) Prefs.currentMove = moves.firstOrNull { !it.done }?.id ?: moves.firstOrNull()?.id ?: ""
        return "Restored ${moves.size} moves, ${tasks.size} tasks and ${boxes.size} boxes."
    }

    // ---- Moves ----
    fun move(id: String?): Move? = moves.firstOrNull { it.id == id }

    /** The move shown on the home screen. */
    fun current(): Move? = move(Prefs.currentMove) ?: moves.firstOrNull { !it.done } ?: moves.lastOrNull()

    fun upsertMove(m: Move, withChecklist: Boolean = false) {
        val i = moves.indexOfFirst { it.id == m.id }
        if (i >= 0) moves[i] = m else {
            moves.add(m)
            if (withChecklist) tasks.addAll(Checklist.tasksFor(m.id))
        }
        save()
    }

    fun deleteMove(id: String) {
        boxes.filter { it.moveId == id }.flatMap { it.photos }.forEach { File(photoDir, it).delete() }
        tasks.removeAll { it.moveId == id }
        boxes.removeAll { it.moveId == id }
        expenses.removeAll { it.moveId == id }
        contacts.removeAll { it.moveId == id }
        moves.removeAll { it.id == id }
        if (Prefs.currentMove == id) Prefs.currentMove = moves.firstOrNull { !it.done }?.id ?: moves.firstOrNull()?.id ?: ""
        save()
    }

    // ---- Tasks ----
    fun task(id: String?): Task? = tasks.firstOrNull { it.id == id }
    fun tasksOf(moveId: String): List<Task> = tasks.filter { it.moveId == moveId }

    fun upsertTask(t: Task) {
        val i = tasks.indexOfFirst { it.id == t.id }
        if (i >= 0) tasks[i] = t else tasks.add(t.copy(order = (tasks.maxOfOrNull { it.order } ?: 0) + 1))
        save()
    }

    fun toggleTask(id: String) {
        val t = task(id) ?: return
        upsertTask(t.copy(done = !t.done, doneAt = if (!t.done) System.currentTimeMillis() else 0))
    }

    fun deleteTask(id: String) { tasks.removeAll { it.id == id }; save() }

    /** Adds the ready-made items that are not in the move yet (by title). Returns how many were added. */
    fun addMissingChecklist(moveId: String): Int {
        val have = tasksOf(moveId).map { it.title.lowercase() }.toSet()
        val add = Checklist.tasksFor(moveId).filter { it.title.lowercase() !in have }
        tasks.addAll(add); save()
        return add.size
    }

    // ---- Boxes ----
    fun box(id: String?): Box? = boxes.firstOrNull { it.id == id }
    fun boxesOf(moveId: String): List<Box> = boxes.filter { it.moveId == moveId }.sortedBy { it.number }

    fun upsertBox(b: Box) {
        val i = boxes.indexOfFirst { it.id == b.id }
        val old = if (i >= 0) boxes[i] else null
        if (i >= 0) boxes[i] = b else boxes.add(b)
        old?.photos?.filter { it !in b.photos }?.forEach { File(photoDir, it).delete() }
        save()
    }

    fun deleteBox(id: String) {
        box(id)?.photos?.forEach { File(photoDir, it).delete() }
        boxes.removeAll { it.id == id }; save()
    }

    /** Sets the same status on many boxes at once (e.g. all loaded). */
    fun setStatus(ids: Collection<String>, s: BoxStatus) {
        for (i in boxes.indices) if (boxes[i].id in ids) boxes[i] = boxes[i].copy(status = s)
        save()
    }

    // ---- Money ----
    fun expense(id: String?): Expense? = expenses.firstOrNull { it.id == id }
    fun expensesOf(moveId: String): List<Expense> = expenses.filter { it.moveId == moveId }.sortedByDescending { it.day }

    fun upsertExpense(e: Expense) {
        val i = expenses.indexOfFirst { it.id == e.id }
        if (i >= 0) expenses[i] = e else expenses.add(e)
        save()
    }

    fun deleteExpense(id: String) { expenses.removeAll { it.id == id }; save() }

    // ---- Contacts ----
    fun contact(id: String?): Contact? = contacts.firstOrNull { it.id == id }
    fun contactsFor(moveId: String?): List<Contact> =
        contacts.filter { it.moveId.isBlank() || it.moveId == moveId }.sortedBy { it.name.lowercase() }

    fun upsertContact(c: Contact) {
        val i = contacts.indexOfFirst { it.id == c.id }
        if (i >= 0) contacts[i] = c else contacts.add(c)
        save()
    }

    fun deleteContact(id: String) { contacts.removeAll { it.id == id }; save() }

    // ---- Homes ----
    fun setHomes(list: List<String>) {
        homes.clear(); homes.addAll(list.map { it.trim() }.filter { it.isNotBlank() }.distinct().ifEmpty { DefaultHomes })
        save()
    }

    /** Rooms already used in a move, then the usual ones. */
    fun roomsFor(moveId: String): List<String> = (boxesOf(moveId).map { it.room }.filter { it.isNotBlank() } + DefaultRooms).distinct()
}

object Prefs {
    private lateinit var p: SharedPreferences
    fun init(ctx: Context) { p = ctx.applicationContext.getSharedPreferences("moving_settings", Context.MODE_PRIVATE) }

    var theme: Int get() = p.getInt("theme", 0); set(v) = p.edit().putInt("theme", v).apply()
    var currentMove: String get() = p.getString("currentMove", "") ?: ""; set(v) = p.edit().putString("currentMove", v).apply()
    /** Daily reminder for tasks due today or late. */
    var remind: Boolean get() = p.getBoolean("remind", true); set(v) = p.edit().putBoolean("remind", v).apply()
    var remindHour: Int get() = p.getInt("remindHour", 9); set(v) = p.edit().putInt("remindHour", v).apply()
    /** Reminders 3 days and 1 day before the moving day, and on the day. */
    var remindMoveDay: Boolean get() = p.getBoolean("remindMoveDay", true); set(v) = p.edit().putBoolean("remindMoveDay", v).apply()
    var askedNotify: Boolean get() = p.getBoolean("askedNotify", false); set(v) = p.edit().putBoolean("askedNotify", v).apply()
    var lastDigestDay: Long get() = p.getLong("lastDigestDay", 0); set(v) = p.edit().putLong("lastDigestDay", v).apply()
    /** Box list filter: blank = all homes. */
    var boxHome: String get() = p.getString("boxHome", "") ?: ""; set(v) = p.edit().putString("boxHome", v).apply()
}
