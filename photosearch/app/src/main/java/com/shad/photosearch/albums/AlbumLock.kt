package com.shad.photosearch

import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** the lock of one album */
object AlbumLock {
    /** the PIN is typed right in the sheet; who has none makes one first */
    fun ask(a: Host, x: Album): Sheet? { if (!Lock.has) { Lock.guard(a) { set(a, x, true) }; return null }
        val s = Sheet(a, "Lock this album", "The pictures stay in their folder. Other gallery apps still see them there."); var finger = true; var busy = false; val cells = hbox(a).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 10)) }; val err = Ui.label(a, "Type your PIN", 13f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, Ui.dp(a, 12)) }
        val e = object : android.widget.EditText(a) { override fun onCheckIsTextEditor() = true }.apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD; filters = arrayOf(android.text.InputFilter.LengthFilter(8)); alpha = 0f; background = null; contentDescription = "Your PIN" }
        fun draw() { cells.removeAllViews(); val k = e.text.length; for (i in 0 until Lock.length) cells.addView(FrameLayout(a).apply { background = Ui.roundBg(a, Ui.track, 14); if (i < k) addView(View(a).apply { background = Ui.roundBg(a, Ui.text, 99, 0) }, FrameLayout.LayoutParams(Ui.dp(a, 11), Ui.dp(a, 11), Gravity.CENTER)) }, LinearLayout.LayoutParams(Ui.dp(a, if (Lock.length > 5) 36 else 44), Ui.dp(a, 52)).apply { val m = Ui.dp(a, 6); setMargins(m, 0, m, 0) }) }
        e.addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(t: CharSequence?, x1: Int, x2: Int, x3: Int) {}; override fun onTextChanged(t: CharSequence?, x1: Int, x2: Int, x3: Int) {}
            override fun afterTextChanged(t: android.text.Editable) { draw(); if (busy || t.length < Lock.length) return; val w = Lock.wait(); if (w > 0) { err.setTextColor(Ui.bad); err.text = "Too many wrong tries. Try again in $w seconds."; t.clear(); return }; busy = true; val p = t.toString()
                bg { val ok = Lock.check(p); ui { busy = false; if (ok) { s.close(); set(a, x, finger) } else { err.setTextColor(Ui.bad); err.text = "That is not the PIN"; t.clear() } } } } })
        val hold = FrameLayout(a).apply { addView(cells, FrameLayout.LayoutParams(-1, -2)); addView(e, FrameLayout.LayoutParams(-1, Ui.dp(a, 60))) }
        s.box.addView(hold); s.box.addView(err); if (Lock.canFinger(a)) s.box.addView(switchCard(a, "Open with my finger", true) { finger = it }); draw(); s.show(); e.requestFocus(); e.postDelayed({ a.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(e, 0) }, 250); return s }
    private fun set(a: Host, x: Album, finger: Boolean) { Opt.byFinger(x.key, finger); if (!Opt.locked(x.key)) Opt.lockFlip(x.key); People.show(a.applicationContext); a.toast("${x.name} is locked") }
}
