package com.shad.syed.core

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Small helpers of the pages in the Tools tab: settings, files, colours, text, buttons.

val mainHandler = Handler(Looper.getMainLooper())
fun bg(block: () -> Unit) { Thread { try { block() } catch (_: Throwable) {} }.start() }
fun ui(block: () -> Unit) { mainHandler.post { try { block() } catch (_: Throwable) {} } }

/** Settings of the tools, in the file "mp". Only the :tools process opens it. */
object Api {
    lateinit var sp: SharedPreferences
    fun init(ctx: Context) { if (!::sp.isInitialized) { sp = ctx.applicationContext.getSharedPreferences("mp", 0); Soft.begin(ctx) } }
}

/** Lifetime data files, written the safe way (temp file, then rename, plus a second copy). */
object Store {
    private fun f(ctx: Context, name: String) = File(ctx.filesDir, "$name.json")
    @Synchronized fun read(ctx: Context, name: String): JSONObject {
        for (file in listOf(f(ctx, name), File(ctx.filesDir, "$name-copy.json"))) try { if (file.exists()) return JSONObject(file.readText()) } catch (_: Exception) { }
        return JSONObject()
    }
    @Synchronized fun write(ctx: Context, name: String, o: JSONObject) {
        val s = o.toString(); val tmp = File(ctx.filesDir, "$name.tmp")
        tmp.writeText(s); tmp.renameTo(f(ctx, name))
        try { File(ctx.filesDir, "$name-copy.json").writeText(s) } catch (_: Exception) { }
    }
    fun raw(ctx: Context, name: String): String? = try { f(ctx, name).takeIf { it.exists() }?.readText() } catch (_: Exception) { null }
    fun list(ctx: Context, name: String): JSONArray = read(ctx, name).optJSONArray("items") ?: JSONArray()
    /** read, change and save as one step, so two threads can never lose each other's change */
    @Synchronized fun update(ctx: Context, name: String, change: (JSONObject) -> Boolean) { val o = read(ctx, name); if (change(o)) write(ctx, name, o) }
    @Synchronized fun add(ctx: Context, name: String, item: JSONObject) { val o = read(ctx, name); val a = o.optJSONArray("items") ?: JSONArray(); a.put(item); o.put("items", a); write(ctx, name, o) }
}

/** Each app picks its own colours here (set once in the app's Application). */
object AppTheme {
    class T(val id: String, val name: String, val dark: Boolean, val bg: Int, val glow1: Int, val glow2: Int, val glow3: Int, val accent: Int, val accent2: Int,
        /** the filling of buttons and chosen chips, under white text */
        val fill1: Int = accent, val fill2: Int = accent2)
    /** the chosen style of an app that has several; null = the fixed colours below */
    var look: Look? = null
    /** bigger touch areas and a stronger small font; each app chooses */
    var roomy = false
    /** the small icon of alerts; an app can give its own */
    var noteIcon: Int = android.R.drawable.stat_sys_warning
    var cur: T = T("navy", "Navy", true, 0xFF050A1C.toInt(), 0x2F6BFF, 0x7C4DFF, 0x13C8E8, 0xFF5AA9FF.toInt(), 0xFFB69EFF.toInt())
}

