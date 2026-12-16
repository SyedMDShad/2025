package bd.shad.build

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(16)

fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
fun JSONArray.strings(): List<String> = (0 until length()).map { optString(it) }.filter { it.isNotBlank() }

data class Project(
    val id: String = newId(), val name: String, val place: String = "", val budget: Double = 0.0,
    val notes: String = "", val created: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("place", place).put("budget", budget)
        .put("notes", notes).put("created", created)
    companion object {
        fun fromJson(o: JSONObject) = Project(o.optString("id").ifBlank { newId() }, o.optString("name", "Project"), o.optString("place"),
            o.optDouble("budget", 0.0).nz(), o.optString("notes"), o.optLong("created"))
    }
}

/** A calculator result saved to a project. */
data class Estimate(
    val id: String = newId(), val projectId: String, val kind: String, val title: String, val summary: String,
    val lines: List<Line>, val cost: Double, val day: String = Day.today()
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("projectId", projectId).put("kind", kind).put("title", title)
        .put("summary", summary).put("cost", cost).put("day", day)
        .put("lines", JSONArray().apply { lines.forEach { put(JSONObject().put("l", it.label).put("v", it.value).put("s", it.strong)) } })
    companion object {
        fun fromJson(o: JSONObject) = Estimate(o.optString("id").ifBlank { newId() }, o.optString("projectId"), o.optString("kind"),
            o.optString("title"), o.optString("summary"),
            o.optJSONArray("lines")?.objects()?.map { Line(it.optString("l"), it.optString("v"), it.optBoolean("s")) } ?: emptyList(),
            o.optDouble("cost", 0.0).nz(), o.optString("day", Day.today()))
    }
}

val LogCategories = listOf("Material", "Labour", "Transport", "Tools", "Food", "Other")

/** One day's entry in the construction log: what happened, what was spent, photos. */
data class LogEntry(
    val id: String = newId(), val projectId: String, val day: String, val title: String, val note: String = "",
    val amount: Double = 0.0, val category: String = "Material", val photos: List<String> = emptyList(),
    val created: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("projectId", projectId).put("day", day).put("title", title)
        .put("note", note).put("amount", amount).put("category", category).put("created", created)
        .put("photos", JSONArray().apply { photos.forEach { put(it) } })
    companion object {
        fun fromJson(o: JSONObject) = LogEntry(o.optString("id").ifBlank { newId() }, o.optString("projectId"), o.optString("day", Day.today()),
            o.optString("title"), o.optString("note"), o.optDouble("amount", 0.0).nz(), o.optString("category", "Other"),
            o.optJSONArray("photos")?.strings() ?: emptyList(), o.optLong("created"))
    }
}

val WorkerRoles = listOf("Mason (Raj mistri)", "Helper (Jogali)", "Rod mistri", "Carpenter", "Electrician", "Plumber", "Painter", "Tiles mistri", "Other")

data class Worker(
    val id: String = newId(), val projectId: String, val name: String, val role: String = WorkerRoles[0],
    val phone: String = "", val wage: Double = 0.0, val active: Boolean = true, val note: String = ""
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("projectId", projectId).put("name", name).put("role", role)
        .put("phone", phone).put("wage", wage).put("active", active).put("note", note)
    companion object {
        fun fromJson(o: JSONObject) = Worker(o.optString("id").ifBlank { newId() }, o.optString("projectId"), o.optString("name"),
            o.optString("role", WorkerRoles[0]), o.optString("phone"), o.optDouble("wage", 0.0).nz(), o.optBoolean("active", true), o.optString("note"))
    }
}

/** A worker's attendance on one day: 1 = full day, 0.5 = half day. The wage of that day is kept with it. */
data class Attend(val workerId: String, val day: String, val value: Double, val wage: Double) {
    fun toJson(): JSONObject = JSONObject().put("w", workerId).put("d", day).put("v", value).put("wage", wage)
    companion object {
        fun fromJson(o: JSONObject) = Attend(o.optString("w"), o.optString("d"), o.optDouble("v", 0.0).nz(), o.optDouble("wage", 0.0).nz())
    }
}

