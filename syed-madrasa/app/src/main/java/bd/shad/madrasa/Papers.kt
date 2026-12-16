package bd.shad.madrasa

import bd.shad.madrasa.Docs.cls
import bd.shad.madrasa.Docs.d
import bd.shad.madrasa.Docs.letterhead
import bd.shad.madrasa.Docs.money
import bd.shad.madrasa.Docs.n
import bd.shad.madrasa.Docs.page
import bd.shad.madrasa.Docs.t

/** More printed papers: marksheets, certificates, ID cards, sheets for each month. */
object Papers {
    private fun foot() = "<div class='foot'>${t("Printed", "মুদ্রণ")}: ${d(Fmt.today())}</div>"
    private fun mon(m: String) = if (Docs.bn) Fmt.monthBn(m) else Fmt.month(m)
    private fun nm(r: Rec) = if (Docs.bn && r["nameBn"].isNotBlank()) r["nameBn"] else r["name"]
    private fun principal() = Db.profile()["principal"].ifBlank { t("Principal", "মুহতামিম") }

    // ---------- student profile / admission record ----------
    fun student(s: Rec) {
        val photo = Printer.photoData(s["photo"])
        val rows = listOf(
            t("Name", "নাম") to nm(s), t("Class", "শ্রেণি") to cls(s["cls"]), t("Roll", "রোল") to n(s["roll"]),
            t("Father", "পিতার নাম") to s["father"], t("Mother", "মাতার নাম") to s["mother"],
            t("Guardian", "অভিভাবক") to listOf(s["guardian"], s["relation"]).filter { it.isNotBlank() }.joinToString(", "),
            t("Phone", "মোবাইল") to n(listOf(s["phone"], s["phone2"]).filter { it.isNotBlank() }.joinToString(", ")),
            t("Address", "ঠিকানা") to s["address"], t("Date of birth", "জন্ম তারিখ") to d(s["dob"]),
            t("Blood group", "রক্তের গ্রুপ") to s["blood"], t("Admitted", "ভর্তির তারিখ") to d(s["admitted"]),
            t("Stays", "অবস্থান") to s["stay"], t("Monthly fee", "মাসিক বেতন") to (if (s.num("fee") > 0) money(s.num("fee")) else ""),
            t("Status", "অবস্থা") to s["status"], t("Notes", "মন্তব্য") to s["notes"]
        ).filter { it.second.isNotBlank() }
        val body = letterhead() + "<h2><span>${t("Student information", "ছাত্রের তথ্য")}</span></h2>" +
            (if (photo.isNotBlank()) "<div style='text-align:center'><img src='$photo' style='width:110px;height:130px;object-fit:cover;border:1px solid #999;border-radius:6px'></div>" else "") +
            "<table>" + rows.joinToString("") { "<tr><th style='width:32%'>${esc(it.first)}</th><td>${esc(it.second)}</td></tr>" } + "</table>" +
            "<div class='sign'><div>${t("Guardian", "অভিভাবকের স্বাক্ষর")}</div><div>${esc(principal())}</div></div>" + foot()
        Printer.print(s["name"], page(s["name"], body))
    }

    // ---------- marksheet ----------
    private fun markTable(r: Logic.Result): String {
        val rows = r.marks.joinToString("") { m ->
            "<tr><td>${esc(m.subject["subject"])}</td><td class='c'>${n(Fmt.num(m.subject.num("full")))}</td>" +
                "<td class='c'>${if (m.absent) t("Absent", "অনুপস্থিত") else n(m.raw)}</td><td class='c'>${m.grade}</td><td class='c'>${n(String.format("%.2f", m.point))}</td></tr>"
        }
        return "<table><tr><th>${t("Subject", "বিষয়")}</th><th class='c'>${t("Full", "পূর্ণমান")}</th><th class='c'>${t("Marks", "প্রাপ্ত নম্বর")}</th><th class='c'>${t("Grade", "গ্রেড")}</th><th class='c'>${t("Point", "পয়েন্ট")}</th></tr>$rows" +
            "<tr><th>${t("Total", "মোট")}</th><th class='c'>${n(Fmt.num(r.full))}</th><th class='c'>${n(Fmt.num(r.total))}</th><th class='c'>${r.grade}</th><th class='c'>${n(String.format("%.2f", r.gpa))}</th></tr></table>"
    }

