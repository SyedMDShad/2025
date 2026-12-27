package com.shad.photosearch

import android.graphics.*
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** What is painted on a face. A colour of 0 is none; the liner: 0 none, 1 thin, 2 full, 3 with a wing, 4 bold. */
data class Make(val lip: Int = 0, val blush: Int = 0, val shadow: Int = 0, val liner: Int = 0, val glit: Boolean = false, val force: Float = 0.75f, val name: String = "", val own: Boolean = true) {
    val none get() = force <= 0f || lip == 0 && blush == 0 && shadow == 0 && liner == 0 && !glit
    fun json(): JSONObject = JSONObject().put("n", name).put("l", lip).put("b", blush).put("s", shadow).put("i", liner).put("g", glit).put("f", force.toDouble())
    companion object { fun of(o: JSONObject, own: Boolean = true) = Make(o.optInt("l"), o.optInt("b"), o.optInt("s"), o.optInt("i"), o.optBoolean("g"), o.optDouble("f", 0.75).toFloat(), o.optString("n"), own)
        fun read(t: String, own: Boolean): List<Make> { val a = JSONArray(t); return (0 until a.length()).map { of(a.getJSONObject(it), own) } }
        private fun c(k: Int) = k or (0xFF shl 24)
        val LIPS = listOf("Rose" to c(0xCE4868), "Coral" to c(0xF46252), "Red" to c(0xBA1828), "Peach" to c(0xE88066), "Pink" to c(0xEC7892), "Berry" to c(0x9A2A50), "Plum" to c(0x7A284E), "Mauve" to c(0xB0687C), "Brick" to c(0xA43E30), "Cocoa" to c(0x8A4A3C), "Cherry" to c(0xD01E44), "Sand" to c(0xC48A76))
        val CHEEKS = listOf("Rose" to c(0xEE7C92), "Peach" to c(0xFAA07E), "Coral" to c(0xFC8E74), "Pink" to c(0xFC96AC), "Berry" to c(0xCC5A80), "Apricot" to c(0xF4B084), "Brick" to c(0xCC6A58), "Lilac" to c(0xD898C8))
        val EYES = listOf("Gold" to c(0xD6A646), "Bronze" to c(0x92603C), "Rose" to c(0xD68898), "Copper" to c(0xC06A3C), "Plum" to c(0x825280), "Grey" to c(0x4A3E48), "Blue" to c(0x4E78B8), "Green" to c(0x4C8A6A), "Peach" to c(0xECA484), "Champagne" to c(0xE8D0A4))
        val LINERS = listOf("None", "Thin", "Full", "Wing", "Bold") } }

