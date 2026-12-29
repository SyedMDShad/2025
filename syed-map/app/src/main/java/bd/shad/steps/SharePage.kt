package bd.shad.steps

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.provider.MediaStore
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.content.FileProvider
import com.shad.syed.core.*
import java.io.File
import java.io.OutputStream
import java.time.LocalDate

/** Choose a day, week, month, year or all time, see its page, and save or send it. The page itself: Report.kt. */
class SharePage(private val a: StepsActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); private val head = vbox(a); private val nav = vbox(a); private val pic = ImageView(a)
    private var kind = Span.MONTH; private var at: LocalDate = LocalDate.now(); private var data = Data(); private var turn = 0
    private val dir = "BD Map and Steps"
    init { for (v in listOf(box, head, nav)) { v.clipChildren = false; v.clipToPadding = false }; box.addView(head); box.addView(nav)
        box.addView(android.widget.FrameLayout(a).apply { clipChildren = false; setPadding(Ui.dp(a, 26), Ui.dp(a, 8), Ui.dp(a, 26), Ui.dp(a, 18)); pic.adjustViewBounds = true; pic.elevation = Ui.dp(a, 5).toFloat(); pic.outlineProvider = object : android.view.ViewOutlineProvider() { override fun getOutline(v: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, v.width, v.height, Ui.dp(a, 14).toFloat()) } }; pic.clipToOutline = true; addView(pic, android.widget.FrameLayout.LayoutParams(-1, -2)) })
        box.addView(LinearLayout(a).apply { clipChildren = false; listOf(Ui.button(a, "Picture", false) { save(false) }, Ui.button(a, "PDF", false) { save(true) }, Ui.button(a, "Send") { send() }).forEachIndexed { i, b -> addView(b, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) leftMargin = Ui.dp(a, 10) }) } })
        box.addView(Ui.label(a, "Picture and PDF are saved on the phone. Send opens your apps.", 12.5f, Ui.muted).apply { gravity = android.view.Gravity.CENTER; setPadding(0, Ui.dp(a, 14), 0, 0); layoutParams = LinearLayout.LayoutParams(-1, -2) }) }
    override fun start() { data = Data(); draw() }
    private fun go(k: Int, d: LocalDate) { kind = k; at = d; draw() }
    private fun draw() { val s = data.span(kind, at); at = s.from; head.removeAllViews(); nav.removeAllViews(); val b = s.step(-1); val n = s.step(1)
        head.addView(Pick4(a, Span.NAMES, kind) { go(it, if (kind == Span.ALL) data.today else s.end) }.apply { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(a, 46)).apply { bottomMargin = Ui.dp(a, 12) } })
        nav.addView(turner(a, s.title, false, b != null, n != null, { go(kind, b!!.from) }, { go(kind, n!!.from) }, big = true))
        val t = ++turn; if (sync) pic.setImageBitmap(Report(s).picture(0.6f)) else bg { val x = Report(s).picture(0.6f); ui { if (t == turn) pic.setImageBitmap(x) } } }
    private fun span() = Data().span(kind, at)
    private fun name(s: Span) = "Steps " + when (kind) { Span.DAY -> "${s.from}"; Span.WEEK -> "${s.from} to ${s.to}"; Span.MONTH -> s.from.toString().take(7); Span.YEAR -> "${s.from.year}"; else -> "all time ${LocalDate.now()}" }
    private fun save(pdf: Boolean) = bg { val s = span(); val r = Report(s); val ok = if (pdf) put(name(s) + ".pdf", "application/pdf", "Download/$dir") { r.pdf(it) } else put(name(s) + ".png", "image/png", "Pictures/$dir") { r.picture(1.5f).compress(Bitmap.CompressFormat.PNG, 100, it) }
        ui { a.toast(if (!ok) "Could not save it" else if (pdf) "Saved in Downloads, $dir" else "Saved in Pictures, $dir") } }
    private fun put(name: String, mime: String, folder: String, write: (OutputStream) -> Unit): Boolean = try { val r = a.contentResolver
        val u = r.insert(if (mime == "image/png") MediaStore.Images.Media.EXTERNAL_CONTENT_URI else MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, name); put(MediaStore.MediaColumns.MIME_TYPE, mime); put(MediaStore.MediaColumns.RELATIVE_PATH, folder); put(MediaStore.MediaColumns.IS_PENDING, 1) })!!
        try { r.openOutputStream(u)!!.use(write) } catch (e: Exception) { r.delete(u, null, null); throw e }; r.update(u, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null); true } catch (_: Exception) { false }
    private fun send() = bg { val s = span(); val d = File(a.cacheDir, "apk/share").apply { mkdirs(); listFiles()?.forEach { it.delete() } }; val f = File(d, name(s).replace(' ', '-') + ".png"); f.outputStream().use { Report(s).picture(1.5f).compress(Bitmap.CompressFormat.PNG, 100, it) }; val u = FileProvider.getUriForFile(a, a.packageName + ".files", f)
        ui { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri("", u) }, "Send")) } }
    companion object { /** only in tests: draw at once */ var sync = false }
}
