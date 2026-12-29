package com.shad.photosearch

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** The small parts of the dark editors, for photos and videos alike. */
object Dark {
    val ACC = 0xFFB7F34D.toInt(); val BOX = 0xFF26282C.toInt(); val INK = 0xFF15210A.toInt()
    fun strip(p: LinearLayout, at: Int = -1, fill: (LinearLayout) -> Unit) { val c = p.context; val row = hbox(c).apply { val q = Ui.dp(c, 14); setPadding(q, 0, q, Ui.dp(c, 8)) }; fill(row); val s = HorizontalScrollView(c).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; addView(row) }; p.addView(s); if (at >= 0) s.post { row.getChildAt(at)?.let { s.scrollTo(it.left - s.width / 2 + it.width / 2, 0) } } }
    fun chip(c: Context, s: String, on: Boolean, f: () -> Unit): TextView = Ui.label(c, s, 13.5f, if (on) INK else Color.WHITE, true).apply { background = Ui.roundBg(c, if (on) ACC else BOX, 99, 0); val h = Ui.dp(c, 15); val v = Ui.dp(c, 11); setPadding(h, v, h, v); layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = Ui.dp(c, 8) }; Ui.pressable(this); setOnClickListener { f() } }
    fun dot(c: Context, col: Int, on: Boolean, about: String, f: () -> Unit) = View(c).apply { val s = Ui.dp(c, 36); layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = Ui.dp(c, 10) }; background = Ui.roundBg(c, col, 99, 0).apply { setStroke(Ui.dp(c, if (on) 3 else 1), if (on) ACC else 0x55FFFFFF) }; contentDescription = about; isFocusable = true; Ui.pressable(this); setOnClickListener { f() } }
    fun tool(c: Context, icon: String, name: String, on: Boolean = false, f: () -> Unit) = vbox(c).apply { gravity = Gravity.CENTER; val col = if (on) ACC else Color.WHITE; addView(IconView(c, icon, col, 21), LinearLayout.LayoutParams(Ui.dp(c, 21), Ui.dp(c, 21))); addView(Ui.label(c, name, 11f, col).apply { gravity = Gravity.CENTER; maxLines = 1; setPadding(0, Ui.dp(c, 6), 0, 0) }); layoutParams = LinearLayout.LayoutParams(Ui.dp(c, 70), Ui.dp(c, 58)); isFocusable = true; contentDescription = name; Ui.pressable(this); setOnClickListener { f() } }
}
