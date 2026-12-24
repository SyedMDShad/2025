package bd.shad.madrasa.data

/** Small settings and the madrasa's own details (keys that start with p_ are printed on papers). */
object Meta {
    fun get(db: Sql, k: String): String = db.str("SELECT v FROM meta WHERE k=?", k)
    fun set(db: Sql, k: String, v: String) { db.exec("INSERT OR REPLACE INTO meta(k,v) VALUES(?,?)", k, v.trim()) }
    fun all(db: Sql): Map<String, String> = db.query("SELECT k,v FROM meta") { it.str(0)!! to (it.str(1) ?: "") }.toMap()
    /** Next running number; a number is never used twice, also not after something was deleted. */
    fun nextNo(db: Sql, table: String): Long = maxOf(db.long("SELECT COALESCE(MAX(no),0) FROM $table"), get(db, "last_$table").toLongOrNull() ?: 0) + 1
    fun usedNo(db: Sql, table: String, no: Long) { if (no > (get(db, "last_$table").toLongOrNull() ?: 0)) set(db, "last_$table", no.toString()) }
}

object School {
    /** The school year in use now. */
    fun year(db: Sql): Long = Meta.get(db, "year").toLongOrNull()?.takeIf { db.long("SELECT COUNT(*) FROM year WHERE id=?", it) > 0 } ?: db.long("SELECT id FROM year ORDER BY start DESC LIMIT 1")
    /** The school year a date falls in, or the one in use. */
    fun yearOf(db: Sql, date: String): Long = db.long("SELECT id FROM year WHERE start<=? AND finish>=? ORDER BY start DESC LIMIT 1", date, date).takeIf { it != 0L } ?: year(db)
    fun years(db: Sql) = db.recs("SELECT * FROM year ORDER BY start DESC")
    fun classes(db: Sql, all: Boolean = false) = db.recs("SELECT * FROM class " + (if (all) "" else "WHERE active=1 ") + "ORDER BY sort,id")
    /** Classes that have students in this year, with how many. */
    fun usedClasses(db: Sql, yearId: Long = year(db)) = db.recs("""SELECT c.*, COUNT(*) AS n FROM class c JOIN enrol e ON e.class_id=c.id AND e.year_id=?
        JOIN student s ON s.id=e.student_id WHERE $ACTIVE GROUP BY c.id ORDER BY c.sort,c.id""", yearId)

    /** In the class list of a year: everybody who studies, and in an old year everybody who finished that year. */
    private const val ACTIVE = "(s.status='Studying' OR e.outcome<>'')"

    /** Students with their class, roll and fee in one school year (class_id empty when not in a class). */
    const val STUDENT = """SELECT s.*, e.id AS enrol_id, e.class_id, e.roll, e.fee AS own_fee, COALESCE(e.fee, c.fee, 0) AS fee, e.outcome,
        c.name AS cls, c.name_bn AS cls_bn, c.kind AS cls_kind, c.sort AS cls_sort FROM student s
        LEFT JOIN enrol e ON e.student_id=s.id AND e.year_id=? LEFT JOIN class c ON c.id=e.class_id"""
    const val BY_ROLL = " ORDER BY COALESCE(c.sort,99999), CASE WHEN COALESCE(e.roll,0)=0 THEN 999999 ELSE e.roll END, s.name COLLATE NOCASE, s.id"

    fun student(db: Sql, id: Long, yearId: Long = year(db)): Rec? = db.rec("$STUDENT WHERE s.id=?", yearId, id)
    fun studying(db: Sql, classId: Long = 0, yearId: Long = year(db)): List<Rec> =
        if (classId == 0L) db.recs("$STUDENT WHERE s.status='Studying'$BY_ROLL", yearId)
        else db.recs("$STUDENT WHERE e.class_id=? AND $ACTIVE$BY_ROLL", yearId, classId)

    /** Saves a student together with the class, roll and own fee of the year in use. */
    fun saveStudent(db: Sql, r: Rec): Long = db.tx {
        val old = if (r.id != 0L) db.byId("student", r.id) else null
        var x = r
        val st = r["status"].ifBlank { old?.get("status") ?: "Studying" }
        if (st != "Studying" && !x.has("left_on") && old?.has("left_on") != true) x = x.with("left_on" to Fmt.today())
        if (st == "Studying") x = x.with("left_on" to "")
        val id = db.save("student", x)
        if ("class_id" in r.f) {
            val y = year(db); val c = r.long("class_id")
            if (c != 0L) enrol(db, id, y, c, r["roll"].toLongOrNull(), if ("own_fee" in r.f) r["own_fee"].toLongOrNull() else db.query("SELECT fee FROM enrol WHERE student_id=? AND year_id=?", listOf(id, y)) { it.str(0)?.toLong() }.firstOrNull())
        }
        id
    }

