package com.shad.photosearch

import android.content.Context
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.util.concurrent.Executors

/** The place for sensitive pictures and videos: what the owner chose, what was found, and what he says about it. Nothing here ever deletes. */
object Sens {
    const val UNSURE = 99; const val NOT = -1; /** everything that was found, on one page */ const val ALL = -2; const val NAME = "Sensitive"
    /** the groups, in the order in which they stand on the page; the first sure one gets the file */
    val KINDS = listOf(
        SensKind(1, "Body", "guest", { Ui.accent }, SensRules::body))
    val PERHAPS = SensKind(UNSURE, "Not sure", "ask", { AppTheme.look?.c4 ?: Ui.accent }) { _, _ -> 0 }
    fun kind(id: Int) = KINDS.firstOrNull { it.id == id } ?: PERHAPS

    // ── what the owner chose ──
    private val sp get() = Api.sp
    /** the rules of the last whole scan; older ones ask for a new one */
    var rules get() = sp.getInt("sens_rules", 0); set(v) = sp.edit().putInt("sens_rules", v).apply()
    val old get() = last > 0 && rules < SensRules.NOW
    var strict get() = sp.getInt("sens_strict", SensRules.MEDIUM).coerceIn(0, 2); set(v) = sp.edit().putInt("sens_strict", v).apply()
    /** looks at new files by itself while the phone charges with a dark screen */
    var auto get() = Opt.bool("sens_auto", false); set(v) = Opt.set("sens_auto", v)
    const val LIST = 0; const val VEIL = 1; const val MOVE = 2
    /** what happens with files that are surely in a group: only listed, out of Photos, or in a folder of their own as well */
    var then get() = sp.getInt("sens_then", LIST).coerceIn(0, 2); set(v) = sp.edit().putInt("sens_then", v).apply()
    var everywhere get() = Opt.bool("sens_all", true); set(v) = Opt.set("sens_all", v)
    /** folders by the number that Android gives them */
    var folders: Set<String> get() = sp.getStringSet("sens_folders", emptySet())!!.toSet(); set(v) = sp.edit().putStringSet("sens_folders", v).apply()
    var pin get() = Opt.bool("sens_pin", true); set(v) = Opt.set("sens_pin", v)
    var fog get() = Opt.bool("sens_fog", true); set(v) = Opt.set("sens_fog", v)
    var tell get() = Opt.bool("sens_tell", false); set(v) = Opt.set("sens_tell", v)
    var last get() = sp.getLong("sens_last", 0); set(v) = sp.edit().putLong("sens_last", v).apply()
    val dir get() = File(Safe.storage, "Pictures/$NAME")

    /** a scan by hand goes on until the battery is this warm, in degrees; [ANY] = the owner wants no limit. The phone's own protection is not touched by it. */
    const val ANY = 0; val HEATS = listOf(38, 40, 42, 44, 46, 48, ANY)
    var heat get() = sp.getInt("sens_heat", 42); set(v) = sp.edit().putInt("sens_heat", v).apply()
    fun heatName(t: Int) = if (t == ANY) "No limit" else "$t °C"

    // ── what was found ──
    class Found(val m: Media, val kind: Int, /** the moments of a video */ val at: List<Long>, val seen: Long, val home: String)
    @Volatile var list: List<Found> = emptyList(); private set
    /** files of which the owner said that they are not sensitive */
    @Volatile var not: List<Found> = emptyList(); private set
    @Volatile var ready = false; private set
    /** goes up with every change of the lists */
    @Volatile var turn = 0; private set
    /** files that do not show in Photos, Albums and search because the owner wants it so */
    @Volatile var veil: Set<Long> = emptySet(); private set
    private var db: SensDb? = null; val line = Executors.newSingleThreadExecutor()
    @Synchronized fun db(c: Context) = db ?: SensDb(c.applicationContext).also { db = it }