object Ui {
    var dark = true
    private val k get() = AppTheme.look
    fun init(ctx: Context) { dark = k?.dark ?: AppTheme.cur.dark }
    val bg1 get() = k?.bg1 ?: AppTheme.cur.bg
    val fill1 get() = k?.fill1 ?: AppTheme.cur.fill1
    val fill2 get() = k?.fill2 ?: AppTheme.cur.fill2
    /** text and icons on a filled button or chip */
    val onFill get() = k?.onFill ?: Color.WHITE
    /** the empty part of a bar, a ring or a switch */
    val track get() = k?.track ?: if (dark) 0x26FFFFFF else 0x1A000000
    /** round corners never rounder than the style allows */
    private fun rad(c: Context, r: Int) = dp(c, k?.let { if (r >= 99) it.chip else minOf(r, it.radius) } ?: r).toFloat()
    /** the font of headlines */
    val head: Typeface get() = Soft.face("SemiBold") ?: if (k?.serif == true) Typeface.create("serif", Typeface.BOLD) else Typeface.create("sans-serif-medium", Typeface.BOLD)
    val card get() = k?.card1 ?: if (dark) 0x17FFFFFF else 0x99FFFFFF.toInt()
    val cardHi get() = k?.let { Look.over(it.card1, it.track) } ?: if (dark) 0x40FFFFFF else 0xCCFFFFFF.toInt()
    val stroke get() = k?.stroke ?: if (dark) 0x2EFFFFFF else 0x22000000
    val text get() = k?.text ?: if (dark) 0xFFF2F4FA.toInt() else 0xFF10162A.toInt()
    val muted get() = k?.muted ?: if (dark) 0xFFA3ACC4.toInt() else 0xFF5B6784.toInt()
    val accent get() = k?.accent ?: AppTheme.cur.accent
    val accent2 get() = k?.accent2 ?: AppTheme.cur.accent2
    val warn get() = k?.warn ?: if (dark) 0xFFFFD23F.toInt() else 0xFFB7791F.toInt()
    val bad get() = k?.bad ?: 0xFFFF7373.toInt()
    val good get() = k?.good ?: if (dark) 0xFF30D158.toInt() else 0xFF1E8E3E.toInt()
    fun pressable(v: View) {
        v.setOnTouchListener { x, e ->
            if (Soft.lens) Lens.touch(x, e) else if (Soft.on) when (e.actionMasked) {   // without a change of alpha, which would cut the shadows
                android.view.MotionEvent.ACTION_DOWN -> x.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start()
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> x.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
            } else when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> x.animate().scaleX(0.96f).scaleY(0.96f).alpha(0.85f).setDuration(90).start()
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> x.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(160).setInterpolator(android.view.animation.OvershootInterpolator(2f)).start()
            }
            false
        }
    }
    fun level(p: Double, base: Int = accent) = if (p >= 75) bad else if (p >= 50) warn else base
    fun dp(c: Context, x: Int) = (x * c.resources.displayMetrics.density).toInt()
    fun dp(v: View, x: Int) = dp(v.context, x)

    class Backdrop : Drawable() {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun draw(c: Canvas) {
            val w = bounds.width().toFloat(); val h = bounds.height().toFloat()
            val l = AppTheme.look
            if (l == null || l.bg1 == l.bg2) c.drawColor(bg1) else { p.shader = LinearGradient(0f, 0f, w * 0.3f, h, l.bg1, l.bg2, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w, h, p) }
            if (l != null && l.glow == 0) return
            fun blob(x: Float, y: Float, r: Float, col: Int) { p.shader = RadialGradient(x, y, r, col, col and 0xFFFFFF, Shader.TileMode.CLAMP); c.drawCircle(x, y, r, p) }
            val t = AppTheme.cur; val a = l?.glow ?: if (dark) 0x52 else 0x48
            fun g(rgb: Int, al: Int) = (al shl 24) or (rgb and 0xFFFFFF)
            blob(w * 0.05f, h * 0.06f, w * 0.95f, g(l?.g1 ?: t.glow1, a))
            blob(w * 1.0f, h * 0.38f, w * 0.85f, g(l?.g2 ?: t.glow2, a))
            blob(w * 0.15f, h * 0.88f, w * 0.95f, g(l?.g3 ?: t.glow3, a))
        }
        override fun setAlpha(a: Int) {}
        override fun setColorFilter(f: android.graphics.ColorFilter?) {}
        @Deprecated("x") override fun getOpacity() = android.graphics.PixelFormat.OPAQUE
    }
    fun background(): Drawable = Backdrop()
    fun glass(c: Context, radius: Int = 24, fill: Int = card): GradientDrawable = if (Soft.on) Soft.raised(rad(c, radius), if (radius >= 90) 2.5f else 4f) else GradientDrawable().apply { setColor(fill); cornerRadius = rad(c, radius); setStroke(dp(c, k?.sw ?: 1), stroke) }
    /** the filling of a main button or a chosen chip */
    fun fillBg(c: Context, radius: Int): GradientDrawable = if (Soft.on) Soft.filled(dp(c, radius).toFloat(), deep = if (radius >= 90) 2.5f else 4f) else GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(fill1, fill2)).apply { cornerRadius = dp(c, radius).toFloat() }
    fun cardBg(c: Context): GradientDrawable = if (Soft.on) Soft.raised(dp(c, k!!.radius).toFloat(), 5f) else k?.let { GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(it.card1, it.card2)).apply { cornerRadius = dp(c, it.radius).toFloat(); setStroke(dp(c, it.sw), it.stroke) } } ?: GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
        if (dark) intArrayOf(0x22FFFFFF, 0x0DFFFFFF) else intArrayOf(0xE6FFFFFF.toInt(), 0xB3FFFFFF.toInt())).apply { cornerRadius = dp(c, 26).toFloat(); setStroke(dp(c, 1), if (dark) 0x2EFFFFFF else 0x14000000) }
    fun roundBg(c: Context, fill: Int, radius: Int = 18, stroke: Int = this.stroke): GradientDrawable = if (Soft.on && (fill == track || fill == card)) Soft.recessed(rad(c, radius)) else GradientDrawable().apply { setColor(fill); cornerRadius = rad(c, radius); setStroke(dp(c, 1), stroke) }
    /** a small box that shows something, and is not pressed */
    fun holdBg(c: Context, radius: Int): GradientDrawable = if (Soft.on) Soft.recessed(rad(c, radius), 3f) else glass(c, radius)
    /** something that can be chosen or pressed, but is not chosen now */
    fun choiceBg(c: Context, radius: Int): GradientDrawable = if (Soft.on) Soft.raised(rad(c, radius)) else roundBg(c, track, radius, 0)
    fun card(c: Context): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL; background = cardBg(c)
        val p = dp(c, 18); setPadding(p, p, p, p); elevation = k?.let { dp(c, it.shadow).toFloat() } ?: if (dark) 0f else dp(c, 2).toFloat(); outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, dp(c, 14)) }
    }
    fun label(c: Context, s: String, size: Float = 15f, color: Int = text, bold: Boolean = false): TextView = TextView(c).apply {
        text = s; textSize = size; setTextColor(color); typeface = Soft.face(if (bold) "SemiBold" else "Regular") ?: if (bold) Typeface.create("sans-serif-medium", Typeface.BOLD) else Typeface.create("sans-serif", Typeface.NORMAL)
        includeFontPadding = false
    }
    fun title(c: Context, s: String) = label(c, s, 17f, text, true).apply { typeface = head; letterSpacing = -0.01f; setPadding(0, 0, 0, dp(c, 12)) }
    fun button(c: Context, s: String, primary: Boolean = true, onClick: () -> Unit): TextView = TextView(c).apply {
        text = s; textSize = 14f; gravity = Gravity.CENTER; typeface = Soft.face("SemiBold") ?: Typeface.create("sans-serif-medium", Typeface.BOLD)
        setTextColor(if (primary) onFill else Ui.text)
        background = if (primary) fillBg(c, k?.btn ?: 18)
                     else glass(c, k?.btn ?: 16, k?.track ?: if (dark) 0x30FFFFFF else 0x22000000)
        val h = dp(c, 18); val v = dp(c, 12); setPadding(h, v, h, v); setOnClickListener { onClick() }; pressable(this)
        if (primary) { elevation = dp(c, if (k == null) 3 else 0).toFloat(); stateListAnimator = null }
        layoutParams = LinearLayout.LayoutParams(-2, -2).apply { setMargins(0, 0, dp(c, 8), 0) }
    }
    fun chip(c: Context, s: String, on: Boolean, onClick: () -> Unit): TextView = TextView(c).apply {
        text = s; textSize = 13f; setTextColor(if (on) onFill else Ui.text); gravity = Gravity.CENTER; typeface = Soft.face("Medium") ?: Typeface.create("sans-serif-medium", Typeface.NORMAL)
        background = if (on) fillBg(c, k?.chip ?: 99) else glass(c, 99, k?.track ?: if (dark) 0x26FFFFFF else 0x18000000)
        val h = dp(c, 14); val v = dp(c, 8); setPadding(h, v, h, v); setOnClickListener { onClick() }; pressable(this); if (AppTheme.roomy) minHeight = dp(c, if (k == null) 40 else 44)
        layoutParams = LinearLayout.LayoutParams(-2, -2).apply { if (AppTheme.roomy) setMargins(0, 0, dp(c, 8), dp(c, 8)) else setMargins(0, dp(c, 3), dp(c, 8), dp(c, 6)) }
    }
    fun row(c: Context, k: String, v: String): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(c, 7), 0, dp(c, 7))
        addView(label(c, k, 14f, muted).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        addView(label(c, v, 14f, text).apply { gravity = Gravity.END; layoutParams = LinearLayout.LayoutParams(0, -2, 1.7f) })
    }
    fun bigNum(c: Context, s: String, size: Float = 30f, color: Int = text): TextView = TextView(c).apply {
        text = s; textSize = size; setTextColor(color); includeFontPadding = false; maxLines = 1
        typeface = Soft.face("Light") ?: if (android.os.Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL), 600, false) else Typeface.create("sans-serif-medium", Typeface.BOLD)
        letterSpacing = -0.03f; fontFeatureSettings = "tnum"
    }
    fun sp(c: Context, h: Int): View = View(c).apply { layoutParams = LinearLayout.LayoutParams(1, dp(c, h)) }
}

