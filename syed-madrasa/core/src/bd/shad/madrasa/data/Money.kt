package bd.shad.madrasa.data

/** Fees, salaries and the accounts. All sums come from the one "ledger" view, so no page can disagree with another. */
object Money {
    const val MONTHLY = "Monthly fee"
    val feeKinds = listOf(MONTHLY, "Admission", "Exam fee", "Boarding", "Books", "Other")

    // ---------- what a student owes ----------
    /**
     * Writes this month's fee for every studying student who pays one, once. An amount already written never changes
     * by itself, so a new fee starts from the next month and old months keep what they were.
     */
    fun writeMonths(db: Sql) = db.tx {
        val now = Fmt.thisMonth()
        val done = Meta.get(db, "fee_month")
        for (m in Fmt.months(if (done.isBlank() || done > now) now else done, now)) {
            val y = School.yearOf(db, "$m-28")
            db.exec("""INSERT OR IGNORE INTO charge(student_id,month,kind,amount)
                SELECT s.id, ?, '$MONTHLY', COALESCE(e.fee,c.fee,0) FROM student s JOIN enrol e ON e.student_id=s.id AND e.year_id=? JOIN class c ON c.id=e.class_id
                WHERE s.status='Studying' AND COALESCE(e.fee,c.fee,0)>0 AND (s.admitted='' OR substr(s.admitted,1,7)<=?)""", m, y, m)
        }
        Meta.set(db, "fee_month", now)
        writeSalaries(db, now)
    }
    /** After a student's fee was changed: this month's amount follows, if nothing was paid on it yet. */
    fun feeChanged(db: Sql, student: Long) = db.tx {
        val m = Fmt.thisMonth(); val s = School.student(db, student) ?: return@tx
        db.exec("DELETE FROM charge WHERE student_id=? AND month=? AND kind='$MONTHLY' AND note='' AND NOT EXISTS(SELECT 1 FROM pay_line WHERE charge_id=charge.id)", student, m)
        if (s["status"] == "Studying" && s.long("fee") > 0 && (!s.has("admitted") || s["admitted"].take(7) <= m))
            db.exec("INSERT OR IGNORE INTO charge(student_id,month,kind,amount) VALUES(?,?,'$MONTHLY',?)", student, m, s.long("fee"))
    }

    private const val PAID = "(SELECT COALESCE(SUM(l.amount),0) FROM pay_line l JOIN pay p ON p.id=l.pay_id WHERE l.charge_id=c.id AND p.cancelled=0)"
    const val CHARGE = "SELECT c.*, $PAID AS paid, c.amount-$PAID AS due FROM charge c"
    fun charges(db: Sql, student: Long) = db.recs("$CHARGE WHERE c.student_id=? ORDER BY c.month, c.id", student)
    fun dueOf(db: Sql, student: Long): Long = db.long("SELECT COALESCE(SUM(MAX(0,due)),0) FROM ($CHARGE WHERE c.student_id=? AND c.month<=?)", student, Fmt.thisMonth())

    /** Every studying student with what is owed up to [month], and what of it is for that month. */
    fun feeList(db: Sql, month: String, classId: Long = 0): List<Rec> = db.recs("""SELECT x.*, COALESCE(d.due,0) AS due, COALESCE(d.due_now,0) AS due_now, COALESCE(d.charged,0) AS charged, COALESCE(d.paid_now,0) AS paid_now
        FROM (${School.STUDENT} WHERE s.status='Studying'${School.BY_ROLL}) x LEFT JOIN
        (SELECT student_id, SUM(MAX(0,due)) AS due, SUM(CASE WHEN month=? THEN MAX(0,due) ELSE 0 END) AS due_now, SUM(CASE WHEN month=? THEN amount ELSE 0 END) AS charged,
          SUM(CASE WHEN month=? THEN paid ELSE 0 END) AS paid_now FROM ($CHARGE WHERE c.month<=?) GROUP BY student_id) d ON d.student_id=x.id
        ${if (classId != 0L) "WHERE x.class_id=$classId" else ""}""", School.year(db), month, month, month, month)
    /** Students who left but still owe something. */
    fun leftDue(db: Sql) = db.recs("SELECT s.id, s.name, s.phone, SUM(MAX(0,q.due)) AS due FROM ($CHARGE) q JOIN student s ON s.id=q.student_id WHERE s.status<>'Studying' GROUP BY s.id HAVING SUM(MAX(0,q.due))>0 ORDER BY s.name")

    fun addCharge(db: Sql, students: List<Long>, month: String, kind: String, amount: Long, note: String) = db.tx {
        students.forEach { s ->
            if (kind == MONTHLY && db.long("SELECT COUNT(*) FROM charge WHERE student_id=? AND month=? AND kind='$MONTHLY'", s, month) > 0) Unit
            else db.insert("INSERT INTO charge(student_id,month,kind,amount,note) VALUES(?,?,?,?,?)", s, month, kind, amount, note)
        }
    }

