package com.shad.syed.core

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

interface Screen { val view: View; fun start() {}; fun stop() {}; fun onBack(): Boolean = false }

/** One window: a header (back, title, settings) and the page below it. Each app gives its own Home page. */
abstract class Host : AppCompatActivity() {
    abstract val appTitle: String
    abstract fun home(): Screen
    open fun settingsExtra(box: LinearLayout) {}
    /** a bar over the bottom of every page, how high it is, and how much of the phone's own bar lies under it (the main tabs, on Steps) */
    open fun bar(): View? = null
    open fun barHeight(): Int = 0
    open fun barUnder(px: Int) {}
    /** the first page is a main tab: no arrow back */
    open val main = false
    /** the button at the right end of the title: "gear" for settings, another icon, or null */
    open val right: String? = "gear"
    open fun rightTap() = openSettings()

    private lateinit var frame: FrameLayout
    private lateinit var titleView: android.widget.TextView
    private lateinit var backBtn: View
    private lateinit var gearBtn: View
    private val stack = ArrayList<Pair<String, Screen>>()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b); Api.init(this); Ui.init(this)
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(if (Ui.dark) androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES else androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply { isAppearanceLightStatusBars = !Ui.dark; isAppearanceLightNavigationBars = !Ui.dark }
        val root = vbox(this).apply { background = Ui.background() }
        val head = hbox(this).apply { val p = Ui.dp(this@Host, 18); setPadding(p, Ui.dp(this@Host, 10), Ui.dp(this@Host, 18), Ui.dp(this@Host, 12)) }
        backBtn = IconBtn(this, "back") { onBackPressedDispatcher.onBackPressed() }.apply { visibility = View.GONE; (layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this@Host, 12) }
        titleView = Ui.label(this, appTitle, 23f, Ui.text, true).apply { typeface = Ui.head; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        gearBtn = IconBtn(this, right ?: "gear") { rightTap() }
        head.addView(backBtn); head.addView(titleView); head.addView(gearBtn)
        frame = FrameLayout(this)
        root.addView(head); root.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))
        val low = bar(); val all = FrameLayout(this).apply { addView(root, FrameLayout.LayoutParams(-1, -1)); if (low != null) addView(low, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)) }
        ViewCompat.setOnApplyWindowInsetsListener(all) { _, ins ->
            val s = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()); val ime = ins.getInsets(WindowInsetsCompat.Type.ime())
            if (low == null) root.setPadding(s.left, s.top, s.right, maxOf(s.bottom, ime.bottom))
            else { val typing = ime.bottom > s.bottom; root.setPadding(s.left, s.top, s.right, if (typing) ime.bottom else 0); low.visibility = if (typing) View.GONE else View.VISIBLE; barUnder(s.bottom); room() }
            WindowInsetsCompat.CONSUMED }
        setContentView(all)
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val top = stack.lastOrNull()?.second
                if (top?.onBack() == true) return
                if (stack.size > 1) pop() else leave()
            }
        })
        push(appTitle, home())
        handleIntent(intent)
    }
    /** the settings button shows that something waits behind it */
    fun rightSignal(on: Boolean) { (gearBtn as? IconBtn)?.news = on }
    /** out of this tool, back to the map */
    open fun leave() = finish()
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); handleIntent(i) }
    open fun handleIntent(i: Intent?) {}

    fun push(title: String, s: Screen) {
        stack.lastOrNull()?.second?.stop(); stack += title to s; show()
    }
    /** back to the first page */
    fun popAll() { while (stack.size > 1) stack.removeAt(stack.size - 1).second.stop(); show() }
    fun pop() { leaving(); stack.removeLastOrNull()?.second?.stop(); show(); left() }
    /** just before and just after the top page is closed: an app can animate between the two */
    open fun leaving() {}
    open fun left() {}
    /** the end of a page can be pulled up over the bar */
    private fun room() { val h = barHeight(); if (h > 0) (stack.lastOrNull()?.second?.view as? android.widget.ScrollView)?.let { it.setPadding(it.paddingLeft, it.paddingTop, it.paddingRight, h + Ui.dp(this, 10)) } }
    private fun show() {
        room(); val (t, s) = stack.last()
        frame.removeAllViews(); (s.view.parent as? android.view.ViewGroup)?.removeView(s.view); frame.addView(s.view)
        titleView.text = t; backBtn.visibility = if (main && stack.size < 2) View.GONE else View.VISIBLE
        gearBtn.visibility = if (stack.size > 1 || right == null) View.GONE else View.VISIBLE
        s.start()
    }
    /** the page that is open now */
    val page: Screen? get() = stack.lastOrNull()?.second
    /** the same as push */
    fun open(title: String, s: Screen) = push(title, s)
    fun openSettings() { push("Settings", SettingsScreen(this)) }
    fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    override fun onResume() { super.onResume(); if (stack.isNotEmpty()) stack.last().second.start() }
    override fun onPause() { super.onPause(); stack.lastOrNull()?.second?.stop() }
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(code: Int, res: Int, data: Intent?) { @Suppress("DEPRECATION") super.onActivityResult(code, res, data); Pick.handle(this, code, res, data) }
}

