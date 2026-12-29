package com.shad.photosearch

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import com.shad.syed.core.*
import kotlin.math.abs

/** The line under a film: where it stands, and the part that is played again and again. */
class FilmBar(c: Context, private val begin: () -> Unit, private val move: (Float) -> Unit, private val end: (Float) -> Unit) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val d = resources.displayMetrics.density; private var held = false; var at = 0f; private set; var a = -1f; var b = -1f; var ink = 0xFFB7F34D.toInt()
    init { isFocusable = true; contentDescription = "Where the film stands" }
    fun put(t: Float) { if (held || abs(t - at) < 0.0002f) return; at = t.coerceIn(0f, 1f); invalidate() }
    fun marks(x: Float, y: Float) { a = x; b = y; invalidate() }
    private fun of(e: MotionEvent) = ((e.x - 12 * d) / (width - 24 * d)).coerceIn(0f, 1f)
    @SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { held = true; parent.requestDisallowInterceptTouchEvent(true); begin(); at = of(e); move(at) }; MotionEvent.ACTION_MOVE -> if (held) { at = of(e); move(at) }; MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (held) { held = false; end(at) } }; invalidate(); return true }
    override fun onDraw(c: Canvas) { val y = height / 2f; val l = 12 * d; val w = width - 2 * l; val h = if (held) 3.4f * d else 2.2f * d; p.color = 0x4DFFFFFF; c.drawRoundRect(l, y - h, l + w, y + h, h, h, p); if (a >= 0) { p.color = 0x80FFFFFF.toInt(); c.drawRect(l + w * a, y - h, l + w * (if (b > a) b else at.coerceAtLeast(a)), y + h, p) }; p.color = ink; c.drawRoundRect(l, y - h, l + w * at, y + h, h, h, p); p.color = Color.WHITE; c.drawCircle(l + w * at, y, (if (held) 10 else 7) * d, p) }
}
