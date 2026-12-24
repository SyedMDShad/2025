package bd.shad.madrasa.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector
import bd.shad.madrasa.data.*
import bd.shad.madrasa.paper.Papers

enum class FT { TEXT, MULTI, NUMBER, DECIMAL, MONEY, DATE, TIME, PHONE, CHOICE, BOOL, REF, PHOTO }

class Field(val key: String, val label: String, val type: FT = FT.TEXT, val opts: List<String> = emptyList(), val required: Boolean = false, val hint: String = "", val help: String = "",
            val ref: String = "", val showIf: ((Map<String, String>) -> Boolean)? = null, val head: String = "", val default: (Sql.() -> String)? = null)

/** Records of another kind that hang on this one, shown on its page. */
class Kid(val kind: String, val parent: String, val title: String)

/** Everything the app needs to list, show, edit and print one kind of record. The pages themselves are the same for all. */
class Kind(
    val table: String, val title: String, val one: String, val icon: ImageVector, val fields: List<Field>,
    /** The records with the names of what they point to. */
    val sql: String = "SELECT * FROM $table",
    val order: String = "id DESC", val search: List<String> = listOf("name"),
    val filter: String = "", val dateCol: String = "", val sumCol: String = "",
    val name: (Rec) -> String, val sub: (Rec) -> String = { "" }, val trail: (Rec) -> String = { "" }, val tone: (Rec) -> String = { "" },
    val photo: String = "", val kids: List<Kid> = emptyList(), val print: List<Pair<String, (Rec) -> String>> = emptyList(),
    val empty: String = "", val keepReason: String = "", val saved: (Sql.(id: Long) -> Unit)? = null,
    val acts: (Rec) -> List<Act> = { emptyList() }, val strike: (Rec) -> Boolean = { false })

fun join(vararg s: String) = s.filter { it.isNotBlank() }.joinToString(" · ")

object Opts {
    val blood = listOf("A+", "A-", "B+", "B-", "O+", "O-", "AB+", "AB-")
    val stay = listOf("Day student", "Boarding", "Lillah boarding (orphan)")
    val status = listOf("Studying", "Left", "Completed")
    val relation = listOf("Father", "Mother", "Brother", "Uncle", "Grandfather", "Other")
    val roles = listOf("Principal", "Teacher", "Hafez", "Imam", "Muazzin", "Cook", "Caretaker", "Accountant", "Guard", "Other")
    val sections = listOf("Mosque", "Hifz khana", "Nurani", "Dakhil", "Boarding", "Whole complex")
    val pay = listOf("Cash", "bKash", "Nagad", "Rocket", "Bank", "Other")
    val teams = listOf("Stage", "Sound", "Light & power", "Food", "Water & wudu", "Parking", "Security", "Reception", "Women's side", "Cleaning", "Fund collection", "Other")
    val honor = listOf("Mufti", "Maulana", "Hafez", "Allama", "Qari", "Sheikh", "Pir Saheb", "Dr.", "Hujur", "Mr.")
    val spend = listOf("Building work", "Mahfil and events", "Electricity and gas", "Repairs", "Furniture", "Books and paper", "Transport", "Help for students", "Other")
}

/** Names of things that others point to. */
object Refs {
    fun list(db: Sql, ref: String): List<Pair<String, String>> = when (ref) {
        "student" -> School.studying(db).map { it["id"] to join(it["name"], it["cls"], if (it.has("roll")) "Roll " + it["roll"] else "") }
        "event" -> db.recs("SELECT id,title,date FROM event ORDER BY date DESC").map { it["id"] to join(it["title"], Fmt.date(it["date"])) }
        "class" -> School.classes(db).map { it["id"] to it["name"] }
        "fund" -> db.recs("SELECT id,name FROM fund WHERE active=1 ORDER BY sort,id").map { it["id"] to it["name"] }
        "staff" -> db.recs("SELECT id,name,role FROM staff WHERE status='Working' ORDER BY name").map { it["id"] to join(it["name"], it["role"]) }
        "book" -> db.recs("SELECT id,title,author FROM book ORDER BY title COLLATE NOCASE").map { it["id"] to join(it["title"], it["author"]) }
        else -> emptyList()
    }
    fun name(db: Sql, ref: String, id: String): String = if (id.isBlank()) "" else db.str("SELECT ${if (ref == "event" || ref == "book") "title" else "name"} FROM $ref WHERE id=?", id.toLongOrNull())
}

