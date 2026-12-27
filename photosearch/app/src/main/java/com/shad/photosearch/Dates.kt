package com.shad.photosearch

import android.content.Context
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Pictures with a wrong date. The date of the file is what Android goes by when the picture itself says nothing; a wrong date inside the
 * picture is written anew there. What was before is written down first, so every round can be undone.
 */
object Dates {
    class Want(val m: Media, val t: Long)
    private val TAGS = listOf(ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED, ExifInterface.TAG_DATETIME)
    private val ZONES = listOf(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_DIGITIZED, ExifInterface.TAG_OFFSET_TIME)
    private fun form() = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
    /** the date does not come from the file alone */
    fun own(m: Media) = abs(m.taken / 1000 - m.modified) > 1
    fun wrong(l: List<Media>): List<Want> = l.mapNotNull { m -> DateName.better(m.name, m.taken, own(m))?.let { Want(m, it) } }
    /** what the picture itself says, or null */
    fun inside(c: Context, u: Uri): Long? = try { c.contentResolver.openInputStream(u)?.use { read(ExifInterface(it)) } } catch (_: Throwable) { null }
    private fun read(e: ExifInterface): Long? { val f = form(); for (t in TAGS) { val v = e.getAttribute(t) ?: continue; val x = try { f.parse(v)?.time } catch (_: Exception) { null }; if (x != null && DateName.sane(x)) return x }; return null }
    /** a day that is really known: from the picture or from its name, never the day of a copy */
    fun sure(c: Context, u: Uri): Long? = inside(c, u) ?: (if (u.authority == "media") u.lastPathSegment?.toLongOrNull()?.let { Lib.byId(it) } else null)?.let { DateName.of(it.name) }

    // ── the book of old dates ──
    private fun file(c: Context) = File(c.filesDir, "dates.json")
    private fun book(c: Context): JSONArray = try { JSONArray(file(c).readText()) } catch (_: Exception) { JSONArray() }
    private fun write(c: Context, o: JSONArray) { val t = File(c.filesDir, "dates.tmp"); java.io.FileOutputStream(t).use { it.write(o.toString().toByteArray()); it.fd.sync() }; if (!t.renameTo(file(c))) error("The old dates could not be written down") }
    fun rounds(c: Context) = book(c).length()

