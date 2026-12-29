package com.shad.photosearch

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

class LookPage(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); override val title = "Appearance"; override val tag = "look"
    private fun redo() { Opt.set("go_look", true); restyle(a); a.recreate() }
    override fun start() { val y = (view as Roll).scrollY; box.removeAllViews(); box.addView(SegControl(a, listOf("weather" to "Light", "moon" to "Dark", "phone" to "Phone"), when (Looks.mode()) { Looks.LIGHT -> 0; Looks.PHONE -> 2; else -> 1 }) { Api.sp.edit().putInt("look_mode", when (it) { 0 -> Looks.LIGHT; 1 -> Looks.DARK; else -> Looks.PHONE }).apply(); redo() })
        box.addView(View(a), LinearLayout.LayoutParams(1, Ui.dp(a, 14))); box.addView(Ui.card(a).apply { val p = Ui.dp(a, 16); setPadding(p, Ui.dp(a, 6), p, Ui.dp(a, 6)); addView(optRow(a, "Glass", "What you touch turns to glass under your finger", SwitchView(a, Looks.glass) { Looks.glass = it; redo() })) })
        box.addView(Ui.label(a, "Top of the Photos page", 17f, Ui.text, true).apply { typeface = Ui.head; setPadding(Ui.dp(a, 6), Ui.dp(a, 18), 0, Ui.dp(a, 8)) })
        for (two in Tops.ALL.chunked(2)) box.addView(LinearLayout(a).apply { for ((k, name) in two) { val on = k == Tops.now; val pick = { if (!on) { Tops.now = k; start() } }
            addView(vbox(a).apply { setOnClickListener { pick() }; addView(TopMini(a, k, on).apply { setOnClickListener { pick() } }, LinearLayout.LayoutParams(-1, -2)); addView(Ui.label(a, name, 13.5f, if (on) Ui.accent else Ui.text, true).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 9), 0, Ui.dp(a, 10)) }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { val g = Ui.dp(a, 6); setMargins(g, g, g, g) }) }; if (two.size == 1) addView(View(a), LinearLayout.LayoutParams(0, 1, 1f).apply { val g = Ui.dp(a, 6); setMargins(g, g, g, g) }) })
        view.post { view.scrollTo(0, y) } }
}
