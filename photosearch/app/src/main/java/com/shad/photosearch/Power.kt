package com.shad.photosearch

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.provider.MediaStore
import android.text.SpannableStringBuilder
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TreeMap

/**
 * The balance of the prepaid electricity meters (NESCO), as one picture a day. The way of reading and counting is the one of the app NESCO Balance:
 * the meter page says what is left; what was used comes from the difference between two days.
 */
object Power {
    class Meter(val name: String, val no: String)
    class Pay(val amount: Double, val energy: Double, val at: Long)
    /** one meter: what is left, when that was, and for each day what had been used in all until then */
    class State(val m: Meter) { var left = Double.NaN; var at: Date? = null; val days = TreeMap<String, DoubleArray>(); val pays = LinkedHashMap<String, Pay>()
        val key get() = at?.let { day(Date(it.time - 1)) } }
    class Sum(val left: Double, val lasts: Long?, val leftUnits: Double, val yesterday: Double?, val yUnits: Double, val month: Double?, val mUnits: Double, val perDay: Double)

    // the prices for homes since June 2026: up to so many units in a month, and what one costs
    private val LIM = doubleArrayOf(50.0, 75.0, 200.0, 300.0, 400.0, 600.0, Double.MAX_VALUE); private val RATE = doubleArrayOf(4.63, 5.26, 8.50, 9.10, 9.62, 15.01, 17.35)
    fun units(taka: Double): Double { var u = 0.0; var lo = 0.0; var rest = taka; for (i in LIM.indices) { val part = (LIM[i] - lo) * RATE[i]; if (i == LIM.size - 1 || rest <= part) return u + rest / RATE[i]; rest -= part; u += LIM[i] - lo; lo = LIM[i] }; return u }
    /** how many units [taka] still buys when [used] units are gone this month */
    fun buys(used: Double, taka: Double): Double { var u = used; var rest = taka; var n = 0.0; for (i in LIM.indices) { if (rest <= 0.005) break; if (u >= LIM[i]) continue; val part = (LIM[i] - u) * RATE[i]; if (i < LIM.size - 1 && rest >= part) { n += LIM[i] - u; rest -= part; u = LIM[i] } else { n += rest / RATE[i]; rest = 0.0 } }; return n }

