package bd.shad.madrasa

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector

enum class FType { TEXT, MULTI, NUMBER, MONEY, DATE, TIME, MONTH, PHONE, CHOICE, BOOL, REF, PHOTO }

data class Field(
    val key: String,
    val label: String,
    val type: FType = FType.TEXT,
    val options: List<String> = emptyList(),
    val required: Boolean = false,
    val hint: String = "",
    val default: (() -> String)? = null,
    val ref: String? = null,
    val refFilter: ((Rec) -> Boolean)? = null,
    val showIf: ((Map<String, String>) -> Boolean)? = null
)

data class ChildDef(
    val col: String,
    val parentKey: String,
    val title: String,
    val singular: String,
    val fields: List<Field>,
    val titleOf: (Rec) -> String,
    val subOf: (Rec) -> String = { "" },
    val trailOf: (Rec) -> String = { "" },
    val sort: (List<Rec>) -> List<Rec> = { l -> l.sortedBy { it.id } }
)

/** A button on a record's page (print, call, make poster...). */
data class RecAction(val label: String, val icon: ImageVector, val run: (Rec) -> Unit)

data class ModuleDef(
    val key: String,
    val title: String,
    val singular: String,
    val col: String,
    val fields: List<Field>,
    val titleOf: (Rec) -> String,
    val subOf: (Rec) -> String = { "" },
    val trailOf: (Rec) -> String = { "" },
    val children: List<ChildDef> = emptyList(),
    val sort: (List<Rec>) -> List<Rec> = { l -> l.sortedByDescending { it.id } },
    val filterKey: String? = null,
    val photoKey: String? = null,
    /** Columns for the printed list: header to value. */
    val table: List<Pair<String, (Rec) -> String>> = emptyList(),
    val actions: () -> List<RecAction> = { emptyList() },
    val listActions: () -> List<RecAction> = { emptyList() },
    val emptyHint: String = ""
)

object Lists {
    val classes = listOf("Hifz", "Nurani 1", "Nurani 2", "Nurani 3", "Nurani 4", "Nurani 5",
        "Class 6", "Class 7", "Class 8", "Class 9", "Class 10", "Other")
    val classesBn = mapOf("Hifz" to "হিফজ বিভাগ", "Nurani 1" to "নূরানী ১ম", "Nurani 2" to "নূরানী ২য়", "Nurani 3" to "নূরানী ৩য়",
        "Nurani 4" to "নূরানী ৪র্থ", "Nurani 5" to "নূরানী ৫ম", "Class 6" to "৬ষ্ঠ শ্রেণি", "Class 7" to "৭ম শ্রেণি",
        "Class 8" to "৮ম শ্রেণি", "Class 9" to "৯ম শ্রেণি", "Class 10" to "১০ম শ্রেণি", "Other" to "অন্যান্য")
    val funds = listOf("Mosque", "Madrasa", "Hifz khana", "Lillah boarding (orphanage)", "Building fund", "Waz mahfil",
        "Zakat", "Sadaqah", "Qurbani", "General")
    val fundsBn = mapOf("Mosque" to "মসজিদ", "Madrasa" to "মাদ্রাসা", "Hifz khana" to "হিফজখানা",
        "Lillah boarding (orphanage)" to "লিল্লাহ বোর্ডিং (এতিমখানা)", "Building fund" to "নির্মাণ ফান্ড", "Waz mahfil" to "ওয়াজ মাহফিল",
        "Zakat" to "যাকাত", "Sadaqah" to "সদকা", "Qurbani" to "কুরবানি", "General" to "সাধারণ")
    val payMethods = listOf("Cash", "bKash", "Nagad", "Rocket", "Bank", "Other")
    val payMethodsBn = mapOf("Cash" to "নগদ", "bKash" to "বিকাশ", "Nagad" to "নগদ (মোবাইল)", "Rocket" to "রকেট", "Bank" to "ব্যাংক", "Other" to "অন্যান্য")
    val blood = listOf("A+", "A-", "B+", "B-", "O+", "O-", "AB+", "AB-")
    val roles = listOf("Principal", "Teacher", "Hafez", "Imam", "Muazzin", "Cook", "Caretaker", "Accountant", "Guard", "Other")
    val days = Fmt.daysEn
    val teams = listOf("Stage", "Sound", "Light & power", "Food", "Water & wudu", "Parking", "Security", "Reception",
        "Women's side", "Cleaning", "Fund collection", "Other")
    val speakerTitles = listOf("Mufti", "Maulana", "Hafez", "Allama", "Qari", "Sheikh", "Pir Saheb", "Dr.", "Hujur", "Mr.")
}

