package com.shad.photosearch

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import kotlin.math.abs

/** The signs of the camera's tools, our own drawings. */
@SuppressLint("ViewConstructor", "RestrictedApi")
class Sign(c: Context, kind: String, tint: Int, size: Int, fill: Boolean = false) : View(c) { private val path: Path = androidx.core.graphics.PathParser.createPathFromPathData(ALL[kind] ?: ""); private val fine = Matrix(); private val out = Path()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint; style = if (fill) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE; strokeWidth = 1.7f * resources.displayMetrics.density; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    init { layoutParams = LinearLayout.LayoutParams(Ui.dp(c, size), Ui.dp(c, size)) }
    override fun onDraw(c: Canvas) { fine.setScale(width / 24f, height / 24f); path.transform(fine, out); c.drawPath(out, p) }
    companion object { val ALL = mapOf("star" to "M12,3.5 L14.6,9 L20.5,9.7 L16.1,13.7 L17.3,19.6 L12,16.6 L6.7,19.6 L7.9,13.7 L3.5,9.7 L9.4,9Z", "split" to "M4,6 h16 v12 h-16Z M12,3 v18", "down" to "M12,4 V15 M7,10.5 L12,15.5 L17,10.5 M5,20 H19", "chev" to "M6,9 L12,15 L18,9", "reset" to "M5,12 a7.5,7.5 0 1 0 2.5,-5.6 M5,3.5 V8.5 H10", "none" to "M12,4 a8,8 0 1 0 .01,0 M6.5,6.5 L17.5,17.5", "skin" to "M12,3.5 C15,8 18,11 18,14.5 a6,6 0 0 1 -12,0 C6,11 9,8 12,3.5Z", "bright" to "M12,8 a4,4 0 1 0 .01,0 M12,2.5 v2 M12,19.5 v2 M2.5,12 h2 M19.5,12 h2 M5.3,5.3 l1.4,1.4 M17.3,17.3 l1.4,1.4 M5.3,18.7 l1.4,-1.4 M17.3,6.7 l1.4,-1.4", "pore" to "M12,3.5 a8.5,8.5 0 1 0 .01,0 M9,10 h.01 M14,8.5 h.01 M15.5,13 h.01 M11,14 h.01 M8.5,15.5 h.01 M13.5,17 h.01", "marks" to "M5,19 L14.5,9.5 M17,3 v5 M14.5,5.5 h5 M7,5 v3 M5.5,6.5 h3 M19,14 v3 M17.5,15.5 h3", "clear" to "M12,3.5 a8.5,8.5 0 0 1 0,17 M12,3.5 h.01 M7.5,4.8 h.01 M4.6,8 h.01 M3.5,12 h.01 M4.6,16 h.01 M7.5,19.2 h.01 M12,20.5 h.01", "fslim" to "M8,4 C7,12 8,17 12,20 C16,17 17,12 16,4 M2,11 h4 l-1.6,-1.6 M6,11 l-1.6,1.6 M22,11 h-4 l1.6,-1.6 M18,11 l1.6,1.6", "fsmall" to "M12,6.5 c4,0 5,3 4.6,6 c-.4,3 -2.4,5 -4.6,5 s-4.2,-2 -4.6,-5 c-.4,-3 .6,-6 4.6,-6Z M3,3 l3,3 M21,3 l-3,3 M3,21 l3,-3 M21,21 l-3,-3", "cheek" to "M6,4 C5,12 7,17 12,20 C17,17 19,12 18,4 M8,10 c1.5,0 2,1.5 1.6,3 M16,10 c-1.5,0 -2,1.5 -1.6,3", "jaw" to "M5,5 C5,13 8,19 12,19 C16,19 19,13 19,5 M9,13 h6 M10.5,11.5 L9,13 l1.5,1.5 M13.5,11.5 L15,13 l-1.5,1.5", "chin" to "M5,4 C5,12 8,16 12,16 C16,16 19,12 19,4 M12,22 v-3.5 M10,20 L12,18.4 L14,20", "fore" to "M6,20 V12 a6,6 0 0 1 12,0 V20 M12,2 v5 M10,3.8 L12,2 L14,3.8 M9,13 h6", "lash" to "M3,10 c1.5,3 5.5,3 7,0 M14,10 c1.5,3 5.5,3 7,0 M4,13 l-1,2 M6.5,13.5 v2.3 M9,13 l1,2 M15,13 l-1,2 M17.5,13.5 v2.3 M20,13 l1,2 M12,3 v3 M10.5,4.5 h3", "bags" to "M3,8 c1.5,3 5.5,3 7,0 M14,8 c1.5,3 5.5,3 7,0 M4,15 c1.4,1.6 3.6,1.6 5,0 M15,15 c1.4,1.6 3.6,1.6 5,0", "brow" to "M3,12 c2,-3.5 5,-4 7,-2.5 M21,12 c-2,-3.5 -5,-4 -7,-2.5 M4,16 c1.5,2 4,2 5.5,0 M14.5,16 c1.5,2 4,2 5.5,0", "nose" to "M10,4 C10,10 7,14 7.5,16.5 C8,18.5 10,17.5 12,19 C14,17.5 16,18.5 16.5,16.5 C17,14 14,10 14,4 M1.5,11 h3.6 M22.5,11 h-3.6", "smile" to "M4,10 C6,17 18,17 20,10 M4,10 C9,12.5 15,12.5 20,10", "teeth" to "M7,4 C4,4 4,9 5.5,12 C6.5,15 6.5,20 8.5,20 C10.5,20 10,14.5 12,14.5 C14,14.5 13.5,20 15.5,20 C17.5,20 17.5,15 18.5,12 C20,9 20,4 17,4 C15,4 14,5 12,5 C10,5 9,4 7,4Z", "lips" to "M3,12 C7,7.5 10,7.5 12,9 C14,7.5 17,7.5 21,12 C17,18 7,18 3,12Z M3,12 C9,13.4 15,13.4 21,12") } }