/** Everything the owner chose for the face and the picture. */
class Style(var look: String = "", var strength: Float = 0.8f, val beauty: FloatArray = FloatArray(TOOLS.size), var make: Make = Make(), var sticker: String = "") {
    fun copy() = Style(look, strength, beauty.copyOf(), make, sticker)
    val pretty get() = beauty.any { it != 0f }
    /** nothing is changed but, perhaps, a sticker on top */
    val plainPicture get() = look.isEmpty() && !pretty && make.none
    val plain get() = plainPicture && sticker.isEmpty()
    val shaped get() = TOOLS.indices.any { TOOLS[it].shape && beauty[it] != 0f }
    /** the exact lines of a face are needed */
    val fine get() = !make.none || sticker.isNotEmpty() || beauty.indices.any { it > CLEAR && beauty[it] != 0f }
    val faces get() = pretty || fine
    fun json(): JSONObject = JSONObject().put("k", look).put("s", strength.toDouble()).put("b", JSONArray().also { a -> for (x in beauty) a.put(x.toDouble()) }).put("m", make.json())
    class Tool(val group: String, val name: String, val icon: String, val shape: Boolean = false, /** the slider goes both ways */ val both: Boolean = false)
    companion object { const val SMOOTH = 0; const val BRIGHTEN = 1; const val SPOTS = 2; const val PORES = 3; const val CLEAR = 4; const val SLIM = 5; const val SMALLER = 6; const val CHEEK = 7; const val JAW = 8; const val CHIN = 9; const val FORE = 10; const val BIGGER = 11; const val UNDER = 12; const val WHITES = 13; const val NARROW = 14; const val LINES = 15; const val TEETH = 16; const val LIPS = 17
        val TOOLS = listOf(Tool("Skin", "Smooth", "skin"), Tool("Skin", "Brighten", "bright"), Tool("Skin", "Spots", "marks"), Tool("Skin", "Pores", "pore"), Tool("Skin", "Clear", "clear"),
            Tool("Face", "Slim", "fslim", true), Tool("Face", "Smaller", "fsmall", true), Tool("Face", "Cheekbones", "cheek", true), Tool("Face", "Jaw", "jaw", true), Tool("Face", "Chin", "chin", true, true), Tool("Face", "Forehead", "fore", true, true),
            Tool("Eyes", "Bigger", "lash", true), Tool("Eyes", "Under eyes", "bags"), Tool("Eyes", "Clear eyes", "brow"),
            Tool("Nose and mouth", "Narrow", "nose", true), Tool("Nose and mouth", "Smile lines", "smile"), Tool("Nose and mouth", "Whiten teeth", "teeth"), Tool("Nose and mouth", "Lip shape", "lips", true, true))
        fun of(t: String?): Style = try { val o = JSONObject(t ?: "{}"); Style(o.optString("k"), o.optDouble("s", 0.8).toFloat().coerceIn(0f, 1f), make = o.optJSONObject("m")?.let { Make.of(it) } ?: Make()).apply { o.optJSONArray("b")?.let { a -> for (i in 0 until min(a.length(), beauty.size)) beauty[i] = a.getDouble(i).toFloat().coerceIn(-1f, 1f) } } } catch (_: Exception) { Style() } } }

/** An oval that lies as the face lies. */
class Oval(val x: Float, val y: Float, val hw: Float, val hh: Float) { fun into(a: FloatArray, i: Int) { a[i] = x; a[i + 1] = y; a[i + 2] = hw; a[i + 3] = hh } }
/** A soft push of the picture: around x, y, as far as r, by dx, dy; [s] makes it bigger there. */
class Push(val x: Float, val y: Float, val r: Float, val dx: Float, val dy: Float, val s: Float = 0f)