fun studentLabel(r: Rec): String = r["name"] + " · " + r["cls"] + (if (r["roll"].isNotBlank()) " · Roll " + r["roll"] else "")
fun refName(col: String, id: String): String {
    val r = Db.get(col, id.toLongOrNull() ?: return "") ?: return ""
    return when (col) {
        "students", "staff", "speakers", "volunteers", "alumni" -> r["name"]
        "events" -> r["title"]
        "books" -> r["title"]
        "exams" -> r["name"]
        else -> r["name"].ifBlank { r["title"] }
    }
}
fun refLabel(col: String, r: Rec): String = when (col) {
    "students" -> studentLabel(r)
    "staff" -> r["name"] + " · " + r["role"]
    "events" -> r["title"] + (if (r["date"].isNotBlank()) " · " + Fmt.date(r["date"]) else "")
    "books" -> r["title"] + (if (r["author"].isNotBlank()) " · " + r["author"] else "")
    "exams" -> r["name"] + " · " + r["cls"]
    else -> r["name"].ifBlank { r["title"] }
}

/** Money in stock / library that depends on child records. */
fun stockQty(item: Rec): Double = Db.where("stock_move", "item", item.id.toString())
    .sumOf { if (it["kind"] == "Out") -it.num("qty") else it.num("qty") }

fun bookOut(book: Rec): Int = Db.where("book_issue", "book", book.id.toString()).count { it["returned"].isBlank() }

object Modules {
    private val date = { Fmt.today() }

    val students = ModuleDef(
        key = "students", title = "Students", singular = "Student", col = "students",
        fields = listOf(
            Field("photo", "Photo", FType.PHOTO),
            Field("name", "Name", required = true),
            Field("nameBn", "Name in Bangla", hint = "বাংলায় নাম"),
            Field("cls", "Class", FType.CHOICE, Lists.classes, required = true),
            Field("roll", "Roll", FType.NUMBER),
            Field("father", "Father's name"),
            Field("mother", "Mother's name"),
            Field("guardian", "Guardian's name", hint = "If not the father"),
            Field("relation", "Guardian is", FType.CHOICE, listOf("Father", "Mother", "Brother", "Uncle", "Grandfather", "Other")),
            Field("phone", "Guardian phone", FType.PHONE),
            Field("phone2", "Other phone", FType.PHONE),
            Field("address", "Address", FType.MULTI),
            Field("dob", "Date of birth", FType.DATE),
            Field("blood", "Blood group", FType.CHOICE, Lists.blood),
            Field("admitted", "Admission date", FType.DATE, default = date),
            Field("stay", "Stays", FType.CHOICE, listOf("Day student", "Boarding", "Lillah boarding (orphan)"), default = { "Day student" }),
            Field("fee", "Monthly fee (Tk)", FType.MONEY, hint = "0 if free"),
            Field("status", "Status", FType.CHOICE, listOf("Studying", "Left", "Completed"), default = { "Studying" }),
            Field("notes", "Notes", FType.MULTI)
        ),
        titleOf = { it["name"] },
        subOf = { listOf(it["cls"], if (it["roll"].isNotBlank()) "Roll " + it["roll"] else "", it["stay"].takeIf { s -> s != "Day student" } ?: "")
            .filter { s -> s.isNotBlank() }.joinToString(" · ") },
        trailOf = { if (it["status"] == "Studying" || it["status"].isBlank()) "" else it["status"] },
        sort = { l -> l.sortedWith(compareBy<Rec>({ Lists.classes.indexOf(it["cls"]).let { i -> if (i < 0) 99 else i } }, { it.int("roll").let { r -> if (r == 0) 9999 else r } }, { it["name"] })) },
        filterKey = "cls", photoKey = "photo",
        table = listOf("Roll" to { r -> r["roll"] }, "Name" to { r -> r["name"] }, "Class" to { r -> r["cls"] },
            "Father" to { r -> r["father"] }, "Phone" to { r -> r["phone"] }, "Stays" to { r -> r["stay"] }),
        actions = { Actions.student },
        emptyHint = "Add your students once. Attendance, fees, hifz, marksheets and ID cards all use this list."
    )