data class Payment(
    val id: String = newId(), val workerId: String, val projectId: String, val day: String, val amount: Double, val note: String = ""
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("workerId", workerId).put("projectId", projectId).put("day", day)
        .put("amount", amount).put("note", note)
    companion object {
        fun fromJson(o: JSONObject) = Payment(o.optString("id").ifBlank { newId() }, o.optString("workerId"), o.optString("projectId"),
            o.optString("day", Day.today()), o.optDouble("amount", 0.0).nz(), o.optString("note"))
    }
}

/** Things that can be placed on a room plan. Sizes are in feet. */
enum class Kind(val label: String, val w: Double, val h: Double, val furniture: Boolean) {
    ROOM("Room", 12.0, 10.0, false),
    DOOR("Door", 3.5, 0.5, false),
    WINDOW("Window", 5.0, 0.5, false),
    BED("Double bed", 6.5, 5.0, true),
    SINGLE_BED("Single bed", 6.5, 3.5, true),
    SOFA("Sofa", 6.0, 2.75, true),
    TABLE("Dining table", 5.0, 3.0, true),
    DESK("Desk", 4.0, 2.0, true),
    ALMIRAH("Almirah", 4.0, 2.0, true),
    KITCHEN("Kitchen counter", 8.0, 2.0, true),
    STOVE("Gas stove", 2.5, 1.75, true),
    FRIDGE("Fridge", 2.25, 2.25, true),
    COMMODE("Commode", 2.5, 1.5, true),
    BASIN("Basin", 1.75, 1.5, true),
    SHOWER("Shower", 3.0, 3.0, true),
    STAIRS("Stairs", 10.0, 4.0, true),
    TV("TV stand", 5.0, 1.5, true);

    companion object { fun of(s: String): Kind = entries.firstOrNull { it.name == s } ?: ROOM }
}

data class PlanItem(
    val id: String = newId(), val kind: Kind, val label: String, val x: Double, val y: Double, val w: Double, val h: Double
) {
    val area: Double get() = w * h
    fun contains(px: Double, py: Double, pad: Double = 0.0) = px >= x - pad && px <= x + w + pad && py >= y - pad && py <= y + h + pad
    fun toJson(): JSONObject = JSONObject().put("id", id).put("kind", kind.name).put("label", label).put("x", x).put("y", y).put("w", w).put("h", h)
    companion object {
        fun fromJson(o: JSONObject) = PlanItem(o.optString("id").ifBlank { newId() }, Kind.of(o.optString("kind")), o.optString("label"),
            o.optDouble("x", 0.0).nz(), o.optDouble("y", 0.0).nz(), o.optDouble("w", 1.0).nz().coerceAtLeast(0.25), o.optDouble("h", 1.0).nz().coerceAtLeast(0.25))
    }
}

data class Plan(
    val id: String = newId(), val projectId: String, val name: String, val items: List<PlanItem> = emptyList(),
    val updated: Long = System.currentTimeMillis()
) {
    val rooms: List<PlanItem> get() = items.filter { it.kind == Kind.ROOM }
    val roomArea: Double get() = rooms.sumOf { it.area }
    fun toJson(): JSONObject = JSONObject().put("id", id).put("projectId", projectId).put("name", name).put("updated", updated)
        .put("items", JSONArray().apply { items.forEach { put(it.toJson()) } })
    companion object {
        fun fromJson(o: JSONObject) = Plan(o.optString("id").ifBlank { newId() }, o.optString("projectId"), o.optString("name", "Plan"),
            o.optJSONArray("items")?.objects()?.map { PlanItem.fromJson(it) } ?: emptyList(), o.optLong("updated"))
    }
}

