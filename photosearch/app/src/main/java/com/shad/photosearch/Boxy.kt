package com.shad.photosearch

import android.content.Context
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/**
 * The box style: a raised box with a coloured line icon, its name under it, three in a row. Every page and sheet that offers things to open
 * or choose is made of these. Settings, Appearance, "Box style" turns it off; then the wide cards and rows from before 1.9 come back.
 */
object Boxy {
    const val KEY = "box_style"
    val on get() = Opt.bool(KEY, true)
    const val SIZE = 64; const val ICON = 30; const val ROUND = 20
    /** each kind of icon always has the same colour, one of the four of the style, or grey for papers */
    fun ink(icon: String): Int { val l = AppTheme.look ?: return Ui.accent; return when (icon) {
        "doc", "words", "clone", "gear", "dots", "app", "info", "close", "keyboard", "list" -> l.muted
        "image", "wall", "download", "upload", "send", "share", "hotspot", "search", "cloud", "phone", "people", "restore", "screen", "home", "next" -> l.c2
        "audio", "noiseclean", "code", "broom", "check", "select", "mac", "queue", "plus", "unlock", "noise" -> l.c3
        "apps", "bolt", "squeeze", "cut", "lock", "sort", "calendar", "moon", "sliders", "rotate", "wand" -> l.c4
        else -> l.accent } }
    /** [chosen]: pressed in, as the open page in a bar. The name may take three lines; nothing of it is cut. */
    fun box(a: Context, icon: String, name: String, sub: String = "", col: Int = ink(icon), chosen: Boolean = false, act: () -> Unit): LinearLayout = vbox(a).apply { gravity = Gravity.CENTER_HORIZONTAL; clipChildren = false; val q = Ui.dp(a, 4); setPadding(q, 0, q, Ui.dp(a, 14))
        val face = FrameLayout(a).apply { background = if (!chosen) Ui.glass(a, ROUND) else if (Soft.on) Soft.recessed(Ui.dp(a, ROUND).toFloat(), 4f) else Ui.fillBg(a, minOf(ROUND, AppTheme.look?.radius ?: ROUND)); addView(IconView(a, icon, if (!chosen) col else if (Soft.on) Ui.accent else Ui.onFill, ICON), FrameLayout.LayoutParams(Ui.dp(a, ICON), Ui.dp(a, ICON), Gravity.CENTER)) }
        addView(face, LinearLayout.LayoutParams(Ui.dp(a, SIZE), Ui.dp(a, SIZE)))
        addView(Ui.label(a, name, 12f, if (chosen) Ui.accent else Ui.text, chosen).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 6), 0, 0); maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(-1, -2))
        addView(Ui.label(a, sub, 11f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 3), 0, 0); visibility = if (sub.isEmpty()) View.GONE else View.VISIBLE }, LinearLayout.LayoutParams(-1, -2))
        isFocusable = true; isSelected = chosen; contentDescription = "$name $sub".trim() + if (chosen) ", chosen" else ""; setOnClickListener { act() }; feel(this, face) }
    /** the small grey line of a box */
    fun sub(v: View) = (v as LinearLayout).getChildAt(2) as TextView
    /** only the box answers the finger, not the empty place around it */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun feel(cell: View, face: View) = cell.setOnTouchListener { _, e -> if (Soft.lens) Lens.touch(face, e) else when (e.actionMasked) {
        MotionEvent.ACTION_DOWN -> face.animate().scaleX(0.94f).scaleY(0.94f).setDuration(90).start()
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> face.animate().scaleX(1f).scaleY(1f).setDuration(160).start() }; false }
    fun grid(a: Context, l: List<View>) = BoxGrid(a).apply { for (v in l) add(v) }
    /** adds a box to the grid at the end of [p], or begins a new one there */
    fun into(p: LinearLayout, v: View) { val g = p.getChildAt(p.childCount - 1) as? BoxGrid ?: BoxGrid(p.context).also { p.addView(it) }; g.add(v) }
}

/** boxes in rows of three; a short last row begins at the left */
class BoxGrid(c: Context) : LinearLayout(c) { private var n = 0
    init { orientation = VERTICAL; clipChildren = false; clipToPadding = false; setPadding(0, Ui.dp(c, 10), 0, 0); layoutParams = LayoutParams(-1, -2) }
    fun add(v: View) { if (n++ % 3 == 0) addView(LinearLayout(context).apply { weightSum = 3f; clipChildren = false }, LayoutParams(-1, -2)); (getChildAt(childCount - 1) as LinearLayout).addView(v, LayoutParams(0, -2, 1f)) }
}
