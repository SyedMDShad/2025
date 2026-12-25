package com.shad.syed.core

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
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
        val head = hbox(this).apply { val p = Ui.dp(this@Host, 16); setPadding(p, Ui.dp(this@Host, 10), Ui.dp(this@Host, 10), Ui.dp(this@Host, 10)) }
        backBtn = IconBtn(this, "back") { onBackPressedDispatcher.onBackPressed() }.apply { visibility = View.GONE; (layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this@Host, 12) }
        titleView = Ui.label(this, appTitle, 22f, Ui.text, true).apply { typeface = Ui.head; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        gearBtn = IconBtn(this, "gear") { openSettings() }
        head.addView(backBtn); head.addView(titleView); head.addView(gearBtn)
        frame = FrameLayout(this)
        root.addView(head); root.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, ins ->
            val s = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()); val ime = ins.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(s.left, s.top, s.right, maxOf(s.bottom, ime.bottom)); WindowInsetsCompat.CONSUMED }
        setContentView(root)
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
    private fun show() {
        val (t, s) = stack.last()
        frame.removeAllViews(); (s.view.parent as? android.view.ViewGroup)?.removeView(s.view); frame.addView(s.view)
        titleView.text = t; backBtn.visibility = View.VISIBLE
        gearBtn.visibility = if (stack.size > 1) View.GONE else View.VISIBLE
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

/** small round icon button drawn in code (no image files) */
class IconBtn(c: Context, private val kind: String, onClick: () -> Unit) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    init { val s = Ui.dp(c, if (AppTheme.look == null) 40 else 44); layoutParams = LinearLayout.LayoutParams(s, s).apply { gravity = Gravity.CENTER_VERTICAL }; background = Ui.glass(c, 99, Ui.card); setOnClickListener { onClick() }; Ui.pressable(this)
        contentDescription = if (kind == "gear") "Settings" else "Back" }
    override fun onDraw(c: Canvas) {
        val s = width / 24f; c.save(); c.scale(s, s); p.color = Ui.text; p.strokeWidth = 1.7f
        if (kind == "gear" && AppTheme.look != null) { p.style = Paint.Style.STROKE   // three sliders
            for ((y, x) in listOf(6.5f to 15.5f, 12f to 8.5f, 17.5f to 14f)) { c.drawLine(4f, y, x - 2f, y, p); c.drawLine(x + 2f, y, 20f, y, p); c.drawLine(x, y - 2.3f, x, y + 2.3f, p) } }
        else if (kind == "gear") { c.drawCircle(12f, 12f, 3f, p); c.drawCircle(12f, 12f, 6.3f, p)
            for (k in 0 until 8) { val an = Math.toRadians(k * 45.0); c.drawLine((12 + 6.3 * Math.cos(an)).toFloat(), (12 + 6.3 * Math.sin(an)).toFloat(), (12 + 8.3 * Math.cos(an)).toFloat(), (12 + 8.3 * Math.sin(an)).toFloat(), p) } }
        else { val pa = Path(); pa.moveTo(14f, 6.5f); pa.lineTo(8.5f, 12f); pa.lineTo(14f, 17.5f); c.drawPath(pa, p) }
        c.restore()
    }
}
