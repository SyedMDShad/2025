package com.shad.syed.core

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

interface Screen { val view: View; fun start() {}; fun stop() {}; fun onBack(): Boolean = false; /** buttons at the right of the headline */ fun head(box: LinearLayout) {} ; val title: String get() = ""; /** a name by which the page can be opened again, or nothing */ val tag: String get() = ""
    /** a bigger title; [headPaint]: the colour behind the title row and the phone's own bar above it, 0 = none */
    val bigHead: Boolean get() = false; val headPaint: Int get() = 0 }

/** One window: a headline with buttons, and a stack of pages below it. */
abstract class Host : AppCompatActivity() {
    protected lateinit var root: FrameLayout; private lateinit var column: LinearLayout
    protected lateinit var frame: FrameLayout; private lateinit var titleView: TextView; private lateinit var subView: TextView; private lateinit var backBtn: View; private lateinit var actions: LinearLayout
    protected val stack = ArrayList<Pair<String, Screen>>()
    var bottomInset = 0; private set
    abstract fun home(): Screen
    open fun changed() {}
    open fun insets() {}

    private var waiting: ((ActivityResult) -> Unit)? = null
    private val ask = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> val w = waiting; waiting = null; w?.invoke(r) }
    private var granted: (() -> Unit)? = null
    private val perms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { val g = granted; granted = null; g?.invoke() }
    fun ask(i: android.content.Intent, then: (ActivityResult) -> Unit) { waiting = then; try { ask.launch(i) } catch (_: Exception) { waiting = null; toast("The phone could not open that") } }
    private var sent: ((ActivityResult) -> Unit)? = null
    private val sender = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r -> val w = sent; sent = null; w?.invoke(r) }
    fun askSender(i: android.content.IntentSender, then: (ActivityResult) -> Unit) { sent = then; try { sender.launch(androidx.activity.result.IntentSenderRequest.Builder(i).build()) } catch (_: Exception) { sent = null; toast("The phone could not open that") } }
    fun askPerms(vararg p: String, then: () -> Unit) { granted = then; perms.launch(arrayOf(*p)) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(null); Api.init(this); Ui.init(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply { isAppearanceLightStatusBars = !Ui.dark; isAppearanceLightNavigationBars = !Ui.dark }
        root = FrameLayout(this).apply { background = Ui.background() }
        column = vbox(this); val head = hbox(this).apply { val p = Ui.dp(this@Host, 16); setPadding(p, Ui.dp(this@Host, 8), Ui.dp(this@Host, 10), Ui.dp(this@Host, 8)); minimumHeight = Ui.dp(this@Host, 60) }
        backBtn = IconBtn(this, "back", "Back") { onBackPressedDispatcher.onBackPressed() }.apply { visibility = View.GONE; (layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this@Host, 12) }
        titleView = Ui.label(this, "", 24f, Ui.text, true).apply { typeface = Ui.head; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        subView = Ui.label(this, "", 12.5f, Ui.muted).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, Ui.dp(this@Host, 4), 0, 0); visibility = View.GONE }
        actions = hbox(this)
        head.addView(backBtn); head.addView(vbox(this).apply { addView(titleView); addView(subView) }, LinearLayout.LayoutParams(0, -2, 1f)); head.addView(actions)
        frame = FrameLayout(this); column.addView(head); column.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f)); root.addView(column, FrameLayout.LayoutParams(-1, -1))
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, ins ->
            val s = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()); val ime = ins.getInsets(WindowInsetsCompat.Type.ime())
            column.setPadding(s.left, s.top, s.right, if (ime.bottom > s.bottom) ime.bottom else 0); if (bottomInset != s.bottom) { bottomInset = s.bottom; lowAgain(column) }; insets(); WindowInsetsCompat.CONSUMED }
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { val top = stack.lastOrNull()?.second; if (top?.onBack() == true) return; if (stack.size > 1) pop() else leave() } })
        open("", home())
    }
    /** back on the first page */
    open fun leave() { finish() }
    fun open(title: String, s: Screen) { stack.lastOrNull()?.second?.stop(); stack += title to s; show(true) }
    fun pop() { if (stack.size < 2) return; stack.removeAt(stack.size - 1).second.stop(); show(false) }
    fun popTo(n: Int) { while (stack.size > n) stack.removeAt(stack.size - 1).second.stop(); show(false) }
    private fun show(deeper: Boolean) {
        val (_, s) = stack.last(); hideKeys()
        frame.removeAllViews(); (s.view.parent as? android.view.ViewGroup)?.removeView(s.view); frame.addView(s.view, FrameLayout.LayoutParams(-1, -1))
        if (stack.size > 1 || !deeper) s.view.apply { animate().cancel(); alpha = 0f; translationY = Ui.dp(context, if (deeper) 22 else -10).toFloat(); animate().alpha(1f).translationY(0f).setDuration(210).setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start() }
        headline(); changed(); s.start()
    }
    /** writes the headline again, for example when the count of a page changed */
    fun headline(title: String? = null, sub: String? = null) {
        val (t, s) = stack.last(); titleView.text = title ?: t.ifEmpty { s.title }; subView.text = sub ?: ""; subView.visibility = if (sub.isNullOrEmpty()) View.GONE else View.VISIBLE
        val ink = if (s.headPaint != 0) Ui.onFill else Ui.text; titleView.setTextColor(ink); titleView.textSize = if (s.bigHead) 28f else 24f; subView.setTextColor(if (s.headPaint != 0) ink else Ui.muted)
        if (s.headPaint != painted) { painted = s.headPaint; column.background = if (painted == 0) null else HeadPaint(painted) { frame.top }; WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = painted == 0 && !Ui.dark }
        backBtn.visibility = if (stack.size > 1) View.VISIBLE else View.GONE; actions.removeAllViews(); s.head(actions)
    }
    private var painted = 0
    val page: Screen? get() = stack.lastOrNull()?.second
    val depth get() = stack.size
    fun hideKeys() { getSystemService(android.view.inputmethod.InputMethodManager::class.java).hideSoftInputFromWindow(window.decorView.windowToken, 0); currentFocus?.clearFocus() }
    fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    override fun onResume() { super.onResume(); stack.lastOrNull()?.second?.start() }
    override fun onPause() { super.onPause(); stack.lastOrNull()?.second?.stop() }
}