    fun enrol(db: Sql, student: Long, yearId: Long, classId: Long, roll: Long?, fee: Long?) {
        val e = db.long("SELECT id FROM enrol WHERE student_id=? AND year_id=?", student, yearId)
        if (e != 0L) db.exec("UPDATE enrol SET class_id=?, roll=?, fee=? WHERE id=?", classId, roll?.takeIf { it > 0 }, fee, e)
        else db.insert("INSERT INTO enrol(student_id,year_id,class_id,roll,fee) VALUES(?,?,?,?,?)", student, yearId, classId, roll?.takeIf { it > 0 }, fee)
    }

    /** Somebody else in the class with this roll, if any. */
    fun rollTaken(db: Sql, classId: Long, roll: Long, except: Long): String =
        db.str("SELECT s.name FROM enrol e JOIN student s ON s.id=e.student_id WHERE e.year_id=? AND e.class_id=? AND e.roll=? AND s.id<>? AND s.status='Studying' LIMIT 1", year(db), classId, roll, except)

    // ---------- attendance ----------
    /** student id to P, A or L; null when that day was not taken. */
    fun attendance(db: Sql, date: String, classId: Long): Map<Long, String>? {
        val d = db.long("SELECT id FROM att_day WHERE date=? AND class_id=?", date, classId); if (d == 0L) return null
        return db.query("SELECT student_id,state FROM att_mark WHERE day_id=?", listOf(d)) { it.long(0) to it.str(1)!! }.toMap()
    }
    /** Writes the whole class for a day, each student by name, so a student who joins later is never counted for it. */
    fun saveAttendance(db: Sql, date: String, classId: Long, marks: Map<Long, String>) = db.tx {
        val d = db.long("SELECT id FROM att_day WHERE date=? AND class_id=?", date, classId).takeIf { it != 0L } ?: db.insert("INSERT INTO att_day(date,class_id) VALUES(?,?)", date, classId)
        marks.forEach { (s, m) -> db.exec("INSERT OR REPLACE INTO att_mark(day_id,student_id,state) VALUES(?,?,?)", d, s, m) }
    }
    fun clearAttendance(db: Sql, date: String, classId: Long) { db.exec("DELETE FROM att_day WHERE date=? AND class_id=?", date, classId) }
    data class Att(val present: Int, val absent: Int, val leave: Int) { val days get() = present + absent + leave; val pct get() = if (days == 0) 0 else (present * 100 + days / 2) / days }
    fun attendanceOf(db: Sql, student: Long, from: String, to: String): Att {
        val m = db.query("SELECT m.state, COUNT(*) FROM att_mark m JOIN att_day d ON d.id=m.day_id WHERE m.student_id=? AND d.date>=? AND d.date<=? GROUP BY m.state", listOf(student, from, to)) { it.str(0)!! to it.long(1).toInt() }.toMap()
        return Att(m["P"] ?: 0, m["A"] ?: 0, m["L"] ?: 0)
    }
    /** date to (student to state), for the month's sheet. */
    fun attendanceMonth(db: Sql, month: String, classId: Long): Map<String, Map<Long, String>> =
        db.query("SELECT d.date, m.student_id, m.state FROM att_day d JOIN att_mark m ON m.day_id=d.id WHERE d.class_id=? AND d.date>=? AND d.date<=?", listOf(classId, "$month-01", "$month-31")) { Triple(it.str(0)!!, it.long(1), it.str(2)!!) }
            .groupBy { it.first }.mapValues { (_, l) -> l.associate { it.second to it.third } }