    /** One line of a payment: for a charge that exists, or (charge 0) for a new one of this kind and month. */
    data class Line(val charge: Long, val month: String, val kind: String, val amount: Long)
    fun takePayment(db: Sql, student: Long, date: String, method: String, txn: String, by: String, note: String, lines: List<Line>): Long = db.tx {
        val no = Meta.nextNo(db, "pay")
        val p = db.insert("INSERT INTO pay(no,student_id,date,method,txn,by_name,note) VALUES(?,?,?,?,?,?,?)", no, student, date, method, txn, by, note)
        Meta.usedNo(db, "pay", no)
        for (l in lines.filter { it.amount > 0 }) {
            val c = when {
                l.charge != 0L -> l.charge
                l.kind == MONTHLY -> db.long("SELECT id FROM charge WHERE student_id=? AND month=? AND kind='$MONTHLY'", student, l.month).takeIf { it != 0L }
                    ?: db.insert("INSERT INTO charge(student_id,month,kind,amount) VALUES(?,?,?,?)", student, l.month, l.kind, maxOf(l.amount, School.student(db, student)?.long("fee") ?: 0))
                else -> db.insert("INSERT INTO charge(student_id,month,kind,amount,made_by) VALUES(?,?,?,?,?)", student, l.month, l.kind, l.amount, p)
            }
            db.insert("INSERT INTO pay_line(pay_id,charge_id,amount) VALUES(?,?,?)", p, c, l.amount)
        }
        p
    }
    fun payment(db: Sql, id: Long) = db.rec("SELECT p.*, (SELECT COALESCE(SUM(amount),0) FROM pay_line WHERE pay_id=p.id) AS amount FROM pay p WHERE p.id=?", id)
    fun payments(db: Sql, student: Long) = db.recs("SELECT p.*, (SELECT COALESCE(SUM(amount),0) FROM pay_line WHERE pay_id=p.id) AS amount FROM pay p WHERE p.student_id=? ORDER BY p.date DESC, p.id DESC", student)
    fun lines(db: Sql, pay: Long) = db.recs("SELECT l.amount, c.month, c.kind, c.note FROM pay_line l JOIN charge c ON c.id=l.charge_id WHERE l.pay_id=? ORDER BY c.month, c.id", pay)
    /** The receipt keeps its number and stays in the book, marked cancelled. What it paid for is owed again. */
    fun cancel(db: Sql, table: String, id: Long, why: String) = db.tx {
        db.exec("UPDATE $table SET cancelled=1, cancel_note=? WHERE id=?", why.trim(), id)
        // an admission or exam fee that only this payment brought in goes with it
        if (table == "pay") db.exec("UPDATE charge SET amount=0 WHERE made_by=?", id)
    }

    // ---------- salaries ----------
    private fun writeSalaries(db: Sql, month: String) {
        db.exec("INSERT OR IGNORE INTO salary(staff_id,month,basic) SELECT id, ?, salary FROM staff WHERE status='Working' AND salary>0 AND (joined='' OR substr(joined,1,7)<=?)", month, month)
    }
    /** A changed salary counts for this month too, if it was not paid or edited yet. */
    fun salaryChanged(db: Sql, staff: Long) {
        val s = db.byId("staff", staff) ?: return
        db.exec("UPDATE salary SET basic=? WHERE staff_id=? AND month=? AND paid=0", s.long("salary"), staff, Fmt.thisMonth())
        if (s["status"] != "Working") db.exec("DELETE FROM salary WHERE staff_id=? AND month=? AND paid=0 AND bonus=0 AND cut=0 AND advance_cut=0", staff, Fmt.thisMonth())
        writeSalaries(db, Fmt.thisMonth())
    }
    const val ADVANCE_LEFT = "((SELECT COALESCE(SUM(amount),0) FROM advance WHERE staff_id=t.id) - (SELECT COALESCE(SUM(advance_cut),0) FROM salary WHERE staff_id=t.id AND paid=1))"
    /** Everybody on the sheet of a month: who has a line in it, and who works now. */
    fun salarySheet(db: Sql, month: String) = db.recs("""SELECT t.*, x.id AS sid, COALESCE(x.basic,t.salary) AS basic, COALESCE(x.bonus,0) AS bonus, COALESCE(x.cut,0) AS cut, COALESCE(x.advance_cut,0) AS advance_cut,
        COALESCE(x.paid,0) AS paid, x.paid_on, x.method, x.note AS pay_note, COALESCE(x.basic,t.salary)+COALESCE(x.bonus,0)-COALESCE(x.cut,0)-COALESCE(x.advance_cut,0) AS net, $ADVANCE_LEFT AS advance_left
        FROM staff t LEFT JOIN salary x ON x.staff_id=t.id AND x.month=? WHERE x.id IS NOT NULL OR (t.status='Working' AND t.salary>0 AND (t.joined='' OR substr(t.joined,1,7)<=?)) ORDER BY t.name COLLATE NOCASE""", month, month)
    fun saveSalary(db: Sql, staff: Long, month: String, r: Rec) = db.tx {
        db.exec("INSERT OR IGNORE INTO salary(staff_id,month,basic) VALUES(?,?,0)", staff, month)
        db.save("salary", r.with("id" to db.long("SELECT id FROM salary WHERE staff_id=? AND month=?", staff, month)))
    }