    val staff = ModuleDef(
        key = "staff", title = "Teachers & Staff", singular = "Staff member", col = "staff",
        fields = listOf(
            Field("photo", "Photo", FType.PHOTO),
            Field("name", "Name", required = true),
            Field("nameBn", "Name in Bangla"),
            Field("role", "Role", FType.CHOICE, Lists.roles, required = true),
            Field("section", "Works in", FType.CHOICE, listOf("Mosque", "Hifz khana", "Nurani", "Dakhil", "Boarding", "Whole complex")),
            Field("phone", "Phone", FType.PHONE),
            Field("salary", "Monthly salary (Tk)", FType.MONEY),
            Field("joined", "Joined", FType.DATE),
            Field("qualification", "Qualification"),
            Field("blood", "Blood group", FType.CHOICE, Lists.blood),
            Field("address", "Address", FType.MULTI),
            Field("status", "Status", FType.CHOICE, listOf("Working", "Left"), default = { "Working" }),
            Field("notes", "Notes", FType.MULTI)
        ),
        titleOf = { it["name"] },
        subOf = { listOf(it["role"], it["section"]).filter { s -> s.isNotBlank() }.joinToString(" · ") },
        trailOf = { if (it.num("salary") > 0) Fmt.tk(it.num("salary")) else "" },
        sort = { l -> l.sortedWith(compareBy<Rec>({ Lists.roles.indexOf(it["role"]) }, { it["name"] })) },
        filterKey = "role", photoKey = "photo",
        table = listOf("Name" to { r -> r["name"] }, "Role" to { r -> r["role"] }, "Works in" to { r -> r["section"] },
            "Phone" to { r -> r["phone"] }, "Salary" to { r -> if (r.num("salary") > 0) Fmt.num(r.num("salary")) else "" }),
        actions = { Actions.staff },
        emptyHint = "Add the hafez, imam, muazzin, cook and teachers. The salary sheet and ID cards use this list."
    )

    val events = ModuleDef(
        key = "events", title = "Event Planner", singular = "Event", col = "events",
        fields = listOf(
            Field("title", "Event name", required = true, hint = "e.g. Annual Waz Mahfil 2027"),
            Field("titleBn", "Name in Bangla", hint = "e.g. বার্ষিক ওয়াজ মাহফিল"),
            Field("kind", "Type", FType.CHOICE, listOf("Waz mahfil", "Jalsa", "Annual function", "Hifz graduation (dastarbandi)", "Prize giving", "Exam", "Meeting", "Other"), default = { "Waz mahfil" }),
            Field("date", "Date", FType.DATE, required = true),
            Field("endDate", "Last day (if more than one day)", FType.DATE),
            Field("start", "Starts at", FType.TIME),
            Field("end", "Ends at", FType.TIME),
            Field("venue", "Place", hint = "e.g. Madrasa field"),
            Field("president", "Presided by (sabhapati)"),
            Field("chief", "Chief guest"),
            Field("organizer", "Organised by"),
            Field("contact", "Contact phone", FType.PHONE),
            Field("budget", "Budget (Tk)", FType.MONEY),
            Field("about", "Notes", FType.MULTI)
        ),
        titleOf = { it["title"] },
        subOf = { listOf(Fmt.date(it["date"]), it["venue"]).filter { s -> s.isNotBlank() }.joinToString(" · ") },
        trailOf = { e -> val d = Fmt.daysUntil(e["date"]); when { d == Long.MIN_VALUE -> ""; d == 0L -> "Today"; d > 0 -> "In $d days"; else -> "Done" } },
        sort = { l -> l.sortedByDescending { it["date"] } },
        children = listOf(
            ChildDef("event_program", "event", "Program (schedule)", "Program item",
                listOf(Field("time", "Time", FType.TIME), Field("item", "What happens", required = true, hint = "e.g. Tilawat, Naat, Waz"),
                    Field("by", "By whom")),
                titleOf = { it["item"] }, subOf = { it["by"] }, trailOf = { Fmt.time(it["time"]) },
                sort = { l -> l.sortedBy { it["time"].ifBlank { "99" } } }),
            ChildDef("event_task", "event", "To-do list", "Task",
                listOf(Field("task", "Task", required = true, hint = "e.g. Book the sound system"), Field("who", "Who will do it"),
                    Field("due", "By", FType.DATE), Field("done", "Done", FType.BOOL)),
                titleOf = { (if (it.yes("done")) "✓ " else "") + it["task"] },
                subOf = { listOf(it["who"], if (it["due"].isNotBlank()) "By " + Fmt.date(it["due"]) else "").filter { s -> s.isNotBlank() }.joinToString(" · ") },
                sort = { l -> l.sortedWith(compareBy<Rec>({ it.yes("done") }, { it["due"].ifBlank { "9999" } })) }),
            ChildDef("event_cost", "event", "Money in and out", "Entry",
                listOf(Field("item", "Item", required = true, hint = "e.g. Stage, Sound, Food, Donation"),
                    Field("kind", "Type", FType.CHOICE, listOf("Expense", "Income"), default = { "Expense" }),
                    Field("amount", "Amount (Tk)", FType.MONEY, required = true), Field("date", "Date", FType.DATE, default = date)),
                titleOf = { it["item"] }, subOf = { it["kind"] },
                trailOf = { (if (it["kind"] == "Income") "+ " else "− ") + Fmt.tk(it.num("amount")) })
        ),
        table = listOf("Event" to { r -> r["title"] }, "Date" to { r -> Fmt.date(r["date"]) }, "Place" to { r -> r["venue"] }),
        actions = { Actions.event },
        emptyHint = "Plan the waz mahfil here: date, program, to-dos, money, then speakers, volunteers and a poster."
    )