    // ---------- hifz ----------
    const val HIFZ_DONE = "MAX(s.hifz_count, (SELECT COUNT(*) FROM hifz_para p WHERE p.student_id=s.id AND p.state=2))"
    fun hifzStudents(db: Sql): List<Rec> = db.recs("""SELECT s.*, e.roll, c.name AS cls, c.name_bn AS cls_bn, $HIFZ_DONE AS done,
        (SELECT l.date FROM hifz_log l WHERE l.student_id=s.id ORDER BY l.date DESC, l.id DESC LIMIT 1) AS last_date,
        (SELECT l.sabaq FROM hifz_log l WHERE l.student_id=s.id ORDER BY l.date DESC, l.id DESC LIMIT 1) AS last_sabaq
        FROM student s JOIN enrol e ON e.student_id=s.id AND e.year_id=? JOIN class c ON c.id=e.class_id WHERE c.kind='hifz' AND s.status='Studying'$BY_ROLL""", year(db))
    fun hifzDone(db: Sql, student: Long): Int = db.long("SELECT $HIFZ_DONE FROM student s WHERE s.id=?", student).toInt().coerceIn(0, 30)
    /** para to 1 (learning) or 2 (memorised) */
    fun paras(db: Sql, student: Long): Map<Int, Int> = db.query("SELECT para,state FROM hifz_para WHERE student_id=?", listOf(student)) { it.long(0).toInt() to it.long(1).toInt() }.toMap()
    fun setPara(db: Sql, student: Long, para: Int, state: Int) = db.tx {
        if (state == 0) db.exec("DELETE FROM hifz_para WHERE student_id=? AND para=?", student, para)
        else db.exec("INSERT OR REPLACE INTO hifz_para(student_id,para,state,date) VALUES(?,?,?,?)", student, para, state, Fmt.today())
        // once as many paras are marked as the old number said, the marks alone count
        val marked = db.long("SELECT COUNT(*) FROM hifz_para WHERE student_id=? AND state=2", student)
        db.exec("UPDATE student SET hifz_count=0 WHERE id=? AND hifz_count<=?", student, marked)
        if (state == 1) db.exec("UPDATE student SET hifz_para=? WHERE id=?", para.toString(), student)
    }

    // ---------- a new school year ----------
    data class Move(val student: Long, val action: String, val classId: Long, val roll: Long?)
    /**
     * Opens a new school year. Every student's old year stays as it was: class, roll, attendance, marks and fees.
     * Actions: Promoted, Same class, Left, Completed.
     */
    fun startYear(db: Sql, name: String, start: String, finish: String, moves: List<Move>): Long = db.tx {
        val old = year(db)
        val y = db.insert("INSERT INTO year(name,start,finish) VALUES(?,?,?)", name.trim(), start, finish)
        for (m in moves) {
            val fee = db.query("SELECT fee FROM enrol WHERE student_id=? AND year_id=?", listOf(m.student, old)) { it.str(0)?.toLong() }.firstOrNull()
            db.exec("UPDATE enrol SET outcome=? WHERE student_id=? AND year_id=?", m.action, m.student, old)
            when (m.action) {
                "Left", "Completed" -> {
                    db.exec("UPDATE student SET status=?, left_on=? WHERE id=?", m.action, Fmt.today(), m.student)
                    if (m.action == "Completed") toAlumni(db, m.student, old)
                }
                else -> db.insert("INSERT INTO enrol(student_id,year_id,class_id,roll,fee) VALUES(?,?,?,?,?)", m.student, y, m.classId, m.roll, fee)
            }
        }
        Meta.set(db, "year", y.toString())
        y
    }
    fun toAlumni(db: Sql, student: Long, yearId: Long) {
        if (db.long("SELECT COUNT(*) FROM alumni WHERE student_id=?", student) > 0) return
        val s = student(db, student, yearId) ?: return
        db.save("alumni", Rec("name" to s["name"], "student_id" to student, "batch" to db.str("SELECT name FROM year WHERE id=?", yearId), "finished" to if (s["cls_kind"] == "hifz") "Hifz" else s["cls"], "phone" to s["phone"], "address" to s["address"]))
    }

    // ---------- exams ----------
    class Mark(val subject: Rec, val value: Double?, val absent: Boolean, val grade: String, val point: Double, val fail: Boolean) {
        val missing get() = value == null && !absent
        val text get() = if (absent) "AB" else value?.let { Fmt.plain(it) } ?: ""
    }
    /** state: pass, fail, or missing when some marks were not entered yet. */
    class Result(val student: Rec, val marks: List<Mark>, val total: Double, val full: Double, val gpa: Double, val grade: String, val state: String, var position: Int = 0)

