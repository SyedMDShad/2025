package bd.shad.madrasa.data

import org.json.JSONObject
import java.io.File

/**
 * Brings over what SYED Madrasa 1.0.x saved (one JSON file per kind of record) into the database, once.
 * The old files are only read, never changed or deleted. Old ids are kept, so every link stays right.
 */
object Legacy {
    val names: List<String> get() = labels.values.toList()
    class Report(val counts: Map<String, Int>, val notes: List<String>) { val total get() = counts.values.sum() }
    private val labels = linkedMapOf("students" to "Students", "staff" to "Teachers and staff", "receipts" to "Donation receipts", "fee_pay" to "Fee payments", "salary_pay" to "Salary entries",
        "attendance" to "Attendance days", "hifz_log" to "Hifz lessons", "exams" to "Exams", "exam_subject" to "Exam subjects", "marks" to "Mark lists", "events" to "Events", "event_program" to "Program items",
        "event_task" to "To-dos", "event_cost" to "Event money entries", "speakers" to "Speakers", "volunteers" to "Volunteers", "posters" to "Posters", "bf_exp" to "Building expenses", "notices" to "Notices",
        "certificates" to "Certificates", "qpapers" to "Question papers", "qp_item" to "Questions", "books" to "Books", "book_issue" to "Book loans", "meals" to "Meal days", "menu" to "Menu days", "stock" to "Kitchen items",
        "stock_move" to "Kitchen entries", "alumni" to "Former students")

    fun found(dir: File): Boolean = dir.listFiles()?.any { it.name.endsWith(".json") || it.name.endsWith(".json.bak") } == true

    private class Old(val id: Long, val f: Map<String, String>) {
        operator fun get(k: String) = f[k]?.trim() ?: ""
        fun link(k: String) = this[k].toLongOrNull() ?: 0L
        fun money(k: String) = Fmt.poisha(this[k]) ?: 0L
        fun dbl(k: String) = Fmt.enDigits(this[k]).replace(",", "").toDoubleOrNull()
        fun num(k: String) = dbl(k)?.toLong()
    }

