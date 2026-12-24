package com.shad.photosearch

import java.io.File
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.RequiresApi
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** All settings of one edit. A copy of it is one step of undo. */
class Edit {
    val v = FloatArray(LAST); var filter = 0; var strength = 1f
    /** quarter turns, fine turn in degrees, mirrored */
    var turn = 0; var tilt = 0f; var flip = false
    /** the cut, as parts of the turned picture */
    val cut = RectF(0f, 0f, 1f, 1f)
    val marks = ArrayList<Ink>()
    /** eight colours, each with hue, saturation and light */
    val hsl = FloatArray(24)
    /** shadows, middle and highlights, each with hue (0 to 1), amount and light; then the balance between them */
    val grade = FloatArray(10)
    /** all, red, green, blue */
    val curve = Array(4) { Curve.line() }
    /** what is done to the person and to what is behind */
    val person = FloatArray(6)
    val heals = ArrayList<Heal>()
    /** a second picture that shines through */
    var over: String? = null; var mix = 0; var force = 0.5f
    /** the enhancer: which kind, how strong, and what stood there before it */
    var better = -1; var boost = 1f; var plain: FloatArray? = null
    fun copy() = Edit().also { System.arraycopy(v, 0, it.v, 0, v.size); it.filter = filter; it.strength = strength; it.turn = turn; it.tilt = tilt; it.flip = flip; it.cut.set(cut); it.marks += marks.map { m -> m.twin() }; hsl.copyInto(it.hsl); grade.copyInto(it.grade); person.copyInto(it.person); for (i in 0..3) it.curve[i] = curve[i].copyOf(); it.heals += heals; it.over = over; it.mix = mix; it.force = force; it.better = better; it.boost = boost; it.plain = plain }
    fun same(o: Edit) = v.contentEquals(o.v) && filter == o.filter && strength == o.strength && turn == o.turn && tilt == o.tilt && flip == o.flip && cut == o.cut && marks.size == o.marks.size && marks.indices.all { marks[it].same(o.marks[it]) } && hsl.contentEquals(o.hsl) && grade.contentEquals(o.grade) && person.contentEquals(o.person) && curve.indices.all { curve[it].contentEquals(o.curve[it]) } && heals == o.heals && over == o.over && mix == o.mix && force == o.force && better == o.better && boost == o.boost
    val curved get() = curve.any { !Curve.plain(it) }
    companion object { const val EXPOSURE = 0; const val BRILLIANCE = 1; const val HIGH = 2; const val SHADOW = 3; const val CONTRAST = 4; const val BRIGHT = 5; const val BLACK = 6; const val SAT = 7; const val VIB = 8; const val WARM = 9; const val TINT = 10; const val SHARP = 11; const val CLEAR = 12; const val SMOOTH = 13; const val VIGN = 14; const val GRAIN = 15; const val LAST = 16
        val NAMES = listOf("Exposure", "Brilliance", "Highlights", "Shadows", "Contrast", "Brightness", "Black point", "Saturation", "Vibrance", "Warmth", "Tint", "Sharpness", "Definition", "Noise", "Vignette", "Grain")
        val BETTER = listOf("Natural", "Strong", "Sharp", "Night")
        const val BLUR = 0; const val SKIN = 1; const val FACE = 2; const val BEHIND = 3; const val POP = 4; const val EDGE = 5
        val PERSON = listOf("Blur behind", "Smooth skin", "Light on the person", "Light behind", "Colour behind", "Edge")
        val BANDS = listOf("Red" to 0xFFFF453A, "Orange" to 0xFFFF9F0A, "Yellow" to 0xFFFFD60A, "Green" to 0xFF32D74B, "Aqua" to 0xFF40C8E0, "Blue" to 0xFF2F7BFF, "Purple" to 0xFF9B5CFF, "Pink" to 0xFFFF4FB0)
        val MIXES = listOf("Bright parts", "Lighter wins", "Dark parts", "Strong", "Half and half")
        /** these only go one way */
        val UP = setOf(SHARP, SMOOTH, GRAIN) }
}
/** one thing drawn on the picture; all measures are parts of the picture's width */
class Ink(val kind: Int, val col: Int, val size: Float, val pts: ArrayList<PointF> = ArrayList(), var text: String = "", var x: Float = 0.5f, var y: Float = 0.5f) { fun twin() = Ink(kind, col, size, ArrayList(pts), text, x, y)
    fun same(o: Ink) = kind == o.kind && col == o.col && size == o.size && text == o.text && x == o.x && y == o.y && pts.size == o.pts.size
    companion object { const val PEN = 0; const val MARKER = 1; const val BLUR = 2; const val TEXT = 3; const val ARROW = 4; const val BOX = 5 } }

class Look2(val name: String, val sat: Float = 1f, val con: Float = 0f, val warm: Float = 0f, val tint: Float = 0f, val fade: Float = 0f, val low: Int = 0x808080, val high: Int = 0x808080, val expo: Float = 0f)
val FILTERS = listOf(Look2("Original"), Look2("Vivid", 1.32f, 0.10f), Look2("Vivid warm", 1.28f, 0.10f, 0.16f), Look2("Vivid cool", 1.25f, 0.10f, -0.16f), Look2("Soft", 0.92f, -0.10f, 0.04f, 0f, 0.05f, 0x86808A, 0x8A8480), Look2("Golden", 1.08f, 0.04f, 0.24f, 0.02f, 0.03f, 0x80787A, 0x8E8674), Look2("Film", 0.88f, 0.05f, 0.06f, 0.02f, 0.09f, 0x74828C, 0x8E867A), Look2("Teal", 1.05f, 0.08f, 0f, 0f, 0.02f, 0x6A858E, 0x92847A), Look2("Rose", 1.02f, 0f, 0.05f, 0.12f, 0.04f, 0x867A86, 0x8E8084), Look2("Night", 0.85f, 0.12f, -0.2f, 0f, 0.02f, 0x707A92, 0x7E828C), Look2("Fade", 0.75f, -0.14f, 0.02f, 0f, 0.13f, 0x848484, 0x828080), Look2("Mono", 0f, 0.04f), Look2("Silver", 0f, -0.05f, 0f, 0f, 0.05f, 0x828282, 0x868686, 0.04f), Look2("Noir", 0f, 0.28f, 0f, 0f, 0f, 0x7A7A7A, 0x848484))