fun Double.nz(): Double = if (isNaN() || isInfinite()) 0.0 else this

/** Everything the app keeps, as one object. Used for the save file and for backups. */
data class AllData(
    val projects: List<Project>, val estimates: List<Estimate>, val logs: List<LogEntry>, val workers: List<Worker>,
    val attends: List<Attend>, val payments: List<Payment>, val plans: List<Plan>, val rates: Rates
) {
    fun toJson(): JSONObject = JSONObject().put("app", "SYED Build").put("version", 1)
        .put("projects", JSONArray().apply { projects.forEach { put(it.toJson()) } })
        .put("estimates", JSONArray().apply { estimates.forEach { put(it.toJson()) } })
        .put("logs", JSONArray().apply { logs.forEach { put(it.toJson()) } })
        .put("workers", JSONArray().apply { workers.forEach { put(it.toJson()) } })
        .put("attends", JSONArray().apply { attends.forEach { put(it.toJson()) } })
        .put("payments", JSONArray().apply { payments.forEach { put(it.toJson()) } })
        .put("plans", JSONArray().apply { plans.forEach { put(it.toJson()) } })
        .put("rates", JSONObject().apply { rates.toMap().forEach { (k, v) -> put(k, v) } })

    companion object {
        fun isOurs(o: JSONObject): Boolean = o.optString("app") == "SYED Build" || o.has("projects")

        fun fromJson(o: JSONObject): AllData {
            val rm = HashMap<String, Double>()
            o.optJSONObject("rates")?.let { r -> r.keys().forEach { k -> val v = r.optDouble(k); if (!v.isNaN()) rm[k] = v } }
            return AllData(
                o.optJSONArray("projects")?.objects()?.map { Project.fromJson(it) } ?: emptyList(),
                o.optJSONArray("estimates")?.objects()?.map { Estimate.fromJson(it) } ?: emptyList(),
                o.optJSONArray("logs")?.objects()?.map { LogEntry.fromJson(it) } ?: emptyList(),
                o.optJSONArray("workers")?.objects()?.map { Worker.fromJson(it) } ?: emptyList(),
                o.optJSONArray("attends")?.objects()?.map { Attend.fromJson(it) } ?: emptyList(),
                o.optJSONArray("payments")?.objects()?.map { Payment.fromJson(it) } ?: emptyList(),
                o.optJSONArray("plans")?.objects()?.map { Plan.fromJson(it) } ?: emptyList(),
                Rates.fromMap(rm)
            )
        }
    }
}

/** Money totals for one project. */
data class Totals(
    val logSpent: Double, val labourEarned: Double, val labourPaid: Double, val estimated: Double, val budget: Double
) {
    val labourDue: Double get() = (labourEarned - labourPaid)
    /** Money that has gone out: log expenses plus wages paid. */
    val spent: Double get() = logSpent + labourPaid
}

object Sums {
    fun workerEarned(workerId: String, attends: List<Attend>): Double = attends.filter { it.workerId == workerId }.sumOf { it.value * it.wage }
    fun workerDays(workerId: String, attends: List<Attend>): Double = attends.filter { it.workerId == workerId }.sumOf { it.value }
    fun workerPaid(workerId: String, payments: List<Payment>): Double = payments.filter { it.workerId == workerId }.sumOf { it.amount }

    fun totals(p: Project, d: AllData): Totals {
        val wids = d.workers.filter { it.projectId == p.id }.map { it.id }.toSet()
        return Totals(
            logSpent = d.logs.filter { it.projectId == p.id }.sumOf { it.amount },
            labourEarned = d.attends.filter { it.workerId in wids }.sumOf { it.value * it.wage },
            labourPaid = d.payments.filter { it.projectId == p.id }.sumOf { it.amount },
            estimated = d.estimates.filter { it.projectId == p.id }.sumOf { it.cost },
            budget = p.budget
        )
    }
}