    val speakers = ModuleDef(
        key = "speakers", title = "Speaker List", singular = "Speaker", col = "speakers",
        fields = listOf(
            Field("event", "Event", FType.REF, ref = "events"),
            Field("honor", "Title", FType.CHOICE, Lists.speakerTitles),
            Field("name", "Name", required = true),
            Field("nameBn", "Name in Bangla", hint = "For the poster"),
            Field("from", "From / position", hint = "e.g. Khatib, Baitul Mukarram"),
            Field("phone", "Phone", FType.PHONE),
            Field("role", "Role", FType.CHOICE, listOf("Main speaker", "Special speaker", "Speaker", "Sabhapati", "Chief guest", "Special guest", "Qari / Naat"), default = { "Speaker" }),
            Field("topic", "Topic"),
            Field("day", "Day", FType.DATE),
            Field("slot", "Speaking time", FType.TIME),
            Field("hadiya", "Hadiya (Tk)", FType.MONEY),
            Field("travel", "Travel / pick-up", hint = "e.g. Car from Saidpur airport"),
            Field("status", "Status", FType.CHOICE, listOf("Planned", "Invited", "Confirmed", "Declined"), default = { "Planned" }),
            Field("notes", "Notes", FType.MULTI)
        ),
        titleOf = { listOf(it["honor"], it["name"]).filter { s -> s.isNotBlank() }.joinToString(" ") },
        subOf = { listOf(it["role"], it["from"], if (it["slot"].isNotBlank()) Fmt.time(it["slot"]) else "").filter { s -> s.isNotBlank() }.joinToString(" · ") },
        trailOf = { it["status"] },
        sort = { l -> l.sortedWith(compareBy<Rec>({ it["day"].ifBlank { "9999" } }, { it["slot"].ifBlank { "99" } }, { it["name"] })) },
        filterKey = "status",
        table = listOf("Name" to { r -> listOf(r["honor"], r["name"]).filter { it.isNotBlank() }.joinToString(" ") },
            "From" to { r -> r["from"] }, "Role" to { r -> r["role"] }, "Time" to { r -> Fmt.time(r["slot"]) },
            "Phone" to { r -> r["phone"] }, "Status" to { r -> r["status"] }),
        actions = { Actions.person },
        emptyHint = "List the speakers for the mahfil. The poster can take their names from here."
    )

    val volunteers = ModuleDef(
        key = "volunteers", title = "Volunteers", singular = "Volunteer", col = "volunteers",
        fields = listOf(
            Field("event", "Event", FType.REF, ref = "events"),
            Field("name", "Name", required = true),
            Field("phone", "Phone", FType.PHONE),
            Field("team", "Duty", FType.CHOICE, Lists.teams, required = true),
            Field("leader", "Team leader", FType.BOOL),
            Field("shift", "Shift / time", hint = "e.g. Whole night"),
            Field("notes", "Notes", FType.MULTI)
        ),
        titleOf = { it["name"] + if (it.yes("leader")) " (leader)" else "" },
        subOf = { listOf(it["team"], it["shift"]).filter { s -> s.isNotBlank() }.joinToString(" · ") },
        trailOf = { it["phone"] },
        sort = { l -> l.sortedWith(compareBy<Rec>({ Lists.teams.indexOf(it["team"]) }, { !it.yes("leader") }, { it["name"] })) },
        filterKey = "team",
        table = listOf("Duty" to { r -> r["team"] }, "Name" to { r -> r["name"] + if (r.yes("leader")) " ★" else "" },
            "Phone" to { r -> r["phone"] }, "Shift" to { r -> r["shift"] }),
        actions = { Actions.person },
        emptyHint = "Give each volunteer a duty: stage, sound, food, parking and so on."
    )