/** The colour work, done by the graphics chip: the picture on the screen and the saved file go through exactly the same code. */
@RequiresApi(33)
class Paintbox {
    private val sh = RuntimeShader(CODE)
    private var lutOf: Array<FloatArray>? = null; private var lut: Shader = BitmapShader(Curve.strip(Array(4) { Curve.line() }), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    fun set(e: Edit, pic: Shader, blur: Shader, mid: Shader, far: Shader, mask: Shader?, over: Shader?, w: Float, h: Float, px: Float) {
        val now = lutOf; if (e.curved && (now == null || !e.curve.indices.all { e.curve[it].contentEquals(now[it]) })) { lutOf = Array(4) { e.curve[it].copyOf() }; lut = BitmapShader(Curve.strip(e.curve), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        val clear = lut; sh.setInputShader("mid", mid); sh.setInputShader("far", far); sh.setInputShader("mask", mask ?: clear); sh.setInputShader("over", over ?: clear); sh.setInputShader("lut", lut)
        sh.setFloatUniform("hsl", e.hsl); sh.setFloatUniform("shade", e.grade[0], e.grade[1], e.grade[2]); sh.setFloatUniform("middle", e.grade[3], e.grade[4], e.grade[5]); sh.setFloatUniform("shine", e.grade[6], e.grade[7], e.grade[8]); sh.setFloatUniform("balance", e.grade[9])
        val p = e.person; val k = if (mask == null) 0f else 1f; sh.setFloatUniform("body", p[0] * k, p[1] * k, p[2] * k, p[3] * k); sh.setFloatUniform("body2", p[4] * k, p[5]); sh.setFloatUniform("second", e.mix.toFloat(), if (over == null) 0f else e.force)
        sh.setFloatUniform("use", if (e.curved) 1f else 0f, if (e.hsl.any { it != 0f }) 1f else 0f, if (e.grade.any { it != 0f }) 1f else 0f, if (k > 0 && (0..4).any { p[it] != 0f }) 1f else 0f)
        val v = e.v; val f = FILTERS[e.filter]; val s = e.strength
        sh.setInputShader("pic", pic); sh.setInputShader("blurred", blur); sh.setFloatUniform("size", w, h); sh.setFloatUniform("px", px)
        sh.setFloatUniform("light", v[0] + f.expo * s, v[1], v[2], v[3]); sh.setFloatUniform("tone", v[4] + f.con * s * 1.6f, v[5], v[6], f.fade * s); sh.setFloatUniform("colour", (1 + (f.sat - 1) * s) * (1 + v[7]), v[8], v[9] + f.warm * s * 2, v[10] + f.tint * s * 2); sh.setFloatUniform("detail", v[11], v[12], v[13], v[14]); sh.setFloatUniform("grain", v[15])
        fun c(n: String, k: Int) = sh.setFloatUniform(n, (((k shr 16) and 255) / 255f - 0.502f) * s, (((k shr 8) and 255) / 255f - 0.502f) * s, ((k and 255) / 255f - 0.502f) * s)
        c("low", f.low); c("high", f.high) }
    val shader: Shader get() = sh
    companion object { const val CODE = """
uniform shader pic; uniform shader blurred; uniform float2 size; uniform float px;
uniform float4 light; uniform float4 tone; uniform float4 colour; uniform float4 detail; uniform float grain; uniform float3 low; uniform float3 high;
uniform shader mid; uniform shader far; uniform shader mask; uniform shader over; uniform shader lut;
uniform float3 hsl[8]; uniform float3 shade; uniform float3 middle; uniform float3 shine; uniform float balance; uniform float4 body; uniform float2 body2; uniform float2 second; uniform float4 use;
float luma(float3 c) { return dot(c, float3(0.2126, 0.7152, 0.0722)); }
float3 toHsl(float3 c) { float mx = max(c.r, max(c.g, c.b)); float mn = min(c.r, min(c.g, c.b)); float d = mx - mn; float l = (mx + mn) * 0.5; if (d < 0.0001) return float3(0.0, 0.0, l);
    float s = d / max(0.0001, 1.0 - abs(2.0 * l - 1.0)); float h; if (mx == c.r) h = (c.g - c.b) / d; else if (mx == c.g) h = 2.0 + (c.b - c.r) / d; else h = 4.0 + (c.r - c.g) / d; return float3(fract(h / 6.0 + 1.0), clamp(s, 0.0, 1.0), l); }
float3 hue(float h) { return clamp(abs(fract(float3(h) + float3(1.0, 0.6666667, 0.3333333)) * 6.0 - 3.0) - 1.0, 0.0, 1.0); }
float3 toRgb(float3 q) { float k = (1.0 - abs(2.0 * q.z - 1.0)) * q.y; return (hue(q.x) - 0.5) * k + q.z; }
float near(float h, float a, float m, float b) { return h < m ? clamp((h - a) / (m - a), 0.0, 1.0) : clamp((b - h) / (b - m), 0.0, 1.0); }
float3 bands(float3 c) { float3 q = toHsl(c); float h = q.x * 360.0; float3 s = float3(0.0);
    s += hsl[0] * max(near(h, -40.0, 0.0, 30.0), near(h, 320.0, 360.0, 390.0)); s += hsl[1] * near(h, 0.0, 30.0, 60.0); s += hsl[2] * near(h, 30.0, 60.0, 120.0); s += hsl[3] * near(h, 60.0, 120.0, 180.0);
    s += hsl[4] * near(h, 120.0, 180.0, 225.0); s += hsl[5] * near(h, 180.0, 225.0, 275.0); s += hsl[6] * near(h, 225.0, 275.0, 320.0); s += hsl[7] * near(h, 275.0, 320.0, 360.0);
    float w = smoothstep(0.02, 0.15, (1.0 - abs(2.0 * q.z - 1.0)) * q.y); q.x = fract(q.x + s.x * w * 0.0833 + 1.0); q.y = clamp(q.y * (1.0 + s.y * w), 0.0, 1.0); q.z = clamp(q.z + s.z * w * 0.28 * q.y, 0.0, 1.0); return toRgb(q); }
float3 tinted(float3 c, float3 g, float w) { float3 t = hue(g.x); return c + (t - luma(t)) * g.y * w * 0.34 + g.z * w * 0.22; }
float inside(float2 p) { return float(mask.eval(p).r); }
half4 main(float2 p) {
    half4 src = pic.eval(p); float3 c = float3(src.rgb); float a = float(src.a); float person = 0.0;
    if (use.w > 0.0) { float e0 = 0.5 - body2.y * 0.3; person = smoothstep(e0 - 0.18, e0 + 0.18, inside(p)); float big = max(size.x, size.y);
        if (body.y > 0.0 && person > 0.01) { float3 m0 = float3(mid.eval(p).rgb); float cb = -0.169 * m0.r - 0.331 * m0.g + 0.5 * m0.b; float cr = 0.5 * m0.r - 0.419 * m0.g - 0.081 * m0.b; float skin = smoothstep(0.01, 0.05, cr) * (1.0 - smoothstep(0.22, 0.30, cr)) * smoothstep(-0.26, -0.20, cb) * (1.0 - smoothstep(-0.01, 0.03, cb));
            if (skin > 0.01) { float3 sum = m0; float n = 1.0; for (int i = 0; i < 28; i++) { float f = float(i) + 0.5; float t = f * 2.3999632; float3 q = float3(mid.eval(p + float2(cos(t), sin(t)) * sqrt(f / 28.0) * big * 0.011).rgb); float3 d = q - m0; float w = exp(-dot(d, d) * 90.0); sum += q * w; n += w; }
                c = mix(c, sum / n + (c - m0) * 0.45, body.y * skin * person); } }
        if (body.x > 0.0 && person < 0.99) { float3 sum = float3(0.0); float n = 0.0; for (int i = 0; i < 48; i++) { float f = float(i) + 0.5; float t = f * 2.3999632; float2 o = p + float2(cos(t), sin(t)) * sqrt(f / 48.0) * big * 0.034 * body.x; float3 q = float3(far.eval(o).rgb); float l = luma(q); float w = (1.0 - inside(o) * 0.97) * (1.0 + l * l * l * 3.0); sum += q * w; n += w; }
            c = mix(mix(c, sum / max(n, 0.0001), smoothstep(0.0, 0.15, body.x)), c, person); }
    }
    if (detail.z > 0.0) { float3 sum = c; float n = 1.0;
        for (int y = -2; y <= 2; y++) { for (int x = -2; x <= 2; x++) { float3 q = float3(pic.eval(p + float2(float(x), float(y)) * px * 1.3).rgb); float3 d = q - c; float w = exp(-dot(d, d) * 60.0); sum += q * w; n += w; } }
        c = mix(c, sum / n, detail.z); }
    if (detail.x > 0.0) { float3 around = float3(pic.eval(p + float2(px, 0.0)).rgb + pic.eval(p - float2(px, 0.0)).rgb + pic.eval(p + float2(0.0, px)).rgb + pic.eval(p - float2(0.0, px)).rgb) * 0.25; float d = luma(c) - luma(around); c += clamp(d * detail.x * 2.6, -0.16, 0.16); }
    float3 wide = float3(blurred.eval(p).rgb); float lw = luma(wide);
    if (detail.y != 0.0) { float l0 = luma(c); c += (l0 - lw) * detail.y * 0.75 * (1.0 - abs(l0 * 2.0 - 1.0) * 0.6); }
    c = clamp(c, 0.0, 1.0);
    c *= exp2(light.x * 1.5);
    float sh = 1.0 - smoothstep(0.0, 0.55, lw); float hi = smoothstep(0.45, 1.0, lw);
    float up = light.w * 0.75 + light.y * 0.45; float dn = light.z * 0.6 - light.y * 0.28;
    c *= 1.0 + up * sh * 1.1; c += (up > 0.0 ? up * sh * 0.05 : 0.0);
    c = dn < 0.0 ? c * (1.0 + dn * hi * 0.55) : c + (1.0 - clamp(c, 0.0, 1.0)) * dn * hi * 0.6;
    c = max(c, 0.0); { float roll = clamp(max(light.x, 0.0) * 2.0 + max(up, 0.0) * 1.5, 0.0, 1.0); c = mix(min(c, 1.0), c / (1.0 + max(c - 0.9, 0.0) * 0.55), roll); }
    if (tone.y != 0.0) c = pow(max(c, 0.0001), float3(exp2(-tone.y * 0.9)));
    c = (c - tone.z * 0.16) / (1.0 - tone.z * 0.16);
    float k = tone.x; if (k != 0.0) { float3 z = clamp(c, 0.0, 1.0); c = k > 0.0 ? mix(z, z * z * (3.0 - 2.0 * z), min(k, 1.0)) : mix(z, 0.5 + (z - 0.5) * 0.55, -k); }
    c = clamp(c, 0.0, 1.0);
    c.r += colour.z * 0.10; c.b -= colour.z * 0.12; c.g += colour.z * 0.012; c.g -= colour.w * 0.07; c.r += colour.w * 0.03; c.b += colour.w * 0.035;
    float l = luma(c); float mx = max(c.r, max(c.g, c.b)); float mn = min(c.r, min(c.g, c.b)); float s0 = mx - mn;
    c = mix(float3(l), c, colour.x); c = mix(float3(luma(c)), c, 1.0 + colour.y * (1.0 - s0) * 0.9);
    float t = clamp(luma(c), 0.0, 1.0); c += low * (1.0 - t) * 1.2 + high * t * 1.2; c = mix(c, float3(0.5) + (c - 0.5) * 0.82 + 0.03, clamp(tone.w * 5.0, 0.0, 1.0));
    c = clamp(c, 0.0, 1.0);
    if (use.w > 0.0) { c *= exp2(body.z * 0.9 * person + body.w * 1.3 * (1.0 - person)); c = mix(c, mix(float3(luma(c)), c, 1.0 + body2.x), 1.0 - person); c = clamp(c, 0.0, 1.0); }
    if (use.y > 0.0) c = bands(c);
    if (use.z > 0.0) { float g = pow(clamp(luma(c), 0.0, 1.0), exp2(-balance)); c = tinted(c, shade, (1.0 - g) * (1.0 - g)); c = tinted(c, middle, 4.0 * g * (1.0 - g) * 0.8); c = tinted(c, shine, g * g); c = clamp(c, 0.0, 1.0); }
    if (use.x > 0.0) c = float3(float(lut.eval(float2(c.r * 255.0 + 0.5, 0.5)).r), float(lut.eval(float2(c.g * 255.0 + 0.5, 0.5)).g), float(lut.eval(float2(c.b * 255.0 + 0.5, 0.5)).b));
    if (second.y > 0.0) { float3 o = float3(over.eval(p).rgb); float3 b; if (second.x < 0.5) b = 1.0 - (1.0 - c) * (1.0 - o); else if (second.x < 1.5) b = max(c, o); else if (second.x < 2.5) b = c * o; else if (second.x < 3.5) b = mix(2.0 * c * o, 1.0 - 2.0 * (1.0 - c) * (1.0 - o), step(0.5, c)); else b = (c + o) * 0.5; c = mix(c, b, second.y); }
    float2 q = p / size - 0.5; float r = dot(q, q) * 2.0; if (detail.w != 0.0) c = detail.w > 0.0 ? c * (1.0 - detail.w * smoothstep(0.15, 1.0, r) * 0.95) : mix(c, float3(1.0), -detail.w * smoothstep(0.2, 1.0, r) * 0.8);
    if (grain > 0.0) { float2 g = floor(p / (px * 1.4)); float n = fract(sin(dot(g, float2(12.9898, 78.233))) * 43758.5453) - 0.5; c += n * grain * 0.22 * (1.0 - abs(l * 2.0 - 1.0) * 0.5); }
    return half4(half3(clamp(c, 0.0, 1.0)) * half(a), half(a));
}""" }
}

/** Draws the edited picture into any box. */
@RequiresApi(33)
class Darkroom(val pic: Bitmap, /** white where a person is */ private val mask: Bitmap? = null, private val second: Bitmap? = null) {
    private val box = Paintbox(); private val shader = BitmapShader(pic, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR }
    /** a small, softened copy: it tells light places from dark ones */
    private val soft: Bitmap; private val softShader: BitmapShader; private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private var tiny: Bitmap
    private fun fit(b: Bitmap) = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR; setLocalMatrix(Matrix().apply { setScale(pic.width / b.width.toFloat(), pic.height / b.height.toFloat()) }) }
    private fun smaller(side: Int): Bitmap { var b = pic; while (max(b.width, b.height) > side * 2) b = Bitmap.createScaledBitmap(b, max(1, b.width / 2), max(1, b.height / 2), true); val m = max(b.width, b.height); return if (m > side) Bitmap.createScaledBitmap(b, max(1, b.width * side / m), max(1, b.height * side / m), true) else b }
    private val midShader by lazy { fit(smaller(1000)) }; private val farShader by lazy { fit(smaller(460)) }; private val maskShader = mask?.let { fit(it) }
    private val overShader = second?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR } }
    /** the second picture stands upright and fills the frame, however the first one was turned */
    private fun laid(e: Edit): Shader? { val s = overShader ?: return null; val b = second!!; val (w, h) = turned(e); val k = max(w / b.width, h / b.height); val m = Matrix(); m.setTranslate(-b.width / 2f, -b.height / 2f); m.postScale(k, k); m.postTranslate(w / 2, h / 2); val back = Matrix(); matrix(e).invert(back); m.postConcat(back); s.setLocalMatrix(m); return s }
    init { var b = Bitmap.createScaledBitmap(pic, max(1, 96 * pic.width / max(pic.width, pic.height)), max(1, 96 * pic.height / max(pic.width, pic.height)), true); b = blur(blur(b)); soft = b; softShader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR; setLocalMatrix(Matrix().apply { setScale(pic.width / b.width.toFloat(), pic.height / b.height.toFloat()) }) }; val k = max(1, max(pic.width, pic.height) / 44); tiny = Bitmap.createScaledBitmap(pic, max(1, pic.width / k), max(1, pic.height / k), true) }
    private fun blur(b: Bitmap): Bitmap { val w = b.width; val h = b.height; val s = IntArray(w * h); b.getPixels(s, 0, w, 0, 0, w, h); val o = IntArray(w * h); for (y in 0 until h) for (x in 0 until w) { var r = 0; var g = 0; var bl = 0; var n = 0; for (yy in max(0, y - 2)..min(h - 1, y + 2)) for (xx in max(0, x - 2)..min(w - 1, x + 2)) { val c = s[yy * w + xx]; r += (c shr 16) and 255; g += (c shr 8) and 255; bl += c and 255; n++ }; o[y * w + x] = Color.rgb(r / n, g / n, bl / n) }; return Bitmap.createBitmap(o, w, h, Bitmap.Config.ARGB_8888) }
    val masked get() = mask != null
    /** the size after the quarter turns */
    fun turned(e: Edit) = if (e.turn % 2 == 0) pic.width.toFloat() to pic.height.toFloat() else pic.height.toFloat() to pic.width.toFloat()
    /** from the picture to its turned, tilted place; the tilt zooms in so that no corner is empty */
    fun matrix(e: Edit): Matrix { val (w, h) = turned(e); val m = Matrix(); m.postTranslate(-pic.width / 2f, -pic.height / 2f); if (e.flip) m.postScale(-1f, 1f); m.postRotate(90f * e.turn); if (e.tilt != 0f) { val r = Math.toRadians(abs(e.tilt).toDouble()); val z = max((w * Math.cos(r) + h * Math.sin(r)) / w, (w * Math.sin(r) + h * Math.cos(r)) / h).toFloat(); m.postScale(z, z); m.postRotate(e.tilt) }; m.postTranslate(w / 2, h / 2); return m }
    /** the whole turned picture, one unit of the canvas is one pixel of it */
    fun draw(c: Canvas, e: Edit, plain: Boolean = false) { val (w, h) = turned(e); c.save(); c.clipRect(0f, 0f, w, h); c.save(); c.concat(matrix(e)); if (plain) { p.shader = shader } else { box.set(e, shader, softShader, if (e.person[Edit.SKIN] > 0) midShader else softShader, if (e.person[Edit.BLUR] > 0) farShader else softShader, maskShader, if (e.over != null) laid(e) else null, pic.width.toFloat(), pic.height.toFloat(), max(1f, max(pic.width, pic.height) / 2400f)); p.shader = box.shader }; p.color = Color.BLACK; c.drawRect(0f, 0f, pic.width.toFloat(), pic.height.toFloat(), p); p.shader = null; c.restore(); if (!plain) for (i in e.marks) ink(c, i, w, h, e); c.restore() }
    private val ip = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private fun ink(c: Canvas, i: Ink, w: Float, h: Float, e: Edit) { ip.reset(); ip.flags = Paint.ANTI_ALIAS_FLAG; ip.strokeCap = Paint.Cap.ROUND; ip.strokeJoin = Paint.Join.ROUND; ip.color = i.col; ip.style = Paint.Style.STROKE; ip.strokeWidth = i.size * w
        if (i.kind == Ink.TEXT) { ip.style = Paint.Style.FILL; ip.textSize = i.size * w; ip.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); ip.textAlign = Paint.Align.CENTER; ip.setShadowLayer(i.size * w * 0.12f, 0f, i.size * w * 0.03f, 0x80000000.toInt()); i.text.split("\n").forEachIndexed { k, s -> c.drawText(s, i.x * w, i.y * h + k * i.size * w * 1.2f, ip) }; return }
        if (i.pts.isEmpty()) return; val a = i.pts.first(); val z = i.pts.last()
        when (i.kind) { Ink.BOX -> c.drawRoundRect(RectF(min(a.x, z.x) * w, min(a.y, z.y) * h, max(a.x, z.x) * w, max(a.y, z.y) * h), ip.strokeWidth, ip.strokeWidth, ip)
            Ink.ARROW -> { val x = z.x * w; val y = z.y * h; c.drawLine(a.x * w, a.y * h, x, y, ip); val an = Math.atan2((y - a.y * h).toDouble(), (x - a.x * w).toDouble()); val r = ip.strokeWidth * 4; for (s in listOf(2.6, -2.6)) c.drawLine(x, y, (x + r * Math.cos(an + s)).toFloat(), (y + r * Math.sin(an + s)).toFloat(), ip) }
            else -> { val path = Path(); path.moveTo(a.x * w, a.y * h); for (k in 1 until i.pts.size) { val q = i.pts[k - 1]; val r = i.pts[k]; path.quadTo(q.x * w, q.y * h, (q.x + r.x) / 2 * w, (q.y + r.y) / 2 * h) }; path.lineTo(z.x * w + 0.1f, z.y * h)
                if (i.kind == Ink.MARKER) { ip.alpha = 110; ip.strokeCap = Paint.Cap.SQUARE }
                if (i.kind == Ink.BLUR) { val s = BitmapShader(tiny, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_NEAREST; val m = Matrix(); m.setScale(pic.width / tiny.width.toFloat(), pic.height / tiny.height.toFloat()); m.postConcat(matrix(e)); setLocalMatrix(m) }; ip.color = Color.BLACK; ip.shader = s }
                c.drawPath(path, ip); ip.shader = null } } }
    /** the finished file, drawn by the graphics chip */
    fun render(e: Edit): Bitmap { val (tw, th) = turned(e); val w = max(1, (tw * e.cut.width()).toInt()); val h = max(1, (th * e.cut.height()).toInt())
        val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 1, HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_CPU_READ_OFTEN); val hr = HardwareRenderer(); val node = RenderNode("out").apply { setPosition(0, 0, w, h) }
        try { hr.setSurface(reader.surface); hr.setContentRoot(node); hr.setLightSourceAlpha(0f, 0f); val c = node.beginRecording(); c.translate(-tw * e.cut.left, -th * e.cut.top); draw(c, e); node.endRecording()
            hr.createRenderRequest().setWaitForPresent(true).syncAndDraw(); val im = reader.acquireNextImage() ?: error("The phone could not draw this picture")
            im.use { i -> i.hardwareBuffer!!.use { hb -> val hw = Bitmap.wrapHardwareBuffer(hb, ColorSpace.get(ColorSpace.Named.SRGB)) ?: error("The phone could not draw this picture"); return hw.copy(Bitmap.Config.ARGB_8888, false) } } } finally { hr.destroy(); node.discardDisplayList(); reader.close() } }
    /** the enhancer: measured from the picture, then made for the chosen kind and strength; the owner's own settings stay under it */
    fun enhance(e: Edit, kind: Int, k: Float) { val from = e.plain ?: e.v.copyOf().also { e.plain = it }; val t = Edit(); auto(t); val v = t.v; fun more(i: Int, x: Float) { v[i] = (v[i] + x).coerceIn(-1f, 1f) }
        when (kind) { 1 -> { more(Edit.CONTRAST, 0.12f); more(Edit.VIB, 0.18f); more(Edit.CLEAR, 0.22f); more(Edit.SHARP, 0.18f); more(Edit.BRILLIANCE, 0.15f) }; 2 -> { more(Edit.SHARP, 0.45f); more(Edit.CLEAR, 0.24f); more(Edit.SMOOTH, 0.12f) }; 3 -> { more(Edit.EXPOSURE, 0.16f); more(Edit.SHADOW, 0.35f); more(Edit.HIGH, -0.2f); more(Edit.SMOOTH, 0.5f); more(Edit.BRILLIANCE, 0.2f) } }
        e.better = kind; e.boost = k; for (i in v.indices) e.v[i] = if (v[i] == 0f) from[i] else (from[i] + v[i] * k).coerceIn(-1f, 1f) }
    /** better light and colour, measured from the picture itself */
    fun auto(e: Edit) { val b = Bitmap.createScaledBitmap(pic, 128, 128, true); val px = IntArray(128 * 128); b.getPixels(px, 0, 128, 0, 0, 128, 128); val hist = IntArray(256); var sat = 0.0; var r0 = 0.0; var g0 = 0.0; var b0 = 0.0
        for (c in px) { val r = (c shr 16) and 255; val g = (c shr 8) and 255; val bl = c and 255; hist[(0.2126 * r + 0.7152 * g + 0.0722 * bl).toInt().coerceIn(0, 255)]++; sat += (max(r, max(g, bl)) - min(r, min(g, bl))) / 255.0; r0 += r; g0 += g; b0 += bl }
        fun at(q: Double): Float { var s = 0; val n = (px.size * q).toInt(); for (i in 0..255) { s += hist[i]; if (s >= n) return i / 255f }; return 1f }
        val lo = at(0.02); val mid = at(0.5); val hi = at(0.98); sat /= px.size; val v = e.v
        v[Edit.EXPOSURE] = ((0.93f - hi) * 0.5f).coerceIn(-0.1f, 0.35f); v[Edit.BRIGHT] = ((0.46f - mid) * 0.75f).coerceIn(-0.18f, 0.35f); v[Edit.SHADOW] = ((0.30f - at(0.2)) * 0.9f).coerceIn(0f, 0.4f); v[Edit.HIGH] = if (hi > 0.96f) -0.28f else 0f; v[Edit.BLACK] = (lo * 1.3f).coerceIn(0f, 0.45f); v[Edit.CONTRAST] = (0.12f + (0.75f - (hi - lo)) * 0.4f).coerceIn(0.05f, 0.35f)
        v[Edit.VIB] = (0.34f - sat.toFloat() * 0.6f).coerceIn(0.05f, 0.32f); v[Edit.SHARP] = 0.22f; v[Edit.CLEAR] = 0.14f; val gray = (r0 + b0) / 2; if (gray > 0) v[Edit.WARM] = (((b0 - r0) / gray).toFloat() * 0.35f).coerceIn(-0.12f, 0.12f) }
}

