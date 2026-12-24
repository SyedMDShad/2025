import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Writes made-up records exactly as SYED Madrasa 1.0.4 saved them, to test the move to the new app. No real people. */
object OldData {
    private val first = listOf("Abdur Rahim", "Tanvir Hasan", "Saiful Islam", "Mahmudul Haque", "Nazmul Huda", "Rakib Hossain", "Jubayer Ahmad", "Shafiqul Alam", "Imran Kabir", "Hasan Mia", "Yusuf Ali", "Anas Bin Karim", "Zahid Rayhan", "Masum Billah", "Arif Mollah")
    private val firstBn = listOf("আব্দুর রহিম", "তানভীর হাসান", "সাইফুল ইসলাম", "মাহমুদুল হক", "নাজমুল হুদা", "রাকিব হোসেন", "জুবায়ের আহমদ", "শফিকুল আলম", "ইমরান কবির", "হাসান মিয়া", "ইউসুফ আলী", "আনাস বিন করিম", "জাহিদ রায়হান", "মাসুম বিল্লাহ", "আরিফ মোল্লা")
    const val T = 1766000000000L
    fun write(dir: File, students: Int = 45, days: Int = 12, photo: String = "") {
        dir.mkdirs(); var id = T
        val cols = LinkedHashMap<String, MutableList<Pair<Long, Map<String, String>>>>()
        fun add(col: String, vararg f: Pair<String, Any>): Long { id += 7; cols.getOrPut(col) { mutableListOf() }.add(id to f.associate { it.first to it.second.toString() }.filterValues { it.isNotEmpty() }); return id }
        cols["profile"] = mutableListOf(1L to mapOf("nameEn" to "Darul Uloom Test Madrasa", "nameBn" to "দারুল উলুম টেস্ট মাদ্রাসা", "address" to "Test Bazar, Nilphamari", "phone" to "01700000000", "est" to "1994", "principal" to "মাওলানা টেস্ট সাহেব",
            "printLang" to "bn", "bfTarget" to "500000", "bfName" to "New hostel roof", "seal_ink" to "Violet", "seal_kind" to "Round"))
        val classes = listOf("Hifz", "Hifz", "Nurani 1", "Nurani 3", "Class 6", "Class 8")
        val st = (0 until students).map { i -> val c = classes[i % classes.size]
            add("students", "name" to first[i % 15] + if (i >= 15) " ${i / 15 + 1}" else "", "nameBn" to firstBn[i % 15], "cls" to c, "roll" to i / classes.size + 1, "father" to "Father ${i + 1}", "phone" to "0170000${1000 + i}", "address" to "Village ${i % 6 + 1}",
                "admitted" to if (i % 9 == 0) "2026-12-10" else "2026-01-05", "stay" to listOf("Day student", "Boarding", "Lillah boarding (orphan)")[i % 3], "fee" to if (i % 3 == 2) "0" else if (i % 2 == 0) "500" else "1,200", "status" to if (i == 7) "Left" else "Studying", "blood" to "B+", "photo" to if (i == 0) photo else "",
                "hifzDone" to if (c == "Hifz") (if (i == 0) 30 else i % 20) else "", "hifzPara" to if (c == "Hifz") (i % 20 + 1) else "") to c }
        val staff = listOf("Hafez" to 10000, "Muazzin" to 10000, "Cook" to 10000, "Teacher" to 12000, "Teacher" to 11500).mapIndexed { i, (r, s) -> add("staff", "name" to "Staff ${i + 1}", "nameBn" to "কর্মী ${i + 1}", "role" to r, "salary" to s, "status" to "Working", "phone" to "0180000000$i") }
        for (d in 1..days) for (c in classes.distinct()) add("attendance", "date" to "2026-12-%02d".format(d), "cls" to c, "absent" to st.filter { it.second == c }.filterIndexed { i, _ -> (i + d) % 7 == 0 }.joinToString(",") { it.first.toString() }, "leave" to "", "taken" to 1)
        st.forEachIndexed { i, s -> if (i % 4 == 0) add("fee_pay", "student" to s.first, "month" to "2026-12", "kind" to "Monthly fee", "amount" to if (i % 8 == 0) "300" else "1200", "date" to "2026-12-1${i % 10}", "method" to "Cash") }
        add("fee_pay", "student" to st[1].first, "month" to "2026-11", "kind" to "Monthly fee", "amount" to "1200", "date" to "2026-11-20", "method" to "bKash")
        add("fee_pay", "student" to st[1].first, "month" to "2026-12", "kind" to "Admission", "amount" to "2000", "date" to "2026-12-02", "method" to "Cash")
        add("fee_pay", "student" to 12345, "month" to "2026-12", "kind" to "Monthly fee", "amount" to "100", "date" to "2026-12-02")
        add("salary_pay", "staff" to staff[0], "month" to "2026-11", "basic" to "10000", "bonus" to "500", "advance" to "2000", "paid" to "1", "date" to "2026-12-01", "method" to "Cash")
        val ev = add("events", "title" to "Annual Waz Mahfil 2027", "titleBn" to "বার্ষিক ওয়াজ মাহফিল ২০২৭", "kind" to "Waz mahfil", "date" to "2027-01-15", "start" to "15:00", "venue" to "Madrasa field", "budget" to "150000")
        add("event_program", "event" to ev, "time" to "15:30", "item" to "Tilawat", "by" to "Student"); add("event_task", "event" to ev, "task" to "Book the sound system", "who" to "Karim", "due" to "2027-01-05"); add("event_task", "event" to ev, "task" to "Print posters", "done" to "1")
        add("event_cost", "event" to ev, "item" to "Stage advance", "kind" to "Expense", "amount" to "5000", "date" to "2026-12-15"); add("event_cost", "event" to ev, "item" to "Shop rent", "kind" to "Income", "amount" to "1000", "date" to "2026-12-15")
        for (i in 1..3) add("speakers", "event" to ev, "honor" to "Maulana", "name" to "Speaker $i", "nameBn" to "বক্তা $i", "from" to "Test town", "role" to if (i == 1) "Main speaker" else "Speaker", "slot" to "2$i:00", "status" to if (i == 1) "Confirmed" else "Planned", "hadiya" to "10000")
        add("volunteers", "event" to ev, "name" to "Volunteer 1", "team" to "Stage", "leader" to "1", "phone" to "01900000001")
        add("posters", "theme" to "Night", "size" to "A4", "lang" to "bn", "title" to "বার্ষিক ওয়াজ মাহফিল", "event" to ev)
        val funds = listOf("Mosque", "Madrasa", "Building fund", "Lillah boarding (orphanage)", "Zakat")
        for (i in 1..30) add("receipts", "no" to if (i == 30) 29 else i, "date" to "2026-12-%02d".format(i % 24 + 1), "donor" to "Donor ${i % 11 + 1}", "phone" to "0160000000${i % 10}", "fund" to funds[i % 5], "amount" to i * 500, "method" to if (i % 3 == 0) "bKash" else "Cash", "event" to if (i == 5) ev else "", "by" to "Office")
        add("bf_exp", "item" to "500 bricks", "amount" to "6,500.50", "date" to "2026-12-12", "vendor" to "Brick field")
        st.filter { it.second == "Hifz" }.take(6).forEach { s -> for (d in 1..5) add("hifz_log", "student" to s.first, "date" to "2026-12-%02d".format(d * 2), "sabaq" to "Para 12, page ${d + 3}", "sabqi" to "Para 11", "mistakes" to d % 3, "grade" to "Good") }
        for (c in listOf("Class 6", "Class 8")) { val ex = add("exams", "name" to "Annual exam", "cls" to c, "year" to "2026", "date" to "2026-12-20")
            val subs = listOf("Quran Majid", "Arabic", "Bangla", "Math").map { add("exam_subject", "exam" to ex, "subject" to it, "full" to "100", "pass" to "33") }
            st.filter { it.second == c }.forEachIndexed { i, s -> val m = subs.mapIndexed { j, b -> "s_$b" to if (i == 2 && j == 3) "AB" else if (i == 3 && j == 1) "20" else if (i == 4 && j == 2) "" else "${55 + (i * 13 + j * 7) % 43}" }; add("marks", "exam" to ex, "student" to s.first, *m.toTypedArray()) } }
        val old = add("exams", "name" to "Annual exam", "cls" to "Nurani 1", "year" to "2025"); val os = add("exam_subject", "exam" to old, "subject" to "Quran", "full" to "50", "pass" to "17"); add("marks", "exam" to old, "student" to st[3].first, "s_$os" to "44")
        add("notices", "no" to "1", "date" to "2026-12-10", "to" to "Guardians", "title" to "শীতকালীন ছুটি", "body" to "আগামী সপ্তাহে মাদ্রাসা বন্ধ থাকবে।", "signer" to "মুহতামিম")
        add("certificates", "no" to "1", "kind" to "Hifz completion (Sanad)", "student" to st[0].first, "date" to "2026-12-18")
        val q = add("qpapers", "exam" to "Annual exam 2026", "cls" to "Class 6", "subject" to "Arabic", "full" to "100", "time" to "3 hours"); for (i in 1..4) add("qp_item", "paper" to q, "section" to if (i < 3) "Part A" else "Part B", "q" to "Question number $i goes here", "marks" to "10")
        val b = add("books", "title" to "Tafsir sample", "author" to "Writer", "category" to "Quran & Tafsir", "copies" to "3", "shelf" to "A1"); add("book_issue", "book" to b, "student" to st[2].first, "issued" to "2026-12-01", "due" to "2026-12-15"); add("book_issue", "book" to 99, "person" to "x")
        for (d in 1..10) add("meals", "date" to "2026-12-%02d".format(d), "b" to 24, "l" to 25, "d" to 25, "items" to "Rice, dal, fish", "cost" to "1${d}50")
        add("menu", "day" to "Saturday", "b" to "Khichuri", "l" to "Rice, dal", "d" to "Rice, egg"); add("menu", "day" to "Saturday", "b" to "Ruti"); add("menu", "day" to "Friday", "l" to "Rice, meat")
        val k = add("stock", "name" to "Rice", "unit" to "kg", "min" to "50"); add("stock_move", "item" to k, "kind" to "In", "qty" to "100", "cost" to "6500", "date" to "2026-12-03"); add("stock_move", "item" to k, "kind" to "Out", "qty" to "62.5", "date" to "2026-12-14")
        add("alumni", "name" to "Former One", "batch" to "2019", "finished" to "Hifz", "now" to "Imam, Dhaka", "phone" to "01500000001")
        cols.forEach { (c, l) -> File(dir, "$c.json").writeText(JSONObject().put("v", 1).put("items", JSONArray(l.map { (i, f) -> JSONObject().put("id", i).put("f", JSONObject(f)) })).toString()) }
    }
}

/** The same made-up records as files, for the check on a phone in the cloud. */
object MakeOld { @JvmStatic fun main(a: Array<String>) = OldData.write(File(a[0]), photo = "photo_1.jpg") }