    /** the first few alone, looked at again; only when they came out right the others follow */
    fun apply(c: Context, l: List<Want>, step: (Int) -> Unit): Safe.Result { val o = book(c); val round = JSONArray(); val was = l.associate { it.m to before(it.m) }; for (w in l) round.put(was[w.m]); while (o.length() > 9) o.remove(0); o.put(round); write(c, o)
        val bad = ArrayList<Media>(); var why = ""; var at = 0; val parts = listOf(l.take(5)) + l.drop(5).chunked(40)
        for ((i, part) in parts.withIndex()) { if (part.isEmpty()) continue; val said = HashMap<Media, String>(); for (w in part) try { one(c, File(w.m.path), w.t, own(w.m)) } catch (e: Exception) { said[w.m] = e.message ?: "The date could not be written" }
            Safe.rescan(c, *part.map { File(it.m.path) }.toTypedArray()); for (w in part) if (w.m !in said) { val now = taken(c, w.m.uri); if (now == null || abs(now - w.t) > 2000) said[w.m] = if (w.m.video) "The date is kept inside the video, and it cannot be changed there." else "Android still shows the old date." }
            if (said.isNotEmpty()) { val back = said.keys.toList(); for (m in back) try { undo(c, was[m]!!) } catch (_: Exception) { }; Safe.rescan(c, *back.map { File(it.path) }.toTypedArray()); bad += back; if (why.isEmpty()) why = said.values.first() }
            at += part.size; step(at); if (i == 0 && bad.size == part.size && l.size > part.size) { bad += l.drop(part.size).map { it.m }; why += " The others were not touched."; break } }
        return Safe.Result(l.size - bad.size, bad, why) }
    private fun taken(c: Context, u: Uri): Long? = c.contentResolver.query(u, arrayOf("datetaken", "date_modified"), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0).takeIf { t -> t > 0 } ?: (it.getLong(1) * 1000) else null }
    private fun before(m: Media): JSONObject { val f = File(m.path); val o = JSONObject().put("path", m.path).put("time", f.lastModified()); if (canWrite(f)) try { val e = ExifInterface(f.path); for (t in TAGS + ZONES) e.getAttribute(t)?.let { o.put(t, it) } } catch (_: Exception) { }; return o }
    private fun canWrite(f: File) = f.extension.lowercase() in listOf("jpg", "jpeg", "png", "webp")
    private fun one(c: Context, f: File, t: Long, inside: Boolean) { if (!f.isFile) error("The file is gone"); if (inside && canWrite(f)) { val s = form().format(Date(t)); val e = ExifInterface(f.path); val z = SimpleDateFormat("XXX", Locale.US).format(Date(t)); exif(c, f, TAGS.associateWith { if (it == ExifInterface.TAG_DATETIME) null else s } + ZONES.associateWith { if (e.getAttribute(it) == null) null else z }) }; if (!f.setLastModified(t) || abs(f.lastModified() - t) > 2000) error("The date of the file could not be changed") }
    /** Writes into the picture. A full copy waits beside it until the picture has been opened again and says the new date. [v]: null leaves a line as it is, "" takes it out */
    private fun exif(c: Context, f: File, v: Map<String, String?>) { val had = f.lastModified(); var whole = false; val spare = File.createTempFile("date", ".keep", c.filesDir); try { f.copyTo(spare, true); if (spare.length() != f.length()) error("Not enough free space"); whole = true; val e = ExifInterface(f.path); for ((k, x) in v) if (x != null) e.setAttribute(k, x.ifEmpty { null }); e.saveAttributes()
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o); val n = ExifInterface(f.path); if (o.outWidth <= 0 || v.any { (k, x) -> x != null && x.isNotEmpty() && n.getAttribute(k) != x }) error("The date could not be written into the picture") }
        catch (x: Throwable) { if (whole) { spare.copyTo(f, true); f.setLastModified(had) }; throw if (x is Exception) x else Exception("The date could not be written into the picture") } finally { spare.delete() } }
    private fun undo(c: Context, o: JSONObject) { val f = File(o.getString("path")); if (!f.isFile) return; if (canWrite(f)) { val e = ExifInterface(f.path); val v = (TAGS + ZONES).associateWith { o.optString(it, "") }; if (v.any { (k, x) -> (e.getAttribute(k) ?: "") != x }) exif(c, f, v) }; f.setLastModified(o.getLong("time")) }
    /** the last round goes back to its old dates */
    fun undoLast(c: Context, step: (Int) -> Unit): Safe.Result { val o = book(c); if (o.length() == 0) return Safe.Result(0, emptyList()); val r = o.getJSONArray(o.length() - 1); var ok = 0; var why = ""; val l = ArrayList<File>(); for (i in 0 until r.length()) { val x = r.getJSONObject(i); try { undo(c, x); ok++; l += File(x.getString("path")) } catch (e: Exception) { why = e.message ?: "" }; step(i + 1) }; for (p in l.chunked(100)) Safe.rescan(c, *p.toTypedArray()); o.remove(o.length() - 1); write(c, o); return Safe.Result(ok, emptyList(), why) }
    fun lastSize(c: Context) = book(c).let { if (it.length() == 0) 0 else it.getJSONArray(it.length() - 1).length() }
}

