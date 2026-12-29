package com.shad.photosearch

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File

/** The app: three pages behind one floating bar, and everything else opens over them. */
open class MainActivity : Host() {
    /** the camera button beside the bar */
    private var shot: View? = null
    private lateinit var tabs: List<Screen>; private var bar: FloatBar? = null; private var look = ""; private var now = 0
    override fun home(): Screen { tabs = listOf(PhotosTab(this), AlbumsTab(this), ToolsTab(this)); return Tabs() }
    /** the first page of the stack: shows one of the three */
    private inner class Tabs : Screen {
        val box = FrameLayout(this@MainActivity); override val view: View = box; val cur get() = tabs[now]; override val title get() = cur.title; override val bigHead get() = cur.bigHead; override val headPaint get() = cur.headPaint
        override fun start() { if (cur.view.parent !== box) { box.removeAllViews(); (cur.view.parent as? ViewGroup)?.removeView(cur.view); box.addView(cur.view, FrameLayout.LayoutParams(-1, -1)) }; cur.start() }
        override fun stop() = cur.stop(); override fun onBack() = cur.onBack(); override fun head(box: LinearLayout) = cur.head(box) }
    private fun tab(i: Int) { val t = stack[0].second as Tabs; if (i == now) { (t.cur as? PhotosTab)?.grid?.top(); return }; t.stop(); now = i; t.start(); headline(); t.cur.view.apply { alpha = 0f; animate().alpha(1f).setDuration(160).start() }; changed() }
    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); look = AppTheme.look?.key ?: ""; keep = stays(b); now = (if (!keep) 0 else b?.getInt("tab") ?: Api.sp.getInt("was_tab", 0)).coerceIn(0, 2); super.onCreate(b); if (b == null) bd.shad.movein.MoveIn.atStart(this); Lib.watch(this)
        val labels = listOf("image" to "Photos", "folder" to "Albums", "wand" to "Tools"); val f = FloatBar(this, labels, now, frame) { tab(it) }; bar = f
        root.addView(f, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)); shot = FrameLayout(this).apply { background = Ui.fillBg(context, 99); elevation = Ui.dp(context, 10).toFloat(); contentDescription = "Camera"; isFocusable = true; Ui.pressable(this); addView(IconView(context, "camera", Ui.onFill, 27), FrameLayout.LayoutParams(Ui.dp(context, 27), Ui.dp(context, 27), Gravity.CENTER)); setOnClickListener { startActivity(Intent(context, CameraActivity::class.java)) } }; root.addView(shot, FrameLayout.LayoutParams(Ui.dp(this, 60), Ui.dp(this, 60), Gravity.BOTTOM or Gravity.END)); insets(); changed()
        if (Opt.bool("go_look", false)) { Opt.set("go_look", false); open("Settings", SettingsPage(this)); open("Appearance", LookPage(this)) }
        else { val again = if (!keep) null else b?.getStringArrayList("pages") ?: ArrayList((Api.sp.getString("was_pages", "") ?: "").split("\n").filter { it.isNotEmpty() })
            again?.forEach { t -> again(t)?.let { if (it is AlbumPage && it.spot == Api.sp.getString("pg_key", "")) it.back = Api.sp.getLong("pg_id", 0) to Api.sp.getInt("pg_top", 0); open(it.title, it) } }
            // a picture was open when Android closed the app: the same one opens again
            if (b == null && keep && Viewing.kept() != null) startActivity(Intent(this, ViewerActivity::class.java).putExtra("again", true)) }
        if (!Lib.allowed(this)) askPictures(); if (b == null) from(intent) }
    /** a touch on one of the notifications leads to its page */
    private fun from(i: Intent?) { if (i == null) return; if (i.getBooleanExtra("near", false)) { i.removeExtra("near"); if (page?.tag != "near") open("Send and receive", SharePage(this)) } else if (i.getBooleanExtra("music", false)) { i.removeExtra("music"); if (page !is MusicPage) MusicPage.open(this); if (Safe.allowed()) SongActivity.open(this) } }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i); from(i) }
    /**
     * The app opens at the top of the Photos page. It opens where the owner was only when Android had closed it while they were for a short time
     * in another app, or after any closing if they turned that on in Settings; never the first time after an update.
     */
    private fun stays(b: Bundle?): Boolean { val sp = Api.sp; val away = System.currentTimeMillis() - sp.getLong("was_at", 0); if (away < 0 || sp.getLong("was_ver", 0) != packageManager.getPackageInfo(packageName, 0).longVersionCode) return false
        return if (b != null && away < SHORT) true else Opt.bool("stay_closed", false) && away < 12 * 3_600_000L && (b != null || intent?.action == Intent.ACTION_MAIN) }
    /** the page opens where the owner was */
    var keep = false; private set
    companion object { /** so long another app may be used before this one begins at the top again */ const val SHORT = 30 * 60_000L }
    override fun onStart() { super.onStart(); if (App.long) { App.long = false; if (depth == 1 && now == 0 && !choosing()) photos.grid.home() } }
    val photos get() = tabs[0] as PhotosTab
    override fun onPause() { super.onPause(); Api.sp.edit().putLong("was_at", System.currentTimeMillis()).putLong("was_ver", packageManager.getPackageInfo(packageName, 0).longVersionCode).putInt("was_tab", now).putString("was_pages", stack.drop(1).takeWhile { it.second.tag.startsWith("album:") && (it.second as? Hidden)?.secret != true }.joinToString("\n") { it.second.tag }).apply() }
    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); o.putInt("tab", now); o.putStringArrayList("pages", ArrayList(stack.drop(1).map { it.second.tag }.takeWhile { it.isNotEmpty() })) }
    /** Android builds the window again when the wallpaper or the language changes; the same pages open again */
    private fun again(t: String): Screen? = when { t == "settings" -> SettingsPage(this); t == "look" -> LookPage(this); t == "face" -> FacePage(this); t == "wall" -> WallPage(this); t == "bin" -> BinPage(this); t == "recent" -> RecentPage(this); t == "clean" -> CleanPage(this); t == "home" -> HomePage(this); t == "notes" -> NotesPage(this); t == "files" -> FilesPage(this); t == "people" -> PeoplePage(this); t == "search" -> SearchPage(this); t == "near" -> SharePage(this); t == "power" -> PowerPage(this); t == "capture" -> CapturePage(this); t == "spot" -> SpotPage(this); t == "player" -> OnlinePage(this); t == "drive" -> DrivePage(this); t == "day" -> DayPage(this); t == "space" -> SpacePage(this); t == "usb" -> if (Safe.allowed()) UsbPage(this) else null; t == "hush" -> HushPage(this); t == "music" -> if (Safe.allowed()) MusicPage(this) else null; t == "paper" -> PaperPage(this); t.startsWith("album:") -> t.substring(6).let { r -> val i = r.indexOf(':', if (r.startsWith("g:") || r.startsWith("p:")) 2 else 0); if (r.startsWith("p:") && !People.loaded) People.show(this); if (i < 0) null else AlbumPage(this, r.substring(0, i), r.substring(i + 1)) }; else -> null }
    override fun insets() { val f = bar ?: return; (f.layoutParams as? FrameLayout.LayoutParams)?.let { val m = Ui.dp(this, 22); it.setMargins(m, 0, m + Ui.dp(this, 74), bottomInset + Ui.dp(this, 12)); f.layoutParams = it }; (shot?.layoutParams as? FrameLayout.LayoutParams)?.let { it.setMargins(0, 0, Ui.dp(this, 20), bottomInset + Ui.dp(this, 12)); shot!!.layoutParams = it } }
    /** the bar shows only on the three pages, and not while pictures are being chosen */
    override fun changed() { val f = bar ?: return; val show = depth == 1 && !choosing(); f.visibility = if (show) View.VISIBLE else View.GONE; shot?.visibility = f.visibility
        // private pages stay out of the list of recent apps and out of screenshots
        val hide = Lock.app || stack.any { it.second is Hidden && (it.second as Hidden).secret }; if (hide) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    private fun choosing() = ((stack[0].second as Tabs).cur as? Chooser)?.choosing == true
    fun askPictures() = askPerms(android.Manifest.permission.READ_MEDIA_IMAGES, android.Manifest.permission.READ_MEDIA_VIDEO, android.Manifest.permission.READ_EXTERNAL_STORAGE) { Lib.load(this, true); read(); if (!Safe.allowed()) Act.ready(this) {} }
    /** new pictures only, while the app is open; the slow part waits for the charger */
    private fun read() { val app = applicationContext; Indexer.stoppedByUser = false; Indexer.start(this, Indexer.OPEN) { ScanJob.plan(app) } }
    override fun onResume() { super.onResume(); Fresh.back(this); Fresh.quietly(this); Lib.load(this); if (Lib.allowed(this)) read(); if ((AppTheme.look?.key ?: "") != look) recreate() }
    override fun onStop() { super.onStop(); Indexer.stop(Indexer.OPEN) }
    override fun leave() { if (now != 0) { bar?.select(0); tab(0) } else { moveTaskToBack(true); photos.grid.home() } }
    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); restyle(this); if ((AppTheme.look?.key ?: "") != look) recreate() }
    fun view(l: List<Media>, i: Int, kind: Int = Viewing.NORMAL, from: View? = null, spot: String? = null) { Viewing.spot = if (Viewing.show) null else spot; Viewing.big = (page as? Tabs)?.let { (it.cur as? GridPage)?.bySize } ?: (page as? GridPage)?.bySize ?: false; Viewing.list = l; Viewing.kind = kind; Viewing.last = null; Viewing.secret = (page as? Hidden)?.secret == true; startActivity(Intent(this, ViewerActivity::class.java).putExtra("index", i), from?.let { android.app.ActivityOptions.makeScaleUpAnimation(it, 0, 0, it.width, it.height).toBundle() }) }
}