    val receipts = ModuleDef(
        key = "receipts", title = "Donation Receipts", singular = "Receipt", col = "receipts",
        fields = listOf(
            Field("no", "Receipt no.", FType.NUMBER, default = { Db.nextNumber("receipts", "no").toString() }, required = true),
            Field("date", "Date", FType.DATE, default = date, required = true),
            Field("donor", "Donor name", required = true),
            Field("phone", "Phone", FType.PHONE),
            Field("address", "Address"),
            Field("fund", "Fund", FType.CHOICE, Lists.funds, required = true),
            Field("amount", "Amount (Tk)", FType.MONEY, required = true),
            Field("method", "Paid by", FType.CHOICE, Lists.payMethods, default = { "Cash" }),
            Field("txn", "Transaction ID", showIf = { it["method"] != "Cash" && !it["method"].isNullOrBlank() }),
            Field("event", "For event", FType.REF, ref = "events"),
            Field("by", "Received by"),
            Field("notes", "Notes", FType.MULTI)
        ),
        titleOf = { it["donor"] },
        subOf = { "No. " + it["no"] + " · " + it["fund"] + " · " + Fmt.date(it["date"]) },
        trailOf = { Fmt.tk(it.num("amount")) },
        sort = { l -> l.sortedWith(compareByDescending<Rec> { it["date"] }.thenByDescending { it.int("no") }) },
        filterKey = "fund",
        table = listOf("No." to { r -> r["no"] }, "Date" to { r -> Fmt.date(r["date"]) }, "Donor" to { r -> r["donor"] },
            "Fund" to { r -> r["fund"] }, "Paid by" to { r -> r["method"] }, "Amount" to { r -> Fmt.num(r.num("amount")) }),
        actions = { Actions.receipt },
        emptyHint = "Write each donation once. Tick the fund, print the receipt with an office copy."
    )

    val notices = ModuleDef(
        key = "notices", title = "Notices", singular = "Notice", col = "notices",
        fields = listOf(
            Field("no", "Notice no.", default = { Db.nextNumber("notices", "no").toString() }),
            Field("date", "Date", FType.DATE, default = date),
            Field("to", "For", FType.CHOICE, listOf("All", "Students", "Guardians", "Teachers & staff", "Public"), default = { "All" }),
            Field("title", "Subject", required = true, hint = "বিষয়"),
            Field("body", "Notice", FType.MULTI, required = true, hint = "Write in Bangla or English"),
            Field("signer", "Signed by", hint = "e.g. Principal")
        ),
        titleOf = { it["title"] }, subOf = { Fmt.date(it["date"]) + " · For " + it["to"] },
        sort = { l -> l.sortedByDescending { it["date"] + it["no"].padStart(5, '0') } },
        actions = { Actions.notice },
        emptyHint = "Write a notice, then print it on the madrasa's letterhead or share it."
    )

    val books = ModuleDef(
        key = "books", title = "Library", singular = "Book", col = "books",
        fields = listOf(
            Field("title", "Book name", required = true),
            Field("author", "Writer"),
            Field("category", "Subject", FType.CHOICE, listOf("Quran & Tafsir", "Hadith", "Fiqh", "Arabic", "Bangla", "English", "Math & Science", "History", "Other")),
            Field("copies", "Copies", FType.NUMBER, default = { "1" }),
            Field("shelf", "Shelf"),
            Field("notes", "Notes", FType.MULTI)
        ),
        titleOf = { it["title"] },
        subOf = { listOf(it["author"], it["category"]).filter { s -> s.isNotBlank() }.joinToString(" · ") },
        trailOf = { b -> val c = b.int("copies").coerceAtLeast(1); val o = bookOut(b); "${c - o} of $c in" },
        sort = { l -> l.sortedBy { it["title"].lowercase() } },
        filterKey = "category",
        children = listOf(ChildDef("book_issue", "book", "Given out", "Loan",
            listOf(Field("student", "Student", FType.REF, ref = "students"), Field("person", "Or other person"),
                Field("issued", "Given on", FType.DATE, default = date), Field("due", "Return by", FType.DATE, default = { Fmt.fromMillis(System.currentTimeMillis() + 14 * 86_400_000L) }),
                Field("returned", "Returned on", FType.DATE)),
            titleOf = { refName("students", it["student"]).ifBlank { it["person"] } },
            subOf = { "Given " + Fmt.date(it["issued"]) + if (it["returned"].isBlank()) " · Return by " + Fmt.date(it["due"]) else "" },
            trailOf = { if (it["returned"].isNotBlank()) "Returned" else if (Fmt.daysUntil(it["due"]).let { d -> d != Long.MIN_VALUE && d < 0 }) "Late" else "Out" },
            sort = { l -> l.sortedWith(compareBy<Rec>({ it["returned"].isNotBlank() }, { it["due"] })) })),
        table = listOf("Book" to { r -> r["title"] }, "Writer" to { r -> r["author"] }, "Subject" to { r -> r["category"] },
            "Copies" to { r -> r["copies"] }, "Shelf" to { r -> r["shelf"] }),
        emptyHint = "Add the books, then note who borrowed each one."
    )