    private fun sheet(exam: Rec, r: Logic.Result, count: Int): String {
        val s = r.student
        return "<div class='pb'>" + letterhead(true) + "<h2><span>${t("Marksheet", "নম্বরপত্র")}</span></h2>" +
            "<div style='text-align:center;margin-bottom:8px'><b>${esc(exam["name"])}</b></div>" +
            "<table><tr><th style='width:25%'>${t("Name", "নাম")}</th><td>${esc(nm(s))}</td><th style='width:15%'>${t("Roll", "রোল")}</th><td>${n(s["roll"])}</td></tr>" +
            "<tr><th>${t("Father", "পিতা")}</th><td>${esc(s["father"])}</td><th>${t("Class", "শ্রেণি")}</th><td>${esc(cls(s["cls"]))}</td></tr></table><br>" +
            markTable(r) +
            "<table style='margin-top:10px'><tr><th>${t("Result", "ফলাফল")}</th><td>${if (r.fail) t("Failed", "অকৃতকার্য") else t("Passed", "উত্তীর্ণ")}</td>" +
            "<th>${t("GPA", "জিপিএ")}</th><td>${n(String.format("%.2f", r.gpa))}</td><th>${t("Position", "মেধাক্রম")}</th><td>${if (r.fail) "—" else n(r.position.toString()) + " / " + n(count.toString())}</td></tr></table>" +
            "<div class='sign'><div>${t("Class teacher", "শ্রেণি শিক্ষক")}</div><div>${t("Guardian", "অভিভাবক")}</div><div>${esc(principal())}</div></div></div>"
    }

    fun marksheets(exam: Rec, only: Long? = null) {
        val res = Logic.results(exam)
        val list = if (only != null) res.filter { it.student.id == only } else res
        if (list.isEmpty()) { Ui.toast("No students in this class yet"); return }
        val body = list.joinToString("") { sheet(exam, it, res.count { r -> !r.fail }) }
        Printer.print(exam["name"], page(exam["name"], body, ".pb:last-child{page-break-after:auto}"))
    }

    fun tabulation(exam: Rec) {
        val res = Logic.results(exam).sortedWith(compareBy<Logic.Result>({ it.student.int("roll").let { r -> if (r == 0) 9999 else r } }, { it.student["name"] }))
        val subs = Logic.subjects(exam.id)
        val head = "<tr><th>${t("Roll", "রোল")}</th><th>${t("Name", "নাম")}</th>" + subs.joinToString("") { "<th class='c'>${esc(it["subject"])}</th>" } +
            "<th class='c'>${t("Total", "মোট")}</th><th class='c'>${t("GPA", "জিপিএ")}</th><th class='c'>${t("Grade", "গ্রেড")}</th><th class='c'>${t("Position", "মেধা")}</th></tr>"
        val rows = res.joinToString("") { r ->
            "<tr><td class='c'>${n(r.student["roll"])}</td><td>${esc(nm(r.student))}</td>" +
                r.marks.joinToString("") { m -> "<td class='c'${if (m.fail) " style='color:#C81E52'" else ""}>${if (m.absent) "AB" else n(m.raw)}</td>" } +
                "<td class='c'>${n(Fmt.num(r.total))}</td><td class='c'>${n(String.format("%.2f", r.gpa))}</td><td class='c'>${r.grade}</td><td class='c'>${if (r.fail) "—" else n(r.position.toString())}</td></tr>"
        }
        val passed = res.count { !it.fail }
        val body = letterhead(true) + "<h2><span>${t("Result sheet", "ফলাফল তালিকা")}</span></h2>" +
            "<div class='row'><b>${esc(exam["name"])}</b><b>${t("Class", "শ্রেণি")}: ${esc(cls(exam["cls"]))}</b></div>" +
            "<table>$head$rows</table>" +
            "<p>${t("Students", "মোট পরীক্ষার্থী")}: ${n(res.size.toString())} · ${t("Passed", "উত্তীর্ণ")}: ${n(passed.toString())} · ${t("Failed", "অকৃতকার্য")}: ${n((res.size - passed).toString())}</p>" +
            "<div class='sign'><div>${t("Examiner", "পরীক্ষা নিয়ন্ত্রক")}</div><div>${esc(principal())}</div></div>" + foot()
        Printer.print(exam["name"] + " results", page("Results", body, "td,th{font-size:11px;padding:3px}"), landscape = subs.size > 5)
    }

