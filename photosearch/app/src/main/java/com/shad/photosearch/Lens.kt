package com.shad.photosearch

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.hardware.HardwareBuffer
import android.media.ImageReader
import androidx.annotation.RequiresApi
import kotlin.math.max

/** A look of the camera: colours and light only. The names speak of light and mood. */
class Look3(val name: String, val group: String, val own: Boolean, val v: FloatArray, val low: FloatArray, val high: FloatArray, val gr: FloatArray, val bl: FloatArray) {
    companion object { val KEYS = listOf("sat", "con", "warm", "tint", "fade", "expo", "sk", "grain", "vig", "glow")
        fun read(t: String): List<Look3> { val a = org.json.JSONArray(t); return (0 until a.length()).map { i -> val o = a.getJSONObject(i); fun c(k: String): FloatArray { val x = o.getJSONArray(k); return FloatArray(3) { (x.getDouble(it) / 255).toFloat() } }
            Look3(o.getString("n"), o.getString("group"), o.optInt("own") == 1, FloatArray(KEYS.size) { o.getDouble(KEYS[it]).toFloat() }, c("low"), c("high"), c("gr"), c("bl")) } } } }

/** One piece of graphics code for the live picture and for the finished photo, so the photo looks like what was seen. */
@RequiresApi(33)
class LensPaint {
    private val sh = RuntimeShader(CODE); private val pool = arrayOfNulls<Bitmap>(2); private var turn = 0
    /** [m] are the faces in the pixels of this picture; [shape] = also the tools that change the shape; [split] = the left part up to here stays as it was */
    fun set(s: Style, look: Look3?, m: FaceMap?, w: Float, h: Float, shape: Boolean, split: Float = 0f) { sh.setFloatUniform("size", w, h); sh.setFloatUniform("cut", split * w); val v = look?.v
        sh.setFloatUniform("tone", v?.get(0) ?: 1f, (v?.get(1) ?: 0f) * 1.6f, (v?.get(2) ?: 0f) * 2, (v?.get(3) ?: 0f) * 2); sh.setFloatUniform("more", v?.get(4) ?: 0f, v?.get(5) ?: 0f, v?.get(6) ?: 0f, if (look == null) 0f else s.strength); sh.setFloatUniform("film", v?.get(7) ?: 0f, v?.get(8) ?: 0f, v?.get(9) ?: 0f)
        sh.setFloatUniform("low", look?.low ?: ZERO); sh.setFloatUniform("high", look?.high ?: ZERO); sh.setFloatUniform("gr", look?.gr ?: ZERO); sh.setFloatUniform("bl", look?.bl ?: ZERO)
        val b = s.beauty; sh.setFloatUniform("skin", b[Style.SMOOTH], b[Style.BRIGHTEN], b[Style.SPOTS], b[Style.PORES]); sh.setFloatUniform("clean", b[Style.CLEAR], b[Style.UNDER], b[Style.WHITES], b[Style.LINES]); sh.setFloatUniform("teeth", b[Style.TEETH])
        val f = m?.main; val spots = FloatArray(16); m?.boxes?.take(4)?.forEachIndexed { i, r -> spots[i * 4] = r.centerX(); spots[i * 4 + 1] = r.centerY(); spots[i * 4 + 2] = max(1f, r.width() / 2); spots[i * 4 + 3] = 1f }; sh.setFloatUniform("face", spots); sh.setFloatUniform("found", if (m == null || m.boxes.isEmpty()) 0f else 1f)
        val push = FloatArray(64); val move = FloatArray(64); var n = 0; if (f != null && shape) for (x in f.pushes(s)) if (n < 16) { push[n * 4] = x.x; push[n * 4 + 1] = x.y; push[n * 4 + 2] = max(1f, x.r); push[n * 4 + 3] = x.s; move[n * 4] = x.dx; move[n * 4 + 1] = x.dy; n++ }
        sh.setFloatUniform("push", push); sh.setFloatUniform("move", move); sh.setFloatUniform("pushes", n.toFloat())
        val e = FloatArray(16); if (f != null) { f.eyes.forEachIndexed { i, o -> o.into(e, i * 4) }; f.mouth.into(e, 8); f.inner.into(e, 12) }; sh.setFloatUniform("part", e); sh.setFloatUniform("axis", f?.ux ?: 1f, f?.uy ?: 0f, f?.wide ?: 0f)
        val c = FloatArray(8); f?.lines()?.copyInto(c); sh.setFloatUniform("fold", c)
        // makeup is painted on a small sheet that lies over the face
        val p = if (f != null) Makeup.sheet(f, s.make, if (w * h > 3e6f) 1400 else 420, pool[turn]) else null; if (p != null) { pool[turn] = p.first; turn = 1 - turn }; val box = p?.second; if (box != null) sh.setFloatUniform("sheet", box.left, box.top, p.first.width / box.width(), 1f) else sh.setFloatUniform("sheet", 0f, 0f, 1f, 0f)
        sh.setInputShader("paint", BitmapShader(p?.first ?: NONE, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR }) }
    fun effect(): RenderEffect = RenderEffect.createRuntimeShaderEffect(sh, "pic")
    fun shader(pic: Shader): Shader { sh.setInputShader("pic", pic); return sh }
    companion object { private val ZERO = FloatArray(3); private val NONE by lazy { Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888) }
        const val CODE = """
uniform shader pic; uniform shader paint; uniform float2 size; uniform float cut;
uniform float4 tone; uniform float4 more; uniform float3 film; uniform float3 low; uniform float3 high; uniform float3 gr; uniform float3 bl;
uniform float4 skin; uniform float4 clean; uniform float teeth; uniform float4 face[4]; uniform float found;
uniform float4 push[16]; uniform float4 move[16]; uniform float pushes; uniform float4 part[4]; uniform float3 axis; uniform float4 fold[2]; uniform float4 sheet;
float luma(float3 c) { return dot(c, float3(0.2126, 0.7152, 0.0722)); }
float3 at(float2 p) { return float3(pic.eval(clamp(p, float2(0.5), size - 0.5)).rgb); }
float2 turn(float2 d) { return float2(d.x * axis.x + d.y * axis.y, d.y * axis.x - d.x * axis.y); }
float oval(float2 p, float4 o, float2 grow) { float2 d = turn(p - o.xy) / max(o.zw * grow, float2(1.0)); return length(d); }
float isskin(float3 m) { float cb = -0.169 * m.r - 0.331 * m.g + 0.5 * m.b; float cr = 0.5 * m.r - 0.419 * m.g - 0.081 * m.b; return smoothstep(0.008, 0.045, cr) * (1.0 - smoothstep(0.23, 0.32, cr)) * (1.0 - smoothstep(-0.008, 0.03, cb)) * smoothstep(0.03, 0.10, luma(m)); }
float seg(float2 p, float4 s) { float2 d = s.zw - s.xy; float t = clamp(dot(p - s.xy, d) / max(dot(d, d), 1.0), 0.0, 1.0); return length(p - s.xy - d * t); }
float3 colours(float3 src, float2 p, float s) {
    float3 c = src; float3 gen = c;
    if (more.z > 0.0) { float y = clamp(luma(c), 0.004, 1.0); float up = more.z * 0.42 * (1.0 - y); gen = c * exp2(more.y * 1.3) * (1.0 + up); gen /= max(1.0, max(gen.r, max(gen.g, gen.b))); c *= 1.0 + up * s; }
    float g = max(0.0, c.g - max(c.r, c.b)); float b = max(0.0, c.b - c.r); c += g * 4.0 * gr + b * 2.5 * bl;
    c = clamp(c * exp2(more.y * 1.5), 0.0, 1.25); float3 hi = 0.85 + 0.15 * (1.0 - exp(-2.0 * max(c - 0.85, 0.0) / 0.15)) / (1.0 + exp(-2.0 * max(c - 0.85, 0.0) / 0.15)); c = mix(c, hi, step(0.85, c));
    float q = tone.y; c = q > 0.0 ? c + (c * c * (3.0 - 2.0 * c) - c) * min(q, 1.0) : c + (0.5 + (c - 0.5) * 0.55 - c) * -q;
    float w = tone.z; float t = tone.w; c += float3(w * 0.05 + t * 0.03, w * 0.006 - t * 0.035, -w * 0.06 + t * 0.018);
    float y = luma(c); c = y + (c - y) * tone.x; float l = clamp(luma(c), 0.0, 1.0); c += low * (1.0 - l) * 1.2 + high * l * 1.2;
    c = mix(c, 0.5 + (c - 0.5) * 0.82 + 0.03, min(1.0, more.x * 5.0));
    if (more.z > 0.0 && tone.x > 0.0) c += (gen - c) * s * 0.34;
    return c; }
half4 main(float2 xy) {
    if (xy.x < cut) return half4(half3(at(xy)), 1.0);
    float2 p = xy; for (int i = 0; i < 16; i++) { if (float(i) >= pushes) break; float2 d = xy - push[i].xy; float k = dot(d, d) / (push[i].z * push[i].z); if (k < 1.0) { k = (1.0 - k) * (1.0 - k); p -= move[i].xy * k + d * push[i].w * k; } }
    float3 src = at(p); float3 c = src; float big = max(size.x, size.y); float s = 0.0;
    if (dot(skin, float4(1.0)) + dot(clean, float4(1.0)) + teeth > 0.0) {
        float zone = 0.0; float r = big * 0.10;
        for (int i = 0; i < 4; i++) { if (face[i].w > 0.5) { float2 d = (p - face[i].xy) / face[i].z; if (d.y > 0.0) d.y *= 0.55; d.x *= 0.8; float w = 1.0 - smoothstep(1.3, 3.6, length(d)); if (w > zone) { zone = w; r = face[i].z; } } }
        zone = found > 0.5 ? max(zone, 0.12) : 0.8;
        // eyes, brows and lips keep their fine lines
        float keep = 1.0; if (axis.z > 0.0) { for (int i = 0; i < 2; i++) keep *= smoothstep(0.8, 1.3, oval(p, part[i], float2(1.25, 2.4))) * smoothstep(0.75, 1.15, oval(p, float4(part[i].xy - float2(-axis.y, axis.x) * part[i].z * 1.4, part[i].zz), float2(1.55, 0.46))); keep *= smoothstep(0.85, 1.15, oval(p, part[2], float2(1.05, 1.1))); }
        float k = clamp(r * 0.075, 1.5, big * 0.012);
        float3 near = (at(p + float2(k, 0.0)) + at(p - float2(k, 0.0)) + at(p + float2(0.0, k)) + at(p - float2(0.0, k))) / 4.0; float3 m = (src + near * 2.0) / 3.0; float sk = isskin(m) * zone; s = sk * keep;
        float3 even = c; float3 wide = c;
        if (s > 0.004 && skin.x + skin.z + skin.w > 0.0 || clean.x > 0.0) { float3 sum = m * 0.5; float n = 0.5; float3 all = float3(0.0);
            for (int i = 0; i < 24; i++) { float f = float(i) + 0.5; float a = f * 2.3999632; float3 q = at(p + float2(cos(a), sin(a)) * sqrt(f / 24.0) * k * 1.6); all += q; float3 d = q - near; float w = exp(-dot(d, d) * 150.0); sum += q * w; n += w; }
            even = sum / n; wide = all / 24.0;
            float3 fine = c - even; float dip = max(luma(even) - luma(c), 0.0) + max((c.r - c.g) - (even.r - even.g), 0.0) * 1.2;
            c = mix(c, even, smoothstep(0.012, 0.055, dip) * skin.z * s);
            c = mix(c, even + (c - even) * 0.34, skin.x * s);
            float3 tiny = (at(p + float2(k, k) * 0.32) + at(p + float2(-k, k) * 0.32) + at(p + float2(k, -k) * 0.32) + at(p - float2(k, k) * 0.32)) / 4.0; c += (tiny - src) * 0.75 * skin.w * s;
            c += clamp(src - wide, -0.12, 0.12) * clean.x * 0.55 * mix(1.0, 0.45, s) * max(zone, 0.25); }
        if (skin.y > 0.0) { float y = clamp(luma(c), 0.004, 1.0); float3 u = c * (1.0 + 0.40 * skin.y * (1.0 - y) * sk * zone); c = u / max(1.0, max(u.r, max(u.g, u.b))); }
        if (axis.z > 0.0) { float W = axis.z; float2 down = float2(-axis.y, axis.x);
            // under the eyes and along the smile lines the light comes from the cheek beside them; the own colour stays
            for (int i = 0; i < 2; i++) { float4 e = part[i]; float hw = e.z;
                if (clean.y > 0.0) { float o = oval(p, float4(e.xy + down * hw * 0.84, hw, hw), float2(1.2, 0.62)); float a = (1.0 - smoothstep(0.45, 1.0, o)) * smoothstep(0.9, 1.3, oval(p, e, float2(1.05, 1.15))) * clean.y;
                    if (a > 0.003) { float3 t = float3(0.0); for (int j = 0; j < 6; j++) { float f = float(j) - 2.5; t += at(e.xy + down * hw * 1.85 + float2(axis.x, axis.y) * hw * f * 0.22); } t /= 6.0; float up = clamp(luma(t) / max(luma(even), 0.02), 1.0, 1.7); float3 u = mix(c * up, t * (luma(c) * up / max(luma(t), 0.02)), 0.5); c = mix(c, u, a * 0.8); } }
                if (clean.z > 0.0) { float a = (1.0 - smoothstep(0.8, 1.0, oval(p, e, float2(0.98, 0.95)))) * clean.z; if (a > 0.003) { float y = luma(c); float grey = 1.0 - smoothstep(0.12, 0.30, max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b))); float w = smoothstep(0.22, 0.5, y) * grey * a; float3 u = mix(c, float3(y) * float3(0.99, 1.0, 1.02), 0.55) * 1.18; c = mix(c, min(u, 1.0), w); c = mix(c, c + clamp((c - near) * 0.6, -0.03, 0.08), a); } }
                if (clean.w > 0.0) { float a = (1.0 - smoothstep(0.0, W * 0.055, seg(p, fold[i]))) * clean.w * s; if (a > 0.003) { float3 t = float3(0.0); for (int j = 0; j < 12; j++) { float f = float(j) + 0.5; float an = f * 2.3999632; t += at(p + float2(cos(an), sin(an)) * sqrt(f / 12.0) * W * 0.085); } t /= 12.0; float up = clamp(luma(t) / max(luma(c), 0.02), 1.0, 1.4); c = mix(c, mix(c * up, t * 1.03, 0.45), a * 0.8); } } }
            if (teeth > 0.0) { float a = (1.0 - smoothstep(0.75, 1.0, oval(p, part[3], float2(1.0, 1.0)))) * teeth; if (a > 0.003 && part[3].w > W * 0.012) { float y = luma(c); float red = (c.r - c.g) / max(c.r, 0.05); float w = a * smoothstep(0.18, 0.42, y) * (1.0 - smoothstep(0.20, 0.36, red)); float3 u = mix(c, float3(y), 0.62) * 1.16; c = mix(c, min(u, 1.0), w); } } }
    }
    if (sheet.w > 0.0) { half4 k = paint.eval((p - sheet.xy) * sheet.z); if (k.a > 0.003) { float3 col = float3(k.rgb) / float(k.a); float lift = clamp(mix(1.0, luma(c) / max(luma(col), 0.05), 0.55), 0.55, 1.35); float3 u = min(col * lift, 1.0); float a = float(k.a); u = mix(u, col, step(0.97, min(col.r, min(col.g, col.b)))); c = mix(c, u, a); } }
    if (more.w > 0.0) { float3 b = clamp(c, 0.0, 1.0); float t = isskin(c); float3 o = colours(b, p, t);
        if (film.z > 0.0) { float3 sum = float3(0.0); for (int i = 0; i < 16; i++) { float f = float(i) + 0.5; float a = f * 2.3999632; sum += at(p + float2(cos(a), sin(a)) * sqrt(f / 16.0) * size.x / 15.0); } float3 soft = clamp(o + (sum / 16.0 - src) * 0.9, 0.0, 1.0); o += soft * (1.0 - clamp(o, 0.0, 1.0)) * film.z * 0.42; }
        if (film.y > 0.0) { float2 d = (xy - size * 0.5) / (size * 0.5); o *= 1.0 - film.y * 0.55 * smoothstep(0.55, 1.45, length(d)); }
        if (film.x > 0.0) { float2 g = floor(xy / max(1.0, size.x / 1080.0)); float n = fract(sin(dot(g, float2(12.9898, 78.233)) ) * 43758.5453) + fract(sin(dot(g, float2(39.3468, 11.135))) * 24634.6345) - 1.0; o += n * 0.085 * film.x; }
        c = b + (o - b) * more.w; }
    return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
}""" }
}