/** Where the person is, as a small picture: white = person. */
object PersonMask { fun of(buf: java.nio.ByteBuffer, w: Int, h: Int): Bitmap? { buf.rewind(); val f = buf.asFloatBuffer(); val px = IntArray(w * h); var n = 0; for (i in px.indices) { val v = (f.get().coerceIn(0f, 1f) * 255).toInt(); if (v > 150) n++; px[i] = Color.rgb(v, v, v) }; if (n < px.size / 160) return null; val b = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888); val k = 640f / max(w, h); return if (k < 1) Bitmap.createScaledBitmap(b, max(1, (w * k).toInt()), max(1, (h * k).toInt()), true) else b } }

/** The picture on the page: pinch and move, hold to see the original, the frame for the cut, and the finger that draws. */
@RequiresApi(33) @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class Stage(c: Context, var room: Darkroom, private val a: PhotoEditor) : View(c) {
    /** the finger paints over what shall go */
    var healing = false; private var wipe: ArrayList<PointF>? = null; private val rub = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = 0x8CFF3B30.toInt() }
    var cropping = false; set(v) { field = v; zoom = 1f; mx = 0f; my = 0f; invalidate() }
    var drawing = -1; var ratio = 0f; private val d = resources.displayMetrics.density; private var plain = false; private var zoom = 1f; private var mx = 0f; private var my = 0f; private val p = Paint(Paint.ANTI_ALIAS_FLAG); private var now: Ink? = null
    private val pinch = ScaleGestureDetector(c, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { override fun onScale(g: ScaleGestureDetector): Boolean { if (cropping) return true; val z = (zoom * g.scaleFactor).coerceIn(1f, 8f); val k = z / zoom; mx = (mx - (g.focusX - width / 2f)) * k + (g.focusX - width / 2f); my = (my - (g.focusY - height / 2f)) * k + (g.focusY - height / 2f); zoom = z; if (z == 1f) { mx = 0f; my = 0f }; invalidate(); return true } })
    /** the part that shows: all of it while cutting, else only the cut */
    private fun place(): Triple<Float, Float, Float> { val (w, h) = room.turned(a.e); val r = if (cropping) RectF(0f, 0f, 1f, 1f) else a.e.cut; val m = 22 * d; val s = min((width - 2 * m) / (w * r.width()), (height - 2 * m) / (h * r.height())) * zoom; return Triple(s, width / 2f + mx - w * r.centerX() * s, height / 2f + my - h * r.centerY() * s) }
    override fun onDraw(cv: Canvas) { val (s, x, y) = place(); val (w, h) = room.turned(a.e); val r = a.e.cut; cv.save(); cv.translate(x, y); cv.scale(s, s); if (!cropping) cv.clipRect(w * r.left, h * r.top, w * r.right, h * r.bottom); room.draw(cv, a.e, plain); wipe?.let { l -> rub.strokeWidth = a.healSize * 2 / zoom * w; val q = Path(); l.forEachIndexed { i, o -> if (i == 0) { q.moveTo(o.x * w, o.y * h); q.lineTo(o.x * w + 0.1f, o.y * h) } else q.lineTo(o.x * w, o.y * h) }; cv.drawPath(q, rub) }; cv.restore()
        if (cropping) { val q = RectF(x + w * s * r.left, y + h * s * r.top, x + w * s * r.right, y + h * s * r.bottom); p.style = Paint.Style.FILL; p.color = 0xA6000000.toInt(); cv.save(); cv.clipOutRect(q); cv.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p); cv.restore(); p.style = Paint.Style.STROKE; p.color = 0x88FFFFFF.toInt(); p.strokeWidth = d
            for (k in 1..2) { cv.drawLine(q.left + q.width() * k / 3, q.top, q.left + q.width() * k / 3, q.bottom, p); cv.drawLine(q.left, q.top + q.height() * k / 3, q.right, q.top + q.height() * k / 3, p) }; p.color = Color.WHITE; p.strokeWidth = 1.5f * d; cv.drawRect(q, p); p.strokeWidth = 4 * d; p.strokeCap = Paint.Cap.ROUND; val g = 20 * d
            for ((cx, sx) in listOf(q.left to 1, q.right to -1)) for ((cy, sy) in listOf(q.top to 1, q.bottom to -1)) { cv.drawLine(cx, cy, cx + g * sx, cy, p); cv.drawLine(cx, cy, cx, cy + g * sy, p) } } }
    private var grab = 0; private var lx = 0f; private var ly = 0f; private var many = false; private val hold = Runnable { plain = true; invalidate() }; private var moveText: Ink? = null
    override fun onTouchEvent(e: MotionEvent): Boolean { pinch.onTouchEvent(e); val (s, x, y) = place(); val (w, h) = room.turned(a.e); val u = (e.x - x) / (w * s); val v = (e.y - y) / (h * s); val r = a.e.cut
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { many = false; lx = e.x; ly = e.y; if (cropping) { a.mark(); val t = 34 * d; fun near(p: Float, q: Float) = abs(p - q) < t
                    val L = x + w * s * r.left; val R = x + w * s * r.right; val T = y + h * s * r.top; val B = y + h * s * r.bottom; grab = (if (near(e.x, L)) 1 else if (near(e.x, R)) 2 else 0) or (if (near(e.y, T)) 4 else if (near(e.y, B)) 8 else 0); if (grab == 0 && e.x in L..R && e.y in T..B) grab = 16 }
                else if (healing) { if (!a.busy) wipe = arrayListOf(PointF(u, v)) }
                else if (drawing >= 0) { if (drawing == Ink.TEXT) { moveText = a.e.marks.lastOrNull { it.kind == Ink.TEXT && abs(it.y * h - v * h - it.size * w * 0.35f) < it.size * w * 1.1f && abs(it.x - u) < max(0.12f, it.size * it.text.length * 0.32f) }; if (moveText == null) a.askText(u, v) else a.mark() } else { a.mark(); now = Ink(drawing, a.inkCol, a.inkSize / zoom * if (drawing == Ink.BLUR) 3.2f else if (drawing == Ink.MARKER) 2.4f else 1f).apply { pts += PointF(u, v) }; a.e.marks += now!! } }
                else postDelayed(hold, 260) }
            MotionEvent.ACTION_POINTER_DOWN -> { many = true; removeCallbacks(hold); plain = false; now?.let { a.e.marks -= it }; now = null; wipe = null; grab = 0 }
            MotionEvent.ACTION_POINTER_UP -> { val k = if (e.actionIndex == 0) 1 else 0; lx = e.getX(k); ly = e.getY(k); return true }
            MotionEvent.ACTION_MOVE -> { val dx = e.x - lx; val dy = e.y - ly; if (many) { if (!cropping && zoom > 1f && !pinch.isInProgress) { mx += dx; my += dy } } else if (cropping) cut(dx / (w * s), dy / (h * s), w / h) else if (moveText != null) { moveText!!.x += dx / (w * s); moveText!!.y += dy / (h * s) } else if (wipe != null) { val z = wipe!!.last(); if (abs(z.x - u) * w + abs(z.y - v) * h > a.healSize / zoom * w * 0.25f) wipe!! += PointF(u, v) } else if (now != null) now!!.pts += PointF(u, v) else if (healing) { } else if (drawing < 0) { if (abs(dx) + abs(dy) > 8 * d) removeCallbacks(hold); if (zoom > 1f && !plain) { mx += dx; my += dy } }; lx = e.x; ly = e.y }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { removeCallbacks(hold); plain = false; wipe?.let { l -> if (e.actionMasked == MotionEvent.ACTION_UP) { val m = room.matrix(a.e); val i = Matrix(); m.invert(i); val pw = room.pic.width.toFloat(); val f = FloatArray(2); val one = FloatArray(9).also { q -> i.getValues(q) }; val k = kotlin.math.hypot(one[Matrix.MSCALE_X], one[Matrix.MSKEW_Y]); a.heal(l.map { q -> f[0] = q.x * w; f[1] = q.y * h; i.mapPoints(f); PointF(f[0] / pw, f[1] / pw) }, a.healSize / zoom * w * k / pw) } }; wipe = null
                if (now != null || moveText != null || cropping && grab != 0) a.kept(); now = null; moveText = null; grab = 0 } }
        invalidate(); return true }
    private fun cut(dx: Float, dy: Float, shape: Float) { val r = a.e.cut; if (grab == 0) return; val m = 0.06f; if (grab == 16) { val x = dx.coerceIn(-r.left, 1 - r.right); val y = dy.coerceIn(-r.top, 1 - r.bottom); r.offset(x, y); return }
        if (grab and 1 != 0) r.left = (r.left + dx).coerceIn(0f, r.right - m); if (grab and 2 != 0) r.right = (r.right + dx).coerceIn(r.left + m, 1f); if (grab and 4 != 0) r.top = (r.top + dy).coerceIn(0f, r.bottom - m); if (grab and 8 != 0) r.bottom = (r.bottom + dy).coerceIn(r.top + m, 1f)
        if (ratio > 0f) { val k = ratio / shape; if (grab and 3 != 0) { var hh = r.width() / k; val up = grab and 4 != 0; val most = if (up) r.bottom else 1 - r.top; if (hh > most) { hh = most; val ww = hh * k; if (grab and 1 != 0) r.left = r.right - ww else r.right = r.left + ww }; if (up) r.top = r.bottom - hh else r.bottom = r.top + hh } else { var ww = r.height() * k; val most = 1 - r.left; if (ww > most) { ww = most; val hh = ww / k; if (grab and 4 != 0) r.top = r.bottom - hh else r.bottom = r.top + hh }; r.right = r.left + ww } } }
    /** the largest cut of this shape in the middle; 0 = free */
    fun shape(k: Float) { ratio = k; if (k <= 0f) return; val (w, h) = room.turned(a.e); val q = k / (w / h); val r = a.e.cut; if (q >= 1) r.set(0f, 0.5f - 0.5f / q, 1f, 0.5f + 0.5f / q) else r.set(0.5f - q / 2, 0f, 0.5f + q / 2, 1f); invalidate() }
}

