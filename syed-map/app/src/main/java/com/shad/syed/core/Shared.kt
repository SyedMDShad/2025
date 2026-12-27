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
import org.json.JSONArray
import org.json.JSONObject

// Icons, the round gauge, and the places weather can be shown for.

/** Outline icons drawn with one consistent style (no emoji, so every icon matches the text next to it). */
class IconView(c: Context, var kind: String, var tint: Int = Ui.text, sizeDp: Int = 24) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val f = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    init { layoutParams = LinearLayout.LayoutParams(Ui.dp(c, sizeDp), Ui.dp(c, sizeDp)) }
    fun set(k: String, t: Int) { kind = k; tint = t; invalidate() }
    private fun rr(c: Canvas, l: Float, t: Float, r: Float, b: Float, rad: Float = 2.5f) = c.drawRoundRect(RectF(l, t, r, b), rad, rad, p)
    private fun ln(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float) = c.drawLine(x1, y1, x2, y2, p)
    override fun onDraw(c: Canvas) {
        val s = width / 24f; c.scale(s, s); p.color = tint; f.color = tint; p.strokeWidth = 1.8f
        when (kind) {
            "home" -> { val pa = Path(); pa.moveTo(3f, 11f); pa.lineTo(12f, 3.5f); pa.lineTo(21f, 11f); c.drawPath(pa, p); val b = Path(); b.moveTo(5.5f, 9.5f); b.lineTo(5.5f, 20f); b.lineTo(18.5f, 20f); b.lineTo(18.5f, 9.5f); c.drawPath(b, p); ln(c, 10f, 20f, 10f, 14f); ln(c, 14f, 20f, 14f, 14f); ln(c, 10f, 14f, 14f, 14f) }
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
            "list3" -> { ln(c, 5f, 8f, 19f, 8f); ln(c, 5f, 12f, 19f, 12f); ln(c, 5f, 16f, 19f, 16f) }
            "list" -> { ln(c, 5f, 7f, 19f, 7f); ln(c, 5f, 12f, 19f, 12f); ln(c, 5f, 17f, 19f, 17f) }
            "more" -> { for (y in listOf(6f, 12f, 18f)) c.drawCircle(12f, y, 1.7f, f) }
            "back" -> { ln(c, 15f, 5f, 8f, 12f); ln(c, 8f, 12f, 15f, 19f) }
            "calendar" -> { rr(c, 3.5f, 5f, 20.5f, 20.5f, 3.5f); ln(c, 3.5f, 10f, 20.5f, 10f); ln(c, 8f, 2.8f, 8f, 6.6f); ln(c, 16f, 2.8f, 16f, 6.6f) }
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
            "eye" -> { val pa = Path(); pa.moveTo(2.5f, 12f); pa.quadTo(12f, 3f, 21.5f, 12f); pa.quadTo(12f, 21f, 2.5f, 12f); c.drawPath(pa, p); c.drawCircle(12f, 12f, 3f, p) }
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
            "hiddencam" -> { val pa = Path(); pa.moveTo(2.5f, 12f); pa.quadTo(12f, 3f, 21.5f, 12f); pa.quadTo(12f, 21f, 2.5f, 12f); c.drawPath(pa, p); c.drawCircle(12f, 12f, 3f, p) }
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
            "settings", "gear" -> { c.drawCircle(12f, 12f, 3f, p); for (k in 0 until 8) { val an = Math.toRadians(k * 45.0); ln(c, (12 + 6 * Math.cos(an)).toFloat(), (12 + 6 * Math.sin(an)).toFloat(), (12 + 8.5 * Math.cos(an)).toFloat(), (12 + 8.5 * Math.sin(an)).toFloat()) }; c.drawCircle(12f, 12f, 6f, p) }
            "ram" -> { rr(c, 4f, 7f, 20f, 17f, 1.5f); for (x in listOf(7f, 10.5f, 14f, 17.5f)) { ln(c, x, 4f, x, 7f); ln(c, x, 17f, x, 20f) } }
            "moon" -> { val pa = Path(); pa.moveTo(14f, 3.5f); pa.cubicTo(8f, 6f, 8.5f, 15.5f, 19.5f, 15.5f); pa.cubicTo(17f, 21.5f, 4f, 22f, 4f, 12f); pa.cubicTo(4f, 7f, 8.5f, 3.2f, 14f, 3.5f); pa.close(); c.drawPath(pa, p) }
            "heat" -> { c.drawArc(RectF(9f, 2.5f, 15f, 8.5f), 180f, 180f, false, p); ln(c, 9f, 5.5f, 9f, 13.2f); ln(c, 15f, 5.5f, 15f, 13.2f); c.drawArc(RectF(7f, 12.2f, 17f, 21.8f), 308f, 284f, false, p); ln(c, 12f, 8f, 12f, 16.5f); c.drawRoundRect(RectF(10.2f, 15.2f, 13.8f, 18.8f), 1.8f, 1.8f, f) }
            "battery" -> { rr(c, 3f, 7f, 19f, 17f, 2f); ln(c, 21f, 10.5f, 21f, 13.5f); c.drawRect(5.5f, 9.5f, 12f, 14.5f, f) }
            "dial" -> { for (r in 0..3) for (k in 0..2) if (r < 3 || k == 1) c.drawCircle(6.5f + k * 5.5f, 4.5f + r * 5f, 1.5f, f) }
            else -> rr(c, 4f, 4f, 20f, 20f)
        }
    }
}