fun creditView(c: Context): View = vbox(c).apply {
    gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, Ui.dp(c, 18), 0, Ui.dp(c, 8))
    for ((s, sz, b) in listOf(Triple("Developed by Syed MD Shad", 12f, true), Triple("Shad.Linux@Gmail.Com", 11f, false), Triple("+8801756684429", 11f, false)))
        addView(Ui.label(c, s, sz, Ui.muted, b).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(c, 2), 0, 0); layoutParams = LinearLayout.LayoutParams(-1, -2) })
}

fun vbox(ctx: Context) = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
fun hbox(ctx: Context) = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
/** a row that wraps to the next line when the chips or buttons don't fit, so nothing is cut */
fun flow(ctx: Context) = FlowRow(ctx)
fun scroll(ctx: Context, v: View): ScrollView = ScrollView(ctx).apply {
    isFillViewport = false; overScrollMode = View.OVER_SCROLL_NEVER
    val p = Ui.dp(ctx, 14); setPadding(p, 4, p, Ui.dp(ctx, 40)); clipToPadding = false
    addView(v)
}
fun edit(ctx: Context, hint: String, text: String = ""): EditText = EditText(ctx).apply {
    this.hint = hint; setText(text); setTextColor(Ui.text); setHintTextColor(Ui.muted); textSize = 15f; setSingleLine(true)
    background = if (Soft.on) Ui.roundBg(ctx, Ui.track, 99) else Ui.roundBg(ctx, if (Ui.dark) 0x22FFFFFF else 0x14000000, 12); val p = Ui.dp(ctx, 12); val x = if (Soft.on) Ui.dp(ctx, 18) else p; setPadding(x, p, x, p)
    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, Ui.dp(ctx, 8)) }
}
fun thin(c: Context, s: String, size: Float = 12.5f, col: Int = Ui.text): TextView = Ui.label(c, s, size, col).apply { typeface = Soft.face("Regular") ?: Typeface.create("sans-serif-light", Typeface.NORMAL) }
fun field(c: Context, hint: String, text: String = "", number: Boolean = false): EditText = EditText(c).apply {
    this.hint = hint; setText(text); setTextColor(Ui.text); setHintTextColor(Ui.muted); textSize = 15f; background = Ui.roundBg(c, Ui.card, 14); val p = Ui.dp(c, 12); setPadding(p, p, p, p)
    if (number) inputType = android.text.InputType.TYPE_CLASS_NUMBER
    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, Ui.dp(c, 4), 0, Ui.dp(c, 6)) }
}
fun stamp(t: Long = System.currentTimeMillis()): String = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(t))
fun ago(t: Long): String = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH).format(Date(t))
fun dur(sec: Long): String = if (sec >= 3600) "%dh %02dm".format(sec / 3600, sec % 3600 / 60) else "%dm %02ds".format(sec / 60, sec % 60)
fun fmtBytes(b: Double) = if (b >= 1e9) "%.2f GB".format(b / 1e9) else if (b >= 1e6) "%.1f MB".format(b / 1e6) else "%.0f KB".format(b / 1e3)
fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")
/** the page a notification opens, for an app whose icon can be changed: the icon that made the notification may be off later */
var startClass: Class<*>? = null
fun launchIntent(ctx: Context): Intent = startClass?.let { Intent(ctx, it).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT) } ?: ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: Intent()
fun toolNotify(ctx: Context, ch: String, chName: String, id: Int, title: String, text: String, high: Boolean = false, intent: Intent? = null, icon: Int = AppTheme.noteIcon) {
    if (android.os.Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
    val nm = ctx.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel(ch, chName, if (high) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT))
    val pi = PendingIntent.getActivity(ctx, id, intent ?: launchIntent(ctx), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    nm.notify(id, NotificationCompat.Builder(ctx, ch).setSmallIcon(icon).setContentTitle(title).setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(pi).setAutoCancel(true).build())
}

/** Opens Android's file / folder picker and hands back what was chosen. */
object Pick {
    private var files: ((List<Uri>) -> Unit)? = null
    private var tree: ((Uri) -> Unit)? = null
    fun files(a: Host, mime: String = "*/*", multi: Boolean = true, done: (List<Uri>) -> Unit) {
        files = done
        @Suppress("DEPRECATION") a.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multi), 901)
    }
    fun folder(a: Host, done: (Uri) -> Unit) { tree = done; @Suppress("DEPRECATION") a.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), 902) }
    fun handle(a: Activity, code: Int, res: Int, data: Intent?) {
        if (res != Activity.RESULT_OK || data == null) return
        if (code == 901) { val out = ArrayList<Uri>(); data.clipData?.let { c -> for (i in 0 until c.itemCount) out += c.getItemAt(i).uri }; if (out.isEmpty()) data.data?.let { out += it }; files?.invoke(out); files = null }
        if (code == 902) { val u = data.data ?: return; try { a.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }; tree?.invoke(u); tree = null }
    }
    fun name(ctx: Context, u: Uri): String = try { ctx.contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } } catch (_: Exception) { null } ?: (u.lastPathSegment?.substringAfterLast('/') ?: "file")
    fun size(ctx: Context, u: Uri): Long = try { ctx.contentResolver.query(u, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else -1L } } catch (_: Exception) { -1L } ?: -1L
}