/** the real window; .MainActivity in the manifest is only its name for the home screen */
class HomeActivity : MainActivity()

interface Chooser { val choosing: Boolean }
/** a page with something behind the lock on it */
interface Hidden { val secret: Boolean get() = true }
class Todo(val icon: String, val name: String, val act: (List<Media>) -> Unit)

/** A page of pictures with a bar of things to do for the chosen ones. */
abstract class GridPage(protected val a: MainActivity, override val title: String, heads: Boolean, top: View? = null, private val kind: Int = Viewing.NORMAL, fixed: View? = null, low: View? = null) : Screen, Chooser {
    private val box = FrameLayout(a); override val view: View = if (fixed == null) box else vbox(a).apply { addView(fixed); addView(box, LinearLayout.LayoutParams(-1, 0, 1f)) }
    val grid: Grid = Grid(a, heads, top, low) { l, i, v -> opened(); a.view(l, i, kind, v, spot) }
    /** the name under which this list can be found again after Android closed the app; null = not */
    open val spot: String? get() = null
    private val days = heads
    /** the biggest files first, with the size on each */
    var bySize = false; set(v) { if (field == v) return; field = v; if (!on) return; draw(); grid.list.scrollToPosition(0); a.headline(); if (choosing) chosen() }
    open fun opened() {}
    private val bar = hbox(a).apply { val q = Ui.dp(a, 6); setPadding(q, q, q, q); background = if (Soft.on) Soft.raised(Ui.dp(a, 28).toFloat(), 6f) else Ui.roundBg(a, AppTheme.look?.let { Look.over(it.track, it.solid) } ?: Ui.bg1, 28); elevation = Ui.dp(a, 10).toFloat(); visibility = View.GONE; isClickable = true }
    override val choosing get() = grid.choosing
    private val ear: () -> Unit = { draw() }; protected var on = false; private var shown: List<Media>? = null; private var how = ""
    init { box.addView(grid, FrameLayout.LayoutParams(-1, -1)); box.addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)); grid.onChoose = { chosen() } }
    abstract fun list(): List<Media>
    open val nothing = "Nothing here yet"
    open fun sub(l: List<Media>): String { val v = l.count { it.video }; val p = l.size - v; return listOfNotNull(if (p > 0) n(p, "photo") else null, if (v > 0) n(v, "video") else null).joinToString(", ") }
    open fun todos(): List<Todo> = normal(a) { grid.choose(false) }
    open fun more(box: LinearLayout) {}
    open val ordered = true
    /** can be put in order by size */
    open val sizes = true
    private var words: ((Media) -> String)? = null; private var wordsKept = false
    private var titleNow = ""
    open fun name() = title
    fun draw() { if (!on) return; val l = list(); val h = "${Opt.newest}${Opt.group}${Opt.columns}${Lib.ready}$bySize"
        if (l !== shown || h != how) { val turned = how.isNotEmpty() && how.endsWith("true") != bySize; shown = l; how = h; grid.columnsNow(); if (!wordsKept) { wordsKept = true; words = grid.label }; grid.heads = days && !bySize; grid.label = if (bySize) { m -> Lib.size(listOf(m)) } else words
            grid.set(if (bySize) sized(l) else if (!ordered) l else if (!Opt.newest) l.reversed() else l, if (Lib.ready || kind != Viewing.NORMAL) nothing else if (Lib.allowed(a)) "Looking for your pictures…" else "", turned); placed() }; if (!choosing) a.headline(name(), sub(l)) }
    open fun placed() {}
    open fun sized(l: List<Media>) = l.sortedByDescending { it.size }
    private fun chosen() { val c = grid.chosen.size; if (choosing) a.headline(if (c == 0) "Choose" else "$c chosen", if (c == 0) "Touch, or pull a finger across" else Lib.size(grid.chosen.toList())) else a.headline(name(), sub(grid.media))
        if (choosing && bar.visibility != View.VISIBLE) { bar.removeAllViews(); for (t in todos()) bar.addView(vbox(a).apply { gravity = Gravity.CENTER; minimumHeight = Ui.dp(a, 54); isFocusable = true; Ui.pressable(this); addView(IconView(a, t.icon, if (t.icon == "trash") Ui.bad else Ui.text, 21)); addView(Ui.label(a, t.name, 11f, if (t.icon == "trash") Ui.bad else Ui.text).apply { gravity = Gravity.CENTER; maxLines = 1; setPadding(0, Ui.dp(a, 5), 0, 0) }); setOnClickListener { val l = grid.chosen.toList(); if (l.isEmpty()) a.toast("Choose pictures first") else t.act(l) } }, LinearLayout.LayoutParams(0, -2, 1f))
            (bar.layoutParams as FrameLayout.LayoutParams).apply { val m = Ui.dp(a, 14); setMargins(m, 0, m, a.bottomInset + Ui.dp(a, 12)) }; bar.visibility = View.VISIBLE; bar.translationY = Ui.dp(a, 90).toFloat(); bar.animate().translationY(0f).setDuration(200).start() }
        else if (!choosing) bar.visibility = View.GONE
        a.changed() }
    /** year, then month, then day; each step can already be the place to go to */
    protected fun dates() { val l = grid.media; if (l.isEmpty()) return; val s = Sheet(a, "Go to a date"); val years = flow(a); val months = flow(a); val days = flow(a); val go = vbox(a); val c = java.util.Calendar.getInstance()
        class At(val y: Int, val m: Int, val d: Int); val all = l.map { c.timeInMillis = it.taken; At(c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH)) }; var y = -1; var m = -1; val names = java.text.DateFormatSymbols(java.util.Locale.ENGLISH).months
        fun jump(yy: Int, mm: Int, dd: Int) { c.clear(); c.set(yy, maxOf(0, mm), maxOf(1, dd)); val from = c.timeInMillis; c.add(if (dd > 0) java.util.Calendar.DAY_OF_MONTH else if (mm >= 0) java.util.Calendar.MONTH else java.util.Calendar.YEAR, 1); val to = c.timeInMillis; s.close(); bySize = false; grid.jump(from, to) }
        fun head(t: String) = Ui.label(a, t, 13f, Ui.muted, true).apply { setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 4)) }
        fun draw() { years.removeAllViews(); months.removeAllViews(); days.removeAllViews(); go.removeAllViews()
            for ((k, v) in all.groupingBy { it.y }.eachCount().toSortedMap(reverseOrder())) years.addView(Ui.chip(a, "$k  ·  $v", k == y) { y = k; m = -1; draw() })
            if (y > 0) for ((k, v) in all.filter { it.y == y }.groupingBy { it.m }.eachCount().toSortedMap()) months.addView(Ui.chip(a, "${names[k].take(3)}  ·  $v", k == m) { m = k; draw() })
            if (y > 0 && m >= 0) for ((k, v) in all.filter { it.y == y && it.m == m }.groupingBy { it.d }.eachCount().toSortedMap()) days.addView(Ui.chip(a, "$k", false) { jump(y, m, k) }.apply { contentDescription = "$k ${names[m]}, $v" })
            if (y > 0) go.addView(Ui.button(a, "Go to " + (if (m >= 0) names[m] + " " else "") + y) { jump(y, m, 0) }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(a, 14) } }) }
        s.box.addView(head("Year")); s.box.addView(years); s.box.addView(months); s.box.addView(days); s.box.addView(go); draw(); s.show() }
    /** the colour of the title and of the buttons beside it */
    protected val headInk get() = if (headPaint != 0) Ui.onFill else Ui.text
    protected open fun orders() = orderSheet(a, this) { row("calendar", "Go to a date") { dates() } }
    override fun head(box: LinearLayout) { if (!choosing && !ordered && sizes && grid.media.size > 1) box.addView(NamedBtn(a, "sort", "Biggest", if (bySize && headPaint == 0) Ui.accent else headInk, "Biggest first") { bySize = !bySize }); if (choosing) { if (sizes) box.addView(NamedBtn(a, "sort", "Biggest", if (bySize && headPaint == 0) Ui.accent else headInk, "Biggest first") { bySize = !bySize }); box.addView(NamedBtn(a, "select", "All", headInk, about = "Choose all") { grid.chooseAll() }); box.addView(NamedBtn(a, "close", "Cancel", headInk) { grid.choose(false) }) } else more(box) }
    override fun onBack(): Boolean { if (choosing) { grid.choose(false); return true }; return false }
    private var watched = Watch.turn
    override fun start() { on = true; Lib.listen(ear); draw(); if (watched != Watch.turn) { watched = Watch.turn; grid.marks() }; Viewing.last?.let { grid.showItem(it); Viewing.last = null } }
    override fun stop() { on = false; Lib.unlisten(ear) }
    companion object {
        fun normal(a: MainActivity, key: String = "", end: () -> Unit) = listOf(Todo("send", "Share") { Act.share(a, it) }, Todo("heart", "Favorite") { l -> Act.favorite(a, l) { end() } }, Todo("folder", "Move") { l -> Act.put(a, l, true) { end() } }, Todo("trash", "Delete") { l -> Act.trash(a, l) { end() } },
            Todo("dots", "More") { l -> Sheet(a, n(l.size), Lib.size(l)).apply { row("clone", "Copy to an album") { Act.put(a, l, false) { end() } }; row("lock", "Hide") { Act.hide(a, l) { end() } }
                val g = Groups.of(key); if (g != null) row("close", "Take out of this group", "It stays where it is on the phone") { Groups.move(l, key, false); end() }
                if (key.startsWith("p:")) row("close", "Not this person", "The picture stays, the face goes to somebody else") { People.out(a, key.substring(2).toLong(), l); end() }
                row("apps", "Put in a group") { Sheet(a, "Put in").apply { for (x in Groups.ALL) if (x.key != key) row(x.icon, x.name) { Groups.move(l, x.key, true); if (g != null && g.words && x.words) Groups.move(l, key, false); a.toast("${n(l.size)} in ${x.name}"); end() } }.show() }
                row("people", "Who is this?", "Put them with a person by hand") { whoIs(a, l, end) }
                val p = l.filter { !it.video }; if (p.size in 2..9 && p.size == l.size) row("apps", "Make a collage") { CollageActivity.open(a, p.map { it.uri }); end() }
                if (l.all { it.video }) row("cut", "Edit as one video") { StudioActivity.open(a, l.map { it.uri }); end() }
                if (p.isNotEmpty() && p.size == l.size) row("print", "Make a PDF") { makePdf(a, p.map { it.uri }) { end() } }; row("cloud", "Send to Google Photos") { Act.toGoogle(a, l) }; row("upload", "Upload to Drive", "Into a folder you choose") { Drive.media(a, l) }; row("secure", "Send to ${SendOut.SECURE}", SendOut.SAMSUNG) { Act.secure(a, l) } }.show() })
    }
}

