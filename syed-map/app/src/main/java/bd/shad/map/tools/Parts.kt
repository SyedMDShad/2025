package bd.shad.map.tools

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import bd.shad.map.find.Kinds
import bd.shad.map.route.LL
import bd.shad.map.route.distance
import bd.shad.steps.*
import com.shad.syed.core.*
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// Pieces that the pages of the tools share.

/** Opens a window of this app from a notification: one that is there already comes to the front. */
fun front(c: Context, page: Class<out Activity>): Intent = Intent(c, page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)

object Say {
    fun km(m: Double) = if (m >= 99_500) "%,.0f km".format(Locale.US, m / 1000) else if (m >= 1000) "%.1f km".format(Locale.US, m / 1000).replace(".0 km", " km") else "%.0f m".format(Locale.US, m)
    fun time(min: Double): String { val m = Math.round(min).toInt(); return if (m >= 60) "${m / 60} h" + (if (m % 60 > 0) " ${m % 60} min" else "") else "$m min" }
    fun tk(v: Int) = "Tk " + "%,d".format(Locale.US, v)
    /** 17 → "5 PM" */
    fun hour(h: Int): String { val x = Math.floorMod(h, 24); return "${(x + 11) % 12 + 1} ${if (x < 12) "AM" else "PM"}" }
    private fun f(p: String) = DateTimeFormatter.ofPattern(p, Locale.ENGLISH)
    fun date(d: LocalDate): String = d.format(f(if (d.year == LocalDate.now().year) "EEE, d MMM" else "d MMM yyyy"))
    fun month(d: LocalDate): String = d.format(f(if (d.year == LocalDate.now().year) "MMMM" else "MMMM yyyy"))
    fun many(n: Int, one: String, more: String = one + "s") = if (n == 1) "1 $one" else "$n $more"
}

/** small grey words in the middle, under everything */
fun foot(a: Context, s: String): TextView = Ui.label(a, s, 12f, Ui.muted).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.2f); val p = Ui.dp(a, 10); setPadding(p, 0, p, Ui.dp(a, 14)); layoutParams = LinearLayout.LayoutParams(-1, -2) }
fun small(a: Context, s: String, top: Int = 0): TextView = Ui.label(a, s, 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, Ui.dp(a, top), 0, 0) }
fun big(a: Context, s: String, size: Float = 25f): TextView = Ui.label(a, s, size, Ui.text, true).apply { letterSpacing = -0.02f; setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 6)) }
/** a few numbers side by side, each with a word under it */
fun facts(a: Context, vararg l: Pair<String, String>): LinearLayout = hbox(a).apply { for ((v, k) in l) addView(vbox(a).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f); addView(one(Ui.label(a, v, 16.5f, Ui.text, true), 16.5f).apply { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(a, 24)); setPadding(0, 0, Ui.dp(a, 6), 0) }); addView(Ui.label(a, k, 11.5f, Ui.muted)) }) }
/** a button over the whole width */
fun wide(a: Context, s: String, primary: Boolean = false, click: () -> Unit): TextView = Ui.button(a, s, primary, click).apply { minHeight = Ui.dp(a, 50); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 16) } }
/** the map in a card */
fun mapCard(a: Context, m: View): FrameLayout = FrameLayout(a).apply { background = Ui.cardBg(a); val p = Ui.dp(a, 8); setPadding(p, p, p, p); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 14) }; clipToPadding = false; addView(m, FrameLayout.LayoutParams(-1, m.layoutParams.height)) }
/** a page that has nothing to show yet: what it will show, and how it comes */
fun empty(a: ToolHost, icon: String, title: String, text: String, button: String = "Open the Speed meter", go: () -> Unit = { a.startActivity(Intent(a, SpeedActivity::class.java)) }): View = Ui.card(a).apply { gravity = Gravity.CENTER_HORIZONTAL; val p = Ui.dp(a, 22); setPadding(p, Ui.dp(a, 28), p, Ui.dp(a, 24))
    addView(FrameLayout(a).apply { background = Ui.holdBg(a, 99); addView(IcoView(a, icon, Ui.accent, 64, 15f, 2.2f), FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(Ui.dp(a, 64), Ui.dp(a, 64)))
    addView(Ui.label(a, title, 17f, Ui.text, true).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 16), 0, Ui.dp(a, 8)) }); addView(Ui.label(a, text, 13.5f, Ui.muted).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.2f); setPadding(0, 0, 0, Ui.dp(a, 18)) }); addView(Ui.button(a, button) { go() }.apply { layoutParams = LinearLayout.LayoutParams(-2, -2) }) }