/** iOS-like round gauge: a 260° track with a coloured arc, big number in the middle. */
class GaugeView(c: Context) : View(c) {
    var value = 0.0; var max = 100.0; var big = "0"; var unit = ""; var sub = ""
    var colors = intArrayOf(0xFF34C3FF.toInt(), 0xFF7B61FF.toInt(), 0xFFFF5FA2.toInt())
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG)
    private val t1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-light", Typeface.NORMAL) }
    private val t2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD) }
    private var shown = 0.0
    fun set(v: Double, b: String, u: String, s: String = "") { value = v; big = b; unit = u; sub = s; invalidate() }
    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val sw = w * 0.07f; track.strokeWidth = sw; arc.strokeWidth = sw
        track.color = Ui.track
        val r = RectF(sw, sw, w - sw, w - sw)
        val l = AppTheme.look; val soft = l?.soft == true
        if (soft) { val o = sw * 0.3f; Soft.well(cv, RectF(o, o, w - o, w - o), w / 2, 6 * Soft.d, l!!); val i = sw * 1.75f; Soft.up(cv, RectF(i, i, w - i, w - i), w / 2, 6 * Soft.d, l); arc.strokeWidth = sw * 0.7f } else cv.drawArc(r, 140f, 260f, false, track)
        shown += (value - shown) * 0.35; if (kotlin.math.abs(value - shown) > 0.01) postInvalidateOnAnimation()
        val frac = (shown / max).coerceIn(0.0, 1.0).toFloat()
        if (soft) { arc.shader = null; arc.color = l!!.fill1 } else arc.shader = SweepGradient(w / 2, w / 2, colors + colors[0], null).also { m -> val mx = android.graphics.Matrix(); mx.setRotate(130f, w / 2, w / 2); m.setLocalMatrix(mx) }
        if (frac > 0.002f) cv.drawArc(r, 140f, 260f * frac, false, arc)
        tick.color = Ui.muted; tick.textSize = w * 0.045f; tick.textAlign = Paint.Align.CENTER
        for (i in 0..4) { val ang = Math.toRadians(140.0 + 260.0 * i / 4); val rr = w / 2 - sw * (if (soft) 2.7f else 2.2f)
            cv.drawText("%.0f".format(max * i / 4), (w / 2 + rr * Math.cos(ang)).toFloat(), (w / 2 + rr * Math.sin(ang)).toFloat() + tick.textSize / 3, tick) }
        Soft.face("Light")?.let { t1.typeface = it }; Soft.face("Medium")?.let { t2.typeface = it; tick.typeface = it }; t1.color = Ui.text; t1.textSize = w * 0.22f; cv.drawText(big, w / 2, w / 2 + t1.textSize * 0.3f, t1)
        t2.color = Ui.muted; t2.textSize = w * 0.06f; cv.drawText(unit, w / 2, w / 2 + t1.textSize * 0.3f + t2.textSize * 1.8f, t2)
        if (sub.isNotEmpty()) { t2.color = Ui.accent; cv.drawText(sub, w / 2, w * (if (soft) 0.8f else 0.93f), t2) }
    }
    override fun onMeasure(wm: Int, hm: Int) { val s = minOf(MeasureSpec.getSize(wm), Ui.dp(this, 300)); setMeasuredDimension(s, s) }
}

