package com.shad.photosearch

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.hardware.HardwareBuffer
import android.media.ImageReader
import androidx.annotation.RequiresApi
import kotlin.math.max

/** A look of the camera: the colours, and how fair and how soft the skin becomes with it. */
class Tone(val look: Look2, val fair: Float = 0f, val soft: Float = 0f) { val name get() = look.name }
val TONES = listOf(Tone(Look2("Plain")),
    Tone(Look2("Fair", 1.02f, 0.02f, -0.02f, 0.02f, 0f, 0x808080, 0x828081, 0.03f), 0.70f, 0.45f), Tone(Look2("Fair glow", 1.04f, -0.03f, 0.03f, 0.02f, 0.02f, 0x828082, 0x858382, 0.07f), 0.88f, 0.62f), Tone(Look2("Fair rose", 1.05f, 0f, 0f, 0.09f, 0.01f, 0x848084, 0x868283, 0.04f), 0.72f, 0.5f), Tone(Look2("Fair gold", 1.07f, 0.03f, 0.13f, 0.01f, 0f, 0x807E7C, 0x88847C, 0.03f), 0.62f, 0.42f), Tone(Look2("Fresh", 1.16f, 0.07f, -0.07f, 0f, 0f, 0x7E8084, 0x808284, 0.03f), 0.45f, 0.3f), Tone(Look2("Studio", 0.98f, 0.12f, 0f, 0f, 0f, 0x7C7D80, 0x838383, 0.04f), 0.5f, 0.4f)) + FILTERS.drop(1).map { Tone(it) }

/** One piece of graphics code for the live picture and for the finished photo, so the photo looks like what was seen. */
@RequiresApi(33)
class LensPaint {
    private val sh = RuntimeShader(CODE); private val face = FloatArray(16)
    /** [faces] as parts of the picture, 0 to 1 */
    fun set(g: Tone, fair: Float, soft: Float, faces: List<RectF>, w: Float, h: Float) { val f = g.look; sh.setFloatUniform("size", w, h); sh.setFloatUniform("tone", f.sat, f.con * 1.6f, f.warm * 2, f.tint * 2); sh.setFloatUniform("more", f.fade, f.expo); sh.setFloatUniform("skin", fair, soft)
        fun c(n: String, k: Int) = sh.setFloatUniform(n, ((k shr 16) and 255) / 255f - 0.502f, ((k shr 8) and 255) / 255f - 0.502f, (k and 255) / 255f - 0.502f)
        c("low", f.low); c("high", f.high); face.fill(0f); faces.sortedByDescending { it.width() }.take(4).forEachIndexed { i, r -> face[i * 4] = r.centerX() * w; face[i * 4 + 1] = r.centerY() * h; face[i * 4 + 2] = max(1f, r.width() * w / 2); face[i * 4 + 3] = 1f }; sh.setFloatUniform("face", face); sh.setFloatUniform("found", if (faces.isEmpty()) 0f else 1f) }
    fun effect(): RenderEffect = RenderEffect.createRuntimeShaderEffect(sh, "pic")
    fun shader(pic: Shader): Shader { sh.setInputShader("pic", pic); return sh }
    companion object { const val CODE = """
uniform shader pic; uniform float2 size; uniform float4 tone; uniform float2 more; uniform float2 skin; uniform float3 low; uniform float3 high; uniform float4 face[4]; uniform float found;
float luma(float3 c) { return dot(c, float3(0.2126, 0.7152, 0.0722)); }
float3 at(float2 p) { return float3(pic.eval(clamp(p, float2(0.5), size - 0.5)).rgb); }
half4 main(float2 p) {
    half4 src = pic.eval(p); float3 c = float3(src.rgb);
    if (skin.x > 0.0 || skin.y > 0.0) {
        float zone = 0.0; float r = max(size.x, size.y) * 0.10;
        for (int i = 0; i < 4; i++) { if (face[i].w > 0.5) { float2 d = (p - face[i].xy) / face[i].z; if (d.y > 0.0) d.y *= 0.55; d.x *= 0.8; float w = 1.0 - smoothstep(1.3, 3.6, length(d)); if (w > zone) { zone = w; r = face[i].z; } } }
        zone = found > 0.5 ? max(zone, 0.12) : 0.8;
        float k = clamp(r * 0.075, 1.5, max(size.x, size.y) * 0.012);
        float3 m = (at(p) * 2.0 + at(p + float2(k, 0.0)) + at(p - float2(k, 0.0)) + at(p + float2(0.0, k)) + at(p - float2(0.0, k))) / 6.0;
        float cb = -0.169 * m.r - 0.331 * m.g + 0.5 * m.b; float cr = 0.5 * m.r - 0.419 * m.g - 0.081 * m.b; float y = luma(m);
        float s = smoothstep(0.008, 0.045, cr) * (1.0 - smoothstep(0.23, 0.32, cr)) * smoothstep(-0.27, -0.21, cb) * (1.0 - smoothstep(-0.008, 0.03, cb)) * smoothstep(0.03, 0.10, y) * zone;
        if (s > 0.004) {
            if (skin.y > 0.0) { float3 sum = c; float n = 1.0; for (int i = 0; i < 24; i++) { float f = float(i) + 0.5; float t = f * 2.3999632; float3 q = at(p + float2(cos(t), sin(t)) * sqrt(f / 24.0) * k * 1.7); float3 d = q - m; float w = exp(-dot(d, d) * 110.0); sum += q * w; n += w; }
                float3 even = sum / n; c = mix(c, even + (c - even) * 0.38, skin.y * s); }
            float l = max(luma(c), 0.004); float up = pow(l, 1.0 / (1.0 + skin.x * 0.85)); up = mix(up, l + (1.0 - l) * 0.28 * skin.x + 0.02, 0.35);
            float3 f = c * (up / l); f = mix(float3(up), f, 1.0 - 0.26 * skin.x); f += skin.x * float3(0.012, -0.001, 0.010); f = f / max(1.0, max(f.r, max(f.g, f.b)));
            c = mix(c, f, s); }
    }
    c *= exp2(more.y * 1.5); c = clamp(c, 0.0, 1.0);
    float k2 = tone.y; if (k2 != 0.0) c = k2 > 0.0 ? mix(c, c * c * (3.0 - 2.0 * c), min(k2, 1.0)) : mix(c, 0.5 + (c - 0.5) * 0.55, -k2);
    c.r += tone.z * 0.10; c.b -= tone.z * 0.12; c.g += tone.z * 0.012; c.g -= tone.w * 0.07; c.r += tone.w * 0.03; c.b += tone.w * 0.035;
    c = mix(float3(luma(c)), c, tone.x); float t = clamp(luma(c), 0.0, 1.0); c += low * (1.0 - t) * 1.2 + high * t * 1.2; c = mix(c, float3(0.5) + (c - 0.5) * 0.82 + 0.03, clamp(more.x * 5.0, 0.0, 1.0));
    return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
}""" }
}

