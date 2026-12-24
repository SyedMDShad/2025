package bd.shad.madrasa.paper

import bd.shad.madrasa.data.*
import bd.shad.madrasa.ui.Kind
import bd.shad.madrasa.ui.P
import bd.shad.madrasa.ui.join
import bd.shad.madrasa.ui.work

class Paper(val name: String, val html: String, val landscape: Boolean = false)

/** Escapes text for a page and keeps its line breaks. */
fun esc(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("\n", "<br>")

object Papers {
    /** Makes the paper in the background, then opens the phone's print window. */
    fun go(make: Desk.() -> Paper) = work({ p: Paper -> P.print(p.name, p.html, p.landscape) }) { Desk(this).make() }
    fun madrasa(db: Sql): String { val a = Meta.get(db, "p_nameEn"); return a.ifBlank { Meta.get(db, "p_nameBn") } }
    fun cls(db: Sql, c: Rec): String = Desk(db).cname(c["name"], c["name_bn"])
    fun receiptText(db: Sql, r: Rec): String = listOf(madrasa(db), "Donation receipt no. ${r["no"]}, ${Fmt.date(r["date"])}", "From: ${r["donor"]}", if (r.has("fund")) "Fund: ${r["fund"]}" else "", "Amount: Tk ${Fmt.num(r.long("amount"))} (${r["method"]})", "JazakAllahu khairan.").filter { it.isNotBlank() }.joinToString("\n")
    fun noticeText(db: Sql, r: Rec): String = listOf(madrasa(db), r["title"] + if (r.has("date")) " (${Fmt.date(r["date"])})" else "", "", r["body"], "", r["signer"]).joinToString("\n").trim()
}

/** Everything that can be printed. Works on whatever records it is given, in the language chosen in Settings. */
class Desk(private val db: Sql) : Sql by db {
    private val m = Meta.all(db)
    val bn = m["p_printLang"] != "en"
    private fun p(k: String) = m["p_$k"].orEmpty()
    private fun t(en: String, b: String) = if (bn) b else en
    /** Bangla digits, but not inside words that were typed in English. */
    private fun n(s: String) = if (bn && s.none { it in 'a'..'z' || it in 'A'..'Z' }) Fmt.bnDigits(s) else s
    private fun n(v: Long) = n(v.toString())
    private fun months(s: String) = if (!bn) s else n(Fmt.monthsEn.foldIndexed(s) { i, a, m -> a.replace(m, Fmt.monthsBn[i]) })
    private fun d(x: String) = if (bn) Fmt.dateBn(x) else Fmt.date(x)
    private fun mon(x: String) = if (bn) Fmt.monthBn(x) else Fmt.month(x)
    private fun tm(x: String) = if (bn) Fmt.timeBn(x) else Fmt.time(x)
    private fun amt(v: Long) = n(Fmt.num(v))
    private fun tk(v: Long) = if (bn) Fmt.tkBn(v) else "Tk " + Fmt.num(v)
    private fun words(v: Long) = if (bn) Fmt.wordsBn(v) else Fmt.wordsEn(v)
    private fun nm(r: Rec) = if (bn && r.has("name_bn")) r["name_bn"] else r["name"]
    fun cname(en: String, b: String) = if (bn && b.isNotBlank()) b else en
    private fun cls(r: Rec) = cname(r["cls"], r["cls_bn"])
    private fun head() = if (bn) p("nameBn").ifBlank { p("nameEn") } else p("nameEn").ifBlank { p("nameBn") }
    private fun boss() = p("principal").ifBlank { t("Principal", "মুহতামিম") }
    /** Words the app saves in English, in Bangla for a Bangla paper. */
    private fun w(s: String): String = if (bn) dict[s] ?: n(s) else s

    companion object {
        private val dict = mapOf(
            "Cash" to "নগদ", "bKash" to "বিকাশ", "Nagad" to "নগদ (মোবাইল)", "Rocket" to "রকেট", "Bank" to "ব্যাংক", "Other" to "অন্যান্য",
            "Principal" to "মুহতামিম", "Teacher" to "শিক্ষক", "Hafez" to "হাফেজ", "Imam" to "ইমাম", "Muazzin" to "মুয়াজ্জিন", "Cook" to "বাবুর্চি", "Caretaker" to "খাদেম", "Accountant" to "হিসাবরক্ষক", "Guard" to "প্রহরী",
            "Mosque" to "মসজিদ", "Hifz khana" to "হিফজখানা", "Nurani" to "নূরানী", "Dakhil" to "দাখিল", "Boarding" to "বোর্ডিং", "Whole complex" to "পুরো কমপ্লেক্স",
            "Day student" to "অনাবাসিক", "Lillah boarding (orphan)" to "লিল্লাহ বোর্ডিং (এতিম)", "Studying" to "অধ্যয়নরত", "Left" to "চলে গেছে", "Completed" to "সমাপ্ত", "Working" to "কর্মরত",
            "Father" to "পিতা", "Mother" to "মাতা", "Brother" to "ভাই", "Uncle" to "চাচা/মামা", "Grandfather" to "দাদা/নানা",
            "Monthly fee" to "মাসিক বেতন", "Admission" to "ভর্তি ফি", "Exam fee" to "পরীক্ষার ফি", "Books" to "বই",
            "Building work" to "নির্মাণ কাজ", "Mahfil and events" to "মাহফিল ও অনুষ্ঠান", "Electricity and gas" to "বিদ্যুৎ ও গ্যাস", "Repairs" to "মেরামত", "Furniture" to "আসবাবপত্র", "Books and paper" to "বই ও কাগজপত্র", "Transport" to "যাতায়াত", "Help for students" to "ছাত্র সহায়তা",
            "Stage" to "মঞ্চ", "Sound" to "মাইক ও সাউন্ড", "Light & power" to "আলো ও বিদ্যুৎ", "Food" to "খাবার", "Water & wudu" to "পানি ও অজু", "Parking" to "পার্কিং", "Security" to "নিরাপত্তা", "Reception" to "অভ্যর্থনা", "Women's side" to "মহিলা অংশ", "Cleaning" to "পরিচ্ছন্নতা", "Fund collection" to "অর্থ সংগ্রহ",
            "Main speaker" to "প্রধান বক্তা", "Special speaker" to "বিশেষ বক্তা", "Speaker" to "বক্তা", "Sabhapati" to "সভাপতি", "Chief guest" to "প্রধান অতিথি", "Special guest" to "বিশেষ অতিথি", "Qari / Naat" to "ক্বারী / নাত", "Planned" to "পরিকল্পিত", "Invited" to "আমন্ত্রিত", "Confirmed" to "নিশ্চিত", "Declined" to "অপারগ", "Cancelled" to "বাতিল",
            "Excellent" to "অতি উত্তম", "Good" to "ভালো", "Fair" to "মোটামুটি", "Weak" to "দুর্বল", "kg" to "কেজি", "litre" to "লিটার", "pcs" to "টি", "packet" to "প্যাকেট", "sack" to "বস্তা", "dozen" to "ডজন",
            // the heads and names of lists
            "Roll" to "রোল", "Name" to "নাম", "Class" to "শ্রেণি", "Phone" to "মোবাইল", "Stays" to "অবস্থান", "Role" to "পদ", "Works in" to "বিভাগ", "Salary" to "বেতন", "Event" to "অনুষ্ঠান", "Date" to "তারিখ", "Place" to "স্থান", "From" to "পরিচিতি", "Time" to "সময়", "Status" to "অবস্থা", "Duty" to "দায়িত্ব",
            "No." to "নং", "Donor" to "দাতা", "Fund" to "খাত", "Paid by" to "মাধ্যম", "Amount" to "টাকা", "What for" to "বিবরণ", "Kind" to "ধরন", "Paid to" to "প্রাপক", "Book" to "বই", "Writer" to "লেখক", "Subject" to "বিষয়", "Copies" to "কপি", "Shelf" to "তাক", "Breakfast" to "সকাল", "Lunch" to "দুপুর", "Dinner" to "রাত", "Cooked" to "রান্না", "Cost" to "খরচ",
            "Item" to "মাল", "In stock" to "মজুদ", "Warn below" to "সর্বনিম্ন", "Year" to "সাল", "Finished" to "সমাপ্ত", "Now" to "বর্তমানে",
            "Students" to "ছাত্র তালিকা", "Teachers and staff" to "শিক্ষক ও কর্মচারী", "Events" to "অনুষ্ঠান", "Speakers" to "আলোচকবৃন্দ", "Volunteers" to "স্বেচ্ছাসেবক", "Donation receipts" to "দানের তালিকা", "Other money" to "আয়-ব্যয়", "Library" to "লাইব্রেরি", "Boarding meals" to "বোর্ডিং খাবার", "Kitchen stock" to "রান্নাঘরের মজুদ", "Former students" to "প্রাক্তন ছাত্র")

        private fun face(f: String, file: String, w: Int, range: String) = "@font-face{font-family:'$f';font-weight:$w;src:url('https://madrasa.app/fonts/$file.woff2') format('woff2');unicode-range:$range}"
        private const val BN = "U+0951-0952,U+0964-0965,U+0980-09FE,U+200C-200D,U+25CC"; private const val LA = "U+0000-00FF,U+2000-206F,U+20AC,U+2122"; private const val AR = "U+0600-06FF,U+0750-077F,U+FB50-FDFF,U+FE70-FEFF"
        private val CSS = face("Body", "hind-siliguri-bengali-400", 400, BN) + face("Body", "hind-siliguri-bengali-600", 700, BN) + face("Body", "hind-siliguri-latin-400", 400, LA) + face("Body", "hind-siliguri-latin-600", 700, LA) +
            face("Head", "tiro-bangla-bengali-400", 400, BN) + face("Head", "fraunces-latin-600", 400, LA) + face("Arab", "amiri-arabic-400", 400, AR) + """
@page{size:A4;margin:12mm}*{box-sizing:border-box;-webkit-print-color-adjust:exact;print-color-adjust:exact}
body{font-family:Body,'Noto Sans Bengali',sans-serif;color:#1a2138;font-size:13px;line-height:1.5;margin:0}
.head{text-align:center;margin-bottom:12px;padding-bottom:9px;border-bottom:2.5px solid #22407f;position:relative}.head:after{content:'';position:absolute;left:0;right:0;bottom:-6px;border-bottom:1px solid #c39238}
.bism{font-family:Arab,serif;font-size:19px;line-height:1.5;color:#80590f}.head h1{font-family:Head,serif;font-weight:400;font-size:27px;line-height:1.35;margin:0;color:#22407f}.head.s h1{font-size:20px}.head.s .bism{font-size:15px}.head p{margin:1px 0;font-size:12.5px;color:#454c63}
h2{font-family:Head,serif;font-weight:400;font-size:19px;text-align:center;margin:18px 0 10px;color:#1a2138}h2 small{display:block;font-family:Body;font-size:13px;color:#454c63}h3{font-size:14px;margin:16px 0 4px;color:#22407f}
table{width:100%;border-collapse:collapse;margin-top:6px}th,td{border:1px solid #b9bfcd;padding:5px 7px;text-align:left;vertical-align:top}th{background:#e9edf6;font-weight:700}thead{display:table-header-group}tr{page-break-inside:avoid}
.r{text-align:right;white-space:nowrap}.c{text-align:center}.sum td,.sum th{background:#f6eedb;font-weight:700}.red{color:#a83a28}.off{background:#f3f0e8}
.row{display:flex;justify-content:space-between;gap:14px;margin:5px 0}.dot{border-bottom:1px dotted #8b91a3;flex:1;padding-left:6px;font-weight:700}
.sign{margin-top:52px;display:flex;justify-content:space-between;gap:24px}.sign div{border-top:1px solid #1a2138;padding-top:4px;min-width:150px;text-align:center;font-size:12.5px}
.new{page-break-after:always;padding-top:1mm;overflow:hidden}.new:last-child{page-break-after:auto}.keep{page-break-inside:avoid}.mute{color:#6a7086;font-size:11.5px}.foot{margin-top:16px;text-align:center;font-size:10.5px;color:#7b8194}
"""
    }
    private fun page(name: String, body: String, css: String = "", landscape: Boolean = false) = Paper(name, "<!doctype html><html lang='${if (bn) "bn" else "en"}'><head><meta charset='utf-8'><title>${esc(name)}</title><style>$CSS${if (landscape) "@page{size:A4 landscape}" else ""}$css</style></head><body>$body</body></html>", landscape)
    private fun top(small: Boolean = true): String {
        val line = join(p("address").replace("\n", ", "), if (p("phone").isNotBlank()) t("Phone ", "মোবাইল ") + n(p("phone")) else "", p("email"), if (p("est").isNotBlank()) t("Founded ", "স্থাপিত ") + n(p("est")) else "")
        return "<div class='head${if (small) " s" else ""}'>" + (if (p("bismillah") != "0") "<div class='bism' lang='ar' dir='rtl'>بسم الله الرحمن الرحيم</div>" else "") + "<h1>${esc(head())}</h1>" + (if (line.isNotBlank()) "<p>${esc(line)}</p>" else "") + "</div>"
    }
    private fun h2(a: String, sub: String = "") = "<h2>${esc(a)}${if (sub.isNotBlank()) "<small>${esc(sub)}</small>" else ""}</h2>"
    private fun foot() = "<div class='foot'>${t("Printed on", "মুদ্রণ")} ${d(Fmt.today())}</div>"
    private fun sign(vararg s: String) = "<div class='sign'>" + s.joinToString("") { "<div>${esc(it)}</div>" } + "</div>"
    /** A table: heads with r: right, c: centre in front, rows as ready cells. */
    private fun tab(heads: List<String>, rows: List<List<String>>, sum: List<String>? = null): String {
        val cl = heads.map { if (it.startsWith("r:")) " class='r'" else if (it.startsWith("c:")) " class='c'" else "" }
        fun tr(cells: List<String>, tag: String, extra: String = "") = "<tr$extra>" + cells.mapIndexed { i, c -> "<$tag${cl.getOrElse(i) { "" }}>$c</$tag>" }.joinToString("") + "</tr>"
        return "<table><thead>" + tr(heads.map { esc(it.removePrefix("r:").removePrefix("c:")) }, "th") + "</thead><tbody>" + rows.joinToString("") { tr(it, "td") } + (if (sum != null) tr(sum, "td", " class='sum'") else "") + "</tbody></table>"
    }
    private fun facts(vararg f: Pair<String, String>) = "<table>" + f.filter { it.second.isNotBlank() }.joinToString("") { "<tr><th style='width:32%'>${esc(it.first)}</th><td>${esc(it.second)}</td></tr>" } + "</table>"

    // ---------- lists ----------
    fun list(db: Sql, k: Kind, rows: List<Rec>, note: String) = table(db, k.title, k.print, rows, note, if (k.sumCol.isNotBlank() && k.table == "receipt") rows.filter { !it.yes("cancelled") }.sumOf { it.long(k.sumCol) } else if (k.table == "money") rows.sumOf { if (it["dir"] == "in") it.long("amount") else -it.long("amount") } else if (k.sumCol.isNotBlank()) rows.sumOf { it.long(k.sumCol) } else null)
    fun table(db: Sql, title: String, cols: List<Pair<String, (Rec) -> String>>, rows: List<Rec>, note: String, sum: Long? = null): Paper {
        val money = setOf("Amount", "Cost", "Salary"); val names = School.classes(this, true).associate { it["name"] to cname(it["name"], it["name_bn"]) } + recs("SELECT name,name_bn FROM fund").associate { it["name"] to cname(it["name"], it["name_bn"]) }
        fun cell(h: String, r: Rec, v: String) = when { v.isBlank() -> ""; h == "Name" && bn && r.has("name_bn") -> esc(r["name_bn"]); h == "Class" || h == "Fund" || h == "Finished" -> esc(names[v] ?: w(v)); h == "Date" && r.has("date") -> d(r["date"]); h == "Time" && r.has("slot") -> tm(r["slot"]); h == "In stock" && bn -> n(Fmt.plain(r.num("qty"))) + " " + w(r["unit"]); else -> esc(w(v)) }
        return page(title, top() + h2(w(title), note) + tab(listOf("c:#") + cols.map { (h, _) -> (if (h in money) "r:" else "") + w(h) }, rows.mapIndexed { i, r -> listOf(n(i + 1L)) + cols.map { (h, f) -> cell(h, r, f(r)) } }, sum?.let { listOf("") + cols.map { (h, _) -> if (h in money) amt(it) else if (h == cols.first().first) t("Total", "মোট") else "" } }) + foot(), landscape = cols.size > 6)
    }

    // ---------- receipts ----------
    fun receipt(db: Sql, r: Rec): Paper {
        val all = recs("SELECT * FROM fund WHERE active=1 OR id=? ORDER BY sort,id", r.long("fund_id")); val f = byId("fund", r.long("fund_id"))
        fun copy(label: String) = "<div class='copy'>" + top() + "<div class='row' style='align-items:baseline'><b>${t("No.", "নং")} ${n(r["no"])}</b><span class='ttl'>${t("Donation receipt", "দান রশিদ")}</span><b>${t("Date", "তারিখ")} ${d(r["date"])}</b></div>" +
            "<div class='row'><span>${t("Received with thanks from", "সাদরে গ্রহণ করা হলো")}</span><span class='dot'>${esc(r["donor"])}</span></div>" +
            (if (r.has("address") || r.has("phone")) "<div class='row'><span>${if (r.has("address")) t("Address", "ঠিকানা") else t("Phone", "মোবাইল")}</span><span class='dot'>${esc(join(r["address"], n(r["phone"])))}</span></div>" else "") +
            "<div class='funds'>" + all.joinToString("") { x -> "<span${if (x.id == f?.id) " class='on'" else ""}><i>${if (x.id == f?.id) "✓" else ""}</i>${esc(cname(x["name"], x["name_bn"]))}</span>" } + "</div>" +
            "<div class='row'><span>${t("In words", "কথায়")}</span><span class='dot'>${esc(words(r.long("amount")))}</span></div>" +
            "<div class='row' style='align-items:center'><span class='amt'>${tk(r.long("amount"))}</span><span>${t("Paid by", "মাধ্যম")}: ${esc(w(r["method"]))}${if (r.has("txn")) " (${esc(r["txn"])})" else ""}</span></div>" +
            (if (r.has("event") || r.has("notes")) "<div class='mute'>${esc(join(r["event"], r["notes"]))}</div>" else "") +
            "<div class='sign' style='margin-top:auto;padding-top:24px'><div>${t("Donor", "দাতার স্বাক্ষর")}</div><div>${t("Received by", "গ্রহণকারী")}${if (r.has("by_name")) ": " + esc(r["by_name"]) else ""}</div></div>" +
            "<div class='row mute' style='margin-top:8px'><span>${esc(label)}</span><span>${t("May Allah accept your donation.", "আল্লাহ তাআলা আপনার দান কবুল করুন।")}</span></div></div>"
        val css = "@page{margin:9mm}.copy{font-size:14.5px;display:flex;flex-direction:column;height:133mm;border:1.2px solid #22407f;border-radius:4mm;padding:5mm 7mm;position:relative;overflow:hidden}.cut{height:9mm;display:flex;align-items:center;color:#8b91a3}.cut:before{content:'✂';margin-right:6px}.cut:after{content:'';flex:1;border-top:1px dashed #8b91a3}.ttl{font-family:Head,serif;font-size:19px;color:#80590f}" +
            ".funds{display:flex;flex-wrap:wrap;gap:3px 14px;margin:8px 0;font-size:12px}.funds span{color:#5e6478}.funds .on{color:#1a2138;font-weight:700}.funds i{display:inline-block;width:12px;height:12px;border:1px solid #5e6478;margin-right:5px;font-style:normal;line-height:11px;text-align:center;font-size:11px;vertical-align:-1px}.amt{font-family:Head,serif;font-size:21px;border:1.5px solid #22407f;border-radius:3mm;padding:1px 14px}"
        return page("Receipt ${r["no"]}", copy(t("Donor's copy", "দাতার কপি")) + "<div class='cut'></div>" + copy(t("Office copy", "অফিস কপি")), css)
    }
    fun feeReceipt(db: Sql, id: Long): Paper {
        val x = Money.payment(this, id)!!; val s = School.student(this, x.long("student_id"))!!; val l = Money.lines(this, id); val due = Money.dueOf(this, s.id)
        fun copy(label: String) = "<div class='copy'>" + top() + "<div class='row' style='align-items:baseline'><b>${t("No.", "নং")} ${n(x["no"])}</b><span class='ttl'>${t("Fee receipt", "বেতন রশিদ")}</span><b>${t("Date", "তারিখ")} ${d(x["date"])}</b></div>" +
            "<div class='row'><span>${t("Name", "নাম")}: <b>${esc(nm(s))}</b></span><span>${t("Class", "শ্রেণি")}: <b>${esc(cls(s))}</b></span>${if (s.has("roll")) "<span>${t("Roll", "রোল")}: <b>${n(s["roll"])}</b></span>" else ""}</div>" +
            tab(listOf(t("What for", "বিবরণ"), "r:" + t("Tk", "টাকা")), l.map { listOf(esc(if (it["kind"] == Money.MONTHLY) t("Fee for ", "বেতন, ") + mon(it["month"]) else w(it["kind"]) + ", " + mon(it["month"])), amt(it.long("amount"))) }, listOf(t("Total", "মোট"), amt(x.long("amount")))) +
            "<div class='row'><span>${t("In words", "কথায়")}: ${esc(words(x.long("amount")))}</span><span>${t("Paid by", "মাধ্যম")}: ${esc(w(x["method"]))}</span></div>" + (if (due > 0) "<div class='mute'>${t("Still owed", "বাকি আছে")}: ${tk(due)}</div>" else "") +
            "<div class='sign' style='margin-top:auto;padding-top:24px'><div>${t("Guardian", "অভিভাবক")}</div><div>${t("Received by", "গ্রহণকারী")}${if (x.has("by_name")) ": " + esc(x["by_name"]) else ""}</div></div><div class='mute' style='margin-top:6px'>${esc(label)}</div></div>"
        return page("Fee receipt ${x["no"]}", copy(t("Guardian's copy", "অভিভাবকের কপি")) + "<div class='cut'></div>" + copy(t("Office copy", "অফিস কপি")), "@page{margin:9mm}.copy{font-size:14.5px;display:flex;flex-direction:column;min-height:133mm;border:1.2px solid #22407f;border-radius:4mm;padding:5mm 7mm;page-break-inside:avoid}.cut{height:9mm;display:flex;align-items:center;color:#8b91a3}.cut:before{content:'✂';margin-right:6px}.cut:after{content:'';flex:1;border-top:1px dashed #8b91a3}.ttl{font-family:Head,serif;font-size:19px;color:#80590f}")
    }

    // ---------- students ----------
    private fun photo(f: String, style: String, c: String = "") = if (f.isBlank()) "" else "<img class='$c' src='https://madrasa.app/photos/${esc(f)}' style='$style'>"
    fun student(db: Sql, s: Rec) = page(s["name"], top(false) + h2(t("Student information", "ছাত্রের তথ্য")) + photo(s["photo"], "display:block;margin:0 auto 8px;width:30mm;height:36mm;object-fit:cover;border:1px solid #b9bfcd;border-radius:2mm") + facts(t("Name", "নাম") to nm(s), t("Class", "শ্রেণি") to cls(s), t("Roll", "রোল") to n(s["roll"]), t("Father", "পিতার নাম") to s["father"], t("Mother", "মাতার নাম") to s["mother"],
        t("Guardian", "অভিভাবক") to join(s["guardian"], w(s["relation"])), t("Phone", "মোবাইল") to n(listOf(s["phone"], s["phone2"]).filter { it.isNotBlank() }.joinToString(", ")), t("Address", "ঠিকানা") to s["address"], t("Date of birth", "জন্ম তারিখ") to d(s["dob"]), t("Blood group", "রক্তের গ্রুপ") to s["blood"], t("Admitted on", "ভর্তির তারিখ") to d(s["admitted"]),
        t("Stays", "অবস্থান") to w(s["stay"]), t("Monthly fee", "মাসিক বেতন") to if (s.long("fee") > 0) tk(s.long("fee")) else t("Free", "ফ্রি"), t("Status", "অবস্থা") to w(s["status"]), t("Notes", "মন্তব্য") to s["notes"]) + sign(t("Guardian", "অভিভাবকের স্বাক্ষর"), boss()) + foot())

    fun idCards(db: Sql, people: List<Rec>, staff: Boolean): Paper {
        val till = Meta.get(this, "p_idValid").ifBlank { byId("year", School.year(this))!!["finish"] }
        val css = "@page{margin:7mm}.grid{display:flex;flex-wrap:wrap;gap:2.5mm 4mm;justify-content:center;align-content:flex-start}.grid:last-child{justify-content:flex-start;padding-left:9mm}.grid{padding:0 9mm}.card{width:85.6mm;height:54mm;border:.3mm solid #9aa2b5;border-radius:3mm;overflow:hidden;position:relative;page-break-inside:avoid;background:#fff}" +
            ".top{background:#1b3266;color:#fbf5e6;padding:2mm 4mm 2mm 30mm;height:14.5mm;display:flex;flex-direction:column;justify-content:center;border-bottom:.8mm solid #c39238}.top b{font-family:Head,serif;font-weight:400;font-size:12.5px;line-height:1.25}.top span{font-size:8px;line-height:1.3;opacity:.9}" +
            ".ph{position:absolute;left:4mm;top:4mm;width:22mm;height:28mm;object-fit:cover;background:#f4e6c8;clip-path:path('M0 35C0 16 22 9 41.5 0C61 9 83 16 83 35V100Q83 106 77 106H6Q0 106 0 100Z');display:flex;align-items:center;justify-content:center;font-family:Head,serif;font-size:30px;color:#80590f}" +
            ".info{padding:2mm 4mm 0 30mm;font-size:10px;line-height:1.5}.info .nm{font-family:Head,serif;font-size:14px;line-height:1.3;color:#22407f}.kind{position:absolute;left:4mm;width:22mm;top:34mm;text-align:center;font-size:9px;font-weight:700;color:#80590f}.bot{position:absolute;bottom:1.6mm;left:4mm;right:4mm;display:flex;justify-content:space-between;align-items:flex-end;font-size:8px;color:#454c63}.bot div:last-child{border-top:.2mm solid #1a2138;padding-top:.5mm;min-width:26mm;text-align:center}"
        fun card(r: Rec): String {
            val l = if (staff) listOf(w(r["role"]), n(r["phone"]), if (r.has("blood")) t("Blood ", "রক্ত ") + r["blood"] else "") else listOf(join(cls(r), if (r.has("roll")) t("Roll ", "রোল ") + n(r["roll"]) else ""), if (r.has("father")) t("Father: ", "পিতা: ") + r["father"] else "", n(r["phone"]), if (r.has("blood")) t("Blood ", "রক্ত ") + r["blood"] else "")
            return "<div class='card'><div class='top'><b>${esc(head())}</b><span>${esc(p("address").lines().first())}</span></div>" + (if (r.has("photo")) photo(r["photo"], "", "ph") else "<div class='ph'>${esc(nm(r).take(1))}</div>") + "<div class='kind'>${if (staff) t("STAFF", "স্টাফ") else t("STUDENT", "ছাত্র")}</div><div class='info'><div class='nm'>${esc(nm(r))}</div>" + l.filter { it.isNotBlank() }.joinToString("") { "<div>${esc(it)}</div>" } + "</div><div class='bot'><div>${t("Valid till", "মেয়াদ")} ${d(till)}</div><div>${esc(boss())}</div></div></div>"
        }
        return page("ID cards", people.chunked(10).joinToString("") { "<div class='grid new'>" + it.joinToString("") { r -> card(r) } + "</div>" }, css)
    }
    fun attendanceMonth(db: Sql, month: String, classId: Long): Paper {
        val y = School.yearOf(this, "$month-28"); val c = byId("class", classId)!!; val marks = School.attendanceMonth(this, month, classId); val ids = marks.values.flatMap { it.keys }.toSet()
        val st = School.studying(this, classId, y).let { l -> l + ids.filter { i -> l.none { it.id == i } }.mapNotNull { School.student(this, it, y) } }; val off = Fmt.daysEn.indexOf(Meta.get(this, "off_day")); val days = (1..Fmt.daysIn(month)).map { "$month-" + it.toString().padStart(2, '0') }
        val head = "<tr><th class='c'>${t("Roll", "রোল")}</th><th>${t("Name", "নাম")}</th>" + days.mapIndexed { i, x -> "<th class='c${if (Fmt.weekday(x) == off) " off" else ""}'>${n(i + 1L)}</th>" }.joinToString("") + "<th class='c'>${t("P", "উপ")}</th><th class='c'>${t("A", "অনু")}</th><th class='c'>${t("L", "ছুটি")}</th></tr>"
        val rows = st.joinToString("") { s -> val l = days.map { marks[it]?.get(s.id) ?: "" }; "<tr><td class='c'>${n(s["roll"])}</td><td style='white-space:nowrap'>${esc(nm(s))}</td>" + l.mapIndexed { i, x -> "<td class='c${if (x == "A") " red" else if (Fmt.weekday(days[i]) == off) " off" else ""}'>${when (x) { "P" -> "✓"; "A" -> t("A", "অ"); "L" -> t("L", "ছু"); else -> "" }}</td>" }.joinToString("") + listOf("P", "A", "L").joinToString("") { k -> "<td class='c'><b>${n(l.count { it == k }.toLong())}</b></td>" } + "</tr>" }
        return page("Attendance $month", top() + h2(t("Attendance", "হাজিরা খাতা"), join(cname(c["name"], c["name_bn"]), mon(month))) + "<table><thead>$head</thead><tbody>$rows</tbody></table>" + sign(t("Class teacher", "শ্রেণি শিক্ষক"), boss()), "@page{margin:8mm}td,th{font-size:10px;padding:2px 3px}", true)
    }
    fun hifzAll(db: Sql, l: List<Rec>) = page("Hifz progress", top() + h2(t("Hifz progress", "হিফজ অগ্রগতি"), d(Fmt.today())) + tab(listOf("c:#", t("Name", "নাম"), "c:" + t("Memorised", "মুখস্থ পারা"), "c:" + t("Now on para", "চলতি পারা"), t("Teacher", "উস্তাদ"), t("Last lesson", "শেষ সবক"), t("Note", "মন্তব্য")),
        l.mapIndexed { i, s -> listOf(n(i + 1L), esc(nm(s)), n("${minOf(30, s.int("done"))} / 30"), n(s["hifz_para"]), esc(s["hifz_teacher"]), if (s.has("last_date")) d(s["last_date"]) + if (s.has("last_sabaq")) "<br>" + esc(n(s["last_sabaq"])) else "" else "", esc(s["hifz_note"])) }) + sign(t("Teacher", "উস্তাদ"), boss()), landscape = true)
    fun hifzStudent(db: Sql, s: Rec): Paper {
        val ps = School.paras(this, s.id); val logs = recs("SELECT * FROM hifz_log WHERE student_id=? ORDER BY date DESC, id DESC LIMIT 60", s.id)
        return page("Hifz " + s["name"], top() + h2(t("Hifz report", "হিফজ রিপোর্ট"), nm(s)) + facts(t("Memorised", "মুখস্থ হয়েছে") to n("${School.hifzDone(this, s.id)} / 30") + t(" paras", " পারা"), t("Now on", "এখন চলছে") to join(if (s.has("hifz_para")) t("Para ", "পারা ") + n(s["hifz_para"]) else "", if (s.has("hifz_page")) t("page ", "পৃষ্ঠা ") + n(s["hifz_page"]) else ""), t("Teacher", "উস্তাদ") to s["hifz_teacher"], t("Began", "শুরু") to d(s["hifz_start"]), t("Teacher's note", "উস্তাদের মন্তব্য") to s["hifz_note"]) +
            (if (ps.isNotEmpty()) "<div class='para'>" + (1..30).joinToString("") { "<span class='s${ps[it] ?: 0}'>${n(it.toLong())}</span>" } + "</div>" else "") + (if (logs.isEmpty()) "" else "<h3>${t("Lessons", "সবকের খাতা")}</h3>" + tab(listOf(t("Date", "তারিখ"), t("New (sabaq)", "সবক"), t("Recent (sabqi)", "সাতসবক"), t("Revision (manzil)", "আমুখতা"), "c:" + t("Mistakes", "ভুল"), t("How", "মান"), t("Note", "মন্তব্য")), logs.map { listOf(d(it["date"]), esc(n(it["sabaq"])), esc(n(it["sabqi"])), esc(n(it["manzil"])), n(it["mistakes"]), esc(w(it["grade"])), esc(it["note"])) })) + sign(t("Teacher", "উস্তাদ"), t("Guardian", "অভিভাবক")),
            ".para{display:grid;grid-template-columns:repeat(15,1fr);gap:4px;margin:12px 0}.para span{border:1px solid #b9bfcd;border-radius:8px 8px 2px 2px;text-align:center;padding:4px 0}.para .s2{background:#22407f;color:#fff;border-color:#22407f}.para .s1{background:#f4e6c8}")
    }

    // ---------- exams ----------
    private fun f2(v: Double) = n("%.2f".format(java.util.Locale.US, v))
    fun marksheets(db: Sql, exam: Long, classId: Long, only: Long): Paper {
        val x = rec("SELECT x.*, y.name AS year FROM exam x JOIN year y ON y.id=x.year_id WHERE x.id=?", exam)!!; val c = byId("class", classId)!!; val res = School.results(this, exam, classId); val of = res.count { it.state == "pass" }
        val list = if (only != 0L) res.filter { it.student.id == only } else res.sortedBy { it.student.long("roll").let { r -> if (r == 0L) 99999 else r } }
        if (list.isEmpty()) error("Nobody is in this class yet")
        val scale = School.grades(this).joinToString("  ·  ") { "${it["letter"]} ${n(it["min_pct"])}%+" }
        return page(x["name"], list.joinToString("") { r -> val s = r.student
            "<div class='new'>" + top(false) + h2(t("Marksheet", "নম্বরপত্র"), x["name"] + ", " + n(x["year"])) + "<table><tr><th style='width:16%'>${t("Name", "নাম")}</th><td>${esc(nm(s))}</td><th style='width:14%'>${t("Class", "শ্রেণি")}</th><td style='width:22%'>${esc(cname(c["name"], c["name_bn"]))}</td></tr><tr><th>${t("Father", "পিতা")}</th><td>${esc(s["father"])}</td><th>${t("Roll", "রোল")}</th><td>${n(s["roll"])}</td></tr></table><br>" +
                tab(listOf(t("Subject", "বিষয়"), "c:" + t("Full marks", "পূর্ণমান"), "c:" + t("Pass", "পাস"), "c:" + t("Marks", "প্রাপ্ত নম্বর"), "c:" + t("Grade", "গ্রেড"), "c:" + t("Point", "পয়েন্ট")), r.marks.map { m -> listOf(esc(m.subject["name"]), n(m.subject["full_marks"]), n(Fmt.plain(m.subject.num("pass_marks"))), if (m.absent) t("Absent", "অনুপস্থিত") else n(m.text), if (m.fail) "<span class='red'>${m.grade}</span>" else m.grade, if (m.missing) "" else f2(m.point)) },
                    listOf(t("Total", "মোট"), n(Fmt.plain(r.full)), "", n(Fmt.plain(r.total)), r.grade, if (r.state == "missing") "" else f2(r.gpa))) +
                "<table style='margin-top:12px'><tr><th>${t("Result", "ফলাফল")}</th><td>${when (r.state) { "pass" -> t("Passed", "উত্তীর্ণ"); "fail" -> t("Failed", "অকৃতকার্য"); else -> t("Not complete", "অসম্পূর্ণ") }}</td><th>${t("GPA", "জিপিএ")}</th><td>${if (r.state == "missing") "" else f2(r.gpa)}</td><th>${t("Place", "মেধাক্রম")}</th><td>${if (r.state == "pass") n("${r.position} / $of") else ""}</td></tr></table><p class='mute'>${esc(scale)}</p>" + sign(t("Class teacher", "শ্রেণি শিক্ষক"), t("Guardian", "অভিভাবক"), boss()) + "</div>" })
    }
    fun resultSheet(db: Sql, exam: Long, classId: Long): Paper {
        val x = rec("SELECT x.*, y.name AS year FROM exam x JOIN year y ON y.id=x.year_id WHERE x.id=?", exam)!!; val c = byId("class", classId)!!; val res = School.results(this, exam, classId).sortedBy { it.student.long("roll").let { r -> if (r == 0L) 99999 else r } }; val subs = School.subjects(this, exam, classId)
        return page(x["name"] + " results", top() + h2(t("Result sheet", "ফলাফল তালিকা"), join(x["name"] + ", " + n(x["year"]), cname(c["name"], c["name_bn"]))) + tab(listOf("c:" + t("Roll", "রোল"), t("Name", "নাম")) + subs.map { "c:" + it["name"] } + listOf("c:" + t("Total", "মোট"), "c:" + t("GPA", "জিপিএ"), "c:" + t("Grade", "গ্রেড"), "c:" + t("Place", "মেধা")),
            res.map { r -> listOf(n(r.student["roll"]), esc(nm(r.student))) + r.marks.map { m -> val v = if (m.absent) t("Ab", "অনু") else n(m.text); if (m.fail) "<span class='red'>$v</span>" else v } + listOf(n(Fmt.plain(r.total)), if (r.state == "missing") "" else f2(r.gpa), r.grade, if (r.state == "pass") n(r.position.toLong()) else "") }) +
            "<p>${t("Students", "পরীক্ষার্থী")} ${n(res.size.toLong())}, ${t("passed", "উত্তীর্ণ")} ${n(res.count { it.state == "pass" }.toLong())}, ${t("failed", "অকৃতকার্য")} ${n(res.count { it.state == "fail" }.toLong())}${res.count { it.state == "missing" }.let { if (it > 0) ", " + t("not complete", "অসম্পূর্ণ") + " " + n(it.toLong()) else "" }}</p>" + sign(t("Examiner", "পরীক্ষা নিয়ন্ত্রক"), boss()), "td,th{padding:4px 5px;font-size:12px}", subs.size > 5)
    }
    fun qpaper(db: Sql, q: Rec): Paper {
        var last = ""; val items = recs("SELECT * FROM qp_item WHERE paper_id=? ORDER BY sort,id", q.id)
        val body = items.mapIndexed { i, x -> (if (x.has("section") && x["section"] != last) { last = x["section"]; "<h3 style='text-align:center;font-size:15px'>${esc(x["section"])}</h3>" } else "") + "<div class='keep' style='display:flex;gap:10px;margin:10px 0;font-size:15px;line-height:1.7'><b>${n(i + 1L)}.</b><span style='flex:1'>${esc(x["q"])}</span><b>${n(x["marks"])}</b></div>" }.joinToString("")
        return page(q["subject"], top() + h2(q["exam"]) + "<div class='row'><b>${t("Class", "শ্রেণি")}: ${esc(cls(q))}</b><b>${t("Subject", "বিষয়")}: ${esc(q["subject"])}</b></div><div class='row' style='border-bottom:1px solid #1a2138;padding-bottom:6px'><b>${if (q.has("time")) t("Time", "সময়") + ": " + n(esc(q["time"])) else ""}</b><b>${t("Full marks", "পূর্ণমান")}: ${n(q["full_marks"])}</b></div>" + (if (q.has("note")) "<p style='text-align:center'><i>${esc(q["note"])}</i></p>" else "") + body)
    }
    fun certificate(db: Sql, c: Rec): Paper {
        val s = if (c.has("student_id")) byId("student", c.long("student_id")) else null; val k = rec("SELECT name,name_bn FROM class WHERE name=?", c["class_name"]); val kind = c["kind"]
        val who = "<b>${esc(if (s != null) nm(s) else c["person"])}</b>"; val f = s?.get("father").orEmpty().let { if (it.isBlank()) "" else if (bn) ", পিতা <b>${esc(it)}</b>" else ", child of <b>${esc(it)}</b>" }; val cn = if (k != null) cname(k["name"], k["name_bn"]) else c["class_name"]; val x = esc(c["extra"].trim().trimEnd('.', '।')); val pl = "<b>${esc(head())}</b>"
        val title = if (!bn) kind else when (kind) { "Testimonial" -> "প্রশংসাপত্র"; "Character certificate" -> "চারিত্রিক সনদপত্র"; "Studying certificate" -> "অধ্যয়ন সনদপত্র"; "Hifz completion (Sanad)" -> "হিফজুল কুরআন সনদ"; "Appreciation" -> "সম্মাননা সনদ"; "Participation" -> "অংশগ্রহণ সনদ"; else -> kind }
        val cb = if (cn.isBlank()) "" else " <b>${esc(cn)}</b>-এর"; val ce = if (cn.isBlank()) "" else " of <b>${esc(cn)}</b>"
        val text = if (bn) when (kind) {
            "Testimonial" -> "এই মর্মে প্রত্যয়ন করা যাচ্ছে যে, $who$f, $pl$cb একজন নিয়মিত ছাত্র ছিল। ${if (x.isNotBlank()) "$x। " else ""}আমার জানামতে সে রাষ্ট্র বা সমাজবিরোধী কোনো কাজে জড়িত ছিল না। তার চরিত্র ও আচরণ সন্তোষজনক। আমি তার উজ্জ্বল ভবিষ্যৎ কামনা করি।"
            "Character certificate" -> "এই মর্মে প্রত্যয়ন করা যাচ্ছে যে, $who$f, আমার পরিচিত। ${if (x.isNotBlank()) "$x। " else ""}আমার জানামতে তার চরিত্র ভালো এবং সে কোনো অসামাজিক কাজে জড়িত নয়। আমি তার সার্বিক মঙ্গল কামনা করি।"
            "Studying certificate" -> "এই মর্মে প্রত্যয়ন করা যাচ্ছে যে, $who$f, বর্তমানে $pl$cb নিয়মিত ছাত্র হিসেবে অধ্যয়নরত আছে। ${if (x.isNotBlank()) "$x।" else ""}"
            "Hifz completion (Sanad)" -> "আলহামদুলিল্লাহ! এই মর্মে প্রত্যয়ন করা যাচ্ছে যে, $who$f, $pl থেকে পবিত্র কুরআনুল কারীমের সম্পূর্ণ ত্রিশ পারা হিফজ সম্পন্ন করেছে। ${if (x.isNotBlank()) "$x। " else ""}আল্লাহ তাআলা তাকে কুরআনের খাদেম হিসেবে কবুল করুন।"
            "Appreciation" -> "$who$f, ${if (x.isNotBlank()) "$x-এর জন্য " else ""}এই সম্মাননা সনদ প্রদান করা হলো। আমরা উত্তরোত্তর সাফল্য কামনা করি।"
            else -> "$who$f, ${if (x.isNotBlank()) "$x-এ " else ""}অংশগ্রহণ করেছেন। তার স্বীকৃতিস্বরূপ এই সনদ প্রদান করা হলো।"
        } else when (kind) {
            "Testimonial" -> "This is to certify that $who$f, was a regular student$ce at $pl. ${if (x.isNotBlank()) "$x. " else ""}To the best of my knowledge, the student took no part in any activity against the state or society, and showed good character and conduct. I wish the student every success."
            "Character certificate" -> "This is to certify that $who$f, is known to me. ${if (x.isNotBlank()) "$x. " else ""}To the best of my knowledge, this person bears a good moral character and is not involved in any anti-social activity. I wish this person all the best."
            "Studying certificate" -> "This is to certify that $who$f, is now studying$ce at $pl as a regular student. ${if (x.isNotBlank()) "$x." else ""}"
            "Hifz completion (Sanad)" -> "Alhamdulillah! This is to certify that $who$f, has completed the memorisation of the whole Holy Quran, all thirty paras, at $pl. ${if (x.isNotBlank()) "$x. " else ""}May Allah accept this hafez as a servant of the Quran."
            "Appreciation" -> "This certificate is given to $who$f, in appreciation${if (x.isNotBlank()) " of $x" else ""}. We wish continued success."
            else -> "This is to certify that $who$f, took part in ${x.ifBlank { "the programme" }}."
        }
        val corner = "<svg viewBox='0 0 60 60'><path d='M2 58V26C2 12 12 2 26 2H58M8 58V30C8 17 17 8 30 8H58' fill='none' stroke='#c39238' stroke-width='1.6'/><path d='M22 14l4 4h6v6l4 4-4 4v6h-6l-4 4-4-4h-6v-6l-4-4 4-4v-6h6z' fill='#22407f'/></svg>"
        val css = "@page{size:A4 landscape;margin:9mm}.frame{height:190mm;border:1.4mm solid #22407f;padding:9mm 20mm;position:relative;background:#fffdf6}.frame:before{content:'';position:absolute;inset:2mm;border:.5mm solid #c39238}.frame svg{position:absolute;width:20mm;height:20mm}.head{border:0;margin:0}.head:after{display:none}.head h1{font-size:34px}.ct{font-family:Head,serif;text-align:center;font-size:36px;line-height:1.3;color:#80590f;margin:4mm 0 5mm}.cb{font-family:Head,serif;font-size:20px;line-height:1.95;text-align:center}.cb b{font-weight:400;color:#22407f;border-bottom:1px dotted #22407f}.frame{display:flex;flex-direction:column}.cb{flex:1;display:flex;align-items:center;justify-content:center;font-size:23px}.sign{margin:0 4mm 6mm;font-size:14px}"
        return page(kind, "<div class='frame'>" + listOf("left:3mm;top:3mm", "right:3mm;top:3mm;transform:scaleX(-1)", "left:3mm;bottom:3mm;transform:scaleY(-1)", "right:3mm;bottom:3mm;transform:scale(-1)").joinToString("") { corner.replace("<svg", "<svg style='$it'") } + top(false) + "<div class='row'><span>${if (c.has("no")) t("Serial no. ", "ক্রমিক নং ") + n(c["no"]) else ""}</span><span>${t("Date ", "তারিখ ")}${d(c["date"])}</span></div><div class='ct'>${esc(title)}</div><div class='cb'><div>$text</div></div>" + sign(t("Class teacher", "শ্রেণি শিক্ষক"), boss()) + "</div>", css, true)
    }

    // ---------- money ----------
    fun fees(db: Sql, month: String, classId: Long): Paper {
        val l = Money.feeList(this, month, classId).filter { it.long("due") > 0 || it.long("charged") > 0 }; val c = byId("class", classId)
        return page("Fees $month", top() + h2(t("Monthly fees", "মাসিক বেতনের তালিকা"), join(mon(month), if (c != null) cname(c["name"], c["name_bn"]) else "")) + tab(listOf("c:#", t("Name", "নাম"), t("Class", "শ্রেণি"), "c:" + t("Roll", "রোল"), "r:" + t("This month", "এ মাসে"), "r:" + t("Paid", "পরিশোধ"), "r:" + t("Owed in all", "মোট বাকি"), t("Phone", "মোবাইল")),
            l.mapIndexed { i, s -> listOf(n(i + 1L), esc(nm(s)), esc(cls(s)), n(s["roll"]), amt(s.long("charged")), amt(s.long("paid_now")), if (s.long("due") > 0) "<span class='red'>${amt(s.long("due"))}</span>" else "0".let { n(it) }, n(s["phone"])) }, listOf("", t("Total", "মোট"), "", "", amt(l.sumOf { it.long("charged") }), amt(l.sumOf { it.long("paid_now") }), amt(l.sumOf { it.long("due") }), "")) + foot())
    }
    fun feeHistory(db: Sql, s: Rec): Paper {
        val pays = Money.payments(this, s.id).filter { !it.yes("cancelled") }.reversed()
        return page("Fees " + s["name"], top() + h2(t("Fee history", "বেতনের হিসাব"), join(nm(s), cls(s), if (s.has("roll")) t("Roll ", "রোল ") + n(s["roll"]) else "")) + tab(listOf(t("What for", "বিবরণ"), "r:" + t("To pay", "প্রদেয়"), "r:" + t("Paid", "পরিশোধ"), "r:" + t("Owed", "বাকি"), t("Note", "মন্তব্য")), Money.charges(this, s.id).map { listOf(esc(if (it["kind"] == Money.MONTHLY) mon(it["month"]) else w(it["kind"]) + ", " + mon(it["month"])), amt(it.long("amount")), amt(it.long("paid")), amt(maxOf(0, it.long("due"))), esc(it["note"])) }, listOf(t("Owed now", "মোট বাকি"), "", "", amt(Money.dueOf(this, s.id)), "")) +
            (if (pays.isEmpty()) "" else "<h3>${t("Receipts", "রশিদসমূহ")}</h3>" + tab(listOf(t("No.", "নং"), t("Date", "তারিখ"), t("Paid by", "মাধ্যম"), "r:" + t("Tk", "টাকা")), pays.map { listOf(n(it["no"]), d(it["date"]), esc(w(it["method"])), amt(it.long("amount"))) }, listOf(t("Total", "মোট"), "", "", amt(pays.sumOf { it.long("amount") })))) + foot())
    }
    fun salary(db: Sql, month: String): Paper {
        val l = Money.salarySheet(this, month)
        return page("Salary $month", top() + h2(t("Salary sheet", "বেতন শিট"), mon(month)) + tab(listOf("c:#", t("Name", "নাম"), t("Role", "পদ"), "r:" + t("Salary", "বেতন"), "r:" + t("Bonus", "বোনাস"), "r:" + t("Cut", "কর্তন"), "r:" + t("Advance", "অগ্রিম"), "r:" + t("To pay", "প্রদেয়"), t("Signature", "স্বাক্ষর")),
            l.mapIndexed { i, s -> listOf(n(i + 1L), esc(nm(s)), esc(w(s["role"]))) + listOf("basic", "bonus", "cut", "advance_cut", "net").map { amt(s.long(it)) } + (if (s.yes("paid")) "<span class='mute'>${t("Paid", "পরিশোধিত")} ${d(s["paid_on"])}</span>" else "") }, listOf("", t("Total", "মোট"), "") + listOf("basic", "bonus", "cut", "advance_cut", "net").map { k -> amt(l.sumOf { it.long(k) }) } + "") +
            "<p>${t("In words", "কথায়")}: <b>${esc(words(l.sumOf { it.long("net") }))}</b></p>" + sign(t("Accountant", "হিসাবরক্ষক"), boss()), "td{padding-top:9px;padding-bottom:9px}td:last-child,th:last-child{width:20%}", true)
    }
    fun accounts(db: Sql, from: String, to: String, year: Boolean): Paper {
        val rows = Money.bySource(this, from, to); val s = Money.sum(this, from, to)
        fun name(r: Rec) = when { r["src"] == "receipt" -> t("Donation, ", "দান, ") + cname(r["fund"], r["fund_bn"]).ifBlank { t("no fund", "খাত ছাড়া") }; r["src"] == "money" -> if (r.has("category")) w(r["category"]) else if (r["dir"] == "in") t("Other income", "অন্যান্য আয়") else t("Other spending", "অন্যান্য ব্যয়"); else -> if (bn) Money.srcNameBn(r["src"]) else Money.srcName(r["src"]) }
        fun part(title: String, dir: String, total: Long) = tab(listOf(title, "r:" + t("Tk", "টাকা")), rows.filter { it["dir"] == dir }.map { listOf(esc(name(it)), amt(it.long("amount"))) }, listOf(t("Total", "মোট"), amt(total)))
        return page("Accounts", top() + h2(t("Accounts", "আয়-ব্যয়ের হিসাব"), if (year) n(byId("year", School.yearOf(this, from))!!["name"]) else mon(from.take(7))) + part(t("What came in", "আয়"), "in", s.income) + "<br>" + part(t("What went out", "ব্যয়"), "out", s.spent) + h2(t("Left over: ", "উদ্বৃত্ত: ") + tk(s.balance)) + "<p class='c'>${esc((if (s.balance < 0) t("Short by ", "ঘাটতি: ") else "") + words(s.balance))}</p>" + sign(t("Accountant", "হিসাবরক্ষক"), boss()) + foot())
    }
    private fun book(rows: List<Rec>, start: Long? = null): String { var run = start ?: 0L; return tab(listOf(t("Date", "তারিখ"), t("What", "বিবরণ"), "r:" + t("In", "আয়"), "r:" + t("Out", "ব্যয়"), "r:" + t("Balance", "স্থিতি")), (if (start != null && start != 0L) listOf(listOf("", t("Started with", "আগের স্থিতি"), "", "", amt(start))) else emptyList()) + rows.map { val a = it.long("amount"); run += a; listOf(d(it["date"]), (if (bn && it["src"] == "meal") "" else esc(it["title"])) + " <span class='mute'>${if (bn) Money.srcNameBn(it["src"]) else Money.srcName(it["src"])}</span>", if (a > 0) amt(a) else "", if (a < 0) amt(-a) else "", amt(run)) },
        listOf("", t("Total", "মোট"), amt(rows.sumOf { maxOf(0, it.long("amount")) }), amt(rows.sumOf { maxOf(0, -it.long("amount")) }), amt(run))) }
    fun cashBook(db: Sql, rows: List<Rec>, label: String, before: Long) = page("Cash book", top() + h2(t("Cash book", "ক্যাশ বই"), months(label)) + book(rows, before) + foot())
    fun funds(db: Sql): Paper { val l = Money.funds(this).filter { it.long("got") != 0L || it.long("spent") != 0L || it.long("opening") != 0L }
        return page("Funds", top() + h2(t("Funds", "খাতভিত্তিক হিসাব"), d(Fmt.today())) + tab(listOf(t("Fund", "খাত"), "r:" + t("Started with", "আগের স্থিতি"), "r:" + t("Came in", "আয়"), "r:" + t("Spent", "ব্যয়"), "r:" + t("In hand", "হাতে আছে")), l.map { listOf(esc(cname(it["name"], it["name_bn"]))) + listOf("opening", "got", "spent", "left").map { k -> amt(it.long(k)) } }, listOf(t("Total", "মোট")) + listOf("opening", "got", "spent", "left").map { k -> amt(l.sumOf { it.long(k) }) }) + sign(t("Accountant", "হিসাবরক্ষক"), boss())) }
    fun fundStatement(db: Sql, f: Rec): Paper { val rows = Money.book(this, "", "9999", f.id).reversed(); val got = f.long("got") + f.long("opening"); val target = f.long("target")
        return page(f["name"], top() + h2(cname(f["name"], f["name_bn"]), f["purpose"]) + (if (target > 0) facts(t("Target", "লক্ষ্য") to tk(target), t("Collected", "সংগৃহীত") to tk(got), t("Still needed", "আরও প্রয়োজন") to tk(maxOf(0, target - got))) else "") + book(rows, f.long("opening")) + foot()) }

    // ---------- mahfil, office, kitchen ----------
    fun eventProgram(db: Sql, e: Rec): Paper {
        val prog = recs("SELECT * FROM event_program WHERE event_id=? ORDER BY CASE WHEN time='' THEN '99' ELSE time END, id", e.id); val sp = recs("SELECT * FROM speaker WHERE event_id=? AND status<>'Declined' ORDER BY CASE WHEN day='' THEN '9999' ELSE day END, CASE WHEN slot='' THEN '99' ELSE slot END, id", e.id); val ho = bd.shad.madrasa.ui.honorBn
        val title = if (bn && e.has("title_bn")) e["title_bn"] else e["title"]
        return page(e["title"], top(false) + h2(title) + facts(t("Date", "তারিখ") to d(e["date"]) + if (e.has("end_date")) " – " + d(e["end_date"]) else "", t("Time", "সময়") to if (e.has("start")) tm(e["start"]) + (if (e.has("finish")) " – " + tm(e["finish"]) else "") else "", t("Place", "স্থান") to e["venue"], t("Presided by", "সভাপতি") to e["president"], t("Chief guest", "প্রধান অতিথি") to e["chief"], t("Organised by", "আয়োজনে") to e["organizer"], t("Contact", "যোগাযোগ") to n(e["contact"])) +
            (if (prog.isEmpty()) "" else "<h3>${t("Program", "অনুষ্ঠানসূচি")}</h3>" + tab(listOf("c:" + t("Time", "সময়"), t("What", "বিষয়"), t("By", "পরিবেশনায়")), prog.map { listOf(tm(it["time"]), esc(it["item"]), esc(it["by_name"])) })) +
            (if (sp.isEmpty()) "" else "<h3>${t("Speakers", "আলোচকবৃন্দ")}</h3>" + tab(listOf("c:#", t("Name", "নাম"), t("From", "পরিচিতি"), t("Role", "ভূমিকা"), "c:" + t("Time", "সময়")), sp.mapIndexed { i, s -> listOf(n(i + 1L), esc(((if (bn) ho[s["honor"]] ?: s["honor"] else s["honor"]) + " " + nm(s)).trim()), esc(s["origin"]), esc(w(s["role"])), if (s.has("slot")) tm(s["slot"]) else "") })) + foot())
    }
    fun eventMoney(db: Sql, e: Rec): Paper { val l = recs("SELECT * FROM ledger WHERE event_id=? AND amount<>0 ORDER BY date, ref", e.id); return page(e["title"] + " accounts", top() + h2(t("Accounts", "হিসাব"), if (bn && e.has("title_bn")) e["title_bn"] else e["title"]) + (if (e.long("budget") > 0) facts(t("Budget", "বাজেট") to tk(e.long("budget"))) else "") + book(l) + sign(t("Accountant", "হিসাবরক্ষক"), boss())) }
    fun notice(db: Sql, r: Rec) = page("Notice ${r["no"]}", top(false) + "<div class='row'><span>${if (r.has("no")) t("Notice no. ", "স্মারক নং ") + n(r["no"]) else ""}</span><span>${t("Date ", "তারিখ ")}${d(r["date"])}</span></div>" + h2(t("Notice", "নোটিশ")) + "<p style='font-size:16px'><b>${t("Subject", "বিষয়")}: ${esc(r["title"])}</b></p><p style='font-size:16px;line-height:1.9'>${esc(r["body"])}</p><div class='sign' style='justify-content:flex-end'><div>${esc(r["signer"].ifBlank { boss() })}<br>${esc(head())}</div></div>")
    fun menu(db: Sql): Paper { val l = recs("SELECT * FROM menu").associateBy { it.int("day") }; return page("Menu", top(false) + h2(t("Weekly menu", "সাপ্তাহিক খাবার তালিকা")) + tab(listOf(t("Day", "বার"), t("Breakfast", "সকাল"), t("Lunch", "দুপুর"), t("Dinner", "রাত")), (0..6).map { i -> val r = l[i] ?: Rec(); listOf("<b>${if (bn) Fmt.daysBn[i] else Fmt.daysEn[i]}</b>", esc(r["b"]), esc(r["l"]), esc(r["d"])) }), "td,th{font-size:17px;padding:12px}") }
}