    private fun kf() = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    fun day(d: Date): String = kf().format(d)
    private fun gap(a: String, b: String) = Math.round((kf().parse(b)!!.time - kf().parse(a)!!.time) / 86_400_000.0).toInt()
    fun num(s: String?) = s?.replace(",", "")?.trim()?.toDoubleOrNull() ?: 0.0
    fun asOf(s: String): Date? = try { SimpleDateFormat("d MMMM yyyy h:mm:ss a", Locale.ENGLISH).parse(s.trim()) } catch (_: Exception) { null }
    fun payDate(s: String): Long = try { val p = s.trim().split("-", limit = 3); SimpleDateFormat("d-MMM-yyyy h:mm a", Locale.ENGLISH).parse(p[0] + "-" + p[1].take(1).uppercase(Locale.ENGLISH) + p[1].drop(1).lowercase(Locale.ENGLISH) + "-" + p[2])!!.time } catch (_: Exception) { 0L }
    fun pay(s: State, r: JSONObject) { val k = r.optString("date") + "|" + r.optString("amount") + "|" + r.optString("energy"); s.pays.getOrPut(k) { Pay(num(r.optString("amount")), num(r.optString("energy")), payDate(r.optString("date"))) } }
    /** what the page of the meter said */
    fun take(s: State, o: JSONObject): Boolean { val b = o.optString("balance").replace(",", "").trim().toDoubleOrNull() ?: return false; s.left = b; s.at = asOf(o.optString("asOf")); o.optJSONArray("recharges")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { pay(s, it) } }
        val at = s.at; if (at != null) { val put = s.pays.values.filter { it.at <= at.time }.sumOf { it.energy }; s.days[s.key!!] = doubleArrayOf(Math.round((put - b) * 100) / 100.0, b) }; return true }
    /** what had been used before the month of this day began */
    private fun before(s: State, key: String): Double = s.days.lowerKey(key.take(8) + "01")?.let { s.days[it]!![0] } ?: 0.0
    fun sum(s: State, now: Date = Date()): Sum? { if (s.left.isNaN()) return null; val k = s.key; var y: Double? = null; var yu = 0.0; var m: Double? = null; var mu = 0.0; var avg = 0.0; val cur = k?.let { s.days[it] }
        if (k != null && cur != null) { m = maxOf(0.0, cur[0] - before(s, k)); mu = units(m); val p = s.days.lowerKey(k); val first = s.pays.values.filter { it.at > 0 }.minOfOrNull { it.at }
            val was = if (p != null) (if (gap(p, k) <= 1) s.days[p]!![0] else null) else if (first != null && first >= kf().parse(k)!!.time) 0.0 else null
            if (was != null && cur[0] - was > -0.01) { y = maxOf(0.0, cur[0] - was); yu = maxOf(0.0, mu - units(maxOf(0.0, m - y))) }
            var q: String = k; for (i in 0 until 7) q = s.days.lowerKey(q) ?: break; if (q != k) avg = maxOf(0.0, (cur[0] - s.days[q]!![0]) / maxOf(1, gap(q, k))) else if (y != null) avg = y }
        val used = if (k != null && k.take(7) == day(now).take(7)) mu else 0.0; return Sum(s.left, if (avg > 0.5) Math.round(s.left / avg) else null, buys(used, s.left), y, yu, m, mu, avg) }

    // ── what is kept ──
    private fun file(c: Context) = File(c.filesDir, "power.json")
    var meters: List<Meter> get() = try { val a = JSONArray(Api.sp.getString("pw_meters", null) ?: OWN); (0 until a.length()).map { a.getJSONObject(it) }.map { Meter(it.getString("n"), it.getString("no")) } } catch (_: Exception) { emptyList() }
        set(v) = Api.sp.edit().putString("pw_meters", JSONArray().apply { for (m in v) put(JSONObject().put("n", m.name).put("no", m.no)) }.toString()).apply()
    private const val OWN = "[{\"n\":\"আব্বুর মিটার\",\"no\":\"21004406\"},{\"n\":\"সায়াদের মিটার\",\"no\":\"21902119\"}]"
    fun load(c: Context): List<State> { val o = try { JSONObject(file(c).readText()) } catch (_: Exception) { JSONObject() }; return meters.map { m -> State(m).also { s -> o.optJSONObject(m.no)?.let { x -> days(s, x.optJSONObject("days")); x.optJSONObject("pays")?.let { p -> for (k in p.keys()) p.optJSONArray(k)?.let { a -> s.pays[k] = Pay(a.optDouble(0), a.optDouble(1), a.optLong(2)) } }; if (x.has("left")) s.left = x.optDouble("left"); x.optLong("at").let { if (it > 0) s.at = Date(it) } } } } }
    private fun days(s: State, d: JSONObject?) { if (d != null) for (k in d.keys()) d.optJSONObject(k)?.let { e -> if (k !in s.days) s.days[k] = doubleArrayOf(e.optDouble("L", 0.0), e.optDouble("b", 0.0)) } }
    fun keep(c: Context, l: List<State>) { try { val o = try { JSONObject(file(c).readText()) } catch (_: Exception) { JSONObject() }; for (s in l) o.put(s.m.no, JSONObject().apply { put("days", JSONObject().apply { for ((k, v) in s.days) put(k, JSONObject().put("L", v[0]).put("b", v[1])) }); put("pays", JSONObject().apply { for ((k, p) in s.pays) put(k, JSONArray().put(p.amount).put(p.energy).put(p.at)) }); if (!s.left.isNaN()) put("left", s.left); s.at?.let { put("at", it.time) } }); val t = File(c.filesDir, "power.new"); t.writeText(o.toString()); t.renameTo(file(c)) } catch (_: Exception) { } }
    /** the days that the app NESCO Balance already wrote down, so yesterday and this month are right from the first picture on */
    fun shared(l: List<State>) { fun get(n: String): JSONObject? = try { val c = java.net.URL("https://raw.githubusercontent.com/SyedMDShad/2025/2025/nesco-data/$n?t=${System.currentTimeMillis() / 60_000}").openConnection() as java.net.HttpURLConnection; c.connectTimeout = 8000; c.readTimeout = 10_000; try { if (c.responseCode == 200) JSONObject(c.inputStream.bufferedReader().use { it.readText() }) else null } finally { c.disconnect() } } catch (_: Exception) { null }
        val h = get("history.json"); val r = get("recharges.json"); for (s in l) { days(s, h?.optJSONObject(s.m.no)); r?.optJSONObject(s.m.no)?.let { x -> for (k in x.keys()) x.optJSONObject(k)?.let { pay(s, it) } } } }

    // ── when ──
    val on get() = Api.sp.getBoolean("pw_on", false); val minute get() = Api.sp.getInt("pw_min", 360); private const val JOB = 4402
    /** the next time a picture is due; [late] = the hour did not bring one, so once more a bit later */
    fun next(now: Long, minute: Int, done: String, tries: Int): Long { val c = Calendar.getInstance(); c.timeInMillis = now; val today = day(c.time); c.set(Calendar.HOUR_OF_DAY, minute / 60); c.set(Calendar.MINUTE, minute % 60); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0); if (done != today) { if (c.timeInMillis > now) return c.timeInMillis; if (tries < 6) return now + if (tries == 0) 5_000L else 45 * 60_000L }; c.add(Calendar.DAY_OF_MONTH, 1); return c.timeInMillis }
    private fun tries() = if (Api.sp.getString("pw_tryday", "") == day(Date())) Api.sp.getInt("pw_try", 0) else 0
    fun plan(c: Context, again: Boolean = true) { val j = c.getSystemService(JobScheduler::class.java); if (!on || meters.isEmpty()) { j.cancel(JOB); return }; if (!again && j.getPendingJob(JOB) != null) return; val wait = maxOf(1000L, next(System.currentTimeMillis(), minute, Api.sp.getString("pw_done", "") ?: "", tries()) - System.currentTimeMillis())
        try { j.schedule(JobInfo.Builder(JOB, ComponentName(c, PowerJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setMinimumLatency(wait).setOverrideDeadline(wait + 90 * 60_000L).setPersisted(true).build()) } catch (e: Exception) { android.util.Log.w("SyedGallery", "power", e) } }
    /** [end] on the main thread: the picture, or why there is none */
    fun run(c: Context, byHand: Boolean, end: (Uri?, String) -> Unit) { val app = c.applicationContext; val l = load(app); if (l.isEmpty()) { end(null, "There is no meter yet"); return }; if (!byHand) Api.sp.edit().putString("pw_tryday", day(Date())).putInt("pw_try", tries() + 1).apply()
        bg { shared(l); ui { PowerWeb(app, l.map { it.m.no }) { got -> bg { var ok = 0; for (s in l) got[s.m.no]?.let { if (take(s, it)) ok++ }; keep(app, l); val today = day(Date()); val new = l.all { s -> s.at != null && day(s.at!!) == today }; val good = ok == l.size && new || ok > 0 && (byHand || tries() >= 6)
            val u = if (!good) null else try { save(app, picture(app, l)) } catch (e: Throwable) { android.util.Log.e("SyedGallery", "power", e); null }; if (u != null) Api.sp.edit().putString("pw_done", today).putString("pw_uri", u.toString()).apply(); ui { end(u, if (u != null) "" else if (ok == 0) "The NESCO page did not answer. Try again a bit later." else "The page still shows yesterday") } } }.go() } } }

    // ── the picture ──
    fun bn(s: String) = s.map { if (it in '0'..'9') '০' + (it - '0') else it }.joinToString("")
    private fun whole(v: Double) = bn(Math.floor(v + 0.5).toLong().toString()); private fun one(v: Double) = bn(String.format(Locale.US, "%.1f", v))
    private const val DARK = 0xFF263238.toInt(); private const val GRAY = 0xFF546E7A.toInt()
    private fun colour(b: Double) = if (b < 150) 0xFFC62828.toInt() else if (b < 250) 0xFFE08A00.toInt() else 0xFF2E7D32.toInt()
    fun picture(app: Context, l: List<State>): Bitmap { val c = app.createConfigurationContext(Configuration(app.resources.configuration).apply { densityDpi = 480; fontScale = 1f }); fun dp(v: Int): Int { return v * 3 }; val sums = l.map { sum(it) }; val all = sums.filterNotNull()
        fun text(t: CharSequence, z: Float, col: Int, bold: Boolean) = TextView(c).apply { text = t; textSize = z; setTextColor(col); gravity = Gravity.CENTER; if (bold) setTypeface(Typeface.DEFAULT_BOLD) }
        fun taka(n: String?, big: Int, unit: Int, col: Int): CharSequence { val b = SpannableStringBuilder(n ?: "—"); b.setSpan(AbsoluteSizeSpan(big, true), 0, b.length, 0); b.setSpan(ForegroundColorSpan(if (n == null) GRAY else col), 0, b.length, 0); if (n != null) { val s = b.length; b.append("   টাকা"); b.setSpan(AbsoluteSizeSpan(unit, true), s, b.length, 0); b.setSpan(ForegroundColorSpan(GRAY), s, b.length, 0) }; return b }
        val page = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFFF5F7FA.toInt()); setPadding(dp(12), dp(2), dp(12), dp(14)) }
        fun block(bg: Int, title: String, top: CharSequence, a: String?, b: String?, each: (Int) -> Triple<CharSequence, String?, String?>) { val g = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; background = GradientDrawable().apply { setColor(bg); cornerRadius = dp(18).toFloat() } }; page.addView(g, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
            val h = SpannableStringBuilder(title); if (l.size > 1) { val s = h.length; h.append(" (${bn(l.size.toString())} মিটার মিলে)"); h.setSpan(AbsoluteSizeSpan(12, true), s, h.length, 0); h.setSpan(ForegroundColorSpan(GRAY), s, h.length, 0) }
            g.addView(LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(10), dp(12), dp(10), dp(10)); addView(text(h, 16f, DARK, true)); addView(text(top, 42f, DARK, true)); if (a != null) addView(text(a, 17f, DARK, true)); if (b != null) addView(text(b, 13f, GRAY, false)) }, LinearLayout.LayoutParams(-1, -2))
            fun line(): View { return View(c).apply { setBackgroundColor(0x59808080) } }; if (l.size < 2) return; g.addView(line(), LinearLayout.LayoutParams(-1, 2)); val r = LinearLayout(c); g.addView(r, LinearLayout.LayoutParams(-1, -2))
            for (i in l.indices) { if (i > 0) r.addView(line(), LinearLayout.LayoutParams(2, -1)); val (v, x, y) = each(i); r.addView(LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(6), dp(10), dp(6), dp(12)); addView(text(l[i].m.name, 15f, DARK, true)); addView(text(l[i].m.no, 12f, GRAY, false)); addView(text(v, 32f, DARK, true)); if (x != null) addView(text(x, 15f, DARK, true)); if (y != null) addView(text(y, 12f, GRAY, false)) }, LinearLayout.LayoutParams(0, -2, 1f)) } }
        fun round(v: Double): Double { return Math.floor(v + 0.5) }; val left = all.sumOf { round(it.left) }; val per = all.filter { it.lasts != null }.sumOf { it.perDay }
        block(0xFFD7E8F8.toInt(), "টাকা আছে", taka(if (all.isEmpty()) null else whole(left), 42, 21, colour(all.sumOf { it.left })), if (per > 0.5) "প্রায় ${whole(all.sumOf { it.left } / per)} দিন চলবে" else null, if (all.isEmpty()) null else whole(all.sumOf { it.leftUnits }) + " ইউনিট") { i -> val s = sums[i]; Triple(taka(s?.let { whole(it.left) }, 32, 18, colour(s?.left ?: 0.0)), s?.lasts?.let { "প্রায় ${bn(it.toString())} দিন" }, s?.let { whole(it.leftUnits) + " ইউনিট" }) }
        val y = all.filter { it.yesterday != null }; block(0xFFFBE8CB.toInt(), "কালকের খরচ", taka(if (y.isEmpty()) null else whole(y.sumOf { round(it.yesterday!!) }), 42, 21, DARK), null, if (y.isEmpty()) null else one(y.sumOf { it.yUnits }) + " ইউনিট") { i -> val s = sums[i]?.takeIf { it.yesterday != null }; Triple(taka(s?.let { whole(it.yesterday!!) }, 32, 18, DARK), null, s?.let { one(it.yUnits) + " ইউনিট" }) }
        val m = all.filter { it.month != null }; block(0xFFE0DEF7.toInt(), "এই মাসের খরচ", taka(if (m.isEmpty()) null else whole(m.sumOf { round(it.month!!) }), 42, 21, DARK), null, if (m.isEmpty()) null else one(m.sumOf { it.mUnits }) + " ইউনিট") { i -> val s = sums[i]?.takeIf { it.month != null }; Triple(taka(s?.let { whole(it.month!!) }, 32, 18, DARK), null, s?.let { one(it.mUnits) + " ইউনিট" }) }
        val w = dp(400); page.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); page.layout(0, 0, w, page.measuredHeight); val b = Bitmap.createBitmap(w, maxOf(1, page.measuredHeight), Bitmap.Config.ARGB_8888); page.draw(Canvas(b)); return b }
    private fun save(c: Context, b: Bitmap): Uri? { val r = c.contentResolver; val v = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, "Electricity ${day(Date())}.jpg"); put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg"); put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Electricity"); put(MediaStore.MediaColumns.IS_PENDING, 1) }; val u = r.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v) ?: return null
        try { r.openOutputStream(u)!!.use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }; r.update(u, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null); return u } catch (e: Exception) { r.delete(u, null, null); throw e } }
}