fun statBox(c: Context, k: String, v: String): LinearLayout = vbox(c).apply {
    gravity = Gravity.CENTER; background = Ui.holdBg(c, 18); val p = Ui.dp(c, 10); setPadding(p, p, p, p)
    layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(Ui.dp(c, 3), Ui.dp(c, 3), Ui.dp(c, 3), Ui.dp(c, 3)) }
    addView(Ui.label(c, v, 17f, Ui.text, true).apply { gravity = Gravity.CENTER }); addView(Ui.label(c, k, 11f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(c, 3), 0, 0) })
}

fun statRow(c: Context, vararg kv: Pair<String, String>): LinearLayout = hbox(c).apply { for ((k, v) in kv) addView(statBox(c, k, v)) }

fun centered(v: View): LinearLayout = LinearLayout(v.context).apply { gravity = Gravity.CENTER_HORIZONTAL; addView(v, LinearLayout.LayoutParams(-1, -2)) }

/** Places in Bangladesh for the weather: the 8 divisions and all 64 districts. */
object Places {
    data class P(val name: String, val lat: Double, val lon: Double)
    val QUICK = listOf(P("Dhaka", 23.8103, 90.4125))
    val DIVISIONS = listOf(P("Dhaka Division", 23.81, 90.41), P("Chattogram Division", 22.36, 91.78), P("Rajshahi Division", 24.37, 88.60), P("Khulna Division", 22.85, 89.54),
        P("Barishal Division", 22.70, 90.37), P("Sylhet Division", 24.89, 91.87), P("Rangpur Division", 25.74, 89.25), P("Mymensingh Division", 24.75, 90.41))
    val DISTRICTS = listOf(
        P("Bagerhat", 22.65, 89.79), P("Bandarban", 22.20, 92.22), P("Barguna", 22.15, 90.13), P("Barishal", 22.70, 90.37), P("Bhola", 22.69, 90.65),
        P("Bogura", 24.85, 89.37), P("Brahmanbaria", 23.96, 91.11), P("Chandpur", 23.23, 90.67), P("Chapainawabganj", 24.60, 88.27), P("Chattogram", 22.36, 91.78),
        P("Chuadanga", 23.64, 88.84), P("Cox's Bazar", 21.43, 91.98), P("Cumilla", 23.46, 91.18), P("Dhaka", 23.81, 90.41), P("Dinajpur", 25.63, 88.64),
        P("Faridpur", 23.61, 89.84), P("Feni", 23.02, 91.40), P("Gaibandha", 25.33, 89.53), P("Gazipur", 23.99, 90.42), P("Gopalganj", 23.01, 89.83),
        P("Habiganj", 24.38, 91.42), P("Jamalpur", 24.92, 89.95), P("Jashore", 23.17, 89.21), P("Jhalokathi", 22.64, 90.20), P("Jhenaidah", 23.54, 89.17),
        P("Joypurhat", 25.10, 89.02), P("Khagrachhari", 23.12, 91.98), P("Khulna", 22.85, 89.54), P("Kishoreganj", 24.44, 90.78), P("Kurigram", 25.81, 89.64),
        P("Kushtia", 23.90, 89.12), P("Lakshmipur", 22.94, 90.83), P("Lalmonirhat", 25.92, 89.45), P("Madaripur", 23.17, 90.20), P("Magura", 23.49, 89.42),
        P("Manikganj", 23.86, 90.00), P("Meherpur", 23.76, 88.63), P("Moulvibazar", 24.48, 91.78), P("Munshiganj", 23.54, 90.53), P("Mymensingh", 24.75, 90.41),
        P("Naogaon", 24.80, 88.94), P("Narail", 23.17, 89.51), P("Narayanganj", 23.62, 90.50), P("Narsingdi", 23.92, 90.72), P("Natore", 24.41, 89.00),
        P("Netrokona", 24.88, 90.73), P("Nilphamari", 25.93, 88.86), P("Noakhali", 22.87, 91.10), P("Pabna", 24.01, 89.24), P("Panchagarh", 26.34, 88.55),
        P("Patuakhali", 22.36, 90.33), P("Pirojpur", 22.58, 89.97), P("Rajbari", 23.76, 89.64), P("Rajshahi", 24.37, 88.60), P("Rangamati", 22.65, 92.18),
        P("Rangpur", 25.74, 89.25), P("Satkhira", 22.72, 89.07), P("Shariatpur", 23.21, 90.35), P("Sherpur", 25.02, 90.02), P("Sirajganj", 24.45, 89.70),
        P("Sunamganj", 25.07, 91.40), P("Sylhet", 24.89, 91.87), P("Tangail", 24.25, 89.92), P("Thakurgaon", 26.03, 88.46))
    val ALL get() = QUICK + DIVISIONS + DISTRICTS.map { P(it.name + " District", it.lat, it.lon) }
    fun find(name: String): P? = ALL.firstOrNull { it.name == name }
}

