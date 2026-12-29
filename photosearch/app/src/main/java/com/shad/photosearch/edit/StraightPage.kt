package com.shad.photosearch

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A tilted picture made straight: the lines in it say by how much, the hand can say it better. */
class StraightPage(private val a: Host, private val src: Uri) : Screen {
    override val title = "Auto straight"; private val box = vbox(a); override val view: View = scroll(a, box); private val before = TurnView(a, "Before"); private val after = TurnView(a, "After"); private val say = small(a, ""); private val hand = vbox(a); private var sure = false
    private val bar = SeekBar(a).apply { max = 300; contentDescription = "Turn"; Soft.seek(this) }
    init { box.addView(waiting(a, "Looking for the lines…")); pictureOf(a, src, 1800) { b -> if (b == null) { a.toast("This picture cannot be opened"); a.finish() } else bg { val t = look(b); ui { if (!a.isDestroyed) show(b, t) } } } }
    private fun look(b: Bitmap): Float { val k = min(1f, 512f / max(b.width, b.height)); val s = Bitmap.createScaledBitmap(b, max(8, (b.width * k).toInt()), max(8, (b.height * k).toInt()), true); val px = IntArray(s.width * s.height); s.getPixels(px, 0, s.width, 0, 0, s.width, s.height)
        val r = Tilt.of(FloatArray(px.size) { ((px[it] shr 16 and 255) * 0.3f + (px[it] shr 8 and 255) * 0.59f + (px[it] and 255) * 0.11f) }, s.width, s.height); return if (r.sure < SURE || abs(r.turn) < 0.3f) 0f else r.turn }
    internal fun show(b: Bitmap, t: Float) { box.removeAllViews(); before.pic = b; after.pic = b; after.turn = t; sure = t != 0f; box.addView(before); box.addView(View(a), LinearLayout.LayoutParams(1, Ui.dp(a, 16))); box.addView(after); box.addView(say); box.addView(hand)
        hand.addView(bar); hand.visibility = View.GONE; bar.progress = (t * 10).roundToInt() + 150; bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(s: SeekBar, v: Int, u: Boolean) { if (u) { after.turn = (v - 150) / 10f; tell() } }; override fun onStartTrackingTouch(s: SeekBar) {}; override fun onStopTrackingTouch(s: SeekBar) {} })
        box.addView(pair(a, "Turn by hand", "Save", first = { hand.visibility = if (hand.visibility == View.GONE) View.VISIBLE else View.GONE; tell() }, second = { save() })); tell() }
    private fun tell() { val t = after.turn; val s = if (abs(t) % 1f < 0.05f || abs(t) % 1f > 0.95f) abs(t).roundToInt().toString() else "%.1f".format(java.util.Locale.ENGLISH, abs(t)); say.text = if (t != 0f) "Turned by $s ${if (s == "1") "degree" else "degrees"}, edges cut" else if (hand.visibility == View.VISIBLE) "Pull the knob until it stands straight" else if (sure) "Not turned" else "No tilt was found. Turn it by hand if it leans" }
    private fun save() { val t = after.turn; if (t == 0f) { a.toast("Nothing is turned yet"); return }; val app = a.applicationContext; keepEdited(a, src, "Straight") { try { cut(Tools.load(app, src, 6000), t) } catch (_: OutOfMemoryError) { cut(Tools.load(app, src, 3600), t) } } }
    companion object { /** below this the lines say nothing clear, and a guess would make a straight picture crooked */ const val SURE = 1.2f
        /** turned, and as big as the part that is left, so nothing is blown up */
        fun cut(b: Bitmap, t: Float): Bitmap { val g = Tilt.grow(b.width.toFloat(), b.height.toFloat(), t); val o = Bitmap.createBitmap(max(1, (b.width / g).toInt()), max(1, (b.height / g).toInt()), Bitmap.Config.ARGB_8888); Canvas(o).drawBitmap(b, Matrix().apply { setTranslate(-b.width / 2f, -b.height / 2f); postRotate(t); postTranslate(o.width / 2f, o.height / 2f) }, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)); return o } }
}

/** a picture in a round frame of its own form, turned by some degrees and without empty corners */
@SuppressLint("ViewConstructor")
class TurnView(c: Context, private val word: String) : View(c) { var pic: Bitmap? = null; set(v) { field = v; requestLayout() }; var turn = 0f; set(v) { field = v; invalidate() }
    private val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG); private val d = resources.displayMetrics.density
    init { layoutParams = LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL }; rounded(this, 24); contentDescription = word }
    override fun onMeasure(w: Int, h: Int) { val b = pic; val most = resources.displayMetrics.heightPixels * 0.31f; var x = MeasureSpec.getSize(w).toFloat(); var y = if (b == null) most else x * b.height / b.width; if (y > most) { x *= most / y; y = most }; setMeasuredDimension(x.toInt(), y.toInt()) }
    override fun onDraw(cv: Canvas) { val b = pic ?: return; cv.save(); cv.clipPath(Path().apply { addRoundRect(0f, 0f, width.toFloat(), height.toFloat(), 24 * d, 24 * d, Path.Direction.CW) }); val k = width / b.width.toFloat() * Tilt.grow(b.width.toFloat(), b.height.toFloat(), turn); cv.drawBitmap(b, Matrix().apply { setTranslate(-b.width / 2f, -b.height / 2f); postScale(k, k); postRotate(turn); postTranslate(width / 2f, height / 2f) }, p); cv.restore(); pill(cv, word, 12 * d, 12 * d, d) }
}
