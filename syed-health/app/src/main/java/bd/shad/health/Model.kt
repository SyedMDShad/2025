package bd.shad.health

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(16)

/** One family member. */
data class Person(
    val id: String = newId(),
    val name: String = "",
    val relation: String = "",
    val birthYear: Int = 0,
    val gender: String = "",
    val blood: String = "",
    val allergies: String = "",
    val conditions: String = "",
    val notes: String = "",
    val color: Int = 0,
    val created: Long = System.currentTimeMillis()
)

/**
 * One medicine someone takes. times = minutes after midnight for each dose (empty = only when needed).
 * days = which weekdays (bit 0 = Sunday ... bit 6 = Saturday), 0 means every day.
 * startDay / endDay are days since 1970 (endDay 0 = no end). stock < 0 means not counted.
 */
data class Med(
    val id: String = newId(),
    val personId: String = "",
    val name: String = "",
    val strength: String = "",
    val form: String = "Tablet",
    val amount: Double = 1.0,
    val times: List<Int> = listOf(8 * 60),
    val days: Int = 0,
    val meal: String = "",
    val startDay: Long = 0,
    val endDay: Long = 0,
    val stock: Double = -1.0,
    val refillAt: Double = 5.0,
    val notes: String = "",
    val active: Boolean = true,
    val created: Long = System.currentTimeMillis()
) {
    val asNeeded get() = times.isEmpty()
}

/** What happened to one dose. at = the time it was due (or the time taken, for medicines taken only when needed). */
data class DoseLog(val medId: String, val at: Long, val status: String, val doneAt: Long) {
    val key get() = "$medId@$at"
}

/** bp: v1 upper, v2 lower, v3 pulse. sugar: v1 mmol/L. weight: v1 kg. */
data class Reading(
    val id: String = newId(),
    val personId: String = "",
    val type: String = "bp",
    val at: Long = System.currentTimeMillis(),
    val v1: Double = 0.0,
    val v2: Double = 0.0,
    val v3: Double = 0.0,
    val tag: String = "",
    val note: String = ""
)

data class Visit(
    val id: String = newId(),
    val personId: String = "",
    val at: Long = System.currentTimeMillis(),
    val doctorId: String = "",
    val doctorName: String = "",
    val reason: String = "",
    val notes: String = "",
    val photos: List<String> = emptyList(),
    val nextVisit: Long = 0
)

/** A prescription, test report or other paper, kept as photos. */
data class Record(
    val id: String = newId(),
    val personId: String = "",
    val at: Long = System.currentTimeMillis(),
    val kind: String = "Prescription",
    val title: String = "",
    val notes: String = "",
    val photos: List<String> = emptyList()
)

data class Doctor(
    val id: String = newId(),
    val name: String = "",
    val specialty: String = "",
    val phone: String = "",
    val chamber: String = "",
    val address: String = "",
    val schedule: String = "",
    val fee: String = "",
    val notes: String = ""
)

/** right/left = the bottom number of the line read (6/x). 0 = that eye was not tested. */
data class EyeResult(
    val id: String = newId(),
    val personId: String = "",
    val at: Long = System.currentTimeMillis(),
    val right: Int = 0,
    val left: Int = 0,
    val distanceCm: Int = 40
)

data class HealthData(
    val people: List<Person> = emptyList(),
    val meds: List<Med> = emptyList(),
    val logs: List<DoseLog> = emptyList(),
    val readings: List<Reading> = emptyList(),
    val visits: List<Visit> = emptyList(),
    val records: List<Record> = emptyList(),
    val doctors: List<Doctor> = emptyList(),
    val eyes: List<EyeResult> = emptyList()
) {
    fun person(id: String) = people.firstOrNull { it.id == id }
    fun med(id: String) = meds.firstOrNull { it.id == id }
    fun doctor(id: String) = doctors.firstOrNull { it.id == id }
    fun allPhotos(): Set<String> = (visits.flatMap { it.photos } + records.flatMap { it.photos }).toSet()
}

// ---------------- JSON (written by hand so nothing breaks when the app is made smaller for release)

object Json {
    private fun ints(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.getInt(it) }
    private fun strs(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.getString(it) }
    private fun <T> list(o: JSONObject, k: String, f: (JSONObject) -> T): List<T> {
        val a = o.optJSONArray(k) ?: return emptyList()
        return (0 until a.length()).mapNotNull { runCatching { f(a.getJSONObject(it)) }.getOrNull() }
    }
    private fun <T> arr(l: List<T>, f: (T) -> JSONObject) = JSONArray().apply { l.forEach { put(f(it)) } }