/** The lines of one face: every list is x, y, x, y… How the finder orders the points does not matter. */
class Head(val oval: FloatArray, eyeA: FloatArray, eyeB: FloatArray, browA: FloatArray, browB: FloatArray, val upTop: FloatArray, val upLow: FloatArray, val lowTop: FloatArray, val lowLow: FloatArray, val nose: FloatArray, cheekA: FloatArray, cheekB: FloatArray) {
    private val raw = listOf(oval, eyeA, eyeB, browA, browB, upTop, upLow, lowTop, lowLow, nose, cheekA, cheekB)
    private fun make(l: List<FloatArray>) = Head(l[0], l[1], l[2], l[3], l[4], l[5], l[6], l[7], l[8], l[9], l[10], l[11])
    fun map(f: (Float, Float) -> PointF) = make(raw.map { a -> FloatArray(a.size).also { o -> for (i in a.indices step 2) { val p = f(a[i], a[i + 1]); o[i] = p.x; o[i + 1] = p.y } } })
    /** follows [to] softly; a jump is taken at once */
    fun toward(to: Head, k: Float): Head { val far = abs(mid(oval).x - to.mid(to.oval).x) + abs(mid(oval).y - to.mid(to.oval).y); if (far > 0.12f || raw.indices.any { raw[it].size != to.raw[it].size }) return to; return make(raw.mapIndexed { n, a -> val b = to.raw[n]; FloatArray(a.size) { a[it] + (b[it] - a[it]) * k } }) }
    private fun mid(a: FloatArray): PointF { var x = 0f; var y = 0f; for (i in a.indices step 2) { x += a[i]; y += a[i + 1] }; val n = max(1, a.size / 2); return PointF(x / n, y / n) }
    private val lips by lazy { upTop + lowLow }
    /** the way from one eye to the other, turned so that the mouth is below */
    private val dir: PointF by lazy { val a = mid(eyeA); val b = mid(eyeB); val l = max(1e-6f, hypot(b.x - a.x, b.y - a.y)); val p = PointF((b.x - a.x) / l, (b.y - a.y) / l); val m = mid(lips); if (-p.y * (m.x - a.x) + p.x * (m.y - a.y) < 0) PointF(-p.x, -p.y) else p }
    val ux get() = dir.x; val uy get() = dir.y
    fun u(x: Float, y: Float) = x * ux + y * uy; fun v(x: Float, y: Float) = -x * uy + y * ux
    fun x(u: Float, v: Float) = u * ux - v * uy; fun y(u: Float, v: Float) = u * uy + v * ux
    /** the points as u, v, from left to right */
    private fun flat(a: FloatArray) = (a.indices step 2).map { PointF(u(a[it], a[it + 1]), v(a[it], a[it + 1])) }.sortedBy { it.x }
    private val swap by lazy { mid(eyeA).let { u(it.x, it.y) } > mid(eyeB).let { u(it.x, it.y) } }
    val eyeLines by lazy { (if (swap) listOf(eyeB, eyeA) else listOf(eyeA, eyeB)).map { flat(it) } }
    val brows by lazy { (if (mid(browA).let { u(it.x, it.y) } > mid(browB).let { u(it.x, it.y) }) listOf(browB, browA) else listOf(browA, browB)).map { flat(it) } }
    val cheeks by lazy { listOf(mid(cheekA), mid(cheekB)).map { PointF(u(it.x, it.y), v(it.x, it.y)) }.sortedBy { it.x } }
    private fun round(l: List<PointF>, low: Float = 0f): Oval { val a = l.minOf { it.x }; val b = l.maxOf { it.x }; val c = l.minOf { it.y }; val d = l.maxOf { it.y }; return Oval(x((a + b) / 2, (c + d) / 2), y((a + b) / 2, (c + d) / 2), (b - a) / 2, max((d - c) / 2, low)) }
    private val rim by lazy { flat(oval) }; val wide by lazy { rim.last().x - rim.first().x }; val top by lazy { rim.minOf { it.y } }; val bottom by lazy { rim.maxOf { it.y } }
    val eyes by lazy { eyeLines.map { l -> round(l, (l.last().x - l.first().x) * 0.16f) } }; val mouth by lazy { round(flat(lips)) }; val inner by lazy { round(flat(upLow + lowTop)) }
    /** how far the face reaches to both sides at this height */
    fun sides(at: Float): Pair<Float, Float> { val p = (oval.indices step 2).map { PointF(u(oval[it], oval[it + 1]), v(oval[it], oval[it + 1])) }; var a = Float.MAX_VALUE; var b = -Float.MAX_VALUE; for (i in p.indices) { val q = p[i]; val r = p[(i + 1) % p.size]; if ((q.y <= at) != (r.y <= at)) { val t = q.x + (r.x - q.x) * (at - q.y) / (r.y - q.y); a = min(a, t); b = max(b, t) } }; return if (a > b) rim.first().x to rim.last().x else a to b }
    private val eyeV by lazy { eyes.map { v(it.x, it.y) }.average().toFloat() }; private val mouthV by lazy { v(mouth.x, mouth.y) }; private val midU by lazy { (rim.first().x + rim.last().x) / 2 }
    private fun push(u: Float, v: Float, r: Float, du: Float, dv: Float, s: Float = 0f) = Push(x(u, v), y(u, v), r, x(du, dv), y(du, dv), s)
    /** the tools that change the shape, as soft pushes */
    fun pushes(st: Style): List<Push> { val b = st.beauty; val W = wide; val o = ArrayList<Push>(); val gap = mouthV - eyeV
        fun both(at: Float, r: Float, by: Float, up: Float = 0f) { val (l, m) = sides(at); o += push(l, at, r, by, -up); o += push(m, at, r, -by, -up) }
        b[Style.SLIM].let { if (it > 0) { both(eyeV + gap * 0.62f, W * 0.36f, W * 0.05f * it); both(mouthV + (bottom - mouthV) * 0.25f, W * 0.33f, W * 0.05f * it) } }
        b[Style.CHEEK].let { if (it > 0) both(eyeV + gap * 0.32f, W * 0.30f, W * 0.03f * it) }
        b[Style.JAW].let { if (it > 0) both(mouthV + (bottom - mouthV) * 0.42f, W * 0.32f, W * 0.045f * it, W * 0.01f * it) }
        b[Style.CHIN].let { if (it != 0f) o += push(midU, bottom, W * 0.34f, 0f, W * 0.075f * it) }
        b[Style.FORE].let { if (it != 0f) o += push(midU, top, W * 0.52f, 0f, -W * 0.075f * it) }
        b[Style.BIGGER].let { if (it > 0) for (e in eyes) o += Push(e.x, e.y, e.hw * 2.1f, 0f, 0f, 0.24f * it) }
        b[Style.NARROW].let { if (it > 0) { val n = flat(nose); val c = (n.first().x + n.last().x) / 2; val h = max((n.last().x - n.first().x) / 2, W * 0.09f); val nv = n.map { p -> p.y }.average().toFloat(); o += push(c - h, nv, h * 1.5f, h * 0.24f * it, 0f); o += push(c + h, nv, h * 1.5f, -h * 0.24f * it, 0f) } }
        b[Style.LIPS].let { if (it != 0f) o += Push(mouth.x, mouth.y, mouth.hw * 1.7f, 0f, 0f, 0.2f * it) }
        b[Style.SMALLER].let { if (it > 0) o += push(midU, (top + bottom) / 2, (bottom - top) * 0.85f, 0f, 0f, -0.13f * it) }; return o }
    /** the two lines from the nose to the corners of the mouth */
    fun lines(): FloatArray { val n = flat(nose); val W = wide; val h = max((n.last().x - n.first().x) / 2, W * 0.09f); val c = (n.first().x + n.last().x) / 2; val nv = n.map { it.y }.average().toFloat() - W * 0.03f; val mu = u(mouth.x, mouth.y); val o = FloatArray(8); for ((i, s) in listOf(-1f, 1f).withIndex()) { val a = c + s * (h + W * 0.035f); val b = mu + s * (mouth.hw + W * 0.055f); val bv = mouthV + W * 0.01f; o[i * 4] = x(a, nv); o[i * 4 + 1] = y(a, nv); o[i * 4 + 2] = x(b, bv); o[i * 4 + 3] = y(b, bv) }; return o }
}

