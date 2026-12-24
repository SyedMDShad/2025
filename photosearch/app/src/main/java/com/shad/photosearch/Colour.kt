package com.shad.photosearch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** The small parts of the dark editors, for photos and videos alike. */
object Dark {
    val ACC = 0xFFB7F34D.toInt(); val BOX = 0xFF26282C.toInt(); val INK = 0xFF15210A.toInt()
    fun strip(p: LinearLayout, at: Int = -1, fill: (LinearLayout) -> Unit) { val c = p.context; val row = hbox(c).apply { val q = Ui.dp(c, 14); setPadding(q, 0, q, Ui.dp(c, 8)) }; fill(row); val s = HorizontalScrollView(c).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; addView(row) }; p.addView(s); if (at >= 0) s.post { row.getChildAt(at)?.let { s.scrollTo(it.left - s.width / 2 + it.width / 2, 0) } } }
    fun chip(c: Context, s: String, on: Boolean, f: () -> Unit): TextView = Ui.label(c, s, 13.5f, if (on) INK else Color.WHITE, true).apply { background = Ui.roundBg(c, if (on) ACC else BOX, 99, 0); val h = Ui.dp(c, 15); val v = Ui.dp(c, 11); setPadding(h, v, h, v); layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = Ui.dp(c, 8) }; Ui.pressable(this); setOnClickListener { f() } }
    fun dot(c: Context, col: Int, on: Boolean, about: String, f: () -> Unit) = View(c).apply { val s = Ui.dp(c, 36); layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = Ui.dp(c, 10) }; background = Ui.roundBg(c, col, 99, 0).apply { setStroke(Ui.dp(c, if (on) 3 else 1), if (on) ACC else 0x55FFFFFF) }; contentDescription = about; isFocusable = true; Ui.pressable(this); setOnClickListener { f() } }
    fun tool(c: Context, icon: String, name: String, on: Boolean = false, f: () -> Unit) = vbox(c).apply { gravity = Gravity.CENTER; val col = if (on) ACC else Color.WHITE; addView(IconView(c, icon, col, 21), LinearLayout.LayoutParams(Ui.dp(c, 21), Ui.dp(c, 21))); addView(Ui.label(c, name, 11f, col).apply { gravity = Gravity.CENTER; maxLines = 1; setPadding(0, Ui.dp(c, 6), 0, 0) }); layoutParams = LinearLayout.LayoutParams(Ui.dp(c, 70), Ui.dp(c, 58)); isFocusable = true; contentDescription = name; Ui.pressable(this); setOnClickListener { f() } }
}

/** Colours, grading and curves: one page for the photo editor and the video studio. */
class ColourPanel(private val c: Context, private val now: () -> Edit, private val mark: () -> Unit, private val kept: () -> Unit, private val again: () -> Unit, private val changed: () -> Unit) {
    var part = 0; private var band = 0; private var bandWhat = 1; private var tone = 0; private var toneLight = 0; private var line = 0
    fun fill(p: LinearLayout) { val e = now()
        when (part) {
            0 -> { val i = band * 3 + bandWhat; p.addView(Dial(c, true, e.hsl[i], mark, { kept(); again() }) { x -> now().hsl[i] = x; changed() }); Dark.strip(p, band) { r -> for ((k, b) in Edit.BANDS.withIndex()) r.addView(Dark.dot(c, b.second.toInt(), k == band, b.first) { band = k; again() }) } }
            1 -> { val i = tone * 3; if (toneLight == 0) p.addView(HuePad(c, e.grade[i], e.grade[i + 1], mark, { kept(); again() }) { h, s -> now().grade[i] = h; now().grade[i + 1] = s; changed() }) else { val k = if (toneLight == 1) i + 2 else 9; p.addView(Dial(c, true, e.grade[k], mark, { kept(); again() }) { x -> now().grade[k] = x; changed() }) }
                Dark.strip(p) { r -> for ((k, n) in listOf("Shadows", "Middle", "Highlights").withIndex()) r.addView(Dark.chip(c, if ((1..2).any { e.grade[k * 3 + it] != 0f }) "$n •" else n, k == tone && toneLight < 2) { tone = k; if (toneLight == 2) toneLight = 0; again() }); r.addView(Dark.chip(c, if (toneLight == 1) "Set colour" else "Set light", false) { toneLight = if (toneLight == 1) 0 else 1; again() }); r.addView(Dark.chip(c, if (e.grade[9] != 0f) "Balance •" else "Balance", toneLight == 2) { toneLight = 2; again() }) } }
            else -> { p.addView(CurveView(c, e.curve[line], intArrayOf(Color.WHITE, 0xFFFF6961.toInt(), 0xFF5FE07A.toInt(), 0xFF6AA8FF.toInt())[line], mark, kept) { x -> now().curve[line] = x; changed() }, LinearLayout.LayoutParams(-1, Ui.dp(c, 158))); Dark.strip(p) { r -> for ((k, n) in listOf("All", "Red", "Green", "Blue").withIndex()) r.addView(Dark.chip(c, if (Curve.plain(e.curve[k])) n else "$n •", k == line) { line = k; again() }) } } }
        Dark.strip(p) { r -> for ((k, n) in listOf("Colours", "Grading", "Curves").withIndex()) r.addView(Dark.chip(c, n, k == part) { part = k; again() })
            if (part == 0) for ((k, n) in listOf("Hue", "Strength", "Light").withIndex()) r.addView(Dark.chip(c, if (e.hsl[band * 3 + k] != 0f) "$n •" else n, false) { bandWhat = k; again() }.apply { if (k == bandWhat) { setTextColor(Dark.ACC); background = Ui.roundBg(c, Dark.BOX, 99, Dark.ACC) } })
            val any = if (part == 0) e.hsl.any { it != 0f } else if (part == 1) e.grade.any { it != 0f } else e.curved
            if (any) r.addView(Dark.chip(c, "Clear", false) { mark(); val x = now(); if (part == 0) x.hsl.fill(0f) else if (part == 1) x.grade.fill(0f) else for (k in 0..3) x.curve[k] = Curve.line(); kept(); again(); changed() }) } }
}