/** Reads the public page of the meters, one after the other, in a page nobody sees. NESCO does not answer every country, so this goes beside the VPN when the phone allows it. */
@android.annotation.SuppressLint("SetJavaScriptEnabled")
class PowerWeb(private val c: Context, private val l: List<String>, private val end: (Map<String, JSONObject>) -> Unit) {
    private val got = HashMap<String, JSONObject>(); private var web: WebView? = null; private var i = -1; private var sent = false; private var over = false; private val late = Runnable { next() }; private val cm = c.getSystemService(ConnectivityManager::class.java); private var cb: ConnectivityManager.NetworkCallback? = null
    private fun js(n: String, no: String) = c.assets.open(n).use { it.readBytes() }.toString(Charsets.UTF_8).replace("__CUST__", no)
    fun go() { try { cb = object : ConnectivityManager.NetworkCallback() { override fun onAvailable(n: Network) { if (!over) cm.bindProcessToNetwork(n) }; override fun onLost(n: Network) { cm.bindProcessToNetwork(null) } }; cm.requestNetwork(NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(), cb!!) } catch (_: Exception) { cb = null }
        try { web = WebView(c).apply { settings.javaScriptEnabled = true; settings.domStorageEnabled = true; webViewClient = object : WebViewClient() { override fun onPageFinished(v: WebView, u: String) = page(v); override fun onReceivedError(v: WebView, q: WebResourceRequest, e: WebResourceError) { if (q.isForMainFrame) next() }; override fun shouldOverrideUrlLoading(v: WebView, q: WebResourceRequest) = q.url.host != "customer.nesco.gov.bd" } } } catch (e: Throwable) { android.util.Log.w("SyedGallery", "web", e); stop(); return }
        mainHandler.postDelayed({ next() }, 1500) }
    private fun next() { if (over) return; mainHandler.removeCallbacks(late); i++; if (i >= l.size) { stop(); return }; sent = false; mainHandler.postDelayed(late, 40_000); web?.loadUrl("https://customer.nesco.gov.bd/pre/panel") }
    private fun page(v: WebView) { if (over || i !in l.indices) return; val my = i; val no = l[my]; try { v.evaluateJavascript(js("power-read.js", no)) { s -> if (over || my != i || s == null) return@evaluateJavascript; try { val o = JSONObject(JSONTokener(s).nextValue().toString()); when (o.optString("state")) { "result" -> { got[no] = o; next() }; "form" -> if (!sent) { sent = true; v.evaluateJavascript(js("power-submit.js", no), null) } } } catch (_: Exception) { } } } catch (_: Exception) { next() } }
    private fun stop() { if (over) return; over = true; mainHandler.removeCallbacks(late); try { cb?.let { cm.unregisterNetworkCallback(it) } } catch (_: Exception) { }; cm.bindProcessToNetwork(null); try { web?.destroy() } catch (_: Exception) { }; web = null; end(got) }
}
class PowerJob : JobService() { private var done = false
    override fun onStartJob(p: JobParameters): Boolean { Api.init(this); done = false; Power.run(this, false) { u, _ -> if (!done) { done = true; jobFinished(p, false); Power.plan(this); if (u != null) Lib.load(applicationContext, true) } }; return true }
    override fun onStopJob(p: JobParameters): Boolean { done = true; Power.plan(this); return false } }