    val meals = ModuleDef(
        key = "meals", title = "Boarding Meals", singular = "Day", col = "meals",
        fields = listOf(
            Field("date", "Date", FType.DATE, default = date, required = true),
            Field("b", "Breakfast (people)", FType.NUMBER),
            Field("l", "Lunch (people)", FType.NUMBER),
            Field("d", "Dinner (people)", FType.NUMBER),
            Field("items", "What was cooked", FType.MULTI, hint = "e.g. Rice, dal, fish"),
            Field("cost", "Bazaar cost (Tk)", FType.MONEY),
            Field("notes", "Notes", FType.MULTI)
        ),
        titleOf = { Fmt.date(it["date"]) + " · " + (Fmt.daysEn.getOrElse(Fmt.weekday(it["date"])) { "" }) },
        subOf = { "Breakfast ${it.int("b")} · Lunch ${it.int("l")} · Dinner ${it.int("d")}" },
        trailOf = { if (it.num("cost") > 0) Fmt.tk(it.num("cost")) else "" },
        sort = { l -> l.sortedByDescending { it["date"] } },
        table = listOf("Date" to { r -> Fmt.date(r["date"]) }, "Breakfast" to { r -> r["b"] }, "Lunch" to { r -> r["l"] },
            "Dinner" to { r -> r["d"] }, "Cooked" to { r -> r["items"] }, "Cost" to { r -> Fmt.num(r.num("cost")) }),
        listActions = { Actions.mealsMonth },
        emptyHint = "Write how many ate each meal and the bazaar cost. The month total is worked out for you."
    )

    val menu = ModuleDef(
        key = "menu", title = "Student Menu", singular = "Day's menu", col = "menu",
        fields = listOf(
            Field("day", "Day", FType.CHOICE, Lists.days, required = true),
            Field("b", "Breakfast"), Field("l", "Lunch"), Field("d", "Dinner"), Field("notes", "Notes")
        ),
        titleOf = { it["day"] },
        subOf = { listOf(it["b"], it["l"], it["d"]).filter { s -> s.isNotBlank() }.joinToString(" · ") },
        sort = { l -> l.sortedBy { Lists.days.indexOf(it["day"]) } },
        table = listOf("Day" to { r -> r["day"] }, "Breakfast" to { r -> r["b"] }, "Lunch" to { r -> r["l"] }, "Dinner" to { r -> r["d"] }),
        emptyHint = "Set the weekly menu once (Saturday to Friday) and print it for the kitchen."
    )

    val stock = ModuleDef(
        key = "stock", title = "Kitchen Stock", singular = "Item", col = "stock",
        fields = listOf(
            Field("name", "Item", required = true, hint = "e.g. Rice"),
            Field("unit", "Unit", FType.CHOICE, listOf("kg", "litre", "pcs", "packet", "sack", "dozen"), default = { "kg" }),
            Field("min", "Warn me below", FType.NUMBER, hint = "e.g. 20"),
            Field("notes", "Notes")
        ),
        titleOf = { it["name"] },
        subOf = { s -> val q = stockQty(s); if (s.num("min") > 0 && q < s.num("min")) "Running low" else "In stock" },
        trailOf = { s -> Fmt.num(stockQty(s)) + " " + s["unit"] },
        sort = { l -> l.sortedBy { it["name"].lowercase() } },
        children = listOf(ChildDef("stock_move", "item", "Stock in and out", "Entry",
            listOf(Field("kind", "Type", FType.CHOICE, listOf("In", "Out"), default = { "In" }, required = true),
                Field("qty", "Quantity", FType.NUMBER, required = true), Field("date", "Date", FType.DATE, default = date),
                Field("cost", "Cost (Tk)", FType.MONEY, showIf = { it["kind"] != "Out" }), Field("note", "Note", hint = "e.g. Donated")),
            titleOf = { (if (it["kind"] == "Out") "Used " else "Added ") + Fmt.num(it.num("qty")) },
            subOf = { Fmt.date(it["date"]) + if (it["note"].isNotBlank()) " · " + it["note"] else "" },
            trailOf = { if (it.num("cost") > 0) Fmt.tk(it.num("cost")) else "" },
            sort = { l -> l.sortedByDescending { it["date"] + it.id } })),
        table = listOf("Item" to { r -> r["name"] }, "In stock" to { r -> Fmt.num(stockQty(r)) + " " + r["unit"] },
            "Warn below" to { r -> r["min"] }),
        emptyHint = "Add rice, dal, oil and so on. Note what comes in and what is used; low items show in red."
    )