/** asks for what is still missing, at the top of the first page */
class NeedCard(private val a: MainActivity) : LinearLayout(a) {
    init { orientation = VERTICAL }
    fun draw() { removeAllViews(); val pics = Lib.allowed(a); if (pics && Safe.allowed()) return
        addView(Ui.card(a).apply { addView(Ui.title(a, if (pics) "Allow all files access" else "Let the app see your pictures")); addView(Ui.label(a, if (pics) "Needed to delete, move and hide right here." else "They stay on this phone.", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 12)) }); addView(Ui.button(a, "Allow") { if (pics) Act.ready(a) {} else if (a.shouldShowRequestPermissionRationale(android.Manifest.permission.READ_MEDIA_IMAGES) || !Opt.bool("asked", false)) { Opt.set("asked", true); a.askPictures() } else a.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.packageName))) }) }) }
}

class PhotosTab private constructor(a: MainActivity, private val need: NeedCard, private val hold: FrameLayout) : GridPage(a, "Photos", true, vbox(a).apply { tag = "wide"; clipChildren = false; addView(hold); addView(need) }) {
    constructor(a: MainActivity) : this(a, NeedCard(a).apply { val q = Ui.dp(a, 10); setPadding(q, 0, q, 0) }, FrameLayout(a).apply { clipChildren = false })
    private var key = Api.sp.getString("at_filter", "home").takeIf { k -> a.keep && k in listOf("home", "recent", "photos", "videos", "screenshots", "favorites") } ?: "home"
    /** where the owner was when the app was closed; used once, when the pictures are there */
    private var back = if (a.keep) Api.sp.getLong("at_id", 0) to Api.sp.getInt("at_top", 0) else 0L to 0
    override val spot get() = key
    init { bySize = a.keep && Opt.bool("at_size", false); byDay() }
    /** Recent goes by the day on which a picture came in, all others by the day on which it was taken */
    private fun byDay() { grid.stamp = if (key == "recent") { m -> val (t, k) = Recent.of(m); t to Recent.word(k) } else null }
    override fun list() = Lib.album(key)?.items ?: emptyList()
    override val nothing = "Nothing here"
    override fun sub(l: List<Media>) = if (l.isEmpty() || Tops.now == Tops.TILES && key == "home") "" else "%,d".format(java.util.Locale.ENGLISH, l.size)
    override val bigHead get() = !choosing
    override val headPaint get() = if (Tops.now == Tops.HEAD) Tops.FIRE else 0
    private var seen = ""; private var top = Tops.now
    /** what to see, in the design the owner picked (Tops.kt); it goes away with the pictures */
    private fun filters() { val k = "${Lib.version}|$bySize|$key|${Tops.now}"; if (k == seen && hold.childCount > 0) return; seen = k; if (top != Tops.now) { top = Tops.now; grid.home() }; val x = hold.findViewWithTag<View>("slide")?.scrollX ?: 0; hold.removeAllViews()
        hold.addView(Tops.block(a, Tops.now, Tops.Say({ Lib.album(it)?.items?.size ?: 0 }, { if (it == "biggest") bySize else it == key }, { see(it) }, { act(it) })), FrameLayout.LayoutParams(-1, -2)); if (x > 0) hold.findViewWithTag<View>("slide")?.let { v -> v.post { v.scrollTo(x, 0) } } }
    /** every box is a switch: the first touch shows only that, the second shows everything again; All turns off whatever is on */
    private fun see(k: String) { if (k == "biggest") { bySize = !bySize; filters(); return }; if (k == "home" && key == "home" && !bySize) { grid.top(); return }
        key = if (k == key) "home" else k; if (k == "home") bySize = false; byDay(); back = 0L to 0; draw(); filters(); grid.list.scrollToPosition(0) }
    private fun act(n: String) { when (n) { "Search" -> a.open("Search", SearchPage(a)); "Scan" -> a.open("Scan", ScanPage(a)); "Order" -> orders(); "Select" -> grid.choose(true); "Settings" -> a.open("Settings", SettingsPage(a))
        "More" -> Sheet(a, "Photos").apply { row("code", "Scan") { act("Scan") }; row("sort", "Order") { act("Order") }; row("gear", "Settings") { act("Settings") } }.show() } }
    override fun placed() { filters(); if (back.first != 0L && grid.media.isNotEmpty()) { val b = back; back = 0L to 0; if (!grid.goTo(b.first, b.second)) Api.sp.getLong("at_taken", 0).let { if (it > 0 && !bySize) grid.jump(it, it + 1) } } }
    override fun start() { need.draw(); super.start(); filters() }
    override fun stop() { if (on && grid.media.isNotEmpty()) { val (id, top) = grid.place(); Api.sp.edit().putString("at_filter", key).putLong("at_id", id).putInt("at_top", top).putBoolean("at_size", bySize).putLong("at_taken", grid.media.firstOrNull { it.id == id }?.taken ?: 0).apply() }; super.stop() }
    override fun orders() = orderSheet(a, this) { row("calendar", "Go to a date") { dates() }; row("folder", "Choose folders", "Turn any folder on or off here") { a.open("Photos page", HomePage(a)) } }
    override fun more(box: LinearLayout) = Tops.acts(a, box, Tops.now, headInk) { act(it) }
}