/** Which place a tool uses: "auto" (this phone's location) or one saved place. Each tool keeps its own choice forever. */
object Loc {
    const val AUTO = "auto"
    fun choice(key: String, def: String = AUTO): String = Api.sp.getString(key, def) ?: def
    fun set(key: String, v: String) { Api.sp.edit().putString(key, v).apply() }
    fun where(ctx: Context, key: String, def: String = AUTO): Pair<Double, Double> {
        val c = choice(key, def)
        if (c != AUTO) Places.find(c)?.let { return it.lat to it.lon }
        return Quake.where(ctx)
    }
    fun label(key: String, def: String = AUTO): String = choice(key, def).let { if (it == AUTO) "My location" else it }

    /** a row of chips (My location, Dhaka, all districts) that opens the full list of divisions and districts */
    fun picker(a: Host, key: String, def: String = AUTO, changed: () -> Unit): LinearLayout = vbox(a).apply {
        val cur = choice(key, def)
        addView(Ui.label(a, "Location", 13f, Ui.accent, true).apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 2)) })
        addView(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(hbox(a).apply {
            addView(Ui.chip(a, "My location", cur == AUTO) {
                if (a.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) a.requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION), 47)
                set(key, AUTO); changed() })
            for (p in Places.QUICK) addView(Ui.chip(a, p.name.substringBefore(','), cur == p.name) { set(key, p.name); changed() })
            val other = cur != AUTO && Places.QUICK.none { it.name == cur }
            addView(Ui.chip(a, if (other) "$cur ›" else "All districts ›", other) { chooseAll(a) { set(key, it); changed() } })
        }) })
    }
    fun chooseAll(a: Host, done: (String) -> Unit) {
        val names = (Places.QUICK + Places.DIVISIONS + Places.DISTRICTS.map { Places.P(it.name + " District", it.lat, it.lon) }).map { it.name }.toTypedArray()
        android.app.AlertDialog.Builder(a).setTitle("Choose a place").setItems(names) { _, i -> done(names[i]) }.setNegativeButton("Cancel", null).show()
    }
}

/** where you are: last known location, else the last saved one, else Dhaka. A position outside Bangladesh (some VPN apps report one) is left out */
object Quake {
    @android.annotation.SuppressLint("MissingPermission")
    fun where(ctx: android.content.Context): Pair<Double, Double> {
        if (ctx.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            val lm = ctx.getSystemService(android.location.LocationManager::class.java)
            val l = listOf(android.location.LocationManager.NETWORK_PROVIDER, android.location.LocationManager.GPS_PROVIDER, android.location.LocationManager.PASSIVE_PROVIDER).mapNotNull { try { lm.getLastKnownLocation(it) } catch (_: Exception) { null } }.filter { it.latitude in 20.3..26.8 && it.longitude in 87.9..92.8 }.maxByOrNull { it.time }
            if (l != null) { Api.sp.edit().putString("q_loc", "${l.latitude},${l.longitude}").apply(); return l.latitude to l.longitude }
        }
        val s = Api.sp.getString("q_loc", "23.8103,90.4125")!!.split(","); return s[0].toDouble() to s[1].toDouble()
    }
}