class PowerPage(private val a: MainActivity) : Screen {
    override val title = "Electricity"; override val tag = "power"; private val box = vbox(a); override val view: View = scroll(a, box); private var busy = false
    private fun clock(m: Int) = SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, m / 60); set(Calendar.MINUTE, m % 60) }.time)
    override fun start() { box.removeAllViews(); val u = Api.sp.getString("pw_uri", null)?.let { Uri.parse(it) }
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "One picture a day")); addView(Ui.label(a, "What is left on the meters, what yesterday cost and what this month cost. Saved in the album Electricity, ready to send.", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 6)) })
            addView(optRow(a, "Every day by itself", if (Power.on) "At ${clock(Power.minute)}, once a day" else "Off", SwitchView(a, Power.on) { v -> Api.sp.edit().putBoolean("pw_on", v).apply(); Power.plan(a); start() }))
            addView(optRow(a, "Time", "NESCO counts at midnight, so any time after that is fine", Ui.chip(a, clock(Power.minute), false) { android.app.TimePickerDialog(a, { _, h, m -> Api.sp.edit().putInt("pw_min", h * 60 + m).apply(); Power.plan(a); start() }, Power.minute / 60, Power.minute % 60, false).show() }))
            addView(Ui.button(a, if (busy) "Reading the meters…" else "Make one now") { if (!busy) { busy = true; start(); Power.run(a, true) { x, why -> busy = false; if (!a.isDestroyed) { if (x == null) a.toast(why) else Lib.load(a.applicationContext, true); start() } } } }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(a, 10) } }) })
        if (u != null) box.addView(Ui.card(a).apply { val p = Ui.dp(a, 10); setPadding(p, p, p, p); addView(ImageView(a).apply { adjustViewBounds = true; rounded(this, 18); com.bumptech.glide.Glide.with(a).load(u).into(this); setOnClickListener { a.startActivity(android.content.Intent(a, ViewerActivity::class.java).setData(u)) } }, LinearLayout.LayoutParams(-1, -2)); addView(Ui.button(a, "Send it") { try { a.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("image/jpeg").putExtra(android.content.Intent.EXTRA_STREAM, u).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) } catch (_: Exception) { } }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = p } }) })
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Meters")); for (m in Power.meters) addView(linkRow(a, "bolt", m.name, m.no) { Sheet(a, m.name, m.no).apply { row("edit", "Change the name") { Act.askName(a, "Name of the meter", m.name, "Name", "Save") { t -> Power.meters = Power.meters.map { if (it.no == m.no) Power.Meter(t, m.no) else it }; start(); null } }; row("trash", "Take out", "", Ui.bad) { askDelete(a, "Take ${m.name} out?", "", "Take out") { Power.meters = Power.meters.filter { it.no != m.no }; Power.plan(a); start() } } }.show() })
            if (Power.meters.size < 2) addView(linkRow(a, "plus", "Add a meter", "NESCO prepaid, by its consumer number") { Act.askName(a, "Consumer number", "", "8 digits", "Next") { no -> if (no.length !in 6..12 || no.any { !it.isDigit() }) "Only the number, for example 8 digits" else if (Power.meters.any { it.no == no }) "It is already there" else { Act.askName(a, "Name of the meter", "", "Name", "Save") { t -> Power.meters = Power.meters + Power.Meter(t, no); Power.plan(a); start(); null }; null } } }) }) }
}