class AlbumPage private constructor(a: MainActivity, private val key: String, name: String, private val top: LinearLayout?) : GridPage(a, name, key != "favorites", top), Hidden {
    constructor(a: MainActivity, key: String, name: String) : this(a, key, name, if (key.startsWith("p:")) vbox(a) else null)
    /** a person: everything, only photos, only videos */
    private var only = 0; private var from: List<Media>? = null; private var part: List<Media> = emptyList(); private var said = ""
    override val secret get() = Lib.album(key)?.locked == true
    override val tag = "album:$key:$name"
    override fun list(): List<Media> { val l = Lib.album(key)?.items ?: emptyList(); if (only == 0) return l; if (from !== l) { from = l; part = l.filter { it.video == (only == 2) } }; return part }
    /** the face, how many photos and videos, and which of them to see */
    private fun person() { val t = top ?: return; val p = People.of(key.substring(2).toLongOrNull() ?: return) ?: return; val l = Lib.album(key)?.items ?: emptyList(); val v = l.count { it.video }; val now = "$only ${l.size} $v ${p.face.id}"; if (now == said) return; said = now; t.removeAllViews()
        t.addView(hbox(a).apply { val q = Ui.dp(a, 6); setPadding(q, q, q, Ui.dp(a, 12)); addView(People.round(a, p.face, 64)); addView(vbox(a).apply { setPadding(Ui.dp(a, 16), 0, 0, 0); addView(Ui.label(a, n(l.size - v, "photo"), 16f, Ui.text, true)); addView(Ui.label(a, n(v, "video"), 14f, Ui.muted).apply { setPadding(0, Ui.dp(a, 6), 0, 0) }) }) })
        t.addView(flow(a).apply { for ((i, s) in listOf("All", "Photos", "Videos").withIndex()) addView(Ui.chip(a, s, i == only) { if (i != only) { only = i; from = null; draw(); person(); grid.list.scrollToPosition(0) } }) })
        t.addView(Ui.label(a, "New videos are read only while charging", 12.5f, Ui.muted).apply { setPadding(Ui.dp(a, 4), Ui.dp(a, 6), 0, Ui.dp(a, 6)) }) }
    override fun start() { if (Lib.album(key)?.locked == true && !Lock.openPrivate) { mainHandler.post { if (a.page === this) a.pop() }; return }; super.start() }
    override val spot get() = key
    /** set when Android had closed the app: the picture to come back to */
    var back: Pair<Long, Int>? = null
    override fun placed() { person(); val b = back ?: return; if (grid.media.isEmpty()) return; back = null; grid.goTo(b.first, b.second) }
    override fun stop() { if (on && grid.media.isNotEmpty()) { val (id, t) = grid.place(); Api.sp.edit().putString("pg_key", key).putLong("pg_id", id).putInt("pg_top", t).apply() }; super.stop() }
    override fun more(box: LinearLayout) { box.addView(NamedBtn(a, "sort", "Order") { orders() }); box.addView(NamedBtn(a, "select", "Select") { grid.choose(true) }); if (Lib.album(key)?.dir != null) box.addView(NamedBtn(a, "dots", "More") { menu(a, Lib.album(key) ?: return@NamedBtn) }) else if (key.startsWith("g:")) { if (key == "g:nid") box.addView(NamedBtn(a, "idcard", "ID page", about = "Both sides on one page") { Pick.some(a, 2, album = key) { l -> PageActivity.open(a, "card", *l.map { it.uri }.toTypedArray()) } }); box.addView(NamedBtn(a, "dots", "More") { groupMenu(a, key) }) } else if (key.startsWith("p:")) { box.addView(NamedBtn(a, "plus", "Add", about = "Add pictures of this person") { addTo(a, key.substring(2).toLong()) }); box.addView(NamedBtn(a, "dots", "More") { personMenu(a, key.substring(2).toLong()) }) } }
    override fun todos() = normal(a, key) { grid.choose(false) }
    companion object {
        fun open(a: MainActivity, x: Album) { if (x.locked) Lock.guard(a, !Opt.byFinger(x.key)) { a.open(x.name, AlbumPage(a, x.key, x.name)) } else a.open(x.name, AlbumPage(a, x.key, x.name)) }
        fun menu(a: MainActivity, x: Album) = Sheet(a, x.name, "${n(x.items.size)}, ${Lib.size(x.items)}").apply {
            row("play", "Slideshow") { Viewing.show = true; a.view(x.items, 0) }
            if (x.locked) row("unlock", "Take the lock off") { Lock.guard(a, !Opt.byFinger(x.key)) { Opt.lockFlip(x.key); a.toast("${x.name} is open again") } } else row("lock", "Lock this album") { AlbumLock.ask(a, x) }
            row(if (Opt.quiet(x.key)) "check" else "moon", if (Opt.quiet(x.key)) "Show on the Photos page" else "Hide from the Photos page") { Opt.quietFlip(x.key) }
            row("wall", "Use for the wallpaper") { Walls.album(a, x.key, x.name); a.open("Wallpaper", WallPage(a)) }
            row("lock", "Hide this folder", "Its pictures, videos and other files go to Private") { Act.hideFolder(a, x) { if (a.depth > 1) a.pop() } }
            row("trash", "Delete the album", "To the bin", Ui.bad) { Act.trash(a, x.items) { if (a.depth > 1) a.pop() } } }.show()
    }
}

class BinPage(a: MainActivity) : GridPage(a, "Bin", false, null, Viewing.BIN) {
    override val tag = "bin"
    init { grid.label = { m -> val d = ((m.expires - System.currentTimeMillis() / 1000 + 86399) / 86400).toInt(); if (m.expires <= 0) "" else if (d <= 1) "Last day" else "$d days" } }
    override fun list() = Lib.bin
    override val nothing = "The bin is empty"
    override val ordered = false
    override fun sub(l: List<Media>) = if (l.isEmpty()) "" else "${n(l.size)}, ${Lib.size(l)}"
    override fun todos() = listOf(Todo("restore", "Bring back") { l -> Act.restore(a, l) { grid.choose(false) } }, Todo("trash", "Delete for good") { l -> Act.ready(a) { Act.erase(a, l, false) { grid.choose(false) } } })
    override fun more(box: LinearLayout) { if (Lib.bin.isNotEmpty()) { box.addView(NamedBtn(a, "select", "Select") { grid.choose(true) }); box.addView(NamedBtn(a, "trash", "Empty", Ui.bad) { Act.ready(a) { Act.erase(a, Lib.bin, false) {} } }) } }
}

// ───────────── Private ─────────────

