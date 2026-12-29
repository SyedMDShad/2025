package com.shad.photosearch

import android.graphics.Bitmap
import android.graphics.Color
import com.shad.syed.core.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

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
