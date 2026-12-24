import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Density
import bd.shad.madrasa.data.*
import bd.shad.madrasa.paper.Desk
import bd.shad.madrasa.paper.Paper
import bd.shad.madrasa.ui.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.jetbrains.skia.EncodedImageFormat
import java.awt.image.BufferedImage
import java.io.File
import java.time.LocalDate
import javax.imageio.ImageIO

/** The phone, for pictures on the test bench: remembers what it was asked to do. */
class DeskPhone : Platform {
    val said = ArrayList<String>(); val papers = ArrayList<Paper>()
    private val f = File("../core/assets/fonts")
    override val versionName = "2.0.5"
    override val sans = FontFamily(Font(File(f, "figtree-400.ttf"), FontWeight.Normal), Font(File(f, "figtree-500.ttf"), FontWeight.Medium), Font(File(f, "figtree-600.ttf"), FontWeight.SemiBold), Font(File(f, "figtree-700.ttf"), FontWeight.Bold))
    override val serif = FontFamily(Font(File(f, "fraunces-600.ttf"), FontWeight.SemiBold))
    override fun toast(msg: String) { said.add(msg); println("toast: $msg") }
    override fun call(phone: String) { said.add("call $phone") }
    override fun sms(phones: List<String>, text: String) { said.add("sms ${phones.size}: $text") }
    override fun share(text: String) { said.add("share $text") }
    override fun print(name: String, html: String, landscape: Boolean) { papers.add(Paper(name, html, landscape)) }
    override fun pickPhoto(key: String) { said.add("photo $key") }
    override fun photo(name: String, px: Int): ImageBitmap? = File(Data.photos, name).takeIf { it.exists() }?.let { org.jetbrains.skia.Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap() }
    override fun poster(f: Map<String, String>, width: Int): ImageBitmap? = null
    override fun seal(f: Map<String, String>, width: Int): ImageBitmap? = null
    override fun picture(kind: String, f: Map<String, String>, what: String) { said.add("$kind $what") }
    override fun saveBackup() { said.add("backup") }
    override fun openBackup() { said.add("open backup") }
    override fun chooseFolder() { said.add("folder") }
    override val folderName = ""
    override var update = UpdateInfo()
    override fun checkUpdate(byHand: Boolean) {}
    override fun installUpdate() {}
    override fun open(url: String) { said.add("open $url") }
}

/** The whole app on a screen in memory, that can be looked at and tapped. */
class Phone(val w: Int = 412, val h: Int = 892, val d: Float = 1.5f, val dark: Boolean = false, val font: Float = 1f) {
    var t = 0L
    val scene = ImageComposeScene((w * d).toInt(), (h * d).toInt(), Density(d, font)) { MadrasaTheme(dark) { Root() } }
    fun run(frames: Int = 40) { repeat(frames) { t += 32_000_000; scene.render(t).close() } }
    fun shot(f: File) { run(); val i = scene.render(t); f.parentFile.mkdirs(); f.writeBytes(i.encodeToData(EncodedImageFormat.PNG)!!.bytes); i.close() }
    fun tap(x: Float, y: Float) { val o = Offset(x * d, y * d); scene.sendPointerEvent(PointerEventType.Press, o); run(2); scene.sendPointerEvent(PointerEventType.Release, o); run(20) }
    fun close() = scene.close()
}

fun bench(dir: File, old: Boolean, today: String = "2026-12-24", students: Int = 45): DeskPhone {
    val ph = DeskPhone(); P = ph; io = Dispatchers.Unconfined; scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined); Fmt.fixedToday = LocalDate.parse(today)
    Data.stop(); dir.deleteRecursively(); dir.mkdirs(); if (old) OldData.write(File(dir, "data"), students); Data.start(dir) { JdbcSql(it) }; Nav.reset(); return ph
}