class PrivatePage(private val a: MainActivity) : Screen, Hidden {
    private val box = vbox(a); override val view: View = scroll(a, box); override val title = "Private"
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "info", "About") { about(a) }); box.addView(NamedBtn(a, "gear", "Lock") { a.open("Settings", SettingsPage(a)) }); box.addView(NamedBtn(a, "plus", "New") { Act.askName(a, "New private folder", "", "Name", "Make") { t -> if (Safe.allowed() && Safe.newPrivateAlbum(t)) { draw(); null } else "This folder could not be made" } }) }
    private fun draw() { bg { val l = Safe.privateAlbums(); val b = Safe.privateBin(); val d = Safe.privateDocs(); val db = Safe.privateDocsBin(); val notes = if (Safe.allowed()) Notes.secret.live.size else 0; ui { box.removeAllViews()
        if (!Safe.allowed()) { box.addView(Ui.card(a).apply { addView(Ui.label(a, "All files access is off, so the private files cannot be shown. They are safe.", 14f, Ui.text).apply { setPadding(0, 0, 0, Ui.dp(a, 12)) }); addView(Ui.button(a, "Allow") { Act.ready(a) { } }) }); return@ui }
        val shown = l.filter { it.key.isNotEmpty() || it.value.isNotEmpty() }; if (l.values.all { it.isEmpty() } && d.isEmpty() && notes == 0) box.addView(Ui.card(a).apply { addView(Ui.title(a, "Nothing is hidden yet")); addView(Ui.label(a, "Select pictures, then More, then Hide. A whole folder: hold it in Albums. PDFs and texts: in Files and PDF.", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f) }) })
        var row: LinearLayout? = null; val g = Ui.dp(a, 5); shown.entries.forEachIndexed { i, (k, v) -> if (i % 3 == 0) { row = LinearLayout(a); box.addView(row, LinearLayout.LayoutParams(-1, -2)) }; row!!.addView(folder(k, v), LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(g, g, g, g) }) }
        row?.let { while (it.childCount < 3) it.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f).apply { setMargins(g, g, g, g) }) }
        fun door(icon: String, name: String, sub: String, act: () -> Unit) = Boxy.into(box, Boxy.box(a, icon, name, sub, act = act))
        door("doc", "Private notes", if (notes == 0) "None yet" else n(notes, "note")) { a.open("Private notes", NotesPage(a, true)) }; door("print", "Files", if (d.isEmpty()) "PDFs, texts and other files" else n(d.size, "file")) { a.open("Private files", PrivateFiles(a)) }; door("trash", "Private bin", if (b.isEmpty() && db.isEmpty()) "Empty" else n(b.size + db.size)) { if (b.isEmpty() && db.isNotEmpty()) a.open("Private files", PrivateFiles(a)) else a.open("Private bin", PrivateBin(a)) } } } }
    private fun folder(k: String, v: List<Media>): View = vbox(a).apply { val pic = android.widget.ImageView(a); rounded(pic, 20); if (v.isEmpty()) pic.background = Ui.roundBg(a, Ui.track, 20, 0) else pic.show(v[0]); addView(object : FrameLayout(a) { override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, w) }.apply { addView(pic, FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(-1, -2)); addView(Ui.label(a, k.ifEmpty { "Other" }, 13.5f, Ui.text, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(Ui.dp(a, 3), Ui.dp(a, 8), 0, 0) }); addView(Ui.label(a, "${v.size}", 12f, Ui.muted).apply { setPadding(Ui.dp(a, 3), Ui.dp(a, 3), 0, Ui.dp(a, 4)) })
        isFocusable = true; Ui.pressable(this); setOnClickListener { a.open(k.ifEmpty { "Other" }, PrivateAlbum(a, k)) }; setOnLongClickListener { Sheet(a, k.ifEmpty { "Other" }, if (v.isEmpty()) "Empty" else "${n(v.size)}, ${Lib.size(v)}").apply { if (k.isNotEmpty()) row("edit", "Rename") { Act.askName(a, "Rename", k, "Name", "Rename") { t -> if (t == k) null else if (Safe.renamePrivateAlbum(k, t)) { draw(); null } else "This name is taken" } }
            if (v.isNotEmpty()) { row("play", "Slideshow") { Viewing.show = true; a.view(v, 0, Viewing.PRIVATE) }; row("restore", "Unhide all", "Everything goes back to its own folder") { Act.unhide(a, v) { draw() } } }; if (v.isEmpty() && k.isNotEmpty()) row("trash", "Remove the empty folder", "", Ui.bad) { askDelete(a, "Remove the folder $k?", "It is empty.", "Remove") { if (!Safe.dropPrivateAlbum(k)) a.toast("There are still files in it"); draw() } } }.show(); true } }
    override fun start() { if (!Lock.openPrivate) { mainHandler.post { if (a.page === this) a.pop() }; return }; draw() }
}
/** hidden files that are no pictures */
class PrivateFiles(private val a: MainActivity) : Screen, Hidden {
    override val title = "Private files"; private val box = vbox(a); override val view: View = scroll(a, box)
    private fun draw() { bg { val d = Safe.privateDocs(); val b = Safe.privateDocsBin(); ui { box.removeAllViews(); if (d.isEmpty()) box.addView(Ui.card(a).apply { addView(Ui.label(a, "No files here. In Tools, Files and PDF, touch the dots of a file, then Hide in Private.", 14f, Ui.muted).apply { setLineSpacing(0f, 1.15f) }) })
        fun part(l: List<File>, bin: Boolean) = box.addView(Ui.card(a).apply { val p = Ui.dp(a, 16); setPadding(p, Ui.dp(a, 6), p, Ui.dp(a, 6)); for (f in l) addView(linkRow(a, if (Docs.kind(f) == Docs.PDF) "print" else "doc", f.name, "${Tools.size(f.length())}  ·  ${if (bin) "In the bin" else f.parentFile?.name}") { if (bin) menu(f, true) else FileActivity.open(a, f) }.apply { setOnLongClickListener { menu(f, bin); true } }) })
        if (d.isNotEmpty()) { part(d, false); box.addView(Ui.label(a, "Hold a file for more.", 12.5f, Ui.muted).apply { setPadding(Ui.dp(a, 6), 0, 0, Ui.dp(a, 14)) }) }; if (b.isNotEmpty()) { box.addView(Ui.label(a, "Private bin", 13f, Ui.muted, true).apply { setPadding(Ui.dp(a, 6), 0, 0, Ui.dp(a, 8)) }); part(b, true) } } } }
    private fun menu(f: File, bin: Boolean) { val m = Safe.asMedia(listOf(f)); Sheet(a, f.name, Tools.size(f.length())).apply { if (bin) { row("restore", "Bring back") { Act.job(a, "Bringing back", 1, "back", { Safe.privateMove(m, "Private", it) }) { draw() } }; row("trash", "Delete for good", "", Ui.bad) { Act.erase(a, m, true) { draw() } } } else { row("restore", "Unhide") { Act.unhide(a, m) { draw() } }; row("send", "Share") { Docs.share(a, f) }; row("trash", "Move to the private bin", "", Ui.bad) { askDelete(a, "Move this file to the private bin?", f.name, "Move to bin") { Act.job(a, "Moving", 1, "in the private bin", { Safe.privateTrash(m, it) }) { draw() } } } } }.show() }
    override fun start() { if (!Lock.openPrivate) { mainHandler.post { a.popTo(1) }; return }; draw() }
}
/** said once, before the first picture is hidden, and later behind the info button */
fun about(a: android.app.Activity, then: (() -> Unit)? = null) { val s = Sheet(a, "How hiding works"); for ((i, t) in listOf("lock" to "Hidden pictures leave every gallery and show only here, behind your PIN.", "folder" to "If this app is removed they stay on the phone, and show again when it is installed again.", "info" to "They are hidden, not encrypted. A file manager that shows hidden files can find them.", "cloud" to "A copy that Google Photos already took stays there.")) s.box.addView(hbox(a).apply { setPadding(0, Ui.dp(a, 7), 0, Ui.dp(a, 7)); addView(iconTile(a, i, Ui.accent, 36)); addView(Ui.label(a, t, 14f, Ui.text).apply { setLineSpacing(0f, 1.15f) }, LinearLayout.LayoutParams(0, -2, 1f)) })
    if (then != null) s.buttons("Hide them") { Opt.set("told_hide", true); then(); true }; s.show() }
class PrivateAlbum(a: MainActivity, private val k: String) : GridPage(a, k.ifEmpty { "Other" }, false, null, Viewing.PRIVATE), Hidden {
    private var l: List<Media> = emptyList()
    override fun list() = l
    override fun todos() = listOf(Todo("restore", "Unhide") { x -> Act.unhide(a, x) { end() } }, Todo("send", "Share") { Act.share(a, it) }, Todo("folder", "Move") { x -> Act.privateAlbum(a, "Move to") { t -> Act.job(a, "Moving", x.size, "moved", { Safe.privateMove(x, t, it) }) { end() } } },
        Todo("trash", "Delete") { x -> Sheet(a, "Move ${n(x.size)} to the private bin?", "They stay there until you empty it.").apply { buttons("Move to bin", true) { Act.job(a, "Moving to the private bin", x.size, "in the private bin", { Safe.privateTrash(x, it) }) { end() }; true } }.show() })
    private fun end() { grid.choose(false); load() }
    private fun load() { bg { val x = Safe.privateAlbums()[k] ?: emptyList(); ui { l = x; draw() } } }
    override fun more(box: LinearLayout) { box.addView(NamedBtn(a, "select", "Select") { grid.choose(true) }) }
    override fun start() { if (!Lock.openPrivate) { mainHandler.post { a.popTo(1) }; return }; super.start(); load() }
}
class PrivateBin(a: MainActivity) : GridPage(a, "Private bin", false, null, Viewing.PRIVATE_BIN), Hidden {
    private var l: List<Media> = emptyList()
    override fun list() = l
    override val nothing = "The private bin is empty"
    override fun todos() = listOf(Todo("restore", "Bring back") { x -> Act.privateAlbum(a, "Bring back to") { t -> Act.job(a, "Bringing back", x.size, "back", { Safe.privateMove(x, t, it) }) { end() } } }, Todo("trash", "Delete for good") { x -> Act.erase(a, x, true) { end() } })
    private fun end() { grid.choose(false); load() }
    private fun load() { bg { val x = Safe.privateBin(); ui { l = x; draw() } } }
    override fun more(box: LinearLayout) { box.addView(NamedBtn(a, "select", "Select") { grid.choose(true) }) }
    override fun start() { if (!Lock.openPrivate) { mainHandler.post { a.popTo(1) }; return }; super.start(); load() }
}

// ───────────── Boxes ─────────────

