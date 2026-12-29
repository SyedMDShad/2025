package com.shad.photosearch

import android.content.Context
import android.graphics.Color
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** Colours, grading and curves: one page for the photo editor and the video studio. */
class ColourPanel(private val c: Context, private val now: () -> Edit, private val mark: () -> Unit, private val kept: () -> Unit, private val again: () -> Unit, private val changed: () -> Unit) {
    var part = 0; private var band = 0; private var bandWhat = 1; private var tone = 0; private var toneLight = 0; private var line = 0
    fun fill(p: LinearLayout) { val e = now()
        when (part) {
            0 -> { val i = band * 3 + bandWhat; p.addView(Dial(c, true, e.hsl[i], mark, { kept(); again() }) { x -> now().hsl[i] = x; changed() }); Dark.strip(p, band) { r -> for ((k, b) in Edit.BANDS.withIndex()) r.addView(Dark.dot(c, b.second.toInt(), k == band, b.first) { band = k; again() }) } }
            1 -> { val i = tone * 3; if (toneLight == 0) p.addView(HuePad(c, e.grade[i], e.grade[i + 1], mark, { kept(); again() }) { h, s -> now().grade[i] = h; now().grade[i + 1] = s; changed() }) else { val k = if (toneLight == 1) i + 2 else 9; p.addView(Dial(c, true, e.grade[k], mark, { kept(); again() }) { x -> now().grade[k] = x; changed() }) }
                Dark.strip(p) { r -> for ((k, n) in listOf("Shadows", "Middle", "Highlights").withIndex()) r.addView(Dark.chip(c, if ((1..2).any { e.grade[k * 3 + it] != 0f }) "$n •" else n, k == tone && toneLight < 2) { tone = k; if (toneLight == 2) toneLight = 0; again() }); r.addView(Dark.chip(c, if (toneLight == 1) "Set colour" else "Set light", false) { toneLight = if (toneLight == 1) 0 else 1; again() }); r.addView(Dark.chip(c, if (e.grade[9] != 0f) "Balance •" else "Balance", toneLight == 2) { toneLight = 2; again() }) } }
            else -> { p.addView(CurveView(c, e.curve[line], intArrayOf(Color.WHITE, 0xFFFF6961.toInt(), 0xFF5FE07A.toInt(), 0xFF6AA8FF.toInt())[line], mark, kept) { x -> now().curve[line] = x; changed() }, LinearLayout.LayoutParams(-1, Ui.dp(c, 158))); Dark.strip(p) { r -> for ((k, n) in listOf("All", "Red", "Green", "Blue").withIndex()) r.addView(Dark.chip(c, if (Curve.plain(e.curve[k])) n else "$n •", k == line) { line = k; again() }) } } }
        Dark.strip(p) { r -> for ((k, n) in listOf("Colours", "Grading", "Curves").withIndex()) r.addView(Dark.chip(c, n, k == part) { part = k; again() })
            if (part == 0) for ((k, n) in listOf("Hue", "Strength", "Light").withIndex()) r.addView(Dark.chip(c, if (e.hsl[band * 3 + k] != 0f) "$n •" else n, false) { bandWhat = k; again() }.apply { if (k == bandWhat) { setTextColor(Dark.ACC); background = Ui.roundBg(c, Dark.BOX, 99, Dark.ACC) } })
            val any = if (part == 0) e.hsl.any { it != 0f } else if (part == 1) e.grade.any { it != 0f } else e.curved
            if (any) r.addView(Dark.chip(c, "Clear", false) { mark(); val x = now(); if (part == 0) x.hsl.fill(0f) else if (part == 1) x.grade.fill(0f) else for (k in 0..3) x.curve[k] = Curve.line(); kept(); again(); changed() }) } }
}
