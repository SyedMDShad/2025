package com.shad.photosearch

import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

class NotePage(private val a: MainActivity, private val n: Note, private val private: Boolean) : Screen, Hidden {
    override val secret get() = private; override val title = if (n.list) "List" else "Note"
    private val box = vbox(a); private val back = vbox(a); override val view: View = back; private val rows = vbox(a); private val book = Notes.book(private); private var gone = false
    private val later = Runnable { store() }
    private val meta = Ui.label(a, "", 12.5f, Ui.muted); private val part = FrameLayout(a)
    private val name = field("Title", n.title, 27f).apply { typeface = Ui.head; letterSpacing = -0.02f; setSingleLine(false); setHorizontallyScrolling(false); maxLines = 4; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; imeOptions = EditorInfo.IME_ACTION_NEXT; watch { n.title = it } }
    init { val s = scroll(a, box).apply { setPadding(Ui.dp(a, 24), Ui.dp(a, 2), Ui.dp(a, 24), Ui.dp(a, 30)); isFillViewport = true }; back.addView(s, LinearLayout.LayoutParams(-1, 0, 1f)); box.addView(name); box.addView(meta.apply { setPadding(0, 0, 0, Ui.dp(a, 14)) }); box.addView(part); box.addView(rows)
        back.addView(hbox(a).apply { background = Ui.roundBg(a, AppTheme.look?.let { Look.over(it.card1, it.bg1) } ?: Ui.bg1, 26, 0); elevation = Ui.dp(a, 6).toFloat(); val q = Ui.dp(a, 6); setPadding(q, q, q, q)
            fun b(icon: String, name: String, f: () -> Unit) = addView(vbox(a).apply { gravity = Gravity.CENTER; contentDescription = name; isFocusable = true; Ui.pressable(this); addView(IconView(a, icon, Ui.text, 21), LinearLayout.LayoutParams(Ui.dp(a, 21), Ui.dp(a, 21))); addView(Ui.label(a, name, 11.5f, Ui.muted, true).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 5), 0, 0) }); setOnClickListener { f() } }, LinearLayout.LayoutParams(0, Ui.dp(a, 54), 1f))
            b("wall", "Colour") { colours() }; b(if (n.list) "doc" else "select", if (n.list) "As text" else "As list") { turn() }; b("image", "To picture") { picture() }; b("dots", "More") { more() } }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(Ui.dp(a, 16), Ui.dp(a, 6), Ui.dp(a, 16), a.bottomInset + Ui.dp(a, 12)) }); draw() }
    private fun colours() { a.hideKeys(); val s = Sheet(a, "Colour"); s.d.window?.setDimAmount(0.1f); val f = LinearLayout(a); fun put() { f.removeAllViews(); for (i in 0 until Notes.COLS) f.addView(FrameLayout(a).apply { background = Ui.roundBg(a, Notes.fill(i), 99, Ui.track); isFocusable = true; contentDescription = "Colour ${i + 1}"; if (i == n.col) addView(IconView(a, "check", Ui.text, 18), FrameLayout.LayoutParams(Ui.dp(a, 18), Ui.dp(a, 18), Gravity.CENTER)); setOnClickListener { n.col = i; tint(); touched(); put() } }, LinearLayout.LayoutParams(0, Ui.dp(a, 42), 1f).apply { val g = Ui.dp(a, 4); setMargins(g, 0, g, 0) }) }
        put(); s.box.addView(f, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 12) }); s.show() }
    private fun tint() { back.background = if (n.col == 0) null else paper(a, n.col, 0) }
    private fun state() { val f = n.lines.filter { it.text.isNotBlank() }; meta.text = said(n.changed) + if (n.list && f.isNotEmpty()) "  ·  ${f.count { it.done }} of ${f.size} done" else ""; part.removeAllViews(); if (n.list && f.isNotEmpty()) part.addView(bar(a, f.count { it.done }.toFloat() / f.size), FrameLayout.LayoutParams(-1, Ui.dp(a, 5)).apply { bottomMargin = Ui.dp(a, 14) }) }
    private fun field(hint: String, t: String, z: Float) = EditText(a).apply { this.hint = hint; setText(t); textSize = z; setTextColor(Ui.text); setHintTextColor(Ui.muted); background = null; setPadding(0, Ui.dp(a, 9), 0, Ui.dp(a, 9)); setSingleLine(true) }
    private fun EditText.watch(f: (String) -> Unit) = addTextChangedListener(object : TextWatcher { override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun afterTextChanged(s: Editable?) { f(s.toString()); touched() } })
    private fun touched() { n.changed = System.currentTimeMillis(); mainHandler.removeCallbacks(later); mainHandler.postDelayed(later, 700) }
    private fun store() = book.later { if (!it) a.toast("The note could not be saved") }
    override fun start() { if (private && !Lock.openPrivate) { mainHandler.post { a.popTo(1) }; return }; if (gone) return; if (n.empty) { val e = if (n.list) (rows.getChildAt(0) as? LinearLayout)?.getChildAt(1) as? EditText else rows.getChildAt(0) as? EditText; e?.postDelayed({ e.requestFocus(); a.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(e, 0) }, 260) } }
    override fun stop() { mainHandler.removeCallbacks(later); store() }
    /** text becomes a list with one line each, and back; no word gets lost */
    private fun turn() { if (n.list) { val t = n.lines.joinToString("\n") { it.text }.trimEnd(); n.lines.clear(); n.lines += Line(t) } else { val t = n.lines.joinToString("\n") { it.text }.split("\n").filter { it.isNotBlank() }; n.lines.clear(); n.lines += t.map { Line(it) }; if (n.lines.isEmpty()) n.lines += Line("") }; n.list = !n.list; touched(); store(); if (a.page === this) { a.pop(); a.open("", NotePage(a, n, private)) } }
    private fun more() = noteMenuPlus()
    private fun noteMenuPlus() { a.hideKeys(); if (n.list) Sheet(a, n.name).apply { row("restore", "Untick everything", "To use the list again") { n.lines.forEach { it.done = false }; touched(); draw() }; row("broom", "Remove what is ticked") { val was = n.lines.toList(); n.lines.removeAll { it.done }; if (n.lines.isEmpty()) n.lines += Line(""); touched(); draw(); undo { n.lines.clear(); n.lines += was; touched(); draw() } }; row("dots", "More") { noteMenu(a, n, private) { left() } } }.show() else noteMenu(a, n, private) { left() } }
    private fun left() { if (n.binned > 0 || n !in book.all()) { gone = true; if (a.page === this) a.pop() } }
    private fun undo(f: () -> Unit) { val s = Ui.button(a, "Undo", false) { f(); (it0?.parent as? android.view.ViewGroup)?.removeView(it0); it0 = null }; it0?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }; it0 = s; back.addView(s, 1, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL }); s.postDelayed({ if (it0 === s) { back.removeView(s); it0 = null } }, 6000) }
    private var it0: View? = null; private var closed = false
    private fun draw() { tint(); state(); rows.removeAllViews()
        if (!n.list) { rows.addView(field("Write here", n.lines.joinToString("\n") { it.text }, 17f).apply { setSingleLine(false); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; gravity = Gravity.TOP; minLines = 14; setLineSpacing(0f, 1.35f); watch { t -> n.lines.clear(); n.lines += Line(t) } }, LinearLayout.LayoutParams(-1, -2)); return }
        for (l in n.lines.filter { !it.done }) rows.addView(row(l)); rows.addView(hbox(a).apply { minimumHeight = Ui.dp(a, 48); isFocusable = true; Ui.pressable(this); addView(IconView(a, "plus", Ui.accent, 22), LinearLayout.LayoutParams(Ui.dp(a, 22), Ui.dp(a, 22)).apply { marginEnd = Ui.dp(a, 14); marginStart = Ui.dp(a, 3) }); addView(Ui.label(a, "Add a line", 15.5f, Ui.accent, true)); setOnClickListener { add(null, "") } })
        val d = n.lines.filter { it.done }; if (d.isNotEmpty()) { rows.addView(hbox(a).apply { minimumHeight = Ui.dp(a, 46); setPadding(0, Ui.dp(a, 12), 0, 0); isFocusable = true; Ui.pressable(this); addView(IconView(a, "chevron", Ui.muted, 15).apply { rotation = if (closed) 0f else 90f }, LinearLayout.LayoutParams(Ui.dp(a, 15), Ui.dp(a, 15)).apply { marginEnd = Ui.dp(a, 10) }); addView(Ui.label(a, "Done  ·  ${d.size}", 13.5f, Ui.muted, true)); setOnClickListener { closed = !closed; draw() } }); if (!closed) for (l in d) rows.addView(row(l)) } }
    /** a new line after [after], or at the end of the open ones */
    private fun add(after: Line?, t: String) { val x = Line(t); val i = if (after != null) n.lines.indexOf(after) + 1 else n.lines.indexOfLast { !it.done } + 1; n.lines.add(i.coerceIn(0, n.lines.size), x); touched()
        // the new line is put in between; drawing all lines again would swallow what is typed at that moment
        val e = after?.let { rows.findViewWithTag<EditText>(it) }; val v = e?.parent as? View; if (e != null && v != null && v.parent === rows && !after.done) { rows.addView(row(x), rows.indexOfChild(v) + 1); focus(x, 0); if (e.text.toString() != after.text) e.setText(after.text); state() } else { draw(); focus(x, 0) } }
    private fun focus(l: Line, at: Int) { val e = rows.findViewWithTag<EditText>(l) ?: return; e.requestFocus(); e.setSelection(at.coerceIn(0, e.length())); e.post { a.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(e, 0) } }
    private fun row(l: Line): View = hbox(a).apply { val e = field("", l.text, 16.5f); val tick = Tick(a, l.done).apply { val q = Ui.dp(a, 4); setPadding(q, q, q, q); contentDescription = if (l.done) "Done" else "Not done"; isFocusable = true; setOnClickListener { l.done = !l.done; set(l.done); performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); touched(); postDelayed({ if (!gone) draw() }, 240) } }
        minimumHeight = Ui.dp(a, 50); addView(tick, LinearLayout.LayoutParams(Ui.dp(a, 28), Ui.dp(a, 46)).apply { marginEnd = Ui.dp(a, 13) }); addView(e, LinearLayout.LayoutParams(0, -2, 1f)); addView(FrameLayout(a).apply { contentDescription = "Remove this line"; addView(IconView(a, "close", Ui.muted, 13), FrameLayout.LayoutParams(Ui.dp(a, 13), Ui.dp(a, 13), Gravity.CENTER)); setOnClickListener { n.lines.remove(l); if (n.lines.isEmpty()) n.lines += Line(""); touched(); draw() } }, LinearLayout.LayoutParams(Ui.dp(a, 36), Ui.dp(a, 46)))
        e.tag = l; e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; e.maxLines = 6; e.setHorizontallyScrolling(false); e.imeOptions = EditorInfo.IME_ACTION_NEXT; if (l.done) { e.paintFlags = e.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG; e.setTextColor(Ui.muted) }
        // a pasted list becomes several lines at once
        e.watch { t -> if ('\n' in t) { val p = t.split("\n").filter { it.isNotBlank() }; l.text = p.firstOrNull() ?: ""; val i = n.lines.indexOf(l); n.lines.addAll(i + 1, p.drop(1).map { Line(it) }); e.post { draw(); focus(n.lines[(i + maxOf(0, p.size - 1)).coerceAtMost(n.lines.size - 1)], 999) } } else l.text = t }
        e.setOnEditorActionListener { _, _, ev -> if (ev == null || ev.action == KeyEvent.ACTION_DOWN) { val at = e.selectionStart.coerceIn(0, l.text.length); val rest = l.text.substring(at); l.text = l.text.substring(0, at); add(l, rest) }; true }
        e.setOnKeyListener { _, k, ev -> if (k == KeyEvent.KEYCODE_DEL && ev.action == KeyEvent.ACTION_DOWN && e.selectionStart == 0 && e.selectionEnd == 0 && n.lines.indexOf(l) > 0) { val p = n.lines[n.lines.indexOf(l) - 1]; val z = p.text.length; p.text += l.text; n.lines.remove(l); touched(); draw(); focus(p, z); true } else false } }
    private fun picture() { a.hideKeys(); if (n.empty) { a.toast("Write something first"); return }; val app = a.applicationContext; val copy = Note.of(n.json()); a.toast("Saving…")
        bg { val b = try { Notes.picture(copy) } catch (_: Throwable) { null }; if (b == null) { ui { a.toast("The picture could not be made") }; return@bg }
            if (private) { val ok = try { Safe.keepPrivate(b, copy.name) } catch (_: Exception) { false }; ui { a.toast(if (ok) "Saved in Private" else "It could not be saved") }; return@bg }
            val u: Uri? = try { Tools.saveImage(app, b, "Note", true) } catch (_: Throwable) { null }; ui { if (u == null) a.toast("It could not be saved") else { Lib.load(app, true); Sheet(a, "Saved in your gallery").apply { row("image", "Open the picture") { a.startActivity(Intent(a, ViewerActivity::class.java).setData(u)) }; row("send", "Share the picture") { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) } }.show() } } } }
}