/** One box of the Albums or Tools page. [group]: the headline of the Tools page it stands under */
class Box(val id: String, val name: String, val icon: String, val group: String = "", val count: () -> Int = { -1 }, val pics: () -> List<Media> = { emptyList() }, val act: (MainActivity) -> Unit)
object Boxes {
    private fun album(id: String, name: String, icon: String) = Box(id, name, icon, "", { Lib.album(id)?.items?.size ?: 0 }, { Lib.album(id)?.items?.take(4) ?: emptyList() }) { a -> a.open(name, AlbumPage(a, id, name)) }
    val ALBUMS = listOf(Box("recent", "Recent", "clock", "", { Lib.album("recent")?.items?.size ?: 0 }, { Lib.album("recent")?.items?.take(4) ?: emptyList() }) { a -> a.open("Recent", RecentPage(a)) }, album("favorites", "Favorites", "heart"), album("videos", "Videos", "video"), album("screenshots", "Screenshots", "phone"), album("camera", "Camera", "image"),
        Box("bin", "Bin", "trash", "", { Lib.bin.size }) { a -> a.open("Bin", BinPage(a)) })
    val GROUPS = listOf("Photo", "Video", "Audio", "Doc", "Extra")
    /** each group of tools has one colour */
    fun ink(group: String): Int { val l = AppTheme.look ?: return Ui.accent; return when (group) { "Photo" -> l.c3; "Audio" -> l.c2; "Doc" -> l.c4; "Extra" -> l.muted; else -> l.accent } }
    private fun t(id: String, name: String, icon: String, group: String, act: (MainActivity) -> Unit) = Box(id, name, icon, group, act = act)
    private fun old(a: MainActivity, t: Int) = a.startActivity(Intent(a, ToolActivity::class.java).putExtra("tool", t))
    /** a picture first, then the page that works on it */
    private fun pic(id: String, name: String, icon: String, what: String) = t(id, name, icon, "Photo") { a -> Pick.one(a) { u -> PageActivity.open(a, what, u) } }
    val TOOLS = listOf(
        t("edit", "Edit", "edit", "Photo") { a -> Pick.one(a) { u -> PhotoEditor.open(a, u) } }, t("collage", "Collage", "columns", "Photo") { a -> CollageActivity.choose(a) }, pic("erase", "Erase", "erase", "erase"), pic("straight", "Straighten", "level", "straight"),
        t("times", "Before, after", "twotimes", "Photo") { a -> Pick.some(a, 2) { l -> if (l.size == 2) PageActivity.open(a, "times", l[0].uri, l[1].uri) else a.toast("Choose two pictures") } }, t("wall", "Wallpaper", "wall", "Photo") { a -> a.open("Wallpaper", WallPage(a)) }, t("gphotos", "Google Photos", "cloud", "Photo") { a -> google(a) },
        t("player", "Player", "playring", "Video") { a -> a.open("Video player", OnlinePage(a)) }, t("video", "Studio", "cut", "Video") { a -> a.open("Studio", StudioPage(a)) }, t("compress", "Make smaller", "smaller", "Video") { a -> old(a, Tools.COMPRESS) }, t("capture", "Capture", "recring", "Video") { a -> a.open("Capture", CapturePage(a)) },
        t("music", "Music", "audio", "Audio") { a -> MusicPage.open(a) }, t("audio", "Editor", "noiseclean", "Audio") { a -> old(a, Tools.AUDIO) }, t("hush", "Clean voice", "mic", "Audio") { a -> a.open("Clean voice", HushPage(a)) }, part("voice", "Text to voice", "say", "Audio", bd.shad.voice.MainActivity::class.java),
        t("files", "Files and PDF", "doc", "Doc") { a -> a.open("Files and PDF", FilesPage(a)) }, t("scan", "Scan", "code", "Doc") { a -> a.open("Scan", ScanPage(a)) }, t("paper", "Printer", "print", "Doc") { a -> a.open("Paper printer", PaperPage(a)) }, t("notes", "Notes", "points", "Doc") { a -> a.open("Notes", NotesPage(a)) },
        t("near", "Send", "share", "Extra") { a -> Act.ready(a) { a.open("Send and receive", SharePage(a)) } }, t("drive", "Google Drive", "cloud", "Extra") { a -> Act.ready(a) { a.open("Google Drive", DrivePage(a)) } }, t("clean", "Clean up", "broom", "Extra") { a -> a.open("Clean up", CleanPage(a)) }, t("power", "Electricity", "bolt", "Extra") { a -> a.open("Electricity", PowerPage(a)) },
        t("usb", "Pen drive", "usb", "Extra") { a -> Act.ready(a) { a.open("Pen drive", UsbPage(a)) } }, t("space", "Space map", "pie", "Extra") { a -> a.open("Space map", SpacePage(a)) })
    private fun google(a: MainActivity) = SettingsPage.app(a, Act.PHOTOS)?.let { a.startActivity(it) } ?: Sheet(a, "Google Photos is not on this phone", "Install it once, then this opens it.").apply { row("download", "Get it from the Play Store") { try { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + Act.PHOTOS))) } catch (_: Exception) { a.toast("The Play Store did not open") } } }.show().let { }
    /** a part that was an app of its own; while its old app still holds data, that comes over first */
    private fun part(id: String, name: String, icon: String, group: String, cls: Class<*>) = Box(id, name, icon, group) { a -> if (bd.shad.movein.MoveIn.waiting(a).any { it.id == id }) bd.shad.movein.MoveIn.open(a) else a.startActivity(Intent(a, cls)) }
    fun all(p: String) = if (p == "albums") ALBUMS else TOOLS
    class Place(val box: Box, var wide: Boolean, var on: Boolean)
    /** Tools stand in groups since 2.3, so their order from before does not fit any more; what the owner had turned off stays off */
    private fun key(p: String) = if (p == "tools") "boxes_tools2" else "boxes_$p"
    private fun read(k: String) = (Api.sp.getString(k, "") ?: "").split(",").mapNotNull { val x = it.split(":"); if (x.size == 3) x else null }
    /** the order and choice of the owner; a box that is new to them stands at the end of its group */
    fun places(p: String): List<Place> { val s = read(key(p)); val by = all(p).associateBy { it.id }; val off = if (p == "tools" && s.isEmpty()) read("boxes_tools").filter { it[2] == "0" }.map { it[0] }.toSet() else emptySet()
        return (s.mapNotNull { x -> by[x[0]]?.let { Place(it, false, x[2] == "1") } } + all(p).filter { b -> s.none { it[0] == b.id } }.map { Place(it, false, it.id !in off) }).sortedBy { GROUPS.indexOf(it.box.group) } }
    fun save(p: String, l: List<Place>) = Api.sp.edit().putString(key(p), l.joinToString(",") { "${it.box.id}:1:${if (it.on) 1 else 0}" }).apply()
    fun reset(p: String) = Api.sp.edit().remove("boxes_$p").remove(key(p)).apply()
}
object Pick { fun one(a: Host, mime: String = "image/*", album: String? = null, then: (Uri) -> Unit) = a.ask(Intent(a, PickActivity::class.java).setType(mime).putExtra("album", album)) { r -> r.data?.data?.let(then) }
    /** several of the phone's own pictures; [max] 0 = as many as wanted */
    fun some(a: Host, max: Int, mime: String = "image/*", album: String? = null, then: (List<Media>) -> Unit) { PickActivity.many = null; a.ask(Intent(a, PickActivity::class.java).setType(mime).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true).putExtra("max", max).putExtra("inside", true).putExtra("album", album)) { val p = PickActivity.many; PickActivity.many = null; if (!p.isNullOrEmpty()) then(p) } } }

/** the boxes of Albums, three in a row */
fun boxGrid(a: MainActivity, p: String): LinearLayout = Boxy.grid(a, Boxes.places(p).filter { it.on }.map { x -> boxOf(a, p, x.box, Boxy.ink(x.box.icon)) })
private fun boxOf(a: MainActivity, p: String, b: Box, col: Int): View { val c = b.count(); return Boxy.box(a, b.icon, b.name, if (c >= 0) "%,d".format(java.util.Locale.ENGLISH, c) else "", col) { b.act(a) }.apply { setOnLongClickListener { a.open("Arrange boxes", ArrangePage(a, p)); true } } }
/** the tools in their groups, four in a row */
fun toolGroups(a: MainActivity): LinearLayout = vbox(a).apply { clipChildren = false; for ((g, l) in Boxes.places("tools").filter { it.on }.groupBy { it.box.group }) { addView(partHead(a, g)); addView(Boxy.grid(a, l.map { boxOf(a, "tools", it.box, Boxes.ink(g)) }, 4)) } }

