package com.shad.photosearch

import android.graphics.*
import androidx.annotation.RequiresApi
import com.shad.syed.core.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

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
