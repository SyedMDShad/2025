package com.shad.photosearch

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.print.PrintAttributes
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import kotlin.math.min

/** The window for one tool that works on a picture: from Tools, or from the dots of an open picture. */
class PageActivity : Host() {
    private var begun = false
    override fun home(): Screen = object : Screen { override val view = View(this@PageActivity) }
    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); super.onCreate(b); @Suppress("DEPRECATION") val u: List<Uri> = intent.getParcelableArrayListExtra<Uri>("uris") ?: arrayListOf(); val s = make(this, intent.getStringExtra("what") ?: "", u); if (s == null) { finish(); return }; open(s.title, s); begun = true }
    /** back from the tool itself leaves the window */
    override fun changed() { if (begun && depth < 2) finish() }
    companion object {
        fun open(c: Context, what: String, vararg u: Uri) = c.startActivity(Intent(c, PageActivity::class.java).putExtra("what", what).putParcelableArrayListExtra("uris", ArrayList(u.toList())))
        fun make(a: Host, what: String, u: List<Uri>): Screen? = when { what == "dates" -> DatePage(a, u.firstOrNull()); u.isEmpty() -> null; what == "card" -> CardPage(a, u); what == "passport" -> PassportPage(a, u[0]); what == "straight" -> StraightPage(a, u[0]); what == "times" && u.size > 1 -> TimesPage(a, u[0], u[1]); what == "erase" -> ErasePage(a, u[0]); else -> null }
    }
}

// ───────────── parts that these pages share ─────────────

/** two buttons side by side at the foot of a page, the second one filled */
fun pair(a: Context, one: String, two: String, wide: Float = 1f, first: () -> Unit, second: () -> Unit): LinearLayout = LinearLayout(a).apply { clipChildren = false; clipToPadding = false; setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 6))
    addView(Ui.button(a, one, false) { first() }.apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(a, 12) } }); addView(Ui.button(a, two) { second() }.apply { layoutParams = LinearLayout.LayoutParams(0, -2, wide) }) }
fun switchCard(a: Context, name: String, on: Boolean, f: (Boolean) -> Unit): LinearLayout = Ui.card(a).apply { val p = Ui.dp(a, 18); setPadding(p, Ui.dp(a, 4), Ui.dp(a, 12), Ui.dp(a, 4)); addView(optRow(a, name, "", SwitchView(a, on) { f(it) })) }
fun small(a: Context, s: String) = Ui.label(a, s, 13f, Ui.muted).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.15f); val q = Ui.dp(a, 10); setPadding(q, q, q, q) }
fun waiting(a: Context, s: String): LinearLayout = vbox(a).apply { gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, Ui.dp(a, 90), 0, Ui.dp(a, 60)); addView(ProgressBar(a)); addView(small(a, s)) }
/** a dark pill with white words, drawn on a picture */
fun pill(c: Canvas, s: String, x: Float, y: Float, d: Float) { val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 13 * d; typeface = Soft.face("SemiBold") ?: android.graphics.Typeface.DEFAULT_BOLD }; val w = p.measureText(s) + 24 * d; val r = RectF(x, y, x + w, y + 28 * d); p.color = 0xE6232733.toInt(); c.drawRoundRect(r, 14 * d, 14 * d, p); p.color = Color.WHITE; c.drawText(s, x + 12 * d, y + 14 * d - (p.ascent() + p.descent()) / 2, p) }
/** opens a picture away from the screen; null when that does not work */
fun pictureOf(a: Host, u: Uri, max: Int, then: (Bitmap?) -> Unit) { if (u == Uri.EMPTY) return; val app = a.applicationContext; bg { val b = try { Tools.load(app, u, max).let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, true) } } catch (_: Throwable) { null }; ui { if (!a.isDestroyed) then(b) } } }
/** keeps [make]'s picture beside the others and shows it */
fun keepNew(a: Host, base: String, make: () -> Bitmap) { val app = a.applicationContext; busy(a, "Saving", { _ -> val b = make(); val u = Tools.saveImage(app, b, base, false); b.recycle(); u }) { u -> Lib.load(app, true); a.toast("Saved as a new picture"); a.startActivity(Intent(a, ViewerActivity::class.java).setData(u)) } }
/** a copy, or in the place of the original, as the owner says; then the page closes */
fun keepEdited(a: Host, src: Uri, base: String, make: () -> Bitmap) = Saving.ask(a, src) { old -> val app = a.applicationContext; busy(a, "Saving", { _ -> val b = make(); val u = if (old != null) Saving.replace(app, old, b) else Tools.saveImage(app, b, base, false); b.recycle(); u }) { u -> Lib.load(app, true); a.toast(if (old != null) "The original is replaced. The old one is in the bin." else Saving.COPY); a.startActivity(Intent(a, ViewerActivity::class.java).setData(u)); a.finish() } }

