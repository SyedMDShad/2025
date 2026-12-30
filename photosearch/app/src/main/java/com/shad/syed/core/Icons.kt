package com.shad.syed.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import java.util.Calendar
import java.util.Date
import java.util.TimeZone
import kotlin.math.*

class IconView(c: Context, var kind: String, var tint: Int = Ui.text, sizeDp: Int = 24) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val f = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    init { layoutParams = LinearLayout.LayoutParams(Ui.dp(c, sizeDp), Ui.dp(c, sizeDp)) }
    fun set(k: String, t: Int) { kind = k; tint = t; invalidate() }
    private fun rr(c: Canvas, l: Float, t: Float, r: Float, b: Float, rad: Float = 2.5f) = c.drawRoundRect(RectF(l, t, r, b), rad, rad, p)
    private fun ln(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float) = c.drawLine(x1, y1, x2, y2, p)
    private fun number(c: Canvas, s: String) { f.textSize = 7.6f; f.textAlign = Paint.Align.CENTER; f.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); c.drawText(s, 12f, 15.8f, f) }
    /** lines, arcs and boxes measured from the middle: 1 = as far as a sign reaches */
    private fun un(c: Canvas, vararg v: Float) { val pa = Path(); for (i in v.indices step 2) { val x = 12f + v[i] * Q; val y = 12f + v[i + 1] * Q; if (i == 0) pa.moveTo(x, y) else pa.lineTo(x, y) }; c.drawPath(pa, p) }
    private fun ua(c: Canvas, x: Float, y: Float, r: Float, from: Float = 0f, to: Float = 360f) = c.drawArc(RectF(12f + (x - r) * Q, 12f + (y - r) * Q, 12f + (x + r) * Q, 12f + (y + r) * Q), from, to - from, false, p)
    private fun ur(c: Canvas, x: Float, y: Float, w: Float, h: Float, r: Float) = c.drawRoundRect(RectF(12f + x * Q, 12f + y * Q, 12f + (x + w) * Q, 12f + (y + h) * Q), r * Q, r * Q, p)
    private val Q = 8.6f
    override fun onDraw(c: Canvas) {
        val s = width / 24f; c.scale(s, s); p.color = tint; f.color = tint; p.strokeWidth = 1.8f
        when (kind) {
            "home" -> { val pa = Path(); pa.moveTo(3f, 11f); pa.lineTo(12f, 3.5f); pa.lineTo(21f, 11f); c.drawPath(pa, p); val b = Path(); b.moveTo(5.5f, 9.5f); b.lineTo(5.5f, 20f); b.lineTo(18.5f, 20f); b.lineTo(18.5f, 9.5f); c.drawPath(b, p); ln(c, 10f, 20f, 10f, 14f); ln(c, 14f, 20f, 14f, 14f); ln(c, 10f, 14f, 14f, 14f) }
            "erase" -> { un(c, -.95f, .25f, .1f, -.8f, .85f, -.05f, -.1f, .9f, -.5f, .9f, -.95f, .45f, -.95f, .25f); un(c, -.4f, -.3f, .35f, .45f); un(c, .1f, .95f, .95f, .95f) }
            "level" -> { ur(c, -1f, -.5f, 2f, 1f, .3f); ua(c, 0f, 0f, .25f); un(c, -.9f, .95f, .9f, .95f) }
            "passport" -> { ur(c, -.8f, -1f, 1.6f, 2f, .25f); ua(c, 0f, -.25f, .32f); ua(c, 0f, .75f, .52f, 200f, 340f) }
            "twotimes" -> { ur(c, -1f, -.8f, 2f, 1.6f, .25f); un(c, 0f, -1.05f, 0f, 1.05f); un(c, -.65f, 0f, -.35f, 0f); un(c, .35f, 0f, .65f, 0f); un(c, .5f, -.15f, .5f, .15f) }
            "guest" -> { ua(c, 0f, -.45f, .45f); ua(c, 0f, 1.05f, .9f, 190f, 350f) }
            "shield" -> { val pa = Path(); pa.moveTo(12f, 3f); pa.lineTo(19.5f, 5.8f); pa.lineTo(19.5f, 11.5f); pa.cubicTo(19.5f, 16.5f, 16f, 19.6f, 12f, 21.2f); pa.cubicTo(8f, 19.6f, 4.5f, 16.5f, 4.5f, 11.5f); pa.lineTo(4.5f, 5.8f); pa.close(); c.drawPath(pa, p); ln(c, 12f, 8.2f, 12f, 12.6f); c.drawCircle(12f, 15.9f, 1.15f, f) }
            "drop" -> { val pa = Path(); pa.moveTo(12f, 3f); pa.cubicTo(14.5f, 6.8f, 18.5f, 10.8f, 18.5f, 14.8f); pa.cubicTo(18.5f, 18.6f, 15.6f, 21f, 12f, 21f); pa.cubicTo(8.4f, 21f, 5.5f, 18.6f, 5.5f, 14.8f); pa.cubicTo(5.5f, 10.8f, 9.5f, 6.8f, 12f, 3f); pa.close(); c.drawPath(pa, p) }
            "ask" -> { val pa = Path(); pa.moveTo(7.5f, 8.3f); pa.cubicTo(7.5f, 2.4f, 16.5f, 2.4f, 16.5f, 8.2f); pa.cubicTo(16.5f, 11.6f, 12f, 11.8f, 12f, 15.4f); c.drawPath(pa, p); c.drawCircle(12f, 19.8f, 1.25f, f) }
            "usb" -> { ur(c, -.4f, -1f, .8f, .65f, .1f); ur(c, -.65f, -.35f, 1.3f, 1.35f, .25f) }
            "pie" -> { ua(c, 0f, 0f, .95f); un(c, 0f, -.95f, 0f, 0f, .8f, .5f) }
            "idcard" -> { ur(c, -1f, -.7f, 2f, 1.4f, .25f); ua(c, -.45f, -.1f, .22f); ua(c, -.45f, .5f, .32f, 205f, 335f); un(c, .15f, -.2f, .65f, -.2f); un(c, .15f, .2f, .65f, .2f) }
            "moveto" -> { un(c, -1f, .75f, -1f, -.75f, -.3f, -.75f, 0f, -.4f, 1f, -.4f, 1f, .75f, -1f, .75f); un(c, -.35f, .2f, .4f, .2f); un(c, .15f, -.05f, .4f, .2f, .15f, .45f) }
            "rename" -> { un(c, -.9f, -.7f, .2f, -.7f); un(c, -.35f, -.7f, -.35f, .7f); un(c, .35f, .7f, 1f, .7f); un(c, .6f, .1f, .6f, .7f) }
            "columns" -> { ur(c, -1f, -1f, .9f, 2f, .2f); ur(c, .1f, -1f, .9f, .9f, .2f); ur(c, .1f, .1f, .9f, .9f, .2f) }
            "playring" -> { ua(c, 0f, 0f, 1f); val t = Path(); t.moveTo(12f - .28f * Q, 12f - .45f * Q); t.lineTo(12f + .5f * Q, 12f); t.lineTo(12f - .28f * Q, 12f + .45f * Q); t.close(); c.drawPath(t, f) }
            "recring" -> { ua(c, 0f, 0f, 1f); c.drawCircle(12f, 12f, .45f * Q, f) }
            "smaller" -> { un(c, -1f, -.2f, -.2f, -.2f, -.2f, -1f); un(c, -.2f, -.2f, -1f, -1f); un(c, 1f, .2f, .2f, .2f, .2f, 1f); un(c, .2f, .2f, 1f, 1f) }
            "mic" -> { ur(c, -.38f, -1f, .76f, 1.25f, .38f); ua(c, 0f, -.05f, .75f, 20f, 160f); un(c, 0f, .7f, 0f, 1f) }
            "say" -> { un(c, -1f, -.8f, 1f, -.8f, 1f, .45f, -.2f, .45f, -.65f, .95f, -.65f, .45f, -1f, .45f, -1f, -.8f); un(c, -.45f, -.3f, .45f, -.3f); un(c, -.45f, .05f, .15f, .05f) }
            "points" -> { for (y in listOf(-.65f, 0f, .65f)) { c.drawCircle(12f - .85f * Q, 12f + y * Q, .13f * Q, f); un(c, -.4f, y, 1f, y) } }
            "secure" -> { val pa = Path(); pa.moveTo(3f, 18f); pa.lineTo(3f, 6f); pa.quadTo(3f, 5f, 4f, 5f); pa.lineTo(9f, 5f); pa.lineTo(11f, 7.5f); pa.lineTo(20f, 7.5f); pa.quadTo(21f, 7.5f, 21f, 8.5f); pa.lineTo(21f, 18f); pa.quadTo(21f, 19f, 20f, 19f); pa.lineTo(4f, 19f); pa.quadTo(3f, 19f, 3f, 18f); c.drawPath(pa, p); c.drawCircle(12f, 12f, 1.5f, p); ln(c, 12f, 13.6f, 12f, 16f) }
            "folder" -> { val pa = Path(); pa.moveTo(3f, 18f); pa.lineTo(3f, 6f); pa.quadTo(3f, 5f, 4f, 5f); pa.lineTo(9f, 5f); pa.lineTo(11f, 7.5f); pa.lineTo(20f, 7.5f); pa.quadTo(21f, 7.5f, 21f, 8.5f); pa.lineTo(21f, 18f); pa.quadTo(21f, 19f, 20f, 19f); pa.lineTo(4f, 19f); pa.quadTo(3f, 19f, 3f, 18f); c.drawPath(pa, p) }
            "screen" -> { rr(c, 3f, 4f, 21f, 16f); ln(c, 8f, 20f, 16f, 20f); ln(c, 12f, 16f, 12f, 20f) }
            "apps" -> { rr(c, 4f, 4f, 10.5f, 10.5f, 2f); rr(c, 13.5f, 4f, 20f, 10.5f, 2f); rr(c, 4f, 13.5f, 10.5f, 20f, 2f); rr(c, 13.5f, 13.5f, 20f, 20f, 2f) }
            "tools" -> { ln(c, 4f, 7f, 20f, 7f); ln(c, 4f, 12f, 20f, 12f); ln(c, 4f, 17f, 20f, 17f); f.color = AppTheme.look?.solid ?: if (Ui.dark) 0xFF0B0F1A.toInt() else 0xFFFFFFFF.toInt(); for ((x, y) in listOf(9f to 7f, 15f to 12f, 8f to 17f)) { c.drawCircle(x, y, 2.4f, f); c.drawCircle(x, y, 2.4f, p) } }
            "keyboard" -> { rr(c, 2.5f, 6f, 21.5f, 18f, 2.5f); for (x in listOf(6.5f, 10f, 13.5f, 17f)) c.drawCircle(x, 10f, 0.9f, f); ln(c, 7f, 14.5f, 17f, 14.5f) }
            "hand" -> { ln(c, 9f, 11f, 9f, 5.5f); ln(c, 12f, 11f, 12f, 4.5f); ln(c, 15f, 11f, 15f, 5.5f); ln(c, 18f, 12f, 18f, 8f); ln(c, 6f, 13.5f, 6f, 11f); val pa = Path(); pa.moveTo(6f, 13.5f); pa.quadTo(6f, 20f, 12f, 20.5f); pa.quadTo(18f, 20f, 18f, 12f); c.drawPath(pa, p) }
            "mouse" -> { val pa = Path(); pa.moveTo(6f, 3f); pa.lineTo(6f, 19f); pa.lineTo(10f, 15.5f); pa.lineTo(13.5f, 21f); pa.lineTo(16f, 19.8f); pa.lineTo(12.6f, 14.5f); pa.lineTo(18f, 14f); pa.close(); c.drawPath(pa, p) }
            "rclick" -> { rr(c, 6f, 3f, 18f, 21f, 6f); ln(c, 12f, 3f, 12f, 11f); ln(c, 6f, 11f, 18f, 11f); c.drawRect(12f, 4f, 17.5f, 10.5f, f) }
            "rotate" -> { c.drawArc(RectF(4f, 4f, 20f, 20f), 200f, 250f, false, p); ln(c, 17f, 3f, 18.8f, 7.2f); ln(c, 18.8f, 7.2f, 14.5f, 8.5f) }
            "expand" -> { ln(c, 4f, 9f, 4f, 4f); ln(c, 4f, 4f, 9f, 4f); ln(c, 20f, 9f, 20f, 4f); ln(c, 20f, 4f, 15f, 4f); ln(c, 4f, 15f, 4f, 20f); ln(c, 4f, 20f, 9f, 20f); ln(c, 20f, 15f, 20f, 20f); ln(c, 20f, 20f, 15f, 20f) }
            "keys" -> { rr(c, 3f, 5f, 10.5f, 11f, 1.5f); rr(c, 13.5f, 5f, 21f, 11f, 1.5f); rr(c, 3f, 14f, 21f, 19f, 1.5f) }
            "search" -> { c.drawCircle(10.5f, 10.5f, 6f, p); ln(c, 15f, 15f, 20f, 20f) }
            "sort" -> { ln(c, 4.5f, 7f, 19.5f, 7f); ln(c, 4.5f, 12f, 14.5f, 12f); ln(c, 4.5f, 17f, 9.5f, 17f) }
            "list3" -> { ln(c, 5f, 8f, 19f, 8f); ln(c, 5f, 12f, 19f, 12f); ln(c, 5f, 16f, 19f, 16f) }
            "list" -> { ln(c, 5f, 7f, 19f, 7f); ln(c, 5f, 12f, 19f, 12f); ln(c, 5f, 17f, 19f, 17f) }
            "more" -> { for (y in listOf(6f, 12f, 18f)) c.drawCircle(12f, y, 1.7f, f) }
            "back" -> { ln(c, 15f, 5f, 8f, 12f); ln(c, 8f, 12f, 15f, 19f) }
            "calendar" -> { rr(c, 3.5f, 5f, 20.5f, 20.5f, 3.5f); ln(c, 3.5f, 10f, 20.5f, 10f); ln(c, 8f, 2.8f, 8f, 6.6f); ln(c, 16f, 2.8f, 16f, 6.6f) }
            "people" -> { c.drawCircle(9f, 8.5f, 3.4f, p); c.drawArc(RectF(2.8f, 14f, 15.2f, 26f), 180f, 180f, false, p); c.drawArc(RectF(12.6f, 5.4f, 18.8f, 11.6f), 260f, 190f, false, p); c.drawArc(RectF(11f, 14.3f, 21.4f, 25.7f), 285f, 75f, false, p) }
            "clock" -> { c.drawCircle(12f, 12f, 8.5f, p); ln(c, 12f, 7f, 12f, 12f); ln(c, 12f, 12f, 16f, 14f) }
            "share" -> { ln(c, 8f, 18f, 8f, 6f); ln(c, 4f, 10f, 8f, 5.5f); ln(c, 12f, 10f, 8f, 5.5f); ln(c, 16f, 6f, 16f, 18f); ln(c, 12f, 14f, 16f, 18.5f); ln(c, 20f, 14f, 16f, 18.5f) }
            "net" -> { c.drawArc(RectF(2.5f, 4f, 21.5f, 22f), 215f, 110f, false, p); c.drawArc(RectF(6f, 8.5f, 18f, 20f), 215f, 110f, false, p); c.drawCircle(12f, 17.5f, 1.4f, f) }
            "hotspot" -> { c.drawCircle(12f, 12f, 2f, f); c.drawArc(RectF(7f, 7f, 17f, 17f), 135f, 90f, false, p); c.drawArc(RectF(7f, 7f, 17f, 17f), 315f, 90f, false, p); c.drawArc(RectF(3.5f, 3.5f, 20.5f, 20.5f), 135f, 90f, false, p); c.drawArc(RectF(3.5f, 3.5f, 20.5f, 20.5f), 315f, 90f, false, p); ln(c, 12f, 14f, 12f, 21f) }
            "sys" -> { rr(c, 6f, 6f, 18f, 18f, 2f); for (x in listOf(9f, 12f, 15f)) { ln(c, x, 3f, x, 6f); ln(c, x, 18f, x, 21f) }; for (y in listOf(9f, 12f, 15f)) { ln(c, 3f, y, 6f, y); ln(c, 18f, y, 21f, y) } }
            "usage" -> { ln(c, 5f, 20f, 5f, 12f); ln(c, 12f, 20f, 12f, 5f); ln(c, 19f, 20f, 19f, 9f); ln(c, 3f, 20f, 21f, 20f) }
            "phone" -> { rr(c, 7f, 2.5f, 17f, 21.5f, 2.6f); ln(c, 10.5f, 18.5f, 13.5f, 18.5f) }
            "mac" -> { rr(c, 4.5f, 5f, 19.5f, 15.5f, 1.8f); ln(c, 2.5f, 19f, 21.5f, 19f) }
            "up" -> { ln(c, 12f, 19f, 12f, 6f); ln(c, 6f, 11.5f, 12f, 5.5f); ln(c, 18f, 11.5f, 12f, 5.5f) }
            "upload" -> { ln(c, 12f, 15f, 12f, 4f); ln(c, 7f, 8.5f, 12f, 3.8f); ln(c, 17f, 8.5f, 12f, 3.8f); ln(c, 4f, 19f, 20f, 19f) }
            "download" -> { ln(c, 12f, 4f, 12f, 15f); ln(c, 7f, 10.5f, 12f, 15.2f); ln(c, 17f, 10.5f, 12f, 15.2f); ln(c, 4f, 19f, 20f, 19f) }
            "plus" -> { ln(c, 12f, 5f, 12f, 19f); ln(c, 5f, 12f, 19f, 12f) }
            "video" -> { rr(c, 3f, 5f, 21f, 19f, 3f); val t = Path(); t.moveTo(10f, 9f); t.lineTo(16f, 12f); t.lineTo(10f, 15f); t.close(); c.drawPath(t, f) }
            "audio" -> { c.drawCircle(8f, 17f, 3f, p); ln(c, 11f, 17f, 11f, 5f); ln(c, 11f, 5f, 18f, 7f); ln(c, 18f, 7f, 18f, 10f) }
            "image" -> { rr(c, 3f, 4.5f, 21f, 19.5f, 3f); c.drawCircle(8.5f, 9.5f, 1.8f, p); val m = Path(); m.moveTo(4f, 18f); m.lineTo(10f, 12f); m.lineTo(14f, 16f); m.lineTo(16.5f, 13.5f); m.lineTo(20f, 17f); c.drawPath(m, p) }
            "archive" -> { rr(c, 3.5f, 4.5f, 20.5f, 9f, 1.5f); rr(c, 5f, 9f, 19f, 20f, 1.5f); ln(c, 10f, 13f, 14f, 13f) }
            "doc" -> { val pa = Path(); pa.moveTo(6f, 3f); pa.lineTo(14f, 3f); pa.lineTo(19f, 8f); pa.lineTo(19f, 21f); pa.lineTo(6f, 21f); pa.close(); c.drawPath(pa, p); ln(c, 14f, 3f, 14f, 8f); ln(c, 14f, 8f, 19f, 8f); ln(c, 9f, 13f, 16f, 13f); ln(c, 9f, 17f, 16f, 17f) }
            "app" -> { rr(c, 4f, 4f, 20f, 20f, 5f); c.drawCircle(12f, 12f, 3f, p) }
            "mosque" -> { c.drawArc(RectF(6f, 6f, 18f, 18f), 180f, 180f, false, p); ln(c, 6f, 12f, 6f, 20f); ln(c, 18f, 12f, 18f, 20f); ln(c, 3f, 20f, 21f, 20f); ln(c, 12f, 3f, 12f, 6f) }
            "bolt" -> { val pa = Path(); pa.moveTo(13f, 2.5f); pa.lineTo(5f, 13.5f); pa.lineTo(11f, 13.5f); pa.lineTo(10f, 21.5f); pa.lineTo(19f, 10f); pa.lineTo(13f, 10f); pa.close(); c.drawPath(pa, p) }
            "speed" -> { c.drawArc(RectF(3f, 5f, 21f, 23f), 180f, 180f, false, p); ln(c, 12f, 14f, 16.5f, 8.5f); c.drawCircle(12f, 14f, 1.5f, f) }
            "steps" -> { c.drawOval(RectF(5f, 3f, 10f, 11f), p); c.drawOval(RectF(14f, 9f, 19f, 17f), p); c.drawCircle(7.5f, 14f, 1.6f, f); c.drawCircle(16.5f, 20f, 1.6f, f) }
            "noise" -> { for ((i, h) in listOf(4f, 9f, 14f, 9f, 5f).withIndex()) { val x = 4f + i * 4f; ln(c, x, 12f - h / 2, x, 12f + h / 2) } }
            "gauge" -> { c.drawArc(RectF(3f, 4f, 21f, 22f), 150f, 240f, false, p); ln(c, 12f, 13f, 7.5f, 9f); c.drawCircle(12f, 13f, 1.5f, f) }
            "saver" -> { c.drawCircle(12f, 12f, 8.5f, p); ln(c, 6f, 18f, 18f, 6f); ln(c, 12f, 7f, 12f, 11f); ln(c, 10f, 9f, 14f, 9f) }
            "weather" -> { c.drawCircle(9f, 9f, 3.5f, p); val pa = Path(); pa.moveTo(7f, 19f); pa.lineTo(18f, 19f); pa.quadTo(22f, 19f, 21f, 15f); pa.quadTo(20f, 11.5f, 16.5f, 12.5f); pa.quadTo(15f, 9f, 11.5f, 10.5f); pa.quadTo(8f, 12f, 9f, 15f); pa.quadTo(5f, 15f, 5.5f, 17.5f); pa.quadTo(6f, 19f, 7f, 19f); c.drawPath(pa, p) }
            "compass" -> { c.drawCircle(12f, 12f, 9f, p); val pa = Path(); pa.moveTo(15.5f, 8.5f); pa.lineTo(13f, 13f); pa.lineTo(8.5f, 15.5f); pa.lineTo(11f, 11f); pa.close(); c.drawPath(pa, f) }
            "vault" -> { rr(c, 3.5f, 4f, 20.5f, 20f, 2.5f); c.drawCircle(12f, 12f, 3.5f, p); ln(c, 12f, 8.5f, 12f, 10f); ln(c, 6f, 20f, 6f, 21.5f); ln(c, 18f, 20f, 18f, 21.5f) }
            "intruder" -> { c.drawCircle(12f, 8.5f, 3.8f, p); c.drawArc(RectF(4.5f, 14f, 19.5f, 26f), 180f, 180f, false, p); ln(c, 18f, 3f, 21f, 6f); ln(c, 21f, 3f, 18f, 6f) }
            "theft" -> { val pa = Path(); pa.moveTo(12f, 3f); pa.lineTo(19.5f, 6f); pa.quadTo(19.5f, 16f, 12f, 21f); pa.quadTo(4.5f, 16f, 4.5f, 6f); pa.close(); c.drawPath(pa, p); ln(c, 12f, 8f, 12f, 13f); c.drawCircle(12f, 16f, 1f, f) }
            "kids" -> { c.drawCircle(12f, 12f, 8.5f, p); c.drawCircle(9f, 10f, 1.1f, f); c.drawCircle(15f, 10f, 1.1f, f); c.drawArc(RectF(8f, 11f, 16f, 17f), 20f, 140f, false, p) }
            "notiflog" -> { val pa = Path(); pa.moveTo(6f, 17f); pa.lineTo(6f, 11f); pa.quadTo(6f, 5f, 12f, 5f); pa.quadTo(18f, 5f, 18f, 11f); pa.lineTo(18f, 17f); pa.close(); c.drawPath(pa, p); ln(c, 4.5f, 17f, 19.5f, 17f); ln(c, 10.5f, 20f, 13.5f, 20f) }
            "recorder" -> { rr(c, 3f, 7f, 15.5f, 17f, 2.5f); val pa = Path(); pa.moveTo(15.5f, 10.5f); pa.lineTo(21f, 7.5f); pa.lineTo(21f, 16.5f); pa.lineTo(15.5f, 13.5f); c.drawPath(pa, p); c.drawCircle(7f, 10.5f, 1.2f, f) }
            "fakecall" -> { val pa = Path(); pa.moveTo(6f, 3.5f); pa.lineTo(9.5f, 3.5f); pa.lineTo(10.5f, 8f); pa.lineTo(8.5f, 9.5f); pa.quadTo(10f, 13.5f, 14.5f, 15.5f); pa.lineTo(16f, 13.5f); pa.lineTo(20.5f, 14.5f); pa.lineTo(20.5f, 18f); pa.quadTo(20.5f, 20.5f, 18f, 20.5f); pa.quadTo(3.5f, 19f, 3.5f, 6f); pa.quadTo(3.5f, 3.5f, 6f, 3.5f); c.drawPath(pa, p) }
            "alarm" -> { c.drawCircle(12f, 13f, 7.5f, p); ln(c, 12f, 9f, 12f, 13f); ln(c, 12f, 13f, 15f, 15f); ln(c, 3.5f, 6f, 6.5f, 3.5f); ln(c, 20.5f, 6f, 17.5f, 3.5f) }
            "silent" -> { val pa = Path(); pa.moveTo(6f, 17f); pa.lineTo(6f, 11f); pa.quadTo(6f, 5f, 12f, 5f); pa.quadTo(18f, 5f, 18f, 11f); pa.lineTo(18f, 17f); pa.close(); c.drawPath(pa, p); ln(c, 4f, 4f, 20f, 20f) }
            "links" -> { c.drawRoundRect(RectF(3f, 9f, 13f, 15f), 3f, 3f, p); c.drawRoundRect(RectF(11f, 9f, 21f, 15f), 3f, 3f, p) }
            "zip" -> { rr(c, 5f, 3f, 19f, 21f, 2f); for (y in listOf(5f, 8f, 11f)) { ln(c, 11f, y, 12.5f, y); ln(c, 12.5f, y + 1.5f, 14f, y + 1.5f) }; rr(c, 10.5f, 13f, 14f, 17f, 1f) }
            "download" -> { ln(c, 12f, 4f, 12f, 15f); ln(c, 7.5f, 10.5f, 12f, 15f); ln(c, 16.5f, 10.5f, 12f, 15f); ln(c, 4.5f, 19.5f, 19.5f, 19.5f) }
            "noiseclean" -> { for ((x, h) in listOf(4f to 3f, 8f to 7f, 12f to 10f, 16f to 6f, 20f to 3f)) ln(c, x, 12f - h, x, 12f + h) }
            "wall" -> { rr(c, 3f, 4f, 21f, 20f, 2.5f); val pa = Path(); pa.moveTo(3.5f, 17f); pa.lineTo(9f, 11f); pa.lineTo(13f, 15f); pa.lineTo(16f, 12f); pa.lineTo(20.5f, 16.5f); c.drawPath(pa, p); c.drawCircle(16f, 8f, 1.5f, f) }
            "print" -> { rr(c, 7f, 3f, 17f, 8f, 1f); rr(c, 3f, 8f, 21f, 16f, 2f); rr(c, 7f, 13f, 17f, 21f, 1f) }
            "clone" -> { rr(c, 3f, 3f, 14f, 14f, 2.5f); rr(c, 10f, 10f, 21f, 21f, 2.5f) }
            "privacy" -> { rr(c, 8f, 3f, 16f, 13f, 4f); c.drawArc(RectF(5f, 8f, 19f, 17f), 0f, 180f, false, p); ln(c, 12f, 17f, 12f, 21f) }
            "missed" -> { val pa = Path(); pa.moveTo(6f, 3.5f); pa.lineTo(9.5f, 3.5f); pa.lineTo(10.5f, 8f); pa.lineTo(8.5f, 9.5f); pa.quadTo(10f, 13.5f, 14.5f, 15.5f); pa.lineTo(16f, 13.5f); pa.lineTo(20.5f, 14.5f); pa.lineTo(20.5f, 18f); pa.quadTo(20.5f, 20.5f, 18f, 20.5f); pa.quadTo(3.5f, 19f, 3.5f, 6f); pa.quadTo(3.5f, 3.5f, 6f, 3.5f); c.drawPath(pa, p); ln(c, 15f, 4f, 20f, 9f); ln(c, 20f, 4f, 15f, 9f) }
            "band" -> { for (k in 0..3) { val x = 4f + k * 5f; c.drawRoundRect(RectF(x, 18f - k * 4.5f, x + 3f, 21f), 1f, 1f, f) }; c.drawCircle(19f, 5f, 2.5f, p) }
            "dns" -> { c.drawCircle(12f, 12f, 9f, p); c.drawOval(RectF(8f, 3f, 16f, 21f), p); ln(c, 3f, 12f, 21f, 12f) }
            "heart" -> { val pa = Path(); pa.moveTo(12f, 20f); pa.cubicTo(2f, 13f, 3f, 4f, 8.5f, 4.5f); pa.quadTo(11f, 5f, 12f, 7.5f); pa.quadTo(13f, 5f, 15.5f, 4.5f); pa.cubicTo(21f, 4f, 22f, 13f, 12f, 20f); c.drawPath(pa, p) }
            "signal" -> { for (k in 0..3) { val x = 4f + k * 5f; c.drawRoundRect(RectF(x, 18f - k * 4.5f, x + 3f, 21f), 1f, 1f, f) } }
            "lock" -> { c.drawRoundRect(RectF(5f, 11f, 19f, 21f), 2.5f, 2.5f, p); val pa = Path(); pa.moveTo(8f, 11f); pa.lineTo(8f, 7.5f); pa.cubicTo(8f, 2.5f, 16f, 2.5f, 16f, 7.5f); pa.lineTo(16f, 11f); c.drawPath(pa, p); ln(c, 12f, 15f, 12f, 17f) }
            "quake" -> { val pa = Path(); pa.moveTo(2f, 13f); pa.lineTo(6f, 13f); pa.lineTo(8f, 8f); pa.lineTo(11f, 18f); pa.lineTo(14f, 5f); pa.lineTo(16.5f, 15f); pa.lineTo(18f, 13f); pa.lineTo(22f, 13f); c.drawPath(pa, p) }
            "update" -> { c.drawArc(RectF(3.5f, 3.5f, 20.5f, 20.5f), 300f, 300f, false, p); ln(c, 18.6f, 3.6f, 18.9f, 7.6f); ln(c, 18.9f, 7.6f, 15f, 7.9f); ln(c, 12f, 8f, 12f, 15.5f); ln(c, 9f, 12.8f, 12f, 15.8f); ln(c, 15f, 12.8f, 12f, 15.8f) }
            "settings", "gear" -> { c.drawCircle(12f, 12f, 3.1f, p); val pa = Path(); for (k in 0 until 8) { fun at(r: Double, deg: Double) { val an = Math.toRadians(k * 45.0 + deg); val x = (12 + r * Math.cos(an)).toFloat(); val y = (12 + r * Math.sin(an)).toFloat(); if (pa.isEmpty) pa.moveTo(x, y) else pa.lineTo(x, y) }; at(7.0, -14.0); at(9.4, -9.0); at(9.4, 9.0); at(7.0, 14.0) }; pa.close(); c.drawPath(pa, p) }
            "select" -> { c.drawCircle(12f, 12f, 8.6f, p); ln(c, 8.2f, 12.3f, 11f, 15f); ln(c, 11f, 15f, 16f, 9.4f) }
            "ram" -> { rr(c, 4f, 7f, 20f, 17f, 1.5f); for (x in listOf(7f, 10.5f, 14f, 17.5f)) { ln(c, x, 4f, x, 7f); ln(c, x, 17f, x, 20f) } }
            "moon" -> { val pa = Path(); pa.moveTo(14f, 3.5f); pa.cubicTo(8f, 6f, 8.5f, 15.5f, 19.5f, 15.5f); pa.cubicTo(17f, 21.5f, 4f, 22f, 4f, 12f); pa.cubicTo(4f, 7f, 8.5f, 3.2f, 14f, 3.5f); pa.close(); c.drawPath(pa, p) }
            "heat" -> { c.drawArc(RectF(9f, 2.5f, 15f, 8.5f), 180f, 180f, false, p); ln(c, 9f, 5.5f, 9f, 13.2f); ln(c, 15f, 5.5f, 15f, 13.2f); c.drawArc(RectF(7f, 12.2f, 17f, 21.8f), 308f, 284f, false, p); ln(c, 12f, 8f, 12f, 16.5f); c.drawRoundRect(RectF(10.2f, 15.2f, 13.8f, 18.8f), 1.8f, 1.8f, f) }
            "battery" -> { rr(c, 3f, 7f, 19f, 17f, 2f); ln(c, 21f, 10.5f, 21f, 13.5f); c.drawRect(5.5f, 9.5f, 12f, 14.5f, f) }
            "dial" -> { for (r in 0..3) for (k in 0..2) if (r < 3 || k == 1) c.drawCircle(6.5f + k * 5.5f, 4.5f + r * 5f, 1.5f, f) }
            "trash" -> { ln(c, 4f, 6.5f, 20f, 6.5f); ln(c, 9.5f, 3.5f, 14.5f, 3.5f); val pa = Path(); pa.moveTo(6f, 6.5f); pa.lineTo(7f, 20.5f); pa.lineTo(17f, 20.5f); pa.lineTo(18f, 6.5f); c.drawPath(pa, p); ln(c, 10f, 10.5f, 10.3f, 16.5f); ln(c, 14f, 10.5f, 13.7f, 16.5f) }
            "play" -> { val t = Path(); t.moveTo(8f, 5f); t.lineTo(19f, 12f); t.lineTo(8f, 19f); t.close(); c.drawPath(t, f); c.drawPath(t, p) }
            "pause" -> { c.drawRoundRect(RectF(6.5f, 5f, 10f, 19f), 1.2f, 1.2f, f); c.drawRoundRect(RectF(14f, 5f, 17.5f, 19f), 1.2f, 1.2f, f) }
            "camera" -> { rr(c, 2.5f, 7f, 21.5f, 20f, 3f); c.drawCircle(12f, 13.5f, 4f, p); val t = Path(); t.moveTo(8f, 7f); t.lineTo(9.6f, 4.2f); t.lineTo(14.4f, 4.2f); t.lineTo(16f, 7f); c.drawPath(t, p) }
            "chevron" -> { ln(c, 9f, 5.5f, 15.5f, 12f); ln(c, 15.5f, 12f, 9f, 18.5f) }
            "next" -> { val t = Path(); t.moveTo(6f, 5.5f); t.lineTo(15.5f, 12f); t.lineTo(6f, 18.5f); t.close(); c.drawPath(t, f); ln(c, 18f, 6f, 18f, 18f) }
            "prev" -> { val t = Path(); t.moveTo(18f, 5.5f); t.lineTo(8.5f, 12f); t.lineTo(18f, 18.5f); t.close(); c.drawPath(t, f); ln(c, 6f, 6f, 6f, 18f) }
            "hearton" -> { val pa = Path(); pa.moveTo(12f, 20f); pa.cubicTo(2f, 13f, 3f, 4f, 8.5f, 4.5f); pa.quadTo(11f, 5f, 12f, 7.5f); pa.quadTo(13f, 5f, 15.5f, 4.5f); pa.cubicTo(21f, 4f, 22f, 13f, 12f, 20f); c.drawPath(pa, f); c.drawPath(pa, p) }
            "check" -> { ln(c, 5f, 12.5f, 10f, 17.5f); ln(c, 10f, 17.5f, 19.5f, 7f) }
            "close" -> { ln(c, 6f, 6f, 18f, 18f); ln(c, 18f, 6f, 6f, 18f) }
            "info" -> { c.drawCircle(12f, 12f, 9f, p); ln(c, 12f, 11f, 12f, 16.5f); c.drawCircle(12f, 7.8f, 1.1f, f) }
            "edit" -> { val pa = Path(); pa.moveTo(4f, 20f); pa.lineTo(5f, 15.5f); pa.lineTo(16f, 4.5f); pa.lineTo(19.5f, 8f); pa.lineTo(8.5f, 19f); pa.close(); c.drawPath(pa, p); ln(c, 13.5f, 7f, 17f, 10.5f) }
            "give" -> { val pa = Path(); pa.moveTo(13f, 5f); pa.lineTo(20.5f, 11.5f); pa.lineTo(13f, 18f); pa.lineTo(13f, 14.3f); pa.cubicTo(8.6f, 14.1f, 5.6f, 15.6f, 3.5f, 19f); pa.cubicTo(4f, 13.2f, 7.4f, 9.2f, 13f, 8.7f); pa.close(); c.drawPath(pa, p) }
            "send" -> { ln(c, 12f, 15f, 12f, 3.5f); ln(c, 8f, 7.5f, 12f, 3.5f); ln(c, 16f, 7.5f, 12f, 3.5f); val pa = Path(); pa.moveTo(8f, 10f); pa.lineTo(5f, 10f); pa.lineTo(5f, 20.5f); pa.lineTo(19f, 20.5f); pa.lineTo(19f, 10f); pa.lineTo(16f, 10f); c.drawPath(pa, p) }
            "dots" -> { for (x in listOf(5.5f, 12f, 18.5f)) c.drawCircle(x, 12f, 1.8f, f) }
            "restore" -> { c.drawArc(RectF(4f, 4f, 20f, 20f), 250f, 290f, false, p); ln(c, 9.3f, 2.6f, 8.6f, 5f); ln(c, 8.6f, 5f, 11.2f, 6f); ln(c, 12f, 8f, 12f, 12.5f); ln(c, 12f, 12.5f, 15f, 14f) }
            "cloud" -> { val pa = Path(); pa.moveTo(7f, 18.5f); pa.lineTo(17.5f, 18.5f); pa.cubicTo(22f, 18.5f, 22.5f, 12f, 17.8f, 11.6f); pa.cubicTo(17f, 5f, 8.5f, 4.5f, 7.5f, 10.5f); pa.cubicTo(2f, 10.5f, 2f, 18.5f, 7f, 18.5f); c.drawPath(pa, p) }
            "wand" -> { ln(c, 4f, 20f, 13.5f, 10.5f); val pa = Path(); pa.moveTo(17f, 2.5f); pa.lineTo(18f, 5.5f); pa.lineTo(21f, 6.5f); pa.lineTo(18f, 7.5f); pa.lineTo(17f, 10.5f); pa.lineTo(16f, 7.5f); pa.lineTo(13f, 6.5f); pa.lineTo(16f, 5.5f); pa.close(); c.drawPath(pa, p); ln(c, 7f, 4f, 7f, 8f); ln(c, 5f, 6f, 9f, 6f) }
            "cut" -> { c.drawCircle(6.5f, 6.5f, 2.6f, p); c.drawCircle(6.5f, 17.5f, 2.6f, p); ln(c, 8.6f, 8f, 20f, 17f); ln(c, 8.6f, 16f, 20f, 7f) }
            "code" -> { rr(c, 4f, 4f, 10f, 10f, 1f); rr(c, 14f, 4f, 20f, 10f, 1f); rr(c, 4f, 14f, 10f, 20f, 1f); c.drawRect(14f, 14f, 17f, 17f, f); c.drawRect(17f, 17f, 20f, 20f, f) }
            "broom" -> { ln(c, 18.5f, 3.5f, 12.5f, 11f); val pa = Path(); pa.moveTo(9f, 9.5f); pa.lineTo(15.5f, 14f); pa.quadTo(14f, 20f, 9.5f, 20.5f); pa.lineTo(4f, 16.5f); pa.quadTo(8f, 14.5f, 9f, 9.5f); pa.close(); c.drawPath(pa, p) }
            "squeeze" -> { rr(c, 8f, 4f, 16f, 20f, 2f); ln(c, 1.8f, 12f, 5.5f, 12f); ln(c, 22.2f, 12f, 18.5f, 12f); ln(c, 4f, 10f, 5.8f, 12f); ln(c, 4f, 14f, 5.8f, 12f); ln(c, 20f, 10f, 18.2f, 12f); ln(c, 20f, 14f, 18.2f, 12f) }
            "words" -> { rr(c, 2.8f, 5f, 21.2f, 19f, 3f); ln(c, 6.5f, 11f, 10f, 11f); ln(c, 13f, 11f, 17.5f, 11f); ln(c, 6.5f, 15f, 13.5f, 15f); ln(c, 16.5f, 15f, 17.5f, 15f) }
            "window" -> { rr(c, 2.8f, 4.5f, 21.2f, 19.5f, 3f); c.drawRoundRect(RectF(11.5f, 11f, 18.8f, 17f), 1.4f, 1.4f, f) }
            "size" -> { rr(c, 2.8f, 5f, 21.2f, 19f, 3f); ln(c, 6.5f, 11f, 6.5f, 8.7f); ln(c, 6.5f, 8.7f, 9f, 8.7f); ln(c, 17.5f, 13f, 17.5f, 15.3f); ln(c, 17.5f, 15.3f, 15f, 15.3f) }
            "screenturn" -> { val pa = Path(); pa.moveTo(8.5f, 3.2f); pa.lineTo(3.2f, 8.5f); pa.lineTo(15.5f, 20.8f); pa.lineTo(20.8f, 15.5f); pa.close(); c.drawPath(pa, p); c.drawArc(RectF(8f, 2.5f, 21.5f, 16f), 285f, 70f, false, p); c.drawArc(RectF(2.5f, 8f, 16f, 21.5f), 105f, 70f, false, p) }
            "unlock" -> { c.drawRoundRect(RectF(5f, 11f, 19f, 21f), 2.5f, 2.5f, p); val pa = Path(); pa.moveTo(8f, 11f); pa.lineTo(8f, 7.5f); pa.cubicTo(8f, 2.5f, 15f, 2.2f, 15.8f, 6f); c.drawPath(pa, p); ln(c, 12f, 15f, 12f, 17f) }
            "volume" -> { val pa = Path(); pa.moveTo(3.5f, 9.5f); pa.lineTo(7f, 9.5f); pa.lineTo(11.5f, 5.5f); pa.lineTo(11.5f, 18.5f); pa.lineTo(7f, 14.5f); pa.lineTo(3.5f, 14.5f); pa.close(); c.drawPath(pa, p); c.drawArc(RectF(10f, 8f, 17f, 16f), 300f, 120f, false, p); c.drawArc(RectF(9f, 5f, 21f, 19f), 305f, 110f, false, p) }
            "mute" -> { val pa = Path(); pa.moveTo(3.5f, 9.5f); pa.lineTo(7f, 9.5f); pa.lineTo(11.5f, 5.5f); pa.lineTo(11.5f, 18.5f); pa.lineTo(7f, 14.5f); pa.lineTo(3.5f, 14.5f); pa.close(); c.drawPath(pa, p); ln(c, 15.5f, 9.5f, 20.5f, 14.5f); ln(c, 20.5f, 9.5f, 15.5f, 14.5f) }
            "sun" -> { c.drawCircle(12f, 12f, 4f, p); for (k in 0 until 8) { val a = Math.toRadians(k * 45.0); ln(c, (12 + 6.8 * cos(a)).toFloat(), (12 + 6.8 * sin(a)).toFloat(), (12 + 9 * cos(a)).toFloat(), (12 + 9 * sin(a)).toFloat()) } }
            "ten-" -> { c.drawArc(RectF(3.5f, 4.5f, 20.5f, 21.5f), 270f, 292f, false, p); ln(c, 11.6f, 4.5f, 14.8f, 1.8f); ln(c, 11.6f, 4.5f, 14.8f, 7.2f); number(c, "10") }
            "ten+" -> { c.drawArc(RectF(3.5f, 4.5f, 20.5f, 21.5f), 270f, -292f, false, p); ln(c, 12.4f, 4.5f, 9.2f, 1.8f); ln(c, 12.4f, 4.5f, 9.2f, 7.2f); number(c, "10") }
            "sliders" -> { for ((x, y) in listOf(5.5f to 14f, 12f to 8f, 18.5f to 13f)) { ln(c, x, 4f, x, y - 2.4f); ln(c, x, y + 2.4f, x, 20f); c.drawCircle(x, y, 2.3f, p) } }
            "repeat", "repeatone" -> { val a = Path(); a.moveTo(4f, 11.5f); a.lineTo(4f, 9.5f); a.quadTo(4f, 6.5f, 7f, 6.5f); a.lineTo(19.5f, 6.5f); c.drawPath(a, p); ln(c, 16.8f, 3.8f, 19.8f, 6.5f); ln(c, 19.8f, 6.5f, 16.8f, 9.2f); val b = Path(); b.moveTo(20f, 12.5f); b.lineTo(20f, 14.5f); b.quadTo(20f, 17.5f, 17f, 17.5f); b.lineTo(4.5f, 17.5f); c.drawPath(b, p); ln(c, 7.2f, 14.8f, 4.2f, 17.5f); ln(c, 4.2f, 17.5f, 7.2f, 20.2f); if (kind == "repeatone") { ln(c, 10.8f, 10.8f, 12.3f, 9.8f); ln(c, 12.3f, 9.8f, 12.3f, 14.4f) } }
            "shuffle" -> { val a = Path(); a.moveTo(3.5f, 7f); a.lineTo(6.5f, 7f); a.cubicTo(11.5f, 7f, 11.5f, 17f, 16.5f, 17f); a.lineTo(20f, 17f); c.drawPath(a, p); val b = Path(); b.moveTo(3.5f, 17f); b.lineTo(6.5f, 17f); b.cubicTo(11.5f, 17f, 11.5f, 7f, 16.5f, 7f); b.lineTo(20f, 7f); c.drawPath(b, p); ln(c, 17.6f, 4.4f, 20.3f, 7f); ln(c, 20.3f, 7f, 17.6f, 9.6f); ln(c, 17.6f, 14.4f, 20.3f, 17f); ln(c, 20.3f, 17f, 17.6f, 19.6f) }
            "queue" -> { ln(c, 4f, 6f, 20f, 6f); ln(c, 4f, 11f, 13f, 11f); ln(c, 4f, 16f, 13f, 16f); val t = Path(); t.moveTo(16f, 11f); t.lineTo(21f, 14.5f); t.lineTo(16f, 18f); t.close(); c.drawPath(t, f); c.drawPath(t, p) }
            "timer" -> { c.drawCircle(12f, 13.2f, 7.8f, p); ln(c, 9.8f, 2.6f, 14.2f, 2.6f); ln(c, 12f, 13.2f, 12f, 9f); ln(c, 12f, 13.2f, 14.6f, 14.8f) }
            "down" -> { ln(c, 5.5f, 9f, 12f, 15.5f); ln(c, 12f, 15.5f, 18.5f, 9f) }
            else -> rr(c, 4f, 4f, 20f, 20f)
        }
    }
}