/** words with a dot of a colour before them */
fun dotted(a: Context, col: Int, s: String): LinearLayout = hbox(a).apply { addView(View(a).apply { background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(col) } }, LinearLayout.LayoutParams(Ui.dp(a, 9), Ui.dp(a, 9))); addView(Ui.label(a, s, 12f, Ui.muted).apply { setPadding(Ui.dp(a, 7), 0, Ui.dp(a, 14), 0) }) }
/** a card of one line that opens a choice */
fun chooser(a: Context, col: Int, text: String, click: () -> Unit): LinearLayout = Ui.card(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = Ui.dp(a, 60); val p = Ui.dp(a, 17); setPadding(p, Ui.dp(a, 12), p, Ui.dp(a, 12)); contentDescription = "$text, change"
    addView(View(a).apply { background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(col) } }, LinearLayout.LayoutParams(Ui.dp(a, 10), Ui.dp(a, 10))); addView(grow(Ui.label(a, text, 16f, Ui.text, true).apply { setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 10), 0) })); addView(IcoView(a, "down", Ui.muted, 14, 5.5f)); setOnClickListener { click() }; Ui.pressable(this) }
/** back, a name in the middle, on */
fun stepper(a: Context, name: String, back: Boolean, on: Boolean, move: (Int) -> Unit): LinearLayout = hbox(a).apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 14) }; clipChildren = false
    fun b(k: String, n: String, ok: Boolean, d: Int) = IconBtn(a, k) { if (ok) move(d) }.apply { contentDescription = n; if (!ok) alpha = 0.35f }
    addView(b("back", "Before", back, -1)); addView(grow(Ui.label(a, name, 17f, Ui.text, true).apply { gravity = Gravity.CENTER })); addView(b("right", "After", on, 1)) }

/** What a trip cost, in five fields. */
class CostFields(a: Context, now: JSONObject?) {
    private val fields = TripMath.COSTS.map { (k, n) -> k to EditText(a).apply { hint = n; setTextColor(Ui.text); setHintTextColor(Ui.muted); textSize = 14f; setSingleLine(true); inputType = InputType.TYPE_CLASS_NUMBER; filters = arrayOf(android.text.InputFilter.LengthFilter(6)); background = Ui.roundBg(a, Ui.track, 14); val p = Ui.dp(a, 11); setPadding(p, p, p, p); val v = now?.optInt(k) ?: 0; if (v > 0) setText("$v") } }
    val view: View = vbox(a).apply { addView(Ui.label(a, "Costs in taka (optional)", 13f, Ui.muted, true).apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8)) })
        for (r in fields.chunked(3)) addView(hbox(a).apply { for ((_, f) in r) addView(f, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(a, 8); bottomMargin = Ui.dp(a, 8) }); repeat(3 - r.size) { addView(View(a), LinearLayout.LayoutParams(0, 1, 1f).apply { marginEnd = Ui.dp(a, 8) }) } }) }
    fun map(): Map<String, Int> = fields.associate { (k, f) -> k to (f.text.toString().toIntOrNull() ?: 0) }.filterValues { it > 0 }
    fun json() = JSONObject().apply { map().forEach { (k, v) -> put(k, v) } }
}
fun askCost(a: Activity, j: Journey, done: () -> Unit) { val f = CostFields(a, JSONObject().apply { j.costs.forEach { (k, v) -> put(k, v) } }); val w = vbox(a).apply { setPadding(Ui.dp(a, 20), Ui.dp(a, 4), Ui.dp(a, 12), 0); addView(f.view) }
    android.app.AlertDialog.Builder(a, dialogs()).setTitle("Cost of this trip").setView(w).setPositiveButton("Save") { _, _ -> Trips.setCost(a, j.id, f.map()); done() }.setNegativeButton("Cancel", null).show() }