    fun subjects(db: Sql, exam: Long, classId: Long) = db.recs("SELECT * FROM exam_subject WHERE exam_id=? AND class_id=? ORDER BY sort,id", exam, classId)
    /** Students of the exam's own year and class, and anybody who has marks in it. */
    fun examStudents(db: Sql, exam: Long, classId: Long): List<Rec> {
        val y = db.long("SELECT year_id FROM exam WHERE id=?", exam)
        return db.recs("""$STUDENT WHERE (e.class_id=? AND $ACTIVE) OR s.id IN
            (SELECT m.student_id FROM mark m JOIN exam_subject b ON b.id=m.subject_id WHERE b.exam_id=? AND b.class_id=?)$BY_ROLL""", y, classId, exam, classId)
    }
    fun setMark(db: Sql, subject: Long, student: Long, typed: String) {
        val t = Fmt.enDigits(typed).trim()
        if (t.isEmpty()) db.exec("DELETE FROM mark WHERE subject_id=? AND student_id=?", subject, student)
        else db.exec("INSERT OR REPLACE INTO mark(subject_id,student_id,value,absent) VALUES(?,?,?,?)", subject, student, t.toDoubleOrNull(), if (t.toDoubleOrNull() == null) 1 else 0)
    }
    fun grades(db: Sql) = db.recs("SELECT * FROM grade ORDER BY min_pct DESC")

    fun results(db: Sql, exam: Long, classId: Long): List<Result> {
        val subs = subjects(db, exam, classId); val scale = grades(db)
        val marks = db.query("SELECT m.subject_id,m.student_id,m.value,m.absent FROM mark m JOIN exam_subject b ON b.id=m.subject_id WHERE b.exam_id=? AND b.class_id=?", listOf(exam, classId)) {
            (it.long(0) to it.long(1)) to (it.str(2)?.toDoubleOrNull() to (it.long(3) == 1L)) }.toMap()
        val out = examStudents(db, exam, classId).map { s ->
            val ms = subs.map { b ->
                val (v, ab) = marks[b.id to s.id] ?: (null to false)
                val full = b.num("full_marks").takeIf { it > 0 } ?: 100.0
                val g = if (v == null || ab || v < b.num("pass_marks")) null else scale.firstOrNull { v * 100 / full >= it.num("min_pct") }
                Mark(b, v, ab, if (v == null && !ab) "" else g?.get("letter") ?: "F", g?.num("point") ?: 0.0, ab || (v != null && v < b.num("pass_marks")))
            }
            val total = ms.sumOf { it.value ?: 0.0 }; val full = subs.sumOf { it.num("full_marks").takeIf { f -> f > 0 } ?: 100.0 }
            val state = when { ms.isEmpty() || ms.any { it.missing } -> "missing"; ms.any { it.fail } -> "fail"; else -> "pass" }
            val gpa = if (state == "pass") ms.sumOf { it.point } / ms.size else 0.0
            Result(s, ms, total, full, gpa, when (state) { "fail" -> "F"; "missing" -> ""; else -> scale.firstOrNull { gpa + 1e-9 >= it.num("point") }?.get("letter") ?: "F" }, state)
        }
        val order = listOf("pass", "fail", "missing")
        val ranked = out.sortedWith(compareBy({ order.indexOf(it.state) }, { -it.gpa }, { -it.total }))
        var pos = 0
        ranked.forEachIndexed { i, r -> val p = ranked.getOrNull(i - 1); if (p == null || p.gpa != r.gpa || p.total != r.total || p.state != r.state) pos = i + 1; if (r.state == "pass") r.position = pos }
        return ranked
    }
    /** Adds a class to an exam, with the subjects that class had in its last exam. */
    fun addExamClass(db: Sql, exam: Long, classId: Long) = db.tx {
        if (db.long("SELECT COUNT(*) FROM exam_class WHERE exam_id=? AND class_id=?", exam, classId) > 0) return@tx
        val last = db.long("SELECT exam_id FROM exam_subject WHERE class_id=? AND exam_id<>? ORDER BY exam_id DESC LIMIT 1", classId, exam)
        db.exec("INSERT INTO exam_class(exam_id,class_id) VALUES(?,?)", exam, classId)
        subjects(db, last, classId).forEach { db.insert("INSERT INTO exam_subject(exam_id,class_id,name,full_marks,pass_marks,sort) VALUES(?,?,?,?,?,?)", exam, classId, it["name"], it.num("full_marks"), it.num("pass_marks"), it.long("sort")) }
    }

    // ---------- stock, library ----------
    const val STOCK = "SELECT k.*, COALESCE((SELECT SUM(CASE dir WHEN 'Out' THEN -qty ELSE qty END) FROM stock_move WHERE stock_id=k.id),0) AS qty FROM stock k"
    const val BOOK = "SELECT b.*, (SELECT COUNT(*) FROM loan WHERE book_id=b.id AND returned='') AS lent FROM book b"
}