/** A scale that is pulled left and right, with its zero in the middle or at the left. */
@SuppressLint("ClickableViewAccessibility", "ViewConstructor")
class Dial(c: Context, private val both: Boolean, start: Float, private val begin: () -> Unit, private val end: () -> Unit, private val move: (Float) -> Unit) : View(c) {
    private var v = start; private val d = resources.displayMetrics.density; private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD) }; private var lx = 0f
    init { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(c, 58)) }
    override fun onTouchEvent(e: MotionEvent): Boolean { when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { lx = e.x; begin(); parent.requestDisallowInterceptTouchEvent(true) }; MotionEvent.ACTION_MOVE -> { val o = v; v = (v - (e.x - lx) / (width * 0.62f)).coerceIn(if (both) -1f else 0f, 1f); lx = e.x; if (abs(v) < 0.015f && abs(o) >= 0.015f) performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); move(if (abs(v) < 0.012f) 0f else v); invalidate() }; MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> end() }; return true }
    override fun onDraw(cv: Canvas) { val mid = width / 2f; val gap = width * 0.62f / 50; val y = 40 * d; for (k in (if (both) -50 else 0)..50) { val x = mid + (k / 50f - v) * 50 * gap; if (x < 0 || x > width) continue; val big = k % 10 == 0; val fade = (1 - abs(x - mid) / mid).coerceIn(0f, 1f); p.color = Color.argb(((if (big) 230 else 120) * fade).toInt(), 255, 255, 255); p.strokeWidth = (if (big) 1.8f else 1.2f) * d; cv.drawLine(x, y, x, y + (if (big) 13 else 9) * d, p); if (k == 0) cv.drawCircle(x, y - 6 * d, 2.2f * d, p) }
        p.color = 0xFFB7F34D.toInt(); p.strokeWidth = 2.6f * d; cv.drawLine(mid, y - 4 * d, mid, y + 16 * d, p); p.textSize = 15 * d; cv.drawText((v * 100).toInt().toString(), mid, 20 * d, p) }
}

