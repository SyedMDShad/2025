package com.shad.syed.core

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import android.widget.LinearLayout
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The icons of version 1.4: one line, round ends, drawn from numbers between -1 and 1. The same ones in the map's pages and in the tools. */
object Ico {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    /** [q]: half the size, in pixels; [lw]: how thick the line is, in pixels */
    fun draw(c: Canvas, n: String, x: Float, y: Float, q: Float, col: Int, lw: Float) {
        p.color = col; p.strokeWidth = lw
        fun line(vararg v: Double) { p.style = Paint.Style.STROKE; val a = Path(); for (i in v.indices step 2) { val u = x + v[i].toFloat() * q; val w = y + v[i + 1].toFloat() * q; if (i == 0) a.moveTo(u, w) else a.lineTo(u, w) }; c.drawPath(a, p) }
        fun fill(vararg v: Double) { p.style = Paint.Style.FILL; val a = Path(); for (i in v.indices step 2) { val u = x + v[i].toFloat() * q; val w = y + v[i + 1].toFloat() * q; if (i == 0) a.moveTo(u, w) else a.lineTo(u, w) }; a.close(); c.drawPath(a, p) }
        fun arc(a: Double, b: Double, r: Double, s: Int = 0, e: Int = 360) { p.style = Paint.Style.STROKE; val k = (r * q).toFloat() - lw / 2; val u = x + a.toFloat() * q; val w = y + b.toFloat() * q; if (e - s >= 360) c.drawCircle(u, w, k, p) else c.drawArc(RectF(u - k, w - k, u + k, w + k), s.toFloat(), (e - s).toFloat(), false, p) }
        fun box(a: Double, b: Double, w: Double, h: Double, r: Double) { p.style = Paint.Style.STROKE; val o = lw / 2; c.drawRoundRect(RectF(x + a.toFloat() * q + o, y + b.toFloat() * q + o, x + (a + w).toFloat() * q - o, y + (b + h).toFloat() * q - o), (r * q).toFloat(), (r * q).toFloat(), p) }
        fun dot(a: Double, b: Double, r: Double) { p.style = Paint.Style.FILL; c.drawCircle(x + a.toFloat() * q, y + b.toFloat() * q, (r * q).toFloat(), p) }
        fun solid(a: Double, b: Double, w: Double, h: Double, r: Double) { p.style = Paint.Style.FILL; c.drawRoundRect(RectF(x + a.toFloat() * q, y + b.toFloat() * q, x + (a + w).toFloat() * q, y + (b + h).toFloat() * q), (r * q).toFloat(), (r * q).toFloat(), p) }
        when (n) {
            "walk" -> { dot(.12, -.95, .23); line(.05, -.5, -.1, .2, .35, .55, .45, 1.05); line(-.1, .2, -.3, .65, -.65, 1.05); line(-.6, .05, -.45, -.35, .05, -.5, .35, -.1, .7, .02) }
            "bus" -> { box(-.8, -.95, 1.6, 1.65, .3); line(-.7, .1, .7, .1); dot(-.42, .4, .12); dot(.42, .4, .12); line(-.45, .75, -.45, 1.0); line(.45, .75, .45, 1.0) }
            "train" -> { box(-.7, -1.0, 1.4, 1.6, .35); line(-.6, -.1, .6, -.1); dot(-.35, .25, .11); dot(.35, .25, .11); line(-.4, .6, -.75, 1.0); line(.4, .6, .75, 1.0) }
            "more" -> { dot(-.75, .0, .2); dot(.0, .0, .2); dot(.75, .0, .2) }
            "map" -> { line(-1.0, -.6, -.35, -.9, .35, -.6, 1.0, -.9, 1.0, .6, .35, .9, -.35, .6, -1.0, .9, -1.0, -.6); line(-.35, -.9, -.35, .6); line(.35, -.6, .35, .9) }
            "apps" -> { box(-.95, -.95, .8, .8, .25); box(-.95, .15, .8, .8, .25); box(.15, -.95, .8, .8, .25); box(.15, .15, .8, .8, .25) }
            "replay" -> { arc(.0, .05, .9, -60, 215); line(.02, -.85, .5, -.75, .35, -.28); fill(-.25, -.35, .45, .05, -.25, .45) }
            "cup" -> { line(-.55, -.95, .55, -.95, .5, -.1, .2, .3, -.2, .3, -.5, -.1, -.55, -.95); arc(-.62, -.5, .36, 90, 270); arc(.62, -.5, .36, -90, 90); line(.0, .3, .0, .85); line(-.45, .9, .45, .9) }
            "taka" -> { arc(.0, .0, .98); p.style = Paint.Style.FILL; p.typeface = Soft.face("SemiBold"); p.textAlign = Paint.Align.CENTER; p.textSize = q * .88f; c.drawText("Tk", x, y + q * .33f, p) }
            "jam" -> { box(-.5, -1.0, 1.0, 2.0, .45); dot(.0, -.55, .2); dot(.0, .0, .2); dot(.0, .55, .2) }
            "sand" -> { line(-.65, -.95, .65, -.95); line(-.65, .95, .65, .95); line(-.5, -.95, -.45, -.45, .45, .45, .5, .95); line(.5, -.95, .45, -.45, -.45, .45, -.5, .95) }
            "year" -> { box(-.9, -.75, 1.8, 1.65, .28); line(-.8, -.2, .8, -.2); line(-.45, -1.0, -.45, -.55); line(.45, -1.0, .45, -.55); line(-.35, .35, -.08, .6, .42, .1) }
            "cal" -> { box(-.9, -.75, 1.8, 1.65, .28); line(-.8, -.2, .8, -.2); line(-.45, -1.0, -.45, -.55); line(.45, -1.0, .45, -.55) }
            "bd" -> line(-.55, -1.0, -.25, -.72, -.05, -.65, .02, -.35, .85, -.38, .6, .0, .32, .05, .55, .3, .85, 1.0, .45, .55, .25, .25, .08, .62, -.5, .72, -.52, .25, -.82, -.1, -.58, -.4, -.78, -.72, -.55, -1.0)
            "table" -> { box(-.95, -.8, 1.9, 1.6, .22); line(-.85, -.25, .85, -.25); line(-.85, .28, .85, .28); line(-.3, -.7, -.3, .7) }
            "sun" -> { arc(.0, .0, .5); for (i in 0..7) { val u = i * PI / 4; line(.75 * cos(u), .75 * sin(u), 1.02 * cos(u), 1.02 * sin(u)) } }
            "cloud" -> { arc(-.4, .15, .45, 90, 270); arc(.05, -.15, .5, 195, 350); arc(.5, .13, .42, -90, 90); line(-.4, .57, .5, .52) }
            "rain" -> { arc(-.4, -.1, .45, 90, 270); arc(.05, -.4, .5, 195, 350); arc(.5, -.12, .42, -90, 90); line(-.4, .35, .5, .3); line(-.35, .6, -.5, .95); line(.1, .6, -.05, .95); line(.55, .6, .4, .95) }
            "storm" -> { arc(.0, .0, .3); arc(-.1, -.1, .75, 190, 330); arc(.1, .1, .75, 10, 150) }
            "mic" -> { box(-.32, -1.0, .64, 1.2, .32); arc(.0, -.12, .68, 0, 180); line(.0, .56, .0, .95); line(-.3, .95, .3, .95) }
            "layers" -> { line(.0, -.9, .95, -.4, .0, .1, -.95, -.4, .0, -.9); line(-.95, .02, .0, .52, .95, .02); line(-.95, .42, .0, .92, .95, .42) }
            "share" -> { dot(.6, -.7, .26); dot(-.65, .0, .26); dot(.6, .7, .26); line(-.65, .0, .6, -.7); line(-.65, .0, .6, .7) }
            "bridge" -> { line(-1.0, .35, 1.0, .35); line(-.55, -.6, -.55, .75); line(.55, -.6, .55, .75); arc(.0, -1.25, .85, 40, 140); line(-1.0, .1, -.55, -.6); line(1.0, .1, .55, -.6) }
            "wave" -> for (b in listOf(-.45, .15, .75)) line(*DoubleArray(42) { i -> if (i % 2 == 0) -1 + i / 2 * .1 else b + .2 * sin(i / 2 * .628) })
            "drop" -> { line(.0, -1.0, .6, -.05); line(.0, -1.0, -.6, -.05); arc(.0, .25, .68, -25, 205) }
            "cross" -> { box(-.9, -.9, 1.8, 1.8, .35); line(.0, -.45, .0, .45); line(-.45, .0, .45, .0) }
            "aim" -> { arc(.0, .0, .62); dot(.0, .0, .24); line(.0, -1.0, .0, -.62); line(.0, 1.0, .0, .62); line(-1.0, .0, -.62, .0); line(1.0, .0, .62, .0) }
            "go" -> { line(-.75, .75, -.75, -.1, .6, -.1); line(.2, -.55, .7, -.1, .2, .35) }
            "flag" -> line(-.55, 1.0, -.55, -.95, .75, -.5, -.55, .0)
            "bars" -> for ((i, h) in listOf(.8, 1.7, 1.2).withIndex()) solid(-.85 + i * .65, .85 - h, .38, h, .19)
            "tel" -> line(-.75, -.9, -.3, -.95, -.1, -.35, -.4, -.1, .15, .45, .4, .12, .98, .35, .9, .8, .5, .98, -.35, .45, -.9, -.35, -.75, -.9)
            "flame" -> { line(.05, -1.0, .2, -.45, .6, -.05, .68, .35, .45, .8, .0, .98, -.45, .8, -.68, .35, -.55, -.1, -.3, .1, -.2, -.5, .05, -1.0); line(.0, .35, .2, .6, .0, .8, -.2, .6, .0, .35) }
            "food" -> { line(-.75, -.95, -.75, -.35); line(-.45, -.95, -.45, .95); line(-.15, -.95, -.15, -.35); line(-.75, -.35, -.15, -.35); line(.5, .95, .5, -.95, .8, -.55, .8, .1, .5, .1) }
            "bolt" -> line(.2, -1.0, -.65, .15, .0, .15, -.2, 1.0, .65, -.15, .0, -.15, .2, -1.0)
            "shield" -> line(.0, -1.0, .85, -.65, .85, .1, .0, 1.0, -.85, .1, -.85, -.65, .0, -1.0)
            "route" -> { dot(-.75, .7, .25); dot(.75, -.7, .25); line(-.5, .7, .35, .7, .35, .0, -.35, .0, -.35, -.7, .5, -.7) }
            "clock" -> { arc(.0, .0, .98); line(.0, -.5, .0, .05, .38, .3) }
            "bell" -> { line(-.95, .6, .95, .6); line(-.65, .55, -.65, -.1); line(.65, .55, .65, -.1); arc(.0, -.1, .72, 180, 360); line(-.25, .95, .25, .95) }
            "gauge" -> { arc(.0, .3, 1.05, 180, 360); line(.0, .3, .5, -.3); dot(.0, .3, .16) }
            "spot" -> { arc(.0, -.25, .72, 150, 390); line(-.6, .1, .0, 1.0, .6, .1); arc(.0, -.25, .3) }
            "find" -> { arc(-.15, -.15, .78); line(.42, .42, 1.0, 1.0) }
            "sliders" -> for ((b, k) in listOf(-.65 to -.3, .0 to .35, .65 to -.3)) { line(-1.0, b, k - .27, b); line(k + .27, b, 1.0, b); arc(k, b, .3) }
            "get" -> { line(.0, -.95, .0, .35); line(-.5, -.12, .0, .38, .5, -.12); line(-.8, .55, -.8, .9, .8, .9, .8, .55) }
            "down" -> line(-.7, -.35, .0, .35, .7, -.35)
            "up" -> line(-.7, .35, .0, -.35, .7, .35)
            "right" -> line(-.35, -.7, .35, .0, -.35, .7)
            "back" -> line(.4, -.9, -.5, .0, .4, .9)
            "minus" -> line(-.8, .0, .8, .0)
            "plus" -> { line(-.8, .0, .8, .0); line(.0, -.8, .0, .8) }
            "check" -> line(-.8, .05, -.2, .65, .85, -.6)
            "close" -> { line(-.65, -.65, .65, .65); line(.65, -.65, -.65, .65) }
            "swap" -> { line(-.45, .8, -.45, -.8); line(-.85, -.4, -.45, -.8, -.05, -.4); line(.45, -.8, .45, .8); line(.05, .4, .45, .8, .85, .4) }
            "play" -> fill(-.5, -.85, .9, .0, -.5, .85)
            "pause" -> { solid(-.7, -.85, .5, 1.7, .15); solid(.2, -.85, .5, 1.7, .15) }
            "grip" -> for (a in listOf(-.4, .4)) for (b in listOf(-.7, .0, .7)) dot(a, b, .2)
            "pen" -> { line(-.85, .9, -.75, .4, .5, -.85, .9, -.45, -.35, .8, -.85, .9) }
            else -> box(-.8, -.8, 1.6, 1.6, .3)
        }
    }
}

/** One of the [Ico] icons as a view. */
class IcoView(c: Context, private var kind: String, private var col: Int, size: Int = 24, /** half the size of the drawing in dp */ private val q: Float = size * 0.4f, private val lw: Float = 1.9f) : View(c) {
    init { layoutParams = LinearLayout.LayoutParams(Ui.dp(c, size), Ui.dp(c, size)) }
    fun set(k: String, c: Int) { kind = k; col = c; invalidate() }
    override fun onDraw(c: Canvas) { val d = resources.displayMetrics.density; Ico.draw(c, kind, width / 2f, height / 2f, q * d, col, lw * d) }
}