    /** the files that may be looked at: nothing out of a locked album */
    fun files(c: Context): List<Media> = Media.load(c.contentResolver, false).filter { !Opt.locked(it.bucket.toString()) }.asReversed()
    fun wanted(l: List<Media>): List<Media> = if (everywhere) l else folders.let { f -> l.filter { it.bucket.toString() in f } }

    /** reads the lists again; [all] is what is on the phone now */
    @Synchronized private fun read(c: Context, all: List<Media>) { val d = db(c); d.left(all); val by = HashMap<String, Media>(all.size * 2); for (m in all) by[m.uri.toString()] = m; val on = KINDS; val back = HashSet<Long>(); val how = strict; val yes = ArrayList<Found>(); val no = ArrayList<Found>()
        for (r in d.rows()) { val m = by[r.uri] ?: continue; if (r.said == 0 && r.looks.any { SensRules.before(it.s) }) back += m.id; if (r.said == NOT) { no += Found(m, NOT, emptyList(), r.at, r.home); continue }
            val k = if (r.said > 0) r.said else SensRules.group(r.looks.map { it.s }, how, on); if (k == 0 || r.said > 0 && on.none { it.id == k }) continue
            yes += Found(m, k, if (m.video) SensRules.places(r.looks.filter { SensRules.counts(it.s, how, on) }.map { it.at }, m.duration) else emptyList(), r.at, r.home) }
        list = yes.sortedByDescending { it.seen }; not = no.sortedByDescending { it.seen }; veil = if (then == LIST) emptySet() else yes.filter { sure(it) }.mapTo(back) { it.m.id }; ready = true; turn++ }
    /** in a real group, found there by both models or put there by the owner; "Not sure" is never hidden or moved by itself */
    fun sure(f: Found) = f.kind != UNSURE
    fun load(c: Context, then: () -> Unit = {}) { val app = c.applicationContext; line.execute { val was = veil; try { read(app, files(app)) } catch (e: Exception) { android.util.Log.w("Gallery", "sensitive", e) }; if (veil != was) Lib.sort(); ui { then() } } }
    /** for the photo list, before it shows for the first time: without this a hidden file would be seen for a moment */
    fun early(c: Context, all: List<Media>) { if (ready || then == LIST) return; try { read(c, all.filter { !Opt.locked(it.bucket.toString()) }) } catch (e: Exception) { android.util.Log.w("Gallery", "sensitive", e) } }
    fun count(kind: Int) = list.count { it.kind == kind }

    /** [what]: a group, [NOT], or 0 to let the phone decide again */
    fun say(c: Context, l: List<Media>, what: Int, then: () -> Unit) { val app = c.applicationContext; line.execute { try { db(app).say(l, what) } catch (e: Exception) { android.util.Log.w("Gallery", "sensitive", e) } }; load(app, then) }
    /** those that were taken out of their folder by the scan, by the folder they came from */
    fun away(l: List<Media>): Map<File, List<Media>> { val home = (list + not).associate { it.m.id to it.home }; return l.filter { File(it.path).parentFile == dir && !home[it.id].isNullOrEmpty() }.groupBy { File(home[it.id]!!) } }
    /** takes the sure ones into their own folder, on the one thread for file jobs; what fails stays where it is */
    fun gather(c: Context) { val app = c.applicationContext; if (then != MOVE || !Safe.allowed()) return; Safe.worker.execute { val l = list.filter { sure(it) && File(it.m.path).parentFile != dir }.map { it.m }; if (l.isEmpty()) return@execute
        try { db(app).home(l); Safe.move(app, l, dir) { } } catch (e: Exception) { android.util.Log.w("Gallery", "sensitive move", e) }; load(app) { Lib.load(app, true) } } }

    fun open(a: MainActivity) { fun go() { a.open(NAME, SensPage(a)) }; if (pin) Lock.guard(a) { go() } else go() }
    /** a page of this place closes when the lock has shut meanwhile */
    fun shut(a: MainActivity): Boolean { if (!pin || Lock.openPrivate) return false; mainHandler.post { a.popTo(1) }; return true }
}