/** Lays children out left to right and starts a new line when the next one doesn't fit. */
class FlowRow(c: Context) : android.view.ViewGroup(c) {
    override fun generateDefaultLayoutParams() = MarginLayoutParams(-2, -2)
    override fun generateLayoutParams(attrs: android.util.AttributeSet?) = MarginLayoutParams(context, attrs)
    override fun generateLayoutParams(p: LayoutParams?): LayoutParams = if (p is MarginLayoutParams) MarginLayoutParams(p) else MarginLayoutParams(p)
    override fun checkLayoutParams(p: LayoutParams?) = p is MarginLayoutParams
    override fun onMeasure(wm: Int, hm: Int) {
        val maxW = MeasureSpec.getSize(wm) - paddingLeft - paddingRight
        var x = 0; var y = 0; var lineH = 0; var used = 0
        for (i in 0 until childCount) { val ch = getChildAt(i); if (ch.visibility == GONE) continue
            measureChildWithMargins(ch, MeasureSpec.makeMeasureSpec(maxW, MeasureSpec.AT_MOST), 0, hm, 0)
            val lp = ch.layoutParams as MarginLayoutParams; val w = ch.measuredWidth + lp.leftMargin + lp.rightMargin; val h = ch.measuredHeight + lp.topMargin + lp.bottomMargin
            if (x > 0 && x + w - lp.rightMargin > maxW) { x = 0; y += lineH; lineH = 0 }
            x += w; lineH = maxOf(lineH, h); used = maxOf(used, x) }
        val width = if (MeasureSpec.getMode(wm) == MeasureSpec.EXACTLY) MeasureSpec.getSize(wm) else used + paddingLeft + paddingRight
        setMeasuredDimension(width, y + lineH + paddingTop + paddingBottom)
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val maxW = r - l - paddingLeft - paddingRight
        var x = 0; var y = 0; var lineH = 0
        for (i in 0 until childCount) { val ch = getChildAt(i); if (ch.visibility == GONE) continue
            val lp = ch.layoutParams as MarginLayoutParams; val w = ch.measuredWidth + lp.leftMargin + lp.rightMargin; val h = ch.measuredHeight + lp.topMargin + lp.bottomMargin
            if (x > 0 && x + w - lp.rightMargin > maxW) { x = 0; y += lineH; lineH = 0 }
            ch.layout(paddingLeft + x + lp.leftMargin, paddingTop + y + lp.topMargin, paddingLeft + x + lp.leftMargin + ch.measuredWidth, paddingTop + y + lp.topMargin + ch.measuredHeight)
            x += w; lineH = maxOf(lineH, h) }
    }
}

