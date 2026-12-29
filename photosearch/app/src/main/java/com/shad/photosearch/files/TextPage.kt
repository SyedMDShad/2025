package com.shad.photosearch

import android.text.SpannableString
import android.text.style.BackgroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** Words to read, to search in and to copy. */
class TextPage(private val a: FileActivity, private val load: ((String) -> Unit) -> String) : Screen {
    private val box = vbox(a); override val view: View = box; private val list = RecyclerView(a); private val say = Ui.label(a, "Reading…", 14f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(Ui.dp(a, 30), Ui.dp(a, 40), Ui.dp(a, 30), 0) }; private var all = ""; private var parts: List<String> = emptyList(); private var begun = false; private var size = Api.sp.getFloat("text_size", 15.5f); private var hits: List<Int> = emptyList(); private var hit = 0; private var q = ""
    private val bar = hbox(a).apply { visibility = View.GONE; val m = Ui.dp(a, 14); setPadding(m, 0, m, Ui.dp(a, 6)) }; private val field = edit(a, "Find in this text"); private val count = Ui.label(a, "", 12.5f, Ui.muted)
    private class H(val t: TextView) : RecyclerView.ViewHolder(t)
    private val ad = object : RecyclerView.Adapter<H>() { override fun getItemCount() = parts.size; override fun onCreateViewHolder(p: ViewGroup, t: Int) = H(TextView(a).apply { setTextColor(Ui.text); setLineSpacing(0f, 1.3f); setTextIsSelectable(true); layoutParams = RecyclerView.LayoutParams(-1, -2) })
        override fun onBindViewHolder(h: H, i: Int) { h.t.textSize = size; val s = parts[i]; if (q.isEmpty()) h.t.text = s else h.t.text = SpannableString(s).apply { var k = s.indexOf(q, 0, true); while (k >= 0) { setSpan(BackgroundColorSpan(if (Ui.dark) 0x88B58900.toInt() else 0xFFFFE27A.toInt()), k, k + q.length, 0); k = s.indexOf(q, k + q.length, true) } } } }
    init { bar.addView(field, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(a, 10) }); bar.addView(count); bar.addView(Ui.chip(a, "Next", true) { if (hits.isNotEmpty()) { hit = (hit + 1) % hits.size; go() } }.apply { (layoutParams as LinearLayout.LayoutParams).marginStart = Ui.dp(a, 10) }); box.addView(bar); box.addView(say); box.addView(list, LinearLayout.LayoutParams(-1, 0, 1f)); list.layoutManager = LinearLayoutManager(a); list.adapter = ad; val p = Ui.dp(a, 20); list.setPadding(p, Ui.dp(a, 6), p, a.bottomInset + Ui.dp(a, 60)); list.clipToPadding = false; list.itemAnimator = null
        field.addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun afterTextChanged(s: android.text.Editable?) { q = s.toString().trim(); hits = if (q.length < 2) emptyList() else parts.indices.filter { parts[it].contains(q, true) }; if (q.length < 2) q = ""; hit = 0; ad.notifyDataSetChanged(); go() } }) }
    private fun go() { count.text = if (q.isEmpty()) "" else if (hits.isEmpty()) "Not found" else "${hit + 1} of ${hits.size}"; hits.getOrNull(hit)?.let { (list.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(it, Ui.dp(a, 60)) } }
    override fun start() { if (begun) return; begun = true; bg { val t = try { load { s -> ui { say.text = s } } } catch (_: Throwable) { null }; val l = if (t.isNullOrEmpty()) emptyList() else { val o = ArrayList<String>(); val b = StringBuilder(); for (x in t.split("\n")) { for (y in if (x.length > 3000) x.chunked(3000) else listOf(x)) { if (b.isNotEmpty()) b.append('\n'); b.append(y); if (b.length > 1500) { o += b.toString(); b.setLength(0) } } }; if (b.isNotEmpty()) o += b.toString(); o }; ui { all = t ?: ""; parts = l; say.visibility = if (l.isEmpty()) View.VISIBLE else View.GONE; say.text = if (t == null) "This file cannot be read" else "There is no text in it"; ad.notifyDataSetChanged() } } }
    override fun onBack(): Boolean { if (bar.visibility == View.VISIBLE) { bar.visibility = View.GONE; field.setText(""); a.hideKeys(); return true }; return false }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "search", "Find") { bar.visibility = View.VISIBLE; field.requestFocus(); a.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(field, 0) }); box.addView(NamedBtn(a, "clone", "Copy") { if (all.isNotEmpty()) { if (all.length > 400_000) a.toast("This text is too long to copy at once. Hold on a part to choose it.") else copyText(a, all) } })
        box.addView(NamedBtn(a, "dots", "More") { Sheet(a, "Text").apply { row("plus", "Bigger letters") { zoom(1.5f) }; row("squeeze", "Smaller letters") { zoom(-1.5f) }; row("send", "Share the file") { Docs.share(a, a.file) }; if (!a.private && all.isNotEmpty() && all.length < 100_000) row("doc", "Save as a note") { Notes.open.all().add(Note(System.currentTimeMillis(), a.file.nameWithoutExtension, lines = arrayListOf(Line(all)))); Notes.open.later { a.toast(if (it) "It is in Notes" else "It could not be saved") } } }.show() }) }
    private fun zoom(d: Float) { size = (size + d).coerceIn(11f, 30f); Api.sp.edit().putFloat("text_size", size).apply(); ad.notifyDataSetChanged() }
}