@RequiresApi(33)
object Darkness {
    /** draws on the graphics chip into a new bitmap */
    fun paint(w: Int, h: Int, draw: (Canvas) -> Unit): Bitmap { val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 1, HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_CPU_READ_OFTEN); val hr = HardwareRenderer(); val node = RenderNode("photo").apply { setPosition(0, 0, w, h) }
        try { hr.setSurface(reader.surface); hr.setContentRoot(node); hr.setLightSourceAlpha(0f, 0f); val c = node.beginRecording(); draw(c); node.endRecording(); hr.createRenderRequest().setWaitForPresent(true).syncAndDraw(); val im = reader.acquireNextImage() ?: error("The phone could not draw this picture")
            im.use { i -> i.hardwareBuffer!!.use { hb -> val x = Bitmap.wrapHardwareBuffer(hb, ColorSpace.get(ColorSpace.Named.SRGB)) ?: error("The phone could not draw this picture"); return x.copy(Bitmap.Config.ARGB_8888, false) } } } finally { hr.destroy(); node.discardDisplayList(); reader.close() } }
    fun lens(b: Bitmap, g: Tone, fair: Float, soft: Float, faces: List<RectF>): Bitmap { val l = LensPaint(); l.set(g, fair, soft, faces, b.width.toFloat(), b.height.toFloat()); val p = Paint(Paint.FILTER_BITMAP_FLAG); p.shader = l.shader(BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR }); return paint(b.width, b.height) { it.drawRect(0f, 0f, b.width.toFloat(), b.height.toFloat(), p) } }
}