    fun read(dir: File, db: Sql): Report {
        val notes = ArrayList<String>()
        fun parse(f: File): List<Old>? = if (!f.exists()) null else runCatching {
            val a = JSONObject(f.readText()).getJSONArray("items")
            (0 until a.length()).map { i -> val o = a.getJSONObject(i); val fo = o.optJSONObject("f") ?: JSONObject(); Old(o.getLong("id"), fo.keys().asSequence().associateWith { fo.optString(it) }) }
        }.getOrNull()
        val cache = HashMap<String, List<Old>>()
        fun all(c: String): List<Old> = cache.getOrPut(c) {
            val f = File(dir, "$c.json"); val b = File(dir, "$c.json.bak")
            parse(f) ?: parse(b)?.also { if (f.exists()) notes.add("${labels[c] ?: c}: the last file was damaged, so the copy before it was used.") }
                ?: emptyList<Old>().also { if (f.exists() || b.exists()) notes.add("${labels[c] ?: c}: the old file is damaged and could not be read. It is still kept on the phone.") }
        }.distinctBy { it.id }

        return db.tx {
            // ---------- the madrasa's details ----------
            val prof = all("profile").firstOrNull()?.f ?: emptyMap()
            prof.forEach { (k, v) -> when {
                k.startsWith("seal_") -> Meta.set(db, k, v)
                k == "bfTarget" -> db.exec("UPDATE fund SET target=? WHERE name='Building fund'", Fmt.poisha(v))
                k == "bfName" -> db.exec("UPDATE fund SET purpose=? WHERE name='Building fund'", v)
                else -> Meta.set(db, "p_$k", v)
            } }

            // ---------- names to ids ----------
            val classId = HashMap<String, Long>(); School.classes(db, true).forEach { classId[it["name"]] = it.id }
            fun cls(name: String): Long? = if (name.isBlank()) null else classId.getOrPut(name) { db.insert("INSERT INTO class(name,sort) VALUES(?,?)", name, 1000 + classId.size) }
            val fundId = HashMap<String, Long>(); db.recs("SELECT id,name FROM fund").forEach { fundId[it["name"]] = it.id }
            fun fund(name: String): Long? = if (name.isBlank()) null else fundId.getOrPut(name) { db.insert("INSERT INTO fund(name,sort) VALUES(?,?)", name, 1000 + fundId.size) }
            Meta.set(db, "fee_fund", (fundId["Madrasa"] ?: "").toString())
            val yearIds = HashMap<Int, Long>(); db.recs("SELECT id,name FROM year").forEach { y -> y["name"].toIntOrNull()?.let { yearIds[it] = y.id } }
            fun year(y: Int): Long = yearIds.getOrPut(y) { db.insert("INSERT INTO year(name,start,finish) VALUES(?,?,?)", "$y", "$y-01-01", "$y-12-31") }
            val thisYear = School.year(db)
            fun put(t: String, o: Old, vararg p: Pair<String, Any?>) = db.save(t, Rec("id" to o.id, *p))
            fun has(t: String, id: Long): Long? = id.takeIf { it != 0L && db.long("SELECT COUNT(*) FROM $t WHERE id=?", it) > 0 }
            var lost = 0

            // ---------- students and staff ----------
            for (s in all("students")) {
                val done = (s.num("hifzDone") ?: 0).coerceIn(0, 30)
                put("student", s, "name" to s["name"].ifBlank { "No name" }, "name_bn" to s["nameBn"], "father" to s["father"], "mother" to s["mother"], "guardian" to s["guardian"], "relation" to s["relation"],
                    "phone" to s["phone"], "phone2" to s["phone2"], "address" to s["address"], "dob" to s["dob"], "blood" to s["blood"], "admitted" to s["admitted"], "stay" to s["stay"].ifBlank { "Day student" },
                    "photo" to s["photo"], "status" to s["status"].ifBlank { "Studying" }, "notes" to s["notes"], "hifz_para" to s["hifzPara"], "hifz_page" to s["hifzPage"], "hifz_teacher" to s["hifzTeacher"],
                    "hifz_start" to s["hifzStart"], "hifz_note" to s["hifzNote"], "hifz_count" to if (done == 30L) 0 else done)
                if (done == 30L) for (p in 1..30) db.exec("INSERT INTO hifz_para(student_id,para,state) VALUES(?,?,2)", s.id, p)
                cls(s["cls"])?.let { School.enrol(db, s.id, thisYear, it, s.num("roll"), if (s["fee"].isBlank()) null else s.money("fee")) }
            }
            val students = all("students").associateBy { it.id }
            for (s in all("staff")) put("staff", s, "name" to s["name"].ifBlank { "No name" }, "name_bn" to s["nameBn"], "role" to s["role"], "section" to s["section"], "phone" to s["phone"], "salary" to s.money("salary"),
                "joined" to s["joined"], "qualification" to s["qualification"], "blood" to s["blood"], "address" to s["address"], "photo" to s["photo"], "status" to s["status"].ifBlank { "Working" }, "notes" to s["notes"])

            // ---------- attendance: the old file only had who was away; everybody else of the class was present ----------
            for (a in all("attendance").sortedBy { it.id }) {
                val c = cls(a["cls"]); if (c == null || Fmt.parse(a["date"]) == null) { lost++; continue }
                fun ids(k: String) = a[k].split(",").mapNotNull { it.trim().toLongOrNull() }.filter { it in students }.toSet()
                val absent = ids("absent"); val leave = ids("leave") - absent
                val there = students.values.filter { it["cls"] == a["cls"] && (it["status"].isBlank() || it["status"] == "Studying") && (it["admitted"].isBlank() || it["admitted"] <= a["date"]) }.map { it.id }
                School.saveAttendance(db, a["date"], c, there.associateWith { "P" } + absent.associateWith { "A" } + leave.associateWith { "L" })
            }

            // ---------- fees ----------
            val pays = all("fee_pay").sortedWith(compareBy({ it["date"] }, { it.id }))
            val firstMonth = pays.map { it["month"] }.filter { it.length == 7 }.minOrNull()
            val now = Fmt.thisMonth()
            for (m in Fmt.months(minOf(firstMonth ?: now, now), now)) students.values.filter { (it["status"].isBlank() || it["status"] == "Studying") && it.money("fee") > 0 && it["admitted"].take(7) <= m }
                .forEach { db.insert("INSERT INTO charge(student_id,month,kind,amount) VALUES(?,?,?,?)", it.id, m, Money.MONTHLY, it.money("fee")) }
            Meta.set(db, "fee_month", now)
            for (p in pays) {
                val s = has("student", p.link("student")); if (s == null) { lost++; continue }
                val kind = p["kind"].ifBlank { Money.MONTHLY }; val month = p["month"].ifBlank { p["date"].take(7) }.ifBlank { now }; val amt = p.money("amount")
                var c = if (kind == Money.MONTHLY) db.long("SELECT id FROM charge WHERE student_id=? AND month=? AND kind=?", s, month, kind) else 0L
                if (c == 0L) c = db.insert("INSERT INTO charge(student_id,month,kind,amount) VALUES(?,?,?,?)", s, month, kind, if (kind == Money.MONTHLY) maxOf(amt, students[s]?.money("fee") ?: 0) else amt)
                val no = Meta.nextNo(db, "pay"); Meta.usedNo(db, "pay", no)
                put("pay", p, "no" to no, "student_id" to s, "date" to p["date"].ifBlank { "$month-01" }, "method" to p["method"].ifBlank { "Cash" }, "note" to p["note"])
                db.insert("INSERT INTO pay_line(pay_id,charge_id,amount) VALUES(?,?,?)", p.id, c, amt)
                val paid = db.long("SELECT SUM(amount) FROM pay_line WHERE charge_id=?", c)
                db.exec("UPDATE charge SET amount=? WHERE id=? AND amount<?", paid, c, paid)
            }

            // ---------- salaries: an advance that was cut from a month becomes an advance and its cut ----------
            for (p in all("salary_pay").sortedBy { it.id }) {
                val t = has("staff", p.link("staff")); if (t == null || p["month"].length != 7) { lost++; continue }
                if (db.long("SELECT COUNT(*) FROM salary WHERE staff_id=? AND month=?", t, p["month"]) > 0) { lost++; continue }
                put("salary", p, "staff_id" to t, "month" to p["month"], "basic" to p.money("basic"), "bonus" to p.money("bonus"), "cut" to p.money("deduction"), "advance_cut" to p.money("advance"),
                    "paid" to if (p["paid"] == "1") 1 else 0, "paid_on" to p["date"].ifBlank { p["month"] + "-01" }, "method" to p["method"].ifBlank { "Cash" }, "note" to p["note"])
                if (p.money("advance") > 0) db.insert("INSERT INTO advance(staff_id,date,amount,note) VALUES(?,?,?,?)", t, p["month"] + "-01", p.money("advance"), "From the old salary sheet")
            }

            // ---------- mahfil ----------
            for (e in all("events")) put("event", e, "title" to e["title"].ifBlank { "Event" }, "title_bn" to e["titleBn"], "kind" to e["kind"], "date" to e["date"], "end_date" to e["endDate"], "start" to e["start"], "finish" to e["end"],
                "venue" to e["venue"], "president" to e["president"], "chief" to e["chief"], "organizer" to e["organizer"], "contact" to e["contact"], "budget" to e.money("budget"), "notes" to e["about"])
            fun ev(o: Old) = has("event", o.link("event"))
            for (x in all("event_program")) { val e = ev(x); if (e == null) lost++ else put("event_program", x, "event_id" to e, "time" to x["time"], "item" to x["item"], "by_name" to x["by"]) }
            for (x in all("event_task")) { val e = ev(x); if (e == null) lost++ else put("event_task", x, "event_id" to e, "task" to x["task"], "who" to x["who"], "due" to x["due"], "done" to if (x["done"] == "1") 1 else 0) }
            for (x in all("event_cost")) put("money", x, "dir" to if (x["kind"] == "Income") "in" else "out", "date" to x["date"].ifBlank { Fmt.today() }, "item" to x["item"].ifBlank { "Event" }, "category" to "Mahfil and events", "amount" to x.money("amount"), "event_id" to (ev(x) ?: ""))
            for (x in all("speakers")) put("speaker", x, "event_id" to (ev(x) ?: ""), "honor" to x["honor"], "name" to x["name"].ifBlank { "No name" }, "name_bn" to x["nameBn"], "origin" to x["from"], "phone" to x["phone"], "role" to x["role"].ifBlank { "Speaker" },
                "topic" to x["topic"], "day" to x["day"], "slot" to x["slot"], "hadiya" to x.money("hadiya"), "travel" to x["travel"], "status" to x["status"].ifBlank { "Planned" }, "notes" to x["notes"])
            for (x in all("volunteers")) put("volunteer", x, "event_id" to (ev(x) ?: ""), "name" to x["name"].ifBlank { "No name" }, "phone" to x["phone"], "team" to x["team"], "leader" to if (x["leader"] == "1") 1 else 0, "shift" to x["shift"], "notes" to x["notes"])
            for (x in all("posters")) put("poster", x, "event_id" to (ev(x) ?: ""), "title" to x["title"], "data" to JSONObject(x.f as Map<*, *>).toString())

            // ---------- money ----------
            val seen = HashSet<Long>()
            for (r in all("receipts").sortedBy { it.id }) {
                val no = r.num("no")?.takeIf { it > 0 } ?: Meta.nextNo(db, "receipt")
                if (!seen.add(no)) notes.add("Donation receipt no. $no was used more than once. Both were kept; please check them.")
                Meta.usedNo(db, "receipt", no)
                val bad = r.money("amount") <= 0
                put("receipt", r, "no" to no, "date" to r["date"].ifBlank { Fmt.today() }, "donor" to r["donor"].ifBlank { "No name" }, "phone" to r["phone"], "address" to r["address"], "fund_id" to (fund(r["fund"]) ?: ""), "amount" to r.money("amount"),
                    "method" to r["method"].ifBlank { "Cash" }, "txn" to r["txn"], "event_id" to (ev(r) ?: ""), "by_name" to r["by"], "notes" to r["notes"])
                if (bad) notes.add("Donation receipt no. $no had no readable amount (\"${r["amount"]}\").")
            }
            for (x in all("bf_exp")) put("money", x, "dir" to "out", "date" to x["date"].ifBlank { Fmt.today() }, "item" to x["item"].ifBlank { "Building work" }, "category" to "Building work", "fund_id" to (fundId["Building fund"] ?: ""), "amount" to x.money("amount"), "person" to x["vendor"], "notes" to x["notes"])

            // ---------- hifz ----------
            for (x in all("hifz_log")) { val s = has("student", x.link("student")); if (s == null) lost++ else put("hifz_log", x, "student_id" to s, "date" to x["date"].ifBlank { Fmt.today() }, "sabaq" to x["sabaq"], "sabqi" to x["sabqi"], "manzil" to x["manzil"],
                "mistakes" to (x.num("mistakes") ?: ""), "grade" to x["grade"], "note" to x["note"]) }

            // ---------- exams: old ones were made class by class; the same exam of several classes becomes one ----------
            val merged = HashMap<Triple<String, Long, String>, MutableList<Pair<Long, Long>>>(); val examOf = HashMap<Long, Pair<Long, Long>>()
            for (e in all("exams").sortedBy { it.id }) {
                val c = cls(e["cls"]); if (c == null) { lost++; continue }
                val y = e.num("year")?.toInt()?.takeIf { it in 1950..2200 }?.let { year(it) } ?: thisYear
                val key = Triple(e["name"].lowercase(), y, e["date"])
                val hit = merged.getOrPut(key) { mutableListOf() }.let { l -> l.firstOrNull()?.first?.takeIf { id -> l.none { it.second == c } && id != 0L } }
                val id = hit ?: put("exam", e, "name" to e["name"].ifBlank { "Exam" }, "year_id" to y, "date" to e["date"])
                merged.getValue(key).add(id to c); examOf[e.id] = id to c
                db.exec("INSERT OR IGNORE INTO exam_class(exam_id,class_id) VALUES(?,?)", id, c)
            }
            val fullOf = HashSet<Long>()
            for (x in all("exam_subject").sortedBy { it.id }) { val e = examOf[x.link("exam")]; if (e == null) { lost++; continue }
                val full = x.dbl("full")?.takeIf { it > 0 } ?: 100.0
                put("exam_subject", x, "exam_id" to e.first, "class_id" to e.second, "name" to x["subject"].ifBlank { "Subject" }, "full_marks" to full, "pass_marks" to (x.dbl("pass")?.takeIf { it > 0 } ?: (full * 0.33)), "sort" to fullOf.size); fullOf.add(x.id) }
            for (m in all("marks")) {
                val s = has("student", m.link("student")); val e = examOf[m.link("exam")]; if (s == null || e == null) { lost++; continue }
                m.f.filterKeys { it.startsWith("s_") }.forEach { (k, v) -> val b = k.drop(2).toLongOrNull(); if (b != null && b in fullOf && v.isNotBlank()) School.setMark(db, b, s, v) }
                val y = db.long("SELECT year_id FROM exam WHERE id=?", e.first)
                if (db.long("SELECT COUNT(*) FROM enrol WHERE student_id=? AND year_id=?", s, y) == 0L) { School.enrol(db, s, y, e.second, null, null); db.exec("UPDATE enrol SET outcome='Finished' WHERE student_id=? AND year_id=?", s, y) }
            }

            // ---------- the rest ----------
            for (x in all("notices")) put("notice", x, "no" to x["no"], "date" to x["date"], "audience" to x["to"].ifBlank { "All" }, "title" to x["title"].ifBlank { "Notice" }, "body" to x["body"], "signer" to x["signer"])
            for (x in all("certificates")) { val s = has("student", x.link("student")); x.num("no")?.let { Meta.usedNo(db, "certificate", it) }
                put("certificate", x, "no" to (x.num("no") ?: ""), "kind" to x["kind"].ifBlank { "Testimonial" }, "student_id" to (s ?: ""), "person" to x["person"], "class_name" to (s?.let { students[it]?.get("cls") } ?: ""), "extra" to x["extra"], "date" to x["date"]) }
            for (x in all("qpapers")) put("qpaper", x, "exam" to x["exam"].ifBlank { "Exam" }, "class_id" to (cls(x["cls"]) ?: ""), "subject" to x["subject"].ifBlank { "Subject" }, "full_marks" to x["full"], "time" to x["time"], "note" to x["note"])
            all("qp_item").sortedBy { it.id }.forEachIndexed { i, x -> val p = has("qpaper", x.link("paper")); if (p == null) lost++ else put("qp_item", x, "paper_id" to p, "section" to x["section"], "q" to x["q"], "marks" to x["marks"], "sort" to i) }
            for (x in all("books")) put("book", x, "title" to x["title"].ifBlank { "Book" }, "author" to x["author"], "category" to x["category"], "copies" to maxOf(1L, x.num("copies") ?: 1), "shelf" to x["shelf"], "notes" to x["notes"])
            for (x in all("book_issue")) { val b = has("book", x.link("book")); if (b == null) lost++ else put("loan", x, "book_id" to b, "student_id" to (has("student", x.link("student")) ?: ""), "person" to x["person"], "issued" to x["issued"], "due" to x["due"], "returned" to x["returned"]) }
            for (x in all("meals")) put("meal", x, "date" to x["date"].ifBlank { Fmt.today() }, "b" to (x.num("b") ?: ""), "l" to (x.num("l") ?: ""), "d" to (x.num("d") ?: ""), "items" to x["items"], "cost" to x.money("cost"), "notes" to x["notes"])
            all("menu").groupBy { Fmt.daysEn.indexOf(it["day"]) }.forEach { (d, l) -> if (d < 0) lost += l.size else {
                fun j(k: String) = l.map { it[k] }.filter { it.isNotBlank() }.distinct().joinToString(" / ")
                db.exec("INSERT OR REPLACE INTO menu(day,b,l,d,notes) VALUES(?,?,?,?,?)", d, j("b"), j("l"), j("d"), j("notes")) } }
            for (x in all("stock")) put("stock", x, "name" to x["name"].ifBlank { "Item" }, "unit" to x["unit"].ifBlank { "kg" }, "low" to (x.dbl("min") ?: ""), "notes" to x["notes"])
            for (x in all("stock_move")) { val k = has("stock", x.link("item")); if (k == null) lost++ else put("stock_move", x, "stock_id" to k, "dir" to x["kind"].ifBlank { "In" }, "qty" to (x.dbl("qty") ?: 0.0), "date" to x["date"], "cost" to x.money("cost"), "note" to x["note"]) }
            for (x in all("alumni")) put("alumni", x, "name" to x["name"].ifBlank { "No name" }, "batch" to x["batch"], "finished" to x["finished"], "now_doing" to x["now"], "phone" to x["phone"], "address" to x["address"], "notes" to x["notes"])

            if (lost > 0) notes.add("$lost loose entries belonged to something that had been deleted in the old app, so they had no place to go.")
            Report(labels.mapNotNull { (k, l) -> all(k).size.takeIf { it > 0 }?.let { l to it } }.toMap(LinkedHashMap()), notes.distinct())
        }
    }
}
