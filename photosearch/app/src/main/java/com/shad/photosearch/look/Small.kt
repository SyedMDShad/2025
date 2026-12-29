package com.shad.photosearch

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** the round-cornered tile behind the icon of a headline */
fun iconTile(a: Context, kind: String, ink: Int = Ui.accent, size: Int = 34): View = android.widget.FrameLayout(a).apply { val col = if (ink == Ui.accent) Boxy.ink(kind) else ink; val s = Ui.dp(a, size); layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = Ui.dp(a, 12) }
    background = if (Soft.on) Soft.recessed(Ui.dp(a, 11).toFloat(), 3f) else Ui.roundBg(a, Look.alpha(col, if (Ui.dark) 0x2B else 0x1C), minOf(11, AppTheme.look?.radius ?: 11), 0); addView(IconView(a, kind, col, size * 6 / 10), android.widget.FrameLayout.LayoutParams(Ui.dp(a, size * 6 / 10), Ui.dp(a, size * 6 / 10), Gravity.CENTER)) }

/** nothing to show yet: a quiet icon and one sentence */
fun empty(a: Host, icon: String, text: String, good: Boolean = false): View = hbox(a).apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8)); addView(IconView(a, icon, if (good) Ui.good else Ui.muted, 20).apply { alpha = 0.8f; (layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(a, 10) }); addView(thin(a, text, 13.5f, if (good) Ui.good else Ui.muted).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }) }

/** grey lines in the shape of a list while it is being read */
class Skeleton(c: Context, private val rows: Int = 3) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private var an: ValueAnimator? = null
    init { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(c, 52 * rows)); contentDescription = "Loading" }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); an = ValueAnimator.ofFloat(0.35f, 0.85f).apply { duration = 750; repeatMode = ValueAnimator.REVERSE; repeatCount = 14; addUpdateListener { alpha = it.animatedValue as Float }; start() } }
    override fun onDetachedFromWindow() { an?.cancel(); super.onDetachedFromWindow() }
    override fun onDraw(cv: Canvas) { val d = resources.displayMetrics.density; p.color = Ui.track; for (i in 0 until rows) { val y = (i * 52 + 8) * d; cv.drawRoundRect(RectF(0f, y, 34 * d, y + 34 * d), 10 * d, 10 * d, p); cv.drawRoundRect(RectF(46 * d, y + 3 * d, 46 * d + (width - 46 * d) * (0.55f - i * 0.08f), y + 14 * d), 5 * d, 5 * d, p); cv.drawRoundRect(RectF(46 * d, y + 21 * d, 46 * d + (width - 46 * d) * 0.32f, y + 30 * d), 4 * d, 4 * d, p) } }
}

/** a page that fades out at the bottom, so no edge of a card shows under the floating bar */
class FadeScroll(c: Context) : Roll(c) { init { isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(Ui.dp(c, 58)) }; override fun getTopFadingEdgeStrength() = 0f; override fun getBottomFadingEdgeStrength() = 1f }