/** The faces in a picture; [boxes] are all of them, the lines are known for the biggest one. */
class FaceMap(val boxes: List<RectF>, val main: Head?) {
    /** from parts of the picture, 0 to 1, to its pixels */
    fun on(w: Float, h: Float) = FaceMap(boxes.map { RectF(it.left * w, it.top * h, it.right * w, it.bottom * h) }, main?.map { x, y -> PointF(x * w, y * h) })
    companion object {
        fun of(l: List<Face>, w: Float, h: Float, mirror: Boolean): FaceMap? { if (l.isEmpty()) return null; val s = l.sortedByDescending { it.boundingBox.width() }.take(4); fun x(v: Float) = if (mirror) 1 - v / w else v / w
            return FaceMap(s.map { val r = it.boundingBox; val a = x(r.left.toFloat()); val b = x(r.right.toFloat()); RectF(min(a, b), r.top / h, max(a, b), r.bottom / h) }, l.mapNotNull { f -> head(f) { p -> PointF(x(p.x), p.y / h) } }.maxByOrNull { h1 -> h1.oval.let { o -> (o.indices step 2).maxOf { i -> o[i] } - (o.indices step 2).minOf { i -> o[i] } } }) }
        private fun head(f: Face, to: (PointF) -> PointF): Head? { fun g(k: Int) = f.getContour(k)?.points?.takeIf { it.isNotEmpty() }?.let { l -> FloatArray(l.size * 2).also { a -> l.forEachIndexed { i, p -> val q = to(p); a[i * 2] = q.x; a[i * 2 + 1] = q.y } } }
            return Head(g(FaceContour.FACE) ?: return null, g(FaceContour.LEFT_EYE) ?: return null, g(FaceContour.RIGHT_EYE) ?: return null, g(FaceContour.LEFT_EYEBROW_BOTTOM) ?: return null, g(FaceContour.RIGHT_EYEBROW_BOTTOM) ?: return null, g(FaceContour.UPPER_LIP_TOP) ?: return null, g(FaceContour.UPPER_LIP_BOTTOM) ?: return null, g(FaceContour.LOWER_LIP_TOP) ?: return null, g(FaceContour.LOWER_LIP_BOTTOM) ?: return null, g(FaceContour.NOSE_BOTTOM) ?: return null, g(FaceContour.LEFT_CHEEK) ?: return null, g(FaceContour.RIGHT_CHEEK) ?: return null) } }
}