    // ---------- certificate ----------
    fun certificate(c: Rec) {
        val s = Db.get("students", c.long("student"))
        val who = if (s != null) nm(s) else c["person"]
        val father = s?.get("father") ?: ""
        val clsName = s?.let { cls(it["cls"]) } ?: ""
        val extra = c["extra"]
        val kind = c["kind"]
        val heading = if (Docs.bn) Certs.titleBn(kind) else kind
        val text = Certs.body(kind, who, father, clsName, extra, Docs.name())
        val css = """
            @page { size: A4 landscape; margin: 8mm; }
            .frame { border: 10px double #8E1238; padding: 26px 40px; height: 180mm; position: relative; }
            .frame:before { content: ''; position: absolute; inset: 6px; border: 1.5px solid #E8456F; pointer-events: none; }
            .ct { text-align: center; font-size: 34px; color: #8E1238; margin: 14px 0 8px; letter-spacing: 1px; }
            .cb { font-size: 18px; line-height: 2; text-align: center; margin: 10px 30px; }
            .cb b { color: #1d1d1f; border-bottom: 1px dotted #333; }
            .no { display: flex; justify-content: space-between; font-size: 13px; }
        """
        val body = "<div class='frame'>" + letterhead() +
            "<div class='no'><span>${t("Serial", "ক্রমিক")}: ${n(c["no"])}</span><span>${t("Date", "তারিখ")}: ${d(c["date"])}</span></div>" +
            "<div class='ct'>${esc(heading)}</div><div class='cb'>$text</div>" +
            "<div class='sign' style='margin-top:50px'><div>${t("Class teacher", "শ্রেণি শিক্ষক")}</div><div>${esc(principal())}<br>${esc(Docs.name())}</div></div></div>"
        Printer.print(kind, page(kind, body, css), landscape = true)
    }

    // ---------- ID cards ----------
    fun idCards(people: List<Rec>, staff: Boolean, validTill: String) {
        if (people.isEmpty()) { Ui.toast("Nobody to print"); return }
        val p = Db.profile()
        val css = """
            @page { size: A4; margin: 8mm; }
            .grid { display: flex; flex-wrap: wrap; gap: 5mm; }
            .card { width: 85.6mm; height: 54mm; border-radius: 3mm; border: 0.3mm solid #bbb; overflow: hidden; position: relative; page-break-inside: avoid; background: #fff; }
            .top { background: linear-gradient(90deg, #8E1238, #E8456F); color: #fff; text-align: center; padding: 1.6mm 2mm; }
            .top b { font-size: 11.5px; display: block; line-height: 1.2; } .top span { font-size: 8px; }
            .mid { display: flex; padding: 2mm 3mm; gap: 3mm; }
            .ph { width: 20mm; height: 24mm; border: 0.3mm solid #999; border-radius: 1.5mm; object-fit: cover; background: #f6e6ea; }
            .info { font-size: 9.5px; line-height: 1.45; } .info .nm { font-size: 12px; font-weight: bold; color: #8E1238; }
            .bot { position: absolute; bottom: 0; left: 0; right: 0; display: flex; justify-content: space-between; font-size: 7.5px; padding: 1mm 3mm; border-top: 0.3mm solid #eee; color: #555; }
            .kind { position: absolute; top: 15mm; right: 0; background: #8E1238; color: #fff; font-size: 8px; padding: 0.6mm 2mm; border-radius: 2mm 0 0 2mm; }
        """
        val cards = people.joinToString("") { r ->
            val photo = Printer.photoData(r["photo"])
            val img = if (photo.isNotBlank()) "<img class='ph' src='$photo'>" else "<div class='ph'></div>"
            val lines = if (staff) listOf(r["role"], t("Phone", "মোবাইল") + ": " + n(r["phone"]), t("Blood", "রক্ত") + ": " + r["blood"])
            else listOf(t("Class", "শ্রেণি") + ": " + cls(r["cls"]) + (if (r["roll"].isNotBlank()) " · " + t("Roll", "রোল") + ": " + n(r["roll"]) else ""),
                t("Father", "পিতা") + ": " + r["father"], t("Phone", "মোবাইল") + ": " + n(r["phone"]), t("Blood", "রক্ত") + ": " + r["blood"])
            "<div class='card'><div class='top'><b>${esc(Docs.name())}</b><span>${esc(p["address"])}</span></div>" +
                "<div class='kind'>${if (staff) t("STAFF", "স্টাফ") else t("STUDENT", "ছাত্র")}</div>" +
                "<div class='mid'>$img<div class='info'><div class='nm'>${esc(nm(r))}</div>" +
                lines.filter { !it.trimEnd().endsWith(":") }.joinToString("") { "<div>${esc(it)}</div>" } + "</div></div>" +
                "<div class='bot'><span>${if (validTill.isNotBlank()) t("Valid till ", "মেয়াদ: ") + d(validTill) else ""}</span><span>${esc(principal())}</span></div></div>"
        }
        Printer.print("ID cards", page("ID cards", "<div class='grid'>$cards</div>", css))
    }