/** The colour part of the photo editor's shader, worked out in numbers, so that a video can wear the same look as a table of colours. */
object Grade {
    const val N = 33
    fun plain(e: Edit) = e.filter == 0 && e.v.all { it == 0f } && e.hsl.all { it == 0f } && e.grade.all { it == 0f } && !e.curved
    private fun luma(r: Float, g: Float, b: Float) = 0.2126f * r + 0.7152f * g + 0.0722f * b
    private fun step(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
    private fun hue(h: Float, k: Int): Float { val o = floatArrayOf(1f, 0.6666667f, 0.3333333f)[k]; val f = h + o; return (abs((f - kotlin.math.floor(f)) * 6 - 3) - 1).coerceIn(0f, 1f) }
    private fun near(h: Float, a: Float, m: Float, b: Float) = if (h < m) ((h - a) / (m - a)).coerceIn(0f, 1f) else ((b - h) / (b - m)).coerceIn(0f, 1f)
    private val MID = floatArrayOf(0f, 30f, 60f, 120f, 180f, 225f, 275f, 320f)

    class Maker(private val e: Edit) { private val tables = if (e.curved) Array(4) { Curve.table(e.curve[it]) } else null; private val f = FILTERS[e.filter]; private val s = e.strength; private val v = e.v; private val bands = e.hsl.any { it != 0f }; private val graded = e.grade.any { it != 0f }
        private fun tint(k: Int, sh: Int) = (((k shr sh) and 255) / 255f - 0.502f) * s
        fun at(c: FloatArray) { var r = c[0]; var g = c[1]; var b = c[2]; val lw = luma(r, g, b); val ex = 2f.pow((v[0] + f.expo * s) * 1.5f); r *= ex; g *= ex; b *= ex
            val sh = 1 - step(0f, 0.55f, lw); val hi = step(0.45f, 1f, lw); val up = v[3] * 0.75f + v[1] * 0.45f; val dn = v[2] * 0.6f - v[1] * 0.28f; val roll = (max(v[0] + f.expo * s, 0f) * 2 + max(up, 0f) * 1.5f).coerceIn(0f, 1f)
            fun light(x0: Float): Float { var x = x0 * (1 + up * sh * 1.1f) + (if (up > 0) up * sh * 0.05f else 0f); x = if (dn < 0) x * (1 + dn * hi * 0.55f) else x + (1 - x.coerceIn(0f, 1f)) * dn * hi * 0.6f; x = max(x, 0f); val m = min(x, 1f); x = m + (x / (1 + max(x - 0.9f, 0f) * 0.55f) - m) * roll; if (v[5] != 0f) x = max(x, 0.0001f).pow(2f.pow(-v[5] * 0.9f)); x = (x - v[6] * 0.16f) / (1 - v[6] * 0.16f)
                val k = v[4] + f.con * s * 1.6f; if (k != 0f) { val z = x.coerceIn(0f, 1f); x = if (k > 0) z + (z * z * (3 - 2 * z) - z) * min(k, 1f) else z + (0.5f + (z - 0.5f) * 0.55f - z) * -k }; return x.coerceIn(0f, 1f) }
            r = light(r); g = light(g); b = light(b); val warm = v[9] + f.warm * s * 2; val tn = v[10] + f.tint * s * 2; r += warm * 0.10f + tn * 0.03f; b += -warm * 0.12f + tn * 0.035f; g += warm * 0.012f - tn * 0.07f
            var l = luma(r, g, b); val s0 = max(r, max(g, b)) - min(r, min(g, b)); val sat = (1 + (f.sat - 1) * s) * (1 + v[7]); r = l + (r - l) * sat; g = l + (g - l) * sat; b = l + (b - l) * sat; l = luma(r, g, b); val vib = 1 + v[8] * (1 - s0) * 0.9f; r = l + (r - l) * vib; g = l + (g - l) * vib; b = l + (b - l) * vib
            val t = luma(r, g, b).coerceIn(0f, 1f); r += (tint(f.low, 16) * (1 - t) + tint(f.high, 16) * t) * 1.2f; g += (tint(f.low, 8) * (1 - t) + tint(f.high, 8) * t) * 1.2f; b += (tint(f.low, 0) * (1 - t) + tint(f.high, 0) * t) * 1.2f
            val fd = (f.fade * s * 5).coerceIn(0f, 1f); if (fd > 0) { r += (0.5f + (r - 0.5f) * 0.82f + 0.03f - r) * fd; g += (0.5f + (g - 0.5f) * 0.82f + 0.03f - g) * fd; b += (0.5f + (b - 0.5f) * 0.82f + 0.03f - b) * fd }
            c[0] = r.coerceIn(0f, 1f); c[1] = g.coerceIn(0f, 1f); c[2] = b.coerceIn(0f, 1f); if (bands) hsl(c); if (graded) { val m = luma(c[0], c[1], c[2]).coerceIn(0f, 1f).pow(2f.pow(-e.grade[9])); shade(c, 0, (1 - m) * (1 - m)); shade(c, 3, 4 * m * (1 - m) * 0.8f); shade(c, 6, m * m); for (k in 0..2) c[k] = c[k].coerceIn(0f, 1f) }
            tables?.let { q -> for (k in 0..2) c[k] = look(q[k + 1], look(q[0], c[k])) } }
        private fun look(t: FloatArray, x: Float): Float { val p = x * 255; val i = p.toInt().coerceIn(0, 254); return t[i] + (t[i + 1] - t[i]) * (p - i) }
        private fun shade(c: FloatArray, i: Int, w: Float) { val h = e.grade[i]; val a = e.grade[i + 1]; val r = hue(h, 0); val g = hue(h, 1); val b = hue(h, 2); val l = luma(r, g, b); val add = e.grade[i + 2] * w * 0.22f; c[0] += (r - l) * a * w * 0.34f + add; c[1] += (g - l) * a * w * 0.34f + add; c[2] += (b - l) * a * w * 0.34f + add }
        private fun hsl(c: FloatArray) { val mx = max(c[0], max(c[1], c[2])); val mn = min(c[0], min(c[1], c[2])); val d = mx - mn; var l = (mx + mn) / 2; if (d < 0.0001f) return; var sa = (d / max(0.0001f, 1 - abs(2 * l - 1))).coerceIn(0f, 1f); var h = (if (mx == c[0]) (c[1] - c[2]) / d else if (mx == c[1]) 2 + (c[2] - c[0]) / d else 4 + (c[0] - c[1]) / d) / 6; h -= kotlin.math.floor(h); val q = h * 360; var dh = 0f; var ds = 0f; var dl = 0f
            for (k in 0..7) { val z = if (k == 0) max(near(q, -40f, 0f, 30f), near(q, 320f, 360f, 390f)) else near(q, MID[k - 1], MID[k], if (k == 7) 360f else MID[k + 1]); dh += e.hsl[k * 3] * z; ds += e.hsl[k * 3 + 1] * z; dl += e.hsl[k * 3 + 2] * z }
            val w = step(0.02f, 0.15f, d); h += dh * w * 0.0833f; h -= kotlin.math.floor(h); sa = (sa * (1 + ds * w)).coerceIn(0f, 1f); l = (l + dl * w * 0.28f * sa).coerceIn(0f, 1f); val k = (1 - abs(2 * l - 1)) * sa; for (i in 0..2) c[i] = (hue(h, i) - 0.5f) * k + l }
    }
    /** the look for every colour: [r][g][b] */
    fun cube(e: Edit): Array<Array<IntArray>> { val m = Maker(e); val c = FloatArray(3); val z = N - 1f; return Array(N) { r -> Array(N) { g -> IntArray(N) { b -> c[0] = r / z; c[1] = g / z; c[2] = b / z; m.at(c); Color.rgb((c[0] * 255 + 0.5f).toInt(), (c[1] * 255 + 0.5f).toInt(), (c[2] * 255 + 0.5f).toInt()) } } } }
    /** the same table side by side for the preview: N squares, one for each blue, red to the right, green down */
    fun sheet(e: Edit): Bitmap { val q = cube(e); val px = IntArray(N * N * N); for (b in 0 until N) for (g in 0 until N) for (r in 0 until N) px[g * N * N + b * N + r] = q[r][g][b]; return Bitmap.createBitmap(px, N * N, N, Bitmap.Config.ARGB_8888) }
    const val PREVIEW = """
uniform shader content; uniform shader lut;
half4 main(float2 p) { half4 s = content.eval(p); float a = float(s.a); if (a < 0.004) return s; float3 c = clamp(float3(s.rgb) / a, 0.0, 1.0) * 32.0; float b = floor(min(c.b, 31.0)); float2 q = float2(c.r + 0.5, c.g + 0.5);
    float3 x = float3(lut.eval(q + float2(b * 33.0, 0.0)).rgb); float3 y = float3(lut.eval(q + float2((b + 1.0) * 33.0, 0.0)).rgb); return half4(half3(mix(x, y, c.b - b)) * half(a), half(a)); }"""
}
