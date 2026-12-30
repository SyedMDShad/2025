package com.shad.photosearch

import android.graphics.*
import android.hardware.HardwareBuffer
import android.media.ImageReader
import androidx.annotation.RequiresApi
import com.shad.syed.core.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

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
        if (i.kind == Ink.ART) { val s = i.size * w; Stamp.draw(c, i.text, i.col, RectF(i.x * w - s / 2, i.y * h - s / 2, i.x * w + s / 2, i.y * h + s / 2)); return }
        if (i.pts.isEmpty()) return; val a = i.pts.first(); val z = i.pts.last()
        when (i.kind) { Ink.BOX -> c.drawRoundRect(RectF(min(a.x, z.x) * w, min(a.y, z.y) * h, max(a.x, z.x) * w, max(a.y, z.y) * h), ip.strokeWidth, ip.strokeWidth, ip)
            Ink.LINE -> c.drawLine(a.x * w, a.y * h, z.x * w, z.y * h + 0.1f, ip)
            Ink.RING -> c.drawOval(RectF(min(a.x, z.x) * w, min(a.y, z.y) * h, max(a.x, z.x) * w, max(a.y, z.y) * h), ip)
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