    // ---------- monthly sheets ----------
    fun salarySheet(month: String) {
        val staff = Logic.working()
        val rows = staff.mapIndexed { i, s ->
            val p = Logic.salaryOf(s.id, month)
            val basic = p?.num("basic") ?: s.num("salary")
            val bonus = p?.num("bonus") ?: 0.0; val ded = p?.num("deduction") ?: 0.0; val adv = p?.num("advance") ?: 0.0
            val net = basic + bonus - ded - adv
            Triple(i, s, listOf(basic, bonus, ded, adv, net)) to (p?.yes("paid") == true)
        }
        val tot = DoubleArray(5).also { a -> rows.forEach { r -> r.first.third.forEachIndexed { j, v -> a[j] += v } } }
        val body = letterhead(true) + "<h2><span>${t("Salary sheet", "বেতন শিট")} — ${esc(mon(month))}</span></h2>" +
            "<table><tr><th class='c'>#</th><th>${t("Name", "নাম")}</th><th>${t("Role", "পদ")}</th><th class='r'>${t("Salary", "বেতন")}</th><th class='r'>${t("Bonus", "বোনাস")}</th>" +
            "<th class='r'>${t("Cut", "কর্তন")}</th><th class='r'>${t("Advance", "অগ্রিম")}</th><th class='r'>${t("Net pay", "প্রদেয়")}</th><th style='width:18%'>${t("Signature", "স্বাক্ষর")}</th></tr>" +
            rows.joinToString("") { (tr, paid) ->
                val (i, s, v) = tr
                "<tr><td class='c'>${n((i + 1).toString())}</td><td>${esc(nm(s))}</td><td>${esc(s["role"])}</td>" +
                    v.joinToString("") { "<td class='r'>${n(Fmt.num(it))}</td>" } + "<td>${if (paid) t("Paid", "পরিশোধিত") else ""}</td></tr>"
            } +
            "<tr><th colspan='3' class='r'>${t("Total", "মোট")}</th>" + tot.joinToString("") { "<th class='r'>${n(Fmt.num(it))}</th>" } + "<th></th></tr></table>" +
            "<p>${t("Total net pay in words", "মোট প্রদেয় কথায়")}: <b>${esc(if (Docs.bn) Fmt.wordsBn(tot[4]) else Fmt.wordsEn(tot[4]))}</b></p>" +
            "<div class='sign'><div>${t("Accountant", "হিসাবরক্ষক")}</div><div>${esc(principal())}</div></div>" + foot()
        Printer.print("Salary $month", page("Salary", body), landscape = true)
    }