    val exams = ModuleDef(
        key = "exams", title = "Exams & Marksheet", singular = "Exam", col = "exams",
        fields = listOf(
            Field("name", "Exam", required = true, hint = "e.g. Half-yearly exam 2027"),
            Field("cls", "Class", FType.CHOICE, Lists.classes, required = true),
            Field("year", "Year", FType.NUMBER, default = { Fmt.year().toString() }),
            Field("date", "Result date", FType.DATE)
        ),
        titleOf = { it["name"] }, subOf = { it["cls"] + " · " + it["year"] },
        sort = { l -> l.sortedByDescending { it.id } },
        filterKey = "cls",
        children = listOf(ChildDef("exam_subject", "exam", "Subjects", "Subject",
            listOf(Field("subject", "Subject", required = true, hint = "e.g. Quran Majid"), Field("full", "Full marks", FType.NUMBER, default = { "100" }),
                Field("pass", "Pass marks", FType.NUMBER, default = { "33" })),
            titleOf = { it["subject"] }, trailOf = { "Full " + it["full"] })),
        actions = { Actions.exam },
        emptyHint = "Make an exam, add its subjects, then enter marks. Grades, GPA and positions are worked out."
    )

    val qpapers = ModuleDef(
        key = "qpapers", title = "Question Paper", singular = "Question paper", col = "qpapers",
        fields = listOf(
            Field("exam", "Exam", required = true, hint = "e.g. Annual exam 2026"),
            Field("cls", "Class", FType.CHOICE, Lists.classes),
            Field("subject", "Subject", required = true),
            Field("full", "Full marks", FType.NUMBER, default = { "100" }),
            Field("time", "Time", hint = "e.g. 3 hours"),
            Field("note", "Instructions", FType.MULTI, hint = "e.g. Answer any five")
        ),
        titleOf = { it["subject"] + " · " + it["cls"] }, subOf = { it["exam"] },
        children = listOf(ChildDef("qp_item", "paper", "Questions", "Question",
            listOf(Field("section", "Section", hint = "e.g. Part A (optional)"), Field("q", "Question", FType.MULTI, required = true),
                Field("marks", "Marks", FType.NUMBER)),
            titleOf = { it["q"].lines().first().take(80) },
            subOf = { it["section"] }, trailOf = { if (it["marks"].isNotBlank()) it["marks"] + " marks" else "" })),
        actions = { Actions.qpaper },
        emptyHint = "Type the questions once; the paper prints neatly with the madrasa's name, class and marks."
    )

    val alumni = ModuleDef(
        key = "alumni", title = "Alumni", singular = "Former student", col = "alumni",
        fields = listOf(
            Field("name", "Name", required = true), Field("batch", "Passed / left in (year)", FType.NUMBER),
            Field("finished", "Finished", FType.CHOICE, listOf("Hifz", "Nurani", "Dakhil", "Left early")),
            Field("now", "Now doing", hint = "e.g. Imam, Dhaka"), Field("phone", "Phone", FType.PHONE),
            Field("address", "Address"), Field("notes", "Notes", FType.MULTI)
        ),
        titleOf = { it["name"] }, subOf = { listOf(it["finished"], it["batch"], it["now"]).filter { s -> s.isNotBlank() }.joinToString(" · ") },
        sort = { l -> l.sortedWith(compareByDescending<Rec> { it.int("batch") }.thenBy { it["name"] }) },
        filterKey = "finished",
        table = listOf("Name" to { r -> r["name"] }, "Year" to { r -> r["batch"] }, "Finished" to { r -> r["finished"] },
            "Now" to { r -> r["now"] }, "Phone" to { r -> r["phone"] }),
        actions = { Actions.person },
        emptyHint = "Keep in touch with former students: who they are and what they do now."
    )

    val buildExp = ModuleDef(
        key = "bf_exp", title = "Building Fund Spending", singular = "Expense", col = "bf_exp",
        fields = listOf(
            Field("item", "What was bought or paid", required = true, hint = "e.g. 500 bricks"),
            Field("amount", "Amount (Tk)", FType.MONEY, required = true),
            Field("date", "Date", FType.DATE, default = date),
            Field("vendor", "Paid to"), Field("notes", "Notes", FType.MULTI)
        ),
        titleOf = { it["item"] }, subOf = { Fmt.date(it["date"]) + if (it["vendor"].isNotBlank()) " · " + it["vendor"] else "" },
        trailOf = { Fmt.tk(it.num("amount")) },
        sort = { l -> l.sortedByDescending { it["date"] } },
        table = listOf("Date" to { r -> Fmt.date(r["date"]) }, "Item" to { r -> r["item"] }, "Paid to" to { r -> r["vendor"] },
            "Amount" to { r -> Fmt.num(r.num("amount")) })
    )