class SegControl(ctx: Context, private val labels: List<Pair<String, String>>, start: Int, private val onSelect: (Int) -> Unit) : LinearLayout(ctx) {
    private var sel = start
    init {
        orientation = HORIZONTAL; background = if (Soft.on) Ui.roundBg(ctx, Ui.track, 99) else Ui.glass(ctx, 99, Ui.track)
        val q = Ui.dp(ctx, if (Soft.on) 4 else 3); setPadding(q, q, q, q); redraw()
    }
    fun select(i: Int) { sel = i; redraw() }
    private fun redraw() {
        removeAllViews()
        labels.forEachIndexed { i, (icon, name) ->
            val on = i == sel
            addView(LinearLayout(context).apply {
                orientation = HORIZONTAL; gravity = Gravity.CENTER; layoutParams = LayoutParams(0, -2, 1f)
                val h = Ui.dp(context, 8); val v = Ui.dp(context, if (AppTheme.roomy) 12 else 8); setPadding(h, v, h, v)
                if (Soft.on) { if (on) background = Soft.raised(Ui.dp(context, 99).toFloat(), 2.5f); if (Soft.lens) Ui.pressable(this) } else if (on) background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Ui.fill1, Ui.fill2)).apply { cornerRadius = Ui.dp(context, AppTheme.look?.chip ?: 99).toFloat() }
                addView(IconView(context, icon, if (on) (if (Soft.on) Ui.accent else Ui.onFill) else Ui.muted, 18))
                addView(Ui.label(context, name, 13f, if (Soft.on) (if (on) Ui.text else Ui.muted) else if (on) Ui.onFill else Ui.text, true).apply { setPadding(Ui.dp(context, 6), 0, 0, 0) })
                setOnClickListener { sel = i; redraw(); onSelect(i) }
            })
        }
    }
}
