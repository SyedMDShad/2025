import bd.shad.madrasa.data.*
import bd.shad.madrasa.paper.Desk
import bd.shad.madrasa.paper.Paper
import bd.shad.madrasa.ui.Kinds
import java.io.File

/** Every paper, in both languages, as web pages to look at. */
object Sheets { @JvmStatic fun main(a: Array<String>) { for (lang in listOf("bn", "en")) {
    bench(File("/tmp/bench-paper"), true); val out = File("/tmp/papers/$lang").apply { deleteRecursively(); mkdirs() }
    Data.write { Meta.set(this, "p_printLang", lang); val s = recs("SELECT id FROM student WHERE name='Tanvir Hasan'").first().id; save("student", Rec("id" to s, "mother" to "Mother 2", "dob" to "2012-03-04", "guardian" to "Uncle 2", "relation" to "Uncle"))
        Money.takePayment(this, s, "2026-12-24", "bKash", "TX1", "Office", "", Money.charges(this, s).filter { it.long("due") > 0 }.map { Money.Line(it.id, it["month"], it["kind"], it.long("due")) }.ifEmpty { return@write })
        listOf("Testimonial", "Character certificate", "Studying certificate", "Appreciation", "Participation").forEachIndexed { i, k -> insert("INSERT INTO certificate(no,kind,student_id,person,class_name,extra,date) VALUES(?,?,?,?,?,?,?)", i + 2, k, if (i < 3) s else null, if (i < 3) "" else "Karim Uddin", if (i < 3) "Hifz" else "", if (i == 3) "helping at the mahfil" else if (i == 4) "Annual Waz Mahfil 2027" else if (i == 0) "Dakhil 2026, GPA 5.00" else "", "2026-12-24") } }
    val d = Desk(Data.db); val db = Data.db; fun one(q: String) = db.recs(q).first()
    fun st(n: String) = School.student(db, one("SELECT id FROM student WHERE name='$n'").id)!!
    val ex = db.long("SELECT exam_id FROM exam_class ec JOIN class c ON c.id=ec.class_id WHERE c.name='Class 6'"); val c6 = db.long("SELECT id FROM class WHERE name='Class 6'"); val hz = db.long("SELECT id FROM class WHERE name='Hifz'"); val ev = one("SELECT * FROM event")
    fun list(k: String) = d.list(db, Kinds[k], db.recs("SELECT * FROM (${Kinds[k].sql}) ORDER BY ${Kinds[k].order}"), "2026")
    val l = listOf<Pair<String, () -> Paper>>("receipt" to { d.receipt(db, one("SELECT * FROM (${Kinds["receipt"].sql}) WHERE no=5")) }, "feereceipt" to { d.feeReceipt(db, db.long("SELECT MAX(id) FROM pay")) }, "student" to { d.student(db, st("Tanvir Hasan")) }, "idcards" to { d.idCards(db, School.studying(db).take(12), false) }, "staffcards" to { d.idCards(db, db.recs("SELECT * FROM staff"), true) },
        "attendance" to { d.attendanceMonth(db, "2026-12", hz) }, "hifzall" to { d.hifzAll(db, School.hifzStudents(db)) }, "hifz1" to { d.hifzStudent(db, st("Tanvir Hasan")) }, "marksheet" to { d.marksheets(db, ex, c6, 0) }, "results" to { d.resultSheet(db, ex, c6) }, "qpaper" to { d.qpaper(db, one("SELECT * FROM (${Kinds["qpaper"].sql})")) },
        "sanad" to { d.certificate(db, one("SELECT * FROM certificate WHERE no=1")) }, "cert2" to { d.certificate(db, one("SELECT * FROM certificate WHERE no=2")) }, "cert3" to { d.certificate(db, one("SELECT * FROM certificate WHERE no=3")) }, "cert4" to { d.certificate(db, one("SELECT * FROM certificate WHERE no=4")) }, "cert5" to { d.certificate(db, one("SELECT * FROM certificate WHERE no=5")) }, "cert6" to { d.certificate(db, one("SELECT * FROM certificate WHERE no=6")) },
        "fees" to { d.fees(db, "2026-12", 0) }, "feehistory" to { d.feeHistory(db, st("Tanvir Hasan")) }, "salary" to { d.salary(db, "2026-11") }, "accounts" to { d.accounts(db, "2026-12-01", "2026-12-31", false) }, "cashbook" to { d.cashBook(db, Money.book(db, "2026-12-01", "2026-12-31").reversed(), "December 2026", Money.before(db, "2026-12-01")) }, "funds" to { d.funds(db) }, "fund" to { d.fundStatement(db, Money.funds(db).first { it["name"] == "Building fund" }) },
        "program" to { d.eventProgram(db, ev) }, "eventmoney" to { d.eventMoney(db, ev) }, "notice" to { d.notice(db, one("SELECT * FROM notice")) }, "menu" to { d.menu(db) }, "l-staff" to { list("staff") }, "l-receipt" to { list("receipt") }, "l-money" to { list("money") }, "l-speaker" to { list("speaker") }, "l-meal" to { list("meal") }, "l-stock" to { list("stock") }, "l-book" to { list("book") })
    l.forEach { (n, f) -> try { val p = f(); File(out, (if (p.landscape) "L-" else "P-") + n + ".html").writeText(p.html.replace("https://madrasa.app/fonts/", "file:///home/claude/2025/syed-madrasa/core/assets/fonts/")) } catch (e: Throwable) { println("$lang $n: $e"); e.printStackTrace() } }
    println("$lang ${l.size}") } ; kotlin.system.exitProcess(0) } }