/** A sheet that a finger pushes up or down; what scrolls inside keeps its own way. */
@SuppressLint("ViewConstructor")
class Push2(c: Context, private val up: () -> Unit, private val down: () -> Unit) : LinearLayout(c) { private var x = 0f; private var y = 0f; private var done = false; private val far = 26 * resources.displayMetrics.density
    init { orientation = VERTICAL; isClickable = true }
    private fun free(v: View, e: MotionEvent, way: Int): Boolean { if (v !== this && v.canScrollVertically(way)) return false; if (v is ViewGroup) for (i in v.childCount - 1 downTo 0) { val k = v.getChildAt(i); if (k.visibility != VISIBLE) continue; val at = IntArray(2); k.getLocationOnScreen(at); if (e.rawX >= at[0] && e.rawX < at[0] + k.width && e.rawY >= at[1] && e.rawY < at[1] + k.height) return free(k, e, way) }; return true }
    private fun look(e: MotionEvent): Boolean { when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { x = e.rawX; y = e.rawY; done = false }
            MotionEvent.ACTION_MOVE -> { val dy = e.rawY - y; if (!done && abs(dy) > far && abs(dy) > abs(e.rawX - x) * 1.4f && free(this, e, if (dy < 0) 1 else -1)) { done = true; if (dy < 0) up() else down(); return true } } }; return done }
    override fun onInterceptTouchEvent(e: MotionEvent) = look(e)
    @SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { look(e); return true } }

/** The sticker over the live picture. */
class Deco(c: Context) : View(c) { var art: Bitmap? = null; var sticker: Sticker? = null; var map: FaceMap? = null; private val k = Matrix()
    fun put(s: Sticker?, b: Bitmap?) { sticker = s; art = b; invalidate() }
    override fun onDraw(c: Canvas) { val s = sticker ?: return; val b = art ?: return; s.draw(c, b, map, width.toFloat(), height.toFloat(), k) } }