    // ---------- accounts ----------
    data class Sum(val income: Long, val spent: Long) { val balance get() = income - spent }
    fun sum(db: Sql, from: String, to: String): Sum = db.query("SELECT COALESCE(SUM(CASE WHEN amount>0 THEN amount END),0), COALESCE(SUM(CASE WHEN amount<0 THEN -amount END),0) FROM ledger WHERE date>=? AND date<=?", listOf(from, to)) { Sum(it.long(0), it.long(1)) }.first()
    /** Income by fund and spending by kind, for a stretch of time. */
    fun bySource(db: Sql, from: String, to: String) = db.recs("""SELECT l.src, l.fund_id, f.name AS fund, f.name_bn AS fund_bn, CASE WHEN l.src='money' THEN COALESCE(m.category,'') ELSE '' END AS category, CASE WHEN l.amount>=0 THEN 'in' ELSE 'out' END AS dir, SUM(ABS(l.amount)) AS amount
        FROM ledger l LEFT JOIN fund f ON f.id=l.fund_id LEFT JOIN money m ON l.src='money' AND m.id=l.ref WHERE l.date>=? AND l.date<=? AND l.amount<>0
        GROUP BY l.src, CASE WHEN l.src='receipt' THEN l.fund_id END, CASE WHEN l.src='money' THEN COALESCE(m.category,'') ELSE '' END, l.amount>=0 ORDER BY SUM(ABS(l.amount)) DESC""", from, to)
    /** What each fund got, spent and has left, with what it started with. fund 0 = not linked to any fund. */
    fun funds(db: Sql): List<Rec> {
        val s = db.query("SELECT COALESCE(fund_id,0), COALESCE(SUM(CASE WHEN amount>0 THEN amount END),0), COALESCE(SUM(CASE WHEN amount<0 THEN -amount END),0) FROM ledger GROUP BY COALESCE(fund_id,0)") { it.long(0) to (it.long(1) to it.long(2)) }.toMap()
        val l = db.recs("SELECT * FROM fund ORDER BY sort,id").map { f -> val (i, o) = s[f.id] ?: (0L to 0L); f.with("got" to i, "spent" to o, "left" to f.long("opening") + i - o) }
        val none = s[0L]
        return l + if (none != null && (none.first != 0L || none.second != 0L)) listOf(Rec("id" to 0, "name" to "Not linked to a fund", "name_bn" to "খাত ছাড়া", "got" to none.first, "spent" to none.second, "left" to none.first - none.second, "active" to 1)) else emptyList()
    }
    /** The cash book: each entry in order. */
    fun book(db: Sql, from: String, to: String, fund: Long? = null, limit: Int = Int.MAX_VALUE) = db.recs("SELECT * FROM ledger WHERE date>=? AND date<=? AND amount<>0 " + (when (fund) { null -> ""; 0L -> "AND fund_id IS NULL "; else -> "AND fund_id=$fund " }) + "ORDER BY date DESC, ref DESC LIMIT $limit", from, to)
    /** What there was before this day: what the funds began with and everything written since. */
    fun before(db: Sql, day: String, fund: Long? = null): Long = db.long("SELECT COALESCE(SUM(amount),0) FROM ledger WHERE date<? " + (when (fund) { null -> ""; 0L -> "AND fund_id IS NULL"; else -> "AND fund_id=$fund" }), day) +
        db.long("SELECT COALESCE(SUM(opening),0) FROM fund" + if (fund != null) " WHERE id=$fund" else "")
    fun srcName(src: String) = when (src) { "receipt" -> "Donation"; "fee" -> "Student fee"; "salary" -> "Salary"; "advance" -> "Salary advance"; "meal" -> "Boarding bazaar"; "stock" -> "Kitchen stock"; else -> "Other" }
    fun srcNameBn(src: String) = when (src) { "receipt" -> "দান"; "fee" -> "ছাত্র বেতন"; "salary" -> "বেতন-ভাতা"; "advance" -> "অগ্রিম বেতন"; "meal" -> "বোর্ডিং বাজার"; "stock" -> "রান্নাঘরের মালামাল"; else -> "অন্যান্য" }
}