/** Left and right choose the colour, up and down how much of it. */
@SuppressLint("ClickableViewAccessibility", "ViewConstructor")
class HuePad(c: Context, private var h: Float, private var s: Float, private val begin: () -> Unit, private val end: () -> Unit, private val move: (Float, Float) -> Unit) : View(c) {
    private val d = resources.displayMetrics.density; private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val q = RectF()
    init { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(c, 66)).apply { setMargins(Ui.dp(c, 16), 0, Ui.dp(c, 16), Ui.dp(c, 10)) }; contentDescription = "Colour and amount" }
    override fun onSizeChanged(w: Int, hh: Int, a: Int, b: Int) { q.set(8 * d, 4 * d, w - 8 * d, hh - 4 * d); val row = LinearGradient(q.left, 0f, q.right, 0f, IntArray(13) { Color.HSVToColor(floatArrayOf(it * 30f % 360, 0.85f, 1f)) }, null, Shader.TileMode.CLAMP); p.shader = ComposeShader(row, LinearGradient(0f, q.top, 0f, q.bottom, 0x0026282C, 0xFF26282C.toInt(), Shader.TileMode.CLAMP), PorterDuff.Mode.SRC_OVER) }
    override fun onTouchEvent(e: MotionEvent): Boolean { when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { begin(); parent.requestDisallowInterceptTouchEvent(true); at(e) }; MotionEvent.ACTION_MOVE -> at(e); MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> end() }; return true }
    private fun at(e: MotionEvent) { h = ((e.x - q.left) / q.width()).coerceIn(0f, 0.999f); s = (1 - (e.y - q.top) / q.height()).coerceIn(0f, 1f); if (s < 0.05f) s = 0f; move(h, s); invalidate() }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.WHITE; strokeWidth = 3 * d; setShadowLayer(3 * d, 0f, 0f, 0x99000000.toInt()) }
    override fun onDraw(c: Canvas) { c.drawRoundRect(q, 14 * d, 14 * d, p); c.drawCircle(q.left + h * q.width(), q.bottom - s * q.height(), 9 * d, ring) }
}