    fun feesSheet(month: String, cl: String) {
        val list = Logic.studying(cl).filter { it.num("fee") > 0 || Logic.feesPaid(it.id, month).isNotEmpty() }
        var exp = 0.0; var got = 0.0
        val rows = list.mapIndexed { i, s ->
            val paid = Logic.monthlyPaid(s.id, month); val fee = s.num("fee"); exp += fee; got += paid
            val due = (fee - paid).coerceAtLeast(0.0)
            "<tr><td class='c'>${n((i + 1).toString())}</td><td>${esc(nm(s))}</td><td>${esc(cls(s["cls"]))}</td><td class='c'>${n(s["roll"])}</td>" +
                "<td class='r'>${n(Fmt.num(fee))}</td><td class='r'>${n(Fmt.num(paid))}</td><td class='r'${if (due > 0) " style='color:#C81E52'" else ""}>${n(Fmt.num(due))}</td><td>${n(s["phone"])}</td></tr>"
        }.joinToString("")
        val body = letterhead(true) + "<h2><span>${t("Monthly fees", "মাসিক বেতন")} — ${esc(mon(month))}</span></h2>" +
            (if (cl.isNotBlank()) "<div style='text-align:center'>${esc(cls(cl))}</div>" else "") +
            "<table><tr><th class='c'>#</th><th>${t("Name", "নাম")}</th><th>${t("Class", "শ্রেণি")}</th><th class='c'>${t("Roll", "রোল")}</th><th class='r'>${t("Fee", "বেতন")}</th><th class='r'>${t("Paid", "পরিশোধ")}</th><th class='r'>${t("Due", "বাকি")}</th><th>${t("Phone", "মোবাইল")}</th></tr>$rows" +
            "<tr><th colspan='4' class='r'>${t("Total", "মোট")}</th><th class='r'>${n(Fmt.num(exp))}</th><th class='r'>${n(Fmt.num(got))}</th><th class='r'>${n(Fmt.num((exp - got).coerceAtLeast(0.0)))}</th><th></th></tr></table>" + foot()
        Printer.print("Fees $month", page("Fees", body))
    }

    fun feeReceipt(p: Rec) {
        val s = Db.get("students", p.long("student"))
        val body = "<div class='box'>" + letterhead(true) + "<h2><span>${t("Fee receipt", "বেতন রশিদ")}</span></h2>" +
            "<div class='row'><span>${t("Name", "নাম")}: <b>${esc(s?.let { nm(it) } ?: "")}</b></span><span>${t("Date", "তারিখ")}: ${d(p["date"])}</span></div>" +
            "<div class='row'><span>${t("Class", "শ্রেণি")}: ${esc(cls(s?.get("cls") ?: ""))}</span><span>${t("Roll", "রোল")}: ${n(s?.get("roll") ?: "")}</span></div>" +
            "<div class='row'><span>${esc(p["kind"])} · ${esc(mon(p["month"]))}</span><b>${money(p.num("amount"))}</b></div>" +
            "<div class='row'><span>${t("In words", "কথায়")}: ${esc(if (Docs.bn) Fmt.wordsBn(p.num("amount")) else Fmt.wordsEn(p.num("amount")))}</span></div>" +
            "<div class='sign' style='justify-content:flex-end'><div>${t("Received by", "গ্রহণকারী")}</div></div></div>"
        Printer.print("Fee receipt", page("Fee receipt", body))
    }