private fun call(r: Rec) = Act("Call", Icons.Rounded.Call) { P.call(r["phone"]) }
private fun msg(r: Rec) = Act("Message", Icons.Rounded.Sms) { P.sms(listOf(r["phone"]), "") }
private val today: Sql.() -> String = { Fmt.today() }

object Kinds {
    private const val EV = "SELECT x.*, v.title AS event FROM"
    val all: Map<String, Kind> = listOf(
        Kind("staff", "Teachers and staff", "Staff member", Icons.Rounded.Groups, listOf(
                Field("photo", "Photo", FT.PHOTO), Field("name", "Name", required = true), Field("name_bn", "Name in Bangla", hint = "বাংলায় নাম", help = "For ID cards and papers in Bangla"),
                Field("role", "Role", FT.CHOICE, Opts.roles, required = true), Field("section", "Works in", FT.CHOICE, Opts.sections), Field("phone", "Phone", FT.PHONE),
                Field("salary", "Monthly salary", FT.MONEY, head = "Salary"), Field("fund_id", "Paid from", FT.REF, ref = "fund", help = "The fund this salary comes out of"),
                Field("fund2_id", "Part of it from another fund", FT.REF, ref = "fund", showIf = { !it["fund_id"].isNullOrBlank() }), Field("fund2_amount", "How much of it from that fund", FT.MONEY, showIf = { !it["fund2_id"].isNullOrBlank() }),
                Field("joined", "Joined", FT.DATE, head = "More"), Field("qualification", "Qualification"), Field("blood", "Blood group", FT.CHOICE, Opts.blood), Field("address", "Address", FT.MULTI),
                Field("status", "Status", FT.CHOICE, listOf("Working", "Left"), default = { "Working" }), Field("left_on", "Left on", FT.DATE, showIf = { it["status"] == "Left" }), Field("notes", "Notes", FT.MULTI)),
            order = "status='Left', name COLLATE NOCASE", search = listOf("name", "name_bn", "role", "phone"), filter = "role", photo = "photo",
            name = { it["name"] }, sub = { join(it["role"], it["section"]) }, trail = { if (it["status"] == "Left") "Left" else if (it.long("salary") > 0) Fmt.tk(it.long("salary")) else "" },
            print = listOf("Name" to { r -> r["name"] }, "Role" to { r -> r["role"] }, "Works in" to { r -> r["section"] }, "Phone" to { r -> r["phone"] }, "Salary" to { r -> if (r.long("salary") > 0) Fmt.num(r.long("salary")) else "" }),
            empty = "Add the hafez, imam, muazzin, cook and teachers. The salary sheet and ID cards use this list.", keepReason = "Salaries already paid would disappear from the accounts too. Better: open Edit and set the status to Left.",
            saved = { Money.salaryChanged(this, it) },
            acts = { r -> listOf(call(r), msg(r), Act("Salary", Icons.Rounded.Payments) { Nav.go("salary") }, Act("ID card", Icons.Rounded.Badge) { Papers.go { idCards(this, listOf(r), true) } }) }),

        Kind("event", "Events", "Event", Icons.Rounded.Event, listOf(
                Field("title", "Event name", required = true, hint = "Annual Waz Mahfil 2027"), Field("title_bn", "Name in Bangla", hint = "বার্ষিক ওয়াজ মাহফিল"),
                Field("kind", "Type", FT.CHOICE, listOf("Waz mahfil", "Jalsa", "Annual function", "Hifz graduation (dastarbandi)", "Prize giving", "Exam", "Meeting", "Other"), default = { "Waz mahfil" }),
                Field("date", "Date", FT.DATE, required = true), Field("end_date", "Last day", FT.DATE, help = "Only when it is longer than one day"), Field("start", "Starts at", FT.TIME), Field("finish", "Ends at", FT.TIME), Field("venue", "Place", hint = "Madrasa field"),
                Field("president", "Presided by (sabhapati)", head = "People"), Field("chief", "Chief guest"), Field("organizer", "Organised by"), Field("contact", "Contact phone", FT.PHONE), Field("budget", "Budget", FT.MONEY, head = "More"), Field("notes", "Notes", FT.MULTI)),
            order = "date DESC", search = listOf("title", "title_bn", "venue"), name = { it["title"] }, sub = { join(Fmt.date(it["date"]), it["venue"]) },
            trail = { e -> Fmt.daysUntil(e["date"])?.let { when { it == 0L -> "Today"; it == 1L -> "Tomorrow"; it > 0 -> "In $it days"; else -> "" } } ?: "" },
            kids = listOf(Kid("event_program", "event_id", "Program"), Kid("event_task", "event_id", "To do"), Kid("money", "event_id", "Money for this event")),
            print = listOf("Event" to { r -> r["title"] }, "Date" to { r -> Fmt.date(r["date"]) }, "Place" to { r -> r["venue"] }), empty = "Plan the mahfil here: date, program, to-dos and money, then speakers, volunteers and a poster."),
        Kind("event_program", "Program", "Program item", Icons.Rounded.Schedule, listOf(Field("time", "Time", FT.TIME), Field("item", "What happens", required = true, hint = "Tilawat, Naat, Waz"), Field("by_name", "By whom")),
            order = "CASE WHEN time='' THEN '99' ELSE time END, id", name = { it["item"] }, sub = { it["by_name"] }, trail = { Fmt.time(it["time"]) }),
        Kind("event_task", "To do", "To-do", Icons.Rounded.TaskAlt, listOf(Field("task", "What to do", required = true, hint = "Book the sound system"), Field("who", "Who does it"), Field("due", "By", FT.DATE), Field("done", "Done", FT.BOOL)),
            order = "done, CASE WHEN due='' THEN '9999' ELSE due END, id", name = { it["task"] }, sub = { join(it["who"], if (it.has("due")) "By " + Fmt.date(it["due"]) else "") }, trail = { if (it.yes("done")) "Done" else "" }, tone = { if (it.yes("done")) "good" else "" }, strike = { it.yes("done") }),
        Kind("speaker", "Speakers", "Speaker", Icons.Rounded.RecordVoiceOver, listOf(
                Field("event_id", "Event", FT.REF, ref = "event"), Field("honor", "Title", FT.CHOICE, Opts.honor), Field("name", "Name", required = true), Field("name_bn", "Name in Bangla", help = "For the poster"), Field("origin", "From, or position", hint = "Khatib of ..."),
                Field("phone", "Phone", FT.PHONE), Field("status", "Status", FT.CHOICE, listOf("Planned", "Invited", "Confirmed", "Declined"), default = { "Planned" }),
                Field("role", "Role", FT.CHOICE, listOf("Main speaker", "Special speaker", "Speaker", "Sabhapati", "Chief guest", "Special guest", "Qari / Naat"), default = { "Speaker" }), Field("topic", "Topic"), Field("day", "Day", FT.DATE), Field("slot", "Speaking time", FT.TIME),
                Field("hadiya", "Hadiya", FT.MONEY), Field("travel", "Travel and pick-up", hint = "Car from the airport"), Field("notes", "Notes", FT.MULTI)),
            sql = "$EV speaker x LEFT JOIN event v ON v.id=x.event_id", order = "CASE WHEN day='' THEN '9999' ELSE day END, CASE WHEN slot='' THEN '99' ELSE slot END, name", search = listOf("name", "name_bn", "origin", "phone"), filter = "status",
            name = { (it["honor"] + " " + it["name"]).trim() }, sub = { join(it["role"], it["origin"], Fmt.time(it["slot"])) }, trail = { it["status"] }, tone = { when (it["status"]) { "Confirmed" -> "good"; "Declined" -> "bad"; else -> "" } },
            print = listOf("Name" to { r -> (r["honor"] + " " + r["name"]).trim() }, "From" to { r -> r["origin"] }, "Role" to { r -> r["role"] }, "Time" to { r -> Fmt.time(r["slot"]) }, "Phone" to { r -> r["phone"] }, "Status" to { r -> r["status"] }),
            empty = "List the speakers for the mahfil. The poster and the printed program take their names from here.", acts = { listOf(call(it), msg(it)) }),
        Kind("volunteer", "Volunteers", "Volunteer", Icons.Rounded.VolunteerActivism, listOf(
                Field("event_id", "Event", FT.REF, ref = "event"), Field("name", "Name", required = true), Field("phone", "Phone", FT.PHONE), Field("team", "Duty", FT.CHOICE, Opts.teams, required = true), Field("leader", "Team leader", FT.BOOL), Field("shift", "Time", hint = "Whole night"), Field("notes", "Notes", FT.MULTI)),
            sql = "$EV volunteer x LEFT JOIN event v ON v.id=x.event_id", order = "team, leader DESC, name", search = listOf("name", "phone", "team"), filter = "team", name = { it["name"] }, sub = { join(it["team"], it["shift"]) }, trail = { if (it.yes("leader")) "Leader" else "" },
            print = listOf("Duty" to { r -> r["team"] }, "Name" to { r -> r["name"] + if (r.yes("leader")) " ★" else "" }, "Phone" to { r -> r["phone"] }, "Time" to { r -> r["shift"] }), empty = "Give each volunteer a duty: stage, sound, food, parking and so on.", acts = { listOf(call(it), msg(it)) }),

        Kind("receipt", "Donation receipts", "Receipt", Icons.Rounded.ReceiptLong, listOf(
                Field("no", "Receipt no.", FT.NUMBER, required = true, default = { Meta.nextNo(this, "receipt").toString() }), Field("date", "Date", FT.DATE, required = true, default = today), Field("donor", "Donor's name", required = true), Field("amount", "Amount", FT.MONEY, required = true),
                Field("fund_id", "Fund", FT.REF, ref = "fund", required = true), Field("method", "Paid by", FT.CHOICE, Opts.pay, default = { "Cash" }), Field("txn", "Transaction ID", showIf = { (it["method"] ?: "Cash") != "Cash" }),
                Field("phone", "Phone", FT.PHONE, head = "More"), Field("address", "Address"), Field("event_id", "For an event", FT.REF, ref = "event"), Field("by_name", "Received by", default = { str("SELECT by_name FROM receipt ORDER BY id DESC LIMIT 1") }), Field("notes", "Notes", FT.MULTI)),
            sql = "SELECT x.*, f.name AS fund, f.name_bn AS fund_bn, v.title AS event FROM receipt x LEFT JOIN fund f ON f.id=x.fund_id LEFT JOIN event v ON v.id=x.event_id", order = "no DESC, id DESC", search = listOf("donor", "no", "phone", "address", "txn"), filter = "fund_id", dateCol = "date", sumCol = "amount",
            name = { it["donor"] }, sub = { join("No. " + it["no"], it["fund"], Fmt.dateShort(it["date"])) }, trail = { Fmt.tk(it.long("amount")) }, strike = { it.yes("cancelled") },
            print = listOf("No." to { r -> r["no"] }, "Date" to { r -> Fmt.date(r["date"]) }, "Donor" to { r -> r["donor"] }, "Fund" to { r -> r["fund"] }, "Paid by" to { r -> r["method"] }, "Amount" to { r -> if (r.yes("cancelled")) "Cancelled" else Fmt.num(r.long("amount")) }),
            empty = "Write each donation once and print it with an office copy. The numbers run on by themselves.", saved = { id -> Meta.usedNo(this, "receipt", long("SELECT no FROM receipt WHERE id=?", id)) }),
        Kind("money", "Other money", "Entry", Icons.Rounded.SwapVert, listOf(
                Field("dir", "Money", FT.CHOICE, listOf("out", "in"), default = { "out" }), Field("item", "What for", required = true, hint = "500 bricks"), Field("amount", "Amount", FT.MONEY, required = true), Field("date", "Date", FT.DATE, required = true, default = today),
                Field("fund_id", "Fund", FT.REF, ref = "fund"), Field("category", "Kind", FT.CHOICE, Opts.spend), Field("person", "Paid to, or from"), Field("method", "Paid by", FT.CHOICE, Opts.pay, default = { "Cash" }), Field("event_id", "For an event", FT.REF, ref = "event"), Field("notes", "Notes", FT.MULTI)),
            sql = "SELECT x.*, f.name AS fund, v.title AS event FROM money x LEFT JOIN fund f ON f.id=x.fund_id LEFT JOIN event v ON v.id=x.event_id", order = "date DESC, id DESC", search = listOf("item", "person", "category"), filter = "dir", dateCol = "date", sumCol = "amount",
            name = { it["item"] }, sub = { join(Fmt.dateShort(it["date"]), it["person"], it["fund"]) }, trail = { (if (it["dir"] == "in") "+" else "−") + Fmt.tk(it.long("amount")) }, tone = { if (it["dir"] == "in") "good" else "" },
            print = listOf("Date" to { r -> Fmt.date(r["date"]) }, "What for" to { r -> r["item"] }, "Kind" to { r -> r["category"] }, "Paid to" to { r -> r["person"] }, "Fund" to { r -> r["fund"] }, "Amount" to { r -> (if (r["dir"] == "in") "+" else "−") + Fmt.num(r.long("amount")) }),
            empty = "Write what was spent on building work, repairs, bills and mahfils, and other money that came in."),

        Kind("notice", "Notices", "Notice", Icons.Rounded.Campaign, listOf(
                Field("title", "Subject", required = true, hint = "বিষয়"), Field("body", "Notice", FT.MULTI, required = true, hint = "Write in Bangla or English"), Field("audience", "For", FT.CHOICE, listOf("All", "Students", "Guardians", "Teachers and staff", "Public"), default = { "All" }),
                Field("date", "Date", FT.DATE, default = today), Field("no", "Notice no.", default = { (long("SELECT COALESCE(MAX(CAST(no AS INTEGER)),0) FROM notice") + 1).toString() }), Field("signer", "Signed by", default = { Meta.get(this, "p_principal") })),
            order = "date DESC, id DESC", search = listOf("title", "body"), name = { it["title"] }, sub = { join(Fmt.date(it["date"]), "For " + it["audience"].lowercase()) }, empty = "Write a notice, print it on the madrasa's letterhead, or share it.",
            acts = { r -> listOf(Act("Print", Icons.Rounded.Print) { Papers.go { notice(this, r) } }, Act("Share", Icons.Rounded.Share) { work({ s: String -> P.share(s) }) { Papers.noticeText(this, r) } },
                Act("Text all", Icons.Rounded.Sms) { work({ x: Pair<List<String>, String> -> if (x.first.isEmpty()) P.toast("No guardian phone numbers yet") else P.sms(x.first, x.second) }) { School.studying(this).map { it["phone"] }.filter { it.isNotBlank() }.distinct() to Papers.noticeText(this, r) } }) }),
        Kind("certificate", "Certificates", "Certificate", Icons.Rounded.WorkspacePremium, listOf(
                Field("kind", "Type", FT.CHOICE, listOf("Testimonial", "Character certificate", "Studying certificate", "Hifz completion (Sanad)", "Appreciation", "Participation"), required = true), Field("student_id", "Student", FT.REF, ref = "student"), Field("person", "Or a name", help = "For somebody who is not on the student list", showIf = { it["student_id"].isNullOrBlank() }),
                Field("extra", "Exam, result or reason", hint = "Dakhil 2026, GPA 5.00"), Field("date", "Date", FT.DATE, default = today), Field("no", "Serial no.", FT.NUMBER, default = { Meta.nextNo(this, "certificate").toString() })),
            sql = "SELECT x.*, s.name AS sname, s.name_bn AS sname_bn, s.father FROM certificate x LEFT JOIN student s ON s.id=x.student_id", order = "no DESC, id DESC", search = listOf("sname", "person", "kind", "no"), filter = "kind",
            name = { it["sname"].ifBlank { it["person"] } }, sub = { join(it["kind"], "No. " + it["no"], Fmt.date(it["date"])) }, empty = "Testimonials, character and hifz certificates, printed on one page with a border.",
            saved = { id -> val r = byId("certificate", id)!!; if (r.long("no") > 0) Meta.usedNo(this, "certificate", r.long("no")); if (r.has("student_id") && !r.has("class_name")) exec("UPDATE certificate SET class_name=? WHERE id=?", School.student(this, r.long("student_id"))?.get("cls") ?: "", id) },
            acts = { r -> listOf(Act("Print", Icons.Rounded.Print) { Papers.go { certificate(this, r) } }) }),
        Kind("qpaper", "Question papers", "Question paper", Icons.Rounded.Quiz, listOf(Field("exam", "Exam", required = true, hint = "Annual exam 2026", default = { str("SELECT exam FROM qpaper ORDER BY id DESC LIMIT 1") }), Field("class_id", "Class", FT.REF, ref = "class"), Field("subject", "Subject", required = true), Field("full_marks", "Full marks", FT.NUMBER, default = { "100" }), Field("time", "Time", hint = "3 hours"), Field("note", "Instructions", FT.MULTI, hint = "Answer any five")),
            sql = "SELECT x.*, c.name AS cls, c.name_bn AS cls_bn FROM qpaper x LEFT JOIN class c ON c.id=x.class_id", search = listOf("subject", "exam"), name = { join(it["subject"], it["cls"]) }, sub = { it["exam"] }, kids = listOf(Kid("qp_item", "paper_id", "Questions")),
            empty = "Type the questions once. The paper prints with the madrasa's name, class, time and marks.", acts = { r -> listOf(Act("Print paper", Icons.Rounded.Print) { Papers.go { qpaper(this, r) } }) }),
        Kind("qp_item", "Questions", "Question", Icons.Rounded.Quiz, listOf(Field("q", "Question", FT.MULTI, required = true), Field("marks", "Marks", FT.NUMBER), Field("section", "Section", hint = "Part A", default = { str("SELECT section FROM qp_item ORDER BY id DESC LIMIT 1") }), Field("sort", "Place in the paper", FT.NUMBER, default = { (long("SELECT COALESCE(MAX(sort),0) FROM qp_item") + 1).toString() })),
            order = "sort, id", name = { it["q"].lines().first().take(90) }, sub = { it["section"] }, trail = { if (it.has("marks")) it["marks"] else "" }),

        Kind("book", "Library", "Book", Icons.AutoMirrored.Rounded.MenuBook, listOf(Field("title", "Book", required = true), Field("author", "Writer"), Field("category", "Subject", FT.CHOICE, listOf("Quran & Tafsir", "Hadith", "Fiqh", "Arabic", "Bangla", "English", "Math & Science", "History", "Other")), Field("copies", "Copies", FT.NUMBER, default = { "1" }), Field("shelf", "Shelf"), Field("notes", "Notes", FT.MULTI)),
            sql = School.BOOK, order = "title COLLATE NOCASE", search = listOf("title", "author", "shelf"), filter = "category", name = { it["title"] }, sub = { join(it["author"], if (it.has("shelf")) "Shelf " + it["shelf"] else "") }, trail = { "${maxOf(0, it.int("copies") - it.int("lent"))} of ${it["copies"]} in" }, tone = { if (it.int("copies") <= it.int("lent")) "bad" else "" },
            kids = listOf(Kid("loan", "book_id", "Given out")), print = listOf("Book" to { r -> r["title"] }, "Writer" to { r -> r["author"] }, "Subject" to { r -> r["category"] }, "Copies" to { r -> r["copies"] }, "Shelf" to { r -> r["shelf"] }), empty = "Add the books, then note who borrowed each one."),
        Kind("loan", "Given out", "Loan", Icons.Rounded.SwapHoriz, listOf(Field("book_id", "Book", FT.REF, ref = "book", required = true), Field("student_id", "Student", FT.REF, ref = "student"), Field("person", "Or somebody else", showIf = { it["student_id"].isNullOrBlank() }), Field("issued", "Given on", FT.DATE, default = today), Field("due", "Bring back by", FT.DATE, default = { Fmt.plusDays(Fmt.today(), 14) }), Field("returned", "Came back on", FT.DATE)),
            sql = "SELECT x.*, s.name AS sname, s.phone, b.title AS book FROM loan x LEFT JOIN student s ON s.id=x.student_id JOIN book b ON b.id=x.book_id", order = "returned<>'', due, id", search = listOf("sname", "person", "book"), name = { it["sname"].ifBlank { it["person"].ifBlank { "Somebody" } } }, sub = { join(it["book"], if (it.has("returned")) "Came back " + Fmt.date(it["returned"]) else if (it.has("due")) "Bring back by " + Fmt.date(it["due"]) else "") },
            trail = { if (it.has("returned")) "Returned" else if ((Fmt.daysUntil(it["due"]) ?: 0) < 0) "Late" else "Out" }, tone = { if (!it.has("returned") && (Fmt.daysUntil(it["due"]) ?: 0) < 0) "bad" else "" }),
        Kind("meal", "Boarding meals", "Day", Icons.Rounded.Restaurant, listOf(Field("date", "Date", FT.DATE, required = true, default = today), Field("b", "Breakfast, people", FT.NUMBER, default = { str("SELECT b FROM meal ORDER BY date DESC LIMIT 1") }), Field("l", "Lunch, people", FT.NUMBER, default = { str("SELECT l FROM meal ORDER BY date DESC LIMIT 1") }), Field("d", "Dinner, people", FT.NUMBER, default = { str("SELECT d FROM meal ORDER BY date DESC LIMIT 1") }),
                Field("items", "What was cooked", FT.MULTI, hint = "Rice, dal, fish"), Field("cost", "Bazaar cost", FT.MONEY, help = "Only what is not written in Kitchen stock, so nothing is counted twice."), Field("notes", "Notes", FT.MULTI)),
            order = "date DESC, id DESC", search = listOf("items", "date"), dateCol = "date", sumCol = "cost", name = { join(Fmt.date(it["date"]), Fmt.dayName(it["date"])) }, sub = { join("${it.int("b")} · ${it.int("l")} · ${it.int("d")} people", it["items"]) }, trail = { if (it.long("cost") > 0) Fmt.tk(it.long("cost")) else "" },
            print = listOf("Date" to { r -> Fmt.date(r["date"]) }, "Breakfast" to { r -> r["b"] }, "Lunch" to { r -> r["l"] }, "Dinner" to { r -> r["d"] }, "Cooked" to { r -> r["items"] }, "Cost" to { r -> Fmt.num(r.long("cost")) }), empty = "Write how many ate each meal and the bazaar cost. The month's total and the cost of one meal are worked out for you."),
        Kind("stock", "Kitchen stock", "Item", Icons.Rounded.Inventory2, listOf(Field("name", "Item", required = true, hint = "Rice"), Field("unit", "Unit", FT.CHOICE, listOf("kg", "litre", "pcs", "packet", "sack", "dozen"), default = { "kg" }), Field("low", "Warn me below", FT.DECIMAL, hint = "20"), Field("notes", "Notes")),
            sql = School.STOCK, order = "name COLLATE NOCASE", name = { it["name"] }, sub = { if (it.num("low") > 0 && it.num("qty") < it.num("low")) "Running low, warn below ${Fmt.plain(it.num("low"))} ${it["unit"]}" else it["notes"] }, trail = { Fmt.plain(it.num("qty")) + " " + it["unit"] }, tone = { if (it.num("low") > 0 && it.num("qty") < it.num("low")) "bad" else "" },
            kids = listOf(Kid("stock_move", "stock_id", "In and out")), print = listOf("Item" to { r -> r["name"] }, "In stock" to { r -> Fmt.plain(r.num("qty")) + " " + r["unit"] }, "Warn below" to { r -> if (r.num("low") > 0) Fmt.plain(r.num("low")) else "" }), empty = "Add rice, dal, oil and so on. Note what comes in and what is used; you see at once what is running low."),
        Kind("stock_move", "In and out", "Entry", Icons.Rounded.SwapVert, listOf(Field("dir", "Type", FT.CHOICE, listOf("In", "Out"), default = { "In" }), Field("qty", "How much", FT.DECIMAL, required = true), Field("date", "Date", FT.DATE, required = true, default = today), Field("cost", "Cost", FT.MONEY, help = "Leave empty when it was given", showIf = { it["dir"] != "Out" }), Field("note", "Note", hint = "Given by ...")),
            sql = "SELECT x.*, k.unit FROM stock_move x JOIN stock k ON k.id=x.stock_id", order = "date DESC, id DESC", name = { (if (it["dir"] == "Out") "Used " else "Came in ") + Fmt.plain(it.num("qty")) + " " + it["unit"] }, sub = { join(Fmt.dateShort(it["date"]), it["note"]) }, trail = { if (it.long("cost") > 0) Fmt.tk(it.long("cost")) else "" }),
        Kind("alumni", "Former students", "Former student", Icons.Rounded.HistoryEdu, listOf(Field("name", "Name", required = true), Field("batch", "Left in (year)", FT.NUMBER), Field("finished", "Finished", hint = "Hifz, Class 10"), Field("now_doing", "Now", hint = "Imam in Dhaka"), Field("phone", "Phone", FT.PHONE), Field("address", "Address"), Field("notes", "Notes", FT.MULTI)),
            order = "batch DESC, name COLLATE NOCASE", search = listOf("name", "batch", "now_doing", "phone"), filter = "finished", name = { it["name"] }, sub = { join(it["finished"], it["batch"], it["now_doing"]) },
            print = listOf("Name" to { r -> r["name"] }, "Year" to { r -> r["batch"] }, "Finished" to { r -> r["finished"] }, "Now" to { r -> r["now_doing"] }, "Phone" to { r -> r["phone"] }), empty = "Who studied here and what they do now. Students who complete join this list by themselves.", acts = { listOf(call(it), msg(it)) }),
    ).associateBy { it.table }
    operator fun get(k: String): Kind = all.getValue(k)
}

