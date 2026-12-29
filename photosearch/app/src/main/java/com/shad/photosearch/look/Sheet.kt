package com.shad.photosearch

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** A sheet from below, in the style of the app. */
class Sheet(val c: Activity, title: String, sub: String = "") {
    val d = Dialog(c); val box = vbox(c)
    init { d.requestWindowFeature(Window.FEATURE_NO_TITLE); val r = Ui.dp(c, 30).toFloat(); val p = Ui.dp(c, 20)
        val all = vbox(c).apply { background = GradientDrawable().apply { setColor(AppTheme.look?.let { Look.over(it.card1, it.bg1) } ?: Ui.bg1); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }; setPadding(p, Ui.dp(c, 12), p, 0) }
        all.addView(View(c).apply { background = Ui.roundBg(c, Ui.track, 99, 0); layoutParams = LinearLayout.LayoutParams(Ui.dp(c, 40), Ui.dp(c, 4)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = Ui.dp(c, 16) } })
        if (title.isNotEmpty()) all.addView(Ui.label(c, title, 19f, Ui.text, true).apply { typeface = Ui.head; setPadding(0, 0, 0, Ui.dp(c, if (sub.isEmpty()) 12 else 6)) })
        if (sub.isNotEmpty()) all.addView(Ui.label(c, sub, 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(c, 14)) })
        val s = object : Roll(c) { override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, MeasureSpec.makeMeasureSpec((resources.displayMetrics.heightPixels * 0.68f).toInt(), MeasureSpec.AT_MOST)) }; s.overScrollMode = View.OVER_SCROLL_NEVER; s.addView(box); all.addView(s)
        if (Soft.on) { all.clipToPadding = false; s.clipToPadding = false; s.setPadding(p, 0, p, 0); s.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(-p, 0, -p, 0) } }   // as wide as the sheet, so the shadows have room
        d.setContentView(all); d.window!!.apply { setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)); setLayout(-1, -2); setGravity(Gravity.BOTTOM); setWindowAnimations(android.R.style.Animation_InputMethod); setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE); setDimAmount(0.45f)
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(this, false) }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(all) { v, i -> val t = androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.ime(); v.setPadding(p, Ui.dp(c, 12), p, i.getInsets(t).bottom + Ui.dp(c, 16)); i } }
    fun row(icon: String, text: String, sub: String = "", col: Int = Ui.text, act: () -> Unit) { Boxy.into(box, Boxy.box(c, icon, text, sub, if (col == Ui.text) Boxy.ink(icon) else col) { close(); act() }) }
    /** a headline and its boxes, four in a row, all in one colour */
    fun part(name: String, col: Int, vararg l: Triple<String, String, () -> Unit>) = part(name, col, l.map { (icon, text, act) -> Do(icon, text, "", act) })
    class Do(val icon: String, val text: String, val sub: String = "", val act: () -> Unit)
    fun part(name: String, col: Int, l: List<Do>) { box.addView(partHead(c, name)); box.addView(Boxy.grid(c, l.map { x -> Boxy.box(c, x.icon, x.text, x.sub, col) { did(); close(); x.act() } }, 4)) }
    /** told just before a box of a group closes the sheet */
    var did: () -> Unit = {}
    /** [bad]: something goes away, so the owner is always asked a second time; there the two buttons have changed places */
    fun buttons(yes: String, bad: Boolean = false, no: String = "Cancel", act: () -> Boolean) { if (!bad) { pair(yes, false, no, false, act); return }; pair(yes, true, no, false) { Sheet(c, "Are you sure?", what).apply { pair(yes, true, no, true, act) }.show(); true } }
    private val what = title
    private fun pair(yes: String, bad: Boolean, no: String, turned: Boolean, act: () -> Boolean) { box.addView(LinearLayout(c).apply { setPadding(0, Ui.dp(c, 8), 0, 0); addView(Ui.button(c, no, false) { close() }.apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(c, 10) } })
        addView(Ui.button(c, yes) { if (act()) close() }.apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f); if (bad) { background = Ui.badBg(c); setTextColor(Color.WHITE) } }); if (turned) { val x = getChildAt(0); removeView(x); addView(x); (getChildAt(0).layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(c, 10); (x.layoutParams as LinearLayout.LayoutParams).marginEnd = 0 } }) }
    fun show(): Sheet { if (!c.isFinishing && !c.isDestroyed) d.show(); return this }
    fun close() { try { d.dismiss() } catch (_: Exception) { } }
}

/** the headline of a group of boxes */
fun partHead(a: Context, name: String) = Ui.label(a, name, 16.5f, Ui.text, true).apply { typeface = Ui.head; setPadding(Ui.dp(a, 6), Ui.dp(a, 8), 0, 0) }

fun n(k: Int, one: String = "item", many: String = one + "s") = "$k " + if (k == 1) one else many

/** asked twice, like every delete */
fun askDelete(a: Activity, title: String, sub: String = "", yes: String = "Delete", act: () -> Unit) = Sheet(a, title, sub).apply { buttons(yes, true) { act(); true } }.show()

/** a rounded picture of a fixed size */
fun cover(c: Context, m: Media?, dp: Int, radius: Int = 14): ImageView = ImageView(c).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(c, dp), Ui.dp(c, dp)).apply { marginEnd = Ui.dp(c, 12) }; rounded(this, radius); show(m) }

fun rounded(v: View, radius: Int) { val r = Ui.dp(v.context, radius).toFloat(); v.clipToOutline = true; v.outlineProvider = object : android.view.ViewOutlineProvider() { override fun getOutline(x: View, o: android.graphics.Outline) = o.setRoundRect(0, 0, x.width, x.height, r) } }

fun optRow(a: Context, title: String, sub: String, end: View? = null): View = hbox(a).apply { minimumHeight = Ui.dp(a, 54); setPadding(0, Ui.dp(a, 7), 0, Ui.dp(a, 7)); addView(vbox(a).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(a, 10) }; addView(Ui.label(a, title, 15f, Ui.text)); if (sub.isNotEmpty()) addView(Ui.label(a, sub, 12f, Ui.muted).apply { setLineSpacing(0f, 1.12f); setPadding(0, Ui.dp(a, 4), 0, 0) }) }); if (end != null) addView(end) }

fun linkRow(a: Context, icon: String, title: String, sub: String, act: () -> Unit): View = hbox(a).apply { minimumHeight = Ui.dp(a, 56); setPadding(0, Ui.dp(a, 7), 0, Ui.dp(a, 7)); isFocusable = true; Ui.pressable(this); setOnClickListener { act() }; addView(iconTile(a, icon, Ui.accent, 40)); addView(vbox(a).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f); addView(Ui.label(a, title, 15f, Ui.text, true)); if (sub.isNotEmpty()) addView(Ui.label(a, sub, 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 4), 0, 0) }) }); addView(Ui.label(a, "›", 22f, Ui.muted).apply { setPadding(Ui.dp(a, 8), 0, 0, 0) }) }