    fun write(d: HealthData): JSONObject = JSONObject().apply {
        put("version", 1)
        put("people", arr(d.people) { p ->
            JSONObject().put("id", p.id).put("name", p.name).put("relation", p.relation).put("birthYear", p.birthYear)
                .put("gender", p.gender).put("blood", p.blood).put("allergies", p.allergies).put("conditions", p.conditions)
                .put("notes", p.notes).put("color", p.color).put("created", p.created)
        })
        put("meds", arr(d.meds) { m ->
            JSONObject().put("id", m.id).put("personId", m.personId).put("name", m.name).put("strength", m.strength)
                .put("form", m.form).put("amount", m.amount).put("times", JSONArray(m.times)).put("days", m.days)
                .put("meal", m.meal).put("startDay", m.startDay).put("endDay", m.endDay).put("stock", m.stock)
                .put("refillAt", m.refillAt).put("notes", m.notes).put("active", m.active).put("created", m.created)
        })
        put("logs", arr(d.logs) { l -> JSONObject().put("medId", l.medId).put("at", l.at).put("status", l.status).put("doneAt", l.doneAt) })
        put("readings", arr(d.readings) { r ->
            JSONObject().put("id", r.id).put("personId", r.personId).put("type", r.type).put("at", r.at)
                .put("v1", r.v1).put("v2", r.v2).put("v3", r.v3).put("tag", r.tag).put("note", r.note)
        })
        put("visits", arr(d.visits) { v ->
            JSONObject().put("id", v.id).put("personId", v.personId).put("at", v.at).put("doctorId", v.doctorId)
                .put("doctorName", v.doctorName).put("reason", v.reason).put("notes", v.notes)
                .put("photos", JSONArray(v.photos)).put("nextVisit", v.nextVisit)
        })
        put("records", arr(d.records) { r ->
            JSONObject().put("id", r.id).put("personId", r.personId).put("at", r.at).put("kind", r.kind)
                .put("title", r.title).put("notes", r.notes).put("photos", JSONArray(r.photos))
        })
        put("doctors", arr(d.doctors) { x ->
            JSONObject().put("id", x.id).put("name", x.name).put("specialty", x.specialty).put("phone", x.phone)
                .put("chamber", x.chamber).put("address", x.address).put("schedule", x.schedule).put("fee", x.fee).put("notes", x.notes)
        })
        put("eyes", arr(d.eyes) { e ->
            JSONObject().put("id", e.id).put("personId", e.personId).put("at", e.at).put("right", e.right)
                .put("left", e.left).put("distanceCm", e.distanceCm)
        })
    }

    fun read(o: JSONObject): HealthData = HealthData(
        people = list(o, "people") { j ->
            Person(j.getString("id"), j.optString("name"), j.optString("relation"), j.optInt("birthYear"), j.optString("gender"),
                j.optString("blood"), j.optString("allergies"), j.optString("conditions"), j.optString("notes"),
                j.optInt("color"), j.optLong("created"))
        },
        meds = list(o, "meds") { j ->
            Med(j.getString("id"), j.optString("personId"), j.optString("name"), j.optString("strength"), j.optString("form", "Tablet"),
                j.optDouble("amount", 1.0), ints(j.optJSONArray("times")), j.optInt("days"), j.optString("meal"),
                j.optLong("startDay"), j.optLong("endDay"), j.optDouble("stock", -1.0), j.optDouble("refillAt", 5.0),
                j.optString("notes"), j.optBoolean("active", true), j.optLong("created"))
        },
        logs = list(o, "logs") { j -> DoseLog(j.getString("medId"), j.getLong("at"), j.optString("status", "taken"), j.optLong("doneAt")) },
        readings = list(o, "readings") { j ->
            Reading(j.getString("id"), j.optString("personId"), j.optString("type", "bp"), j.optLong("at"),
                j.optDouble("v1"), j.optDouble("v2"), j.optDouble("v3"), j.optString("tag"), j.optString("note"))
        },
        visits = list(o, "visits") { j ->
            Visit(j.getString("id"), j.optString("personId"), j.optLong("at"), j.optString("doctorId"), j.optString("doctorName"),
                j.optString("reason"), j.optString("notes"), strs(j.optJSONArray("photos")), j.optLong("nextVisit"))
        },
        records = list(o, "records") { j ->
            Record(j.getString("id"), j.optString("personId"), j.optLong("at"), j.optString("kind", "Prescription"),
                j.optString("title"), j.optString("notes"), strs(j.optJSONArray("photos")))
        },
        doctors = list(o, "doctors") { j ->
            Doctor(j.getString("id"), j.optString("name"), j.optString("specialty"), j.optString("phone"), j.optString("chamber"),
                j.optString("address"), j.optString("schedule"), j.optString("fee"), j.optString("notes"))
        },
        eyes = list(o, "eyes") { j ->
            EyeResult(j.getString("id"), j.optString("personId"), j.optLong("at"), j.optInt("right"), j.optInt("left"), j.optInt("distanceCm", 40))
        }
    )
}