    val certificates = ModuleDef(
        key = "certificates", title = "Certificates given", singular = "Certificate", col = "certificates",
        fields = listOf(
            Field("no", "Serial no.", FType.NUMBER, default = { Db.nextNumber("certificates", "no").toString() }),
            Field("kind", "Type", FType.CHOICE, Certs.kinds, required = true),
            Field("student", "Student", FType.REF, ref = "students"),
            Field("person", "Or name (not a student)"),
            Field("extra", "Exam / result / reason", hint = "e.g. Dakhil 2026, GPA 5.00"),
            Field("date", "Date", FType.DATE, default = date)
        ),
        titleOf = { refName("students", it["student"]).ifBlank { it["person"] } },
        subOf = { it["kind"] + " · No. " + it["no"] + " · " + Fmt.date(it["date"]) },
        actions = { Actions.certificate }
    )

    val all = listOf(students, staff, events, speakers, volunteers, receipts, notices, books, meals, menu, stock, exams,
        qpapers, alumni, buildExp, certificates)
    fun byKey(k: String) = all.first { it.key == k }
    fun childByCol(c: String): ChildDef? = all.flatMap { it.children }.firstOrNull { it.col == c }
}

/** Every tool on the home screen. */
data class Tool(val key: String, val title: String, val icon: ImageVector, val group: String, val blurb: String, val open: () -> Screen)

object Tools {
    val list = listOf(
        Tool("events", "Event Planner", Icons.Filled.Event, "Mahfil", "Date, program, to-dos, money") { Screen.List("events") },
        Tool("poster", "Poster Maker", Icons.Filled.Palette, "Mahfil", "Bangla & English posters") { Screen.Posters },
        Tool("speakers", "Speaker List", Icons.Filled.RecordVoiceOver, "Mahfil", "Who speaks and when") { Screen.List("speakers") },
        Tool("volunteers", "Volunteers", Icons.Filled.Groups, "Mahfil", "Duties and teams") { Screen.List("volunteers") },

        Tool("students", "Students", Icons.Filled.School, "Students", "Every student, by class") { Screen.List("students") },
        Tool("attendance", "Attendance", Icons.Filled.FactCheck, "Students", "Daily, by class") { Screen.Attendance },
        Tool("hifz", "Hifz Tracker", Icons.Filled.AutoStories, "Students", "Para, page, sabaq") { Screen.Hifz },
        Tool("guardians", "Guardians", Icons.Filled.ContactPhone, "Students", "Call or message parents") { Screen.Guardians },
        Tool("exams", "Marksheet", Icons.Filled.Grading, "Students", "Marks, GPA, position") { Screen.List("exams") },
        Tool("qpapers", "Question Paper", Icons.Filled.Quiz, "Students", "Type and print papers") { Screen.List("qpapers") },
        Tool("certificate", "Certificate", Icons.Filled.WorkspacePremium, "Students", "Testimonial, hifz, character") { Screen.Certificate() },
        Tool("idcard", "ID Card", Icons.Filled.Badge, "Students", "Student and staff cards") { Screen.IdCards },
        Tool("alumni", "Alumni", Icons.Filled.HistoryEdu, "Students", "Former students") { Screen.List("alumni") },

        Tool("receipts", "Receipts", Icons.Filled.Receipt, "Money", "Donations by fund") { Screen.List("receipts") },
        Tool("fees", "Fees", Icons.Filled.Payments, "Money", "Monthly fees and dues") { Screen.Fees },
        Tool("salary", "Salary Sheet", Icons.Filled.AccountBalanceWallet, "Money", "Monthly pay for staff") { Screen.Salary },
        Tool("building", "Building Fund", Icons.Filled.Apartment, "Money", "Target, collected, spent") { Screen.Building },

        Tool("staff", "Teachers & Staff", Icons.Filled.People, "Campus", "Hafez, imam, cook...") { Screen.List("staff") },
        Tool("notices", "Notice", Icons.Filled.Campaign, "Campus", "Print on letterhead") { Screen.List("notices") },
        Tool("library", "Library", Icons.Filled.LocalLibrary, "Campus", "Books and loans") { Screen.List("books") },
        Tool("meals", "Boarding Meal", Icons.Filled.Restaurant, "Campus", "Daily meals and cost") { Screen.List("meals") },
        Tool("menu", "Student Menu", Icons.Filled.RestaurantMenu, "Campus", "Weekly menu") { Screen.List("menu") },
        Tool("stock", "Kitchen Stock", Icons.Filled.Inventory, "Campus", "Rice, dal, oil...") { Screen.List("stock") },
        Tool("seal", "Seal Maker", Icons.Filled.Verified, "Campus", "Round and box seals") { Screen.Seal }
    )
    val groups = listOf("Mahfil", "Students", "Money", "Campus")
}