/** Thin bars, each with its number over it, coloured by [col]; a place without a number stays an empty groove. */
class NumBars(c: Context, private val values: List<Double?>, private val names: List<String>, private val high: Int = 170, private val text: (Double) -> String = { "%.0f".format(it) }, private val col: (Double) -> Int) : View(c) {
    private var sel = -1; var onPick: ((Int) -> Unit)? = null
    init { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(c, high)) }
    override fun onDraw(c: Canvas) { val d = resources.displayMetrics.density; val l = AppTheme.look ?: return; val cw = width.toFloat() / values.size; val bw = minOf(14 * d, cw * 0.62f); val top = 20 * d; val bot = height - 20 * d; val m = values.filterNotNull().maxOrNull()?.takeIf { it > 0 } ?: 1.0
        values.forEachIndexed { i, v -> val x = cw * (i + .5f); Soft.well(c, RectF(x - bw / 2, top, x + bw / 2, bot), bw / 2, 2.4f * d, l)
            if (v != null && v > 0) { val h = maxOf(bw, ((bot - top) * v / m).toFloat()); val p = Draw.paint(); p.color = col(v); c.drawRoundRect(x - bw / 2, bot - h, x + bw / 2, bot, bw / 2, bw / 2, p); Draw.text(c, text(v), x, 12 * d, 10.5f * d, if (i == sel) Ui.accent else Ui.text, cw - 2 * d, Draw.bold) }
            if (names[i].isNotEmpty()) Draw.text(c, names[i], x, height - 5 * d, 10.5f * d, if (i == sel) Ui.accent else Ui.muted, maxOf(cw, 26 * d)) } }
    @android.annotation.SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { val f = onPick ?: return false; if (e.actionMasked == MotionEvent.ACTION_UP) { val i = (e.x / width * values.size).toInt().coerceIn(0, values.size - 1); sel = i; f(i); invalidate() }; return true }
}
/** one line of a list: a name, a part of the whole as a bar, a value */
fun share(a: Context, name: String, value: String, part: Double, col: Int = Ui.accent): LinearLayout = vbox(a).apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 6)); addView(hbox(a).apply { addView(grow(Ui.label(a, name, 13.5f, Ui.text, true))); addView(Ui.label(a, value, 13.5f, Ui.text, true)) })
    addView(object : View(a) { override fun onDraw(c: Canvas) { Draw.meter(c, 0f, 0f, width.toFloat(), height.toFloat(), part.toFloat(), Ui.track, col, col) } }, LinearLayout.LayoutParams(-1, Ui.dp(a, 6)).apply { topMargin = Ui.dp(a, 8) }) }

/** The page as it is, as a picture to send to someone. */
fun sharePage(a: Activity, v: View, name: String) {
    val inner = (v as? android.view.ViewGroup)?.getChildAt(0) ?: v; if (inner.width == 0) return
    val p = Ui.dp(a, 16); val h = minOf(inner.height + 2 * p, 6000); val b = Bitmap.createBitmap(inner.width + 2 * p, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(b); c.drawColor(Ui.bg1); c.translate(p.toFloat(), p.toFloat()); inner.draw(c)
    bg { val f = File(File(a.cacheDir, "apk/share").apply { mkdirs() }, "$name.png"); f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; val u = androidx.core.content.FileProvider.getUriForFile(a, a.packageName + ".files", f)
        ui { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri("", u) }, "Share")) } }
}