    fun attendanceMonth(month: String, cl: String) {
        val students = Logic.studying(cl)
        val days = Fmt.daysIn(month)
        val recs = Db.all("attendance").filter { it["cls"] == cl && it["date"].startsWith(month) }.associateBy { it["date"] }
        val head = "<tr><th>${t("Name", "নাম")}</th>" + (1..days).joinToString("") { "<th class='c'>$it</th>" } + "<th class='c'>P</th><th class='c'>A</th></tr>"
        val rows = students.joinToString("") { s ->
            var p = 0; var a = 0
            val cells = (1..days).joinToString("") { day ->
                val m = Logic.mark(recs["$month-" + day.toString().padStart(2, '0')], s.id)
                if (m == "P") p++; if (m == "A") a++
                "<td class='c'${if (m == "A") " style='color:#C81E52;font-weight:bold'" else ""}>$m</td>"
            }
            "<tr><td>${esc(s["name"])}</td>$cells<td class='c'>$p</td><td class='c'>$a</td></tr>"
        }
        val body = letterhead(true) + "<h2><span>${t("Attendance", "হাজিরা")} — ${esc(mon(month))} — ${esc(cls(cl))}</span></h2>" +
            "<table>$head$rows</table><p class='muted'>P = ${t("present", "উপস্থিত")}, A = ${t("absent", "অনুপস্থিত")}, L = ${t("leave", "ছুটি")}</p>" + foot()
        Printer.print("Attendance $month", page("Attendance", body, "td,th{font-size:9px;padding:2px}"), landscape = true)
    }

    fun hifzReport(list: List<Rec>) {
        val rows = list.mapIndexed { i, s ->
            val last = Logic.hifzLogs(s.id).firstOrNull()
            "<tr><td class='c'>${n((i + 1).toString())}</td><td>${esc(nm(s))}</td><td class='c'>${n(Logic.hifzDone(s).toString())} / ${n("30")}</td>" +
                "<td class='c'>${n(s["hifzPara"])}</td><td class='c'>${n(s["hifzPage"])}</td><td>${esc(s["hifzTeacher"])}</td>" +
                "<td>${if (last != null) d(last["date"]) + " · " + esc(last["sabaq"]) else ""}</td><td>${esc(s["hifzNote"])}</td></tr>"
        }.joinToString("")
        val body = letterhead(true) + "<h2><span>${t("Hifz progress", "হিফজ অগ্রগতি")}</span></h2>" +
            "<table><tr><th class='c'>#</th><th>${t("Name", "নাম")}</th><th class='c'>${t("Paras done", "মুখস্থ পারা")}</th><th class='c'>${t("Now on para", "চলতি পারা")}</th><th class='c'>${t("Page", "পৃষ্ঠা")}</th><th>${t("Teacher", "উস্তাদ")}</th><th>${t("Last lesson", "শেষ সবক")}</th><th>${t("Note", "মন্তব্য")}</th></tr>$rows</table>" + foot()
        Printer.print("Hifz progress", page("Hifz", body), landscape = true)
    }