/** Touch the line to make a point, pull it, and pull it out at the side or press it twice to take it away. */
@SuppressLint("ClickableViewAccessibility", "ViewConstructor")
class CurveView(c: Context, private var pts: FloatArray, private val col: Int, private val begin: () -> Unit, private val end: () -> Unit, private val move: (FloatArray) -> Unit) : View(c) {
    private val d = resources.displayMetrics.density; private val p = Paint(Paint.ANTI_ALIAS_FLAG); private var grab = -1; private var tap = 0L; private var tapAt = -1
    private val box get() = RectF(24 * d, 12 * d, width - 24 * d, height - 12 * d)
    init { contentDescription = "Curve" }
    private fun set(x: List<Pair<Float, Float>>) { pts = FloatArray(x.size * 2) { if (it % 2 == 0) x[it / 2].first else x[it / 2].second }; move(pts); invalidate() }
    private fun list() = (0 until pts.size / 2).map { pts[it * 2] to pts[it * 2 + 1] }
    override fun onTouchEvent(e: MotionEvent): Boolean { val b = box; val x = ((e.x - b.left) / b.width()).coerceIn(0f, 1f); val y = ((b.bottom - e.y) / b.height()).coerceIn(0f, 1f)
        when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { begin(); parent.requestDisallowInterceptTouchEvent(true); val l = list(); val near = l.indices.minByOrNull { abs(l[it].first - x) * b.width() }!!; if (abs(l[near].first - x) * b.width() < 24 * d) { grab = near; if (tapAt == near && e.eventTime - tap < 320 && near in 1 until l.size - 1) { set(l.filterIndexed { i, _ -> i != near }); grab = -1; tapAt = -1 } else { tap = e.eventTime; tapAt = near } } else if (l.size < 9) { val i = l.indexOfFirst { it.first > x }; if (i > 0) { set(l.toMutableList().apply { add(i, x to y) }); grab = i } } }
            MotionEvent.ACTION_MOVE -> if (grab >= 0) { val l = list().toMutableList(); val last = l.size - 1; if (grab in 1 until last && (e.y < b.top - 36 * d || e.y > b.bottom + 36 * d)) { l.removeAt(grab); grab = -1 } else l[grab] = (if (grab == 0) x.coerceIn(0f, l[1].first - 0.03f) else if (grab == last) x.coerceIn(l[last - 1].first + 0.03f, 1f) else x.coerceIn(l[grab - 1].first + 0.03f, l[grab + 1].first - 0.03f)) to y; set(l) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { grab = -1; end() } }; return true }
    override fun onDraw(c: Canvas) { val b = box; p.style = Paint.Style.FILL; p.color = 0xFF1A1C20.toInt(); c.drawRoundRect(b, 12 * d, 12 * d, p); p.style = Paint.Style.STROKE; p.strokeWidth = d; p.color = 0x26FFFFFF; for (k in 1..3) { c.drawLine(b.left + b.width() * k / 4, b.top, b.left + b.width() * k / 4, b.bottom, p); c.drawLine(b.left, b.top + b.height() * k / 4, b.right, b.top + b.height() * k / 4, p) }; c.drawLine(b.left, b.bottom, b.right, b.top, p)
        val t = Curve.table(pts); val q = Path(); for (k in 0..255) { val x = b.left + b.width() * k / 255f; val y = b.bottom - t[k] * b.height(); if (k == 0) q.moveTo(x, y) else q.lineTo(x, y) }; p.color = col; p.strokeWidth = 2.6f * d; c.drawPath(q, p); for ((x, y) in list()) { p.style = Paint.Style.FILL; p.color = 0xFF0E0F11.toInt(); c.drawCircle(b.left + x * b.width(), b.bottom - y * b.height(), 7 * d, p); p.style = Paint.Style.STROKE; p.color = col; c.drawCircle(b.left + x * b.width(), b.bottom - y * b.height(), 7 * d, p) } }
}