/** Paints lips, cheeks, eyes and liner on an empty sheet that lies over the face. */
object Makeup {
    /** the sheet, and the part of the picture it covers */
    fun sheet(f: Head, m: Make, side: Int, old: Bitmap?): Pair<Bitmap, RectF>? { if (m.none) return null; val box = RectF(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE); for (i in f.oval.indices step 2) { box.left = min(box.left, f.oval[i]); box.right = max(box.right, f.oval[i]); box.top = min(box.top, f.oval[i + 1]); box.bottom = max(box.bottom, f.oval[i + 1]) }; box.inset(-f.wide * 0.1f, -f.wide * 0.1f); if (box.width() < 8) return null
        // one square size, so the same sheet serves again
        val big = max(box.width(), box.height()); box.set(box.centerX() - big / 2, box.centerY() - big / 2, box.centerX() + big / 2, box.centerY() + big / 2)
        val b = if (old != null && old.width == side) old.also { it.eraseColor(0) } else Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888); val k = side / big; val c = Canvas(b); c.scale(k, k); c.translate(-box.left, -box.top); paint(c, f, m, k); return b to box }
    /** [k]: pixels of the sheet for one of the picture; a blur is measured in those */
    private fun paint(c: Canvas, f: Head, m: Make, k: Float) { val W = f.wide; val p = Paint(Paint.ANTI_ALIAS_FLAG); fun soft(r: Float) { p.maskFilter = if (r * k > 0.4f) BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL) else null }; fun ink(col: Int, a: Float) { p.color = col; p.alpha = (255 * (a * m.force / 0.75f).coerceIn(0f, 1f)).toInt() }
        fun Path.go(u: Float, v: Float, first: Boolean = false) = if (first) moveTo(f.x(u, v), f.y(u, v)) else lineTo(f.x(u, v), f.y(u, v))
        fun flat(a: FloatArray) = (a.indices step 2).map { PointF(f.u(a[it], a[it + 1]), f.v(a[it], a[it + 1])) }.sortedBy { it.x }
        if (m.blush != 0) for (q in f.cheeks) { val r = W * 0.17f; val x = f.x(q.x, q.y); val y = f.y(q.x, q.y); ink(m.blush, 0.42f); p.maskFilter = null; val a = p.alpha; p.shader = RadialGradient(x, y, r, intArrayOf((m.blush and 0xFFFFFF) or (a shl 24), (m.blush and 0xFFFFFF) or (a * 6 / 10 shl 24), m.blush and 0xFFFFFF), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP); p.alpha = 255; c.drawCircle(x, y, r, p); p.shader = null }
        for ((i, line) in f.eyeLines.withIndex()) { val a = line.first(); val z = line.last(); val w = z.x - a.x; if (w <= 0) continue; val out = if (i == 0) -1f else 1f; fun low(u: Float) = a.y + (z.y - a.y) * (u - a.x) / w
            val up = listOf(a) + line.filter { it !== a && it !== z && it.y < low(it.x) } + z; val brow = f.brows.getOrNull(i)?.map { it.y }?.average()?.toFloat() ?: (a.y - w * 0.8f); val room = max(up.minOf { it.y } - brow, w * 0.2f)
            if (m.shadow != 0) { ink(m.shadow, 0.55f); soft(W * 0.016f); val h = Path(); up.forEachIndexed { n, q -> h.go(q.x + (if (n == 0 || n == up.size - 1) out * w * 0.04f else 0f), q.y - W * 0.003f, n == 0) }
                for (q in up.reversed()) { val t = ((q.x - a.x) / w).coerceIn(0f, 1f); val rise = (4 * t * (1 - t)) * 0.75f + 0.12f + (if ((out > 0) == (t > 0.5f)) 0.14f else 0f); h.go(q.x + (if (q === a || q === z) (if ((q === z) == (out > 0)) out * w * 0.16f else 0f) else 0f), q.y - room * 0.62f * rise) }; h.close(); c.drawPath(h, p) }
            if (m.liner > 0) { ink(0xFF1E120F.toInt(), 0.92f); soft(W * 0.0022f); val t = w * floatArrayOf(0f, 0.035f, 0.06f, 0.055f, 0.095f)[m.liner.coerceIn(0, 4)]; val h = Path(); up.forEachIndexed { n, q -> h.go(q.x, q.y + t * 0.2f, n == 0) }
                val tail = if (m.liner >= 3) w * (if (m.liner == 4) 0.26f else 0.2f) else 0f; if (tail > 0 && out > 0) h.go(z.x + tail, z.y - tail * 0.75f)
                for (q in up.reversed()) { val s = ((q.x - a.x) / w).let { if (out > 0) it else 1 - it }.coerceIn(0f, 1f); h.go(q.x, q.y - t * (0.25f + 0.75f * s) - (if (tail > 0 && s > 0.9f) t * 0.3f else 0f)) }; if (tail > 0 && out < 0) h.go(a.x - tail, a.y - tail * 0.75f); h.close(); c.drawPath(h, p) }
            if (m.glit) { soft(0f); val r = java.util.Random(7L + i); for (n in 0 until 26) { val t = r.nextFloat(); val u = a.x + w * (t * 1.1f - 0.05f); val v = low(u) + (if (n % 3 == 0) w * (0.22f + r.nextFloat() * 0.08f) else -room * (0.35f + r.nextFloat() * 0.35f)); ink(Color.WHITE, 0.5f + r.nextFloat() * 0.45f); c.drawCircle(f.x(u, v), f.y(u, v), W * (0.0018f + r.nextFloat() * 0.0024f), p) } } }
        if (m.lip != 0) { ink(m.lip, 0.66f); soft(W * 0.006f); val h = Path().apply { fillType = Path.FillType.EVEN_ODD }; val a = flat(f.upTop); val b = flat(f.lowLow); a.forEachIndexed { n, q -> h.go(q.x, q.y, n == 0) }; for (q in b.reversed()) h.go(q.x, q.y); h.close()
            // an open mouth stays free
            if (f.inner.hh > W * 0.012f) { flat(f.upLow).forEachIndexed { n, q -> h.go(q.x, q.y, n == 0) }; for (q in flat(f.lowTop).reversed()) h.go(q.x, q.y); h.close() }; c.drawPath(h, p) } }
}

