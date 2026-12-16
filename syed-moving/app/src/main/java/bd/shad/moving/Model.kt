package bd.shad.moving

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(16)

object Clock {
    /** Today as a day number (days since 1970), in the phone's own time zone. */
    fun today(): Long = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
}

/** When a checklist task belongs, counted from the moving day. */
enum class Phase(val label: String, val short: String, val offset: Int) {
    MONTH("4 weeks before", "4 weeks", -28),
    WEEKS2("2 weeks before", "2 weeks", -14),
    WEEK1("1 week before", "1 week", -7),
    DAY_BEFORE("Day before", "Day before", -1),
    MOVING_DAY("Moving day", "Moving day", 0),
    AFTER("After moving", "After", 3);
    companion object { fun of(s: String?) = entries.firstOrNull { it.name == s } ?: WEEK1 }
}

/** Where a box is in the move. */
enum class BoxStatus(val label: String) {
    PACKING("Packing"), PACKED("Packed"), LOADED("On the truck"), UNPACKED("Unpacked");
    companion object { fun of(s: String?) = entries.firstOrNull { it.name == s } ?: PACKING }
}

val ExpenseKinds = listOf("Truck / pickup", "Labour", "Packing material", "House advance", "Rent", "Utilities", "Technician", "Food & tips", "Transport", "Other")
val ContactRoles = listOf("Truck / pickup", "Labour", "Old landlord", "New landlord", "Caretaker", "Electrician", "AC technician", "Internet", "Gas", "School", "Other")
val DefaultRooms = listOf("Bedroom", "Second bedroom", "Living room", "Kitchen", "Dining", "Bathroom", "Kids' room", "Study", "Store room", "Balcony", "Office", "Other")

private fun JSONObject.optLongOrNull(k: String): Long? = if (!has(k) || isNull(k)) null else optLong(k)
private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotBlank() }

data class Move(
    val id: String = newId(),
    val name: String,
    val from: String = "",
    val to: String = "",
    val day: Long? = null,
    val budget: Long = 0,
    val note: String = "",
    val done: Boolean = false,
    val created: Long = System.currentTimeMillis()
) {
    fun daysLeft(today: Long): Long? = day?.let { it - today }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("from", from).put("to", to)
        .put("day", day ?: JSONObject.NULL).put("budget", budget).put("note", note).put("done", done).put("created", created)

    companion object {
        fun fromJson(o: JSONObject) = Move(o.optString("id").ifBlank { newId() }, o.optString("name").ifBlank { "My move" },
            o.optString("from"), o.optString("to"), o.optLongOrNull("day"), o.optLong("budget"), o.optString("note"),
            o.optBoolean("done"), o.optLong("created"))
    }
}

data class Task(
    val id: String = newId(),
    val moveId: String,
    val title: String,
    val phase: Phase = Phase.WEEK1,
    val note: String = "",
    val done: Boolean = false,
    val doneAt: Long = 0,
    /** A day the person set themselves. Null means: follow the phase and the moving day. */
    val dueOverride: Long? = null,
    /** A reminder at this time (epoch millis). 0 means none. */
    val remindAt: Long = 0,
    val reminded: Boolean = false,
    val custom: Boolean = false,
    val order: Int = 0,
    val created: Long = System.currentTimeMillis()
) {
    /** The day this task should be done: the person's own day, or the moving day plus the phase offset. */
    fun due(move: Move?): Long? = dueOverride ?: move?.day?.let { it + phase.offset }

    fun late(move: Move?, today: Long): Boolean = !done && (due(move)?.let { it < today } ?: false)

    fun toJson(): JSONObject = JSONObject().put("id", id).put("moveId", moveId).put("title", title).put("phase", phase.name)
        .put("note", note).put("done", done).put("doneAt", doneAt).put("dueOverride", dueOverride ?: JSONObject.NULL)
        .put("remindAt", remindAt).put("reminded", reminded).put("custom", custom).put("order", order).put("created", created)

    companion object {
        fun fromJson(o: JSONObject) = Task(o.optString("id").ifBlank { newId() }, o.optString("moveId"), o.optString("title"),
            Phase.of(o.optString("phase")), o.optString("note"), o.optBoolean("done"), o.optLong("doneAt"), o.optLongOrNull("dueOverride"),
            o.optLong("remindAt"), o.optBoolean("reminded"), o.optBoolean("custom"), o.optInt("order"), o.optLong("created"))
    }
}

