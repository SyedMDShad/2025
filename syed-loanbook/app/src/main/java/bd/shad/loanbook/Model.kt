package bd.shad.loanbook

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(16)

/** LENT: you gave money, they owe you. BORROWED: you took money, you owe them. */
enum class Kind(val label: String) {
    LENT("I gave"), BORROWED("I took");
    companion object { fun of(s: String?) = entries.firstOrNull { it.name == s } ?: LENT }
}

data class Person(
    val id: String = newId(),
    val name: String,
    val phone: String = "",
    val note: String = "",
    val created: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("phone", phone).put("note", note).put("created", created)
    companion object {
        fun fromJson(o: JSONObject) = Person(o.optString("id").ifBlank { newId() }, o.optString("name"), o.optString("phone"),
            o.optString("note"), o.optLong("created"))
    }
}

data class Payment(
    val id: String = newId(),
    val amount: Long,
    val day: Long,
    val note: String = "",
    val created: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("amount", amount).put("day", day).put("note", note).put("created", created)
    companion object {
        fun fromJson(o: JSONObject) = Payment(o.optString("id").ifBlank { newId() }, o.optLong("amount"), o.optLong("day"),
            o.optString("note"), o.optLong("created"))
    }
}

data class Loan(
    val id: String = newId(),
    val personId: String,
    val kind: Kind,
    val amount: Long,
    val day: Long,
    val due: Long? = null,
    val note: String = "",
    val payments: List<Payment> = emptyList(),
    val created: Long = System.currentTimeMillis()
) {
    val paid: Long get() = payments.sumOf { it.amount }
    /** What is still left to pay back. Never below zero. */
    val left: Long get() = (amount - paid).coerceAtLeast(0)
    val settled: Boolean get() = left == 0L
    val lastActivity: Long get() = maxOf(day, payments.maxOfOrNull { it.day } ?: day)

    /** Positive when they owe you, negative when you owe them. */
    val signedLeft: Long get() = if (kind == Kind.LENT) left else -left

    fun overdue(today: Long): Boolean = !settled && due != null && due < today

    fun toJson(): JSONObject = JSONObject().put("id", id).put("personId", personId).put("kind", kind.name)
        .put("amount", amount).put("day", day).put("due", due ?: JSONObject.NULL).put("note", note).put("created", created)
        .put("payments", JSONArray().apply { payments.forEach { put(it.toJson()) } })

    companion object {
        fun fromJson(o: JSONObject): Loan {
            val pays = o.optJSONArray("payments")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(Payment::fromJson) } } ?: emptyList()
            return Loan(o.optString("id").ifBlank { newId() }, o.optString("personId"), Kind.of(o.optString("kind")),
                o.optLong("amount"), o.optLong("day"), if (o.isNull("due") || !o.has("due")) null else o.optLong("due"),
                o.optString("note"), pays, o.optLong("created"))
        }
    }
}

/** Totals for the whole book or one person. */
data class Totals(val owedToMe: Long, val iOwe: Long, val openLoans: Int, val overdue: Int) {
    val net: Long get() = owedToMe - iOwe
}

object Ledger {
    fun totals(loans: List<Loan>, today: Long): Totals {
        var to = 0L; var owe = 0L; var open = 0; var late = 0
        for (l in loans) {
            if (l.settled) continue
            open++
            if (l.kind == Kind.LENT) to += l.left else owe += l.left
            if (l.overdue(today)) late++
        }
        return Totals(to, owe, open, late)
    }

    /** Positive: this person owes you this much overall. Negative: you owe them. */
    fun net(loans: List<Loan>): Long = loans.sumOf { it.signedLeft }

    /** Open loans with a due date within [days] from today, or already late, earliest first. */
    fun dueSoon(loans: List<Loan>, today: Long, days: Int): List<Loan> =
        loans.filter { !it.settled && it.due != null && it.due <= today + days }.sortedBy { it.due }

    /** One line of the running balance for a person's statement. */
    data class Line(val day: Long, val text: String, val change: Long, val balance: Long)

    /**
     * A person's statement in date order. "change" is from your side: giving money or being paid back
     * by them is shown so that the balance is what they owe you (negative = you owe them).
     */
    fun statement(loans: List<Loan>): List<Line> {
        data class Ev(val day: Long, val order: Long, val text: String, val change: Long)
        val evs = ArrayList<Ev>()
        for (l in loans) {
            val sign = if (l.kind == Kind.LENT) 1 else -1
            val what = if (l.kind == Kind.LENT) "You gave" else "You took"
            evs.add(Ev(l.day, l.created, what + if (l.note.isNotBlank()) " (${l.note})" else "", sign * l.amount))
            for (p in l.payments) {
                val who = if (l.kind == Kind.LENT) "They paid back" else "You paid back"
                evs.add(Ev(p.day, p.created, who + if (p.note.isNotBlank()) " (${p.note})" else "", -sign * p.amount))
            }
        }
        evs.sortWith(compareBy<Ev> { it.day }.thenBy { it.order })
        var bal = 0L
        return evs.map { bal += it.change; Line(it.day, it.text, it.change, bal) }
    }

    fun csvCell(s: String): String {
        val t = s.replace("\r", " ").replace("\n", " ")
        // A cell starting with = + - @ could run as a formula in a spreadsheet, so it gets a leading quote mark.
        val safe = if (t.isNotEmpty() && t[0] in "=+-@") "'$t" else t
        return if (safe.any { it == ',' || it == '"' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun csv(people: List<Person>, loans: List<Loan>): String {
        val byId = people.associateBy { it.id }
        val sb = StringBuilder("\uFEFF")
        sb.append("Type,Person,Phone,Date,Due date,Amount (Tk),Paid back (Tk),Left (Tk),Status,Note,Loan id\r\n")
        for (l in loans.sortedBy { it.day }) {
            val p = byId[l.personId]
            val status = when { l.settled -> "Settled"; l.due != null && l.due < LedgerClock.today() -> "Late"; else -> "Open" }
            sb.append(listOf(
                if (l.kind == Kind.LENT) "Lent" else "Borrowed", p?.name ?: "", p?.phone ?: "", Fmt.iso(l.day),
                l.due?.let { Fmt.iso(it) } ?: "", Fmt.plain(l.amount), Fmt.plain(l.paid), Fmt.plain(l.left), status, l.note, l.id
            ).joinToString(",") { csvCell(it) }).append("\r\n")
            for (pay in l.payments.sortedBy { it.day }) {
                sb.append(listOf(
                    "Repayment", p?.name ?: "", p?.phone ?: "", Fmt.iso(pay.day), "", Fmt.plain(pay.amount), "", "", "", pay.note, l.id
                ).joinToString(",") { csvCell(it) }).append("\r\n")
            }
        }
        return sb.toString()
    }
}

object LedgerClock {
    fun today(): Long = java.time.LocalDate.now().toEpochDay()
}