/** A place chosen for a tool. */
class Spot(val name: String, val at: LL) { fun json() = JSONObject().put("n", name).put("la", at.lat).put("lo", at.lon)
    companion object { fun of(s: String?): Spot? = runCatching { JSONObject(s!!).let { Spot(it.getString("n"), LL(it.getDouble("la"), it.getDouble("lo"))) } }.getOrNull() } }

/** Choose a place: his saved ones, stops and stations, the 64 towns, and everything in the offline map when it is on the phone. */
class PlacePick(private val a: Host, private val here: Boolean, private val done: (Spot) -> Unit) : Screen {
    private val list = vbox(a); private val box = vbox(a); override val view: View = scroll(a, box); private var no = 0
    private val field = edit(a, "Search a place, stop or town").apply { addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun afterTextChanged(s: android.text.Editable?) = find() }) }
    init { box.addView(field.apply { minHeight = Ui.dp(a, 50); (layoutParams as LinearLayout.LayoutParams).bottomMargin = Ui.dp(a, 14) }); box.addView(Ui.card(a).apply { setPadding(Ui.dp(a, 16), Ui.dp(a, 8), Ui.dp(a, 16), Ui.dp(a, 8)); addView(list) }); find() }
    private fun row(s: Spot, below: String, icon: String) = hbox(a).apply { minimumHeight = Ui.dp(a, 54); addView(IcoView(a, icon, Ui.accent, 22, 8.5f)); addView(grow(vbox(a).apply { setPadding(Ui.dp(a, 14), Ui.dp(a, 8), 0, Ui.dp(a, 8)); addView(Ui.label(a, s.name, 15f, Ui.text, true)); if (below.isNotEmpty()) addView(Ui.label(a, below, 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 3), 0, 0) }) })); setOnClickListener { hide(); a.pop(); done(s) } }
    private fun hide() { a.getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.hideSoftInputFromWindow(field.windowToken, 0) }
    private fun find() { val q = field.text.toString().trim().lowercase(); val n = ++no
        bg { if (q.isNotEmpty()) Thread.sleep(180); if (n != no) return@bg; val me = if (here) Quake.where(a).let { LL(it.first, it.second) } else null; val out = ArrayList<Triple<Spot, String, String>>()
            if (q.isEmpty() && me != null) out += Triple(Spot("My position", me), "", "aim")
            Spots.saved(a).filter { q in it.name.lowercase() }.take(if (q.isEmpty()) 12 else 5).forEach { out += Triple(Spot(it.name, it.at), "Saved", "spot") }
            Distances.get(a).towns.filter { it.first.lowercase().startsWith(q) || q.length > 2 && q in it.first.lowercase() }.take(if (q.isEmpty()) 64 else 6).forEach { out += Triple(Spot(it.first, it.second), "Town", "flag") }
            if (q.length > 1) { val w = Quake.where(a).let { LL(it.first, it.second) }
                Spots.stops(a).filter { q in it.first.lowercase() }.sortedBy { distance(it.second, w) }.take(8).forEach { out += Triple(Spot(it.first, it.second), "Stop or station", "bus") }
                Spots.places(a) { db -> db.search(q, w, 20) }?.forEach { f -> out += Triple(Spot(f.en.ifEmpty { f.name }, f.at), listOf(Kinds.label(f.kind), f.areaEn).filter { it.isNotEmpty() }.joinToString(", "), "find") } }
            ui { if (n == no) { list.removeAllViews(); if (out.isEmpty()) list.addView(small(a, "Nothing found. Try a shorter word, or the town near it.", 10).apply { setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 14)) }); out.forEachIndexed { i, (s, b, k) -> if (i > 0) list.addView(rule(a)); list.addView(row(s, b, k)) } } } } }
}