fun sheet(files: List<File>, out: File, across: Int = 4) {
    val im = files.map { ImageIO.read(it) }; val gap = 14; val rows = im.chunked(across); val b = BufferedImage(rows.maxOf { r -> r.sumOf { it.width + gap } } + gap, rows.sumOf { r -> r.maxOf { it.height } + gap } + gap, BufferedImage.TYPE_INT_RGB)
    val g = b.createGraphics(); g.color = java.awt.Color(0x77, 0x77, 0x77); g.fillRect(0, 0, b.width, b.height); var y = gap
    rows.forEach { r -> var x = gap; r.forEach { g.drawImage(it, x, y, null); x += it.width + gap }; y += r.maxOf { it.height } + gap }; g.dispose(); ImageIO.write(b, "png", out)
}

/** Compose for the desktop paints from the window thread, so everything runs there. */
fun main(a: Array<String>) { javax.swing.SwingUtilities.invokeAndWait { shots(a) }; kotlin.system.exitProcess(0) }
fun shots(a: Array<String>) {
    val out = File("/tmp/shots").apply { mkdirs() }; val only = a.toList()
    val mode = only.firstOrNull() ?: "light"; val names = only.drop(1).filter { !it.contains("=") }; val part = only.firstOrNull { it.startsWith("part=") }?.drop(5)?.split("/")?.map { it.toInt() }; val hh = only.firstOrNull { it.startsWith("h=") }?.drop(2)?.toInt() ?: 892
    bench(File("/tmp/bench-$mode-${ProcessHandle.current().pid()}"), mode != "empty", students = if (mode == "many") 1500 else 45)
    val db = Data.db; fun id(q: String) = db.long(q)
    val st = id("SELECT id FROM student WHERE name='Tanvir Hasan'"); val hz = id("SELECT id FROM student WHERE name='Abdur Rahim'"); val ev = id("SELECT id FROM event"); val sf = id("SELECT id FROM staff"); val fd = id("SELECT id FROM fund WHERE name='Building fund'"); val ex = id("SELECT exam_id FROM exam_class ec JOIN class c ON c.id=ec.class_id WHERE c.name='Class 6'"); val c6 = id("SELECT id FROM class WHERE name='Class 6'")
    fun p(n: String, vararg x: Pair<String, Any>) = { Nav.go(n, *x) }
    val pages = linkedMapOf<String, () -> Unit>("home" to { }, "students" to { Nav.pick(Tab.STUDENTS) }, "money" to { Nav.pick(Tab.MONEY) }, "tools" to { Nav.pick(Tab.TOOLS) }, "settings" to { Nav.pick(Tab.SETTINGS) },
        "student" to p("student", "id" to st), "student-form" to p("student-form", "id" to st), "student-new" to p("student-form"), "attendance" to p("attendance"), "att-student" to p("attendance-student", "id" to st), "guardians" to p("guardians"), "idcards" to p("idcards"),
        "hifz" to p("hifz"), "hifz-student" to p("hifz-student", "id" to hz), "exams" to p("exams"), "exam" to p("exam", "id" to ex), "subjects" to p("subjects", "id" to ex, "class" to c6), "marks" to p("marks", "id" to ex, "class" to c6), "results" to p("results", "id" to ex, "class" to c6),
        "fees" to p("fees"), "fee-student" to p("fee-student", "id" to st), "salary" to p("salary"), "salary-staff" to p("salary-staff", "id" to sf), "funds" to p("funds"), "fund" to p("fund", "id" to fd), "book" to p("book", "from" to "2026-12-01", "to" to "2026-12-31", "label" to "December 2026"), "menu" to p("menu"),
        "receipts" to p("list", "kind" to "receipt"), "receipt" to p("record", "kind" to "receipt", "id" to id("SELECT id FROM receipt WHERE no=5")), "receipt-form" to p("form", "kind" to "receipt"), "moneylist" to p("list", "kind" to "money"), "money-form" to p("form", "kind" to "money"),
        "staff" to p("list", "kind" to "staff"), "staff1" to p("record", "kind" to "staff", "id" to sf), "staff-form" to p("form", "kind" to "staff", "id" to sf), "events" to p("list", "kind" to "event"), "event" to p("record", "kind" to "event", "id" to ev), "event-form" to p("form", "kind" to "event", "id" to ev), "speakers" to p("list", "kind" to "speaker"), "volunteers" to p("list", "kind" to "volunteer"),
        "notices" to p("list", "kind" to "notice"), "notice" to p("record", "kind" to "notice", "id" to id("SELECT id FROM notice")), "certificates" to p("list", "kind" to "certificate"), "cert-form" to p("form", "kind" to "certificate", "student_id" to st), "qpapers" to p("list", "kind" to "qpaper"), "qpaper" to p("record", "kind" to "qpaper", "id" to id("SELECT id FROM qpaper")),
        "books" to p("list", "kind" to "book"), "book1" to p("record", "kind" to "book", "id" to id("SELECT id FROM book")), "loans" to p("list", "kind" to "loan"), "meals" to p("list", "kind" to "meal"), "meal-form" to p("form", "kind" to "meal"), "stock" to p("list", "kind" to "stock"), "stock1" to p("record", "kind" to "stock", "id" to id("SELECT id FROM stock")), "alumni" to p("list", "kind" to "alumni"),
        "posters" to p("posters"), "poster" to p("poster", "id" to id("SELECT id FROM poster")), "seal" to p("seal"), "search" to p("search"), "details" to p("details"), "edit-classes" to p("edit-classes"), "edit-funds" to p("edit-funds"), "grades" to p("grades"), "years" to p("years"), "new-year" to p("new-year"), "backup" to p("backup"), "trash" to p("trash"), "moved" to p("moved"), "update" to p("update"),
        "o-fee" to { Nav.go("fee-student", "id" to st); payFee(st) }, "o-pay" to { Nav.go("fee-student", "id" to st); showPayment(id("SELECT MIN(id) FROM pay WHERE student_id=$st")) }, "o-lesson" to { Nav.go("hifz-student", "id" to hz); writeLesson(School.student(db, hz)!!, null) }, "o-date" to { Nav.go("attendance"); pickDate("2026-12-24") { } }, "o-time" to { Nav.go("form", "kind" to "event", "id" to ev); pickTime("15:00") { } },
        "o-pick" to { Nav.go("student-form"); pickFrom("Class", School.classes(db).map { it["id"] to it["name"] }, "2", "None") { } }, "o-delete" to { Nav.go("student", "id" to st); askDelete(Kinds["event"], db.byId("event", ev)!!) { } }, "o-fund" to { Nav.go("fund", "id" to fd); editFund(db.byId("fund", fd)) }, "o-cancel" to { Nav.go("receipts"); cancelReceipt("receipt", db.rec("SELECT * FROM receipt WHERE no=5")!!) }, "o-text" to { Nav.go("guardians"); textMany(listOf("1", "2")) },
        "o-restore" to { Nav.go("backup"); restoreFrom { "x".byteInputStream() } }, "o-leave" to { Nav.go("student-form"); Over.leave { } })
    val dark = mode == "dark"; val font = if (mode == "big") 1.5f else 1f
    val made = pages.filter { names.isEmpty() || it.key in names }.toList().let { l -> if (part == null) l else l.chunked((l.size + part[1] - 1) / part[1])[part[0]] }.map { (n, open) -> Nav.reset(); val f = File(out, "$mode/$n.png"); val t0 = System.currentTimeMillis(); try { val ph = Phone(h = hh, dark = dark, font = font); ph.run(4); open(); ph.shot(f); ph.close(); println("$n ${System.currentTimeMillis() - t0}") } catch (e: Throwable) { println("FAILED $n: $e"); e.printStackTrace() }; f }.filter { it.exists() }
    made.chunked(if (hh > 1000) 4 else 4).forEachIndexed { i, l -> sheet(l, File(out, "$mode-${if (names.isEmpty()) "" else "x"}${if (part != null) "p${part[0]}-" else ""}$i.png")) }
    println("made ${made.size}")
}