/** Settings of a tool: what the tool puts there, and who made it. The update of the app is in the map's More tab. */
class SettingsScreen(private val a: Host) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box)
    private val extra = vbox(a)
    init { box.addView(extra); box.addView(creditView(a)) }
    override fun start() { extra.removeAllViews(); a.settingsExtra(extra) }
}

/** a round button with one of the drawn icons */
class IconBtn(c: Context, private val kind: String, onClick: () -> Unit) : View(c) {
    init { val s = Ui.dp(c, 42); layoutParams = LinearLayout.LayoutParams(s, s).apply { gravity = Gravity.CENTER_VERTICAL }; background = Ui.glass(c, 99, Ui.card); setOnClickListener { onClick() }; Ui.pressable(this)
        contentDescription = when (kind) { "gear" -> "Settings"; "back" -> "Back"; else -> kind.replaceFirstChar { it.uppercase() } } }
    /** a colour goes up and down in the button. Only while it is seen: a page that is away or a dark screen draws nothing */
    var news = false; set(v) { if (v != field) { field = v; contentDescription = if (v) "Settings, an update is out" else "Settings"; invalidate() } }
    private val round = android.graphics.Path(); private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private fun icon(c: Canvas, col: Int) { val d = resources.displayMetrics.density; Ico.draw(c, if (kind == "gear") "sliders" else kind, width / 2f, height / 2f, 8.5f * d, col, 1.9f * d) }
    override fun onDraw(c: Canvas) { icon(c, Ui.text); if (!news) return; val w = width.toFloat(); val h = height.toFloat(); val moves = android.animation.ValueAnimator.areAnimatorsEnabled()
        val t = android.os.SystemClock.uptimeMillis() % 3600 / 3600.0; val v = if (moves) (0.5 - 0.5 * Math.cos(t * 2 * Math.PI)).toFloat() * 1.12f - 0.04f else 0.55f
        round.rewind(); round.addCircle(w / 2, h / 2, w / 2, android.graphics.Path.Direction.CW); c.save(); c.clipPath(round); val y = h * (1 - v); val wave = android.graphics.Path(); wave.moveTo(0f, h); var x = 0f
        while (x <= w) { wave.lineTo(x, y + Math.sin(x / w * 2 * Math.PI + t * 4 * Math.PI).toFloat() * h * 0.03f); x += w / 24 }; wave.lineTo(w, h); wave.close(); paint.color = Ui.fill1; c.drawPath(wave, paint); c.clipPath(wave); icon(c, Ui.onFill); c.restore()
        if (moves && isShown) postInvalidateDelayed(40) }
}