/** Our own drawing that sits on a face. In it the eyes are at 121 and 179 across and 162 down; it begins at -60, -80 and is 420 by 520. */
class Sticker(val name: String, val group: String, val file: String, /** over the whole picture instead */ val whole: Boolean, val own: Boolean) {
    fun draw(c: Canvas, b: Bitmap, m: FaceMap?, w: Float, h: Float, k: Matrix = Matrix()) { val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); val s = 420f / b.width; k.reset()
        if (whole) { val z = max(w / b.width, h / b.height); k.setScale(z, z); k.postTranslate((w - b.width * z) / 2, (h - b.height * z) / 2) }
        else { val f = m?.main ?: return; val a = f.eyes[0]; val e = f.eyes[1]; val z = hypot(e.x - a.x, e.y - a.y) / 58f; k.setScale(s, s); k.postTranslate(-60f - 150f, -80f - 162f); k.postScale(z, z); k.postRotate(Math.toDegrees(atan2(f.uy.toDouble(), f.ux.toDouble())).toFloat()); k.postTranslate((a.x + e.x) / 2, (a.y + e.y) / 2) }
        c.drawBitmap(b, k, p) }
    companion object { fun read(t: String, own: Boolean): List<Sticker> { val a = JSONArray(t); return (0 until a.length()).map { val o = a.getJSONObject(it); Sticker(o.getString("n"), o.getString("g"), o.getString("f"), o.optBoolean("w"), own) } } }
}