data class Box(
    val id: String = newId(),
    val moveId: String,
    val number: Int,
    val room: String = "",
    val contents: String = "",
    val photos: List<String> = emptyList(),
    val fragile: Boolean = false,
    /** Which home it goes to. */
    val destination: String = "",
    val status: BoxStatus = BoxStatus.PACKING,
    val note: String = "",
    val created: Long = System.currentTimeMillis()
) {
    val label: String get() = "Box $number"

    fun toJson(): JSONObject = JSONObject().put("id", id).put("moveId", moveId).put("number", number).put("room", room)
        .put("contents", contents).put("photos", JSONArray(photos)).put("fragile", fragile).put("destination", destination)
        .put("status", status.name).put("note", note).put("created", created)

    companion object {
        fun fromJson(o: JSONObject) = Box(o.optString("id").ifBlank { newId() }, o.optString("moveId"), o.optInt("number", 1),
            o.optString("room"), o.optString("contents"), o.optJSONArray("photos").strings(), o.optBoolean("fragile"),
            o.optString("destination"), BoxStatus.of(o.optString("status")), o.optString("note"), o.optLong("created"))
    }
}

data class Expense(
    val id: String = newId(),
    val moveId: String,
    val title: String,
    val kind: String = "Other",
    /** Poisha (1 Taka = 100 poisha). */
    val amount: Long,
    val day: Long,
    val note: String = "",
    val created: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("moveId", moveId).put("title", title).put("kind", kind)
        .put("amount", amount).put("day", day).put("note", note).put("created", created)

    companion object {
        fun fromJson(o: JSONObject) = Expense(o.optString("id").ifBlank { newId() }, o.optString("moveId"), o.optString("title"),
            o.optString("kind").ifBlank { "Other" }, o.optLong("amount"), o.optLong("day"), o.optString("note"), o.optLong("created"))
    }
}

data class Contact(
    val id: String = newId(),
    /** Blank means: shown with every move. */
    val moveId: String = "",
    val name: String,
    val role: String = "Other",
    val phone: String = "",
    val note: String = "",
    val created: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("moveId", moveId).put("name", name).put("role", role)
        .put("phone", phone).put("note", note).put("created", created)

    companion object {
        fun fromJson(o: JSONObject) = Contact(o.optString("id").ifBlank { newId() }, o.optString("moveId"), o.optString("name"),
            o.optString("role").ifBlank { "Other" }, o.optString("phone"), o.optString("note"), o.optLong("created"))
    }
}

/** How far a move has come. */
data class Progress(
    val tasksDone: Int, val tasksTotal: Int, val tasksLate: Int,
    val boxes: Int, val boxesPacked: Int, val boxesLoaded: Int, val boxesUnpacked: Int, val fragile: Int,
    val spent: Long, val budget: Long
) {
    val taskShare: Float get() = if (tasksTotal == 0) 0f else tasksDone.toFloat() / tasksTotal
    /** Boxes packed or further along. */
    val packShare: Float get() = if (boxes == 0) 0f else boxesPacked.toFloat() / boxes
    val budgetShare: Float get() = if (budget <= 0) 0f else (spent.toFloat() / budget).coerceAtMost(1.5f)
}

object Plan {
    fun progress(move: Move, tasks: List<Task>, boxes: List<Box>, expenses: List<Expense>, today: Long): Progress {
        val t = tasks.filter { it.moveId == move.id }
        val b = boxes.filter { it.moveId == move.id }
        return Progress(
            t.count { it.done }, t.size, t.count { it.late(move, today) },
            b.size, b.count { it.status != BoxStatus.PACKING }, b.count { it.status == BoxStatus.LOADED || it.status == BoxStatus.UNPACKED },
            b.count { it.status == BoxStatus.UNPACKED }, b.count { it.fragile },
            expenses.filter { it.moveId == move.id }.sumOf { it.amount }, move.budget
        )
    }

    /** Open tasks to do next: late ones first, then by day, then by phase. */
    fun nextTasks(move: Move, tasks: List<Task>, limit: Int = 5): List<Task> =
        tasks.filter { it.moveId == move.id && !it.done }
            .sortedWith(compareBy<Task>({ it.due(move) ?: Long.MAX_VALUE }, { it.phase.ordinal }, { it.order }))
            .take(limit)

    /** The next free box number in a move. */
    fun nextBoxNumber(moveId: String, boxes: List<Box>): Int = (boxes.filter { it.moveId == moveId }.maxOfOrNull { it.number } ?: 0) + 1

    fun spentByKind(moveId: String, expenses: List<Expense>): List<Pair<String, Long>> =
        expenses.filter { it.moveId == moveId }.groupBy { it.kind }.map { (k, v) -> k to v.sumOf { it.amount } }.sortedByDescending { it.second }

    /** Simple search over everything in a move. All words must match (any case). */
    fun matches(query: String, vararg fields: String): Boolean {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return false
        val hay = fields.joinToString(" ").lowercase()
        return words.all { hay.contains(it) }
    }

    fun boxMatches(q: String, b: Box): Boolean =
        Plan.matches(q, "box ${b.number}", "#${b.number}", b.number.toString(), b.room, b.contents, b.destination, b.note, b.status.label, if (b.fragile) "fragile" else "")
}