/** Every tool, by the part of the madrasa it belongs to. */
class Tool(val title: String, val group: String, val icon: ImageVector, val words: String, val open: () -> Unit)
object Tools {
    private fun k(t: String, group: String, title: String, words: String) = Tool(title, group, Kinds[t].icon, words) { Nav.go("list", "kind" to t) }
    val groups = listOf("Students", "Money", "Mahfil", "Boarding", "Office")
    val all = listOf(
        Tool("Attendance", "Students", Icons.Rounded.FactCheck, "হাজিরা present absent") { Nav.go("attendance") },
        Tool("Hifz", "Students", Icons.Rounded.AutoStories, "হিফজ para sabaq quran") { Nav.go("hifz") },
        Tool("Exams and marks", "Students", Icons.Rounded.Grading, "marksheet result পরীক্ষা নম্বর") { Nav.go("exams") },
        k("qpaper", "Students", "Question papers", "প্রশ্ন"),
        Tool("Guardians", "Students", Icons.Rounded.ContactPhone, "অভিভাবক parents call sms") { Nav.go("guardians") },
        k("certificate", "Students", "Certificates", "সনদ testimonial character"),
        Tool("ID cards", "Students", Icons.Rounded.Badge, "আইডি কার্ড") { Nav.go("idcards") },
        k("alumni", "Students", "Former students", "alumni প্রাক্তন"),
        Tool("Fees", "Money", Icons.Rounded.Payments, "বেতন ফি due") { Nav.go("fees") },
        k("receipt", "Money", "Donation receipts", "রসিদ দান donor"),
        Tool("Salary sheet", "Money", Icons.Rounded.AccountBalanceWallet, "বেতন শিট advance") { Nav.go("salary") },
        k("money", "Money", "Other money", "খরচ expense bill income"),
        Tool("Funds", "Money", Icons.Rounded.AccountBalance, "ফান্ড balance zakat") { Nav.go("funds") },
        Tool("Building fund", "Money", Icons.Rounded.Foundation, "নির্মাণ target") { work({ id: Long -> if (id > 0) Nav.go("fund", "id" to id) else Nav.go("funds") }) { long("SELECT id FROM fund WHERE name='Building fund'") } },
        k("event", "Mahfil", "Event planner", "মাহফিল ওয়াজ program"),
        k("speaker", "Mahfil", "Speakers", "বক্তা"),
        k("volunteer", "Mahfil", "Volunteers", "স্বেচ্ছাসেবক"),
        Tool("Posters", "Mahfil", Icons.Rounded.Palette, "পোস্টার") { Nav.go("posters") },
        k("meal", "Boarding", "Boarding meals", "খাবার বোর্ডিং"),
        Tool("Weekly menu", "Boarding", Icons.Rounded.RestaurantMenu, "খাবার তালিকা") { Nav.go("menu") },
        k("stock", "Boarding", "Kitchen stock", "চাল ডাল rice"),
        k("staff", "Office", "Teachers and staff", "শিক্ষক কর্মচারী"),
        k("notice", "Office", "Notices", "নোটিশ"),
        k("book", "Office", "Library", "লাইব্রেরি কিতাব"),
        Tool("Seal maker", "Office", Icons.Rounded.Verified, "সিল stamp") { Nav.go("seal") },
    )
}
