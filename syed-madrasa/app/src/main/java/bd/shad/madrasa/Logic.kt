package bd.shad.madrasa

/** Sums and results worked out from the saved records. */
object Logic {
    fun studying(): List<Rec> = Modules.students.sort(Db.all("students").filter { it["status"].isBlank() || it["status"] == "Studying" })
    fun studying(cls: String): List<Rec> = studying().filter { cls.isBlank() || it["cls"] == cls }
    fun working(): List<Rec> = Modules.staff.sort(Db.all("staff").filter { it["status"].isBlank() || it["status"] == "Working" })

    // ---------- attendance ----------
    fun attendance(date: String, cls: String): Rec? = Db.all("attendance").firstOrNull { it["date"] == date && it["cls"] == cls }
    fun ids(s: String): Set<String> = s.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    /** "P", "A" or "L" (leave); "" when that day was not taken. */
    fun mark(a: Rec?, studentId: Long): String {
        if (a == null) return ""
        val id = studentId.toString()
        return when { id in ids(a["absent"]) -> "A"; id in ids(a["leave"]) -> "L"; else -> "P" }
    }

    // ---------- fees ----------
    val feeKinds = listOf("Monthly fee", "Admission", "Exam fee", "Boarding", "Books", "Other")
    fun feesPaid(studentId: Long, month: String): List<Rec> =
        Db.all("fee_pay").filter { it["student"] == studentId.toString() && it["month"] == month }
    fun monthlyPaid(studentId: Long, month: String): Double = feesPaid(studentId, month).filter { it["kind"] == "Monthly fee" }.sumOf { it.num("amount") }
    fun feeDue(s: Rec, month: String): Double = (s.num("fee") - monthlyPaid(s.id, month)).coerceAtLeast(0.0)

    // ---------- salary ----------
    fun salaryOf(staffId: Long, month: String): Rec? = Db.all("salary_pay").firstOrNull { it["staff"] == staffId.toString() && it["month"] == month }
    fun net(p: Rec): Double = p.num("basic") + p.num("bonus") - p.num("deduction") - p.num("advance")

    // ---------- money by month ----------
    fun receiptsIn(month: String) = Db.all("receipts").filter { it["date"].startsWith(month) }
    fun feesIn(month: String) = Db.all("fee_pay").filter { it["date"].startsWith(month) }
    fun salariesFor(month: String) = Db.all("salary_pay").filter { it["month"] == month && it.yes("paid") }
    fun mealsIn(month: String) = Db.all("meals").filter { it["date"].startsWith(month) }
    fun buildSpentIn(month: String) = Db.all("bf_exp").filter { it["date"].startsWith(month) }
    fun stockCostIn(month: String) = Db.all("stock_move").filter { it["date"].startsWith(month) && it["kind"] != "Out" }

    // ---------- building fund ----------
    fun buildCollected() = Db.all("receipts").filter { it["fund"] == "Building fund" }.sumOf { it.num("amount") }
    fun buildSpent() = Db.all("bf_exp").sumOf { it.num("amount") }

    // ---------- hifz ----------
    /** Paras finished (0-30). */
    fun hifzDone(s: Rec): Int = s.int("hifzDone").coerceIn(0, 30)
    fun hifzLogs(studentId: Long): List<Rec> = Db.where("hifz_log", "student", studentId.toString()).sortedByDescending { it["date"] + it.id.toString().padStart(15, '0') }

    // ---------- exams ----------
    data class SubjectMark(val subject: Rec, val raw: String, val mark: Double, val absent: Boolean, val grade: String, val point: Double, val fail: Boolean)
    data class Result(val student: Rec, val marks: List<SubjectMark>, val total: Double, val full: Double, val gpa: Double, val grade: String, val fail: Boolean, var position: Int = 0, val complete: Boolean)

    fun subjects(examId: Long) = Db.where("exam_subject", "exam", examId.toString()).sortedBy { it.id }
    fun marksRec(examId: Long, studentId: Long): Rec? = Db.all("marks").firstOrNull { it["exam"] == examId.toString() && it["student"] == studentId.toString() }

    fun results(exam: Rec): List<Result> {
        val subs = subjects(exam.id)
        val students = studying(exam["cls"]).toMutableList()
        // keep students who already have marks even if they have left since
        Db.all("marks").filter { it["exam"] == exam.id.toString() }.forEach { m ->
            if (students.none { it.id.toString() == m["student"] }) Db.get("students", m.long("student"))?.let { students.add(it) }
        }
        val out = students.map { st ->
            val mr = marksRec(exam.id, st.id)
            val ms = subs.map { sub ->
                val raw = mr?.get("s_" + sub.id) ?: ""
                val absent = raw.trim().equals("ab", true)
                val mark = if (absent) 0.0 else raw.trim().toDoubleOrNull() ?: 0.0
                val full = sub.num("full").takeIf { it > 0 } ?: 100.0
                val pass = sub.num("pass").takeIf { it > 0 } ?: (full * 0.33)
                val fail = absent || raw.isBlank() || mark < pass
                val (g, p) = if (absent || raw.isBlank()) "F" to 0.0 else if (mark < pass) "F" to 0.0 else Fmt.grade(mark * 100 / full)
                SubjectMark(sub, raw, mark, absent, g, p, fail)
            }
            val total = ms.sumOf { it.mark }
            val full = subs.sumOf { it.num("full").takeIf { f -> f > 0 } ?: 100.0 }
            val fail = ms.any { it.fail } || ms.isEmpty()
            val gpa = if (fail) 0.0 else ms.sumOf { it.point } / ms.size
            val grade = if (fail) "F" else when {
                gpa >= 5.0 -> "A+"; gpa >= 4.0 -> "A"; gpa >= 3.5 -> "A-"; gpa >= 3.0 -> "B"; gpa >= 2.0 -> "C"; gpa >= 1.0 -> "D"; else -> "F"
            }
            Result(st, ms, total, full, gpa, grade, fail, complete = ms.all { it.raw.isNotBlank() })
        }
        val ranked = out.sortedWith(compareBy<Result>({ it.fail }, { -it.gpa }, { -it.total }))
        var pos = 0; var last: Result? = null
        ranked.forEachIndexed { i, r ->
            if (last == null || last!!.fail != r.fail || last!!.gpa != r.gpa || last!!.total != r.total) pos = i + 1
            r.position = pos; last = r
        }
        return ranked
    }
}