@SuppressLint("NewApi")
class PhotoEditor : Host() {
    lateinit var e: Edit; private var room: Darkroom? = null; private lateinit var stage: Stage; private lateinit var src: Uri; private lateinit var panel: FrameLayout; private lateinit var modes: LinearLayout; private lateinit var undoBtn: View; private lateinit var redoBtn: View; private lateinit var saveBtn: View; private var mode = 0; private var tool = Edit.EXPOSURE; private val back = ArrayList<Edit>(); private val fore = ArrayList<Edit>(); private var before: Edit? = null; var inkCol = 0xFFFF3B30.toInt(); var inkSize = 0.012f; private var inkKind = Ink.PEN; private var thumbs: List<Bitmap> = emptyList(); var healSize = 0.02f; /** a place is being filled */ var busy = false; private lateinit var first: Bitmap; private var mask: Bitmap? = null; private var noPerson = false; private var second: Bitmap? = null; private var secondOf: String? = null; private var healed: List<Heal> = emptyList(); private var who = Edit.BLUR
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor(); private lateinit var hold: FrameLayout
    override fun home(): Screen = object : Screen { override val view = View(this@PhotoEditor) }
    private fun white(s: String, z: Float, bold: Boolean = false) = Ui.label(this, s, z, Color.WHITE, bold)
    private fun round(icon: String, about: String, f: () -> Unit) = FrameLayout(this).apply { val s = Ui.dp(context, 44); layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = Ui.dp(context, 8) }; background = Ui.roundBg(context, 0xFF26282C.toInt(), 99, 0); addView(IconView(context, icon, Color.WHITE, 21), FrameLayout.LayoutParams(Ui.dp(context, 21), Ui.dp(context, 21), Gravity.CENTER)); contentDescription = about; Ui.pressable(this); setOnClickListener { f() } }
    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); super.onCreate(b); src = intent.data ?: run { finish(); return }; e = Edit()
        val box = vbox(this).apply { setBackgroundColor(0xFF0E0F11.toInt()) }; val top = hbox(this).apply { val q = Ui.dp(context, 12); setPadding(q, Ui.dp(context, 6), q, Ui.dp(context, 6)) }
        top.addView(round("close", "Close") { quit() }); top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)); undoBtn = round("back", "Undo") { step(back, fore) }; redoBtn = round("back", "Redo") { step(fore, back) }.apply { rotation = 180f }; top.addView(undoBtn); top.addView(redoBtn); top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        saveBtn = white("Save", 15f, true).apply { setTextColor(0xFF15210A.toInt()); background = Ui.roundBg(context, 0xFFB7F34D.toInt(), 99, 0); val h = Ui.dp(context, 20); val v = Ui.dp(context, 12); setPadding(h, v, h, v); Ui.pressable(this); setOnClickListener { save() } }; top.addView(saveBtn); box.addView(top)
        hold = FrameLayout(this); box.addView(hold, LinearLayout.LayoutParams(-1, 0, 1f)); panel = FrameLayout(this); box.addView(panel, LinearLayout.LayoutParams(-1, Ui.dp(this, 142))); modes = hbox(this); box.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; isFillViewport = true; addView(modes, FrameLayout.LayoutParams(-2, -1)) }, LinearLayout.LayoutParams(-1, Ui.dp(this, 60))); setContentView(box)
        androidx.core.view.WindowCompat.getInsetsController(window, box).apply { isAppearanceLightStatusBars = false; isAppearanceLightNavigationBars = false }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(box) { v, i -> val s = i.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout()); v.setPadding(s.left, s.top, s.right, s.bottom); i }
        hold.addView(android.widget.ProgressBar(this), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        bg { val p = try { Tools.load(this, src, 2400) } catch (_: Exception) { null }; val r = p?.let { first = it.copy(Bitmap.Config.ARGB_8888, false); Darkroom(first) }; ui { if (r == null) { toast("This picture cannot be edited"); finish() } else if (!isDestroyed) { room = r; if (intent.getBooleanExtra("auto", false)) { mark(); r.auto(e); kept() }; stage = Stage(this, r, this); hold.removeAllViews(); hold.addView(stage, FrameLayout.LayoutParams(-1, -1)); show(intent.getIntExtra("page", 8).coerceIn(0, 8)) } } } }
    override fun leave() = quit()
    private fun quit() { if (back.isEmpty()) finish() else Sheet(this, "Leave without saving?").apply { buttons("Leave", true, "Stay") { finish(); true } }.show() }

    // ── undo ──
    fun mark() { if (before == null) before = e.copy() }
    fun kept() { val o = before; before = null; if (o != null && !o.same(e)) { back += o; if (back.size > 60) back.removeAt(0); fore.clear() }; dim() }
    private fun step(from: ArrayList<Edit>, to: ArrayList<Edit>) { if (from.isEmpty()) return; to += e.copy(); e = from.removeAt(from.size - 1); dim(); show(mode); stage.invalidate(); rebuild() }

    // ── the picture under the settings: healed places, the person, the second picture ──
    /** makes the room again when something changed that is not only a number */
    private fun rebuild(then: () -> Unit = {}) { val want = e.heals.toList(); val o = e.over; if (want == healed && o == secondOf && (mask == null) == (room?.masked != true)) { then(); return }; busy = true; val m = mask
        worker.execute { val r = try { val b = if (want.isEmpty()) first else first.copy(Bitmap.Config.ARGB_8888, true).also { Healer.apply(it, want) }; if (o != secondOf) second = o?.let { u -> try { Tools.load(this, Uri.parse(u), 1800).copy(Bitmap.Config.ARGB_8888, false) } catch (_: Throwable) { null } }; Darkroom(b, m, second) } catch (x: Throwable) { android.util.Log.e("SyedGallery", "rebuild", x); null }
            ui { busy = false; if (!isDestroyed) { if (r != null) { healed = want; secondOf = o; room = r; stage.room = r; stage.invalidate() } else toast("The phone has too little memory for this"); then(); if (mode == 5 && mask == null && !noPerson) show(5); if (r != null && (e.heals != want || e.over != o)) rebuild() } } } }
    fun heal(l: List<PointF>, r: Float) { mark(); e.heals += Heal(l, r); kept(); rebuild { if (mode == 6) show(6) } }
    private fun findPerson() { if (mask != null || noPerson || busy) return; busy = true; toast("Finding the person…")
        try { com.google.mlkit.vision.segmentation.Segmentation.getClient(com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions.Builder().setDetectorMode(com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build()).process(com.google.mlkit.vision.common.InputImage.fromBitmap(first, 0)).addOnSuccessListener { r -> worker.execute { val b = try { PersonMask.of(r.buffer, r.width, r.height) } catch (_: Throwable) { null }; ui { busy = false; if (isDestroyed) return@ui; if (b == null) { noPerson = true; toast("No person was found in this picture"); if (mode == 5) show(5) } else { mask = b; rebuild { if (mode == 5) show(5) } } } } }.addOnFailureListener { busy = false; noPerson = true; if (!isDestroyed) { toast("The person could not be found"); if (mode == 5) show(5) } } } catch (_: Throwable) { busy = false; noPerson = true } }
    private fun dim() { undoBtn.alpha = if (back.isEmpty()) 0.35f else 1f; redoBtn.alpha = if (fore.isEmpty()) 0.35f else 1f }

    // ── the pages ──
    private fun show(m: Int) { mode = m; dim(); modes.removeAllViews(); for ((i, x) in listOf(8 to ("bolt" to "Enhance"), 0 to ("tools" to "Adjust"), 1 to ("wand" to "Filters"), 2 to ("expand" to "Crop"), 3 to ("edit" to "Draw"), 4 to ("dial" to "Colour"), 5 to ("kids" to "Portrait"), 6 to ("broom" to "Remove"), 9 to ("cut" to "Background"), 7 to ("clone" to "Double"))) modes.addView(vbox(this).apply { gravity = Gravity.CENTER; val c = if (i == m) 0xFFB7F34D.toInt() else 0xFFB8BBC2.toInt(); addView(IconView(context, x.first, c, 21)); addView(Ui.label(context, x.second, 11.5f, c, i == m).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(context, 5), 0, 0) }); isFocusable = true; contentDescription = x.second; setOnClickListener { if (i == 9) background() else show(i) } }, LinearLayout.LayoutParams(Ui.dp(this, 78), -1))
        stage.cropping = m == 2; stage.drawing = if (m == 3) inkKind else -1; stage.healing = m == 6; panel.layoutParams = panel.layoutParams.apply { height = Ui.dp(this@PhotoEditor, if (m == 4) (if (colours.part == 2) 262 else 172) else 142) }; panel.removeAllViews(); val p = vbox(this).apply { gravity = Gravity.BOTTOM }; panel.addView(p, FrameLayout.LayoutParams(-1, -1)); when (m) { 0 -> adjust(p); 1 -> filters(p); 2 -> crop(p); 3 -> draw(p); 4 -> colour(p); 5 -> portrait(p); 6 -> remove(p); 8 -> enhance(p); else -> double(p) }; stage.invalidate() }
    private fun enhance(p: LinearLayout) { if (e.better >= 0) p.addView(Dial(this, false, e.boost, { mark() }, { kept() }) { x -> room!!.enhance(e, e.better, x); stage.invalidate() }) else p.addView(white("One touch for better light, colour and sharpness", 14f).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, Ui.dp(context, 16)) })
        strip(p, e.better) { r -> for ((k, n) in Edit.BETTER.withIndex()) r.addView(chip(n, k == e.better) { mark(); room!!.enhance(e, k, if (e.better < 0) 0.8f else e.boost); kept(); show(8); stage.invalidate() }); clear(r, e.better >= 0) { e.plain?.let { System.arraycopy(it, 0, e.v, 0, it.size) }; e.plain = null; e.better = -1 } } }
    /** what the owner sets by hand from here on stands on its own; the enhancer would start again on top of it */
    private fun settle() { if (e.better >= 0) { e.better = -1; e.plain = null } }
    /** cutting out has its own page; it gets the picture as it looks now */
    private fun background() { if (room == null) return; if (busy) { toast("One moment, the last step is still being done"); return }; if (before != null) kept(); if (back.isEmpty()) { CutoutActivity.open(this, src); return }; val job = e.copy(); val who = mask; busy = true; toast("One moment…")
        bg { val f = try { File(cacheDir, "cut-${System.nanoTime()}.jpg").also { o -> cacheDir.listFiles()?.forEach { if (it.name.startsWith("cut-")) it.delete() }; val b = whole(job, who); o.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 97, it) } } } catch (x: Throwable) { android.util.Log.e("SyedGallery", "background", x); null }; ui { busy = false; if (!isDestroyed) { if (f == null) toast("The phone has too little memory for this") else CutoutActivity.open(this, Uri.fromFile(f)) } } } }
    private fun strip(p: LinearLayout, at: Int = -1, fill: (LinearLayout) -> Unit) = Dark.strip(p, at, fill)
    private fun chip(s: String, on: Boolean, f: () -> Unit): TextView = Dark.chip(this, s, on, f)
    private fun adjust(p: LinearLayout) { p.addView(Dial(this, tool !in Edit.UP, e.v[tool], { mark() }, { kept() }) { x -> settle(); e.v[tool] = x; stage.invalidate() }); strip(p, tool + 1) { r -> for ((i, n) in Edit.NAMES.withIndex()) r.addView(chip(if (e.v[i] != 0f) "$n •" else n, i == tool) { tool = i; show(0) }) } }
    private fun filters(p: LinearLayout) { if (e.filter > 0) p.addView(Dial(this, false, e.strength, { mark() }, { kept() }) { x -> e.strength = x; stage.invalidate() })
        if (thumbs.isEmpty()) { val r = room!!; val z = Ui.dp(this, 62); bg { val s = min(r.pic.width, r.pic.height); val q = Bitmap.createScaledBitmap(Bitmap.createBitmap(r.pic, (r.pic.width - s) / 2, (r.pic.height - s) / 2, s, s), z, z, true).copy(Bitmap.Config.ARGB_8888, false); val d = Darkroom(q); val l = FILTERS.indices.map { i -> try { d.render(Edit().apply { filter = i }) } catch (_: Throwable) { q } }; ui { thumbs = l; if (mode == 1 && !isDestroyed) show(1) } }; return }
        strip(p, e.filter) { r -> for ((i, f) in FILTERS.withIndex()) r.addView(vbox(this).apply { gravity = Gravity.CENTER_HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = Ui.dp(context, 8) }; addView(android.widget.ImageView(context).apply { setImageBitmap(thumbs[i]); rounded(this, 14); if (i == e.filter) { foreground = GradientDrawableRing(Ui.dp(context, 14).toFloat(), Ui.dp(context, 3)) } }, LinearLayout.LayoutParams(Ui.dp(context, 62), Ui.dp(context, 62))); addView(Ui.label(context, f.name, 10.5f, if (i == e.filter) 0xFFB7F34D.toInt() else 0xFFB8BBC2.toInt()).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(context, 5), 0, 0) }); isFocusable = true; contentDescription = "Filter ${f.name}"; setOnClickListener { mark(); e.filter = i; e.strength = 1f; kept(); show(1) } }) } }
    private fun GradientDrawableRing(r: Float, w: Int) = android.graphics.drawable.GradientDrawable().apply { cornerRadius = r; setStroke(w, 0xFFB7F34D.toInt()) }
    private fun crop(p: LinearLayout) { p.addView(Dial(this, true, e.tilt / 45f, { mark() }, { kept() }) { x -> e.tilt = x * 45f; stage.invalidate() }); strip(p) { r -> r.addView(round("rotate", "Turn") { mark(); e.turn = (e.turn + 1) % 4; e.cut.set(0f, 0f, 1f, 1f); if (stage.ratio > 0f) stage.shape(stage.ratio); kept(); stage.invalidate() }); r.addView(round("squeeze", "Mirror") { mark(); e.flip = !e.flip; kept(); stage.invalidate() })
        val (w, h) = room!!.turned(e); for ((n, k) in listOf("Free" to 0f, "Original" to w / h, "1:1" to 1f, "4:5" to 0.8f, "3:4" to 0.75f, "9:16" to 9f / 16, "16:9" to 16f / 9, "4:3" to 4f / 3, "3:2" to 1.5f)) r.addView(chip(n, abs(stage.ratio - k) < 0.001f) { mark(); stage.shape(k); kept(); show(2) }); r.addView(chip("Reset", false) { mark(); e.cut.set(0f, 0f, 1f, 1f); e.tilt = 0f; e.turn = 0; e.flip = false; stage.ratio = 0f; kept(); show(2) }) } }
    private fun draw(p: LinearLayout) { val cols = listOf(0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759, 0xFF0A84FF, 0xFFAF52DE, 0xFFFFFFFF, 0xFF000000).map { it.toInt() }
        strip(p) { r -> for (c in cols) r.addView(View(this).apply { val s = Ui.dp(context, 34); layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = Ui.dp(context, 10) }; background = Ui.roundBg(context, c, 99, if (c == inkCol) 0xFFB7F34D.toInt() else 0x55FFFFFF).apply { setStroke(Ui.dp(context, if (c == inkCol) 3 else 1), if (c == inkCol) 0xFFB7F34D.toInt() else 0x55FFFFFF) }; setOnClickListener { inkCol = c; show(3) } }); for ((n, z) in listOf("Thin" to 0.006f, "Medium" to 0.012f, "Thick" to 0.024f)) r.addView(chip(n, inkSize == z) { inkSize = z; show(3) }) }
        strip(p) { r -> for ((i, n) in listOf(Ink.PEN to "Pen", Ink.MARKER to "Marker", Ink.BLUR to "Hide with blocks", Ink.TEXT to "Text", Ink.ARROW to "Arrow", Ink.BOX to "Box")) r.addView(chip(n, inkKind == i) { inkKind = i; show(3); if (i == Ink.TEXT) askText(0.5f, 0.5f) }); if (e.marks.isNotEmpty()) r.addView(chip("Remove last", false) { mark(); e.marks.removeAt(e.marks.size - 1); kept(); show(3) }) } }
    fun askText(x: Float, y: Float) { val s = Sheet(this, "Text"); val f = edit(this, "Write here").apply { isSingleLine = false; maxLines = 4 }; s.box.addView(f); s.buttons("Add") { val t = f.text.toString().trim(); if (t.isNotEmpty()) { mark(); e.marks += Ink(Ink.TEXT, inkCol, 0.06f * (inkSize / 0.012f).coerceIn(0.7f, 1.7f), text = t, x = x.coerceIn(0.1f, 0.9f), y = y.coerceIn(0.08f, 0.92f)); kept(); stage.invalidate() }; true }; s.show(); f.requestFocus(); f.postDelayed({ getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(f, 0) }, 200) }

    private fun clear(r: LinearLayout, on: Boolean, f: () -> Unit) { if (on) r.addView(chip("Clear", false) { mark(); f(); kept(); show(mode); stage.invalidate() }) }
    private val colours by lazy { ColourPanel(this, { e }, { mark() }, { kept() }, { show(4) }) { stage.invalidate() } }
    private fun colour(p: LinearLayout) = colours.fill(p)
    private fun portrait(p: LinearLayout) { if (mask == null) { p.addView(white(if (noPerson) "No person was found in this picture" else "Finding the person…", 14f).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, Ui.dp(context, 50)) }); if (!noPerson) findPerson(); return }
        p.addView(Dial(this, who > Edit.SKIN, e.person[who], { mark() }, { kept(); show(5) }) { x -> e.person[who] = x; stage.invalidate() }); strip(p, who) { r -> for ((k, n) in Edit.PERSON.withIndex()) r.addView(chip(if (e.person[k] != 0f) "$n •" else n, k == who) { who = k; show(5) }); clear(r, e.person.any { it != 0f }) { e.person.fill(0f) } } }
    private fun remove(p: LinearLayout) { p.addView(white("Paint over a spot, a wire or a small thing", 14f).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, Ui.dp(context, 16)) }); strip(p) { r -> for ((n, z) in listOf("Small" to 0.01f, "Medium" to 0.02f, "Large" to 0.04f)) r.addView(chip(n, healSize == z) { healSize = z; show(6) }); if (e.heals.isNotEmpty()) { r.addView(chip("Bring last back", false) { if (!busy) { mark(); e.heals.removeAt(e.heals.size - 1); kept(); rebuild { if (mode == 6) show(6) } } }) } } }
    private fun double(p: LinearLayout) { if (e.over != null) p.addView(Dial(this, false, e.force, { mark() }, { kept() }) { x -> e.force = x; stage.invalidate() })
        strip(p, if (e.over == null) -1 else e.mix + 1) { r -> r.addView(chip(if (e.over == null) "Choose the second picture" else "Other picture", e.over == null) { Pick.one(this) { u -> mark(); e.over = u.toString(); kept(); rebuild { show(7) } } }); if (e.over != null) { for ((k, n) in Edit.MIXES.withIndex()) r.addView(chip(n, k == e.mix) { mark(); e.mix = k; kept(); show(7); stage.invalidate() }); r.addView(chip("Take away", false) { mark(); e.over = null; kept(); rebuild { show(7) } }) } } }

    /** the edited picture in full size */
    private fun whole(job: Edit, who: Bitmap?): Bitmap { val full = try { Tools.load(this, src, 8000).copy(Bitmap.Config.ARGB_8888, false) } catch (_: OutOfMemoryError) { Tools.load(this, src, 4096).copy(Bitmap.Config.ARGB_8888, false) }; fun room(max: Int, b: Bitmap): Darkroom { val z = if (job.heals.isEmpty()) b else b.copy(Bitmap.Config.ARGB_8888, true).also { Healer.apply(it, job.heals) }; return Darkroom(z, if (job.person.any { it != 0f }) who else null, job.over?.let { u -> Tools.load(this, Uri.parse(u), min(4096, max)).copy(Bitmap.Config.ARGB_8888, false) }) }
        return try { room(8000, full).render(job) } catch (x: Throwable) { if (max(full.width, full.height) <= 4096) throw x; room(2400, Tools.load(this, src, 4096).copy(Bitmap.Config.ARGB_8888, false)).render(job) } }
    /** The original is read again in full size. The owner says first whether it becomes a copy or takes the place of the original. */
    private fun save() { room ?: return; if (busy) { toast("One moment, the last step is still being done"); return }; Saving.ask(this, src) { write(it) } }
    private fun write(old: Media?) { val who = mask; if (before != null) kept(); val job = e.copy(); saveBtn.isEnabled = false; saveBtn.alpha = 0.5f; toast("Saving…")
        bg { var why = "It could not be saved"; val u = try { val out = whole(job, who); if (old == null) Tools.saveImage(this, out, "Edited", false) else Saving.replace(applicationContext, old, out) } catch (x: Throwable) { android.util.Log.e("SyedGallery", "save", x); if (x is IllegalStateException && x.message != null) why = x.message!! + ". Nothing was changed."; null }
            ui { saveBtn.isEnabled = true; saveBtn.alpha = 1f; if (u == null) toast(why) else { Lib.load(this, true); toast(if (old == null) Saving.COPY else "The original was replaced. The old one is in the bin."); setResult(RESULT_OK, android.content.Intent().setData(u)); if (intent.getBooleanExtra("open", true)) startActivity(android.content.Intent(this, ViewerActivity::class.java).setData(u)); finish() } } } }
    override fun onDestroy() { super.onDestroy(); worker.shutdown() }
    companion object { fun open(c: Context, u: Uri, auto: Boolean = false, page: Int = 8) = c.startActivity(android.content.Intent(c, if (Build.VERSION.SDK_INT >= 33) PhotoEditor::class.java else EditorActivity::class.java).setData(u).putExtra("auto", auto).putExtra("page", page)) }
}