// ───────────── a sheet of A4 paper, drawn in millimetres ─────────────

object A4 {
    const val W = 210f; const val H = 297f
    fun bitmap(dpi: Int, paint: (Canvas) -> Unit): Bitmap { val k = dpi / 25.4f; val b = Bitmap.createBitmap((W * k).toInt(), (H * k).toInt(), Bitmap.Config.ARGB_8888); Canvas(b).apply { drawColor(Color.WHITE); scale(k, k); paint(this) }; return b }
    /** a PDF page of the true size: a millimetre here is a millimetre on paper */
    fun pdf(to: File, paint: (Canvas) -> Unit) { val d = PdfDocument(); try { val p = d.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create()); p.canvas.scale(72 / 25.4f, 72 / 25.4f); paint(p.canvas); d.finishPage(p); to.outputStream().use { d.writeTo(it) } } finally { d.close() } }
    fun print(a: Host, name: String, paint: (Canvas) -> Unit) { val app = a.applicationContext; busy(a, "Getting the page ready", { _ -> val f = File(app.cacheDir, "print-a4.pdf"); pdf(f, paint); f }) { f -> Paperwork.pdf(a, name, PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).setMinMargins(PrintAttributes.Margins.NO_MARGINS).setResolution(PrintAttributes.Resolution("300", "300", 300, 300)).setColorMode(PrintAttributes.COLOR_MODE_COLOR).build()) { f.inputStream() } } }
    fun savePdf(a: Host, name: String, paint: (Canvas) -> Unit) = Act.ready(a) { Act.askName(a, "Save PDF", "$name ${Docs.stamp()}", "Name", "Save") { t -> val app = a.applicationContext; busy(a, "Saving", { _ -> Docs.make(app, t) { o -> pdf(o, paint) } }) { a.toast("The PDF is saved"); FileActivity.open(a, it) }; null } }
}
/** the sheet as it will come out of the printer */
@android.annotation.SuppressLint("ViewConstructor")
class PaperView(c: Context, private val part: Float = 0.72f, private val paint: (Canvas) -> Unit) : View(c) {
    /** told where on the sheet it was touched, in millimetres */
    var touched: ((Float, Float) -> Unit)? = null; private var tx = 0f; private var ty = 0f
    init { setBackgroundColor(Color.WHITE); rounded(this, 6); clipToOutline = true; elevation = Ui.dp(c, 6).toFloat(); isFocusable = true; setOnClickListener { touched?.invoke(tx * A4.W / width, ty * A4.H / height) } }
    @android.annotation.SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: android.view.MotionEvent): Boolean { tx = e.x; ty = e.y; return super.onTouchEvent(e) }
    override fun onMeasure(w: Int, h: Int) { val x = (MeasureSpec.getSize(w) * part).toInt(); setMeasuredDimension(x, (x * A4.H / A4.W).toInt()) }
    override fun onDraw(cv: Canvas) { cv.scale(width / A4.W, width / A4.W); paint(cv) }
}
fun LinearLayout.paper(v: PaperView) = addView(FrameLayout(context).apply { clipChildren = false; clipToPadding = false; setPadding(0, Ui.dp(context, 8), 0, Ui.dp(context, 14)); addView(v, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL)) }, LinearLayout.LayoutParams(-1, -2))
/** black and white with a little more contrast, as a copier does it */
val GREY = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f); postConcat(ColorMatrix(floatArrayOf(1.2f, 0f, 0f, 0f, -18f, 0f, 1.2f, 0f, 0f, -18f, 0f, 0f, 1.2f, 0f, -18f, 0f, 0f, 0f, 1f, 0f))) })
