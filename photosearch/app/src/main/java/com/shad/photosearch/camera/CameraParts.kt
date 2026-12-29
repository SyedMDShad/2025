package com.shad.photosearch

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.widget.FrameLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import kotlin.math.abs

/** Keeps the shape of the photo: width to height, standing. */
class Frame(c: Context) : FrameLayout(c) { var ratio = 4f / 3; set(v) { field = v; requestLayout() }
    override fun onMeasure(w: Int, h: Int) { val x = MeasureSpec.getSize(w); val y = (x * ratio).toInt().coerceAtMost(MeasureSpec.getSize(h).takeIf { it > 0 } ?: Int.MAX_VALUE); super.onMeasure(MeasureSpec.makeMeasureSpec(x, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(y, MeasureSpec.EXACTLY)) } }

/** What lies over the live picture: lines, the level, the ring where it is sharp, the count down. */
class Glare(c: Context) : View(c) { private val d = resources.displayMetrics.density; private val p = Paint(Paint.ANTI_ALIAS_FLAG); var lines = false; var tilt = Float.NaN; var square = false; /** the left half is as it was */ var split = false; var count = 0; private var fx = -1f; private var fy = 0f; private var at = 0L; var light = 0f; val ring get() = fx >= 0 && System.currentTimeMillis() - at < 3500
    fun focus(x: Float, y: Float) { fx = x; fy = y; light = 0f; at = System.currentTimeMillis(); invalidate() }
    fun lit(v: Float) { light = v; at = System.currentTimeMillis(); invalidate() }
    override fun onDraw(c: Canvas) { val w = width.toFloat(); val h = height.toFloat(); var t = 0f; var b = h
        if (square) { val g = (h - w) / 2; p.style = Paint.Style.FILL; p.color = 0xD9000000.toInt(); c.drawRect(0f, 0f, w, g, p); c.drawRect(0f, h - g, w, h, p); t = g; b = h - g }
        if (split) { p.style = Paint.Style.FILL; p.color = Color.WHITE; c.drawRect(w / 2 - d, t, w / 2 + d, b, p); p.textSize = 13 * d; p.textAlign = Paint.Align.CENTER; for ((x, s) in listOf(54 * d to "Before", w - 54 * d to "After")) { p.color = 0x80000000.toInt(); c.drawRoundRect(RectF(x - 36 * d, t + 14 * d, x + 36 * d, t + 44 * d), 15 * d, 15 * d, p); p.color = Color.WHITE; c.drawText(s, x, t + 33.5f * d, p) } }
        p.style = Paint.Style.STROKE
        if (lines) { p.color = 0x66FFFFFF; p.strokeWidth = d; for (k in 1..2) { c.drawLine(w * k / 3, t, w * k / 3, b, p); c.drawLine(0f, t + (b - t) * k / 3, w, t + (b - t) * k / 3, p) }
            if (!tilt.isNaN() && abs(tilt) < 12) { val ok = abs(tilt) < 0.7f; p.strokeWidth = 2 * d; p.color = if (ok) Dark.ACC else 0xCCFFFFFF.toInt(); c.save(); c.rotate(if (ok) 0f else tilt, w / 2, (t + b) / 2); c.drawLine(w / 2 - 46 * d, (t + b) / 2, w / 2 + 46 * d, (t + b) / 2, p); c.restore() } }
        if (ring) { p.color = Dark.ACC; p.strokeWidth = 1.8f * d; val r = 36 * d; c.drawRoundRect(RectF(fx - r, fy - r, fx + r, fy + r), 14 * d, 14 * d, p); val x = if (fx > w * 0.75f) fx - r - 18 * d else fx + r + 18 * d; p.color = 0x88FFFFFF.toInt(); c.drawLine(x, fy - r, x, fy + r, p); p.style = Paint.Style.FILL; p.color = Dark.ACC; c.drawCircle(x, fy - light * r, 6 * d, p); postInvalidateDelayed(400) }
        if (count > 0) { p.style = Paint.Style.FILL; p.color = Color.WHITE; p.textAlign = Paint.Align.CENTER; p.textSize = 120 * d; p.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD); p.setShadowLayer(18 * d, 0f, 0f, 0x88000000.toInt()); c.drawText("$count", w / 2, h / 2 + 42 * d, p); p.clearShadowLayer() } } }

/** The round button: white for a photo, red for a video, a square while it records. */
class Shutter(c: Context) : View(c) { private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val d = resources.displayMetrics.density; var red = false; set(v) { field = v; invalidate() }; var going = false; set(v) { field = v; invalidate() }; var part = 0f; set(v) { field = v; invalidate() }
    init { isFocusable = true; contentDescription = "Take the picture"; Ui.pressable(this) }
    override fun onDraw(c: Canvas) { val x = width / 2f; val y = height / 2f; val r = minOf(x, y) - 3 * d; p.style = Paint.Style.STROKE; p.strokeWidth = 4 * d; p.color = Color.WHITE; c.drawCircle(x, y, r, p); if (part > 0) { p.color = Dark.ACC; p.strokeCap = Paint.Cap.ROUND; c.drawArc(RectF(x - r, y - r, x + r, y + r), -90f, 360 * part, false, p) }; p.style = Paint.Style.FILL; p.color = if (red) 0xFFFF3B30.toInt() else Color.WHITE; if (going) { val q = r * 0.42f; c.drawRoundRect(RectF(x - q, y - q, x + q, y + q), 7 * d, 7 * d, p) } else c.drawCircle(x, y, r - 7 * d, p) } }