    fun hifzStudent(s: Rec) {
        val logs = Logic.hifzLogs(s.id).take(60)
        val body = letterhead(true) + "<h2><span>${t("Hifz report", "হিফজ রিপোর্ট")}</span></h2>" +
            "<table><tr><th>${t("Name", "নাম")}</th><td>${esc(nm(s))}</td><th>${t("Paras done", "মুখস্থ পারা")}</th><td>${n(Logic.hifzDone(s).toString())} / ${n("30")}</td></tr>" +
            "<tr><th>${t("Now on para", "চলতি পারা")}</th><td>${n(s["hifzPara"])} · ${t("page", "পৃষ্ঠা")} ${n(s["hifzPage"])}</td><th>${t("Started", "শুরু")}</th><td>${d(s["hifzStart"])}</td></tr>" +
            (if (s["hifzNote"].isNotBlank()) "<tr><th>${t("Teacher's note", "উস্তাদের মন্তব্য")}</th><td colspan='3'>${esc(s["hifzNote"])}</td></tr>" else "") + "</table>" +
            "<h3>${t("Lessons", "সবকের খাতা")}</h3><table><tr><th>${t("Date", "তারিখ")}</th><th>${t("New lesson (sabaq)", "সবক")}</th><th>${t("Sabqi", "সাতসবক")}</th><th>${t("Manzil", "আমুখতা")}</th><th class='c'>${t("Mistakes", "ভুল")}</th><th>${t("Grade", "মান")}</th><th>${t("Note", "মন্তব্য")}</th></tr>" +
            logs.joinToString("") { "<tr><td>${d(it["date"])}</td><td>${esc(it["sabaq"])}</td><td>${esc(it["sabqi"])}</td><td>${esc(it["manzil"])}</td><td class='c'>${n(it["mistakes"])}</td><td>${esc(it["grade"])}</td><td>${esc(it["note"])}</td></tr>" } +
            "</table><div class='sign'><div>${t("Teacher", "উস্তাদ")}</div><div>${t("Guardian", "অভিভাবক")}</div></div>" + foot()
        Printer.print("Hifz " + s["name"], page("Hifz", body))
    }

    fun buildingStatement() {
        val p = Db.profile()
        val rec = Db.all("receipts").filter { it["fund"] == "Building fund" }.sortedBy { it["date"] }
        val exp = Db.all("bf_exp").sortedBy { it["date"] }
        val inn = rec.sumOf { it.num("amount") }; val out = exp.sumOf { it.num("amount") }
        val target = p.num("bfTarget")
        val body = letterhead(true) + "<h2><span>${esc(p["bfName"].ifBlank { t("Building fund", "নির্মাণ ফান্ড") })}</span></h2>" +
            "<table><tr><th>${t("Target", "লক্ষ্য")}</th><td class='r'>${money(target)}</td><th>${t("Collected", "সংগৃহীত")}</th><td class='r'>${money(inn)}</td></tr>" +
            "<tr><th>${t("Spent", "ব্যয়")}</th><td class='r'>${money(out)}</td><th>${t("In hand", "হাতে আছে")}</th><td class='r'>${money(inn - out)}</td></tr>" +
            (if (target > 0) "<tr><th>${t("Still needed", "আরও প্রয়োজন")}</th><td class='r' colspan='3'>${money((target - inn).coerceAtLeast(0.0))}</td></tr>" else "") + "</table>" +
            "<h3>${t("Donations", "দান")}</h3><table><tr><th>${t("Date", "তারিখ")}</th><th>${t("Receipt", "রশিদ")}</th><th>${t("Donor", "দাতা")}</th><th class='r'>${t("Tk", "টাকা")}</th></tr>" +
            rec.joinToString("") { "<tr><td>${d(it["date"])}</td><td>${n(it["no"])}</td><td>${esc(it["donor"])}</td><td class='r'>${n(Fmt.num(it.num("amount")))}</td></tr>" } + "</table>" +
            "<h3>${t("Spending", "ব্যয়")}</h3><table><tr><th>${t("Date", "তারিখ")}</th><th>${t("Item", "খাত")}</th><th>${t("Paid to", "প্রাপক")}</th><th class='r'>${t("Tk", "টাকা")}</th></tr>" +
            exp.joinToString("") { "<tr><td>${d(it["date"])}</td><td>${esc(it["item"])}</td><td>${esc(it["vendor"])}</td><td class='r'>${n(Fmt.num(it.num("amount")))}</td></tr>" } + "</table>" + foot()
        Printer.print("Building fund", page("Building fund", body))
    }

    fun mealsMonth(month: String) {
        val l = Logic.mealsIn(month).sortedBy { it["date"] }
        val meals = l.sumOf { it.int("b") + it.int("l") + it.int("d") }
        val cost = l.sumOf { it.num("cost") }
        val body = letterhead(true) + "<h2><span>${t("Boarding meals", "বোর্ডিং খাবার")} — ${esc(mon(month))}</span></h2>" +
            "<table><tr><th>${t("Date", "তারিখ")}</th><th class='c'>${t("Breakfast", "সকাল")}</th><th class='c'>${t("Lunch", "দুপুর")}</th><th class='c'>${t("Dinner", "রাত")}</th><th>${t("Cooked", "রান্না")}</th><th class='r'>${t("Cost", "খরচ")}</th></tr>" +
            l.joinToString("") { "<tr><td>${d(it["date"])}</td><td class='c'>${n(it["b"])}</td><td class='c'>${n(it["l"])}</td><td class='c'>${n(it["d"])}</td><td>${esc(it["items"])}</td><td class='r'>${n(Fmt.num(it.num("cost")))}</td></tr>" } +
            "<tr><th>${t("Total", "মোট")}</th><th colspan='3' class='c'>${n(meals.toString())} ${t("meals", "বেলা")}</th><th></th><th class='r'>${n(Fmt.num(cost))}</th></tr></table>" +
            (if (meals > 0) "<p>${t("Cost per meal", "প্রতি বেলার খরচ")}: <b>${money(cost / meals)}</b></p>" else "") + foot()
        Printer.print("Meals $month", page("Meals", body))
    }

    fun moneyMonth(month: String) {
        val rec = Logic.receiptsIn(month); val fees = Logic.feesIn(month)
        val sal = Logic.salariesFor(month); val meals = Logic.mealsIn(month); val bf = Logic.buildSpentIn(month); val stock = Logic.stockCostIn(month)
        val inRows = Lists.funds.mapNotNull { f -> rec.filter { it["fund"] == f }.sumOf { it.num("amount") }.takeIf { it > 0 }?.let { Docs.fund(f) to it } } +
            listOfNotNull(fees.sumOf { it.num("amount") }.takeIf { it > 0 }?.let { t("Student fees", "ছাত্র বেতন") to it })
        val outRows = listOfNotNull(
            sal.sumOf { Logic.net(it) }.takeIf { it > 0 }?.let { t("Salaries", "বেতন-ভাতা") to it },
            meals.sumOf { it.num("cost") }.takeIf { it > 0 }?.let { t("Boarding bazaar", "বোর্ডিং বাজার") to it },
            stock.sumOf { it.num("cost") }.takeIf { it > 0 }?.let { t("Kitchen stock bought", "রান্নাঘরের মালামাল") to it },
            bf.sumOf { it.num("amount") }.takeIf { it > 0 }?.let { t("Building work", "নির্মাণ কাজ") to it })
        val ti = inRows.sumOf { it.second }; val to = outRows.sumOf { it.second }
        fun tab(title: String, rows: List<Pair<String, Double>>, total: Double) =
            "<table style='margin-top:10px'><tr><th>${esc(title)}</th><th class='r'>${t("Tk", "টাকা")}</th></tr>" +
                rows.joinToString("") { "<tr><td>${esc(it.first)}</td><td class='r'>${n(Fmt.num(it.second))}</td></tr>" } +
                "<tr><th>${t("Total", "মোট")}</th><th class='r'>${n(Fmt.num(total))}</th></tr></table>"
        val body = letterhead(true) + "<h2><span>${t("Accounts", "আয়-ব্যয়ের হিসাব")} — ${esc(mon(month))}</span></h2>" +
            tab(t("Income", "আয়"), inRows, ti) + tab(t("Expense", "ব্যয়"), outRows, to) +
            "<h2 style='margin-top:14px'>${t("Balance", "উদ্বৃত্ত")}: ${money(ti - to)}</h2>" +
            "<div class='sign'><div>${t("Accountant", "হিসাবরক্ষক")}</div><div>${esc(principal())}</div></div>" + foot()
        Printer.print("Accounts $month", page("Accounts", body))
    }

    fun menuWeek() {
        val l = Modules.menu.sort(Db.all("menu"))
        val body = letterhead(true) + "<h2><span>${t("Weekly menu", "সাপ্তাহিক খাবার তালিকা")}</span></h2>" +
            "<table><tr><th>${t("Day", "বার")}</th><th>${t("Breakfast", "সকাল")}</th><th>${t("Lunch", "দুপুর")}</th><th>${t("Dinner", "রাত")}</th></tr>" +
            l.joinToString("") { r -> "<tr><td><b>${esc(if (Docs.bn) Fmt.daysBn.getOrElse(Lists.days.indexOf(r["day"])) { r["day"] } else r["day"])}</b></td><td>${esc(r["b"])}</td><td>${esc(r["l"])}</td><td>${esc(r["d"])}</td></tr>" } +
            "</table>" + foot()
        Printer.print("Menu", page("Menu", body, "td,th{font-size:15px;padding:8px}"))
    }
}