class DatePage(private val a: Host, private val first: Uri?) : Screen {
    override val title = "Fix date"; private val box = vbox(a); override val view: View = scroll(a, box); private var l: List<Dates.Want> = emptyList(); private var m: Media? = null; private var way = 0; private var day: Long? = null; private var picDay: Long? = null; private var begun = false
    private val ear: () -> Unit = { look() }
    override fun start() { Lib.listen(ear); if (Lib.ready) look() else Lib.load(a) }
    override fun stop() = Lib.unlisten(ear)
    override fun head(box: LinearLayout) { val k = Dates.lastSize(a); if (k > 0) box.addView(NamedBtn(a, "restore", "Undo", about = "Bring the old dates back") { Sheet(a, "Bring the old dates back?", "${n(k, "picture")} of the last round.").apply { buttons("Bring back") { Act.job(a, "Bringing back", k, "with the old date", { Dates.undoLast(a.applicationContext, it) }) { m = null; begun = true; look(); a.headline() }; true } }.show() }) }
    private fun look() { if (!Lib.ready) return; bg { val x = Dates.wrong(Lib.all); ui { if (a.isDestroyed) return@ui; l = x; val id = m?.id ?: if (!begun) first?.lastPathSegment?.toLongOrNull() else null; begun = true; val now = id?.let { Lib.byId(it) } ?: x.firstOrNull()?.m; if (now == null || m == null || now.id != m!!.id || now.taken != m!!.taken) { m = now; choose() } else draw() } } }
    /** opens with the name of the file when that tells a day, else with the picture, else by hand */
    private fun choose() { val x = m; picDay = null; if (x == null) { draw(); return }; val name = DateName.of(x.name); way = if (name != null) 0 else 2; day = name; draw(); if (!x.video) bg { val t = Dates.inside(a, x.uri); ui { if (m === x) { picDay = t; if (name == null && t != null) { way = 1; day = t }; draw() } } } }
    internal fun drawn(x: Media, all: List<Dates.Want>, t: Long) { m = x; l = all; way = 0; day = t; draw() }
    private fun say(t: Long) = SimpleDateFormat("d MMMM yyyy", Locale.ENGLISH).format(Date(t))
    private fun draw() { box.removeAllViews(); val x = m; if (x == null) { box.addView(vbox(a).apply { gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, Ui.dp(a, 70), 0, 0); addView(IconView(a, "calendar", Ui.muted, 46), LinearLayout.LayoutParams(Ui.dp(a, 46), Ui.dp(a, 46))); addView(small(a, "No picture has a wrong date.\nTo change one by hand, open it, then the three dots, Fix date.")) }); return }
        box.addView(ImageView(a).apply { scaleType = ImageView.ScaleType.CENTER_CROP; rounded(this, 24); contentDescription = x.name; show(x, true) }, LinearLayout.LayoutParams(-1, Ui.dp(a, 200))); box.addView(Ui.label(a, x.name, 12.5f, Ui.muted).apply { gravity = Gravity.CENTER; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE; setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 12)) })
        fun line(k: String, v: String, c: Int, bold: Boolean) = hbox(a).apply { minimumHeight = Ui.dp(a, 48); addView(Ui.label(a, k, 14.5f, if (bold) Ui.text else Ui.muted), LinearLayout.LayoutParams(0, -2, 1f)); addView(Ui.label(a, v, 15.5f, c, bold)) }
        val t = day; val same = t != null && abs(t - x.taken) < 1000; box.addView(Ui.card(a).apply { val q = Ui.dp(a, 18); setPadding(q, Ui.dp(a, 6), q, Ui.dp(a, 6)); addView(line("Now", say(x.taken), Ui.muted, false)); addView(View(a).apply { setBackgroundColor(Ui.stroke) }, LinearLayout.LayoutParams(-1, Ui.dp(a, 1))); addView(line("New date", if (t == null) "Choose one" else say(t), Ui.accent, true)) })
        box.addView(Ui.label(a, "Taken from", 15f, Ui.text, true).apply { setPadding(Ui.dp(a, 4), Ui.dp(a, 6), 0, Ui.dp(a, 10)) })
        box.addView(flow(a).apply { addView(Ui.chip(a, "File name", way == 0) { val d = DateName.of(x.name); if (d == null) a.toast("The name tells no date") else { way = 0; day = d; draw() } }); addView(Ui.chip(a, "The picture", way == 1) { val d = picDay; if (d == null) a.toast("The picture itself tells no date") else { way = 1; day = d; draw() } }); addView(Ui.chip(a, "By hand", way == 2) { byHand(x) }) })
        val more = l.count { it.m.id != x.id }; val inList = l.any { it.m.id == x.id }; if (more > 0) box.addView(Ui.label(a, "${n(more, if (inList) "more picture" else "other picture")} ${if (more == 1) "has" else "have"} a wrong date", 13f, Ui.muted).apply { setPadding(Ui.dp(a, 4), Ui.dp(a, 6), 0, Ui.dp(a, 4)) })
        fun only() { if (t == null) byHand(x) else if (same) a.toast("It already has this date") else go(listOf(Dates.Want(x, t))) }
        if (more == 0) box.addView(Ui.button(a, "Fix this date") { only() }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(a, 14) } }) else { val all = if (t != null && !same) l.filter { it.m.id != x.id } + Dates.Want(x, t) else l; box.addView(pair(a, "Only this", "Fix all ${all.size}", first = { only() }, second = { ask(all) })) } }
    private fun ask(all: List<Dates.Want>) = Sheet(a, "Fix ${n(all.size, "date")}?", "Each picture gets the day that its file name tells. The first few go alone and are looked at again. You can undo it all here.").apply { for (w in all.take(4)) box.addView(Ui.row(a, w.m.name, say(w.t))); buttons("Fix all") { go(all); true } }.show().let { }
    private fun go(all: List<Dates.Want>) = Act.ready(a) { Act.job(a, "Fixing dates", all.size, if (all.size == 1) "has the right date now" else "have the right date now", { Dates.apply(a.applicationContext, all, it) }) { r -> if (r.done > 0) m = null; look(); a.headline() } }
    private fun byHand(x: Media) { val c = Calendar.getInstance().apply { timeInMillis = day ?: if (DateName.odd(x.taken)) System.currentTimeMillis() else x.taken }; android.app.DatePickerDialog(a, { _, y, mo, d -> c.set(y, mo, d); if (c.timeInMillis > System.currentTimeMillis()) c.timeInMillis = System.currentTimeMillis(); c.set(Calendar.MILLISECOND, 0); way = 2; day = c.timeInMillis; draw() }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).apply { datePicker.maxDate = System.currentTimeMillis() }.show() }
}