class ArrangePage(private val a: MainActivity, private var p: String) : Screen {
    private val box = vbox(a); override val view: View = box; private val list = RecyclerView(a); private var l = ArrayList(Boxes.places(p))
    private val touch: ItemTouchHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
        override fun onMove(r: RecyclerView, x: RecyclerView.ViewHolder, y: RecyclerView.ViewHolder): Boolean { val i = x.bindingAdapterPosition; val j = y.bindingAdapterPosition; if (i < 0 || j < 0 || l[i].box.group != l[j].box.group) return false; l.add(j, l.removeAt(i)); ad.notifyItemMoved(i, j); return true }
        override fun onSwiped(x: RecyclerView.ViewHolder, d: Int) {}; override fun isLongPressDragEnabled() = true
        override fun clearView(r: RecyclerView, x: RecyclerView.ViewHolder) { super.clearView(r, x); Boxes.save(p, l) } })
    private class H(val box: LinearLayout) : RecyclerView.ViewHolder(box)
    private val ad: RecyclerView.Adapter<H> = object : RecyclerView.Adapter<H>() { override fun getItemCount() = l.size; override fun onCreateViewHolder(v: ViewGroup, t: Int) = H(hbox(a).apply { layoutParams = RecyclerView.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, Ui.dp(a, 8)) }; background = Ui.cardBg(a); val q = Ui.dp(a, 12); setPadding(q, q, q, q) })
        @android.annotation.SuppressLint("ClickableViewAccessibility")
        override fun onBindViewHolder(h: H, i: Int) { val x = l[i]; h.box.removeAllViews(); h.box.alpha = if (x.on) 1f else 0.55f
            h.box.addView(iconTile(a, x.box.icon, if (p == "tools") Boxes.ink(x.box.group) else Ui.accent, 36)); h.box.addView(vbox(a).apply { addView(Ui.label(a, x.box.name, 14.5f, Ui.text, true).apply { maxLines = 2 }); if (x.box.group.isNotEmpty()) addView(Ui.label(a, x.box.group, 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 3), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f))
            h.box.addView(SwitchView(a, x.on) { on -> x.on = on; Boxes.save(p, l); h.box.alpha = if (on) 1f else 0.55f }.apply { (layoutParams as LinearLayout.LayoutParams).marginStart = Ui.dp(a, 8) })
            h.box.addView(FrameLayout(a).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 44)); contentDescription = "Hold and move"; addView(IconView(a, "list3", Ui.muted, 22), FrameLayout.LayoutParams(Ui.dp(a, 22), Ui.dp(a, 22), Gravity.CENTER)); setOnTouchListener { _, e -> if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) touch.startDrag(h); false } }) } }
    init { val q = Ui.dp(a, 14); box.setPadding(q, 0, q, 0); box.addView(SegControl(a, listOf("folder" to "Albums", "wand" to "Tools"), if (p == "albums") 0 else 1) { i -> p = if (i == 0) "albums" else "tools"; l = ArrayList(Boxes.places(p)); ad.notifyDataSetChanged() }); box.addView(Ui.label(a, "Pull the lines to move a box. A tool stays in its group.", 12.5f, Ui.muted).apply { setPadding(Ui.dp(a, 4), Ui.dp(a, 12), 0, Ui.dp(a, 12)) })
        list.layoutManager = LinearLayoutManager(a); list.adapter = ad; list.clipToPadding = false; list.setPadding(0, 0, 0, Ui.dp(a, 60)); touch.attachToRecyclerView(list); box.addView(list, LinearLayout.LayoutParams(-1, 0, 1f)) }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "restore", "Reset") { Boxes.reset(p); l = ArrayList(Boxes.places(p)); ad.notifyDataSetChanged() }) }
}

/** What shows under All on the first page. Nothing is moved or deleted here. */
class HomePage(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); override val title = "Photos page"; override val tag = "home"; private val ear: () -> Unit = { if (box.childCount == 0) draw() }
    private fun card() = Ui.card(a).apply { val p = Ui.dp(a, 16); setPadding(p, Ui.dp(a, 6), p, Ui.dp(a, 6)); box.addView(this) }
    private fun draw() { box.removeAllViews(); box.addView(Ui.label(a, "What is off here stays in Albums, in search and on the phone.", 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(Ui.dp(a, 6), 0, Ui.dp(a, 6), Ui.dp(a, 12)) })
        card().apply { addView(optRow(a, "All videos", "", SwitchView(a, Opt.homeVideos) { Opt.homeVideos = it })); addView(optRow(a, "All screenshots", "", SwitchView(a, Opt.homeShots) { Opt.homeShots = it })) }
        val l = Lib.albums.filter { !it.locked }.sortedByDescending { it.items.size }; if (l.isEmpty()) return
        card().apply { for (x in l) addView(hbox(a).apply { setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6)); addView(cover(a, x.items.firstOrNull(), 48)); addView(vbox(a).apply { addView(Ui.label(a, x.name, 15f, Ui.text).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }); addView(Ui.label(a, "%,d".format(java.util.Locale.ENGLISH, x.items.size), 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 3), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(a, 10) }); addView(SwitchView(a, !Opt.quiet(x.key)) { on -> if (on == Opt.quiet(x.key)) Opt.quietFlip(x.key) }) }) } }
    override fun start() { Lib.listen(ear); if (box.childCount < 3) draw() }
    override fun stop() = Lib.unlisten(ear)
}

class AlbumsTab(private val a: MainActivity) : Screen {
    override val title = "Albums"; private val list = LowList(a, Ui.dp(a, 104)); override val view: View = list; private val top = vbox(a); private var l: List<Album> = emptyList(); private val cols = 3; private var seen = -1; private var style = -1
    private val ear: () -> Unit = { draw() }
    private class H(val v: LinearLayout, val pic: android.widget.ImageView?, val name: TextView?, val num: TextView?, val lock: View?) : RecyclerView.ViewHolder(v)
    private val ad = object : RecyclerView.Adapter<H>() { override fun getItemCount() = l.size + 1; override fun getItemViewType(i: Int) = if (i == 0) 1 else 0
        override fun onCreateViewHolder(p: ViewGroup, t: Int): H { if (t == 1) return H(top.apply { layoutParams = RecyclerView.LayoutParams(-1, -2) }, null, null, null, null)
            val pic = android.widget.ImageView(a); rounded(pic, minOf(22, AppTheme.look?.radius ?: 20)); val lock = iconTile(a, "lock", Ui.accent, 44); val f = object : FrameLayout(a) { override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, w) }.apply { addView(pic, FrameLayout.LayoutParams(-1, -1)); addView(lock, FrameLayout.LayoutParams(Ui.dp(a, 44), Ui.dp(a, 44), Gravity.CENTER)) }
            val nm = Ui.label(a, "", 13.5f, Ui.text, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(Ui.dp(a, 3), Ui.dp(a, 8), 0, 0) }; val nu = Ui.label(a, "", 12f, Ui.muted).apply { setPadding(Ui.dp(a, 3), Ui.dp(a, 3), 0, 0) }
            val v = vbox(a).apply { layoutParams = RecyclerView.LayoutParams(-1, -2); val q = Ui.dp(a, 5); setPadding(q, q, q, Ui.dp(a, 10)); addView(f, LinearLayout.LayoutParams(-1, -2)); addView(nm); addView(nu); isFocusable = true; Ui.pressable(this) }; return H(v, pic, nm, nu, lock) }
        override fun onBindViewHolder(h: H, i: Int) { if (i == 0) return; val x = l[i - 1]; val k = x.locked; if (k) { h.pic!!.show(null); h.pic.background = Ui.roundBg(a, Ui.track, 0, 0) } else { h.pic!!.background = null; h.pic.show(x.items[0]) }; h.lock!!.visibility = if (k) View.VISIBLE else View.GONE; h.name!!.text = x.name; h.num!!.text = if (k) "Locked" else "%,d".format(java.util.Locale.ENGLISH, x.items.size) + if (Opt.albumSort == 2) "  ·  " + Lib.size(x.items) else ""; h.v.setOnClickListener { AlbumPage.open(a, x) }; h.v.setOnLongClickListener { if (x.locked) Lock.guard(a, !Opt.byFinger(x.key)) { AlbumPage.menu(a, x) } else AlbumPage.menu(a, x); true } } }
    init { list.layoutManager = GridLayoutManager(a, cols).apply { spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() { override fun getSpanSize(i: Int) = if (i == 0) cols else 1 } }; list.adapter = ad; list.itemAnimator = null; list.clipToPadding = false; val q = Ui.dp(a, 11); list.setPadding(q, 0, q, 0); list.overScrollMode = View.OVER_SCROLL_NEVER }
    private fun draw() { l = Lib.albums; top.removeAllViews(); top.addView(boxGrid(a, "albums")); groupRow(a)?.let { top.addView(it) }; top.addView(hbox(a).apply { setPadding(Ui.dp(a, 6), Ui.dp(a, 16), 0, Ui.dp(a, 8)); addView(Ui.label(a, "On this phone", 18f, Ui.text, true).apply { typeface = Ui.head }, LinearLayout.LayoutParams(0, -2, 1f)); addView(Ui.chip(a, listOf("Newest", "Name", "Biggest")[Opt.albumSort.coerceIn(0, 2)] + "  ⌄", false) { sortSheet(a, listOf("Newest", "Name", "Biggest"), Opt.albumSort) { Opt.albumSort = it; Lib.sort() } }) }); ad.notifyDataSetChanged(); a.headline(title, if (l.isEmpty()) "" else n(l.size, "album")) }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "search", "Search") { a.open("Search", SearchPage(a)) }); box.addView(NamedBtn(a, "gear", "Settings") { a.open("Settings", SettingsPage(a)) }) }
    override fun start() { Lib.listen(ear); draw(); Groups.look(a); People.fresh(a) }
    override fun stop() = Lib.unlisten(ear)
}

class ToolsTab(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box).apply { setPadding(paddingLeft - Ui.dp(a, 4), paddingTop, paddingRight - Ui.dp(a, 4), 0); low = Ui.dp(a, 104) /* the floating bar and a little air */ }; override val title = "Tools"
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "search", "Search") { a.open("Search", SearchPage(a)) }); box.addView(NamedBtn(a, "gear", "Settings") { a.open("Settings", SettingsPage(a)) }) }
    override fun start() { box.removeAllViews(); box.addView(toolGroups(a)); a.headline(title) }
}

// ───────────── Search ─────────────