@RequiresApi(33)
object Darkness {
    /** draws on the graphics chip into a new bitmap */
    fun paint(w: Int, h: Int, draw: (Canvas) -> Unit): Bitmap { val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 1, HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_CPU_READ_OFTEN); val hr = HardwareRenderer(); val node = RenderNode("photo").apply { setPosition(0, 0, w, h) }
        try { hr.setSurface(reader.surface); hr.setContentRoot(node); hr.setLightSourceAlpha(0f, 0f); val c = node.beginRecording(); draw(c); node.endRecording(); hr.createRenderRequest().setWaitForPresent(true).syncAndDraw(); val im = reader.acquireNextImage() ?: error("The phone could not draw this picture")
            im.use { i -> i.hardwareBuffer!!.use { hb -> val x = Bitmap.wrapHardwareBuffer(hb, ColorSpace.get(ColorSpace.Named.SRGB)) ?: error("The phone could not draw this picture"); return x.copy(Bitmap.Config.ARGB_8888, false) } } } finally { hr.destroy(); node.discardDisplayList(); reader.close() } }
    /** the whole look on a picture; the sticker is drawn over it in the same step */
    fun lens(b: Bitmap, s: Style, look: Look3?, m: FaceMap?, sticker: Sticker? = null, pic: Bitmap? = null): Bitmap { val l = LensPaint(); l.set(s, look, m, b.width.toFloat(), b.height.toFloat(), true); val p = Paint(Paint.FILTER_BITMAP_FLAG); p.shader = l.shader(BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR })
        return paint(b.width, b.height) { c -> if (s.plainPicture) c.drawBitmap(b, 0f, 0f, null) else c.drawRect(0f, 0f, b.width.toFloat(), b.height.toFloat(), p); if (sticker != null && pic != null) sticker.draw(c, pic, m, b.width.toFloat(), b.height.toFloat()) } }
}
