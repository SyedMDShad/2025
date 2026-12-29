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
    override fun onDraw(c: Canvas) { val d = resources.displayMetrics.density; Ico.draw(c, if (kind == "gear") "sliders" else kind, width / 2f, height / 2f, 8.5f * d, Ui.text, 1.9f * d) }
}