/** Opens with the keyboard; the results come while you write. */
class SearchPage(private val a: MainActivity) : Screen, Chooser {
    override val title = "Search"; override val tag = "search"; private var begun = false; private val box = vbox(a); override val view: View = box; private val top = vbox(a); /** notes and documents: under all pictures and videos */ private val low = vbox(a); private val state = Ui.label(a, "", 12f, Ui.muted)
    private val field = edit(a, "Text in photos, names, dates").apply { imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH; textSize = 16f; background = Ui.roundBg(a, Ui.card, 99); val p = Ui.dp(a, 15); setPadding(p, p, p, p); setOnEditorActionListener { _, _, _ -> Opt.remember(text.toString()); a.hideKeys(); true } }
    private val page = object : GridPage(a, "Search", false, top, low = low) { override fun list() = hits; override fun sized(l: List<Media>) = l.sortedWith(compareBy<Media> { it.video }.thenByDescending { it.size }); override fun opened() = Opt.remember(field.text.toString()); override val nothing = ""; override val ordered = false; override fun sub(l: List<Media>) = if (field.text.isBlank()) "" else if (l.isEmpty() && docs.isEmpty()) "Nothing found" else n(l.size + docs.size, "result") }
    private var hits: List<Media> = emptyList(); private var docs: List<Db.Doc> = emptyList(); private var filter = 0; private var turn = 0; private val chips = flow(a); private val run = Runnable { find() }; override val choosing get() = page.choosing; private val ear: () -> Unit = { find() }
    init { val m = Ui.dp(a, 14); val e = Ui.dp(a, 54); field.minHeight = e; field.setPadding(Ui.dp(a, 48), field.paddingTop, Ui.dp(a, 58), field.paddingBottom)
        box.addView(FrameLayout(a).apply { addView(field, FrameLayout.LayoutParams(-1, -2)); addView(IconView(a, "search", Ui.muted, 21), FrameLayout.LayoutParams(Ui.dp(a, 21), Ui.dp(a, 21), Gravity.CENTER_VERTICAL).apply { marginStart = Ui.dp(a, 17) })
            addView(FrameLayout(a).apply { background = Ui.fillBg(a, 99); contentDescription = "Speak"; isFocusable = true; Ui.pressable(this); addView(IconView(a, "mic", Ui.onFill, 20), FrameLayout.LayoutParams(Ui.dp(a, 20), Ui.dp(a, 20), Gravity.CENTER)); setOnClickListener { a.hideKeys(); Speak.listen(a) { t -> field.setText(t); field.setSelection(field.text.length); Opt.remember(t) } } }, FrameLayout.LayoutParams(Ui.dp(a, 42), Ui.dp(a, 42), Gravity.CENTER_VERTICAL or Gravity.END).apply { marginEnd = Ui.dp(a, 6) }) }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, 0, m, Ui.dp(a, 8)) }); box.addView(chips, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, 0, m, 0) }); box.addView(state, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m + Ui.dp(a, 3), 0, m, Ui.dp(a, 8)) }); box.addView(page.view, LinearLayout.LayoutParams(-1, 0, 1f)); draw()
        field.addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun afterTextChanged(s: android.text.Editable?) { mainHandler.removeCallbacks(run); mainHandler.postDelayed(run, 260) } }) }
    private fun draw() { chips.removeAllViews(); for ((i, s) in listOf("All", "Photos", "Videos", "Documents").withIndex()) chips.addView(Ui.chip(a, s, filter == i) { filter = i; draw(); find() }) }
    private fun find() { val q = field.text.toString(); val t = ++turn; if (q.isBlank()) { hits = emptyList(); docs = emptyList(); recent(); page.draw(); return }
        val app = a.applicationContext; bg { val all = Lib.all; val by = HashMap<String, Media>(all.size * 2); for (m in all) by[m.uri.toString()] = m; val out = LinkedHashSet<Media>(); val d = ArrayList<Db.Doc>()
            for (x in Db.get(app).search(q)) { val m = by[x.uri]; if (m != null) out += m else if (!Reader.isImage(x.mime)) d += x }
            val words = Db.norm(q).split(" "); val who = People.search(q); val f = java.text.SimpleDateFormat("EEEE d MMMM yyyy", java.util.Locale.ENGLISH); for (m in all) { val s = Db.norm(m.name + " " + m.folder + " " + m.album + " " + f.format(java.util.Date(m.taken))); if (words.all { it in s } || m.id in who) out += m; if (out.size > 5000) break }
            val r = out.filter { filter == 0 || filter == 1 && !it.video || filter == 2 && it.video }.sortedWith(compareBy<Media> { it.video }.thenByDescending { it.taken }); ui { if (t != turn) return@ui; hits = if (filter == 3) emptyList() else r; docs = if (filter == 0 || filter == 3) d else emptyList(); papers(); page.draw(); if (page.choosing) return@ui } } }
    private fun papers() { top.removeAllViews(); low.removeAllViews(); if (filter == 0 || filter == 3) { val q = field.text.toString().trim(); if (q.length > 1) for (x in Notes.open.live.filter { it.words(false).contains(q, true) }.take(20)) low.addView(hbox(a).apply { background = Ui.roundBg(a, Notes.fill(x.col), 22); val p = Ui.dp(a, 12); setPadding(p, p, p, p); addView(iconTile(a, "doc", Ui.accent, 38)); addView(vbox(a).apply { addView(Ui.label(a, x.name, 14f, Ui.text, true).apply { maxLines = 1 }); addView(Ui.label(a, "Note", 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 3), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)); isFocusable = true; Ui.pressable(this); setOnClickListener { Opt.remember(q); a.open("", NotePage(a, x, false)) } }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(Ui.dp(a, 4), 0, Ui.dp(a, 4), Ui.dp(a, 8)) }) }
        for (x in docs.take(60)) low.addView(hbox(a).apply { background = Ui.cardBg(a); val p = Ui.dp(a, 12); setPadding(p, p, p, p); addView(iconTile(a, "doc", Ui.accent, 38)); addView(vbox(a).apply { addView(Ui.label(a, x.name, 14f, Ui.text, true).apply { maxLines = 2 }); addView(Ui.label(a, x.folder, 12f, Ui.muted).apply { maxLines = 1; setPadding(0, Ui.dp(a, 3), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)); isFocusable = true; Ui.pressable(this); setOnClickListener { Opt.remember(field.text.toString()); if (Docs.kindOf(x.mime) > 0) a.startActivity(Intent(a, FileActivity::class.java).setDataAndType(Uri.parse(x.uri), x.mime)) else try { a.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(x.uri), x.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } catch (_: Exception) { a.toast("No app can open this file") } } }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(Ui.dp(a, 4), 0, Ui.dp(a, 4), Ui.dp(a, 8)) }) }
    private fun recent() { top.removeAllViews(); low.removeAllViews(); val l = Opt.recent(); if (l.isEmpty()) return; top.addView(hbox(a).apply { setPadding(Ui.dp(a, 6), Ui.dp(a, 8), 0, Ui.dp(a, 6)); addView(Ui.label(a, "Searched before", 14f, Ui.text, true), LinearLayout.LayoutParams(0, -2, 1f)); addView(Ui.chip(a, "Clear all", false) { Opt.forget(); recent() }) }); top.addView(flow(a).apply { setPadding(Ui.dp(a, 4), 0, 0, 0); for (s in l) addView(hbox(a).apply { background = Ui.choiceBg(a, 99); layoutParams = android.view.ViewGroup.MarginLayoutParams(-2, -2).apply { setMargins(0, 0, Ui.dp(a, 8), Ui.dp(a, 8)) }; addView(Ui.label(a, s, 13.5f, Ui.text).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; maxWidth = Ui.dp(a, 230); setPadding(Ui.dp(a, 15), Ui.dp(a, 13), Ui.dp(a, 4), Ui.dp(a, 13)); setOnClickListener { field.setText(s); field.setSelection(s.length) } }); addView(FrameLayout(a).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(a, 36), Ui.dp(a, 42)); contentDescription = "Forget $s"; addView(IconView(a, "close", Ui.muted, 13), FrameLayout.LayoutParams(Ui.dp(a, 13), Ui.dp(a, 13), Gravity.CENTER)); setOnClickListener { Opt.forget(s); recent() } }) }) }) }
    private val tick: Runnable = object : Runnable { override fun run() { bg { val d = Db.get(a.applicationContext); val done = d.count("en<>0 AND gone=0"); val all = d.count("gone=0"); val slow = d.count("en<>0 AND bn=0 AND gone=0"); ui { state.text = if (Indexer.status.isNotEmpty()) Indexer.status else if (all == 0 || done >= all && slow == 0) "" else "$done of $all read" } }; PageClock.next(this, 2500) } }
    override fun head(box: LinearLayout) = page.head(box)
    override fun onBack() = page.onBack()
    override fun start() { if (!begun) { begun = true; field.postDelayed({ if (a.page === this) { field.requestFocus(); a.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(field, 0) } }, 240) }; page.start(); Lib.listen(ear); find(); mainHandler.post(tick) }
    override fun stop() { page.stop(); Lib.unlisten(ear); PageClock.stop(tick) }
}