/** a colour from the top edge of the window down to where the page begins */
private class HeadPaint(col: Int, private val end: () -> Int) : android.graphics.drawable.Drawable() { private val p = Paint().apply { color = col }
    override fun draw(c: Canvas) { c.drawRect(0f, 0f, bounds.width().toFloat(), end().toFloat(), p) }
    override fun setAlpha(a: Int) {}; override fun setColorFilter(f: android.graphics.ColorFilter?) {}; @Deprecated("x") override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT }

/** small round icon button drawn in code (no image files) */
class IconBtn(c: Context, kind: String, about: String, tint: Int = Ui.text, onClick: () -> Unit) : FrameLayout(c) {
    val icon = IconView(c, kind, tint, 22)
    init { val s = Ui.dp(c, 44); layoutParams = LinearLayout.LayoutParams(s, s).apply { gravity = Gravity.CENTER_VERTICAL; marginStart = Ui.dp(c, 6) }; background = Ui.glass(c, 99, Ui.card); addView(icon, LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22), Gravity.CENTER))
        contentDescription = about; isFocusable = true; setOnClickListener { onClick() }; Ui.pressable(this) }
}

/** an icon with its name under it, so nobody has to guess what it does */
class NamedBtn(c: Context, kind: String, name: String, tint: Int = Ui.text, about: String = name, onClick: () -> Unit) : LinearLayout(c) {
    init { orientation = VERTICAL; gravity = Gravity.CENTER; minimumWidth = Ui.dp(c, 46); minimumHeight = Ui.dp(c, 48); val q = Ui.dp(c, 3); setPadding(q, 0, q, 0); addView(IconView(c, kind, tint, 22), LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22)))
        addView(Ui.label(c, name, 10.5f, tint, true).apply { gravity = Gravity.CENTER; maxLines = 1; setPadding(0, Ui.dp(c, 5), 0, 0) }, LayoutParams(-2, -2)); layoutParams = LayoutParams(-2, -2).apply { marginStart = Ui.dp(c, 3) }; contentDescription = about; isFocusable = true; setOnClickListener { onClick() }; Ui.pressable(this) }
}
