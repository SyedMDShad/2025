package com.shad.photosearch

import android.graphics.Bitmap
import android.graphics.Color
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

class PdfPage(private val a: FileActivity, private val f: File, private val pw: String?, private val r: PageRenderer, private val copy: File?) : Screen {
    private val list = ZoomList(a); private val no = Ui.label(a, "", 12.5f, Color.WHITE, true).apply { background = Ui.roundBg(a, 0xAA000000.toInt(), 99, 0); val q = Ui.dp(a, 12); setPadding(q, Ui.dp(a, 7), q, Ui.dp(a, 7)) }; override val view: View = FrameLayout(a).apply { addView(list, FrameLayout.LayoutParams(-1, -1)); addView(no, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = a.bottomInset + Ui.dp(a, 16) }) }
    private val sizes = r.sizes; private val line = Executors.newSingleThreadExecutor(); private var open = true; private val w get() = a.resources.displayMetrics.widthPixels
    private class H(val pic: ImageView) : RecyclerView.ViewHolder(pic) { var page = -1 }
    init { val lm = LinearLayoutManager(a); list.layoutManager = lm; list.setItemViewCacheSize(1); list.setPadding(0, 0, 0, a.bottomInset + Ui.dp(a, 50)); list.clipToPadding = false
        list.adapter = object : RecyclerView.Adapter<H>() { override fun getItemCount() = sizes.size; override fun onCreateViewHolder(p: ViewGroup, t: Int) = H(ImageView(a).apply { setBackgroundColor(Color.WHITE); scaleType = ImageView.ScaleType.FIT_XY })
            override fun onBindViewHolder(h: H, i: Int) { h.page = i; h.pic.contentDescription = "Page ${i + 1}"; h.pic.setImageDrawable(null); val (pw, ph) = sizes[i]; h.pic.layoutParams = RecyclerView.LayoutParams(-1, (w.toLong() * ph / max(1, pw)).toInt().coerceIn(Ui.dp(a, 40), 14_000)).apply { bottomMargin = Ui.dp(a, 8) }; line.execute { if (open && h.page == i) { val b = try { r.render(i, min(2200, w * 2)) } catch (_: Throwable) { null }; ui { if (h.page == i && b != null) h.pic.setImageBitmap(b) } } } }
            override fun onViewRecycled(h: H) { h.page = -1; h.pic.setImageDrawable(null) } }
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() { override fun onScrolled(v: RecyclerView, x: Int, y: Int) { no.text = "${lm.findFirstVisibleItemPosition().coerceAtLeast(0) + 1} of ${sizes.size}" } }) }
    fun close() { open = false; line.execute { r.close(); copy?.delete() }; line.shutdown() }
    private val here get() = (list.layoutManager as LinearLayoutManager).findFirstVisibleItemPosition().coerceAtLeast(0)
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "search", "Text") { read() }); box.addView(NamedBtn(a, "send", "Share") { Docs.share(a, f) }); if (!a.private) { box.addView(NamedBtn(a, "edit", "Edit") { edit() }); box.addView(NamedBtn(a, "dots", "Tools") { tools() }) } }
    /** the words that lie in the file; a page without any is read from its picture, in English and Bengali */
    private fun read() { val app = a.applicationContext; val src = copy ?: f; a.open(f.nameWithoutExtension, TextPage(a) { say -> val rd = Reader(app); val out = StringBuilder(); try { Pdf.init(app); val typed = try { Pdf.open(src).use { d -> (1..d.numberOfPages).map { p -> PDFTextStripper().apply { startPage = p; endPage = p }.getText(d).trim() } } } catch (_: Throwable) { emptyList() }
            for (i in sizes.indices) { say("Reading page ${i + 1} of ${sizes.size}"); val t = typed.getOrNull(i).orEmpty(); val s = if (t.count { it.isLetter() } >= 20) t else { val b = r.render(i, 1800); val en = try { rd.latin(b.copy(Bitmap.Config.ARGB_8888, false)).trim() } catch (_: Throwable) { "" }; val bn = try { rd.bengali(b).trim() } catch (_: Throwable) { "" }; val k = bn.count { it in '\u0980'..'\u09FF' }; if (k > 15 && k > en.count { it.isLetter() } * 0.6) bn else en }; if (s.isNotBlank()) { if (sizes.size > 1) out.append("Page ${i + 1}\n"); out.append(s).append("\n\n") } } } finally { rd.close() }; out.toString().trim() }) }
    private fun make(say: String, name: String, w: (File) -> Unit) { val app = a.applicationContext; busy(a, say, { _ -> Docs.make(app, name, w) }) { a.toast("Saved as a new PDF"); FileActivity.open(a, it) } }
    private fun edit() = Act.ready(a) { a.open("Pages", BuildPage(a, f, pw, r, sizes.size)) }
    private fun tools() = Act.ready(a) { val nm = f.nameWithoutExtension; Sheet(a, nm, "${n(sizes.size, "page")}, ${Tools.size(f.length())}. Each tool saves a new file.").apply {
        row("apps", "Edit the pages", "Up, down, turn, take out, add new ones") { edit() }
        row("cut", "Split") { split(nm) }
        row("squeeze", "Make it smaller") { Sheet(a, "How small?").apply { for ((k, t) in listOf("Light" to "Pictures stay sharp", "Balanced" to "Good for WhatsApp and email", "Strong" to "Smallest, softer pictures")) row("squeeze", k, t) { val app = a.applicationContext; busy(a, "Making it smaller", { _ -> val x = Docs.make(app, "$nm small") { Pdf.compress(f, pw, k, it) }; if (x.length() >= f.length() * 0.97) { Safe.eraseFiles(app, listOf(x)); error("This PDF is already as small as it gets") }; x }) { a.toast("${Tools.size(f.length())} became ${Tools.size(it.length())}"); FileActivity.open(a, it) } } }.show() }
        row("edit", "Sign or stamp") { a.open("Sign", SignPage(a, f, pw, r, here, sizes.size)) }
        row("lock", if (pw == null) "Add a password" else "Take the password off") { if (pw != null) make("Taking the password off", "$nm open") { Pdf.unlock(f, pw, it) } else password(nm) }
        row("image", "Save the pages as pictures") { val app = a.applicationContext; busy(a, "Saving pictures", { say -> for (i in sizes.indices) { say("${i + 1} of ${sizes.size}"); val b = r.render(i, 2000); Tools.saveImage(app, b, "%s page %d".format(nm.take(40), i + 1), false); b.recycle() }; sizes.size }) { Lib.load(app, true); a.toast("$it pictures are in your gallery") } }
        row("lock", "Hide in Private") { hideFiles(a, listOf(f)) { a.finish() } } }.show() }
    private fun split(n: String) { val s = Sheet(a, "Split", "Pages 1 to ${sizes.size}. For example 1-3, 5"); val e = edit(a, "Pages"); s.box.addView(e); val err = Ui.label(a, "", 12.5f, Ui.bad); s.box.addView(err); fun go(g: () -> List<List<Int>>) { val l = try { g() } catch (x: Exception) { err.text = x.message; return }; s.close(); val app = a.applicationContext; busy(a, "Splitting", { say -> l.mapIndexed { i, p -> say("${i + 1} of ${l.size}"); Docs.make(app, "$n ${if (p.size == 1) "page ${p[0] + 1}" else "pages ${p.first() + 1} to ${p.last() + 1}"}") { o -> Pdf.split(f, pw, listOf(p), listOf(o)) } } }) { if (it.size == 1) FileActivity.open(a, it[0]) else a.toast("${it.size} new PDFs are in Files and PDF") } }
        s.box.addView(flow(a).apply { addView(Ui.chip(a, "Take these out as one file", true) { go { listOf(Pdf.parseRanges(e.text.toString(), sizes.size).flatten().distinct()) } }); addView(Ui.chip(a, "One file for each part", false) { go { Pdf.parseRanges(e.text.toString(), sizes.size) } }); addView(Ui.chip(a, "Every page on its own", false) { go { sizes.indices.map { listOf(it) } } }) }); s.show() }
    private fun password(n: String) { val s = Sheet(a, "Add a password", "Nobody can open the new file without it, also not you."); fun box(h: String) = edit(a, h).apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        val x = box("Password"); val y = box("The same again"); val err = Ui.label(a, "", 12.5f, Ui.bad); s.box.addView(x); s.box.addView(y); s.box.addView(err); s.buttons("Add") { val p = x.text.toString(); if (p.isEmpty() || p != y.text.toString()) { err.text = "The two are not the same"; false } else { make("Adding the password", "$n locked") { Pdf.protect(f, null, p, it) }; true } }; s.show() }
}
