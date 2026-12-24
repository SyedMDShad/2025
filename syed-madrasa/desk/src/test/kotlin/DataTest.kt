import bd.shad.madrasa.data.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DataTest {
    private lateinit var dir: File
    private fun on(d: String) { Fmt.fixedToday = LocalDate.parse(d) }
    @Before fun up() { dir = Files.createTempDirectory("m").toFile(); on("2026-12-24") }
    @After fun down() { Data.stop(); dir.deleteRecursively(); Fmt.fixedToday = null }
    private fun start(old: Boolean = true) { if (old) OldData.write(File(dir, "data")); Data.start(dir) { JdbcSql(it) } }
    private fun restart() { Data.stop(); Data.start(dir) { JdbcSql(it) } }
    private fun n(t: String) = Data.read { long("SELECT COUNT(*) FROM $t") }

    @Test fun oldRecordsComeOver() {
        start()
        val r = Data.moved!!
        assertEquals(45, r.counts["Students"]); assertEquals(45, n("student")); assertEquals(30, n("receipt")); assertEquals(5, n("staff"))
        assertEquals("Darul Uloom Test Madrasa", Data.read { Meta.get(this, "p_nameEn") }); assertEquals("Violet", Data.read { Meta.get(this, "seal_ink") })
        // links and ids
        val s = Data.read { School.studying(this) }; assertEquals(44, s.size); assertEquals("Hifz", s.first()["cls"])
        assertEquals(120000, s.first { it["name"] == "Tanvir Hasan" }.long("fee"))
        // money to the last poisha
        assertEquals(30 * 31 / 2 * 500 * 100L, Data.read { long("SELECT SUM(amount) FROM receipt") })
        assertEquals(650050, Data.read { long("SELECT amount FROM money WHERE item='500 bricks'") })
        assertEquals(50000000, Data.read { long("SELECT target FROM fund WHERE name='Building fund'") })
        assertTrue(r.notes.any { it.contains("29") }); assertTrue(r.notes.any { it.contains("loose") })
        assertEquals(30L, Data.read { Meta.nextNo(this, "receipt") })
        // same exam of two classes became one, the old year's exam stands alone
        assertEquals(2, n("exam")); assertEquals(3, n("exam_class"))
        // attendance only for who was admitted by then
        val c = Data.read { long("SELECT id FROM class WHERE name='Hifz'") }
        val d2 = Data.read { School.attendance(this, "2026-12-02", c) }!!; val d12 = Data.read { School.attendance(this, "2026-12-12", c) }!!
        assertTrue(d12.size > d2.size); assertTrue(d12.values.contains("A"))
        assertEquals("Khichuri / Ruti", Data.read { str("SELECT b FROM menu WHERE day=0") })
        assertEquals(30, Data.read { School.hifzDone(this, s.first { it["name"] == "Abdur Rahim" }.id) })
        // the old files are still there and the move happens once
        assertTrue(File(dir, "data/students.json").exists()); restart(); assertEquals(45, n("student")); assertNull(Data.moved)
    }

    @Test fun damagedOldFileUsesTheCopy() {
        OldData.write(File(dir, "data"))
        val f = File(dir, "data/students.json"); f.copyTo(File(dir, "data/students.json.bak")); f.writeText("{\"v\":1,\"items\":[{")
        File(dir, "data/alumni.json").writeText("garbage")
        start(false); assertEquals(45, n("student")); assertTrue(Data.moved!!.notes.any { it.startsWith("Students") }); assertTrue(Data.moved!!.notes.any { it.startsWith("Former students") })
    }

    @Test fun feesAndDues() {
        start(); val db = Data.db
        val t = School.studying(db).first { it["name"] == "Tanvir Hasan" }
        assertEquals(0, Money.charges(db, t.id).first { it["month"] == "2026-11" }.long("due"))
        assertEquals(120000, Money.dueOf(db, t.id))
        // a fee change does not touch old months, and the next month uses it
        Data.write { School.saveStudent(this, Rec("id" to t.id, "name" to t["name"], "class_id" to t["class_id"], "roll" to t["roll"], "own_fee" to 150000)); Money.feeChanged(this, t.id) }
        assertEquals(150000, Money.dueOf(db, t.id))
        on("2027-03-02"); Data.write { Money.writeMonths(this) }
        assertEquals(4 * 150000L, Money.dueOf(db, t.id)); Data.write { Money.writeMonths(this) }; assertEquals(4 * 150000L, Money.dueOf(db, t.id))
        val due = Money.charges(db, t.id).filter { it.long("due") > 0 }
        val p = Data.write { Money.takePayment(this, t.id, "2027-03-02", "Cash", "", "", "", due.take(2).map { Money.Line(it.id, "", "", it.long("due")) } + Money.Line(0, "2027-04", Money.MONTHLY, 150000) + Money.Line(0, "2027-03", "Exam fee", 20000)) }
        assertEquals(2 * 150000L, Money.dueOf(db, t.id)); assertEquals(470000, Money.payment(db, p)!!.long("amount"))
        assertEquals(470000, Money.sum(db, "2027-03-01", "2027-03-31").income)
        Data.write { Money.cancel(this, "pay", p, "wrong student") }
        assertEquals(0, Money.sum(db, "2027-03-01", "2027-03-31").income); assertEquals(4 * 150000L, Money.dueOf(db, t.id))
        assertEquals(Money.payment(db, p)!!.long("no") + 1, Meta.nextNo(db, "pay"))
        val l = Money.feeList(db, "2027-03"); assertEquals(44, l.size); assertEquals(150000, l.first { it.id == t.id }.long("due_now")); assertEquals(4 * 150000L, l.first { it.id == t.id }.long("due"))
    }

    @Test fun salaryAndAdvance() {
        start(); val db = Data.db
        val nov = Money.salarySheet(db, "2026-11"); val paid = nov.first { it.yes("paid") }
        assertEquals(850000, paid.long("net")); assertEquals(0, paid.long("advance_left"))
        val sh = Money.salarySheet(db, "2026-12"); assertEquals(5, sh.size)
        val m = Data.read { long("SELECT id FROM fund WHERE name='Mosque'") }; val md = Data.read { long("SELECT id FROM fund WHERE name='Madrasa'") }
        val mu = sh.first { it["role"] == "Muazzin" }
        Data.write { save("staff", Rec("id" to mu.id, "fund_id" to md, "fund2_id" to m, "fund2_amount" to 500000)); insert("INSERT INTO advance(staff_id,date,amount) VALUES(?,?,?)", mu.id, "2026-12-05", 300000)
            Money.saveSalary(this, mu.id, "2026-12", Rec("basic" to 1000000, "advance_cut" to 100000, "paid" to 1, "paid_on" to "2026-12-24")) }
        assertEquals(200000, Money.salarySheet(db, "2026-12").first { it.id == mu.id }.long("advance_left"))
        val f = Money.funds(db); val before = 0L
        assertEquals(500000L, Data.read { long("SELECT SUM(-amount) FROM ledger WHERE src='salary' AND fund_id=$m") } - before)
        assertEquals(400000L, Data.read { long("SELECT SUM(-amount) FROM ledger WHERE src='salary' AND fund_id=$md") })
        assertEquals(f.sumOf { it.long("left") }, Money.sum(db, "", "9999").balance)
    }

    @Test fun newYearKeepsTheOldOne() {
        start(); val db = Data.db; val y1 = School.year(db)
        val six = db.long("SELECT id FROM class WHERE name='Class 6'"); val seven = db.long("SELECT id FROM class WHERE name='Class 7'")
        val ex = db.long("SELECT id FROM exam WHERE year_id=?", y1); val before = School.results(db, ex, six).map { it.student.id to it.position }
        assertEquals(listOf("pass", "pass", "pass", "pass", "fail", "fail", "missing").sorted().size, before.size)
        val moves = School.studying(db).map { s -> when { s.long("class_id") == six -> School.Move(s.id, "Promoted", seven, s["roll"].toLong()); s["name"] == "Abdur Rahim" -> School.Move(s.id, "Completed", 0, null); else -> School.Move(s.id, "Same class", s.long("class_id"), s["roll"].toLongOrNull()) } }
        Data.write { School.startYear(this, "2027", "2027-01-01", "2027-12-31", moves) }
        assertEquals(0, School.studying(db, six).size); assertTrue(School.studying(db, seven).isNotEmpty())
        assertEquals(before, School.results(db, ex, six).map { it.student.id to it.position })
        assertEquals(before.size, School.studying(db, six, y1).size)
        assertEquals(1, db.long("SELECT COUNT(*) FROM alumni WHERE name='Abdur Rahim'"))
        assertEquals(y1, School.yearOf(db, "2026-12-28")); assertEquals(43, School.studying(db).size)
    }

    @Test fun deleteAndPutBack() {
        start(); val db = Data.db; val s = School.studying(db).first { it["name"] == "Tanvir Hasan" }
        fun all() = listOf("student", "enrol", "att_mark", "charge", "pay", "pay_line", "hifz_log", "hifz_para", "loan", "certificate").associateWith { n(it) }
        val a = all(); val due = Money.dueOf(db, s.id); val bal = Money.sum(db, "", "9999")
        Data.write { Trash.remove(this, "student", s.id, "Student", s["name"]) }
        assertEquals(44, n("student")); assertNotEquals(a, all())
        Data.write { Trash.putBack(this, db.long("SELECT id FROM trash")) }
        assertEquals(a, all()); assertEquals(due, Money.dueOf(db, s.id)); assertEquals(bal, Money.sum(db, "", "9999")); assertEquals(0, n("trash"))
        val e = db.long("SELECT id FROM event"); val sp = db.long("SELECT COUNT(*) FROM speaker WHERE event_id=?", e)
        Data.write { Trash.remove(this, "event", e, "Event", "x") }; assertEquals(0, db.long("SELECT COUNT(*) FROM speaker WHERE event_id=?", e))
        Data.write { Trash.putBack(this, db.long("SELECT id FROM trash")) }; assertEquals(sp, db.long("SELECT COUNT(*) FROM speaker WHERE event_id=?", e))
    }

    @Test fun backupAndRestore() {
        start(); File(Data.photos, "photo_1.jpg").writeText("x")
        val z = ByteArrayOutputStream(); Data.export(z)
        Data.write { exec("DELETE FROM receipt") }; File(Data.photos, "photo_1.jpg").delete()
        Data.restore(z.toByteArray().inputStream()); assertEquals(30, n("receipt")); assertTrue(File(Data.photos, "photo_1.jpg").exists())
        assertTrue(Data.copies().any { it.name.startsWith("before-restore") })
        // a damaged file or another zip changes nothing
        val bad = z.toByteArray().copyOf(z.size() / 2)
        assertThrows(Throwable::class.java) { Data.restore(bad.inputStream()) }; assertEquals(30, n("receipt"))
        assertThrows(Throwable::class.java) { Data.restore("hello".toByteArray().inputStream()) }; assertEquals(30, n("receipt"))
        // the copy of what was there before can be put back too
        Data.restore(Data.copies().first { it.name.startsWith("before-restore") }.inputStream()); restart()
    }
    @Test fun oldBackupFileWorks() {
        val old = File(dir, "old"); OldData.write(old); val z = ByteArrayOutputStream()
        ZipOutputStream(z).use { o -> old.listFiles()!!.forEach { o.putNextEntry(ZipEntry("data/" + it.name)); o.write(it.readBytes()); o.closeEntry() }; o.putNextEntry(ZipEntry("syed-madrasa.txt")); o.closeEntry() }
        Data.start(File(dir, "new").apply { mkdirs() }) { JdbcSql(it) }; assertEquals(0, n("student"))
        Data.restore(z.toByteArray().inputStream()); assertEquals(45, n("student")); assertEquals(30, n("receipt"))
    }
    @Test fun restoreCutHalfWayIsFinishedNextTime() {
        start(); val z = ByteArrayOutputStream(); Data.export(z); val snap = File(dir, "madrasa.db").readBytes()
        Data.write { exec("DELETE FROM receipt") }; Data.stop()
        File(dir, "restore-ready").mkdirs(); File(dir, "restore-ready/madrasa.db").writeBytes(snap); Data.start(dir) { JdbcSql(it) }
        assertEquals(30, n("receipt")); assertFalse(File(dir, "restore-ready").exists())
    }
    @Test fun failedWriteChangesNothing() { start(); val a = n("receipt"); runCatching { Data.write { exec("DELETE FROM receipt"); error("x") } }; assertEquals(a, n("receipt")) }
    @Test fun dailyCopy() { start(); var got = 0; assertTrue(Data.daily { _, w -> w(ByteArrayOutputStream()); got++ }); Data.daily { _, _ -> got++ }; assertEquals(1, got); assertEquals(1, Data.copies().size); assertFalse(run { on("2026-12-25"); Data.daily { _, _ -> error("gone") } }) }

    @Test fun manyRecordsStayFast() {
        start(false)
        Data.write { val c = School.classes(this).map { it.id }; repeat(1500) { i -> School.saveStudent(this, Rec("name" to "Student $i", "class_id" to c[i % 11], "roll" to i / 11 + 1, "own_fee" to 50000)) }
            repeat(20000) { i -> insert("INSERT INTO receipt(no,date,donor,fund_id,amount) VALUES(?,?,?,?,?)", i + 1, "20%02d-%02d-%02d".format(20 + i % 7, i % 12 + 1, i % 28 + 1), "Donor $i", i % 10 + 1, 10000) }
            val s = School.studying(this); repeat(300) { d -> val day = Fmt.plusDays("2026-01-01", d.toLong()); for (k in c.take(11)) School.saveAttendance(this, day, k, s.filter { it.long("class_id") == k }.associate { it.id to "P" }) }; Money.writeMonths(this) }
        fun ms(what: String, max: Long, f: () -> Unit) { f(); val t = System.nanoTime(); f(); val m = (System.nanoTime() - t) / 1_000_000; println("$what: $m ms"); assertTrue("$what took $m ms", m < max) }
        val db = Data.db
        ms("class list", 300) { School.studying(db) }; ms("fees", 400) { Money.feeList(db, "2026-12") }; ms("month", 300) { Money.bySource(db, "2026-12-01", "2026-12-31") }; ms("funds", 400) { Money.funds(db) }
        ms("one attendance day", 100) { val c = School.usedClasses(db).first().id; val m = School.attendance(db, "2026-03-03", c)!!; Data.write { School.saveAttendance(this, "2026-03-03", c, m) } }
        ms("student attendance", 50) { School.attendanceOf(db, School.studying(db, 1).first().id, "2026-01-01", "2026-12-31") }
    }
    @Test fun words() {
        assertEquals("এক লক্ষ পঁচিশ হাজার টাকা মাত্র", Fmt.wordsBn(12500000)); assertEquals("One Lakh Twenty Five Thousand Taka Only", Fmt.wordsEn(12500000)); assertEquals("1,25,000", Fmt.num(12500000)); assertEquals("12.50", Fmt.num(1250))
        assertEquals(50000L, Fmt.poisha("৫০০")); assertEquals(120050L, Fmt.poisha("1,200.5")); assertNull(Fmt.poisha("abc")); assertEquals("Friday", Fmt.dayName("2026-12-25"))
    }

    @Test fun unusedPhotosWaitAndComeBack() {
        start(); val s = Data.read { long("SELECT MIN(id) FROM student") }
        val f = File(Data.photos, "photo_9.jpg").apply { writeText("x"); setLastModified(1) }; Data.write { exec("UPDATE student SET photo='photo_9.jpg' WHERE id=?", s) }
        val z = ByteArrayOutputStream(); Data.export(z, withPhotos = false)
        Data.write { exec("UPDATE student SET photo='' WHERE id=?", s) }; Data.daily(null); assertEquals(false, f.exists())
        Data.restore(z.toByteArray().inputStream()); assertEquals(true, f.exists())
    }
}
